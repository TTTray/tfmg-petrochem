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

    /** The other end of the shaft, right through the machine. */
    @javax.annotation.Nullable
    private BlockPos other() {
        if (level == null || !(UnitIndex.of(level).get(worldPosition) instanceof ElectricBlockEntity e) || e.shaftAt() == null) return null;
        return worldPosition.equals(e.shaftAt()) ? e.shaftEnd() : e.shaftAt();
    }
    @Override
    public java.util.List<BlockPos> addPropagationLocations(com.simibubi.create.content.kinetics.base.IRotate block, BlockState s, java.util.List<BlockPos> l) {
        super.addPropagationLocations(block, s, l);
        if (other() instanceof BlockPos p && !l.contains(p)) l.add(p);
        return l;
    }
    @Override
    public float propagateRotationTo(KineticBlockEntity to, BlockState from, BlockState at, BlockPos diff, boolean axes, boolean cogs) {
        return to instanceof ShaftBlockEntity && to.getBlockPos().equals(other()) ? 1 : super.propagateRotationTo(to, from, at, diff, axes, cogs);
    }
    @Override
    public boolean isCustomConnection(KineticBlockEntity o, BlockState s, BlockState t) { return o instanceof ShaftBlockEntity && o.getBlockPos().equals(other()) || super.isCustomConnection(o, s, t); }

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
