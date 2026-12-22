package dev.trey.tfmgpetro.pump;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** Invisible filler that belongs to a big pump. Break any of it and the whole pump comes up. */
public class BigPumpPartBlock extends Block implements IWrenchable, IProxyHoveringInformation {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Where in the pump: x + 3 * z + 9 * y, x along the shaft (0..2), z along the flow (0..2). */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 17);

    /** A place in the pump next to the core; side, along and up count from the core. */
    record Spot(int side, int along, int up) {
        int index() { return side + 1 + 3 * (along + 1) + 9 * up; }
        boolean nozzle() { return side == 0 && up == 0; }
        boolean shaft() { return along == 0 && up == 0; }
        BlockPos at(BlockPos core, Direction flow) { return core.relative(flow, along).relative(flow.getClockWise(), side).above(up); }
        static Spot of(int index) { return new Spot(index % 3 - 1, index / 3 % 3 - 1, index / 9); }
    }

    static final List<Spot> SPOTS = new ArrayList<>();

    static {
        for (int up = 0; up < 2; up++) for (int along = -1; along < 2; along++) for (int side = -1; side < 2; side++)
            if (side != 0 || along != 0 || up != 0) SPOTS.add(new Spot(side, along, up));
    }

    public BigPumpPartBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, PART); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }

    public static BlockPos core(BlockState s, BlockPos pos) {
        Spot spot = Spot.of(s.getValue(PART));
        Direction flow = s.getValue(FACING);
        return pos.relative(flow, -spot.along).relative(flow.getClockWise(), -spot.side).below(spot.up);
    }

    /** The corners up top are air as far as you can tell. */
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        Spot spot = Spot.of(s.getValue(PART));
        if (spot.up == 1) return spot.side == 0 ? box(0, 0, 0, 16, 9, 16) : spot.along == 0 ? box(0, 0, 0, 16, 3, 16) : Shapes.empty();
        return spot.side != 0 && spot.along != 0 ? box(0, 0, 0, 16, 4, 16) : Shapes.block();
    }

    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level.isClientSide || next.is(this)) return;
        BlockPos core = core(s, pos);
        if (level.getBlockState(core).getBlock() instanceof BigPumpBlock) level.destroyBlock(core, true);
    }

    /** No drops in creative: take the core out first, quietly. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        BlockPos core = core(s, pos);
        if (!level.isClientSide && player.isCreative() && level.getBlockState(core).getBlock() instanceof BigPumpBlock)
            level.setBlock(core, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return super.playerWillDestroy(level, pos, s, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos core = core(s, pos);
        BlockState c = level.getBlockState(core);
        return c.getBlock() instanceof BigPumpBlock && dev.trey.tfmgpetro.steel.Dyeable.dyeOne(stack, c, level, core, player)
                ? ItemInteractionResult.sidedSuccess(level.isClientSide) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return onCore(s, c, false); }
    @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) { return onCore(s, c, true); }

    private static InteractionResult onCore(BlockState s, UseOnContext c, boolean sneak) {
        BlockPos core = core(s, c.getClickedPos());
        BlockState state = c.getLevel().getBlockState(core);
        if (!(state.getBlock() instanceof BigPumpBlock pump)) return InteractionResult.PASS;
        UseOnContext on = new UseOnContext(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(core.getCenter(), c.getClickedFace(), core, false));
        return sneak ? pump.onSneakWrenched(state, on) : pump.onWrenched(state, on);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader level, BlockPos pos, Player player) { return new ItemStack(BigPumps.ITEM.get()); }
    @Override public BlockPos getInformationSource(Level level, BlockPos pos, BlockState s) { return core(s, pos); }
}
