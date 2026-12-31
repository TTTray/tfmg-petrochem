package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.arm.ArmBlockEntity;
import dev.trey.tfmgpetro.trade.Batch;
import dev.trey.tfmgpetro.trade.TradePanel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** Pumps slowly, a quarter of its RPM in mB per tick, and exactly as much as it is told to: once for every pulse, or for good. */
public class DosingPumpBlockEntity extends KineticBlockEntity implements Batch, Push.Counter, TradePanel.Window {
    public static final int MOST = 128_000, SLOWER = 4;

    final FluidTank tank = new FluidTank(1000) { @Override protected void onContentsChanged() { setChanged(); } };
    private final Push.Side inlet = new Push.Side(), outlet = new Push.Side();
    private int lot = 1000, moved, flow, told = -1;
    private long open, sold;
    private double allowed;
    /** Never stops, whatever the amount. */
    private boolean always, stopped, powered;

    public DosingPumpBlockEntity(BlockPos p, BlockState s) { super(Valves.DOSER_ENTITY.get(), p, s); }

    /** Ponder only. */
    public void show(int lot, long open) { this.lot = lot; this.open = open; }

    @Override public int flow() { return flow; }
    @Override public long open() { return open; }
    @Override public long sold() { return sold; }
    @Override public long passed() { return sold; }
    @Override public int lot() { return lot; }
    @Override public boolean stopped() { return stopped; }
    boolean runs() { return !stopped && (always || open > 0); }
    private double rate() { return runs() ? Math.abs(getSpeed()) / SLOWER : 0; }

    @Override public void stop(boolean on) { if (stopped != on) { stopped = on; news(); } }
    @Override public void lot(int mb) { lot = Math.clamp(mb, 1, MOST); news(); }
    @Override public void batch() { if (stopped || always || open > 0) return; open = lot; news(); }
    @Override public void cancel() { if (open == 0) return; open = 0; allowed = 0; news(); }
    void always(boolean on) { always = on; open = 0; allowed = 0; news(); }

    void powered(boolean on) {
        if (powered == on) return;
        powered = on;
        if (on) batch();
        setChanged();
    }

