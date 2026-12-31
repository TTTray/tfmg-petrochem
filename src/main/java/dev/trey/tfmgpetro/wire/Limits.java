package dev.trey.tfmgpetro.wire;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.wire.BaseWireEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * What the wires on our terminals can take, as Power Grid itself has it. We never send more: a wire that is too thin gets warm and we say so,
 * instead of being gone at once. Wires behind the first junction are the player's own affair.
 */
final class Limits {
    private final List<BaseWireEntity> wires = new ArrayList<>();
    /** Amps of the thinnest wire on it, 0 without one, and whether that is what holds it back now. */
    double thin;
    boolean held;
    private double both;
    private long next;

    /** @return the most amps the terminals may pass now */
    double amps(ElectricBehaviour b, long time, double now) { return amps(b, time, now, 0); }

    /** @param first the plus screw of the pair that is meant */
    double amps(ElectricBehaviour b, long time, double now, int first) {
        if (time >= next || time < next - 20) {
            next = time + 20;
            wires.clear();
            thin = both = 0;
            double[] sum = new double[2];
            for (var e : b.getConnections().entrySet()) for (BaseWireEntity w : e.getValue()) {
                int i = e.getKey().getTerminal() - first;
                if (i < 0 || i > 1 || w.isRemoved() || w.getWireEntry() == null) continue;
                double m = w.getWireEntry().maximumCurrent();
                wires.add(w);
                thin = thin == 0 ? m : Math.min(thin, m);
                sum[i] += m;
            }
            both = sum[0] == 0 ? sum[1] : sum[1] == 0 ? sum[0] : Math.min(sum[0], sum[1]);
        }
        if (thin == 0) { held = false; return Double.MAX_VALUE; }
        // Several wires side by side do not share alike: the hottest one counts.
        double worst = 0;
        for (BaseWireEntity w : wires) if (!w.isRemoved()) worst = Math.max(worst, Math.abs(w.current()) / w.getWireEntry().maximumCurrent());
        double may = 0.9 * (worst > 0.05 && Double.isFinite(worst) && now > 1 ? Math.min(both, now / worst) : both);
        held = now > may * 0.88; // the plug rests a little under what it may
        return may;
    }

    void write(CompoundTag t) { write(t, 0); }
    void read(CompoundTag t) { read(t, 0); }
    void write(CompoundTag t, int n) { t.putFloat("Thin" + (n == 0 ? "" : n), (float) thin); t.putBoolean("Hot" + (n == 0 ? "" : n), held); }
    void read(CompoundTag t, int n) { thin = t.getFloat("Thin" + (n == 0 ? "" : n)); held = t.getBoolean("Hot" + (n == 0 ? "" : n)); }

    void goggles(List<Component> t) {
        if (thin <= 0) return;
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.wire.thin", Math.round(thin)).withStyle(held ? ChatFormatting.YELLOW : ChatFormatting.GRAY)));
        if (held) for (int i = 1; i < 3; i++) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.wire.held" + i).withStyle(ChatFormatting.YELLOW)));
    }
}
