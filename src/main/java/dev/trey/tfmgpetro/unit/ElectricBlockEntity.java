package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Tank;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Generators and transformers. A generator makes what the duct behind it has room for, the less the fuller it is, so that several share by
 * themselves; its shaft pays for exactly that, a little later and evenly, and never more than the rotation has left. A transformer levels a duct
 * with a tray, whichever way, and loses a little.
 */
public class ElectricBlockEntity extends UnitBlockEntity {
    /** A flange for a duct (1) or a tray (2): block counted as in {@link UnitPort}. */
    public record Port(int kind, int r, int u, int b, UnitPort.Face face) {}
    private static final int DUCT = 1, TRAY = 2, LINE = 3;

    /** FE per tick it makes or passes: now, and averaged over a second. */
    private double now, sum;
    private int count, shown;
    /** SU it has made power from and the shaft has not paid yet; below zero what is paid already. */
    private double debt, mean;
    private String says = "";
    private boolean greeted;

    public ElectricBlockEntity(BlockPos p, BlockState s) { super(p, s); }

    static boolean electric(UnitKind k) { return k == UnitKind.GENERATOR || k == UnitKind.SMALL_GENERATOR || k == UnitKind.TRANSFORMER || k == UnitKind.BIG_TRANSFORMER || k == UnitKind.LINE_TRANSFORMER || k == UnitKind.BIG_MOTOR; }
    public static boolean generates(UnitKind k) { return k == UnitKind.GENERATOR || k == UnitKind.SMALL_GENERATOR; }
    public boolean generator() { return generates(kind); }

    private static final java.util.Map<UnitKind, List<Port>> PORTS = new java.util.EnumMap<>(java.util.Map.of(
            UnitKind.GENERATOR, List.of(new Port(DUCT, 3, 1, 8, UnitPort.Face.BEHIND), new Port(DUCT, 0, 1, 8, UnitPort.Face.LEFT), new Port(DUCT, 6, 1, 8, UnitPort.Face.RIGHT)),
            UnitKind.BIG_MOTOR, List.of(new Port(DUCT, 2, 1, 6, UnitPort.Face.BEHIND), new Port(DUCT, 0, 1, 6, UnitPort.Face.LEFT), new Port(DUCT, 4, 1, 6, UnitPort.Face.RIGHT)),
            UnitKind.SMALL_GENERATOR, List.of(new Port(DUCT, 2, 1, 5, UnitPort.Face.BEHIND), new Port(DUCT, 0, 1, 5, UnitPort.Face.LEFT), new Port(DUCT, 4, 1, 5, UnitPort.Face.RIGHT)),
            UnitKind.TRANSFORMER, List.of(new Port(DUCT, 1, 2, 1, UnitPort.Face.TOP), new Port(DUCT, 1, 1, 2, UnitPort.Face.BEHIND), new Port(TRAY, 1, 1, 0, UnitPort.Face.FRONT), new Port(TRAY, 0, 0, 1, UnitPort.Face.LEFT), new Port(TRAY, 2, 0, 1, UnitPort.Face.RIGHT)),
            UnitKind.BIG_TRANSFORMER, List.of(new Port(DUCT, 2, 3, 1, UnitPort.Face.TOP), new Port(DUCT, 2, 1, 3, UnitPort.Face.BEHIND), new Port(TRAY, 2, 1, 0, UnitPort.Face.FRONT), new Port(TRAY, 0, 0, 1, UnitPort.Face.LEFT), new Port(TRAY, 4, 0, 1, UnitPort.Face.RIGHT)),
            UnitKind.LINE_TRANSFORMER, List.of(new Port(DUCT, 2, 1, 0, UnitPort.Face.FRONT), new Port(DUCT, 0, 0, 1, UnitPort.Face.LEFT), new Port(DUCT, 4, 0, 1, UnitPort.Face.RIGHT), new Port(LINE, 2, 0, 3, UnitPort.Face.BEHIND))));
    public static List<Port> plugs(UnitKind k) { return PORTS.getOrDefault(k, List.of()); }

    private BlockPos at(Port p) { return worldPosition.relative(facing().getCounterClockWise(), kind.left() + p.r).relative(facing().getOpposite(), p.b).above(p.u); }

