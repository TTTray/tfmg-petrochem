package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.PumpKind;
import net.minecraft.world.level.block.Block;
import dev.trey.tfmgpetro.steel.Dyeable;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every pipeline of a dimension. The pipe blocks are only for show: what is connected to what, and all the oil, live here,
 * so a line works no matter which of its chunks are loaded. Pipes report being placed and broken, which always happens in
 * a loaded chunk, so the route never has to be searched for in the world. Once a second each line moves its oil by plain
 * arithmetic.
 */
public final class PipelineData extends SavedData {
    static final int PERIOD = 20, BUFFER = 128_000, PER_BLOCK = 2000;
    /** So far the pump at the sending terminal gets on its own at its full rate; beyond that it is slower, never nothing. */
    static final int UNAIDED = 750;
    /** What a pumpjack or a tap beside a terminal counts as. */
    static final int ITS_OWN = 512;

    /** What an end of a run is screwed to. kind: 0 nothing, 1 terminal, 2 a pump's suction, 3 a pump's discharge. */
    record Joint(int kind, long pos) {
        static final Joint NONE = new Joint(0, 0);
    }

    /** An unbroken row of pipe blocks, in order. */
    static final class Run {
        final LongArrayList pipes = new LongArrayList();
        Joint first = Joint.NONE, last = Joint.NONE;

        void reverse() {
            Collections.reverse(pipes);
            Joint j = first;
            first = last;
            last = j;
        }
    }

    /** Oil on its way: gets there at {@code due}. */
    private static final class Batch {
        long due;
        int amount;
        final FluidStack fluid;
        Batch(long due, int amount, FluidStack fluid) { this.due = due; this.amount = amount; this.fluid = fluid; }
    }

    /** A complete line from one terminal through its pumps to the other. */
    static final class Line {
        final long start, end;
        int length;
        List<Long> pumps = new ArrayList<>();
        /** False while a pipe is missing. The oil in it waits for the repair. */
        boolean whole;
        /** What waits at the start, and at the end. The same, unless the line carries several one after the other. */
        FluidStack fluid = FluidStack.EMPTY, endFluid = FluidStack.EMPTY;
        /** Ends in a sorting valve, as far as anybody has seen. */
        boolean mixed;
        /** Nothing has ever gone in, so it may still turn to the end that gets a full tank. */
        boolean free;
        int atStart, atEnd, moved, tapped;
        final ArrayDeque<Batch> moving = new ArrayDeque<>();
        final Set<ChunkPos> kept = new HashSet<>();

        Line(long start, long end) { this.start = start; this.end = end; }

        int inPipe() { return moving.stream().mapToInt(b -> b.amount).sum(); }
        long capacity() { return Math.max(8000L, (long) length * PER_BLOCK); }
        boolean empty() { return atStart == 0 && atEnd == 0 && moving.isEmpty(); }
        int pumpsNeeded() { return Math.max(1, (length + Config.pipelineBlocksPerPump() - 1) / Config.pipelineBlocksPerPump()); }

        int fill(FluidStack in, boolean execute) {
            boolean free = empty() || mixed && atStart == 0;
            if (in.isEmpty() || !free && !FluidStack.isSameFluidSameComponents(fluid, in)) return 0;
            int n = Math.min(in.getAmount(), BUFFER - atStart);
            if (execute && n > 0) {
                if (free) fluid = in.copyWithAmount(1);
                atStart += n;
            }
            return n;
        }

        FluidStack drain(int most, boolean execute) {
            int n = Math.min(most, atEnd);
            if (n <= 0) return FluidStack.EMPTY;
            FluidStack out = endFluid.copyWithAmount(n);
            if (execute) atEnd -= n;
            return out;
        }

        /** Takes over the oil of the same line running the other way: what had just left is now nearly there. */
        void turnAround(Line old, long now, int length) {
            fluid = old.atEnd > 0 || old.empty() ? old.endFluid : old.fluid;
            endFluid = old.fluid;
            atStart = old.atEnd;
            atEnd = old.atStart;
            long travel = (long) (length * 20.0 / Config.pipelineSpeed());
            for (Batch b : old.moving) moving.addFirst(new Batch(now + travel - Math.clamp(b.due - now, 0, travel), b.amount, b.fluid));
        }

        List<String> contents(long now, int pieces) {
            String[] out = new String[pieces];
            java.util.Arrays.fill(out, "");
            double travel = Math.max(1, length * 20.0 / Config.pipelineSpeed());
            for (Batch b : moving) {
                String id = name(b.fluid);
                // A batch is what went in during one second, so it is that long.
                int to = Math.clamp((int) ((1 - (b.due - now) / travel) * pieces), 0, pieces - 1), from = Math.clamp((int) ((1 - (b.due - now + PERIOD) / travel) * pieces), 0, to);
                for (int i = from; i <= to; i++) out[i] = id;
            }
            if (atStart > 0) out[0] = name(fluid);
            if (atEnd > 0) out[pieces - 1] = name(endFluid);
            return List.of(out);
        }

        private static String name(FluidStack f) { return net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid()).toString(); }

