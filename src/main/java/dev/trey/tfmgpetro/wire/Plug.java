package dev.trey.tfmgpetro.wire;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.base.IElectricEntity;
import org.patryk3211.powergrid.electricity.sim.ElectricWire;
import org.patryk3211.powergrid.electricity.sim.node.VoltageSourceCoupling;

import java.util.List;

/**
 * The two terminals of a machine. As a load it asks for a power and gets it at any voltage above the lowest one, with fewer amps the higher that is.
 * As a store it holds a voltage: it gives while the wires are below that voltage and fills while they are above.
 * Changes nothing in the circuit while nothing changes, because every change makes Power Grid solve it anew.
 */
final class Plug {
    /** Ohms of something that is off. A million would let 190 W through at 13.8 kV. */
    private static final double OFF = 1e9;
    private ElectricWire load;
    private VoltageSourceCoupling store;
    /** The other side of the terminals: their voltage last tick, and the power, into the machine positive. */
    double volts, watts;
    boolean wired;
    /** It gives all it can and more is wanted. */
    boolean pressed;
    private double toldVolts, toldWatts;
    /** The most amps the wires on it may get from a store, see Limits. */
    double most = Double.MAX_VALUE;
    /** The most volts it saw lately, and how much of what it wants it dares to ask for. */
    private double peak, share = 1;
    private int waited;
    boolean probes;
    private static final int PROBE = 600;
    /** The volts the machine is made for, 0 for any. More than that is no measure of how far the volts fell. */
    double top;
    private static final boolean PICTURES = Boolean.getBoolean("tfmgpetro.shots");

    void build(IElectricEntity.CircuitBuilder b, boolean stores) {
        b.setTerminalCount(2);
        add(b, stores, 0);
    }

    /** One of several pairs on a machine: its plus is this terminal. */
    void add(IElectricEntity.CircuitBuilder b, boolean stores, int first) {
        this.first = first;
        load = b.connect((float) OFF, b.terminalNode(first), b.terminalNode(first + 1));
        store = null;
        if (stores) b.add(store = new VoltageSourceCoupling(b.terminalNode(first), b.terminalNode(first + 1), (float) OFF));
    }
    private int first;
    /** How many of its two screws have a wire, looked at once a second. */
    int hooked;
    private int toldHooked;

    /** No wire on it. */
    boolean loose() {
        if (wired = load.getNetwork() != null) return false;
        volts = watts = peak = 0;
        share = 1;
        pressed = false;
        rest();
        return true;
    }

    private static double real(double v) { return Double.isFinite(v) ? v : 0; }

    /** @param want watts it would like from now on  @return watts it got in the last tick */
    double draw(double want) { return draw(want, 0); }

    /** @param soft watts it may start with at once */
    double draw(double want, double soft) { return draw(want, soft, Config.wireLeastVolts()); }

    /** @param least volts below which it gets less than it asks for */
    double draw(double want, double soft, double least) {
        if (loose()) return 0;
        volts = Math.abs(real(load.potentialDifference()));
        watts = Math.max(0, real(load.power()));
        double now = load.getResistance();
        dare();
        double r = want <= 0 || volts < 1 || probes ? OFF : Math.max(volts * volts, least * least) / (want * share);
        // While it holds back it goes there in small steps, or it would swing between too much and too little.
        if (share < 1 && now < OFF && r < OFF) r = now * Math.pow(r / now, 0.1);
        // Never more than twice the amps at once: a soft start does not throw breakers.
        double slow = soft > 0 && volts > 1 ? Math.min(now / 2, volts * volts / soft) : now / 2;
        ohms(Math.clamp(Math.max(r, slow), 0.05, OFF), now);
        return watts;
    }

    /**
     * A load that insists on its watts drags a weak generator or a thin line down to next to nothing, and keeps it there.
     * So it asks for less once the volts fall under 80% of the most it saw, and for next to nothing at 60%. That settles by itself.
     * Every half minute of that it lets go for a second to see how many volts there are by now.
     */
    private void dare() {
        peak = Math.max(volts, peak);
        if (top > 0) peak = Math.min(peak, top);
        share = Math.clamp(Math.exp(30 * (volts / Math.max(1, peak) - 0.8)), 0.002, 1);
        probes = false;
        if (share == 1 && waited < PROBE) waited = 0;
        else if (++waited > PROBE || share == 0.002 && waited > 40) {
            if (waited < PROBE) waited = PROBE;
            share = 0.002;
            probes = true;
            if (waited > PROBE + 20) { peak = volts; waited = 0; }
        }
    }

    /** The supply had the volts for it with nothing to do, and cannot hold them under load. */
    boolean sags() { return top > 0 && wired && volts >= 5 && peak >= top * 0.9 && volts < top * 0.8; }

    /**
     * Power Grid takes the difference of two resistances in float when it alters its matrix. From off (a billion ohms) to a few ohms that is
     * lost in rounding, and what stays can be below zero: a source that gives 715 V on its 480. So it goes there by halves, which floats hold.
     */
    private void source(float r) {
        float now = store.getResistance();
        while (now > r * 2) store.setResistance(now /= 2);
        while (now * 2 < r) store.setResistance(now *= 2);
        if (now != r) store.setResistance(r);
    }