    private void news() {
        setChanged();
        if (level == null || level.isClientSide) return;
        sendData();
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    private Direction front() { return getBlockState().getValue(DosingPumpBlock.HORIZONTAL_FACING); }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        double rate = rate();
        allowed = rate == 0 ? 0 : Math.min(allowed + rate, rate * 5 + 1);
        Direction out = front(), in = out.getOpposite();
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 == 0) {
            inlet.want(level, worldPosition, in, true, (int) Math.ceil(rate));
            outlet.want(level, worldPosition, out, false, (int) Math.ceil(rate));
        }
        if (rate > 0) {
            if (tank.getSpace() > 0 && ControlValveBlockEntity.beside(level, worldPosition, in) instanceof IFluidHandler from) ArmBlockEntity.move(from, tank, (int) Math.ceil(rate));
            if (may() > 0 && ControlValveBlockEntity.beside(level, worldPosition, out) instanceof IFluidHandler to) went(ArmBlockEntity.move(tank, to, may()));
        }
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        flow = Math.round(moved / 20F);
        moved = 0;
        if (flow != told && dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) { told = flow; sendData(); }
    }

    /** What may leave now. */
    private int may() { return (int) Math.min(allowed, always ? Integer.MAX_VALUE : open); }

    private void went(int n) {
        if (n <= 0) return;
        allowed -= n;
        moved += n;
        sold += n;
        if (always) return;
        open -= n;
        if (open > 0) return;
        open = 0;
        allowed = 0;
        news();
    }

    @Nullable
    IFluidHandler pipes(@Nullable Direction side) {
        if (side == null || side.getAxis() != front().getAxis()) return null;
        boolean in = side != front();
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int i) { return tank.getFluid(); }
            @Override public int getTankCapacity(int i) { return tank.getCapacity(); }
            @Override public boolean isFluidValid(int i, FluidStack f) { return in; }
            @Override public int fill(FluidStack f, FluidAction a) { return in && rate() > 0 ? tank.fill(f, a) : 0; }
            @Override public FluidStack drain(FluidStack f, FluidAction a) { return in || !FluidStack.isSameFluidSameComponents(f, tank.getFluid()) ? FluidStack.EMPTY : drain(f.getAmount(), a); }

            @Override
            public FluidStack drain(int n, FluidAction a) {
                if (in || may() <= 0) return FluidStack.EMPTY;
                FluidStack got = tank.drain(Math.min(n, may()), a);
                if (a.execute()) went(got.getAmount());
                return got;
            }
        };
    }

    // ---- the window

    @Override
    public CompoundTag view(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("Pump", true);
        t.putBoolean("Mine", true);
        t.putBoolean("Always", always);
        t.putBoolean("Stopped", stopped);
        t.putInt("Lot", lot);
        t.putLong("Open", open);
        t.putLong("Sold", sold);
        t.putInt("Flow", flow);
        t.putInt("Rate", (int) (Math.abs(getTheoreticalSpeed()) / SLOWER));
        if (!tank.isEmpty()) t.putString("Fluid", BuiltInRegistries.FLUID.getKey(tank.getFluid().getFluid()).toString());
        return t;
    }

    @Override
    public void act(ServerPlayer p, String verb, int n, int deal) {
        if (!p.mayBuild() || !p.level().mayInteract(p, worldPosition)) return;
        switch (verb) {
            case "lot" -> lot(n);
            case "run" -> batch();
            case "cancel" -> cancel();
            case "stop" -> stop(!stopped);
            case "always" -> always(!always);
            default -> {}
        }
    }

    Component status() {
        if (stopped) return Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED);
        if (!runs()) return Component.translatable("tfmgpetro.doser.ready").withStyle(ChatFormatting.GRAY);
        if (getSpeed() == 0) return Component.translatable("tfmgpetro.doser.no_rotation").withStyle(ChatFormatting.YELLOW);
        if (tank.isEmpty()) return Component.translatable("tfmgpetro.doser.empty").withStyle(ChatFormatting.YELLOW);
        return (always ? Component.translatable("tfmgpetro.valve.flows", flow, tank.getFluid().getHoverName()) : Component.translatable("tfmgpetro.trade.open", open, flow)).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            dev.trey.tfmgpetro.GoggleText.line(t, dev.trey.tfmgpetro.GoggleText.action(status()));
            if (getSpeed() == 0) dev.trey.tfmgpetro.GoggleText.shaft(t, this, "side");
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        t.add(Component.literal("    ").append(always ? Component.translatable("tfmgpetro.doser.always") : Component.translatable("tfmgpetro.doser.lot", lot)).withStyle(ChatFormatting.GOLD));
        t.add(Component.literal("    ").append(status()));
        Reach.tell(t, level, worldPosition, front(), front().getOpposite(), com.simibubi.create.content.fluids.FluidPropagator.getPumpRange());
        super.addToGoggleTooltip(t, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.put("Tank", tank.writeToNBT(r, new CompoundTag()));
        t.putInt("Lot", lot);
        t.putLong("Open", open);
        t.putLong("Sold", sold);
        t.putInt("Flow", flow);
        t.putBoolean("Always", always);
        t.putBoolean("Stopped", stopped);
        t.putBoolean("Powered", powered);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        tank.readFromNBT(r, t.getCompound("Tank"));
        if (t.contains("Lot")) lot = Math.clamp(t.getInt("Lot"), 1, MOST);
        open = t.getLong("Open");
        sold = t.getLong("Sold");
        flow = t.getInt("Flow");
        always = t.getBoolean("Always");
        stopped = t.getBoolean("Stopped");
        powered = t.getBoolean("Powered");
    }
}
