package dev.trey.tfmgpetro.wire;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;

import javax.annotation.Nullable;
import java.util.List;

/** Between a duct and wires, watt for watt. */
public class TerminalBlockEntity extends SmartBlockEntity implements OnWire, IHaveGoggleInformation {
    private Plug plug;
    private ElectricBehaviour wires;
    /** FE that went over the wires and is not booked yet: owed to the duct, or by it. */
    private double open;
    /** What came last tick, and what the line held then. */
    private double got, was;
    private final Limits limits = new Limits();
    /** It has a duct or tray: for goggles. */
    private boolean joined;
    private int told;
    /** The volts it works at: those of the line that touches it, else of its own kind. */
    private boolean hot;

    public TerminalBlockEntity(BlockPos p, BlockState s) { super(WireContent.TERMINAL_ENTITY.get(), p, s); }

    private boolean high() { return ((TerminalBlock) getBlockState().getBlock()).high; }
    private boolean out() { return getBlockState().getValue(TerminalBlock.OUT); }
    @Override public Plug plug() { return plug; }
    @Override public Studs studs() { return Studs.TERMINAL; }
    @Override public void addBehaviours(List<BlockEntityBehaviour> all) { all.add(wires = Wiring.wires(this)); }
    @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, true); }

    /** A line of its own kind first, else the other: a Tray Terminal works on a Power Duct as well, and the other way round. */
    @Nullable
    private DuctNet net() {
        for (boolean h : new boolean[]{high(), !high()}) for (Direction d : Direction.values()) {
            if (d == Direction.UP) continue;
            if (DuctNet.beside(level, worldPosition, d, h) instanceof DuctNet n) { hot = h; return n; }
        }
        hot = high();
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) {
            joined = net() != null;
            int sum = java.util.Objects.hash(joined, hot, limits.held, limits.thin);
            if (sum != told) { told = sum; sendData(); }
        }
        if (plug.loose()) { limits.thin = 0; limits.held = false; plug.tell(this); return; }
        plug.most = limits.amps(wires, level.getGameTime(), plug.volts < 1 ? 0 : Math.abs(plug.watts) / plug.volts);
        DuctNet n = net();
        double fe = Rates.stored(), rate = (hot ? Config.ductRate() : Config.trayRate()) / fe, volts = hot ? Config.highVolts() : Config.lowVolts();
        if (out()) {
            open = Math.min(0, open) + plug.hold(volts, rate, n == null || open <= -rate * fe ? 0 : n.spare() / fe, 0) * fe;
            if (open < 0 && n != null) open += n.take(-open);
        } else {
            plug.hold(volts, rate, 0, 0);
            // Follows the load and keeps the line at 85%, or it would stop when it is full and come back too late.
            double e = n == null ? 0 : n.energy(), want = n == null || open >= rate * fe ? 0 : Math.clamp(got - 0.5 * (e - was) + 0.15 * (0.85 * n.room() - e), 0, n.space());
            was = e;
            got = plug.draw(Math.min(want / fe, plug.most * Math.max(plug.volts, Config.wireLeastVolts())), rate * 0.05) * fe;
            open = Math.max(0, open) + got;
            if (open > 0 && n != null) open -= n.put(open);
        }
        plug.tell(this);
    }

    Component status() { return Component.translatable(out() ? "tfmgpetro.terminal.out" : "tfmgpetro.terminal.in").withStyle(out() ? ChatFormatting.GREEN : ChatFormatting.AQUA); }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(status()));
        if (!joined) for (int i = 1; i < 3; i++) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.terminal." + (high() ? "duct" : "tray") + i).withStyle(ChatFormatting.YELLOW)));
        plug.goggles(t, DuctNet.show(joined ? hot ? Config.highVolts() : Config.lowVolts() : high() ? Config.highVolts() : Config.lowVolts(), "V"));
        limits.goggles(t);
        return true;
    }

    @Override public void remove() { super.remove(); Wiring.end(wires); }
    @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) { plug.write(t); limits.write(t); t.putBoolean("Joined", joined); t.putBoolean("High", hot); } else t.putDouble("Open", open); }
    @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) { plug.read(t); limits.read(t); joined = t.getBoolean("Joined"); hot = t.getBoolean("High"); } else open = t.getDouble("Open"); }
}
