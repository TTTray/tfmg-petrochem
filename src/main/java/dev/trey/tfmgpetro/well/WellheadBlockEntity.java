package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import dev.trey.tfmgpetro.unit.Job;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** Lets out what lies below, once a second, less and less until it steadies. Never runs dry. */
public class WellheadBlockEntity extends KineticBlockEntity {
    static final int ROOM = 32_000;
    final FluidTank gas = tank(), oil = tank(), frac = tank(), dirty = new FluidTank(1_000_000) { @Override protected void onContentsChanged() { setChanged(); } };
    @Nullable Field field;
    /** 1 when it is new or freshly fracked, sinks to what the config says. */
    double pressure = 1;
    /** Whether the shale is cracked, and mB pumped down for that so far. */
    boolean cracked;
    double pumped;
    private int bottom, share = 1, seen = -1, gasFlow, oilFlow, fracFlow;
    private boolean on = true, shut;

    public WellheadBlockEntity(BlockPos p, BlockState s) { super(Wells.HEAD_ENTITY.get(), p, s); }

    private FluidTank tank() { return new FluidTank(ROOM) { @Override protected void onContentsChanged() { setChanged(); } }; }

    void bottom(int y) {
        bottom = y;
        if (Wellbook.of((ServerLevel) level).was(worldPosition) instanceof Double d) { // the same hole as before, not a new one
            pressure = Math.abs(d);
            cracked = d < 0;
        }
        measure();
        setChanged();
        sendData();
    }

    /** What is there does not change, only a deposit of TFMG has oil whatever the map says. */
    void measure() {
        ServerLevel l = (ServerLevel) level;
        BlockPos b = worldPosition.atY(bottom);
        field = Field.at(l, b.getX(), b.getZ());
        if (l.isLoaded(b) && l.getBlockState(b).is(Wells.deposit()) && Wells.deposit() != net.minecraft.world.level.block.Blocks.AIR && (field.oil() < 60 || field.tight())) field = new Field(Math.max(60, field.oil()), field.tight() ? 0 : field.gas(), false);
        Wellbook.of(l).add(worldPosition);
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide || (level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        second();
    }

    void second() {
        ServerLevel l = (ServerLevel) level;
        if (field == null || loose) {
            // Put on by hand: down along the string or the casing to what lies at its end.
            BlockPos d = worldPosition.below();
            while (l.isLoaded(d) && (l.getBlockState(d).is(Wells.CASING.get()) || DrillStringBlock.is(l.getBlockState(d)))) d = d.below();
            if (Wells.isDeposit(l.getBlockState(d))) bottom(d.getY());
            unfinished = !Wells.isDeposit(l.getBlockState(d)) && d.getY() < worldPosition.getY() - 1;
        }
        Wellbook book = Wellbook.of(l);
        if (field != null && !loose) book.add(worldPosition); // also one that came with a copied world or a schematic: a skid only finds what is listed
        if (book.version != seen) { seen = book.version; share = 1 + book.around(worldPosition, Config.wellSpacing()); }
        boolean was = open();
        shut = l.hasNeighborSignal(worldPosition);
        loose = field == null || unfinished || !l.getBlockState(worldPosition.below()).is(Wells.CASING.get()) && !DrillStringBlock.is(l.getBlockState(worldPosition.below())) && !Wells.isDeposit(l.getBlockState(worldPosition.below())) || dev.trey.tfmgpetro.arm.Ports.where(l, worldPosition) != null;
        int g = gasFlow, o = oilFlow, f = fracFlow;
        if (loose) gasFlow = oilFlow = fracFlow = 0;
        else { crack(); flow(); }
        if (g != gasFlow || o != oilFlow || f != fracFlow || was != open()) {
            l.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            if (Near.anybody(level, worldPosition)) sendData();
        } else if (fracFlow > 0 && Near.anybody(level, worldPosition)) sendData();
        setChanged();
    }

    private boolean open() { return on && !shut && !loose; }
    /** Not on top of a well any more, for example lifted off by a ship. */
    private boolean loose, unfinished;

    /** Part of the best this rock can give: its own pressure, or the pump if that does more. */
    double strength() {
        if (field == null || field.tight() && !cracked) return 0;
        return Math.max(pressure, Math.min(1, pressure + 0.5 * Math.min(1, Math.abs(getSpeed()) / 256)));
    }

    private void flow() {
        gasFlow = oilFlow = 0;
        if (!open() || fracFlow > 0) return;
        double s = strength() / share;
        int g = (int) Math.round(Config.wellGas() * field.gas() / 100.0 * s) * 20, o = (int) Math.round(Config.wellOil() * field.oil() / 100.0 * s) * 20;
        int gotG = g == 0 ? 0 : gas.fill(Job.of("raw_gas", g), IFluidHandler.FluidAction.EXECUTE), gotO = o == 0 ? 0 : oil.fill(Job.of("tfmg:crude_oil", o), IFluidHandler.FluidAction.EXECUTE);
        gasFlow = gotG / 20;
        oilFlow = gotO / 20;
        // It only weakens as far as it really flows.
        double part = g + o == 0 ? 0 : (gotG + gotO) / (double) (g + o), floor = Config.declineTo();
        if (Config.declineHours() > 0 && pressure > floor) pressure = floor + (pressure - floor) * Math.exp(-3 * part / (Config.declineHours() * 3600));
    }

    /** What the pumps push down. Fast enough, it cracks the rock; too slow, most of it only leaks away. */
    private void crack() {
        int had = frac.getFluidAmount();
        fracFlow = had / 20;
        if (had == 0) return;
        if (!field.tight()) { fracFlow = 0; return; }
        frac.drain(had, IFluidHandler.FluidAction.EXECUTE);
        pumped += fracFlow >= Config.fracRate() ? had : had * 0.2;
        dirty.fill(Job.of("produced_water", had * 2 / 5), IFluidHandler.FluidAction.EXECUTE);
        if (level.random.nextInt(3) == 0) level.playSound(null, worldPosition, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.5F, 0.4F);
        if (pumped < Config.fracBuckets() * 1000.0) return;
        pumped = 0;
        cracked = true;
        pressure = 1;
        level.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2, 0.4F);
    }

