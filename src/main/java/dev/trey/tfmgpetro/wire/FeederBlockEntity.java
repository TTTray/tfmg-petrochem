package dev.trey.tfmgpetro.wire;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.trey.tfmgpetro.Near;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.GlobalElectricNetworks;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.base.IElectricEntity;
import org.patryk3211.powergrid.electricity.base.ITerminalPlacement;
import org.patryk3211.powergrid.electricity.sim.SwitchedWire;
import org.patryk3211.powergrid.electricity.sim.node.FloatingNode;

import java.util.List;

public class FeederBlockEntity extends SmartBlockEntity implements IElectric, IElectricEntity, IHaveGoggleInformation {
    private static final float OHMS = 0.02F;
    /** Ticks of too many amps before it trips; at five times too many it does so at once. */
    private static final int PATIENCE = 20;
    private static final boolean PICTURES = Boolean.getBoolean("tfmgpetro.shots");
    private ElectricBehaviour wires;
    private ScrollValueBehaviour limit;
    /** Gone while it is open, so that both sides are circuits of their own. */
    private SwitchedWire plus, minus;
    private FloatingNode in, back;
    private boolean on = true, tripped, held;
    private int over, openFor;
    private double volts, amps, watts, used;
    private double toldVolts, toldWatts;

    public FeederBlockEntity(BlockPos p, BlockState s) { super(WireContent.FEEDER_ENTITY.get(), p, s); }

    // ---- Power Grid

