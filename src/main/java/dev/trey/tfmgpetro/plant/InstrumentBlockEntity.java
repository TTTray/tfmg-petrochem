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
public class InstrumentBlockEntity extends BlockEntity implements IHaveGoggleInformation {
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
    public int most() { return most; }
    /** 0 to 1. */
    public float pressure() { return pressure; }
    public FluidStack fluid() { return fluid; }

    void tick() {
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 == 0) look((ServerLevel) level);
    }

    void look(ServerLevel level) {
        BlockPos pipe = InstrumentBlock.pipe(getBlockState(), worldPosition);
        PipelineData.Reading r = null;
        boolean found = false;
        if (level.isLoaded(pipe)) {
            r = PipelineData.of(level).read(level, pipe);
            found = r != null || dev.trey.tfmgpetro.pipeline.Pipelines.isPipe(level.getBlockState(pipe).getBlock());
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
        tooltip.add(Component.literal("    ").append(text().withStyle(piped ? ChatFormatting.AQUA : ChatFormatting.YELLOW)));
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
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
