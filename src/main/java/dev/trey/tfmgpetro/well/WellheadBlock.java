package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The valves on top of a well. Gas leaves at the front, oil at the back; dirty water after a frack at both sides. The interface of a skid locks on by itself. A shaft from above drives its pump. */
public class WellheadBlock extends HorizontalKineticBlock implements EntityBlock, IWrenchable {
    public WellheadBlock(Properties p) { super(p); }

    @Override public Direction.Axis getRotationAxis(BlockState s) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face == Direction.UP; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new WellheadBlockEntity(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof WellheadBlockEntity w) w.tick(); }; }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!level.isClientSide && level.getBlockEntity(p) instanceof WellheadBlockEntity w) player.displayClientMessage(w.status(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!now.is(this) && level instanceof ServerLevel l) {
            if (l.getBlockEntity(p) instanceof WellheadBlockEntity w && w.field != null) Wellbook.of(l).leave(p, w.pressure, w.cracked);
            Wellbook.of(l).remove(p);
        }
        super.onRemove(s, level, p, now, moving);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return level.getBlockEntity(p) instanceof WellheadBlockEntity w ? w.signal() : 0; }
}
