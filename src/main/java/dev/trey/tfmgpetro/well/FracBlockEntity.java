package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.unit.Job;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

/** What a pump head or a mixer has inside. Both help themselves from tanks, vaults and barrels that touch them. */
public class FracBlockEntity extends KineticBlockEntity {
    static final int ROOM = 8000, SAND = 64, GLYCOL = 5;
    final boolean mixer;
    /** Mixer: water and glycol. Pump head: what it is to pump. */
    final FluidTank main = tank(ROOM), extra = tank(1000);
    int sand;
    public final dev.trey.tfmgpetro.unit.Refused refused = new dev.trey.tfmgpetro.unit.Refused();
    private double grit;

    public FracBlockEntity(BlockPos p, BlockState s) {
        super(Wells.FRAC_ENTITY.get(), p, s);
        mixer = ((FracBlock) s.getBlock()).mixer;
    }

    private FluidTank tank(int n) { return new FluidTank(n) { @Override protected void onContentsChanged() { setChanged(); } }; }
    private double turn() { return Math.min(1, Math.abs(getSpeed()) / 256); }
    /** mB per tick. */
    double rate() { return (mixer ? Config.fracMixerRate() : Config.fracPumpRate()) * turn(); }

    int sand(int n, boolean simulate) {
        int k = Math.min(n, SAND - sand);
        if (!simulate && k > 0) { sand += k; setChanged(); sendData(); }
        return Math.max(0, k);
    }

    /** Fills itself up from what touches it. */
    void help() {
        for (Direction d : Direction.values()) {
            BlockPos q = worldPosition.relative(d);
            if (!level.isLoaded(q) || level.getBlockEntity(q) instanceof FracBlockEntity || level.getBlockEntity(q) instanceof InterfaceBlockEntity) continue;
            IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
            if (h != null) {
                if (mixer) { pull(h, "minecraft:water", main); pull(h, "ethylene_glycol", extra); }
                else pull(h, "frac_fluid", main);
            }
            if (!mixer || sand >= SAND) continue;
            IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, q, d.getOpposite());
            if (items != null) for (int i = 0; i < items.getSlots() && sand < SAND; i++) if (items.getStackInSlot(i).is(ItemTags.SAND)) sand += items.extractItem(i, SAND - sand, false).getCount();
        }
    }

    private static void pull(IFluidHandler from, String what, FluidTank to) {
        int room = to.getSpace();
        if (room <= 0) return;
        FluidStack may = from.drain(Job.of(what, room), FluidAction.SIMULATE);
        if (may.isEmpty()) return;
        to.fill(from.drain(may.copyWithAmount(to.fill(may.copy(), FluidAction.SIMULATE)), FluidAction.EXECUTE), FluidAction.EXECUTE);
    }

    /** What it can hand over this second, up to so much. */
    int give(int most) {
        if (!mixer) return main.drain(most, FluidAction.EXECUTE).getAmount();
        int n = (int) Math.min(Math.min(most, rate() * 20), Math.min(main.getFluidAmount(), Math.min((sand - grit) * 1000, extra.getFluidAmount() * 1000.0 / GLYCOL)));
        if (n <= 0) return 0;
        main.drain(n, FluidAction.EXECUTE);
        extra.drain((int) Math.ceil(n * GLYCOL / 1000.0), FluidAction.EXECUTE);
        grit += n / 1000.0; // a block of sand for a bucket
        int whole = (int) grit;
        grit -= whole;
        sand = Math.max(0, sand - whole);
        setChanged();
        return n;
    }

    final IItemHandler hatch = new IItemHandler() {
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int i) { return new ItemStack(Items.SAND, sand); }
        @Override public ItemStack insertItem(int i, ItemStack s, boolean simulate) { return isItemValid(i, s) ? s.copyWithCount(s.getCount() - sand(s.getCount(), simulate)) : s; }
        @Override public ItemStack extractItem(int i, int n, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int i) { return SAND; }
        @Override public boolean isItemValid(int i, ItemStack s) { return mixer && s.is(ItemTags.SAND); }
    };

    /** For pipes, for whoever does not want everything to touch. */
    final IFluidHandler pipes = new IFluidHandler() {
        private FluidTank of(FluidStack f) { return mixer ? f.is(Job.of("minecraft:water", 1).getFluid()) ? main : f.is(Job.of("ethylene_glycol", 1).getFluid()) ? extra : null : f.is(Job.of("frac_fluid", 1).getFluid()) ? main : null; }
        @Override public int getTanks() { return mixer ? 2 : 1; }
        @Override public FluidStack getFluidInTank(int i) { return (i == 0 ? main : extra).getFluid(); }
        @Override public int getTankCapacity(int i) { return (i == 0 ? main : extra).getCapacity(); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return of(f) == (i == 0 ? main : extra); }
        @Override public int fill(FluidStack f, FluidAction a) { FluidTank t = of(f); if (t == null && !f.isEmpty() && level != null && !level.isClientSide && refused.note(level, f, 0)) sendData(); return t == null ? 0 : t.fill(f, a); }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }
    };

    private List<Component> refusal() {
        if (!refused.on(level)) return List.of();
        List<FluidStack> takes = mixer ? List.of(Job.of("minecraft:water", 1), Job.of("ethylene_glycol", 1)) : List.of(Job.of("frac_fluid", 1));
        return List.of(Component.translatable("tfmgpetro.refused.use", refused.what().getHoverName()).withStyle(ChatFormatting.RED), dev.trey.tfmgpetro.unit.Refused.takes(takes).copy().withStyle(ChatFormatting.GOLD));
    }

    Component status() {
        if (getSpeed() == 0) return Component.translatable("tfmgpetro.frac.no_rotation").withStyle(ChatFormatting.YELLOW);
        return (mixer ? Component.translatable("tfmgpetro.frac.mixer", main.getFluidAmount(), sand, extra.getFluidAmount()) : Component.translatable("tfmgpetro.frac.pump", (int) rate(), Config.fracRate())).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            if (!refusal().isEmpty()) {
                for (Component c : refusal()) dev.trey.tfmgpetro.GoggleText.line(t, c);
                dev.trey.tfmgpetro.GoggleText.compact(t);
                return true;
            }
            dev.trey.tfmgpetro.GoggleText.line(t, dev.trey.tfmgpetro.GoggleText.action(status()));
            if (getSpeed() == 0) dev.trey.tfmgpetro.GoggleText.shaft(t, this, "side");
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        t.add(Component.literal("     ").append(status()));
        if (!mixer) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.frac.supply").withStyle(ChatFormatting.GRAY)));
        for (Component c : refusal()) t.add(Component.literal("     ").append(c));
        super.addToGoggleTooltip(t, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.put("Main", main.writeToNBT(r, new CompoundTag()));
        t.put("Extra", extra.writeToNBT(r, new CompoundTag()));
        t.putInt("Sand", sand);
        refused.write(t, r);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        main.readFromNBT(r, t.getCompound("Main"));
        extra.readFromNBT(r, t.getCompound("Extra"));
        sand = t.getInt("Sand");
        refused.read(t, r);
    }
}
