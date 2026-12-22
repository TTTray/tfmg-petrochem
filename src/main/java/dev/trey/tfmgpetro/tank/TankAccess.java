package dev.trey.tfmgpetro.tank;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * What pipes get from any tank block. Looks its tank up again only when some tank changed shape, so a tank can grow,
 * split or load later without having to invalidate thousands of cached capabilities.
 */
final class TankAccess implements IFluidHandler {
    private final Level level;
    private final BlockPos pos;
    private final TankIndex index;
    private int version;
    @Nullable private LargeTankBlockEntity tank;

    TankAccess(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
        this.index = TankIndex.of(level);
        this.version = index.version - 1;
    }

    @Nullable
    private LargeTankBlockEntity tank() {
        int now = index.version;
        if (now != version) {
            version = now;
            tank = index.get(pos);
        }
        return tank;
    }

    @Override public int getTanks() { return 1; }

    @Override
    public FluidStack getFluidInTank(int i) {
        LargeTankBlockEntity t = tank();
        return t == null ? FluidStack.EMPTY : t.fluid;
    }

    @Override
    public int getTankCapacity(int i) {
        LargeTankBlockEntity t = tank();
        return t == null ? 0 : t.getTankCapacity(i);
    }

    @Override public boolean isFluidValid(int i, FluidStack stack) { return tank() != null; }

    @Override
    public int fill(FluidStack stack, FluidAction action) {
        LargeTankBlockEntity t = tank();
        return t == null ? 0 : t.fill(stack, action);
    }

    @Override
    public FluidStack drain(FluidStack stack, FluidAction action) {
        LargeTankBlockEntity t = tank();
        return t == null ? FluidStack.EMPTY : t.drain(stack, action);
    }

    @Override
    public FluidStack drain(int max, FluidAction action) {
        LargeTankBlockEntity t = tank();
        return t == null ? FluidStack.EMPTY : t.drain(max, action);
    }
}
