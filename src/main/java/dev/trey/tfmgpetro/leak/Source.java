package dev.trey.tfmgpetro.leak;

import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.tank.TankRemote;
import dev.trey.tfmgpetro.unit.UnitFire;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.List;

/** Something that can leak: a large tank, a tower or a machine. */
public interface Source {
    /** @param foot where its bottom is, in the world  @param high how high it stands when it is full  @param runs whether it also runs down from above to a hole anywhere, as from the trays of a tower */
    record Vessel(IFluidHandler tank, FluidStack fluid, double fill, double foot, double high, boolean runs) {
        /** Blocks of liquid above a height; a gas presses everywhere. */
        double head(double y) { double h = fluid.is(Leaks.GAS) ? high * fill : foot + high * fill - y; return runs && !fluid.isEmpty() ? Math.max(0.4, h) : h; }
    }

    BlockPos core();
    AABB room();
    List<Vessel> vessels();
    Fires.Burning fire();
    /** @param again its own leak lights it once more after it went off: that is no second bang */
    boolean light(boolean again);

    @Nullable
    static Source at(Level l, BlockPos p) { Source t = TankRemote.source(l, p); return t != null ? t : UnitFire.source(l, p); }
}
