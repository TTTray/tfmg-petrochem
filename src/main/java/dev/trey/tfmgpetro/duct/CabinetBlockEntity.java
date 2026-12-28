package dev.trey.tfmgpetro.duct;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.trey.tfmgpetro.Near;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** The breaker in a cabinet: while it is closed, bus and feeder level out as if they were one line. */
public class CabinetBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    private static final int PATIENCE = 20;
    private ScrollValueBehaviour limit;
    private boolean on = true, tripped, held;
    private int over;
    /** Measured on the way through, over the last half second. */
    private double sum, volts, amps, watts, used;
    private int count;
    private double toldVolts, toldAmps;

    public CabinetBlockEntity(BlockPos p, BlockState s) { super(Ducts.CABINET_ENTITY.get(), p, s); }

    private boolean high() { return ((CabinetBlock) getBlockState().getBlock()).high; }
    int most() { return high() ? 100 : 300; }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> all) {
        limit = new ScrollValueBehaviour(Component.translatable("tfmgpetro.feeder.limit"), this, new CenteredSideValueBoxTransform((s, d) -> s.getValue(CabinetBlock.FACING) == d) {
            @Override protected Vec3 getSouthLocation() { return new Vec3(0.5, 10 / 16.0, 16.6 / 16); }
        });
        limit.between(0, most());
        limit.value = high() ? 80 : 200;
        limit.withFormatter(n -> n == 0 ? "--" : n + "A");
        all.add(limit);
    }

    public boolean on() { return on && !tripped; }
    public boolean tripped() { return tripped; }
    private boolean closed() { return on && !tripped && !held; }
    public double volts() { return volts; }
    public double amps() { return amps; }
    public double watts() { return watts; }
    public double used() { return used; }
    public int limit() { return limit.getValue(); }
    public void limit(int amps) { limit.setValue(Math.clamp(amps, 0, most())); }

    /** By hand or from the control room; switching it on also takes back a trip. */
    public void set(boolean on) {
        if (on == this.on && !(on && tripped)) return;
        this.on = on;
        if (on) tripped = false;
        over = 0;
        work();
    }
    void redstone(boolean signal) { if (signal != held) { held = signal; work(); } }

    private void work() {
        BlockState s = getBlockState(), n = s.setValue(CabinetBlock.ON, closed()).setValue(CabinetBlock.TRIPPED, tripped);
        if (n != s) {
            level.setBlock(worldPosition, n, Block.UPDATE_ALL);
            CabinetBlock.click(level, worldPosition, closed());
            level.updateNeighbourForOutputSignal(worldPosition, s.getBlock());
        }
        setChanged();
        sendData();
    }

    @Nullable private DuctNet feeder() {
        for (Direction d : new Direction[]{Direction.UP, getBlockState().getValue(CabinetBlock.FACING).getOpposite()}) {
            BlockPos q = worldPosition.above().relative(d);
            BlockState s = level.isLoaded(q) ? level.getBlockState(q) : null;
            if (s != null && s.getBlock() instanceof DuctBlock b && b.high == high() && s.getValue(DuctBlock.ARM.get(d.getOpposite()))) return DuctNet.at(level, q);
        }
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        DuctNet a = DuctNet.at(level, worldPosition), b = feeder();
        double now = 0;
        if (a != null && b != null && a != b && closed()) {
            double d = a.fill() - b.fill();
            DuctNet from = d > 0 ? a : b, to = d > 0 ? b : a;
            double x = Math.min(Math.abs(d) / (1 / a.room() + 1 / b.room()), Math.min(from.spare(), to.space()));
            if (x > 0) { to.put(from.take(x)); now = d > 0 ? x : -x; }
        }
        sum += now;
        if (++count < 10) return;
        double mean = sum / count, v = a == null ? 0 : a.volts();
        sum = count = 0;
        volts = v;
        watts = Math.abs(DuctNet.watts(mean));
        amps = v < 1 ? 0 : watts / v;
        used += watts / 7.2e6;
        int max = limit.getValue();
        over = max > 0 && amps > max ? over + (amps > 5 * max ? PATIENCE : 10) : 0;
        if (over >= PATIENCE) { tripped = true; over = 0; work(); }
        if (level.getGameTime() % 200 < 10 && watts > 0) setChanged();
        if (Math.abs(volts - toldVolts) < 1 + volts * 0.005 && Math.abs(amps - toldAmps) < 0.1 + amps * 0.02 || !Near.anybody(level, worldPosition)) return;
        toldVolts = volts;
        toldAmps = amps;
        sendData();
    }

    Component status() {
        if (tripped) return Component.translatable("tfmgpetro.feeder.tripped", limit.getValue()).withStyle(ChatFormatting.YELLOW);
        if (held) return Component.translatable("tfmgpetro.feeder.held").withStyle(ChatFormatting.RED);
        return Component.translatable(on ? "tfmgpetro.feeder.on" : "tfmgpetro.feeder.off").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    /** For the screen on it. */
    public String[] lines() { return new String[]{DuctNet.show(volts, "V"), tripped ? "TRIP" : !closed() ? "OPEN" : String.format("%.1f A", amps), DuctNet.show(watts, "W")}; }
    /** For the tutorial. */
    public void show(double v, double a, boolean trip) { volts = v; amps = a; watts = v * a; tripped = trip; }
    public boolean alarm() { return tripped; }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(status()));
        t.add(Component.literal("    ").append(Component.literal(String.join("   ", DuctNet.show(volts, "V"), String.format("%.1f A", amps), DuctNet.show(watts, "W"))).withStyle(ChatFormatting.AQUA)));
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.feeder.used", String.format("%,.2f", used)).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putBoolean("On", on);
        t.putBoolean("Tripped", tripped);
        t.putBoolean("Held", held);
        t.putDouble("Used", used);
        if (client) { t.putDouble("Volts", volts); t.putDouble("Amps", amps); t.putDouble("Watts", watts); }
    }
    @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        on = !t.contains("On") || t.getBoolean("On");
        tripped = t.getBoolean("Tripped");
        held = t.getBoolean("Held");
        used = t.getDouble("Used");
        if (client) { volts = t.getDouble("Volts"); amps = t.getDouble("Amps"); watts = t.getDouble("Watts"); }
    }
}
