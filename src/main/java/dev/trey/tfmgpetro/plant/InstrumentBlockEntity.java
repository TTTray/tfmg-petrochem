package dev.trey.tfmgpetro.plant;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.pipeline.PipelineData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.List;

/** Reads its pipe twice a second: a pipeline from its bookkeeping, a Create pipe from the pressure in it. */
public class InstrumentBlockEntity extends BlockEntity implements IHaveGoggleInformation, ValuePanel.Dial {
    /** What a full pressure gauge stands for. */
    public static final int BAR = 80;
    /** Create pressure that moves 1024 mB per tick, as much as the Between-Bearings Pump gives. */
    private static final float FULL = 2048;

    private boolean piped;
    private int flow, most;
    private float pressure;
    private FluidStack fluid = FluidStack.EMPTY;
    /** Where it flows to, null if it cannot be told. */
    @javax.annotation.Nullable private net.minecraft.core.Direction way;
    /** Flow meters: only this one counts for the comparator, empty for any. */
    private FluidStack watch = FluidStack.EMPTY;
    /** Flow meters: buckets it lets pass before it shuts the Control Valve on that line, 0 for no end, and mB counted so far. */
    private int batch;
    private double total;
    private boolean done, powered;
    /** What stands on the same line and knows exactly what went through it, and what it said last. */
    @javax.annotation.Nullable private BlockPos exact, valve;
    private long said = -1;
    private int search;

    public double total() { return total; }
    public boolean done() { return done; }

    // ---- the window: a slider for the amount

    @Override public int value() { return batch; }
    @Override public int most() { return 1000; }
    @Override public int step() { return 1; }
    @Override public Component title() { return getBlockState().getBlock().getName(); }
    @Override public String unit() { return batch == 0 ? "tfmgpetro.meter.endless" : "tfmgpetro.meter.unit"; }
    @Override public Component status() {
        if (done) return Component.translatable("tfmgpetro.meter.done", buckets(total)).withStyle(ChatFormatting.GOLD);
        if (batch > 0 && valve == null && level != null && !level.isClientSide) return Component.translatable("tfmgpetro.meter.no_valve").withStyle(ChatFormatting.YELLOW);
        return Component.translatable("tfmgpetro.meter.passed", buckets(total)).withStyle(ChatFormatting.GREEN);
    }
    private static String buckets(double mb) { return String.format(java.util.Locale.ROOT, mb < 100_000 ? "%.1f" : "%.0f", mb / 1000); }

    /** Every setting begins to count anew. */
    @Override public void dial(int v) { batch = Math.clamp(v, 0, 1000); again(); }

    void again() {
        total = 0;
        said = -1;
        done(false);
        if (valve() instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v) v.quota(batch > 0 ? batch * 1000L : -1);
        news();
    }

    @javax.annotation.Nullable private dev.trey.tfmgpetro.valve.ControlValveBlockEntity valve() { return valve != null && level != null && level.isLoaded(valve) && level.getBlockEntity(valve) instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v ? v : null; }

    /** A redstone pulse starts the next batch. */
    void powered(boolean on) {
        if (on && !powered && kind() == InstrumentKind.FLOW) again();
        powered = on;
    }