        /** One second of pumping at {@code flow} mB per tick. */
        void move(long now, int flow) {
            tapped = 0;
            if (flow <= 0) {
                for (Batch b : moving) b.due += PERIOD; // no pressure, nothing moves
                moved = 0;
                return;
            }
            while (!moving.isEmpty() && moving.peek().due <= now && atEnd < BUFFER) {
                Batch b = moving.peek();
                // Another fluid has to wait until the one before it has gone.
                if (atEnd > 0 && !FluidStack.isSameFluidSameComponents(endFluid, b.fluid)) break;
                endFluid = b.fluid;
                int n = Math.min(b.amount, BUFFER - atEnd);
                atEnd += n;
                b.amount -= n;
                if (b.amount == 0) moving.poll();
            }
            int n = (int) Math.min(Math.min((long) flow * PERIOD, atStart), Math.max(0, capacity() - inPipe()));
            if (n > 0) {
                atStart -= n;
                moving.add(new Batch(now + (long) (length * 20.0 / Config.pipelineSpeed()), n, fluid));
            }
            moved = n;
        }
    }

    private final List<Run> runs = new ArrayList<>();
    private final Long2ObjectOpenHashMap<Run> byPipe = new Long2ObjectOpenHashMap<>();
    /** In the order they were placed. */
    private final Set<Long> terminals = new java.util.LinkedHashSet<>();
    /** Those of them that are taps: a branch line may start there, but none ends there. */
    private final Set<Long> taps = new HashSet<>();
    /** Terminals from before 0.8.61. With pumps on their line they take straight from the tank beside them, as they always did. */
    private final Set<Long> old = new HashSet<>();
    /** What was last seen to supply a terminal, and the tanks it can draw from; those are worked out again after loading. */
    private final Map<Long, Booster> boosters = new HashMap<>();
    private final Map<Long, List<Booster.Tank>> tanks = new HashMap<>();
    /** Pressure a receiving terminal puts into Create pipes; worked out again after loading. */
    private final Map<Long, dev.trey.tfmgpetro.valve.Push.Side[]> outlets = new HashMap<>();
    /** Terminals with a redstone signal: their line stands still. */
    private final Set<Long> held = new HashSet<>();
    /** Terminals the control room has stopped. */
    private final Set<Long> stopped = new HashSet<>();
    /** Which run is bolted to what, from the last time the lines were worked out. */
    private Map<Joint, Run> bolted = Map.of();
    /** Sending terminals told not to keep their chunks loaded. */
    private final Set<Long> asleep = new HashSet<>();
    private final Map<Long, Line> lineAt = new HashMap<>();
    final List<Line> lines = new ArrayList<>();
    /** mB per tick each pump gave when its chunk was last loaded. */
    private final Map<Long, Integer> pumpFlow = new HashMap<>();
    /** Pumps other than the standard one, so their size is known without loading them. */
    private final Map<Long, PumpKind> pumpKind = new HashMap<>();
    /** Colour to give pipes in unloaded chunks. */
    private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap unpainted = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
    private boolean changed = true;
    /** Time of the last step. */
    long clock;
    /** The self-test runs in chunks that do not tick. */
    static boolean testing;

    public static PipelineData of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(PipelineData::new, PipelineData::load), "tfmgpetro_pipelines");
    }

    // -- the route -----------------------------------------------------------------------------------------------------
    boolean isPipe(BlockPos p) { return byPipe.containsKey(p.asLong()); }

    void add(BlockPos p) {
        if (isPipe(p)) return;
        Run r = new Run();
        r.pipes.add(p.asLong());
        runs.add(r);
        byPipe.put(p.asLong(), r);
        touch();
    }

    /** How many more pipes this one can take: a line has no branches. */
    boolean canJoin(BlockPos p) {
        Run r = byPipe.get(p.asLong());
        if (r == null) return false;
        if (r.pipes.size() == 1) return r.first.kind == 0 || r.last.kind == 0;
        return r.pipes.getLong(0) == p.asLong() && r.first.kind == 0 || r.pipes.getLong(r.pipes.size() - 1) == p.asLong() && r.last.kind == 0;
    }

    boolean joined(BlockPos a, BlockPos b) {
        Run r = byPipe.get(a.asLong());
        if (r == null || r != byPipe.get(b.asLong())) return false;
        int i = r.pipes.indexOf(a.asLong());
        return i > 0 && r.pipes.getLong(i - 1) == b.asLong() || i + 1 < r.pipes.size() && r.pipes.getLong(i + 1) == b.asLong();
    }

    /** Connects two neighbouring pipe ends. No loops, and nothing that would need a third connection. */
    boolean join(BlockPos a, BlockPos b) {
        Run x = byPipe.get(a.asLong()), y = byPipe.get(b.asLong());
        if (x == null || y == null || x == y || !canJoin(a) || !canJoin(b)) return false;
        if (x.pipes.getLong(x.pipes.size() - 1) != a.asLong() || x.last.kind != 0) x.reverse();
        if (y.pipes.getLong(0) != b.asLong() || y.first.kind != 0) y.reverse();
        for (long p : y.pipes) byPipe.put(p, x);
        x.pipes.addAll(y.pipes);
        x.last = y.last;
        runs.remove(y);
        touch();
        return true;
    }

    /** Takes a pipe out; what is left on either side becomes its own run. */
    void remove(BlockPos p) {
        unpainted.remove(p.asLong());
        Run r = byPipe.remove(p.asLong());
        if (r == null) return;
        int i = r.pipes.indexOf(p.asLong());
        split(r, i, i + 1);
    }

    void separate(BlockPos a, BlockPos b) {
        if (!joined(a, b)) return;
        Run r = byPipe.get(a.asLong());
        int cut = Math.max(r.pipes.indexOf(a.asLong()), r.pipes.indexOf(b.asLong()));
        split(r, cut, cut);
    }

    private void split(Run r, int headEnd, int tailStart) {
        runs.remove(r);
        Run head = new Run(), tail = new Run();
        head.pipes.addAll(r.pipes.subList(0, headEnd));
        tail.pipes.addAll(r.pipes.subList(tailStart, r.pipes.size()));
        head.first = r.first;
        tail.last = r.last;
        for (Run part : new Run[]{head, tail}) if (!part.pipes.isEmpty()) {
            runs.add(part);
            for (long p : part.pipes) byPipe.put(p, part);
        }
        touch();
    }

    /** Keep the last known joint when a click refreshes a pipe at the edge of the loaded chunks. */
    Joint savedJoint(BlockPos p, Direction d) {
        Run r = byPipe.get(p.asLong());
        if (r != null) {
            if (r.first.kind != 0 && r.pipes.getLong(0) == p.asLong() && toward(p, r.first, d)) return r.first;
            if (r.last.kind != 0 && r.pipes.getLong(r.pipes.size() - 1) == p.asLong() && toward(p, r.last, d)) return r.last;
        }
        return Joint.NONE;
    }

    /** What the end pipes are bolted to; asked for by the pipe block when a neighbour of an end changes. */
    void joints(BlockPos p, List<Joint> found) {
        Run r = byPipe.get(p.asLong());
        if (r == null) return;
        Joint one = found.isEmpty() ? Joint.NONE : found.get(0), two = found.size() < 2 ? Joint.NONE : found.get(1);
        Joint oldFirst = r.first, oldLast = r.last;
        if (r.pipes.size() == 1) { r.first = one; r.last = two; }
        else if (r.pipes.getLong(0) == p.asLong()) r.first = one;
        else if (r.pipes.getLong(r.pipes.size() - 1) == p.asLong()) r.last = one;
        if (!oldFirst.equals(r.first) || !oldLast.equals(r.last)) touch();
    }

    /** The ends of the run this pipe is in that are not bolted to anything, nearest first. */
    List<BlockPos> openEnds(BlockPos p) {
        Run r = byPipe.get(p.asLong());
        List<BlockPos> out = new ArrayList<>();
        if (r == null) return out;
        BlockPos a = BlockPos.of(r.pipes.getLong(0)), b = BlockPos.of(r.pipes.getLong(r.pipes.size() - 1));
        if (canJoin(a)) out.add(a);
        if (!a.equals(b) && canJoin(b)) out.add(b);
        out.sort(java.util.Comparator.comparingDouble(e -> e.distSqr(p)));
        return out;
    }

    /** A line as far as it hangs together, through its pumps: its free pipe ends, the terminals bolted to it and the pumps with no pipe beyond. */
    record Chain(List<BlockPos> open, List<BlockPos> terminals, List<Joint> pumps) {}

    /** Only for a click. First it forgets what is no longer there, where one can see, so nothing stale keeps an end taken. */
    Chain chain(ServerLevel level, BlockPos pipe) {
        Chain c = new Chain(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        Set<Run> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(pipe));
        while (!todo.isEmpty()) {
            BlockPos at = todo.poll();
            Run r = byPipe.get(at.asLong());
            if (r == null || seen.contains(r)) continue;
            for (long q : r.pipes.toLongArray()) {
                BlockPos p = BlockPos.of(q);
                if (level.isLoaded(p) && !Pipelines.isPipe(level.getBlockState(p).getBlock())) remove(p);
            }
            if ((r = byPipe.get(at.asLong())) == null) continue;
            for (long q : new long[]{r.pipes.getLong(0), r.pipes.getLong(r.pipes.size() - 1)}) if (level.isLoaded(BlockPos.of(q))) PipelineBlock.refresh(level, BlockPos.of(q));
            seen.add(r);
            for (int i = 0; i < 2; i++) {
                Joint j = i == 0 ? r.first : r.last;
                BlockPos end = BlockPos.of(r.pipes.getLong(i == 0 ? 0 : r.pipes.size() - 1));
                if (j.kind == 0) { if (canJoin(end) && !c.open.contains(end)) c.open.add(end); }
                else if (j.kind == 1) c.terminals.add(BlockPos.of(j.pos));
                else {
                    Joint other = new Joint(5 - j.kind, j.pos);
                    BlockPos next = null;
                    for (Run x : runs) {
                        if (x.first.equals(other)) next = BlockPos.of(x.pipes.getLong(0));
                        if (x.last.equals(other)) next = BlockPos.of(x.pipes.getLong(x.pipes.size() - 1));
                    }
                    if (next == null) c.pumps.add(j); else todo.add(next);
                }
            }
        }
        c.open.sort(java.util.Comparator.comparingDouble(e -> e.distSqr(pipe)));
        return c;
    }

    /** What a sneaking wrench takes away. */
    List<BlockPos> stretch(BlockPos p, int most) {
        Run r = byPipe.get(p.asLong());
        List<BlockPos> out = new ArrayList<>();
        if (r == null) return List.of(p);
        if (r.pipes.size() > 1) {
            int i = r.pipes.indexOf(p.asLong()), last = r.pipes.size() - 1;
            boolean up = r.last.kind == 0 && (r.first.kind != 0 || last - i <= i);
            if (r.first.kind != 0 && r.last.kind != 0) return List.of(p); // in the middle of a finished line only the one you hit
            for (int k = i; k >= 0 && k <= last && out.size() < most; k += up ? 1 : -1) out.add(BlockPos.of(r.pipes.getLong(k)));
            java.util.Collections.reverse(out);
            return out;
        }
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(p));
        Set<BlockPos> seen = new HashSet<>(todo);
        while (!todo.isEmpty() && out.size() < 512) {
            BlockPos at = todo.poll();
            out.add(at);
            for (Direction d : Direction.values()) {
                Run n = byPipe.get(at.relative(d).asLong());
                if (n != null && n.pipes.size() == 1 && n.first.kind == 0 && n.last.kind == 0 && seen.add(at.relative(d))) todo.add(at.relative(d));
            }
        }
        return out;
    }

    /**
     * Joins pipes that lie next to each other but were never connected: from version 0.7.0, a building wand or a schematic.
     * Walks from a pipe both ways, straight on where it can, and only through loaded chunks.
     */
    static void repair(ServerLevel level, BlockPos from) {
        PipelineData data = of(level);
        for (Direction first : Direction.values()) {
            BlockPos p = from;
            Direction ahead = first;
            for (int guard = 0; guard < 4096 && level.isLoaded(p) && Pipelines.isPipe(level.getBlockState(p).getBlock()); guard++) {
                data.add(p);
                Direction next = null;
                List<Direction> order = new ArrayList<>(List.of(ahead));
                if (guard > 0) for (Direction d : Direction.values()) if (d != ahead && d != ahead.getOpposite()) order.add(d);
                for (Direction d : order) if (data.joined(p, p.relative(d))) next = d;
                if (next == null) {
                    PipelineBlock.refresh(level, p); // bolted to something?
                    for (Direction d : order) {
                        BlockPos n = p.relative(d);
                        if (next != null || !level.isLoaded(n) || !Pipelines.isPipe(level.getBlockState(n).getBlock())) continue;
                        data.add(n);
                        if (!data.join(p, n)) continue;
                        PipelineBlock.refresh(level, p);
                        PipelineBlock.refresh(level, n);
                        next = d;
                    }
                }
                if (next == null) break;
                ahead = next;
                p = p.relative(next);
            }
        }
    }

    /** Colours a section, up to the next pump or terminal on either side. @return false if there was nothing to do */
    boolean paint(ServerLevel level, BlockPos pos, int color) {
        Run r = byPipe.get(pos.asLong());
        long[] pipes = r == null ? new long[]{pos.asLong()} : r.pipes.toLongArray();
        boolean did = false;
        for (long p : pipes) {
            BlockPos at = BlockPos.of(p);
            if (level.isLoaded(at)) {
                unpainted.remove(p);
                did |= paintOne(level, at, color);
                for (Direction d : Direction.Plane.HORIZONTAL) { // and the taps on it
                    BlockState t = level.isLoaded(at.relative(d)) ? level.getBlockState(at.relative(d)) : null;
                    if (t != null && t.getBlock() instanceof TapBlock && t.getValue(TapBlock.FACING) == d) did |= level.setBlock(at.relative(d), t.setValue(Dyeable.COLOR, color), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            } else unpainted.put(p, color);
        }
        setDirty();
        return did;
    }

    private static boolean paintOne(ServerLevel level, BlockPos at, int color) {
        BlockState s = level.getBlockState(at);
        if (!Pipelines.isPipe(s.getBlock()) || s.getValue(Dyeable.COLOR) == color) return false;
        return level.setBlock(at, s.setValue(Dyeable.COLOR, color), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Pipes that were out of sight when their section was dyed. */
    private void paintLoaded(ServerLevel level) {
        if (unpainted.isEmpty()) return;
        Set<Long> chunks = new HashSet<>();
        for (long p : unpainted.keySet()) chunks.add(ChunkPos.asLong(BlockPos.getX(p) >> 4, BlockPos.getZ(p) >> 4));
        chunks.removeIf(c -> !level.hasChunk(ChunkPos.getX(c), ChunkPos.getZ(c)));
        if (chunks.isEmpty()) return;
        unpainted.long2IntEntrySet().removeIf(e -> {
            BlockPos at = BlockPos.of(e.getLongKey());
            if (!chunks.contains(ChunkPos.asLong(at)) || !level.isLoaded(at)) return false;
            paintOne(level, at, e.getIntValue());
            return true;
        });
        setDirty();
    }

    /** Looks again what every pipe of the line stands on or hangs from, where it is loaded. For lines built by an older version. */
    void support(ServerLevel level, Line l) {
        for (Run r : runs) {
            if (!belongs(r, l)) continue;
            for (long p : r.pipes.toLongArray()) if (level.isLoaded(BlockPos.of(p))) PipelineBlock.refresh(level, BlockPos.of(p));
        }
    }

    private static boolean belongs(Run r, Line l) {
        for (Joint j : List.of(r.first, r.last)) if (j.kind != 0 && (j.pos == l.start || j.pos == l.end || l.pumps.contains(j.pos))) return true;
        return false;
    }

    /** Repairs a whole line from its terminal, through its pumps. */
    static void repairLine(ServerLevel level, BlockPos terminal, Direction ahead) {
        BlockPos p = terminal.relative(ahead);
        for (int guard = 0; guard < 200 && level.isLoaded(p) && Pipelines.isPipe(level.getBlockState(p).getBlock()); guard++) {
            repair(level, p);
            Run r = of(level).byPipe.get(p.asLong());
            boolean here = r.pipes.getLong(0) == p.asLong();
            BlockPos end = BlockPos.of(here ? r.pipes.getLong(r.pipes.size() - 1) : r.pipes.getLong(0));
            PipelineBlock.refresh(level, p);
            if (!level.isLoaded(end)) return;
            PipelineBlock.refresh(level, end);
            BlockPos beyond = null;
            for (Direction d : Direction.values()) {
                if (!level.isLoaded(end.relative(d))) continue;
                Joint j = Pipelines.jointAt(level, end.relative(d), d);
                if (j.kind < 2 || d == ahead.getOpposite() && r.pipes.size() == 1) continue;
                beyond = BlockPos.of(j.pos).relative(d, of(level).kindOf(j.pos).front + 1);
                ahead = d;
            }
            if (beyond == null) return;
            p = beyond;
        }
    }

    void addTerminal(BlockPos p) { if (terminals.add(p.asLong())) touch(); }

    /** One that stands in the world but was never reported: from version 0.7.0. */
    void findTerminal(BlockPos p) {
        if (!terminals.contains(p.asLong())) old.add(p.asLong());
        addTerminal(p);
    }

    /** @return whether it is news */
    boolean addTap(BlockPos p) {
        if (!taps.add(p.asLong())) return false;
        addTerminal(p);
        return true;
    }

    boolean isOld(BlockPos terminal) { return old.contains(terminal.asLong()); }
    /** Self-test only: as if it had been there before. */
    void makeOld(BlockPos terminal) { old.add(terminal.asLong()); }
    boolean isTap(long terminal) { return taps.contains(terminal); }

    /** What feeds this terminal. An old one and a tap need nothing. */
    Booster booster(BlockPos terminal) {
        return isOld(terminal) || isTap(terminal.asLong()) ? FED : boosters.getOrDefault(terminal.asLong(), Booster.NOTHING);
    }
    private static final Booster FED = new Booster(Booster.State.FED, 0);

    /** Looks for pump and tanks again. */
    void lookForBooster(ServerLevel level, BlockPos terminal) {
        if (isTap(terminal.asLong())) return;
        Booster.Found now = Booster.look(level, terminal);
        tanks.put(terminal.asLong(), now.tanks());
        if (!now.booster().equals(boosters.put(terminal.asLong(), now.booster()))) setDirty();
    }

    void removeTerminal(ServerLevel level, BlockPos p) {
        asleep.remove(p.asLong());
        held.remove(p.asLong());
        stopped.remove(p.asLong());
        taps.remove(p.asLong());
        old.remove(p.asLong());
        boosters.remove(p.asLong());
        tanks.remove(p.asLong());
        outlets.remove(p.asLong());
        for (Run r : runs) { // nothing stays bolted to what is gone, whether or not the pipe beside it heard of it
            if (r.first.kind == 1 && r.first.pos == p.asLong()) r.first = Joint.NONE;
            if (r.last.kind == 1 && r.last.pos == p.asLong()) r.last = Joint.NONE;
        }
        if (!terminals.remove(p.asLong())) return;
        lines.removeIf(l -> {
            boolean mine = l.start == p.asLong() || l.end == p.asLong();
            if (mine) keepLoaded(level, l, false);
            return mine;
        });
        touch();
    }

    private void touch() {
        changed = true;
        setDirty();
    }

    void sawPump(BlockPos core, PumpKind kind) {
        if (kindOf(core.asLong()) == kind) return;
        pumpKind.put(core.asLong(), kind);
        touch();
    }

    private PumpKind kindOf(long core) { return pumpKind.getOrDefault(core, PumpKind.STANDARD); }

    /** Blocks of pipeline its pumps can push through together. */
    long reach(Line l) { return l.pumps.stream().mapToLong(p -> kindOf(p).pipeline()).sum(); }

    /** Follows runs and pumps from each terminal. Works on a handful of runs, not on thousands of pipes. */
    private void solve(ServerLevel level) {
        changed = false;
        lineAt.clear();
        for (Line l : lines) l.whole = false;
        Map<Joint, Run> at = new HashMap<>();
        for (Run r : runs) {
            if (r.first.kind != 0) at.put(r.first, r);
            if (r.last.kind != 0) at.put(r.last, r);
        }
        bolted = at;
        for (long t : terminals) {
            Joint from = new Joint(1, t);
            List<Long> pumps = new ArrayList<>();
            int length = 0;
            for (int guard = 0; guard < 1000; guard++) {
                Run r = at.get(from);
                if (r == null) break;
                length += r.pipes.size();
                Joint to = r.first.equals(from) ? r.last : r.first;
                if (to.kind == 1 && taps.contains(to.pos)) break; // nothing can be pushed into a tap from its open end
                if (to.kind == 1 && to.pos != t) {
                    // The pumps on the line say which way it flows, without any the one that pushes into one of the two terminals.
                    if (!pumps.isEmpty() || leads(level, t, to.pos)) complete(level, t, to.pos, length, pumps);
                    break;
                }
                if (to.kind != 2) break; // nothing there, or a pump facing the wrong way
                pumps.add(to.pos);
                length += kindOf(to.pos).length();
                from = new Joint(3, to.pos);
            }
        }
        // A broken line keeps its oil as long as both terminals stand.
        for (Line l : lines) {
            lineAt.putIfAbsent(l.start, l);
            lineAt.putIfAbsent(l.end, l);
            if (!l.whole) keepLoaded(level, l, false);
        }
        lines.removeIf(l -> !l.whole && l.empty());
        lineAt.values().removeIf(l -> !lines.contains(l));
    }

    /**
     * Which end of a line without pumps sends. A pump that pushes into one end decides. Else a line that has had oil in it stays as it is,
     * or as a wrench left it, so nothing is ever pumped back; a line that never had any goes from the end that finds a full tank,
     * and if both or neither do, from the terminal that was placed first.
     */
    private boolean leads(ServerLevel level, long a, long b) {
        for (long t : new long[]{a, b}) if (level.isLoaded(BlockPos.of(t))) lookForBooster(level, BlockPos.of(t));
        if (pushed(a) != pushed(b)) return pushed(a);
        Line now = null;
        for (Line l : lines) if (l.start == a && l.end == b || l.start == b && l.end == a) now = l;
        if (now != null && !now.free) return now.start == a;
        boolean wa = wet(level, a), wb = wet(level, b);
        if (wa != wb) return wa;
        if (now != null) return now.start == a;
        for (long t : terminals) if (t == a || t == b) return t == a;
        return a < b;
    }

    /** Whether something pushes into a terminal by force. */
    boolean pushed(long terminal) {
        Booster b = boosters.get(terminal);
        return taps.contains(terminal) || b != null && (b.state() == Booster.State.OK || b.state() == Booster.State.FED);
    }

    private boolean wet(ServerLevel level, long terminal) {
        for (Booster.Tank t : tanks.getOrDefault(terminal, List.of()))
            if (t.open(level, FluidStack.EMPTY) instanceof IFluidHandler h) {
                FluidStack f = h.drain(1, FluidAction.SIMULATE);
                if (!f.isEmpty() && t.open(level, f) != null) return true;
            }
        return false;
    }

    /** Turns a line without pumps round, by wrench. */
    void turn(ServerLevel level, Line l) {
        Line n = new Line(l.end, l.start);
        n.length = l.length;
        n.whole = l.whole;
        n.mixed = l.mixed;
        n.turnAround(l, clock, l.length);
        keepLoaded(level, l, false);
        lines.set(lines.indexOf(l), n);
        if (asleep.remove(l.start)) asleep.add(n.start); // switched off stays switched off
        lineAt.put(n.start, n);
        lineAt.put(n.end, n);
        touch();
    }

    /** The pump found at the sending terminal, also for one of the old kind that would not need it. */
    Booster feed(Line l) { return isTap(l.start) ? FED : boosters.getOrDefault(l.start, Booster.NOTHING); }

    /** mB per tick it brings, 0 if there is none or it does not work. */
    private int feedRate(Line l) {
        Booster b = feed(l);
        return b.state() == Booster.State.OK ? b.rate() : b.state() == Booster.State.FED ? ITS_OWN : 0;
    }

    private static int thinned(int rate, long reach, int length) { return rate <= 0 || reach >= length ? rate : Math.max(1, (int) (rate * reach / length)); }

    private void complete(ServerLevel level, long start, long end, int length, List<Long> pumps) {
        Line line = lines.stream().filter(l -> l.start == start && l.end == end).findFirst().orElse(null);
        if (line == null) {
            // Rebuilt to go elsewhere: an old broken line on either terminal gives way.
            line = new Line(start, end);
            line.free = true;
            for (Line l : List.copyOf(lines)) {
                if (l.whole || l.start != start && l.end != end && l.start != end && l.end != start) continue;
                if (l.start == end && l.end == start) { line.turnAround(l, clock, length); line.free = l.free; }
                keepLoaded(level, l, false);
                lines.remove(l);
            }
            lines.add(line);
        }
        line.whole = true;
        line.length = length;
        line.pumps = pumps;
        lineAt.put(start, line);
        lineAt.put(end, line);
    }

    @Nullable Line line(BlockPos terminal) { return lineAt.get(terminal.asLong()); }

    /** What is in the pipe there, empty if nothing is. */
    FluidStack fluidAt(BlockPos pipe) {
        Run r = byPipe.get(pipe.asLong());
        if (r != null) for (Line l : lines) if (!l.moving.isEmpty() && belongs(r, l)) return l.mixed ? passing(spot(pipe)) : l.moving.peek().fluid;
        return FluidStack.EMPTY;
    }

    void hold(BlockPos terminal, boolean on) {
        if (on ? held.add(terminal.asLong()) : held.remove(terminal.asLong())) setDirty();
    }

    boolean isHeld(Line l) { return held.contains(l.start) || held.contains(l.end) || isStopped(l); }

    boolean isStopped(Line l) { return stopped.contains(l.start) || stopped.contains(l.end); }

    /** For the whole line, whichever end is told. */
    void stop(BlockPos terminal, boolean on) {
        boolean changed = on ? stopped.add(terminal.asLong()) : stopped.remove(terminal.asLong());
        Line l = line(terminal);
        if (!on && l != null) changed |= stopped.remove(l.start) | stopped.remove(l.end);
        if (changed) setDirty();
    }

    boolean isStopped(BlockPos terminal) {
        Line l = line(terminal);
        return l == null ? stopped.contains(terminal.asLong()) : isStopped(l);
    }

    /**
     * What an instrument on a pipe reads. Pressure is highest behind a pump and falls with the distance to the next one.
     * @param flow mB per tick over the last second  @param most what the pumps allow  @param pressure 0 to 1
     */
    public record Reading(FluidStack fluid, int flow, int most, float pressure, @Nullable net.minecraft.core.Direction way) {}

    /** @param along blocks from the start of the line */
    private record Spot(Line line, int along, float pressure, @Nullable net.minecraft.core.Direction way, boolean pushed) {}

    /** Null if this pipe is not part of a finished line. */
    @Nullable
    public Reading read(ServerLevel level, BlockPos pipe) {
        Spot s = spot(pipe);
        if (s == null) return null;
        int most = flow(level, s.line);
        return new Reading(s.line.mixed ? passing(s) : s.line.moving.isEmpty() ? s.line.fluid : s.line.moving.peek().fluid, most == 0 ? 0 : s.line.moved / PERIOD, most, most == 0 ? 0 : s.pressure, s.way);
    }

    /**
     * Takes up to this much out of what is passing a pipe this second. Oil is on its way in portions of one second each, so
     * exactly one of them goes by every time.
     */
    FluidStack take(ServerLevel level, BlockPos pipe, int most, FluidStack like) {
        Spot s = spot(pipe);
        if (s == null || flow(level, s.line) == 0) return FluidStack.EMPTY;
        Line l = s.line;
        if (!s.pushed) {
            // Before the first pump there is only what the booster brings and the line does not take.
            int n = Math.min(Math.min(most, spare(l)), l.atStart);
            if (n <= 0 || !like.isEmpty() && !FluidStack.isSameFluidSameComponents(like, l.fluid)) return FluidStack.EMPTY;
            FluidStack out = l.fluid.copyWithAmount(n);
            l.atStart -= n;
            l.tapped += n;
            setDirty();
            return out;
        }
        if (l.moving.isEmpty()) return FluidStack.EMPTY;
        long left = (long) ((l.length - s.along) * 20.0 / Config.pipelineSpeed());
        for (Batch b : l.moving) {
            long passes = b.due - left; // some time before the next step, or it may be out of the line by then
            if (passes < clock || passes >= clock + PERIOD) continue;
            if (!like.isEmpty() && !FluidStack.isSameFluidSameComponents(like, b.fluid)) return FluidStack.EMPTY;
            int n = Math.min(most, b.amount);
            FluidStack out = b.fluid.copyWithAmount(n);
            b.amount -= n;
            if (b.amount == 0) l.moving.remove(b);
            setDirty();
            return out;
        }
        return FluidStack.EMPTY;
    }

    /** mB this second that a pump at the terminal brings on top of what the pumps of the line move. */
    private int spare(Line l) {
        Booster b = booster(BlockPos.of(l.start));
        return b.state() != Booster.State.OK ? 0 : Math.max(0, b.rate() * PERIOD - l.moved - l.tapped);
    }

    /** Whether there is any pressure at this pipe: a pump before it, or a booster with something to spare. True as well if it is on no line. */
    boolean pressed(BlockPos pipe) {
        Spot s = spot(pipe);
        return s == null || s.pushed || spare(s.line) > 0;
    }

    /** The way a pipe goes straight through, also for a buried one; null for bends and pieces on their own. */
    @Nullable
    Direction.Axis through(BlockPos p) {
        Run r = byPipe.get(p.asLong());
        if (r == null) return null;
        Direction.Axis one = null;
        int n = 0;
        for (Direction d : Direction.values()) {
            boolean bolted = r.first.kind != 0 && r.pipes.getLong(0) == p.asLong() && toward(p, r.first, d) || r.last.kind != 0 && r.pipes.getLong(r.pipes.size() - 1) == p.asLong() && toward(p, r.last, d);
            if (!bolted && !joined(p, p.relative(d))) continue;
            if (n++ > 0 && one != d.getAxis()) return null;
            one = d.getAxis();
        }
        return one;
    }

    private static boolean toward(BlockPos p, Joint j, Direction d) {
        BlockPos q = BlockPos.of(j.pos);
        return Direction.getNearest(q.getX() - p.getX(), q.getY() - p.getY(), q.getZ() - p.getZ()) == d;
    }

    /** The fluid closest to this place in the line. */
    private FluidStack passing(@Nullable Spot s) {
        if (s == null) return FluidStack.EMPTY;
        long left = (long) ((s.line.length - s.along) * 20.0 / Config.pipelineSpeed());
        FluidStack best = s.line.fluid;
        long off = Long.MAX_VALUE;
        for (Batch b : s.line.moving) if (Math.abs(b.due - left - clock) < off) {
            off = Math.abs(b.due - left - clock);
            best = b.fluid;
        }
        return best;
    }

    @Nullable
    private Spot spot(BlockPos pipe) {
        Run r = byPipe.get(pipe.asLong());
        if (r == null) return null;
        for (Line l : lines) {
            if (!l.whole || !belongs(r, l)) continue;
            Joint from = new Joint(1, l.start);
            // With losses the whole pressure is used up on the way, however short the line: that is what makes a short one faster.
            float reach = l.pumps.isEmpty() ? UNAIDED : 0, falls = Config.pipelineLosses() && !l.pumps.isEmpty() ? 0.9F * (float) Math.min(10, reach(l) / (double) Math.max(1, l.length)) : 0.9F;
            int before = 0;
            for (int guard = 0; guard < 1000; guard++) {
                Run at = bolted.get(from);
                if (at == null) return null;
                boolean forward = at.first.equals(from);
                if (at == r) {
                    int i = r.pipes.indexOf(pipe.asLong()), along = forward ? i : r.pipes.size() - 1 - i;
                    // From this pipe to the next, or from the one before if it is the last.
                    int n = r.pipes.size(), j = forward ? i + 1 : i - 1, a = j >= 0 && j < n ? i : forward ? i - 1 : i + 1, b = j >= 0 && j < n ? j : i;
                    var way = n < 2 ? null : net.minecraft.core.Direction.fromDelta(BlockPos.getX(r.pipes.get(b)) - BlockPos.getX(r.pipes.get(a)), BlockPos.getY(r.pipes.get(b)) - BlockPos.getY(r.pipes.get(a)), BlockPos.getZ(r.pipes.get(b)) - BlockPos.getZ(r.pipes.get(a)));
                    return new Spot(l, before + along, reach == 0 ? 0.06F : Math.max(0.08F, 1 - falls * along / reach), way, reach > 0);
                }
                Joint to = forward ? at.last : at.first;
                if (to.kind != 2) return null;
                before += at.pipes.size() + kindOf(to.pos).length();
                reach = kindOf(to.pos).pipeline();
                from = new Joint(3, to.pos);
            }
        }
        return null;
    }

    @Nullable Line lineOfPump(BlockPos core) {
        for (Line l : lines) if (l.whole && l.pumps.contains(core.asLong())) return l;
        return null;
    }

    /**
     * For a terminal that is joined to another one but has no working line: the pumps that go against the rest, empty if
     * there are no pumps at all. Null if the pipe does not get to another terminal.
     */
    @Nullable
    List<BlockPos> pumpsToOtherEnd(BlockPos terminal) {
        Map<Joint, Run> at = new HashMap<>();
        for (Run r : runs) {
            if (r.first.kind != 0) at.put(r.first, r);
            if (r.last.kind != 0) at.put(r.last, r);
        }
        List<BlockPos> away = new ArrayList<>(), back = new ArrayList<>();
        Joint from = new Joint(1, terminal.asLong());
        for (int guard = 0; guard < 1000; guard++) {
            Run r = at.get(from);
            if (r == null) return null;
            Joint to = r.first.equals(from) ? r.last : r.first;
            if (to.kind == 0) return null;
            if (to.kind == 1) return to.pos == terminal.asLong() ? null : away.size() < back.size() ? away : back;
            (to.kind == 2 ? away : back).add(BlockPos.of(to.pos));
            from = new Joint(5 - to.kind, to.pos);
        }
        return null;
    }

    /** @return whether the line may keep its start loaded now */
    boolean toggleKeep(ServerLevel level, Line l) {
        boolean on = asleep.remove(l.start);
        if (!on) {
            asleep.add(l.start);
            keepLoaded(level, l, false);
        }
        setDirty();
        return on;
    }

    // -- the oil -------------------------------------------------------------------------------------------------------
    void tick(ServerLevel level) {
        if (level.getGameTime() % PERIOD == 0) step(level, level.getGameTime());
    }

    /** Works out the lines now rather than at the next second. */
    void settle(ServerLevel level) { if (changed) solve(level); }

    void step(ServerLevel level, long now) {
        clock = now;
        if (changed) solve(level);
        if (now % 40 == 0) paintLoaded(level);
        if (lines.isEmpty()) {
            for (long t : terminals) if (!taps.contains(t)) PipelineTerminalBlock.Sign.write(level, BlockPos.of(t));
            return;
        }
        int keeping = 0;
        for (Line l : lines) {
            boolean keep = l.whole && !asleep.contains(l.start) && Config.pipelineKeepRadius() >= 0 && keeping < Config.pipelineKeepLimit();
            if (keep) keeping++;
            if (keep == l.kept.isEmpty()) keepLoaded(level, l, keep);
            BlockPos start = BlockPos.of(l.start), end = BlockPos.of(l.end);
            if ((now / PERIOD + l.start) % 5 == 0) {
                if (l.whole && l.pumps.isEmpty()) { // a pump at the other end, or the first full tank, turns it around
                    if (!leads(level, l.start, l.end)) changed = true;
                } else if (!isOld(start)) {
                    if (level.isLoaded(start)) lookForBooster(level, start);
                    if (level.isLoaded(end)) lookForBooster(level, end);
                }
            }
            int flow = flow(level, l);
            if (level.isLoaded(start) && outlets.containsKey(l.start)) { // turned around: it no longer pushes out here
                press(level, start, 0);
                outlets.remove(l.start);
            }
            if (l.whole && flow > 0 && level.isLoaded(start) && !isTap(l.start)) pull(level, l, start, flow * PERIOD, isOld(start) && !l.pumps.isEmpty());
            if (l.atStart > 0) l.free = false;
            if (l.whole) l.move(now, flow);
            if (!level.isLoaded(end)) continue;
            l.mixed = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!level.isLoaded(end.relative(d))) continue;
                BlockState s = level.getBlockState(end.relative(d));
                if (s.getBlock() instanceof SorterBlock && s.getValue(SorterBlock.FACING) == d) l.mixed = true;
            }
            if (l.atEnd > 0) push(level, l, end);
            if (!isOld(end)) press(level, end, l.whole ? flow : 0);
        }
        for (long t : terminals) if (!taps.contains(t)) PipelineTerminalBlock.Sign.write(level, BlockPos.of(t));
        setDirty();
    }

    /** How much of what its pumps can do a line still moves at this length. Past a tenth of what they are good for it falls with the square root. */
    static double share(double length, double reach) { return reach <= 0 ? 0 : 10 * length <= reach ? 1 : Math.sqrt(reach / (10 * length)); }

    /** mB per tick with one more standard pump as fast as the slowest one; as much as now if that changes nothing. */
    int flowWithOneMore(ServerLevel level, Line l) {
        int now = flow(level, l);
        if (now == 0 || !Config.pipelineLosses() || l.pumps.isEmpty()) return now;
        return (int) Math.round(now / share(l.length, reach(l)) * share(l.length + PumpKind.STANDARD.length(), reach(l) + PumpKind.STANDARD.pipeline()));
    }

    /**
     * mB per tick. One pump that turns is enough, wherever it is: on the line, where it draws out of the tank through the terminal, or before the
     * terminal, where it carries the line alone, slower over a long way. None, and nothing moves.
     * Pumps on the line, the weakest deciding, take it further. Never nothing for the length alone.
     */
    int flow(ServerLevel level, Line l) {
        if (!l.whole || isHeld(l)) return 0;
        int least = Integer.MAX_VALUE;
        for (long p : l.pumps) {
            BlockPos pos = BlockPos.of(p);
            // Where nothing ticks a pump cannot tell; it keeps the state it was last seen in.
            if (level.isLoaded(pos) && (testing || level.shouldTickBlocksAt(pos)) && level.getBlockEntity(pos) instanceof BigPumpBlockEntity pump) pumpFlow.put(p, (int) (Math.abs(pump.getSpeed()) / 2));
            least = Math.min(least, pumpFlow.getOrDefault(p, 0));
        }
        boolean turning = !l.pumps.isEmpty() && least > 0;
        int pushed = !turning ? 0 : Config.pipelineLosses() ? Math.max(1, (int) Math.round(least * share(l.length, reach(l)))) : thinned(least, reach(l), l.length);
        // Lines from before 0.8.61 with their pumps stay as they were: a pump that stands still stops them.
        int feed = !l.pumps.isEmpty() && isOld(BlockPos.of(l.start)) ? 0 : feedRate(l);
        if (feed == 0) return pushed;
        int alone = thinned(feed, UNAIDED, l.length), helped = turning ? thinned(Math.min(feed, least), UNAIDED + reach(l), l.length) : 0;
        return Math.max(pushed, Math.max(alone, helped));
    }

    /** Blocks no pump is good for, so it moves less than it could. 0 if it does not. */
    int slower(ServerLevel level, Line l) {
        if (flow(level, l) == 0) return 0;
        if (l.pumps.isEmpty()) return l.length > UNAIDED ? l.length : 0;
        boolean old = isOld(BlockPos.of(l.start));
        if (old && Config.pipelineLosses()) return 0; // there the length always counts, goggles say what one more pump does
        long reach = reach(l) + (old || feedRate(l) == 0 ? 0 : UNAIDED);
        return reach >= l.length ? 0 : (int) (l.length - reach(l));
    }

    /** A supply of the sending end. */
    private interface Supply { @Nullable IFluidHandler open(FluidStack fluid); }

    /** @param all from any tank beside it, as before there were booster pumps; otherwise from what pushes by itself, like a pumpjack, and from the tanks in range */
    private void pull(ServerLevel level, Line l, BlockPos at, int most, boolean all) {
        List<Supply> from = new ArrayList<>();
        for (Direction d : Direction.values()) if (level.isLoaded(at.relative(d)) && (all || level.getBlockState(at.relative(d)).is(Booster.PUSHES))) from.add(f -> neighbour(level, at, d));
        if (!all) {
            // never out of a tank the far end fills: that would only go round in a circle
            Set<Object> far = new HashSet<>();
            for (Booster.Tank t : tanks.getOrDefault(l.end, List.of())) far.add(whose(level, t.at()));
            for (Booster.Tank t : tanks.getOrDefault(l.start, List.of())) if (!far.contains(whose(level, t.at()))) from.add(f -> t.open(level, f));
        }
        // Goes on with the same fluid as long as there is some; then the next may follow, if the line is made for it.
        boolean next = l.mixed && l.atStart == 0;
        if (next && !l.fluid.isEmpty()) for (Supply x : from)
            if (x.open(l.fluid) instanceof IFluidHandler tank && !tank.drain(l.fluid.copyWithAmount(1000), FluidAction.SIMULATE).isEmpty()) next = false;
        for (Supply x : from) {
            int room = Math.min(most, BUFFER - l.atStart);
            if (room <= 0) return;
            IFluidHandler tank = x.open(FluidStack.EMPTY);
            if (tank == null) continue;
            FluidStack want = l.empty() || next && l.atStart == 0 ? tank.drain(room, FluidAction.SIMULATE) : tank.drain(l.fluid.copyWithAmount(room), FluidAction.SIMULATE);
            if (want.isEmpty() || x.open(want) == null) continue;
            int n = l.fill(want, false);
            if (n > 0) most -= l.fill(tank.drain(want.copyWithAmount(n), FluidAction.EXECUTE), true);
        }
    }

    /** One tank is one tank, however many blocks it has. */
    private static Object whose(ServerLevel level, BlockPos p) {
        if (dev.trey.tfmgpetro.tank.TankIndex.of(level).get(p) instanceof Object t) return t;
        return level.isLoaded(p) && level.getBlockEntity(p) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity f ? f.getController() : p;
    }

    private static void push(ServerLevel level, Line l, BlockPos at) {
        for (Direction d : Direction.values()) {
            IFluidHandler tank = l.atEnd > 0 ? neighbour(level, at, d) : null;
            if (tank != null) l.drain(tank.fill(l.endFluid.copyWithAmount(l.atEnd), FluidAction.EXECUTE), true);
        }
    }

    /** The pumps of the line also push it on through the Create pipes behind the far terminal, as far as one of Create's pumps would. */
    private void press(ServerLevel level, BlockPos at, int flow) {
        BlockState s = level.getBlockState(at);
        if (!(s.getBlock() instanceof PipelineTerminalBlock)) return;
        var sides = outlets.computeIfAbsent(at.asLong(), k -> java.util.stream.Stream.generate(dev.trey.tfmgpetro.valve.Push.Side::new).limit(6).toArray(dev.trey.tfmgpetro.valve.Push.Side[]::new));
        for (Direction d : Direction.values()) if (d != s.getValue(PipelineTerminalBlock.FACING)) sides[d.ordinal()].want(level, at, d, false, flow);
    }

    /** Tanks and machines touching the terminal. Create pipes are left to their own pumps. */
    @Nullable
    private static IFluidHandler neighbour(ServerLevel level, BlockPos at, Direction d) {
        BlockPos p = at.relative(d);
        if (!level.isLoaded(p)) return null;
        BlockState s = level.getBlockState(p);
        if (s.isAir() || s.getBlock() instanceof PipelineTerminalBlock) return null;
        return level.getCapability(Capabilities.FluidHandler.BLOCK, p, d.getOpposite());
    }

    /** Keeps the oil field at the start running while nobody is there. */
    private static void keepLoaded(ServerLevel level, Line l, boolean on) {
        BlockPos start = BlockPos.of(l.start);
        if (on) {
            ChunkPos c = new ChunkPos(start);
            int r = Config.pipelineKeepRadius();
            for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) l.kept.add(new ChunkPos(c.x + x, c.z + z));
        }
        for (ChunkPos c : l.kept) Pipelines.TICKETS.forceChunk(level, start, c.x, c.z, on, true);
        if (!on) l.kept.clear();
    }

    // -- saving --------------------------------------------------------------------------------------------------------
    private static CompoundTag write(Joint j) {
        CompoundTag t = new CompoundTag();
        t.putInt("Kind", j.kind);
        t.putLong("Pos", j.pos);
        return t;
    }

    private static Joint joint(CompoundTag t) { return new Joint(t.getInt("Kind"), t.getLong("Pos")); }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag r = new ListTag(), l = new ListTag(), f = new ListTag();
        for (Run run : runs) {
            CompoundTag t = new CompoundTag();
            t.putLongArray("Pipes", run.pipes.toLongArray());
            t.put("First", write(run.first));
            t.put("Last", write(run.last));
            r.add(t);
        }
        for (Line line : lines) {
            CompoundTag t = new CompoundTag();
            t.putLong("Start", line.start);
            t.putLong("End", line.end);
            t.put("Fluid", line.fluid.saveOptional(registries));
            t.put("EndFluid", line.endFluid.saveOptional(registries));
            t.putBoolean("Mixed", line.mixed);
            if (line.free) t.putBoolean("Free", true);
            // Which fluid each batch is, as numbers into a short list.
            List<FluidStack> kinds = new ArrayList<>();
            int[] which = new int[line.moving.size()];
            int k = 0;
            for (Batch b : line.moving) {
                int at = 0;
                while (at < kinds.size() && !FluidStack.isSameFluidSameComponents(kinds.get(at), b.fluid)) at++;
                if (at == kinds.size()) kinds.add(b.fluid);
                which[k++] = at;
            }
            if (kinds.size() > 1 || kinds.size() == 1 && !FluidStack.isSameFluidSameComponents(kinds.getFirst(), line.fluid)) {
                ListTag kt = new ListTag();
                for (FluidStack fs : kinds) kt.add(fs.saveOptional(registries));
                t.put("Kinds", kt);
                t.putIntArray("Which", which);
            }
            t.putInt("AtStart", line.atStart);
            t.putInt("AtEnd", line.atEnd);
            t.putLongArray("Due", line.moving.stream().mapToLong(b -> b.due).toArray());
            t.putIntArray("Amounts", line.moving.stream().mapToInt(b -> b.amount).toArray());
            t.putLongArray("Kept", line.kept.stream().mapToLong(ChunkPos::toLong).toArray());
            l.add(t);
        }
        pumpFlow.forEach((pos, flow) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", pos);
            t.putInt("Flow", flow);
            f.add(t);
        });
        tag.put("Runs", r);
        tag.put("Lines", l);
        tag.put("Pumps", f);
        CompoundTag kinds = new CompoundTag();
        for (Run run : runs) for (Joint j : List.of(run.first, run.last)) if (pumpKind.containsKey(j.pos)) kinds.putString(Long.toString(j.pos), pumpKind.get(j.pos).name());
        tag.put("PumpKinds", kinds);
        long[] where = unpainted.keySet().toLongArray();
        tag.putLongArray("Unpainted", where);
        tag.putIntArray("UnpaintedColors", java.util.Arrays.stream(where).mapToInt(unpainted::get).toArray());
        tag.put("Stopped", new LongArrayTag(stopped.stream().mapToLong(Long::longValue).toArray()));
        tag.put("Held", new LongArrayTag(held.stream().mapToLong(Long::longValue).toArray()));
        tag.put("Asleep", new LongArrayTag(asleep.stream().mapToLong(Long::longValue).toArray()));
        tag.put("Taps", new LongArrayTag(taps.stream().mapToLong(Long::longValue).toArray()));
        // A file without this one is from before the booster pumps, see load.
        tag.put("NoBooster", new LongArrayTag(old.stream().mapToLong(Long::longValue).toArray()));
        CompoundTag bt = new CompoundTag();
        boosters.forEach((pos, b) -> bt.putIntArray(Long.toString(pos), new int[]{b.state().ordinal(), b.rate()}));
        tag.put("Boosters", bt);
        tag.put("Terminals", new LongArrayTag(terminals.stream().mapToLong(Long::longValue).toArray()));
        return tag;
    }

    static PipelineData load(CompoundTag tag, HolderLookup.Provider registries) {
        PipelineData d = new PipelineData();
        for (long p : tag.getLongArray("Held")) d.held.add(p);
        for (long p : tag.getLongArray("Stopped")) d.stopped.add(p);
        CompoundTag kinds = tag.getCompound("PumpKinds");
        long[] where = tag.getLongArray("Unpainted");
        int[] colors = tag.getIntArray("UnpaintedColors");
        for (int i = 0; i < Math.min(where.length, colors.length); i++) d.unpainted.put(where[i], colors[i]);
        for (String k : kinds.getAllKeys()) d.pumpKind.put(Long.parseLong(k), PumpKind.valueOf(kinds.getString(k)));
        for (Tag x : tag.getList("Runs", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            Run r = new Run();
            for (long p : t.getLongArray("Pipes")) {
                r.pipes.add(p);
                d.byPipe.put(p, r);
            }
            r.first = joint(t.getCompound("First"));
            r.last = joint(t.getCompound("Last"));
            d.runs.add(r);
        }
        for (Tag x : tag.getList("Lines", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) x;
            Line l = new Line(t.getLong("Start"), t.getLong("End"));
            l.fluid = FluidStack.parseOptional(registries, t.getCompound("Fluid"));
            l.endFluid = t.contains("EndFluid") ? FluidStack.parseOptional(registries, t.getCompound("EndFluid")) : l.fluid;
            l.mixed = t.getBoolean("Mixed");
            l.free = t.getBoolean("Free"); // lines from before keep the way they run
            ListTag sorts = t.getList("Kinds", Tag.TAG_COMPOUND);
            int[] which = t.getIntArray("Which");
            l.atStart = t.getInt("AtStart");
            l.atEnd = t.getInt("AtEnd");
            long[] due = t.getLongArray("Due");
            int[] amounts = t.getIntArray("Amounts");
            for (int i = 0; i < due.length; i++) l.moving.add(new Batch(due[i], amounts[i], which.length == due.length && which[i] < sorts.size() ? FluidStack.parseOptional(registries, sorts.getCompound(which[i])) : l.fluid));
            for (long c : t.getLongArray("Kept")) l.kept.add(new ChunkPos(c));
            d.lines.add(l);
        }
        for (Tag x : tag.getList("Pumps", Tag.TAG_COMPOUND)) d.pumpFlow.put(((CompoundTag) x).getLong("Pos"), ((CompoundTag) x).getInt("Flow"));
        for (long p : tag.getLongArray("Terminals")) d.terminals.add(p);
        for (long p : tag.getLongArray("Asleep")) d.asleep.add(p);
        for (long p : tag.getLongArray("Taps")) d.taps.add(p);
        // Lines that ran without a booster pump go on without one.
        if (tag.contains("NoBooster")) for (long p : tag.getLongArray("NoBooster")) d.old.add(p);
        else d.old.addAll(d.terminals);
        CompoundTag b = tag.getCompound("Boosters");
        for (String k : b.getAllKeys()) if (b.getIntArray(k) instanceof int[] v && v.length == 2 && v[0] >= 0 && v[0] < Booster.State.values().length) d.boosters.put(Long.parseLong(k), new Booster(Booster.State.values()[v[0]], v[1]));
        return d;
    }
}
