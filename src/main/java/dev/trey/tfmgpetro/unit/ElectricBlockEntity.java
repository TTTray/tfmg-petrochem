package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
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
    private static final int DUCT = 1, TRAY = 2;

    /** FE per tick it makes or passes: now, and averaged over a second. */
    private double now, sum;
    private int count, shown;
    /** SU it has made power from and the shaft has not paid yet; below zero what is paid already. */
    private double debt, mean;
    private String says = "";
    private boolean greeted;

    public ElectricBlockEntity(BlockPos p, BlockState s) { super(p, s); }

    static boolean electric(UnitKind k) { return k == UnitKind.GENERATOR || k == UnitKind.SMALL_GENERATOR || k == UnitKind.TRANSFORMER || k == UnitKind.BIG_TRANSFORMER; }
    public static boolean generates(UnitKind k) { return k == UnitKind.GENERATOR || k == UnitKind.SMALL_GENERATOR; }
    public boolean generator() { return generates(kind); }

    private static final java.util.Map<UnitKind, List<Port>> PORTS = new java.util.EnumMap<>(java.util.Map.of(
            UnitKind.GENERATOR, List.of(new Port(DUCT, 3, 1, 8, UnitPort.Face.BEHIND), new Port(DUCT, 0, 1, 8, UnitPort.Face.LEFT), new Port(DUCT, 6, 1, 8, UnitPort.Face.RIGHT)),
            UnitKind.SMALL_GENERATOR, List.of(new Port(DUCT, 2, 1, 5, UnitPort.Face.BEHIND), new Port(DUCT, 0, 1, 5, UnitPort.Face.LEFT), new Port(DUCT, 4, 1, 5, UnitPort.Face.RIGHT)),
            UnitKind.TRANSFORMER, List.of(new Port(DUCT, 1, 2, 1, UnitPort.Face.TOP), new Port(DUCT, 1, 1, 2, UnitPort.Face.BEHIND), new Port(TRAY, 1, 1, 0, UnitPort.Face.FRONT), new Port(TRAY, 0, 0, 1, UnitPort.Face.LEFT), new Port(TRAY, 2, 0, 1, UnitPort.Face.RIGHT)),
            UnitKind.BIG_TRANSFORMER, List.of(new Port(DUCT, 2, 3, 1, UnitPort.Face.TOP), new Port(DUCT, 2, 1, 3, UnitPort.Face.BEHIND), new Port(TRAY, 2, 1, 0, UnitPort.Face.FRONT), new Port(TRAY, 0, 0, 1, UnitPort.Face.LEFT), new Port(TRAY, 4, 0, 1, UnitPort.Face.RIGHT))));
    public static List<Port> plugs(UnitKind k) { return PORTS.getOrDefault(k, List.of()); }

    private BlockPos at(Port p) { return worldPosition.relative(facing().getCounterClockWise(), kind.left() + p.r).relative(facing().getOpposite(), p.b).above(p.u); }

    /** 1 where a duct goes in, 2 for a tray, 0 for nothing. */
    public static int portAt(Level l, BlockPos q, Direction side) {
        if (UnitIndex.of(l).get(q) instanceof ElectricBlockEntity e && e.sections() > 0) for (Port p : plugs(e.kind)) if (e.side(p.face) == side && e.at(p).equals(q)) return p.kind;
        return 0;
    }
    public static boolean is(Level l, BlockPos q) { return UnitIndex.of(l).get(q) instanceof ElectricBlockEntity; }

    /** Where the shaft of a generator goes in: the middle of its front. */
    @Nullable BlockPos shaftAt() { return generator() ? worldPosition.above(kind.high / 2) : null; }
    @Nullable private ShaftBlockEntity shaft() { return shaftAt() instanceof BlockPos p && level.getBlockEntity(p) instanceof ShaftBlockEntity s ? s : null; }

    private List<DuctNet> nets(int kind) {
        List<DuctNet> l = new ArrayList<>(3);
        for (Port p : plugs(this.kind)) if (p.kind == kind) {
            Direction d = side(p.face);
            BlockPos q = at(p).relative(d);
            BlockState s = level.isLoaded(q) ? level.getBlockState(q) : null;
            if (s != null && s.getBlock() instanceof DuctBlock b && b.high == (kind == DUCT) && s.getValue(DuctBlock.ARM.get(d.getOpposite())) && DuctNet.at(level, q) instanceof DuctNet n && !l.contains(n)) l.add(n);
        }
        return l;
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        now = 0;
        boolean may = sections() > 0 && !held() && !tripped() && limit() > 0;
        if (generator()) generate(may); else if (may) level();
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
                double p = Math.min(can - now, Math.clamp((1 - n.fill()) * 2.5, 0, 1) * most() * rpm * fe);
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
        double want = Math.clamp(mean + debt / 20, 0, free) / rpm;
        if (want * rpm < 1) want = 0;
        if (must || Math.abs(want - s.load()) > s.load() * 0.01 || want == 0) s.load((float) want);
    }

    // ---- transformer

    private void level() {
        double left = (kind == UnitKind.TRANSFORMER ? Config.transformerRate() : Config.bigTransformerRate()) * limit() / 100.0, keep = 1 - Config.transformerLoss() / 100;
        List<DuctNet> high = nets(DUCT), low = nets(TRAY);
        says = high.isEmpty() ? "no_duct" : low.isEmpty() ? "no_tray" : "";
        double rate = left;
        for (DuctNet h : high) for (DuctNet t : low) {
            double a = h.fill(), b = t.fill();
            // Down as soon as there is more above; up only when the duct is all but empty, so that batteries can start a plant that stands still.
            DuctNet from = a > b ? h : b > a + 0.25 ? t : null, to = from == h ? t : h;
            if (from == null || left <= 0) continue;
            double x = Math.min(Math.min(left, Math.abs(a - b) / (1 / h.room() + 1 / t.room())), Math.min(from.spare(), to.space() / keep));
            if (x <= 0) continue;
            x = from.take(x);
            to.put(x * keep);
            left -= x;
            now += x * keep;
        }
        if (left < rate * 0.02 && low.stream().anyMatch(DuctNet::lacks)) says = "full";
    }

    /** Self-test only: something else on the shaft. */
    public static void testLoad(Level l, BlockPos p, float perRpm) { if (l.getBlockEntity(p) instanceof ShaftBlockEntity s) s.load(perRpm); }

    // ---- as a unit

    /** Told once a second. */
    boolean works() {
        if (!greeted) { // ducts that were there before it join up now
            greeted = true;
            for (Port p : plugs(kind)) { Direction d = side(p.face); if (level.isLoaded(at(p).relative(d))) DuctBlock.greet(level, at(p).relative(d), d.getOpposite()); }
        }
        rated(shown);
        if (!says.isEmpty()) hint(Component.translatable("tfmgpetro.electric." + says));
        return shown > 0;
    }

    @Override public MutableComponent status() {
        return rate() > 0 ? Component.translatable(generator() ? "tfmgpetro.electric.makes" : "tfmgpetro.electric.passes", String.format("%,d", rate())).withStyle(ChatFormatting.GREEN)
                : sections() > 0 && says.isEmpty() && !held() && !tripped() && !burns() ? Component.translatable("tfmgpetro.electric.idle").withStyle(ChatFormatting.AQUA) : super.status();
    }

    /** How much of its work it does, for the control room. */
    public int load() {
        double m = generator() ? shaft() instanceof ShaftBlockEntity s ? most() * s.turns() * Config.generatorFePerSu() : 0 : kind == UnitKind.TRANSFORMER ? Config.transformerRate() : Config.bigTransformerRate();
        return m <= 0 ? 0 : (int) Math.round(shown * 100 / m);
    }
    @Override public int percent(String what) { return what.equals("feed") ? load() : 0; }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putDouble("Debt", debt);
        t.putBoolean("Greeted", greeted);
        if (client) t.putString("Says", says);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        debt = t.getDouble("Debt");
        greeted = t.getBoolean("Greeted");
        if (client) says = t.getString("Says");
    }
}