    private void done(boolean on) {
        done = on;
        if (level == null || level.isClientSide) return;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    /** Taken off: the valve is free again. */
    void release() { if (batch > 0 && valve() instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v) v.quota(-1); }

    private void news() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private void count(ServerLevel l, BlockPos pipe) {
        if (kind() != InstrumentKind.FLOW) return;
        if (search-- <= 0) { search = 10; line(l, pipe); }
        double was = total;
        // The valve counts down by itself, so it shuts to the drop.
        if (batch > 0 && valve() instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v) {
            if (v.quota() < 0) v.quota(Math.max(0, Math.round(batch * 1000.0 - total)));
            total = batch * 1000.0 - v.quota();
        } else if (exact != null && l.isLoaded(exact) && l.getBlockEntity(exact) instanceof dev.trey.tfmgpetro.valve.Push.Counter c) {
            long now = c.passed();
            if (said >= 0 && now > said) total += now - said;
            said = now;
        } else if (watch.isEmpty() || match()) total += flow * 10.0;
        if (!done && batch > 0 && total >= batch * 1000.0) { done(true); news(); }
        else if (total != was && dev.trey.tfmgpetro.Near.anybody(l, worldPosition)) news();
    }

    /** Looks along the pipes, 32 of them at most, for the nearest thing that counts and the nearest Control Valve. */
    private void line(ServerLevel l, BlockPos start) {
        BlockPos had = valve;
        exact = valve = null;
        java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>(List.of(start));
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(next);
        for (int n = 0; !next.isEmpty() && n < 32 && (exact == null || valve == null); n++) {
            BlockPos p = next.poll();
            if (!l.isLoaded(p)) continue;
            var be = l.getBlockEntity(p);
            if (exact == null && be instanceof dev.trey.tfmgpetro.valve.Push.Counter) exact = p;
            if (valve == null && be instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity) valve = p;
            var pipe = FluidPropagator.getPipe(l, p);
            if (pipe != null) for (var d : FluidPropagator.getPipeConnections(l.getBlockState(p), pipe)) if (seen.add(p.relative(d))) next.add(p.relative(d));
        }
        if (exact == null) said = -1;
        // Another valve now, or none: the old one is free again.
        if (batch > 0 && had != null && !had.equals(valve) && l.isLoaded(had) && l.getBlockEntity(had) instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v) v.quota(-1);
    }

    public InstrumentBlockEntity(BlockPos pos, BlockState state) { super(Instruments.ENTITY.get(), pos, state); }

    /** Ponder scenes only. */
    public void show(int flow, float pressure) {
        piped = true;
        this.flow = flow;
        this.pressure = pressure;
    }

    public void show(FluidStack fluid, net.minecraft.core.Direction way) {
        piped = true;
        this.fluid = fluid;
        this.way = way;
    }

    @javax.annotation.Nullable public net.minecraft.core.Direction way() { return way; }

    public InstrumentKind kind() { return ((InstrumentBlock) getBlockState().getBlock()).kind; }
    void watch(FluidStack f) {
        watch = f.isEmpty() ? FluidStack.EMPTY : f.copyWithAmount(1);
        setChanged();
        if (level == null || level.isClientSide) return;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }
    /** The fluid it looks out for is passing right now. */
    public boolean match() { return flow > 0 && (watch.isEmpty() || FluidStack.isSameFluidSameComponents(watch, fluid)); }
    Component watching() { return watch.isEmpty() ? Component.translatable("tfmgpetro.instrument.any") : Component.translatable("tfmgpetro.instrument.watch", watch.getHoverName()); }
    /** False if there is no pipe to read. */
    public boolean piped() { return piped; }
    public int flow() { return flow; }
    public int limit() { return most; }
    /** 0 to 1. */
    public float pressure() { return pressure; }
    public FluidStack fluid() { return fluid; }

    void tick() {
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 != 0) return;
        look((ServerLevel) level);
        count((ServerLevel) level, InstrumentBlock.pipe(getBlockState(), worldPosition));
    }

