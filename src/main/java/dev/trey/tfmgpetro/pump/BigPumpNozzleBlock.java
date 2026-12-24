package dev.trey.tfmgpetro.pump;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Suction or discharge: a straight length of pipe as far as Create is concerned. */
public class BigPumpNozzleBlock extends BigPumpPartBlock implements EntityBlock {
    public BigPumpNozzleBlock(PumpKind kind, Properties p) { super(kind, p); }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Nozzle(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return (l, p, st, be) -> { if (be instanceof Nozzle n) n.tick(); };
    }

    /** Same as Create's straight pipes: tell the network when something next to an open end changes. */
    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        Direction d = Direction.fromDelta(from.getX() - pos.getX(), from.getY() - pos.getY(), from.getZ() - pos.getZ());
        if (!level.isClientSide && d != null && kind.nozzleOpen(s.getValue(FACING), d)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(s, level, pos, old, moving);
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState s, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        FluidPropagator.propagateChangedPipe(level, pos, s);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!level.isClientSide && !next.is(this)) FluidPropagator.propagateChangedPipe(level, pos, s);
        super.onRemove(s, level, pos, next, moving);
    }

    public static class Nozzle extends SmartBlockEntity {
        public Nozzle(BlockPos pos, BlockState state) { super(BigPumps.NOZZLE_ENTITY.get(), pos, state); }

        @Override
        public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
            behaviours.add(new FluidTransportBehaviour(this) {
                @Override public boolean canHaveFlowToward(BlockState s, Direction d) { return s.getBlock() instanceof BigPumpNozzleBlock n && n.kind.nozzleOpen(s.getValue(FACING), d); }
            });
        }
    }
}
