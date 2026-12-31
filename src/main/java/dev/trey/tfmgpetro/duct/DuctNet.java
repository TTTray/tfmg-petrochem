package dev.trey.tfmgpetro.duct;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import dev.trey.tfmgpetro.power.PoleBlock;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * All ducts, or all trays, that hang together: one amount of power, however long they are. The blocks know nothing and nothing of them ticks.
 * Found by walking along the blocks when somebody asks, forgotten when one of them changes.
 */
public final class DuctNet implements Tank {
    /** Longest that is followed. */
    private static final int LONGEST = 16_384;
    /** How many ticks of its rate it holds, so that everything on it has time to answer. */
    private static final int TICKS = 4;

    private static final class Here {
        final Map<Long, DuctNet> at = new HashMap<>();
        /** What the pieces of a net that was taken apart have left, until they are joined again. */
        final Map<Long, Double> left = new HashMap<>();
        final Set<DuctNet> all = new java.util.LinkedHashSet<>();
    }
    private static final Map<Level, Here> LEVELS = new WeakHashMap<>();

    public final boolean high;
    private final ServerLevel level;
    private final List<Long> cells = new ArrayList<>();
    private final Set<Long> edges = new HashSet<>();
    private final List<BlockCapabilityCache<IEnergyStorage, Direction>> ends = new ArrayList<>();
    private double energy;
    private long tick;
    private double in, out, sumOut;
    private double flow;
    private long lacking = Long.MIN_VALUE / 2;

