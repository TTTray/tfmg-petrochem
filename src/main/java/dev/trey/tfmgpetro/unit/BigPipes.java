package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.fluids.FlowSource;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.OpenEndedPipe;
import com.simibubi.create.content.fluids.PipeConnection;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.leak.Leaks;
import dev.trey.tfmgpetro.leak.Source;
import dev.trey.tfmgpetro.mixin.PipeConnectionAccessor;
import dev.trey.tfmgpetro.valve.Push;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.createmod.catnip.math.BlockFace;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All big pipes that hang together are one line. It holds nothing and does nothing by itself: what a pump or a machine pushes in at one end comes out
 * at the others in the same tick, and what a pump sucks out comes straight from the tanks and machines at the other ends.
 * Pipes of Create at its ends are part of the way: the pressure of a pump on one of them goes on into the others, like in one long pipe,
 * and what it moves goes to the tanks behind them. The line has no force of its own.
 * An open end is one like Create's: what is pumped towards it runs out there, as a leak of this mod, and a pump draws up what stands in front of it.
 */
public final class BigPipes {
    private static final int LONGEST = 8192;
    /** So much higher than its outlet a machine brings its products by itself. Everything else wants a pump. */
    private static final int LIFT = 2;
    /** mB per tick of pressure it passes on. */
    private static final int MOST = 1024;
    private static final Map<Level, Long2ObjectOpenHashMap<Net>> ALL = new IdentityHashMap<>();
    private static final Map<Level, Set<Net>> LIVE = new IdentityHashMap<>();
    /** Pipes that still have pressure from a line that is no more. */
    private static final Map<Level, Set<BlockPos>> LEFT = new IdentityHashMap<>();

    /** What ran out of open ends since the last second. */
    private static final Map<ServerLevel, Map<BlockFace, FluidStack>> SPILT = new IdentityHashMap<>();

    /** An arm of the line with nothing but air or water before it. */
    private record Outlet(ServerLevel level, BlockFace face) implements IFluidHandler {
        boolean clear() { return level.isLoaded(face.getConnectedPos()) && level.getBlockState(face.getConnectedPos()).canBeReplaced(); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { return FluidStack.EMPTY; }
        @Override public int getTankCapacity(int i) { return Config.bigPipeRate(); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return true; }
        @Override public int fill(FluidStack f, FluidAction a) {
            if (a.execute() && !f.isEmpty()) SPILT.computeIfAbsent(level, k -> new HashMap<>()).merge(face, f.copy(), (was, more) -> FluidStack.isSameFluidSameComponents(was, more) ? was.copyWithAmount(was.getAmount() + more.getAmount()) : more);
            return f.getAmount();
        }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int most, FluidAction a) { return FluidStack.EMPTY; }
    }

    /** Once a second: a jet and a puddle, as from the open door of a machine. */
    private static void spill(ServerLevel l) {
        if (!(SPILT.remove(l) instanceof Map<BlockFace, FluidStack> m)) return;
        m.forEach((face, f) -> {
            BlockPos p = face.getPos();
            Direction d = face.getFace(), way = d;
            if (d.getAxis().isVertical()) for (Direction h : Direction.Plane.HORIZONTAL) { way = h; if (l.getBlockState(p.relative(h)).canBeReplaced()) break; }
            Vec3 at = Vec3.atCenterOf(p);
            at = d.getAxis().isVertical() ? at.add(way.getStepX() * 0.5, d == Direction.UP ? 0.4 : -0.7, way.getStepZ() * 0.5) : at.add(d.getStepX() * 0.5, -0.4, d.getStepZ() * 0.5);
            Leaks.door(l, new Source() {
                @Override public BlockPos core() { return p; }
                @Override public AABB room() { return new AABB(p); }
                @Override public List<Vessel> vessels() { return List.of(); }
                @Override public Fires.Burning fire() { return null; }
                @Override public boolean light(boolean again) { return false; }
            }, at, way, List.of(f));
        });
    }

    /** What the line touches: the block, and from where. */
    private static final class End {
        final BlockPos at, from;
        /** From the line to it. */
        final Direction to;
        final BlockCapabilityCache<IFluidHandler, Direction> cache;
        /** Our share of the pressure, where a pipe of Create goes on. */
        final Push.Side own = new Push.Side();
        /** mB per tick somebody else pushes in here, negative if they draw. */
        int felt;
        /** The same for what is no pipe of Create: when it last wanted to give or take something, and how much. */
        long gave = -100, took = -100;
        int gives, takes;
        FluidStack brings = FluidStack.EMPTY;
        /** What went out here in this tick. */
        long tick;
        int went;
        /** Where the pipes behind it lead, or come from. */
        List<Far> far = List.of();