    /** 1 where a duct goes in, 2 for a tray, 0 for nothing. */
    public static int portAt(Level l, BlockPos q, Direction side) {
        if (UnitIndex.of(l).get(q) instanceof ElectricBlockEntity e && e.sections() > 0) for (Port p : plugs(e.kind)) if (e.side(p.face) == side && e.at(p).equals(q)) return p.kind;
        return 0;
    }
    /** Where a duct is joined to this generator, for the stub that is drawn there: the port, and its side as the model has it. */
    public List<Port> joints() {
        List<Port> l = new ArrayList<>(3);
        if (generator() && sections() > 0) for (Port p : plugs(kind)) { Direction d = side(p.face); if (DuctNet.open(level.getBlockState(at(p).relative(d)), d.getOpposite(), true)) l.add(p); }
        return l;
    }
    public static boolean is(Level l, BlockPos q) { return UnitIndex.of(l).get(q) instanceof ElectricBlockEntity; }

    /** Where the shaft of a generator goes in: the middle of its front. */
    @Nullable BlockPos shaftAt() { return generator() || kind == UnitKind.BIG_MOTOR ? worldPosition.above(kind.high / 2) : null; }
    /** Where it comes out again: the middle of its back. */
    @Nullable BlockPos shaftEnd() { return generator() ? shaftAt().relative(facing().getOpposite(), kind.deep - 1) : null; }
    /** Which side of a block a cable or a shaft goes to, null for none. */
    @Nullable
    UnitPort.Face pads(BlockPos p) {
        if (p.equals(shaftAt())) return UnitPort.Face.FRONT;
        if (p.equals(shaftEnd())) return UnitPort.Face.BEHIND;
        for (Port x : plugs(kind)) if (at(x).equals(p)) return x.face;
        return null;
    }
    @Nullable private ShaftBlockEntity shaft() { return shaftAt() instanceof BlockPos p && level.getBlockEntity(p) instanceof ShaftBlockEntity s ? s : null; }

    /** The first power duct on it. */
    @Nullable public DuctNet duct() { List<DuctNet> l = nets(DUCT); return l.isEmpty() ? null : l.getFirst(); }
    private List<DuctNet> nets(int kind) {
        List<DuctNet> l = new ArrayList<>(3);
        for (Port p : plugs(this.kind)) if (p.kind == kind) {
            Direction d = side(p.face);
            if (DuctNet.beside(level, at(p), d, kind == DUCT) instanceof DuctNet n && !l.contains(n)) l.add(n);
        }
        return l;
    }

    // ---- the two sides of a transformer: 0 the high one (13.8 kV, or 69 kV), 1 the low one (480 V, or 13.8 kV)

    /** Behind a pair of screws where that side has no line of its own: a few ticks of power. */
    static final class Buffer implements Tank {
        double energy;
        private final double room;
        Buffer(double room) { this.room = room; }
        @Override public double room() { return room; }
        @Override public double fill() { return energy / room; }
        @Override public double spare() { return energy; }
        @Override public double space() { return Math.max(0, room - energy); }
        @Override public double take(double most) { double n = Math.max(0, Math.min(most, energy)); energy -= n; return n; }
        @Override public double put(double most) { double n = Math.max(0, Math.min(most, space())); energy += n; return n; }
    }
    private final Buffer[] buffers = new Buffer[2];
    private Buffer buffer(int side) { return buffers[side] != null ? buffers[side] : (buffers[side] = new Buffer(passes() * 4)); }
    /** FE per tick it can pass. */
    public double passes() { return kind == UnitKind.LINE_TRANSFORMER ? Config.highLineRate() : kind == UnitKind.TRANSFORMER ? Config.transformerRate() : Config.bigTransformerRate(); }
    public boolean transforms() { return kind == UnitKind.TRANSFORMER || kind == UnitKind.BIG_TRANSFORMER || kind == UnitKind.LINE_TRANSFORMER; }
    public double sideVolts(int side) { return kind == UnitKind.LINE_TRANSFORMER ? side == 0 ? 69_000 : Config.highVolts() : side == 0 ? Config.highVolts() : Config.lowVolts(); }
    /** Both screws of that side have a wire. */
    protected boolean wired(int side) { return false; }
    /** May move power just now. */
    protected boolean may() { return sections() > 0 && !held() && !tripped() && limit() > 0; }

