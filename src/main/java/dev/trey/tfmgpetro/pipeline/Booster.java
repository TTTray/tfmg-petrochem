package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumpNozzleBlock;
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

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * The pump between a tank and the terminal a line starts at. Any pump on Create pipes will do; it pushes into the terminal by itself, all that is
 * done here is to find it and to say what is wrong. Looked for every few seconds and only where it is loaded, so it costs next to nothing.
 * @param rate mB per tick it brings
 */
record Booster(State state, int rate) {
    enum State {
        /** No pump. */ NONE,
        /** Too far from its tank. */ FAR,
        /** Stands higher than what it draws from. */ HIGH,
        /** Does not turn. */ STILL,
        /** Something that pushes by itself: a pumpjack, a tap, or a valve with a pump somewhere behind it. */ FED,
        OK;
        /** The better a pump is, the later it stands here. */
        boolean dry() { return this == FAR || this == HIGH; }
    }

    static final Booster NOTHING = new Booster(State.NONE, 0);
    /** Pipes between a pump and its tank: a pump pushes far but does not draw far. */
    static final int DRAWS = 5;
    private static final int LOOK = 128;
    /** What brings its oil up by its own force and may stand right at a terminal. */
    static final TagKey<Block> PUSHES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "pushes_into_pipelines"));

    private static boolean passesOn(Object be) {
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

    /** The best there is at a terminal. */
    static Booster look(ServerLevel level, BlockPos terminal) {
        BlockState t = level.getBlockState(terminal);
        if (!(t.getBlock() instanceof PipelineTerminalBlock)) return NOTHING;
        Booster best = NOTHING;
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        Map<BlockPos, Integer> seen = new HashMap<>();
        seen.put(terminal, 0);
        for (Direction d : Direction.values()) if (d != t.getValue(PipelineTerminalBlock.FACING)) best = step(level, terminal, d, todo, seen, best);
        while (!todo.isEmpty() && seen.size() < LOOK) {
            BlockPos q = todo.poll();
            var pipe = FluidPropagator.getPipe(level, q);
            if (pipe != null) for (Direction d : FluidPropagator.getPipeConnections(level.getBlockState(q), pipe)) best = step(level, q, d, todo, seen, best);
        }
        return best;
    }

    private static Booster better(Booster a, Booster b) { return b.state.ordinal() > a.state.ordinal() || b.state == a.state && b.rate > a.rate ? b : a; }

    private static Booster step(ServerLevel level, BlockPos from, Direction d, ArrayDeque<BlockPos> todo, Map<BlockPos, Integer> seen, Booster best) {
        BlockPos q = from.relative(d);
        if (seen.containsKey(q) || !level.isLoaded(q)) return best;
        BlockState s = level.getBlockState(q);
        if (s.isAir()) return best;
        var be = level.getBlockEntity(q);
        if (be instanceof PumpBlockEntity pump) {
            if (front(s) != d.getOpposite()) return best; // pumps the other way or past us
            seen.put(q, 0);
            return better(best, draws(level, q, pump));
        }
        var pipe = FluidPropagator.getPipe(level, q);
        if (pipe != null) {
            if (pipe.canHaveFlowToward(s, d.getOpposite())) { seen.put(q, 0); todo.add(q); }
            return best;
        }
        return s.is(PUSHES) && level.getBlockState(from).getBlock() instanceof PipelineTerminalBlock || passesOn(be) ? better(best, new Booster(State.FED, 0)) : best;
    }

    /** What a pump that points at the terminal has behind it. */
    private static Booster draws(ServerLevel level, BlockPos core, PumpBlockEntity pump) {
        int rate = (int) (Math.abs(pump.getSpeed()) / 2);
        Direction back = back(level.getBlockState(core));
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        Map<BlockPos, Integer> far = new HashMap<>(); // pipes from the pump up to and with this one
        far.put(core, 0);
        todo.add(core);
        boolean high = false;
        while (!todo.isEmpty() && far.size() < LOOK) {
            BlockPos q = todo.poll();
            BlockState s = level.getBlockState(q);
            var pipe = FluidPropagator.getPipe(level, q);
            for (Direction d : q.equals(core) ? java.util.List.of(back) : pipe == null ? java.util.List.<Direction>of() : FluidPropagator.getPipeConnections(s, pipe)) {
                BlockPos n = q.relative(d);
                if (far.containsKey(n) || !level.isLoaded(n)) continue;
                BlockState o = level.getBlockState(n);
                var next = FluidPropagator.getPipe(level, n);
                if (level.getBlockEntity(n) instanceof PumpBlockEntity) {
                    if (front(o) == d.getOpposite()) return done(rate); // another one hands it over
                } else if (next != null) {
                    int by = far.get(q) + (o.getBlock() instanceof BigPumpNozzleBlock ? 0 : 1);
                    if (!next.canHaveFlowToward(o, d.getOpposite()) || by > DRAWS) continue;
                    far.put(n, by);
                    todo.add(n);
                } else if (level.getCapability(Capabilities.FluidHandler.BLOCK, n, d.getOpposite()) != null || !o.isAir() && !o.getFluidState().isEmpty()) {
                    if (n.getY() >= core.getY() || passesOn(level.getBlockEntity(n))) return done(rate);
                    high = true;
                }
            }
        }
        return new Booster(high ? State.HIGH : State.FAR, rate);
    }

    private static Booster done(int rate) { return new Booster(rate > 0 ? State.OK : State.STILL, rate); }
}
