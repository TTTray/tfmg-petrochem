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

    public TerminalBlockEntity(BlockPos p, BlockState s) { super(WireContent.TERMINAL_ENTITY.get(), p, s); }

    private boolean high() { return ((TerminalBlock) getBlockState().getBlock()).high; }
    private boolean out() { return getBlockState().getValue(TerminalBlock.OUT); }
    @Override public Plug plug() { return plug; }
    @Override public Studs studs() { return Studs.TERMINAL; }
    @Override public void addBehaviours(List<BlockEntityBehaviour> all) { all.add(wires = Wiring.wires(this)); }
    @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, true); }

    @Nullable
    private DuctNet net() {
        for (Direction d : Direction.values()) {
            if (d == Direction.UP) continue;
            BlockPos q = worldPosition.relative(d);
            BlockState s = level.isLoaded(q) ? level.getBlockState(q) : null;
            if (s != null && s.getBlock() instanceof DuctBlock b && b.high == high() && s.getValue(DuctBlock.ARM.get(d.getOpposite()))) return DuctNet.at(level, q);
        }
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (plug.loose()) { plug.tell(this); return; }
        double fe = Rates.stored(), rate = (high() ? Config.ductRate() : Config.trayRate()) / fe, volts = high() ? Config.highVolts() : Config.lowVolts();
        DuctNet n = net();
        if (out()) {
            open = Math.min(0, open) + plug.hold(volts, rate, n == null || open <= -rate * fe ? 0 : n.spare() / fe, 0) * fe;
            if (open < 0 && n != null) open += n.take(-open);
        } else {
            plug.hold(volts, rate, 0, 0);
            open = Math.max(0, open) + plug.draw(n == null || open >= rate * fe ? 0 : n.space() / fe) * fe;
            if (open > 0 && n != null) open -= n.put(open);
        }
        plug.tell(this);
    }

    Component status() { return Component.translatable(out() ? "tfmgpetro.terminal.out" : "tfmgpetro.terminal.in").withStyle(out() ? ChatFormatting.GREEN : ChatFormatting.AQUA); }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(status()));
        plug.goggles(t);
        return true;
    }

    @Override public void remove() { super.remove(); Wiring.end(wires); }
    @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); else t.putDouble("Open", open); }
    @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); else open = t.getDouble("Open"); }
}