    private void ohms(double r, double now) { if (Math.abs(r - now) > now * (share < 1 ? 0.002 : 0.02) || r == OFF && now != OFF) load.setResistance(r); }

    /**
     * What passes the terminals is what counts. The resistance in between only keeps the power in bounds, like the electronics of a real one; it eats nothing.
     * @param emf the voltage it holds  @param rated watts it is made for  @param out watts it may give now  @param in watts it may take now
     * @return watts that went in during the last tick, negative when they went out
     */
    double hold(double emf, double rated, double out, double in) {
        double wires = real(load.potentialDifference()), i = real(store.getCurrent()), now = store.getResistance();
        volts = Math.abs(wires);
        watts = i * wires;
        boolean filling = now >= OFF ? wires > emf : i > 0;
        double may = Math.max(0, filling ? in : out), least = 0.02 * emf * emf / Math.max(1, rated), r; // 2% down at full load
        // Too many watts, or too many amps into a short.
        double over = may <= 0 ? 0 : Math.max(Math.max(Math.abs(watts) / may, Math.abs(i) * emf / (5 * rated)), Math.abs(i) / most);
        pressed = !filling && (may > 0 ? over > 0.95 : volts < emf * 0.5);
        if (may <= 0) r = OFF;
        else if (now >= OFF) r = Math.max(Math.max(least, emf / most), Math.abs(wires - emf) * emf / may);
        else r = Math.max(least, over > 1 ? now * Math.min(over, 4) : over < 0.9 ? now * 0.9 : now);
        r = Math.min(r, OFF);
        if (Math.abs(r - now) > now * 0.02 || r == OFF && now != OFF) source((float) r);
        if (store.getVoltage() != emf) store.setVoltage(emf);
        return watts;
    }

    /** Takes it off the wires. */
    void rest() {
        if (load.getResistance() != OFF) load.setResistance(OFF);
        if (store != null) source((float) OFF);
    }

    /** Once a second to whoever is near, if it reads differently now. */
    void tell(SmartBlockEntity be) {
        if (PICTURES) WireSelfTest.known(be);
        if ((be.getLevel().getGameTime() + be.getBlockPos().hashCode()) % 20 != 0) return;
        look(be);
        if (hooked == toldHooked && Math.abs(volts - toldVolts) < 0.5 + volts * 0.01 && Math.abs(watts - toldWatts) < 1 + Math.abs(watts) * 0.02 || !Near.anybody(be.getLevel(), be.getBlockPos())) return;
        toldVolts = volts;
        toldWatts = watts;
        toldHooked = hooked;
        be.sendData();
    }

    void look(SmartBlockEntity be) {
        int screws = 0;
        if (com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(be, ElectricBehaviour.TYPE) instanceof ElectricBehaviour b)
            for (var e : b.getConnections().entrySet()) {
                int i = e.getKey().getTerminal() - first;
                if (i >= 0 && i < 2 && e.getValue().stream().anyMatch(w -> !w.isRemoved())) screws |= 1 << i;
            }
        hooked = Integer.bitCount(screws);
    }

    void write(CompoundTag t) { String n = first == 0 ? "" : "" + first; t.putFloat("Volts" + n, (float) volts); t.putFloat("Watts" + n, (float) watts); t.putByte("Hooked" + n, (byte) hooked); }
    void read(CompoundTag t) { String n = first == 0 ? "" : "" + first; volts = t.getFloat("Volts" + n); watts = t.getFloat("Watts" + n); hooked = t.getByte("Hooked" + n); }

    void goggles(List<Component> t) { goggles(t, null); }

    /** @param screws the volts its screws are for, said while nothing hangs on them */
    void goggles(List<Component> t, String screws) {
        if (hooked == 0 && volts < 1) line(t, ChatFormatting.DARK_GRAY, screws == null ? "tfmgpetro.wire.none" : "tfmgpetro.wire.screws", screws == null ? "" : screws); // null is refused as an argument and would end the game
        else if (hooked == 1) line(t, ChatFormatting.YELLOW, "tfmgpetro.wire.one");
        else if (volts < 1) line(t, ChatFormatting.YELLOW, "tfmgpetro.wire.dead");
        else t.add(Component.literal("    ").append(Component.translatable(watts < -1 ? "tfmgpetro.wire.gives" : "tfmgpetro.wire.takes", Math.round(volts), String.format("%,d", Math.round(Math.abs(watts))), String.format("%.1f", Math.abs(watts) / volts)).withStyle(volts < Config.wireLeastVolts() ? ChatFormatting.YELLOW : ChatFormatting.AQUA)));
    }

    static void line(List<Component> t, ChatFormatting k, String key, Object... args) { t.add(Component.literal("    ").append(Component.translatable(key, args).withStyle(k))); }
}
