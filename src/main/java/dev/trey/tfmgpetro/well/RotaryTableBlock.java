package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Stands beside a drill string and turns it; its ring reaches round the string, the block in front of it. Shaft from behind or below. */
public class RotaryTableBlock extends HorizontalKineticBlock implements EntityBlock {
    public RotaryTableBlock(Properties p) { super(p); }

    /** To the string if there is one next to it, otherwise the way you look. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        for (Direction d : c.getNearestLookingDirections()) if (d.getAxis().isHorizontal() && DrillStringBlock.is(c.getLevel().getBlockState(c.getClickedPos().relative(d)))) return defaultBlockState().setValue(HORIZONTAL_FACING, d);
        return defaultBlockState().setValue(HORIZONTAL_FACING, c.getHorizontalDirection());
    }

    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(HORIZONTAL_FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face == s.getValue(HORIZONTAL_FACING).getOpposite(); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new RotaryTableBlockEntity(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof RotaryTableBlockEntity r) r.tick(); }; }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(p) instanceof RotaryTableBlockEntity r) player.displayClientMessage(r.status(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    /** Full once the well is through, so a piston can stop. */
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return level.getBlockEntity(p) instanceof RotaryTableBlockEntity r && r.finished() ? 15 : 0; }
}