    /** What a voltmeter would show: sags as the line runs empty. */
    public double volts() { double f = fill(); return f < 0.002 ? 0 : (high ? Config.highVolts() : Config.lowVolts()) * Math.min(1, 0.9 + f / 6); }
    /** FE per tick as watts, as Power Grid is set, or as this pack has it without Power Grid. */
    public static double watts(double fe) { return fe / (dev.trey.tfmgpetro.power.Wires.ON ? dev.trey.tfmgpetro.power.Worth.fePerWatt() : 0.184); }
    /** 13.8 kV, 69 kV, 480 V */
    public static String show(double v, String unit) { return v >= 1e6 ? cut(v / 1e6, 2) + " M" + unit : v >= 1e3 ? cut(v / 1e3, v >= 1e4 ? 1 : 2) + " k" + unit : Math.round(v) + " " + unit; }
    private static String cut(double v, int most) { return java.math.BigDecimal.valueOf(v).setScale(most, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }

    private DuctNet(ServerLevel level, boolean high) {
        this.level = level;
        this.high = high;
    }

    public double rate() { return high ? Config.ductRate() : Config.trayRate(); }
    public double room() { return rate() * TICKS; }
    /** 0 to 1. Everything goes by this: generators fill it up, transformers level it, batteries keep it from running empty. */
    public double fill() { return energy / room(); }
    public double energy() { return energy; }
    public int size() { return cells.size(); }
    /** How many of its blocks are poles. */
    public int poles() { return poles; }
    private int poles;
    /** FE per tick that left it, over the last second. */
    public double flow() { return flow; }
    /** Somebody wanted more than there was in the last seconds. */
    public boolean lacks() { return level.getGameTime() - lacking < 60; }

    private void now() { long t = level.getGameTime(); if (t != tick) { tick = t; in = out = 0; was = fill(); able = offers; offers = 0; } }
    private double was, able, offers;
    /** A generator says what it could give at most. @return the part of that it should count with: together they never offer more than the line carries, or the first ones would do all the work */
    public double offer(double most) { now(); offers += most; return able <= rate() ? 1 : rate() / able; }
    /** How full it was when this tick began: the same for every generator on it, so they share the work alike. */
    public double before() { now(); return was; }

    /** @return what went in */
    public double put(double most) {
        now();
        double n = Math.max(0, Math.min(Math.min(most, room() - energy), rate() - in));
        in += n;
        energy += n;
        return n;
    }
    public double space() { now(); return Math.max(0, Math.min(room() - energy, rate() - in)); }

    /** @return what came out */
    public double take(double most) {
        now();
        double n = Math.max(0, Math.min(Math.min(most, energy), rate() - out));
        out += n;
        sumOut += n;
        energy -= n;
        return n;
    }
    public double spare() { now(); return Math.max(0, Math.min(energy, rate() - out)); }

    /** Trays feed whatever takes FE: users first, all alike when there is too little; batteries get what is over and help out when it runs low. */
    private void tick() {
        now();
        if (level.getGameTime() % 20 == 0) { flow = sumOut / 20; sumOut = 0; }
        if (ends.isEmpty()) return;
        List<IEnergyStorage> users = null, stores = null;
        int[] wants = null;
        double all = 0;
        int most = (int) Math.min(Integer.MAX_VALUE, rate());
        for (var c : ends) {
            IEnergyStorage e = c.getCapability();
            if (e == null || !e.canReceive()) continue;
            if (e.canExtract()) { if (stores == null) stores = new ArrayList<>(); stores.add(e); continue; }
            int w = e.receiveEnergy(most, true);
            if (w <= 0) continue;
            if (users == null) { users = new ArrayList<>(); wants = new int[ends.size()]; }
            wants[users.size()] = w;
            users.add(e);
            all += w;
        }
        if (stores != null && (energy < room() * 0.3 || all > spare())) {
            double need = Math.max(room() * 0.3 - energy, all - spare());
            for (IEnergyStorage e : stores) if (need >= 1) { int n = e.extractEnergy((int) Math.min(need, Math.min(most, space())), false); if (n > 0) { put(n); need -= n; } }
        }
        if (users != null) {
            double have = spare(), part = all <= have ? 1 : have / all;
            if (part < 0.999) lacking = level.getGameTime();
            for (int i = 0; i < users.size(); i++) {
                int n = (int) Math.min(part < 1 ? wants[i] * part : wants[i], spare());
                if (n > 0) take(Math.max(0, users.get(i).receiveEnergy(n, false)));
            }
        }
        if (stores != null && energy > room() * 0.75) for (IEnergyStorage e : stores) {
            int n = (int) Math.min(energy - room() * 0.75, spare());
            if (n <= 0) break;
            take(Math.max(0, e.receiveEnergy(n, false)));
        }
    }

    // ---- finding them

    private static Here here(Level l) { return LEVELS.computeIfAbsent(l, x -> new Here()); }

    @Nullable
    public static DuctNet at(Level l, BlockPos p) {
        if (!(l instanceof ServerLevel s) || !s.isLoaded(p)) return null;
        DuctNet n = here(l).at.get(p.asLong());
        if (n != null) return n;
        BlockState b = s.getBlockState(p);
        if (b.getBlock() instanceof PoleBlock x && b.getValue(PoleBlock.PART) == 0) return join(s, p.immutable(), x.high);
        return b.getBlock() instanceof DuctBlock d ? join(s, p.immutable(), d.high) : b.getBlock() instanceof CabinetBlock c && CabinetBlock.lower(b) ? join(s, p.immutable(), c.high) : null;
    }

    /** Whether the line goes out of this block there: along an arm, or through the bus of a cabinet. */
    public static boolean open(BlockState s, Direction d, boolean high) {
        return s.getBlock() instanceof DuctBlock b ? b.high == high && s.getValue(DuctBlock.ARM.get(d)) : s.getBlock() instanceof CabinetBlock c ? c.high == high && CabinetBlock.bus(s, d) : s.getBlock() instanceof PoleBlock x && x.high == high && x.fits(s, d);
    }

    /** The line that a machine at p touches with that side: a duct with an arm towards it, the foot of a pole or the bus of a cabinet. */
    @Nullable
    public static DuctNet beside(Level l, BlockPos p, Direction d, boolean high) {
        BlockPos q = p.relative(d);
        return l.isLoaded(q) && open(l.getBlockState(q), d.getOpposite(), high) ? at(l, q) : null;
    }

    private static DuctNet join(ServerLevel l, BlockPos first, boolean kind) {
        Here h = here(l);
        DuctNet n = new DuctNet(l, kind);
        List<BlockPos> found = new ArrayList<>(List.of(first));
        Set<Long> seen = new HashSet<>(Set.of(first.asLong()));
        for (int i = 0; i < found.size(); i++) {
            BlockPos p = found.get(i);
            BlockState s = l.getBlockState(p);
            n.cells.add(p.asLong());
            if (h.at.put(p.asLong(), n) instanceof DuctNet old && old != n) h.all.remove(old);
            if (h.left.remove(p.asLong()) instanceof Double e) n.energy += e;
            boolean pole = s.getBlock() instanceof PoleBlock;
            if (pole) n.poles++;
            if (pole && l.getBlockEntity(p) instanceof dev.trey.tfmgpetro.power.PoleBlockEntity b) for (BlockPos q : b.wires()) {
                if (!l.isLoaded(q)) n.edges.add(ChunkPos.asLong(q));
                else if (l.getBlockState(q).getBlock() instanceof PoleBlock x && x.high == kind && found.size() < LONGEST && seen.add(q.asLong())) found.add(q);
            }
            for (Direction d : Direction.values()) if (open(s, d, kind)) {
                BlockPos q = p.relative(d);
                if (!l.isLoaded(q)) { n.edges.add(ChunkPos.asLong(q)); continue; }
                BlockState o = l.getBlockState(q);
                // Two rows of cabinets that do not look the same way are not one row.
                if (open(o, d.getOpposite(), kind) && !(pole && o.getBlock() instanceof PoleBlock) && !(s.getBlock() instanceof CabinetBlock && o.getBlock() instanceof CabinetBlock && s.getValue(CabinetBlock.FACING) != o.getValue(CabinetBlock.FACING))) { if (found.size() < LONGEST && seen.add(q.asLong())) found.add(q); }
                else if (!kind && !(s.getBlock() instanceof CabinetBlock) && !(o.getBlock() instanceof DuctBlock) && !(o.getBlock() instanceof DuctBlock.Plugged t && !t.takesFe())) n.ends.add(BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, l, q, d.getOpposite()));
            }
        }
        n.energy = Math.min(n.energy, n.room());
        h.all.add(n);
        return n;
    }