    /** Whether there is rock to crack: new shale, a frack that is not done, or a well that has weakened. */
    boolean wants() { return field != null && field.tight() && open() && (!cracked || pumped > 0 || pressure < 0.9); }
    /** From the interface of a skid. */
    void inject(int mb) { frac.fill(Job.of("frac_fluid", mb), IFluidHandler.FluidAction.EXECUTE); }

    int signal() { return gasFlow + oilFlow > 0 ? 15 : 0; }

    // ---- control room

    public int gasFlow() { return gasFlow; }
    public int oilFlow() { return oilFlow; }
    public int pressure() { return (int) Math.round(100 * strength()); }
    public int fracked() { return field == null || !field.tight() || cracked && pumped == 0 ? 100 : (int) Math.min(99, pumped / 10 / Config.fracBuckets()); }
    public boolean on() { return on; }
    public void set(boolean on) { if (this.on != on) { this.on = on; setChanged(); sendData(); } }

    // ---- pipes

    private Direction front() { return getBlockState().getValue(WellheadBlock.HORIZONTAL_FACING); }

    /** null for the top and the bottom */
    @Nullable
    IFluidHandler pipes(@Nullable Direction side) {
        if (side == null || side.getAxis() == Direction.Axis.Y) return null;
        Direction f = front();
        return side == f ? new Way(gas) : side == f.getOpposite() ? new Way(oil) : new Way(dirty);
    }

