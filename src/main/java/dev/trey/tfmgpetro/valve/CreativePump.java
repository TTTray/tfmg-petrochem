package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Create's mechanical pump with a motor inside that needs nothing: for building and trying things out in creative. The wrench turns it. */
public final class CreativePump extends PumpBlock {
    /** 512 mB per tick. */
    private static final float SPEED = 1024;

    public CreativePump(Properties p) { super(p); }

    @Override public BlockEntityType<? extends PumpBlockEntity> getBlockEntityType() { return Valves.CREATIVE_PUMP_ENTITY.get(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction d) { return false; }

    public static final class Entity extends PumpBlockEntity {
        public Entity(BlockPos p, BlockState s) { super(Valves.CREATIVE_PUMP_ENTITY.get(), p, s); }
        @Override public float getSpeed() { return waits ? 0 : SPEED; }
        @Override public float getTheoreticalSpeed() { return 0; } // cogwheels beside it neither turn it nor are turned
        /** It is on from the moment it is put down, so it waits until the pipes lead somewhere. Otherwise it would flood the place while one still builds. */
        @Override protected void distributePressureTo(Direction side) { waits = waits(); super.distributePressureTo(side); }
        private boolean waits() { Direction front = getBlockState().getValue(FACING); return open(front) || open(front.getOpposite()); }

        private boolean open(Direction side) {
            java.util.ArrayDeque<net.createmod.catnip.math.BlockFace> next = new java.util.ArrayDeque<>();
            java.util.Set<BlockPos> seen = new java.util.HashSet<>();
            next.add(new net.createmod.catnip.math.BlockFace(worldPosition, side));
            while (!next.isEmpty() && seen.size() < 256) {
                var f = next.poll();
                BlockPos q = f.getConnectedPos();
                if (!level.isLoaded(q)) continue;
                var pipe = com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, q);
                BlockState s = level.getBlockState(q);
                if (pipe == null || !pipe.canHaveFlowToward(s, f.getOppositeFace())) {
                    if (com.simibubi.create.content.fluids.FluidPropagator.isOpenEnd(level, f.getPos(), f.getFace())) return true;
                    continue;
                }
                if (PumpBlock.isPump(s) || !seen.add(q)) continue;
                for (Direction d : com.simibubi.create.content.fluids.FluidPropagator.getPipeConnections(s, pipe)) if (d != f.getOppositeFace()) next.add(new net.createmod.catnip.math.BlockFace(q, d));
            }
            return false;
        }

        /** Looked at now and then: a tank at the end of the line does not tell every pump. */
        private boolean waits = true;
        @Override public void tick() {
            super.tick();
            if (level.isClientSide || (level.getGameTime() + worldPosition.hashCode()) % 5 != 0) return;
            boolean now = waits();
            if (now != waits) { waits = now; updatePressureChange(); }
        }

        @Override public void initialize() {
            if (level != null && !level.isClientSide) waits = waits();
            super.initialize();
            if (level != null && !level.isClientSide) updatePressureChange();
        }
    }
}
