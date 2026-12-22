package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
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
    static final int PERIOD = 20, BUFFER = 64_000, PER_BLOCK = 1000;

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
        Batch(long due, int amount) { this.due = due; this.amount = amount; }
    }

    /** A complete line from one terminal through its pumps to the other. */
    static final class Line {
        final long start, end;
        int length;
        List<Long> pumps = new ArrayList<>();
        /** False while a pipe is missing. The oil in it waits for the repair. */
        boolean whole;
        FluidStack fluid = FluidStack.EMPTY;
        int atStart, atEnd, moved;
        final ArrayDeque<Batch> moving = new ArrayDeque<>();
        final Set<ChunkPos> kept = new HashSet<>();

        Line(long start, long end) { this.start = start; this.end = end; }

        int inPipe() { return moving.stream().mapToInt(b -> b.amount).sum(); }
        long capacity() { return Math.max(8000L, (long) length * PER_BLOCK); }
        boolean empty() { return atStart == 0 && atEnd == 0 && moving.isEmpty(); }
        int pumpsNeeded() { return Math.max(1, (length + Config.pipelineBlocksPerPump() - 1) / Config.pipelineBlocksPerPump()); }

        int fill(FluidStack in, boolean execute) {
            if (in.isEmpty() || !empty() && !FluidStack.isSameFluidSameComponents(fluid, in)) return 0;
            int n = Math.min(in.getAmount(), BUFFER - atStart);
            if (execute && n > 0) {
                if (empty()) fluid = in.copyWithAmount(1);
                atStart += n;
            }
            return n;
        }

        FluidStack drain(int most, boolean execute) {
            int n = Math.min(most, atEnd);
            if (n <= 0) return FluidStack.EMPTY;
            FluidStack out = fluid.copyWithAmount(n);
            if (execute) atEnd -= n;
            return out;
        }

        /** Takes over the oil of the same line running the other way: what had just left is now nearly there. */
        void turnAround(Line old, long now, int length) {
            fluid = old.fluid;
            atStart = old.atEnd;
            atEnd = old.atStart;
            long travel = (long) (length * 20.0 / Config.pipelineSpeed());
            for (Batch b : old.moving) moving.addFirst(new Batch(now + travel - Math.clamp(b.due - now, 0, travel), b.amount));
        }

        /** One second of pumping at {@code flow} mB per tick. */
        void move(long now, int flow) {
            if (flow <= 0) {
                for (Batch b : moving) b.due += PERIOD; // no pressure, nothing moves
                moved = 0;
                return;
            }
            while (!moving.isEmpty() && moving.peek().due <= now && atEnd < BUFFER) {
                Batch b = moving.peek();
                int n = Math.min(b.amount, BUFFER - atEnd);
                atEnd += n;
                b.amount -= n;
                if (b.amount == 0) moving.poll();
            }
            int n = (int) Math.min(Math.min((long) flow * PERIOD, atStart), Math.max(0, capacity() - inPipe()));
            if (n > 0) {
                atStart -= n;
                moving.add(new Batch(now + (long) (length * 20.0 / Config.pipelineSpeed()), n));
            }
            moved = n;
        }
    }

    private final List<Run> runs = new ArrayList<>();
    private final Long2ObjectOpenHashMap<Run> byPipe = new Long2ObjectOpenHashMap<>();
    private final Set<Long> terminals = new HashSet<>();
    /** Sending terminals told not to keep their chunks loaded. */
    private final Set<Long> asleep = new HashSet<>();
    private final Map<Long, Line> lineAt = new HashMap<>();
    private final List<Line> lines = new ArrayList<>();
    /** mB per tick each pump gave when its chunk was last loaded. */
    private final Map<Long, Integer> pumpFlow = new HashMap<>();
    private boolean changed = true;
    /** Time of the last step. */
    private long clock;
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
            for (int guard = 0; guard < 4096 && level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof PipelineBlock; guard++) {
                data.add(p);
                Direction next = null;
                List<Direction> order = new ArrayList<>(List.of(ahead));
                if (guard > 0) for (Direction d : Direction.values()) if (d != ahead && d != ahead.getOpposite()) order.add(d);
                for (Direction d : order) if (data.joined(p, p.relative(d))) next = d;
                if (next == null) {
                    PipelineBlock.refresh(level, p); // bolted to something?
                    for (Direction d : order) {
                        BlockPos n = p.relative(d);
                        if (next != null || !level.isLoaded(n) || !(level.getBlockState(n).getBlock() instanceof PipelineBlock)) continue;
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

    /** Repairs a whole line from its terminal, through its pumps. */
    static void repairLine(ServerLevel level, BlockPos terminal, Direction ahead) {
        BlockPos p = terminal.relative(ahead);
        for (int guard = 0; guard < 200 && level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof PipelineBlock; guard++) {
            repair(level, p);
            Run r = of(level).byPipe.get(p.asLong());
            boolean here = r.pipes.getLong(0) == p.asLong();
            BlockPos end = BlockPos.of(here ? r.pipes.getLong(r.pipes.size() - 1) : r.pipes.getLong(0));
            PipelineBlock.refresh(level, p);
            PipelineBlock.refresh(level, end);
            BlockPos beyond = null;
            for (Direction d : Direction.values()) {
                Joint j = Pipelines.jointAt(level, end.relative(d), d);
                if (j.kind < 2 || end.relative(d, 2).asLong() != j.pos || d == ahead.getOpposite() && r.pipes.size() == 1) continue;
                beyond = BlockPos.of(j.pos).relative(d, 2);
                ahead = d;
            }
            if (beyond == null) return;
            p = beyond;
        }
    }

    void addTerminal(BlockPos p) { if (terminals.add(p.asLong())) touch(); }

    void removeTerminal(ServerLevel level, BlockPos p) {
        asleep.remove(p.asLong());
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
        for (long t : terminals) {
            Joint from = new Joint(1, t);
            List<Long> pumps = new ArrayList<>();
            int length = 0;
            for (int guard = 0; guard < 1000; guard++) {
                Run r = at.get(from);
                if (r == null) break;
                length += r.pipes.size();
                Joint to = r.first.equals(from) ? r.last : r.first;
                if (to.kind == 1 && to.pos != t) {
                    // The pumps say which way it flows; without one there is no telling, and no line.
                    if (!pumps.isEmpty()) complete(level, t, to.pos, length, pumps);
                    break;
                }
                if (to.kind != 2) break; // nothing there, or a pump facing the wrong way
                pumps.add(to.pos);
                length += 3;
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

    private void complete(ServerLevel level, long start, long end, int length, List<Long> pumps) {
        Line line = lines.stream().filter(l -> l.start == start && l.end == end).findFirst().orElse(null);
        if (line == null) {
            // Rebuilt to go elsewhere: an old broken line on either terminal gives way.
            line = new Line(start, end);
            for (Line l : List.copyOf(lines)) {
                if (l.whole || l.start != start && l.end != end && l.start != end && l.end != start) continue;
                if (l.start == end && l.end == start) line.turnAround(l, clock, length);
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
        if (lines.isEmpty()) return;
        int keeping = 0;
        for (Line l : lines) {
            boolean keep = l.whole && !asleep.contains(l.start) && Config.pipelineKeepRadius() >= 0 && keeping < Config.pipelineKeepLimit();
            if (keep) keeping++;
            if (keep == l.kept.isEmpty()) keepLoaded(level, l, keep);
            int flow = flow(level, l);
            BlockPos start = BlockPos.of(l.start), end = BlockPos.of(l.end);
            if (l.whole && flow > 0 && level.isLoaded(start)) pull(level, l, start, flow * PERIOD);
            if (l.whole) l.move(now, flow);
            if (l.atEnd > 0 && level.isLoaded(end)) push(level, l, end);
        }
        setDirty();
    }

    /** mB per tick: the weakest pump decides, and there must be enough of them for the distance. */
    int flow(ServerLevel level, Line l) {
        if (!l.whole) return 0;
        int least = Integer.MAX_VALUE;
        for (long p : l.pumps) {
            BlockPos pos = BlockPos.of(p);
            // Where nothing ticks a pump cannot tell; it keeps the state it was last seen in.
            if (level.isLoaded(pos) && (testing || level.shouldTickBlocksAt(pos)) && level.getBlockEntity(pos) instanceof BigPumpBlockEntity pump) pumpFlow.put(p, (int) (Math.abs(pump.getSpeed()) / 2));
            least = Math.min(least, pumpFlow.getOrDefault(p, 0));
        }
        return l.pumps.size() < l.pumpsNeeded() || l.pumps.isEmpty() ? 0 : least;
    }

    private static void pull(ServerLevel level, Line l, BlockPos at, int most) {
        for (Direction d : Direction.values()) {
            int room = Math.min(most, BUFFER - l.atStart);
            if (room <= 0) return;
            IFluidHandler tank = neighbour(level, at, d);
            if (tank == null) continue;
            FluidStack want = l.empty() ? tank.drain(room, FluidAction.SIMULATE) : tank.drain(l.fluid.copyWithAmount(room), FluidAction.SIMULATE);
            int n = l.fill(want, false);
            if (n > 0) most -= l.fill(tank.drain(want.copyWithAmount(n), FluidAction.EXECUTE), true);
        }
    }

    private static void push(ServerLevel level, Line l, BlockPos at) {
        for (Direction d : Direction.values()) {
            IFluidHandler tank = l.atEnd > 0 ? neighbour(level, at, d) : null;
            if (tank != null) l.drain(tank.fill(l.fluid.copyWithAmount(l.atEnd), FluidAction.EXECUTE), true);
        }
    }

    /** Tanks and machines touching the terminal. Create pipes are left to their own pumps. */
    @Nullable
    private static IFluidHandler neighbour(ServerLevel level, BlockPos at, Direction d) {
        BlockPos p = at.relative(d);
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
        tag.put("Asleep", new LongArrayTag(asleep.stream().mapToLong(Long::longValue).toArray()));
        tag.put("Terminals", new LongArrayTag(terminals.stream().mapToLong(Long::longValue).toArray()));
        return tag;
    }

    static PipelineData load(CompoundTag tag, HolderLookup.Provider registries) {
        PipelineData d = new PipelineData();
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
            l.atStart = t.getInt("AtStart");
            l.atEnd = t.getInt("AtEnd");
            long[] due = t.getLongArray("Due");
            int[] amounts = t.getIntArray("Amounts");
            for (int i = 0; i < due.length; i++) l.moving.add(new Batch(due[i], amounts[i]));
            for (long c : t.getLongArray("Kept")) l.kept.add(new ChunkPos(c));
            d.lines.add(l);
        }
        for (Tag x : tag.getList("Pumps", Tag.TAG_COMPOUND)) d.pumpFlow.put(((CompoundTag) x).getLong("Pos"), ((CompoundTag) x).getInt("Flow"));
        for (long p : tag.getLongArray("Terminals")) d.terminals.add(p);
        for (long p : tag.getLongArray("Asleep")) d.asleep.add(p);
        return d;
    }
}
