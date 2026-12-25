package dev.trey.tfmgpetro.trade;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Sits in a pipe like the control valve, from back to front, and opens for a redstone pulse or for money. */
public class MeterBlock extends TradeBlock {
    private static final VoxelShape Z = box(2, 2, 0, 14, 16, 16), X = box(0, 2, 2, 16, 16, 14);

    public MeterBlock(Properties p) { super(p); }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FACING).getAxis() == Direction.Axis.Z ? Z : X; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new MeterBlockEntity(p, s); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection()); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof MeterBlockEntity m) m.tick(); };
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MeterBlockEntity m) m.powered(level.hasNeighborSignal(pos));
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return level.getBlockEntity(p) instanceof MeterBlockEntity m && m.open() > 0 ? 15 : 0; }
}
