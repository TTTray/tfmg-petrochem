package dev.trey.tfmgpetro.pump;

import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A bearing housing: carries the shaft from the core to the side of the pump. */
public class BigPumpShaftBlock extends BigPumpPartBlock implements EntityBlock, IRotate {
    public BigPumpShaftBlock(PumpKind kind, Properties p) { super(kind, p); }

    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState s, Direction face) {
        // The middle one of the large pump hands the turn down to the core.
        return face.getAxis() == getRotationAxis(s) || kind.shaftUp > 0 && face == Direction.DOWN && kind.spot(s.getValue(PART)).side() == 0;
    }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return BigPumpBlock.shaftAxis(s.getValue(FACING)); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new KineticBlockEntity(BigPumps.SHAFT_ENTITY.get(), p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return (l, p, st, be) -> { if (be instanceof KineticBlockEntity k) k.tick(); };
    }
}
