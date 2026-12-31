package dev.trey.tfmgpetro.flare;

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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Invisible. A wide base is bigger than its block; this is the part its flange is in, so pipes meet the flange. Belongs to the base. */
public class FlareInletBlock extends Block implements IWrenchable, com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation {
    @Override public BlockPos getInformationSource(Level level, BlockPos pos, BlockState s) {
        var cap = FlareAccess.find(level, base(s, pos));
        return cap == null ? pos : cap.getBlockPos();
    }
    /** Towards the base. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public FlareInletBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.block(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    static BlockPos base(BlockState s, BlockPos pos) { return pos.relative(s.getValue(FACING)); }
    private static boolean belongs(BlockState base) { return base.getBlock() instanceof FlareBaseBlock && base.getValue(FlareCapBlock.WIDE); }

    /** Puts the four inlets of a wide base where there is room and takes them away from a slim one. */
    static void arrange(Level level, BlockPos base, boolean wanted) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = base.relative(d);
            if (!level.isLoaded(p)) continue;
            BlockState there = level.getBlockState(p);
            boolean mine = there.getBlock() instanceof FlareInletBlock && there.getValue(FACING) == d.getOpposite();
            if (wanted && there.canBeReplaced() && !mine) level.setBlock(p, Flares.INLET.get().defaultBlockState().setValue(FACING, d.getOpposite()), Block.UPDATE_ALL);
            else if (!wanted && mine) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (!level.isClientSide && !next.is(this) && !moving && belongs(level.getBlockState(base(s, pos)))) level.destroyBlock(base(s, pos), true);
    }

    /** No drops in creative: take the base out first, quietly. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        if (!level.isClientSide && player.isCreative() && belongs(level.getBlockState(base(s, pos)))) level.setBlock(base(s, pos), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return super.playerWillDestroy(level, pos, s, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos base = base(s, pos);
        return belongs(level.getBlockState(base)) ? level.getBlockState(base).useItemOn(stack, level, player, hand, hit.withPosition(base)) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos base = base(s, pos);
        return belongs(level.getBlockState(base)) ? level.getBlockState(base).useWithoutItem(level, player, hit.withPosition(base)) : InteractionResult.PASS;
    }

    @Override
    public boolean canConnectRedstone(BlockState s, BlockGetter level, BlockPos pos, @Nullable Direction side) {
        BlockState base = level.getBlockState(base(s, pos));
        return belongs(base) && side == s.getValue(FACING) && base.getValue(FlareBaseBlock.FACING) == s.getValue(FACING).getOpposite();
    }

    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return onBase(s, c, false); }
    @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) { return onBase(s, c, true); }

    private static InteractionResult onBase(BlockState s, UseOnContext c, boolean sneak) {
        BlockPos pos = base(s, c.getClickedPos());
        BlockState state = c.getLevel().getBlockState(pos);
        if (!belongs(state) || !(state.getBlock() instanceof FlareBaseBlock b)) return InteractionResult.PASS;
        UseOnContext on = new UseOnContext(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(pos.getCenter(), c.getClickedFace(), pos, false));
        return sneak ? b.onSneakWrenched(state, on) : b.onWrenched(state, on);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader level, BlockPos pos, Player player) { return new ItemStack(Flares.BASE_ITEM.get()); }
}