        End(BlockPos at, BlockPos from, Direction to, BlockCapabilityCache<IFluidHandler, Direction> cache) { this.at = at; this.from = from; this.to = to; this.cache = cache; }

        @Nullable PipeConnection pipe(Level l) { return Push.pipe(l, from, to); }
        /** What a pump behind it can take in one tick; what we press into it ourselves has its limit where it comes in. */
        int room(Level l) {
            if (own.pushes()) return Integer.MAX_VALUE;
            if (tick != l.getGameTime()) { tick = l.getGameTime(); went = 0; }
            return Math.max(0, -felt - went);
        }
    }

    /** The far end of the pipes of Create at one of our ends. The fluid has to have got there, as in any pipe. */
    private record Far(PipeConnection pipe, BlockEntity holder, BlockPos at, boolean out) {
        @Nullable IFluidHandler handler(@Nullable FluidStack f) {
            if (holder.isRemoved()) return null;
            FluidStack has = out ? pipe.provideOutboundFlow() : pipe.getProvidedFluid();
            if (has.isEmpty() || f != null && !FluidStack.isSameFluidSameComponents(has, f)) return null;
            var way = ((PipeConnectionAccessor) pipe).tfmgpetro$source().orElse(null);
            return way != null && way.isEndpoint() && way.provideHandler() != null ? way.provideHandler().getCapability() : null;
        }
    }

    public static final class Net {
        private final ServerLevel level;
        private final List<BlockPos> blocks = new ArrayList<>();
        private final List<End> ends = new ArrayList<>();
        private final List<Outlet> open = new ArrayList<>();
        /** Create's own open end for each that a pump draws at; it keeps the rest of a bucket. */
        private final Map<BlockFace, OpenEndedPipe> wells = new HashMap<>();
        private final LongOpenHashSet chunks = new LongOpenHashSet();
        private boolean busy, ready, live;
        private long next;
        private long tick, second;
        private int moved, sum, rate;

        private Net(ServerLevel l) { level = l; }
        public int size() { return blocks.size(); }
        public int ends() { return ends.size(); }

        private int room() {
            long t = level.getGameTime();
            if (t != tick) { tick = t; moved = 0; }
            if (t - second >= 20 || t < second) { rate = t - second < 40 ? sum / 20 : 0; sum = 0; second = t; }
            return Math.max(0, Config.bigPipeRate() - moved);
        }
        private void count(int n) { moved += n; sum += n; }
        /** mB per tick in the last second. */
        public int rate() { room(); return rate; }

        @Nullable private End end(BlockPos from, Direction to) { for (End e : ends) if (e.to == to && e.from.equals(from)) return e; return null; }

        /** Every tank and machine at the ends once, though the line may touch it twice. */
        private List<IFluidHandler> others(@Nullable BlockPos from, int top, Set<Object> seen) {
            List<IFluidHandler> l = new ArrayList<>();
            for (End e : ends) {
                if (e.at.equals(from) || e.at.getY() > top || !(e.cache.getCapability() instanceof IFluidHandler h) || h instanceof Tap) continue;
                if (seen.add(whose(e.at, h))) l.add(h);
            }
            return l;
        }
        private Object whose(BlockPos p, IFluidHandler h) {
            if (h instanceof Tap t) return t.net() instanceof Net n ? n : h;
            if (dev.trey.tfmgpetro.tank.TankIndex.of(level).get(p) instanceof Object t) return t;
            return level.getBlockEntity(p) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity f ? f.getController() : h;
        }

