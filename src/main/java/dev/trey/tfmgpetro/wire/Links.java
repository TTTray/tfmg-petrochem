package dev.trey.tfmgpetro.wire;

import dev.trey.tfmgpetro.dcs.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.patryk3211.powergrid.electricity.electricswitch.SwitchBlock;
import org.patryk3211.powergrid.electricity.electricswitch.SwitchBlockEntity;
import org.patryk3211.powergrid.electricity.gauge.CurrentGaugeBlockEntity;
import org.patryk3211.powergrid.electricity.gauge.EnergyMeterBlockEntity;
import org.patryk3211.powergrid.electricity.gauge.GaugeBlockEntity;
import org.patryk3211.powergrid.electricity.gauge.PowerGaugeBlockEntity;
import org.patryk3211.powergrid.electricity.gauge.VoltageGaugeBlockEntity;

import javax.annotation.Nullable;

/** Power Grid's own gauges and switches in the control room, and our feeder breaker. */
public final class Links {
    @Nullable
    public static Kind kind(Level level, BlockPos p) {
        BlockEntity b = level.getBlockEntity(p);
        return switch (b) {
            case FeederBlockEntity f -> Kind.FEEDER;
            case VoltageGaugeBlockEntity v -> Kind.VOLTS;
            case CurrentGaugeBlockEntity a -> Kind.AMPS;
            case PowerGaugeBlockEntity w -> Kind.WATTS;
            case EnergyMeterBlockEntity e -> Kind.ENERGY;
            case SwitchBlockEntity s when b.getBlockState().getBlock() instanceof SwitchBlock w && !w.isButton() -> Kind.SWITCH;
            case null, default -> null;
        };
    }

    /** null if it is not there any more */
    @Nullable
    public static double[] read(ServerLevel level, BlockPos p, Kind k) {
        if (kind(level, p) != k) return null;
        BlockEntity b = level.getBlockEntity(p);
        return switch (b) {
            case FeederBlockEntity f -> new double[]{Math.abs(f.watts()), Math.abs(f.volts()), f.amps(), f.open() ? 0 : 1, f.tripped() ? 1 : 0, f.limit(), f.used()};
            case GaugeBlockEntity g -> new double[]{Float.isFinite(g.getValue()) ? g.getValue() : 0};
            case EnergyMeterBlockEntity e -> new double[]{e.getEnergy()};
            case SwitchBlockEntity s -> new double[]{s.getBlockState().getValue(SwitchBlock.OPEN) ? 0 : 1};
            case null, default -> null;
        };
    }

    public static void write(ServerLevel level, BlockPos p, String prop, double v) {
        BlockEntity b = level.getBlockEntity(p);
        if (b instanceof FeederBlockEntity f) { if (prop.equals("limit")) f.limit((int) Math.round(v)); else f.set(v != 0); }
        else if (b instanceof SwitchBlockEntity s && s.getBlockState().getBlock() instanceof SwitchBlock k && !k.isButton()) {
            BlockState now = s.getBlockState();
            boolean open = v == 0;
            if (now.getValue(SwitchBlock.OPEN) == open) return;
            level.setBlockAndUpdate(p, now.setValue(SwitchBlock.OPEN, open));
            s.setState(!open);
            k.useSound(level, p, open);
        }
    }

    private Links() {}
}
