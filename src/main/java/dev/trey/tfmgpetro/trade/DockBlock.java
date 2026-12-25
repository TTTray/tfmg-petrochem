package dev.trey.tfmgpetro.trade;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The counter of the export dock: pipes, belts and a loading arm bring what was ordered, the reward comes out. */
public class DockBlock extends TradeBlock {
    public DockBlock(Properties p) { super(p); }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new DockBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof DockBlockEntity d) d.tick(); };
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return level.getBlockEntity(p) instanceof DockBlockEntity d ? d.signal() : 0; }
}
