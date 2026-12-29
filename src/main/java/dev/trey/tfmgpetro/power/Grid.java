package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.world.chunk.TicketController;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The pylons of one dimension and the wires between them. Only numbers, so a line works through chunks nobody has loaded. */
public final class Grid extends SavedData {
    static final TicketController TICKETS = new TicketController(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "pylons"));

    static final class Node {
        final long pos;
        /** Whether the arms go along x. */
        final boolean alongX;
        final Set<Long> to = new LinkedHashSet<>();
        /** Gives power out here instead of taking it in; connected at all; keeps its chunks loaded. */
        boolean out, on = true, keep;
        /** A Line Transformer stands at it: 69 kV on the whole line. */
        boolean high;
        long in, gone;
        /** What went through its own plug this tick, and when that was all it can. */
        private long tick, full = Long.MIN_VALUE / 2;
        private double moved;
        int lastIn, lastOut;
        Net net;

        Node(long pos, boolean alongX) {
            this.pos = pos;
            this.alongX = alongX;
        }
    }

    /** All pylons that hang together. */
    static final class Net {
        final List<Node> nodes = new ArrayList<>();
        double energy;
        double wire;
        private long tick;
        private double in, out;
        /** The last tick somebody wanted more than there was. */
        long lacking = Long.MIN_VALUE / 2;
        int lastIn, lastOut;

        /** A second's worth: a line, not a battery. */
        boolean high() { for (Node n : nodes) if (n.high) return true; return false; }
        /** Five times the volts: a fifth of the amps, and next to nothing lost. */
        double rate() { return high() ? Config.highLineRate() : Config.lineRate(); }
        double room() { return rate() * 20.0; }
        double loss() { return loss(high()); }
        double loss(boolean high) { return Math.min(0.9, wire / 1000 * Config.lineLoss() / 100 / (high ? 10 : 1)); }
        private void now(long t) { if (tick != t) { tick = t; in = out = 0; } }
    }

    private final Map<Long, Node> nodes = new HashMap<>();
    private final List<Net> nets = new ArrayList<>();
    private boolean changed;

    public static Grid of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(new Factory<>(Grid::new, Grid::load), "tfmgpetro_grid"); }

    @Nullable Node node(BlockPos foot) {
        solve();
        return nodes.get(foot.asLong());
    }

    void add(BlockPos foot, boolean alongX) {
        if (nodes.containsKey(foot.asLong())) return;
        nodes.put(foot.asLong(), new Node(foot.asLong(), alongX));
        touch();
    }

    private void touch() {
        changed = true;
        setDirty();
    }

    static int cables(BlockPos a, BlockPos b) { return Strung.cables(a, b); }

    @Nullable BlockPos nearest(BlockPos p, int span) {
        BlockPos best = null;
        for (Node n : nodes.values()) {
            BlockPos q = BlockPos.of(n.pos);
            if (!q.equals(p) && n.to.size() < Strung.MOST && q.distSqr(p) <= (double) span * span && (best == null || q.distSqr(p) < best.distSqr(p))) best = q;
        }
        return best;
    }

    /** Takes the wire between two off. */
    void part(ServerLevel level, BlockPos a, BlockPos b) {
        Node x = nodes.get(a.asLong()), y = nodes.get(b.asLong());
        if (x == null || y == null || !x.to.contains(y.pos)) return;
        solve();
        x.to.remove(y.pos);
        y.to.remove(x.pos);
        touch();
        tell(level, x);
        tell(level, y);
    }

    /** @return what is wrong, empty if they are joined now */
    public String join(ServerLevel level, BlockPos a, BlockPos b) {
        Node x = nodes.get(a.asLong()), y = nodes.get(b.asLong());
        if (x == null || y == null) return "gone";
        if (x == y) return "same";
        if (a.distSqr(b) > (double) Config.lineSpan() * Config.lineSpan()) return "far";
        if (x.to.contains(y.pos)) return "joined";
        if (x.to.size() >= Strung.MOST || y.to.size() >= Strung.MOST) return "many";
        x.to.add(y.pos);
        y.to.add(x.pos);
        touch();
        tell(level, x);
        tell(level, y);
        return "";
    }

    /** Takes all wires off. @return how many cables that gives back */
    int cut(ServerLevel level, BlockPos p) {
        Node n = nodes.get(p.asLong());
        if (n == null || n.to.isEmpty()) return 0;
        solve();
        int back = 0;
        for (long q : n.to) {
            back += cables(p, BlockPos.of(q));
            Node o = nodes.get(q);
            if (o == null) continue;
            o.to.remove(n.pos);
            tell(level, o);
        }
        n.to.clear();
        touch();
        tell(level, n);
        return back;
    }

    int remove(ServerLevel level, BlockPos p) {
        int back = cut(level, p);
        Node n = nodes.get(p.asLong());
        if (n == null) return 0;
        if (n.keep) keep(level, p, false);
        nodes.remove(p.asLong());
        touch();
        return back;
    }

    /** Every pylon takes its share of what is in the line with it. */
    private void solve() {
        if (!changed) return;
        changed = false;
        Map<Node, Double> had = new HashMap<>();
        Map<Node, Long> lacked = new HashMap<>();
        for (Net o : nets) for (Node n : o.nodes) {
            had.put(n, o.energy / o.nodes.size());
            lacked.put(n, o.lacking);
        }
        for (Node n : nodes.values()) n.net = null;
        nets.clear();
        for (Node first : nodes.values()) {
            if (first.net != null) continue;
            Net net = new Net();
            nets.add(net);
            net.nodes.add(first);
            first.net = net;
            for (int i = 0; i < net.nodes.size(); i++) for (long q : net.nodes.get(i).to) {
                Node o = nodes.get(q);
                if (o == null) continue;
                net.wire += Math.sqrt(BlockPos.of(q).distSqr(BlockPos.of(net.nodes.get(i).pos))) / 2;
                if (o.net != null) continue;
                o.net = net;
                net.nodes.add(o);
            }
            for (Node n : net.nodes) {
                net.energy += had.getOrDefault(n, 0.0);
                net.lacking = Math.max(net.lacking, lacked.getOrDefault(n, net.lacking));
            }
            net.energy = Math.min(net.energy, net.room());
        }
    }

    // ---- power

    /** What still goes through the box at its foot this tick, whatever hangs on it: more needs a Line Transformer. */
    private static double plug(Node n, long time) {
        if (n.tick != time) { n.tick = time; n.moved = 0; }
        return Math.max(0, Config.lineRate() - n.moved);
    }
    private static void moved(Node n, long time, double x) { n.moved += x; if (n.moved >= Config.lineRate() - 1) n.full = time; }

    /** Into the line, past the plug. What does not come by way of a Line Transformer loses as much as on any line. */
    private double pour(Node n, long time, double most, boolean simulate) {
        n.net.now(time);
        double left = 1 - n.net.loss(n.high), x = Math.max(0, Math.min(Math.min(most, plug(n, time)), Math.min(n.net.rate() - n.net.in, (n.net.room() - n.net.energy) / left)));
        if (simulate || x <= 0) return x;
        n.net.energy += x * left;
        n.net.in += x;
        n.in += (long) x;
        moved(n, time, x);
        setDirty();
        return x;
    }
    private double draw(Node n, long time, double most, boolean simulate) {
        n.net.now(time);
        double x = Math.max(0, Math.min(Math.min(most, plug(n, time)), Math.min(n.net.rate() - n.net.out, n.net.energy)));
        if (simulate || x <= 0) return x;
        n.net.energy -= x;
        n.net.out += x;
        n.gone += (long) x;
        moved(n, time, x);
        setDirty();
        return x;
    }

    int put(long time, BlockPos p, int most, boolean simulate) {
        Node n = node(p);
        if (n == null || n.out || !n.on || most <= 0) return 0;
        int x = (int) pour(n, time, most, true);
        return simulate || x == 0 ? x : (int) Math.round(pour(n, time, x, false));
    }

    /** A Power Duct at its foot: both ways by itself, like a transformer, whatever wires and FE do there. */
    void level(long time, BlockPos p, dev.trey.tfmgpetro.duct.DuctNet d) {
        Node n = node(p);
        if (n == null || !n.on) return;
        double a = d.fill(), b = n.net.energy / n.net.room(), x = Math.abs(a - b) / (1 / d.room() + 1 / n.net.room());
        if (a > b + 0.02) d.take(pour(n, time, Math.min(x, d.spare()), false));
        else if (b > a + 0.02) d.put(draw(n, time, Math.min(x, d.space()), false));
    }

    int take(long time, BlockPos p, int most, boolean simulate) {
        Node n = node(p);
        if (n == null || !n.out || !n.on || most <= 0) return 0;
        int x = (int) draw(n, time, most, true);
        return simulate || x == 0 ? x : (int) Math.round(draw(n, time, x, false));
    }

    // ---- at 69 kV, both ways

    /** 0 to 1, or -1 if no pylon stands there or it is switched off. Marks the line as high voltage. */
    public double highFill(BlockPos p) {
        Node n = node(p);
        if (n == null || !n.on) return -1;
        if (!n.high) { n.high = true; setDirty(); }
        return n.net.energy / n.net.room();
    }
    public double highRoom(BlockPos p) { return node(p) instanceof Node n ? n.net.room() : 1; }
    /** @return what went in */
    public double highPut(long time, BlockPos p, double most) {
        Node n = node(p);
        if (n == null || !n.on || !n.high) return 0;
        n.net.now(time);
        double left = 1 - n.net.loss(), x = Math.max(0, Math.min(most, Math.min(n.net.rate() - n.net.in, (n.net.room() - n.net.energy) / left)));
        n.net.energy += x * left;
        n.net.in += x;
        n.in += (long) x;
        setDirty();
        return x;
    }
    public double highTake(long time, BlockPos p, double most) {
        Node n = node(p);
        if (n == null || !n.on || !n.high) return 0;
        n.net.now(time);
        double x = Math.max(0, Math.min(most, Math.min(n.net.rate() - n.net.out, n.net.energy)));
        n.net.energy -= x;
        n.net.out += x;
        n.gone += (long) x;
        setDirty();
        return x;
    }
    public void lower(BlockPos p) { if (node(p) instanceof Node n && n.high) { n.high = false; setDirty(); } }

    void lacks(long time, BlockPos p) {
        Node n = node(p);
        // Only when the line really is empty. Somebody with a large buffer, or more than one plug can pass, is no shortage.
        if (n != null && n.out && n.on && n.net.energy < n.net.room() * 0.03) n.net.lacking = time;
    }

    void second() {
        solve();
        for (Net net : nets) {
            net.lastIn = net.lastOut = 0;
            for (Node n : net.nodes) {
                n.lastIn = (int) (n.in / 20);
                n.lastOut = (int) (n.gone / 20);
                n.in = n.gone = 0;
                net.lastIn += n.lastIn;
                net.lastOut += n.lastOut;
            }
        }
    }

    // ---- switching

    public void out(BlockPos p, boolean out) {
        Node n = node(p);
        if (n == null || n.out == out) return;
        n.out = out;
        setDirty();
    }

    /** @return whether it keeps them loaded now */
    boolean keep(ServerLevel level, BlockPos p, boolean on) {
        Node n = nodes.get(p.asLong());
        if (n == null || on && !n.keep && nodes.values().stream().filter(x -> x.keep).count() >= Config.pylonsKeep()) return false;
        n.keep = on;
        ChunkPos c = new ChunkPos(p);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) TICKETS.forceChunk(level, p, c.x + x, c.z + z, on, true);
        setDirty();
        return on;
    }

    /** Pylons that are loaded show their wires. */
    private static void tell(ServerLevel level, Node n) {
        BlockPos p = BlockPos.of(n.pos);
        if (level.isLoaded(p) && level.getBlockEntity(p) instanceof PylonBlockEntity b) b.wires();
    }

    public boolean wired(BlockPos p) { return node(p) instanceof Node n && !n.to.isEmpty(); }
    long[] wires(BlockPos p) {
        Node n = nodes.get(p.asLong());
        return n == null ? new long[0] : n.to.stream().mapToLong(x -> x).toArray();
    }

    boolean alongX(long p) { return nodes.containsKey(p) && nodes.get(p).alongX; }

    // ---- for the control room, loaded or not: flow through this one, in, out of the whole line, level, short, on, 1 Line Transformer here 2 elsewhere, plug at its limit, gives

    @Nullable
    public double[] read(ServerLevel level, BlockPos p) {
        Node n = node(p);
        if (n == null) return null;
        return new double[]{Math.max(n.lastOut, n.lastIn), n.net.lastIn, n.net.lastOut, Math.round(n.net.energy * 100 / n.net.room()), level.getGameTime() - n.net.lacking < 60 ? 1 : 0, n.on ? 1 : 0, n.high ? 1 : n.net.high() ? 2 : 0, level.getGameTime() - n.full < 60 ? 1 : 0, n.lastOut > n.lastIn ? 1 : 0};
    }

    public void on(BlockPos p, boolean on) {
        Node n = node(p);
        if (n == null || n.on == on) return;
        n.on = on;
        setDirty();
    }

    // ---- saving

    private static Grid load(CompoundTag t, HolderLookup.Provider r) {
        Grid g = new Grid();
        for (Tag x : t.getList("Nodes", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Node n = new Node(c.getLong("Pos"), c.getBoolean("X"));
            for (long q : c.getLongArray("To")) n.to.add(q);
            n.out = c.getBoolean("Out");
            n.on = c.getBoolean("On");
            n.keep = c.getBoolean("Keep");
            n.high = c.getBoolean("High");
            g.nodes.put(n.pos, n);
            Net alone = new Net(); // solve() adds the shares up again
            alone.nodes.add(n);
            alone.energy = c.getDouble("Energy");
            g.nets.add(alone);
        }
        g.changed = true;
        return g;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        solve();
        ListTag l = new ListTag();
        for (Node n : nodes.values()) {
            CompoundTag c = new CompoundTag();
            c.putLong("Pos", n.pos);
            c.putBoolean("X", n.alongX);
            c.putLongArray("To", n.to.stream().mapToLong(x -> x).toArray());
            c.putBoolean("Out", n.out);
            c.putBoolean("On", n.on);
            c.putBoolean("Keep", n.keep);
            c.putBoolean("High", n.high);
            c.putDouble("Energy", n.net.energy / n.net.nodes.size());
            l.add(c);
        }
        t.put("Nodes", l);
        return t;
    }

    /** For the self-test. */
    static Grid copy(Grid g, HolderLookup.Provider r) { return load(g.save(new CompoundTag(), r), r); }
}