    /** What that side draws from and feeds: its lines, at 69 kV the pylon, and failing that its screws. */
    public List<Tank> tanks(int side) {
        List<Tank> l = new ArrayList<>(3);
        if (kind != UnitKind.LINE_TRANSFORMER) l.addAll(nets(side == 0 ? DUCT : TRAY));
        else if (side == 1) l.addAll(nets(DUCT));
        else if (pylon() instanceof BlockPos q && level instanceof net.minecraft.server.level.ServerLevel s && dev.trey.tfmgpetro.power.Grid.of(s).highFill(q) >= 0) l.add(pole(dev.trey.tfmgpetro.power.Grid.of(s), q));
        if (l.isEmpty() && wired(side)) l.add(buffer(side));
        return l;
    }
    /** The line on the pylon behind, as one more thing to fill and empty. */
    private Tank pole(dev.trey.tfmgpetro.power.Grid g, BlockPos q) {
        return new Tank() {
            @Override public double room() { return g.highRoom(q); }
            @Override public double fill() { return Math.max(0, g.highFill(q)); }
            @Override public double spare() { return fill() * room(); }
            @Override public double space() { return (1 - fill()) * room(); }
            @Override public double take(double most) { return g.highTake(level.getGameTime(), q, most); }
            @Override public double put(double most) { return g.highPut(level.getGameTime(), q, most); }
        };
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide || kind == UnitKind.BIG_MOTOR) return;
        now = 0;
        boolean may = sections() > 0 && !held() && !tripped() && limit() > 0;
        if (generator()) generate(may); else if (may) if (kind == UnitKind.LINE_TRANSFORMER) line(); else level();
        sum += now;
        if (++count >= 20) { shown = (int) Math.round(sum / count); sum = count = 0; }
    }

    // ---- generator

    /** SU per RPM at full load. */
    private double most() { return kind == UnitKind.GENERATOR ? Config.generatorStress() : Config.smallGeneratorStress(); }

    private void generate(boolean may) {
        ShaftBlockEntity s = shaft();
        if (s == null) return;
        double rpm = s.turns(), fe = Config.generatorFePerSu(), su = 0;
        // A little is left to the others on the shaft, or the next cogwheel would stall it.
        double free = Math.min(most() * rpm, s.spare() * 0.99);
        says = rpm == 0 ? "no_rotation" : "";
        if (may && rpm > 0 && !s.over() && debt < most() * rpm) {
            List<DuctNet> l = nets(DUCT);
            if (l.isEmpty()) says = "no_duct";
            double can = Math.min(free, most() * rpm * limit() / 100) * fe;
            for (DuctNet n : l) {
                double p = Math.min(can - now, n.offer(can) * Math.clamp((1 - n.before()) * 2.5, 0, 1) * most() * rpm * fe);
                if (p > 0) now += n.put(p);
            }
            su = now / fe;
            if (now >= can * 0.98 && free < most() * rpm * 0.97) says = "short";
        } else if (s.over()) says = "over";
        mean += (su - mean) * 0.2;
        if (rpm == 0) return;
        debt = Math.max(-most() * rpm, debt + su - (s.over() ? 0 : s.load() * rpm)); // what it paid too much counts for the next tick
        boolean must = s.over() || s.load() * rpm > free;
        if (!must && (level.getGameTime() + worldPosition.hashCode()) % 5 != 0) return;
        // With half a tick's full load owed it pays all it can, or at its limit it would have to pause again and again.
        double want = (debt > most() * rpm / 2 ? free : Math.clamp(mean + debt / 6, 0, free)) / rpm; // what it still owes within a third of a second, or it would have to pause at a high load
        if (want * rpm < 1) want = 0;
        if (must || Math.abs(want - s.load()) > s.load() * 0.01 || want == 0) s.load((float) want);
    }

    // ---- transformer

    private void level() {
        double left = passes() * limit() / 100.0, keep = 1 - Config.transformerLoss() / 100;
        List<Tank> high = tanks(0), low = tanks(1);
        says = high.isEmpty() ? "no_duct" : low.isEmpty() ? "no_tray" : "";
        double rate = left;
        for (Tank h : high) for (Tank t : low) {
            double a = h.fill(), b = t.fill();
            // Down as soon as there is more above; up only when the duct is all but empty, so that batteries can start a plant that stands still.
            Tank from = a > b ? h : b > a + 0.25 ? t : null, to = from == h ? t : h;
            if (from == null || left <= 0) continue;
            double x = Math.min(Math.min(left, Math.abs(a - b) / (1 / h.room() + 1 / t.room())), Math.min(from.spare(), to.space() / keep));
            if (x <= 0) continue;
            x = from.take(x);
            to.put(x * keep);
            left -= x;
            now += x * keep;
        }
        if (left < rate * 0.02 && low.stream().anyMatch(Tank::lacks)) says = "full";
    }

    /** Self-test only: something else on the shaft. */
    public static void testLoad(Level l, BlockPos p, float perRpm) { if (l.getBlockEntity(p) instanceof ShaftBlockEntity s) s.load(perRpm); }

    /** Between the duct and a pylon that stands behind it: up to 69 kV there, down again at the other end. Its screws do for either. */
    private void line() {
        List<Tank> l = tanks(1), far = tanks(0);
        BlockPos q = pylon();
        says = l.isEmpty() ? "no_duct" : far.isEmpty() ? q == null ? "no_pylon" : "pylon_off" : "";
        if (!says.isEmpty()) return;
        if (q != null && far.getFirst() != buffers[0] && !dev.trey.tfmgpetro.power.Grid.of((net.minecraft.server.level.ServerLevel) level).wired(q)) says = "no_wire";
        double left = passes() * limit() / 100.0, keep = 1 - Config.transformerLoss() / 100;
        Tank f = far.getFirst();
        for (Tank n : l) {
            double b = f.fill(), room = f.room(), a = n.fill(), x = Math.min(left, Math.abs(a - b) / (1 / n.room() + 1 / room));
            // A line is a second's worth of power and a duct a fifth of that, so both ends settle in the middle and the power goes where it is used.
            if (a > b + 0.02) { double t = f.put(Math.min(x, n.spare()) * keep) / keep; n.take(t); left -= t; now += t * keep; }
            else if (b > a + 0.02) { double t = f.take(Math.min(x, n.space() / keep)); n.put(t * keep); left -= t; now += t * keep; }
            if (left <= 0) break;
        }
    }
    @Nullable private BlockPos pylon() {
        // Any of the blocks along its back: a pylon a step to the side looks just as joined.
        for (Port p : plugs(kind)) if (p.kind == LINE) for (int i : new int[]{0, 1, -1, 2, -2}) {
            BlockPos q = at(p).relative(facing().getCounterClockWise(), i).relative(side(p.face));
            if (level.isLoaded(q) && level.getBlockState(q).getBlock() instanceof dev.trey.tfmgpetro.power.PylonBlock) return dev.trey.tfmgpetro.power.PylonBlock.foot(level.getBlockState(q), q);
        }
        return null;
    }
    @Override void fallApart() {
        if (kind == UnitKind.LINE_TRANSFORMER && sections() > 0 && level instanceof net.minecraft.server.level.ServerLevel s && pylon() instanceof BlockPos q) dev.trey.tfmgpetro.power.Grid.of(s).lower(q);
        super.fallApart();
    }

    // ---- as a unit

    /** Told once a second. */
    boolean works() {
        if (!greeted) { // ducts that were there before it join up now
            greeted = true;
            for (Port p : plugs(kind)) { Direction d = side(p.face); if (level.isLoaded(at(p).relative(d))) DuctBlock.greet(level, at(p).relative(d), d.getOpposite()); }
        }
        rated(shown);
        // With Power Grid a side that is missing may as well get wires, so the texts say both.
        if (!says.isEmpty()) hint(Component.translatable("tfmgpetro.electric." + says + (dev.trey.tfmgpetro.power.Wires.ON && transforms() && says.startsWith("no_") && !says.equals("no_wire") ? kind == UnitKind.LINE_TRANSFORMER ? "_line" : "_side" : "")));
        return shown > 0;
    }

    @Override public MutableComponent status() {
        return rate() > 0 ? Component.translatable(generator() ? "tfmgpetro.electric.makes" : "tfmgpetro.electric.passes", DuctNet.show(DuctNet.watts(rate()), "W"), String.format("%,d", rate())).withStyle(ChatFormatting.GREEN)
                : sections() > 0 && says.isEmpty() && !held() && !tripped() && !burns() ? Component.translatable("tfmgpetro.electric.idle").withStyle(ChatFormatting.AQUA) : super.status();
    }

    /** How much of its work it does, for the control room. */
    public int load() {
        double m = generator() ? shaft() instanceof ShaftBlockEntity s ? most() * s.turns() * Config.generatorFePerSu() : 0 : kind == UnitKind.LINE_TRANSFORMER ? Config.highLineRate() : kind == UnitKind.TRANSFORMER ? Config.transformerRate() : Config.bigTransformerRate();
        return m <= 0 ? 0 : (int) Math.round(shown * 100 / m);
    }
    /** For the control room: watts, volts of the duct and of the tray, RPM of the shaft. */
    public double watts() { return DuctNet.watts(shown); }
    public double volts(boolean high) {
        int side = high ? 0 : 1;
        if (kind == UnitKind.LINE_TRANSFORMER && high && pylon() instanceof BlockPos q && level instanceof net.minecraft.server.level.ServerLevel s) return dev.trey.tfmgpetro.power.Grid.of(s).highFill(q) > 0.002 ? 69_000 : 0;
        List<DuctNet> l = kind == UnitKind.LINE_TRANSFORMER ? high ? List.of() : nets(DUCT) : nets(high ? DUCT : TRAY);
        return l.isEmpty() ? screwVolts(side) : l.stream().mapToDouble(DuctNet::volts).max().orElse(0);
    }
    /** Volts on the screws of a side, 0 without wires. */
    protected double screwVolts(int side) { return 0; }
    public double rpm() { return shaft() instanceof ShaftBlockEntity s ? Math.abs(s.getSpeed()) : 0; }
    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        super.addToGoggleTooltip(t, sneaking);
        if (sections() == 0) return true;
        boolean all = dev.trey.tfmgpetro.GoggleText.all(sneaking);
        if (!all && !t.isEmpty()) t.removeLast(); // that there is more is said last
        if (generator()) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.electric.volts_out", DuctNet.show(told[0], "V"), Math.round(told[2])).withStyle(ChatFormatting.AQUA)));
        else {
            t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.electric.volts", DuctNet.show(told[0], "V"), DuctNet.show(told[1], "V")).withStyle(ChatFormatting.AQUA)));
            t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.electric.load", Math.round(told[2])).withStyle(ChatFormatting.AQUA)));
        }
        if (!all) dev.trey.tfmgpetro.GoggleText.compact(t);
        return true;
    }
    private final double[] told = new double[3];
    @Override public int percent(String what) { return what.equals("feed") ? load() : 0; }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putDouble("Debt", debt);
        t.putBoolean("Greeted", greeted);
        if (!client && transforms()) for (int i = 0; i < 2; i++) if (buffers[i] != null) t.putDouble("WireBuffer" + i, buffers[i].energy);
        if (client) { t.putString("Says", says); t.putDouble("HV", level == null ? 0 : volts(true)); t.putDouble("LV", level == null ? 0 : volts(false)); t.putDouble("Load", load()); }
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        debt = t.getDouble("Debt");
        greeted = t.getBoolean("Greeted");
        if (!client && transforms()) for (int i = 0; i < 2; i++) {
            buffers[i] = null;
            if (t.contains("WireBuffer" + i)) buffer(i).put(t.getDouble("WireBuffer" + i));
        }
        if (client) { says = t.getString("Says"); told[0] = t.getDouble("HV"); told[1] = t.getDouble("LV"); told[2] = t.getDouble("Load"); }
    }
}
