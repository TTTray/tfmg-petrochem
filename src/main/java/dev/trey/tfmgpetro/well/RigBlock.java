package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The rotary table of a drilling rig. The derrick round it is up to the builder; it may stand on a ship. A shaft goes through from side to side. */
public class RigBlock extends HorizontalKineticBlock implements EntityBlock {
    public RigBlock(Properties p) { super(p); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(HORIZONTAL_FACING, c.getHorizontalDirection().getOpposite()); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(HORIZONTAL_FACING).getClockWise().getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face.getAxis() == getRotationAxis(s); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new RigBlockEntity(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof RigBlockEntity r) r.tick(); }; }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return level.getBlockEntity(p) instanceof RigBlockEntity r && r.take(stack, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** Sneaking takes everything out again. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!level.isClientSide && level.getBlockEntity(p) instanceof RigBlockEntity r) { if (player.isShiftKeyDown()) r.giveBack(player); else r.toggle(player); }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!moving && !now.is(this) && !level.isClientSide && level.getBlockEntity(p) instanceof RigBlockEntity r) r.drop();
        super.onRemove(s, level, p, now, moving);
    }
}