    @Override public int terminalCount() { return 4; }
    @Override public boolean accepts(ItemStack wire) { return true; }
    @Override public ITerminalPlacement terminal(BlockState s, int i) { return s.getBlock() instanceof FeederBlock ? WireContent.FEEDER_STUDS.at(s.getValue(FeederBlock.FACING), i) : null; }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> all) {
        all.add(wires = new ElectricBehaviour(this));
        wires.reducedSync();
        limit = new ScrollValueBehaviour(Component.translatable("tfmgpetro.feeder.limit"), this, new CenteredSideValueBoxTransform((s, d) -> s.getValue(FeederBlock.FACING) == d) {
            @Override protected Vec3 getSouthLocation() { return new Vec3(0.5, 2.6 / 16, 15.6 / 16); }
        });
        limit.between(0, 200);
        limit.value = 80;
        limit.withFormatter(n -> n == 0 ? "--" : n + "A");
        all.add(limit);
    }

    @Override
    public void buildCircuit(CircuitBuilder b) {
        b.setTerminalCount(4);
        in = b.terminalNode(0);
        back = b.terminalNode(1);
        plus = minus = null;
        if (level != null && !closed()) return;
        plus = b.connectSwitch(OHMS, b.terminalNode(0), b.terminalNode(2), true);
        minus = b.connectSwitch(OHMS, b.terminalNode(1), b.terminalNode(3), true);
    }

    void turned() { wires.refreshConnectionEntities(); }

    // ---- what it does

    private boolean closed() { return on && !tripped && !held; }
    public boolean on() { return on && !tripped; }
    public boolean tripped() { return tripped; }
    public boolean open() { return !getBlockState().getValue(FeederBlock.ON); }
    public double volts() { return volts; }
    public double amps() { return amps; }
    public double watts() { return watts; }
    /** kWh, of real seconds. */
    public double used() { return used; }
    public int limit() { return limit.getValue(); }
    public void limit(int amps) { limit.setValue(Math.clamp(amps, 0, 200)); }

    /** By hand or from the control room; switching it on also takes back a trip. */
    public void set(boolean on) {
        if (on == this.on && !(on && tripped)) return;
        this.on = on;
        if (on) tripped = false;
        over = 0;
        work(true);
    }

    void redstone(boolean signal) {
        if (signal == held) return;
        held = signal;
        work(true);
    }

    private void work(boolean sound) {
        boolean now = closed();
        if (now && plus == null) {
            // Two wires hooked on one terminal of an open breaker became one line that runs past it; it has to be cut there, or nothing gets into it.
            GlobalElectricNetworks.prepareUnpaused(wires);
            wires.rebuildCircuit(false);
        }
        else if (plus != null) { plus.setState(now); minus.setState(now); }
        openFor = 0;
        BlockState s = getBlockState().setValue(FeederBlock.ON, now).setValue(FeederBlock.TRIPPED, tripped);
        if (s != getBlockState()) {
            level.setBlock(worldPosition, s, Block.UPDATE_ALL);
            if (sound) FeederBlock.click(level, worldPosition, now);
            level.updateNeighbourForOutputSignal(worldPosition, s.getBlock());
        }
        setChanged();
        sendData();
    }

    @Override
    public void initialize() {
        super.initialize();
        if (level.isClientSide) return;
        held = level.hasNeighborSignal(worldPosition);
        if (closed() != (plus != null) || closed() == open()) work(false);
    }

    private static double real(double v) { return Double.isFinite(v) ? v : 0; }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        if (PICTURES) WireSelfTest.known(this);
        boolean wired = in.getNetwork() != null && back.getNetwork() != null;
        volts = wired ? real(in.getVoltage() - back.getVoltage()) : 0;
        double a = plus == null || !closed() ? 0 : real(plus.current());
        amps = Math.abs(a);
        watts = a * volts;
        used += Math.abs(watts) / 72e6;
        int most = limit.getValue();
        over = most > 0 && amps > most ? over + (amps > 5 * most ? PATIENCE / 2 : 1) : Math.max(0, over - 1);
        if (over >= PATIENCE) {
            tripped = true;
            over = 0;
            work(true);
        }
        // A while after it opened the two sides are solved apart.
        if (plus != null && !closed() && ++openFor >= 5) {
            GlobalElectricNetworks.getWorldNetworks(level).scheduleIslandDiscovery(plus.getNetwork());
            wires.rebuildCircuit(false);
        }
        long t = level.getGameTime() + worldPosition.hashCode();
        if (t % 200 == 0 && watts != 0) setChanged();
        if (t % 10 != 0 || Math.abs(volts - toldVolts) < 0.5 && Math.abs(watts - toldWatts) < 1 + Math.abs(watts) * 0.01 || !Near.anybody(level, worldPosition)) return;
        toldVolts = volts;
        toldWatts = watts;
        sendData();
    }

    @Override public void remove() { super.remove(); wires.remove(); }

    // ---- shown and kept

    /** Ponder scenes only. */
    public void show(double volts, double amps) {
        this.volts = volts;
        this.amps = amps;
        watts = volts * amps;
    }

    Component status() {
        if (tripped) return Component.translatable("tfmgpetro.feeder.tripped", limit.getValue()).withStyle(ChatFormatting.YELLOW);
        if (held) return Component.translatable("tfmgpetro.feeder.held").withStyle(ChatFormatting.RED);
        return Component.translatable(on ? "tfmgpetro.feeder.on" : "tfmgpetro.feeder.off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(status()));
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.feeder.now", Math.round(Math.abs(volts)), String.format("%.1f", amps), String.format("%,d", Math.round(Math.abs(watts)))).withStyle(ChatFormatting.AQUA)));
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.feeder.used", String.format("%,.2f", used)).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putBoolean("On", on);
        t.putBoolean("Tripped", tripped);
        t.putBoolean("Held", held);
        t.putDouble("Used", used);
        if (!client) return;
        t.putFloat("Volts", (float) volts);
        t.putFloat("Amps", (float) amps);
        t.putFloat("Watts", (float) watts);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        on = !t.contains("On") || t.getBoolean("On");
        tripped = t.getBoolean("Tripped");
        held = t.getBoolean("Held");
        used = t.getDouble("Used");
        if (!client) return;
        volts = t.getFloat("Volts");
        amps = t.getFloat("Amps");
        watts = t.getFloat("Watts");
    }
}
