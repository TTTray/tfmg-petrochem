package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumpNozzleBlock;
import dev.trey.tfmgpetro.unit.BigPipeBlock;
import dev.trey.tfmgpetro.valve.ControlValveBlockEntity;
import dev.trey.tfmgpetro.valve.DosingPumpBlockEntity;
import dev.trey.tfmgpetro.valve.ManifoldBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What supplies the terminal a line starts at: a tank up to so many blocks of ordinary pipe away, which the terminal draws from by itself,
 * or a pump that pushes into it. Looked for every few seconds and only where it is loaded, so it costs next to nothing.
 * @param rate mB per tick it brings
 */
record Booster(State state, int rate) {
    /** The order is saved. */
    enum State {
        /** Neither pump nor tank. */ NONE,
        /** No longer used, kept for what is saved. */ FAR, HIGH,
        /** Only a pump that does not turn. */ STILL,
        /** Something that pushes by itself: a pumpjack, a tap, or a valve with a pump somewhere behind it. */ FED,
        /** A pump that turns and pushes in. */ OK,
        /** A tank in range, drawn from without a pump. */ TANK
    }

    static final Booster NOTHING = new Booster(State.NONE, 0);
    private static final int LOOK = 256;
    /** What brings its oil up by its own force and may stand right at a terminal. */
    static final TagKey<Block> PUSHES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "pushes_into_pipelines"));

    /** The pipes on the way, from the far one back to the terminal. */
    record Way(BlockPos pipe, Direction on, @Nullable Way back) {}
    /** A tank or anything else that holds fluid, and how one gets there. @param side of it the pipe is on */
    record Tank(BlockPos at, Direction side, @Nullable Way way) {
        /** Null if it is gone, or a valve or a filter on the way does not let this fluid through. */
        @Nullable
        IFluidHandler open(ServerLevel level, FluidStack fluid) {
            for (Way w = way; w != null; w = w.back) {
                if (!level.isLoaded(w.pipe)) return null;
                var pipe = FluidPropagator.getPipe(level, w.pipe);
                if (pipe != null) { if (!pipe.canPullFluidFrom(fluid, level.getBlockState(w.pipe), w.on)) return null; }
                else if (!(level.getBlockState(w.pipe).getBlock() instanceof BigPipeBlock || level.getBlockEntity(w.pipe) instanceof PumpBlockEntity)) return null;
            }
            return level.isLoaded(at) ? level.getCapability(Capabilities.FluidHandler.BLOCK, at, side) : null;
        }
    }
    record Found(Booster booster, List<Tank> tanks) {}

    static boolean passesOn(Object be) {
        return be instanceof ControlValveBlockEntity || be instanceof ManifoldBlockEntity || be instanceof DosingPumpBlockEntity || be instanceof SorterBlockEntity || be instanceof TapBlockEntity || be instanceof dev.trey.tfmgpetro.trade.MeterBlockEntity;
    }

    private static Direction front(BlockState s) {
        if (s.getBlock() instanceof BigPumpBlock b) return b.kind.bent ? Direction.UP : s.getValue(BigPumpBlock.FACING);
        return s.hasProperty(BlockStateProperties.FACING) ? s.getValue(BlockStateProperties.FACING) : null;
    }

    private static Direction back(BlockState s) {
        if (s.getBlock() instanceof BigPumpBlock b && b.kind.bent) return s.getValue(BigPumpBlock.FACING).getCounterClockWise();
        Direction f = front(s);
        return f == null ? null : f.getOpposite();
    }

    private static final class Search {
        record Node(BlockPos at, int far, @Nullable Way way) {}
        final ServerLevel level;
        final ArrayDeque<Node> todo = new ArrayDeque<>();
        final Set<BlockPos> seen = new HashSet<>();
        final List<Tank> tanks = new ArrayList<>();
        int pump = -1;
        /** Something that pushes by itself, and a valve or meter that can be drawn through. */
        boolean fed, valve;
        Search(ServerLevel l) { level = l; }

        void step(BlockPos from, Direction d, int far, @Nullable Way way, boolean terminal) {
            BlockPos q = from.relative(d);
            if (seen.contains(q) || !level.isLoaded(q)) return;
            BlockState s = level.getBlockState(q);
            if (s.isAir() || s.getBlock() instanceof PipelineTerminalBlock || s.getBlock() instanceof TapBlock && !terminal) return;
            var be = level.getBlockEntity(q);
            int range = Config.pipelineInputRange();
            if (be instanceof PumpBlockEntity p) {
                if (front(s) != d.getOpposite()) return; // pumps the other way or past us
                seen.add(q);
                pump = Math.max(pump, (int) (Math.abs(p.getSpeed()) / 2));
                if (far < range && p.getSpeed() != 0) todo.add(new Node(q, far + 1, way)); // one that stands still is a shut valve: that is how a line is stopped
                return;
            }
            var pipe = FluidPropagator.getPipe(level, q);
            boolean big = s.getBlock() instanceof BigPipeBlock;
            if (pipe != null || big) {
                if (big ? !s.getValue(BigPipeBlock.ARM.get(d.getOpposite())) : !pipe.canHaveFlowToward(s, d.getOpposite())) return;
                int by = far + (s.getBlock() instanceof BigPumpNozzleBlock ? 0 : 1);
                if (by > range) return;
                seen.add(q);
                todo.add(new Node(q, by, way));
            } else if (s.is(PUSHES)) fed |= terminal;
            else if (level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite()) != null) {
                if (be instanceof TapBlockEntity || be instanceof SorterBlockEntity) return; // they only take from a line
                valve |= passesOn(be);
                tanks.add(new Tank(q.immutable(), d.getOpposite(), way));
            }
        }
    }

    /** All there is at a terminal. */
    static Found look(ServerLevel level, BlockPos terminal) {
        BlockState t = level.getBlockState(terminal);
        if (!(t.getBlock() instanceof PipelineTerminalBlock)) return new Found(NOTHING, List.of());
        Search x = new Search(level);
        x.seen.add(terminal);
        for (Direction d : Direction.values()) if (d != t.getValue(PipelineTerminalBlock.FACING)) x.step(terminal, d, 0, null, true);
        while (!x.todo.isEmpty() && x.seen.size() < LOOK) {
            var n = x.todo.poll();
            BlockState s = level.getBlockState(n.at());
            var pipe = FluidPropagator.getPipe(level, n.at());
            List<Direction> out = new ArrayList<>();
            if (level.getBlockEntity(n.at()) instanceof PumpBlockEntity) out.add(back(s));
            else if (pipe != null) out.addAll(FluidPropagator.getPipeConnections(s, pipe));
            else if (s.getBlock() instanceof BigPipeBlock) for (Direction d : Direction.values()) if (s.getValue(BigPipeBlock.ARM.get(d))) out.add(d);
            for (Direction d : out) if (d != null) x.step(n.at(), d, n.far(), new Way(n.at(), d, n.way()), false);
        }
        // through a valve or meter as much as ever; its own settings hold it back
        int own = x.valve ? PipelineData.ITS_OWN : Config.pipelineInputRate();
        Booster b = x.pump > 0 ? new Booster(State.OK, x.tanks.isEmpty() ? x.pump : Math.max(x.pump, own))
                : x.fed ? new Booster(State.FED, 0) : !x.tanks.isEmpty() ? new Booster(State.TANK, own) : x.pump == 0 ? new Booster(State.STILL, 0) : NOTHING;
        return new Found(b, x.tanks);
    }
}
