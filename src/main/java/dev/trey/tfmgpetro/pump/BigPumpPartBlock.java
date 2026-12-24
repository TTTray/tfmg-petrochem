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


/** Invisible filler that belongs to a big pump. Break any of it and the whole pump comes up. */
public class BigPumpPartBlock extends Block implements IWrenchable, IProxyHoveringInformation {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Where in the pump, see {@link PumpKind#index}. The standard one uses 0 to 17. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 74);

    /** A place in the pump next to the core; side, along and up count from the core. */
    record Spot(int side, int along, int up) {
        BlockPos at(BlockPos core, Direction flow) { return core.relative(flow, along).relative(flow.getClockWise(), side).above(up); }
    }

    public final PumpKind kind;

    public BigPumpPartBlock(PumpKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, PART); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }

    public static BlockPos core(BlockState s, BlockPos pos) { return s.getBlock() instanceof BigPumpPartBlock p ? p.kind.core(pos, s) : pos; }

    /** The corners up top are air as far as you can tell. */
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return kind.shape(kind.spot(s.getValue(PART)));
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
        Spot spot = pump.kind.spot(s.getValue(PART));
        if (!sneak && !pump.kind.bent && spot.side == 0 && spot.along != 0) { // the pipe ends
            if (c.getLevel() instanceof net.minecraft.server.level.ServerLevel level) dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock.reverseFromPump(level, core, c.getPlayer());
            return InteractionResult.SUCCESS;
        }
        UseOnContext on = new UseOnContext(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(core.getCenter(), c.getClickedFace(), core, false));
        return sneak ? pump.onSneakWrenched(state, on) : pump.onWrenched(state, on);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader level, BlockPos pos, Player player) { return new ItemStack(BigPumps.of(kind).item().get()); }
    @Override public BlockPos getInformationSource(Level level, BlockPos pos, BlockState s) { return core(s, pos); }
}