    void look(ServerLevel level) {
        BlockPos pipe = InstrumentBlock.pipe(getBlockState(), worldPosition);
        PipelineData.Reading r = null;
        boolean found = false;
        if (level.isLoaded(pipe)) {
            r = PipelineData.of(level).read(level, pipe);
            found = r != null || dev.trey.tfmgpetro.pipeline.Pipelines.isPipe(level.getBlockState(pipe).getBlock());
            if (!found && level.getBlockEntity(pipe) instanceof dev.trey.tfmgpetro.valve.Push.Counter) { // right on a valve or a metering pump: that knows best
                found = true;
                var h = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, pipe, level.getBlockState(pipe).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING));
                int f = level.getBlockEntity(pipe) instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v ? v.flow() : level.getBlockEntity(pipe) instanceof dev.trey.tfmgpetro.trade.Batch b ? b.flow() : 0;
                r = new PipelineData.Reading(h == null ? FluidStack.EMPTY : h.getFluidInTank(0), f, 1024, 0, level.getBlockState(pipe).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING));
            }
            var create = found ? null : FluidPropagator.getPipe(level, pipe);
            if (create != null) {
                found = true;
                float through = 0, high = 0;
                FluidStack in = FluidStack.EMPTY;
                net.minecraft.core.Direction to = null;
                for (var c : create.interfaces.values()) {
                    high = Math.max(high, Math.max(c.getPressure().getFirst(), c.getPressure().getSecond()));
                    var f = create.getFlow(c.side);
                    if (f == null || !f.inbound || !f.complete || f.fluid.isEmpty()) continue;
                    through += c.getPressure().getFirst();
                    in = f.fluid;
                    to = c.side.getOpposite();
                }
                r = new PipelineData.Reading(in, (int) (through / 2), 1024, Math.min(1, high / FULL), to);
            }
        }
        int newFlow = r == null ? 0 : r.flow(), newMost = r == null ? 0 : r.most();
        float newPressure = r == null ? 0 : r.pressure();
        FluidStack newFluid = r == null || r.fluid().isEmpty() ? FluidStack.EMPTY : r.fluid().copyWithAmount(1);
        var newWay = r == null ? null : r.way();
        if (kind() == InstrumentKind.LABEL && found && newFluid.isEmpty()) { // still says what was in it last, like a painted one
            newFluid = fluid;
            newWay = way;
        }
        if (found == piped && newWay == way && newFlow == flow && newMost == most && Math.abs(newPressure - pressure) < 0.005F && FluidStack.matches(newFluid, fluid)) return;
        int before = signal();
        piped = found;
        flow = newFlow;
        most = newMost;
        pressure = newPressure;
        fluid = newFluid;
        way = newWay;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        if (signal() != before) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    /** For a comparator: 0 only when there is nothing. */
    int signal() {
        if (batch > 0) return done ? 15 : 0;
        if (!watch.isEmpty()) return match() ? 15 : 0;
        float share = kind() == InstrumentKind.FLOW ? most == 0 ? 0 : flow / (float) most : pressure;
        return share <= 0 ? 0 : Math.clamp(Math.round(share * 15), 1, 15);
    }

    /** The reading in words, also for display boards. */
    MutableComponent text() {
        if (!piped) return Component.translatable("tfmgpetro.instrument.none");
        if (kind() == InstrumentKind.LABEL) return fluid.isEmpty() ? Component.translatable("tfmgpetro.instrument.empty") : fluid.getHoverName().copy();
        MutableComponent c = kind() == InstrumentKind.FLOW ? Component.translatable("tfmgpetro.instrument.flow", flow) : Component.translatable("tfmgpetro.instrument.pressure", Math.round(pressure * BAR));
        return fluid.isEmpty() ? c : c.append(" ").append(fluid.getHoverName());
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(tooltip, text().withStyle(piped ? ChatFormatting.AQUA : ChatFormatting.YELLOW));
        tooltip.add(Component.literal("    ").append(text().withStyle(piped ? ChatFormatting.AQUA : ChatFormatting.YELLOW)));
        if (kind() == InstrumentKind.FLOW && (total > 0 || batch > 0)) tooltip.add(Component.literal("    ").append(batch == 0 ? Component.translatable("tfmgpetro.meter.passed", buckets(total)) : Component.translatable("tfmgpetro.meter.of", buckets(total), batch)).withStyle(done ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        if (!watch.isEmpty()) tooltip.add(Component.literal("    ").append(watching().copy().withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.putBoolean("Piped", piped);
        tag.putInt("Flow", flow);
        tag.putInt("Most", most);
        tag.putFloat("Pressure", pressure);
        tag.putByte("Way", (byte) (way == null ? -1 : way.get3DDataValue()));
        tag.put("Fluid", fluid.saveOptional(lookup));
        tag.put("Watch", watch.saveOptional(lookup));
        if (kind() != InstrumentKind.FLOW) return;
        tag.putInt("Batch", batch);
        tag.putDouble("Total", total);
        tag.putBoolean("Done", done);
        tag.putBoolean("Powered", powered);
        if (valve != null) tag.putLong("Valve", valve.asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        piped = tag.getBoolean("Piped");
        flow = tag.getInt("Flow");
        most = tag.getInt("Most");
        pressure = tag.getFloat("Pressure");
        fluid = FluidStack.parseOptional(lookup, tag.getCompound("Fluid"));
        way = !tag.contains("Way") || tag.getByte("Way") < 0 ? null : net.minecraft.core.Direction.from3DDataValue(tag.getByte("Way"));
        watch = FluidStack.parseOptional(lookup, tag.getCompound("Watch"));
        batch = tag.getInt("Batch");
        total = tag.getDouble("Total");
        done = tag.getBoolean("Done");
        powered = tag.getBoolean("Powered");
        valve = tag.contains("Valve") ? BlockPos.of(tag.getLong("Valve")) : null;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