        /** @param me the end it comes from, null if it is none
         *  @return how much of it the other ends take */
        int push(FluidStack f, IFluidHandler.FluidAction a, @Nullable BlockPos from, @Nullable End me, int top) {
            if (busy) return 0;
            if (me != null) {
                wake();
                if (me.pipe(level) == null) { me.gave = level.getGameTime(); me.gives = f.getAmount(); if (!FluidStack.isSameFluidSameComponents(me.brings, f)) me.brings = f.copyWithAmount(1); }
                else if (!ready || me.own.draws()) return 0; // a pump elsewhere draws from here, and only it gets something
            }
            int left = Math.min(f.getAmount(), room());
            if (left <= 0) return 0;
            busy = true;
            try {
                record Way(IFluidHandler h, int most, @Nullable End end) {}
                List<Way> to = new ArrayList<>();
                Set<Object> seen = new HashSet<>();
                for (IFluidHandler h : others(from, top, seen)) { int n = h.fill(f.copyWithAmount(left), IFluidHandler.FluidAction.SIMULATE); if (n > 0) to.add(new Way(h, n, null)); }
                Map<End, Integer> room = new IdentityHashMap<>();
                if (me != null) for (End e : ends) if (e != me && (e.own.pushes() || e.felt < 0)) for (Far x : e.far) {
                    if (!x.out || !(x.handler(f) instanceof IFluidHandler h) || !seen.add(whose(x.at, h))) continue;
                    int n = h.fill(f.copyWithAmount(Math.min(left, room.computeIfAbsent(e, k -> k.room(level)))), IFluidHandler.FluidAction.SIMULATE);
                    if (n > 0) to.add(new Way(h, n, e));
                }
                to.sort(Comparator.comparingInt(Way::most)); // who takes little leaves the rest to the others
                int all = 0;
                for (int i = 0; i < to.size(); i++) {
                    Way w = to.get(i);
                    int n = Math.min(w.most, (left - all + to.size() - i - 1) / (to.size() - i));
                    if (w.end != null) { n = Math.min(n, room.get(w.end)); room.merge(w.end, -n, Integer::sum); }
                    if (n <= 0) continue;
                    if (a.execute()) { n = w.h.fill(f.copyWithAmount(n), a); if (w.end != null) w.end.went += n; }
                    all += n;
                }
                // Only what somebody pumps runs out, and only what no tank and no machine took: a stub left for later costs nothing.
                if (me != null) for (Outlet o : open) if (all < left && o.clear()) all += o.fill(f.copyWithAmount(left - all), a);
                if (all > 0 && a.execute()) count(all);
                return all;
            } finally { busy = false; }
        }

        /** @param like only this, or whatever comes first */
        FluidStack pull(@Nullable FluidStack like, int most, IFluidHandler.FluidAction a, @Nullable BlockPos from, @Nullable End me) {
            if (busy) return FluidStack.EMPTY;
            boolean pipe = me != null && me.pipe(level) != null;
            if (me != null) {
                wake();
                if (!pipe) { me.took = level.getGameTime(); me.takes = most; }
                else if (!ready) return FluidStack.EMPTY;
                else if (me.own.pushes()) return a.execute() ? FluidStack.EMPTY : seen(like, most, me); // it gets its share from whoever pushes, see above
            }
            int left = Math.min(most, room());
            if (left <= 0) return FluidStack.EMPTY;
            busy = true;
            try {
                FluidStack want = like;
                int all = 0;
                Set<Object> seen = new HashSet<>();
                List<IFluidHandler> all_ = others(from, Integer.MAX_VALUE, seen);
                if (me != null) for (End e : ends) if (e != me && e.own.draws()) for (Far x : e.far) if (!x.out && x.handler(like) instanceof IFluidHandler h && seen.add(whose(x.at, h))) all_.add(h);
                if (me != null) for (Outlet o : open) if (o.clear() && (level.getFluidState(o.face.getConnectedPos()).isSource() || wells.containsKey(o.face))) all_.add(well(o.face));
                for (IFluidHandler h : all_) {
                    if (all >= left) break;
                    FluidStack g = want == null ? h.drain(left - all, a) : h.drain(want.copyWithAmount(left - all), a);
                    if (g.isEmpty()) continue;
                    if (want == null) want = g.copy();
                    all += g.getAmount();
                }
                if (all == 0) return pipe && a.simulate() ? seen(like, most, me) : FluidStack.EMPTY;
                if (a.execute()) { count(all); if (me != null && me.room(level) >= 0) me.went += all; }
                return want.copyWithAmount(all);
            } finally { busy = false; }
        }

        private IFluidHandler well(BlockFace f) {
            OpenEndedPipe p = wells.computeIfAbsent(f, k -> { OpenEndedPipe o = new OpenEndedPipe(k); o.manageSource(level, null); return o; });
            return p.provideHandler().getCapability();
        }

