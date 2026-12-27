package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import dev.trey.tfmgpetro.Hands;
import dev.trey.tfmgpetro.trade.TradePanel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A small pump that measures out exact amounts. HORIZONTAL_FACING is the way it pumps, a shaft goes right across. */
public class DosingPumpBlock extends HorizontalKineticBlock implements EntityBlock {
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 14, 16);

    public DosingPumpBlock(Properties p) { super(p); }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(HORIZONTAL_FACING, c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection()); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(HORIZONTAL_FACING).getClockWise().getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face.getAxis() == getRotationAxis(s); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new DosingPumpBlockEntity(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof DosingPumpBlockEntity d) d.tick(); }; }

    /** Half a turn: what matters is which way it pumps. */
    @Override
    public BlockState getRotatedBlockState(BlockState s, Direction face) { return s.setValue(HORIZONTAL_FACING, s.getValue(HORIZONTAL_FACING).getClockWise()); }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        InteractionResult r = super.onWrenched(s, c);
        if (!c.getLevel().isClientSide) c.getLevel().invalidateCapabilities(c.getClickedPos());
        return r;
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos p, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, p, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(p) instanceof DosingPumpBlockEntity d) d.powered(level.hasNeighborSignal(p));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (Hands.busy(player)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && player.mayBuild()) TradePanel.open(sp, p);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return level.getBlockEntity(p) instanceof DosingPumpBlockEntity d && d.runs() ? 15 : 0; }
}
