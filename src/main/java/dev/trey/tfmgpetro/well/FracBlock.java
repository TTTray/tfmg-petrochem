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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A pump head or a mixer: one block of a skid that somebody builds. A shaft goes right through, so any number stands on one line. They do nothing by themselves, a {@link InterfaceBlock} runs them. */
public class FracBlock extends HorizontalKineticBlock implements EntityBlock {
    public final boolean mixer;

    public FracBlock(Properties p, boolean mixer) {
        super(p);
        this.mixer = mixer;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(HORIZONTAL_FACING, c.getHorizontalDirection().getOpposite()); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(HORIZONTAL_FACING).getClockWise().getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face.getAxis() == getRotationAxis(s); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new FracBlockEntity(p, s); }
    @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState s, net.minecraft.world.level.block.entity.BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof FracBlockEntity f) f.tick(); }; }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(p) instanceof FracBlockEntity f) || !mixer || !stack.is(net.minecraft.tags.ItemTags.SAND)) return super.useItemOn(stack, s, level, p, player, hand, hit);
        if (!level.isClientSide) stack.consume(f.sand(stack.getCount(), false), player);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!level.isClientSide && level.getBlockEntity(p) instanceof FracBlockEntity f) player.displayClientMessage(f.status(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!moving && !now.is(this) && !level.isClientSide && level.getBlockEntity(p) instanceof FracBlockEntity f && f.sand > 0) Block.popResource(level, p, new ItemStack(net.minecraft.world.item.Items.SAND, f.sand));
        super.onRemove(s, level, p, now, moving);
    }
}
