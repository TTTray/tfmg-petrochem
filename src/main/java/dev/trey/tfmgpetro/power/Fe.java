package dev.trey.tfmgpetro.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Forge Energy in and out. */
final class Fe {
    interface Store {
        int capacity();
        int stored();
        int put(int most, boolean simulate);
        int take(int most, boolean simulate);
    }

    /** @param out whether others may take from it */
    record Access(Store s, boolean in, boolean out) implements IEnergyStorage {
        @Override public int receiveEnergy(int n, boolean simulate) { return in ? s.put(n, simulate) : 0; }
        @Override public int extractEnergy(int n, boolean simulate) { return out ? s.take(n, simulate) : 0; }
        @Override public int getEnergyStored() { return s.stored(); }
        @Override public int getMaxEnergyStored() { return s.capacity(); }
        @Override public boolean canExtract() { return out; }
        @Override public boolean canReceive() { return in; }
    }

    /** Something that only uses power. Cables and batteries fetch it themselves, and generators must not be fed. */
    static IEnergyStorage user(Level level, BlockPos p, Direction to) {
        BlockPos q = p.relative(to);
        if (!level.isLoaded(q)) return null;
        IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, q, to.getOpposite());
        return e != null && e.canReceive() && !e.canExtract() ? e : null;
    }

    private Fe() {}
}
