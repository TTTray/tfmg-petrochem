package dev.trey.tfmgpetro.tank;

import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Everything about a tank that most tanks do not use: a label, a fluid lock, a fire.
 * @param label  text on the sides, empty for "whatever is inside"
 * @param sides  which horizontal sides show it, one bit per {@link Direction#get2DDataValue()}
 * @param lock   the only fluid allowed in, or empty
 * @param fire   ticks left to burn
 * @param fuse   ticks until it explodes, 0 for never
 */
public record TankExtras(String label, int sides, FluidStack lock, int fire, int fuse) {
    public static final TankExtras NONE = new TankExtras("", 0, FluidStack.EMPTY, 0, 0);

    public boolean shows(Direction side) { return (sides & 1 << side.get2DDataValue()) != 0; }
    TankExtras withLabel(String text, int newSides) { return new TankExtras(newSides == 0 ? "" : text, newSides, lock, fire, fuse); }
    TankExtras withLock(FluidStack fluid) { return new TankExtras(label, sides, fluid.isEmpty() ? FluidStack.EMPTY : fluid.copyWithAmount(1), fire, fuse); }
    TankExtras withFire(int burn, int bang) { return new TankExtras(label, sides, lock, burn, bang); }

    boolean allows(FluidStack fluid) { return lock.isEmpty() || fluid.isEmpty() || FluidStack.isSameFluidSameComponents(lock, fluid); }

    /** When two tanks become one. */
    TankExtras join(TankExtras o) {
        TankExtras named = sides != 0 ? this : o;
        return new TankExtras(named.label, named.sides, lock.isEmpty() ? o.lock : lock, Math.max(fire, o.fire), Math.max(fuse, o.fuse));
    }

    void write(CompoundTag tag, HolderLookup.Provider registries) {
        if (sides != 0) {
            tag.putString("Label", label);
            tag.putInt("LabelSides", sides);
        }
        if (!lock.isEmpty()) tag.put("Lock", lock.save(registries));
        if (fire > 0) tag.putInt("Fire", fire);
        if (fuse > 0) tag.putInt("Fuse", fuse);
    }

    static TankExtras read(CompoundTag tag, HolderLookup.Provider registries) {
        return new TankExtras(tag.getString("Label"), tag.getInt("LabelSides"),
                FluidStack.parseOptional(registries, tag.getCompound("Lock")), tag.getInt("Fire"), tag.getInt("Fuse"));
    }
}
