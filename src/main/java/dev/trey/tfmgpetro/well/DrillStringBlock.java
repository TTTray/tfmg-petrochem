package dev.trey.tfmgpetro.well;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Drill stem and drill head. A column of them hangs together, so whatever pushes the top, a mechanical piston for example, moves all
 * of it. It stays in the ground as the pipe of the well: TFMG's pumpjack takes it for its industrial pipe, by tag.
 */
public class DrillStringBlock extends Block {
    /** Only while it moves: then it is drawn turning, see client/DrillStringRenderer. */
    public static final BooleanProperty TURNING = BooleanProperty.create("turning");
    private static final VoxelShape STEM = box(4, 0, 4, 12, 16, 12), HEAD = box(1, 0, 1, 15, 16, 15);
    public final boolean head;

    public DrillStringBlock(Properties p, boolean head) {
        super(p);
        this.head = head;
        registerDefaultState(defaultBlockState().setValue(TURNING, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(TURNING); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return head ? HEAD : STEM; }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(TURNING) ? RenderShape.INVISIBLE : RenderShape.MODEL; }
    /** Back in the world it stands still. */
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) { return s.setValue(TURNING, false); }

    @Override
    protected void onPlace(BlockState s, net.minecraft.world.level.Level level, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, level, p, old, moving);
        if (!level.isClientSide && s.getValue(TURNING)) level.setBlock(p, s.setValue(TURNING, false), UPDATE_ALL);
    }

    /** A stem clicked onto a string goes on top of it, wherever it was clicked. Sneak to put one beside it. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState s, net.minecraft.world.level.Level level, BlockPos p, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (stack.is(Wells.WELLHEAD_ITEM.get()) && player.mayBuild() && dev.trey.tfmgpetro.arm.Ports.where(level, p) == null) {
            if (!level.isClientSide) cap(stack, level, p, player);
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem b) || !(b.getBlock() instanceof DrillStringBlock d) || d.head || !player.mayBuild()) return super.useItemOn(stack, s, level, p, player, hand, hit);
        BlockPos top = p;
        while (is(level.getBlockState(top)) && top.getY() - p.getY() < 96) top = top.above();
        if (!level.getBlockState(top).canBeReplaced() || !level.isInWorldBounds(top)) {
            if (level.isClientSide) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.drill.no_room").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            level.setBlock(top, d.defaultBlockState(), UPDATE_ALL);
            stack.consume(1, player);
            level.playSound(null, top, net.minecraft.sounds.SoundEvents.NETHERITE_BLOCK_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A Wellhead clicked onto a string that is through goes where it comes out of the ground, and the stems above that come back. */
    static void cap(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level level, BlockPos p, net.minecraft.world.entity.player.Player player) {
        BlockPos low = p, top = p;
        while (is(level.getBlockState(low.below())) || level.getBlockState(low.below()).is(Wells.CASING.get())) low = low.below();
        while (is(level.getBlockState(top.above()))) top = top.above();
        if (!Wells.isDeposit(level.getBlockState(low.below()))) { player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.drill.not_through").withStyle(net.minecraft.ChatFormatting.YELLOW), true); return; }
        BlockPos at = top;
        while (at.getY() > low.getY() && !inGround(level, at)) at = at.below();
        at = at.above();
        if (at.getY() > top.getY() && !level.getBlockState(at).canBeReplaced()) { player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.drill.no_room").withStyle(net.minecraft.ChatFormatting.YELLOW), true); return; }
        for (BlockPos q = top; q.getY() >= at.getY(); q = q.below()) {
            net.minecraft.world.item.ItemStack back = new net.minecraft.world.item.ItemStack(level.getBlockState(q).getBlock());
            level.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), UPDATE_ALL);
            if (!player.hasInfiniteMaterials()) player.getInventory().placeItemBackInInventory(back);
        }
        level.setBlock(at, Wells.WELLHEAD.get().defaultBlockState().setValue(WellheadBlock.HORIZONTAL_FACING, player.getDirection().getOpposite()), UPDATE_ALL);
        stack.consume(1, player);
        level.playSound(null, at, net.minecraft.sounds.SoundEvents.NETHERITE_BLOCK_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.8F);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.drill.capped").withStyle(net.minecraft.ChatFormatting.GREEN), true);
    }
    /** At least three sides of it are filled. */
    private static boolean inGround(net.minecraft.world.level.Level level, BlockPos p) {
        int n = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(p.relative(d)).isCollisionShapeFullBlock(level, p.relative(d))) n++;
        return n >= 3;
    }

    /** Part of a drill string, TFMG's own pipe too. */
    static boolean is(BlockState s) { return s.is(Wells.STRING); }
}
