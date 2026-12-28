package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** What the generator behind it asks of the shaft. */
public class ShaftBlockEntity extends KineticBlockEntity {
    /** SU per RPM. */
    private float load;

    public ShaftBlockEntity(BlockPos p, BlockState s) { super(Units.SHAFT_ENTITY.get(), p, s); }

    @Override public float calculateStressApplied() { return lastStressApplied = load; }

    float load() { return load; }
    void load(float perRpm) {
        if (load == perRpm) return;
        load = perRpm;
        lastStressApplied = perRpm;
        if (hasNetwork()) getOrCreateNetwork().updateStressFor(this, perRpm);
        setChanged();
    }

    /** RPM it would turn at if nothing were overloaded. */
    double turns() { return Math.abs(getTheoreticalSpeed()); }
    /** SU the shaft has left for this generator, its own part counted as free. */
    double spare() { return Math.max(0, capacity - (stress - load * turns())); }
    boolean over() { return isOverStressed(); }

    @Override protected void write(net.minecraft.nbt.CompoundTag t, net.minecraft.core.HolderLookup.Provider r, boolean client) { super.write(t, r, client); t.putFloat("Load", load); }
    @Override protected void read(net.minecraft.nbt.CompoundTag t, net.minecraft.core.HolderLookup.Provider r, boolean client) { super.read(t, r, client); load = t.getFloat("Load"); }
}