    /** A block of it came, went or turned an arm. */
    public static void touch(Level l, BlockPos p) {
        if (!(l instanceof ServerLevel)) return;
        apart(l, p);
        for (Direction d : Direction.values()) apart(l, p.relative(d));
    }

    private static void apart(Level l, BlockPos p) { if (here(l).at.get(p.asLong()) instanceof DuctNet n) n.apart(); }

    private void apart() {
        Here h = here(level);
        h.all.remove(this);
        double each = energy / Math.max(1, cells.size());
        for (long c : cells) if (h.at.get(c) == this) {
            h.at.remove(c);
            if (each > 0) h.left.put(c, each);
        }
        cells.clear();
        energy = 0;
    }

    public static void gone(Level l, BlockPos p) { here(l).left.remove(p.asLong()); }

    /** What FE cables and other machines find at the end of a tray. They may only push into it; it hands out by itself. */
    record Socket(ServerLevel level, BlockPos pos) implements IEnergyStorage {
        @Override public int receiveEnergy(int n, boolean simulate) {
            DuctNet t = at(level, pos);
            if (t == null || n <= 0) return 0;
            int k = (int) Math.min(n, t.space());
            return simulate || k <= 0 ? Math.max(0, k) : (int) t.put(k);
        }
        @Override public int extractEnergy(int n, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { DuctNet t = at(level, pos); return t == null ? 0 : (int) t.energy; }
        @Override public int getMaxEnergyStored() { return Config.trayRate() * TICKS; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }

    static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> { if (e.getLevel() instanceof ServerLevel l && LEVELS.get(l) instanceof Here h && !h.all.isEmpty()) for (DuctNet n : List.copyOf(h.all)) n.tick(); });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (!(e.getLevel() instanceof ServerLevel l) || !(LEVELS.get(l) instanceof Here h)) return;
            long c = e.getChunk().getPos().toLong();
            for (DuctNet n : List.copyOf(h.all)) if (n.edges.contains(c)) n.apart(); // it goes on there
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (!(e.getLevel() instanceof ServerLevel l) || !(LEVELS.get(l) instanceof Here h) || h.all.isEmpty()) return;
            ChunkPos c = e.getChunk().getPos();
            for (DuctNet n : List.copyOf(h.all)) if (n.cells.stream().anyMatch(x -> ChunkPos.asLong(BlockPos.of(x)) == c.toLong())) n.apart();
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> { if (e.getLevel() instanceof Level l) LEVELS.remove(l); });
    }

    /** Self-test only. */
    public static void testTick(ServerLevel l) { if (LEVELS.get(l) instanceof Here h) for (DuctNet n : List.copyOf(h.all)) n.tick(); }
}
