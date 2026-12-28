package dev.trey.tfmgpetro.duct;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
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
public final class DuctNet {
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
    /** FE per tick that left it, over the last second. */
    public double flow() { return flow; }
    /** Somebody wanted more than there was in the last seconds. */
    public boolean lacks() { return level.getGameTime() - lacking < 60; }

    private void now() { long t = level.getGameTime(); if (t != tick) { tick = t; in = out = 0; } }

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
        return s.getBlockState(p).getBlock() instanceof DuctBlock b ? join(s, p.immutable(), b) : null;
    }

    private static DuctNet join(ServerLevel l, BlockPos first, DuctBlock kind) {
        Here h = here(l);
        DuctNet n = new DuctNet(l, kind.high);
        List<BlockPos> found = new ArrayList<>(List.of(first));
        Set<Long> seen = new HashSet<>(Set.of(first.asLong()));
        for (int i = 0; i < found.size(); i++) {
            BlockPos p = found.get(i);
            BlockState s = l.getBlockState(p);
            n.cells.add(p.asLong());
            if (h.at.put(p.asLong(), n) instanceof DuctNet old && old != n) h.all.remove(old);
            if (h.left.remove(p.asLong()) instanceof Double e) n.energy += e;
            for (Direction d : Direction.values()) if (s.getValue(DuctBlock.ARM.get(d))) {
                BlockPos q = p.relative(d);
                if (!l.isLoaded(q)) { n.edges.add(ChunkPos.asLong(q)); continue; }
                if (l.getBlockState(q).is(kind)) { if (found.size() < LONGEST && seen.add(q.asLong())) found.add(q); }
                else if (!kind.high) n.ends.add(BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, l, q, d.getOpposite()));
            }
        }
        n.energy = Math.min(n.energy, n.room());
        h.all.add(n);
        return n;
    }

    /** A block of it came, went or turned an arm. */
    static void touch(Level l, BlockPos p) {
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

    static void gone(Level l, BlockPos p) { here(l).left.remove(p.asLong()); }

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
    static void testTick(ServerLevel l) { if (LEVELS.get(l) instanceof Here h) for (DuctNet n : List.copyOf(h.all)) n.tick(); }
}