        /** What comes in elsewhere, so that the pipes behind an end fill up with it. */
        private FluidStack seen(@Nullable FluidStack like, int n, End me) {
            for (End e : ends) if (e != me) {
                PipeConnection c = e.pipe(level);
                FluidStack f = c != null ? c.provideOutboundFlow() : lately(e.gave) ? e.brings : FluidStack.EMPTY;
                if (!f.isEmpty() && (like == null || FluidStack.isSameFluidSameComponents(like, f))) return f.copyWithAmount(n);
            }
            return FluidStack.EMPTY;
        }
        private boolean lately(long t) { return level.getGameTime() - t < 20; }

        private void wake() {
            if (live) return;
            live = true;
            next = level.getGameTime() + 1; // not now, a pipe is in the middle of its tick
            LIVE.computeIfAbsent(level, k -> new LinkedHashSet<>()).add(this);
        }

        /** Now and then, as long as something moves: who pushes, who draws, and what the pipes in between have to do. */
        private void look() {
            long now = level.getGameTime();
            boolean fresh = false;
            if (!ready) { // pressure we gave before the world was saved, or before the line was cut, goes first
                for (End e : ends) if (e.pipe(level) instanceof PipeConnection c && c.hasPressure() && !(level.getBlockEntity(e.at) instanceof PumpBlockEntity)) { Push.afresh(level, e.at); fresh = true; }
                for (End e : ends) e.own.want(level, e.from, e.to, false, 0);
                ready = true;
                next = now + (fresh ? 5 : 1); // the pumps give theirs again first
                return;
            }
            int in = 0, out = 0, steps = 0;
            boolean ours = false;
            for (End e : ends) ours |= e.own.pushes() || e.own.draws();
            for (End e : ends) {
                e.felt = e.pipe(level) != null ? e.own.felt(level, e.from, e.to) : lately(e.gave) ? Math.min(e.gives, MOST) : lately(e.took) ? -Math.min(e.takes, MOST) : 0;
                if (ours && e.felt > 0 && e.pipe(level) != null && round(e)) e.felt = 0;
                if (e.felt > 0) in += e.felt; else out -= e.felt;
            }
            in = Math.min(in, MOST);
            out = Math.min(out, MOST);
            boolean on = in + out > 0, push = in > 0 && in >= out;
            for (End e : ends) {
                PipeConnection c = e.pipe(level);
                e.far = List.of();
                if (c == null) continue;
                e.own.want(level, e.from, e.to, !push, e.felt == 0 ? push ? in : out : 0);
                if (e.own.pushes() || e.felt < 0) steps += walk(e, true); else if (e.own.draws()) steps += walk(e, false);
            }
            next = now + (steps > 300 ? 40 : 10);
            if (!on) { LIVE.get(level).remove(this); live = false; }
        }

        /** Follows the fluid through the pipes to the tanks it goes to, or comes from. */
        private int walk(End e, boolean out) {
            List<Far> l = new ArrayList<>();
            LongOpenHashSet been = new LongOpenHashSet();
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            todo.add(e.at);
            been.add(e.at.asLong());
            while (!todo.isEmpty() && been.size() < 4096) {
                BlockPos p = todo.poll();
                var pipe = FluidPropagator.getPipe(level, p);
                if (pipe == null) continue;
                for (Direction d : Direction.values()) {
                    if (p.equals(e.at) && d == e.to.getOpposite() || !(pipe.getConnection(d) instanceof PipeConnection c) || (out ? c.provideOutboundFlow() : c.getProvidedFluid()).isEmpty()) continue;
                    BlockPos q = p.relative(d);
                    if (!level.isLoaded(q)) continue;
                    if (((PipeConnectionAccessor) c).tfmgpetro$source().orElse(null) instanceof FlowSource x && x.isEndpoint()) l.add(new Far(c, pipe.blockEntity, q, out));
                    else if (been.add(q.asLong())) todo.add(q);
                }
            }
            e.far = l;
            return been.size();
        }