    private record Way(FluidTank t) implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { return t.getFluid(); }
        @Override public int getTankCapacity(int i) { return t.getCapacity(); }
        @Override public boolean isFluidValid(int i, FluidStack s) { return false; }
        @Override public int fill(FluidStack s, FluidAction a) { return 0; }
        @Override public FluidStack drain(FluidStack s, FluidAction a) { return t.drain(s, a); }
        @Override public FluidStack drain(int n, FluidAction a) { return t.drain(n, a); }
    }

    // ---- what it says

    public Component status() {
        if (field == null) return Component.translatable("tfmgpetro.well.waits").withStyle(ChatFormatting.YELLOW);
        if (field.empty()) return Component.translatable("tfmgpetro.well.dry").withStyle(ChatFormatting.RED);
        if (loose) return Component.translatable(unfinished ? "tfmgpetro.well.unfinished" : "tfmgpetro.well.loose").withStyle(ChatFormatting.RED);
        if (!on) return Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED);
        if (shut) return Component.translatable("tfmgpetro.well.shut").withStyle(ChatFormatting.RED);
        if (fracFlow > 0) return Component.translatable(fracFlow >= Config.fracRate() ? "tfmgpetro.well.cracks" : "tfmgpetro.well.leaks", (int) (pumped / 1000), Config.fracBuckets(), fracFlow, Config.fracRate()).withStyle(fracFlow >= Config.fracRate() ? ChatFormatting.GREEN : ChatFormatting.RED);
        if (field.tight() && !cracked) return Component.translatable("tfmgpetro.well.tight", (int) (pumped / 1000), Config.fracBuckets()).withStyle(ChatFormatting.YELLOW);
        if (gasFlow + oilFlow == 0) return Component.translatable("tfmgpetro.well.full").withStyle(ChatFormatting.YELLOW);
        return Component.translatable("tfmgpetro.well.flows", gasFlow, oilFlow).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            dev.trey.tfmgpetro.GoggleText.line(t, status());
            if (getSpeed() == 0) dev.trey.tfmgpetro.GoggleText.shaft(t, this, "top");
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        t.add(Component.literal("     ").append(status()));
        if (field != null && !field.empty()) {
            t.add(Component.literal("     ").append(Component.translatable(field.tight() ? "tfmgpetro.well.shale" : "tfmgpetro.well.field", field.oil(), field.gas()).withStyle(ChatFormatting.GRAY)));
            t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.well.pressure", (int) Math.round(pressure * 100)).withStyle(ChatFormatting.GRAY)));
            if (share > 1) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.well.shares", share, Config.wellSpacing()).withStyle(ChatFormatting.YELLOW)));
        }
        if (!dirty.isEmpty()) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.well.dirty", dirty.getFluidAmount() / 1000).withStyle(ChatFormatting.GRAY)));
        super.addToGoggleTooltip(t, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.put("Gas", gas.writeToNBT(r, new CompoundTag()));
        t.put("Oil", oil.writeToNBT(r, new CompoundTag()));
        t.put("Frac", frac.writeToNBT(r, new CompoundTag()));
        t.put("Dirty", dirty.writeToNBT(r, new CompoundTag()));
        t.putDouble("Pressure", pressure);
        t.putBoolean("Cracked", cracked);
        t.putDouble("Pumped", pumped);
        t.putInt("Bottom", bottom);
        t.putBoolean("On", on);
        if (field != null) t.putInt("Field", field.pack());
        if (!client) return;
        t.putInt("GasFlow", gasFlow);
        t.putInt("OilFlow", oilFlow);
        t.putInt("FracFlow", fracFlow);
        t.putInt("Share", share);
        t.putBoolean("Shut", shut);
        t.putBoolean("Loose", loose);
        t.putBoolean("Unfinished", unfinished);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        gas.readFromNBT(r, t.getCompound("Gas"));
        oil.readFromNBT(r, t.getCompound("Oil"));
        frac.readFromNBT(r, t.getCompound("Frac"));
        dirty.readFromNBT(r, t.getCompound("Dirty"));
        pressure = t.contains("Pressure") ? t.getDouble("Pressure") : 1;
        cracked = t.getBoolean("Cracked");
        pumped = t.getDouble("Pumped");
        bottom = t.getInt("Bottom");
        on = !t.contains("On") || t.getBoolean("On");
        field = t.contains("Field") ? Field.unpack(t.getInt("Field")) : null;
        if (!client) return;
        gasFlow = t.getInt("GasFlow");
        oilFlow = t.getInt("OilFlow");
        fracFlow = t.getInt("FracFlow");
        share = Math.max(1, t.getInt("Share"));
        shut = t.getBoolean("Shut");
        loose = t.getBoolean("Loose");
        unfinished = t.getBoolean("Unfinished");
    }
}