        /** Whether what comes in here is only what we press out at another end, with no pump on the way. */
        private boolean round(End e) {
            boolean own = false;
            LongOpenHashSet been = new LongOpenHashSet();
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            todo.add(e.at);
            been.add(e.at.asLong());
            while (!todo.isEmpty() && been.size() < 4096) {
                BlockPos p = todo.poll();
                if (level.getBlockEntity(p) instanceof PumpBlockEntity b && b.getSpeed() != 0) return false;
                var pipe = FluidPropagator.getPipe(level, p);
                if (pipe == null) continue;
                for (Direction d : Direction.values()) {
                    if (p.equals(e.at) && d == e.to.getOpposite() || !(pipe.getConnection(d) instanceof PipeConnection c) || c.getPressure().getFirst() <= 0) continue;
                    BlockPos q = p.relative(d);
                    if (!level.isLoaded(q)) continue;
                    if (ALL.get(level).get(q.asLong()) == this) own = true;
                    else if (FluidPropagator.getPipe(level, q) != null) { if (been.add(q.asLong())) todo.add(q); }
                    else if (level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite()) != null && !(level.getBlockEntity(q) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity)) return false; // a valve or another line pushes here
                }
            }
            return own;
        }

        private void apart() {
            var m = ALL.get(level);
            if (m != null) for (BlockPos p : blocks) m.remove(p.asLong(), this);
            if (LIVE.get(level) instanceof Set<Net> l) l.remove(this);
            for (End e : ends) if (e.own.pushes() || e.own.draws()) LEFT.computeIfAbsent(level, k -> new HashSet<>()).add(e.at);
        }
    }

    /** What stands next to a line sees of it: goes straight through to the other ends. */
    record Tap(ServerLevel level, BlockPos pos, Direction side) implements IFluidHandler {
        @Nullable private Net net() { return at(level, pos); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { Net n = net(); return n == null ? FluidStack.EMPTY : n.pull(null, 1000, FluidAction.SIMULATE, pos.relative(side), n.end(pos, side)); }
        @Override public int getTankCapacity(int i) { return Config.bigPipeRate(); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return true; }
        @Override public int fill(FluidStack f, FluidAction a) { Net n = f.isEmpty() ? null : net(); return n == null ? 0 : n.push(f, a, pos.relative(side), n.end(pos, side), Integer.MAX_VALUE); }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { Net n = f.isEmpty() ? null : net(); return n == null ? FluidStack.EMPTY : n.pull(f, f.getAmount(), a, pos.relative(side), n.end(pos, side)); }
        @Override public FluidStack drain(int most, FluidAction a) { Net n = net(); return n == null ? FluidStack.EMPTY : n.pull(null, most, a, pos.relative(side), n.end(pos, side)); }
    }
    @Nullable static IFluidHandler tap(Level l, BlockPos p, @Nullable Direction side) { return side != null && BigPipeBlock.open(l, p, l.getBlockState(p), side) ? l instanceof ServerLevel s ? new Tap(s, p.immutable(), side) : SHUT : null; }
    /** The client only has to know that there is something. */
    private static final IFluidHandler SHUT = net.neoforged.neoforge.fluids.capability.templates.EmptyFluidHandler.INSTANCE;

    @Nullable
    static Net at(Level l, BlockPos p) {
        if (!(l instanceof ServerLevel s) || !s.isLoaded(p) || !BigPipeBlock.is(s.getBlockState(p))) return null;
        Net n = ALL.computeIfAbsent(l, k -> new Long2ObjectOpenHashMap<>()).get(p.asLong());
        return n != null ? n : join(s, p.immutable());
    }

    private static Net join(ServerLevel l, BlockPos first) {
        Net n = new Net(l);
        var all = ALL.get(l);
        LongOpenHashSet seen = new LongOpenHashSet();
        seen.add(first.asLong());
        n.blocks.add(first);
        for (int i = 0; i < n.blocks.size(); i++) {
            BlockPos p = n.blocks.get(i);
            BlockState s = l.getBlockState(p);
            all.put(p.asLong(), n);
            n.chunks.add(ChunkPos.asLong(p));
            for (Direction d : Direction.values()) if (s.getValue(BigPipeBlock.ARM.get(d))) {
                BlockPos q = p.relative(d);
                n.chunks.add(ChunkPos.asLong(q));
                if (!l.isLoaded(q)) continue;
                BlockState o = l.getBlockState(q);
                if (BigPipeBlock.is(o)) { if (o.getValue(BigPipeBlock.ARM.get(d.getOpposite())) && n.blocks.size() < LONGEST && seen.add(q.asLong())) n.blocks.add(q); }
                else {
                    if (!o.isAir()) n.ends.add(new End(q, p, d, BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, l, q, d.getOpposite())));
                    if (o.canBeReplaced()) n.open.add(new Outlet(l, new BlockFace(p, d)));
                }
            }
        }
        return n;
    }

    /** A piece came, went or turned an arm. */
    static void touch(Level l, BlockPos p) {
        var m = ALL.get(l);
        if (m == null) return;
        if (m.get(p.asLong()) instanceof Net n) n.apart();
        for (Direction d : Direction.values()) if (m.get(p.relative(d).asLong()) instanceof Net n) n.apart();
    }

    /** Something came to the side of a piece, or went from there. */
    static void met(Level l, BlockPos p, BlockPos q, boolean joined) {
        var m = ALL.get(l);
        if (m == null || !(m.get(p.asLong()) instanceof Net n)) return;
        boolean known = false;
        for (End e : n.ends) known |= e.at.equals(q) && e.from.equals(p);
        if (known != joined) n.apart();
    }

    static void chunk(ChunkEvent e) {
        var m = e.getLevel() instanceof Level l && !l.isClientSide ? ALL.get(l) : null;
        if (m == null || m.isEmpty()) return;
        long c = e.getChunk().getPos().toLong();
        Set<Net> gone = new HashSet<>();
        for (Net n : m.values()) if (n.chunks.contains(c)) gone.add(n);
        for (Net n : gone) n.apart();
    }
    static void unload(LevelEvent.Unload e) { if (e.getLevel() instanceof Level l) { ALL.remove(l); LIVE.remove(l); LEFT.remove(l); SPILT.remove(l); } }

    /** Only lines in which something moves are here. */
    static void tick(Level l) {
        if (l.getGameTime() % 20 == 0 && l instanceof ServerLevel s) spill(s);
        if (LEFT.remove(l) instanceof Set<BlockPos> s) for (BlockPos p : s) Push.afresh(l, p);
        if (!(LIVE.get(l) instanceof Set<Net> s) || s.isEmpty()) return;
        long now = l.getGameTime();
        for (Net n : List.copyOf(s)) if (now >= n.next && s.contains(n)) n.look();
    }

    /** The ends of the line that go on as pipes of Create: the block of the line and the way out of it. For whoever follows a pipe through it. */
    public static List<net.createmod.catnip.math.BlockFace> small(Level l, BlockPos p) {
        List<net.createmod.catnip.math.BlockFace> f = new ArrayList<>();
        if (at(l, p) instanceof Net n) for (End e : n.ends) if (e.pipe(l) != null) f.add(new net.createmod.catnip.math.BlockFace(e.from, e.to));
        return f;
    }

    /** What a machine has made runs out into the pipe at its flange by itself, down to whatever lies no higher. */
    static void serve(UnitBlockEntity u, List<UnitPort> all) {
        if (!u.pushes()) return;
        for (UnitPort p : all) {
            Direction d = u.side(p.face());
            BlockPos c = u.at(p), q = c.relative(d);
            if (!u.getLevel().isLoaded(q)) continue;
            BlockState s = u.getLevel().getBlockState(q);
            if (!BigPipeBlock.is(s)) continue;
            if (!s.getValue(BigPipeBlock.ARM.get(d.getOpposite()))) BigPipeBlock.greet(u.getLevel(), q);
            if (!u.gives(p) || !(at(u.getLevel(), q) instanceof Net n)) continue;
            var from = u.tank(p);
            // A second's worth at once, a unit works once a second.
            for (int i = 0; i < 20 && !from.isEmpty(); i++) {
                n.moved = 0;
                int k = n.push(from.getFluid(), IFluidHandler.FluidAction.EXECUTE, c, null, c.getY() + LIFT);
                if (k == 0) break;
                from.drain(k, IFluidHandler.FluidAction.EXECUTE);
            }
        }
    }

    /** One dye for everything that hangs together; a wet sponge takes it off. */
    static boolean paint(Level level, BlockPos p, ItemStack stack, Player player) {
        boolean clean = stack.is(Items.WET_SPONGE);
        DyeColor dye = clean ? null : DyeColor.getColor(stack);
        if (!clean && dye == null || !player.mayBuild()) return false;
        if (level.isClientSide || !(at(level, p) instanceof Net n)) return true;
        int c = clean ? 0 : dye.getId() + 1;
        boolean any = false;
        for (BlockPos q : List.copyOf(n.blocks)) if (BigPipeBlock.color(level, q) != c) { any = true; BigPipeBlock.color(level, q, c); }
        if (any && !clean) stack.consume(1, player);
        if (any) level.playSound(null, p, clean ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    private BigPipes() {}
}
