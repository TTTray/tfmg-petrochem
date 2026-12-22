package dev.trey.tfmgpetro.flare;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** What a pipe gets from any piece of a stack: the cap on top, looked for again once a second. */
final class FlareAccess implements IFluidHandler {
    private final Level level;
    private final BlockPos pos;
    private long checkAgain = Long.MIN_VALUE;
    @Nullable private FlareCapBlockEntity cap;

    FlareAccess(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos.immutable();
    }

    @Nullable
    private FlareCapBlockEntity cap() {
        long now = level.getGameTime();
        if (now >= checkAgain || cap != null && cap.isRemoved()) {
            checkAgain = now + 20;
            cap = find(level, pos);
        }
        return cap;
    }

    @Nullable
    static FlareCapBlockEntity find(Level level, BlockPos from) {
        BlockPos.MutableBlockPos p = from.mutable();
        for (int i = 0; i <= FlareCapBlockEntity.MAX_STACK; i++) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof FlareCapBlock) return level.getBlockEntity(p) instanceof FlareCapBlockEntity c ? c : null;
            if (!(s.getBlock() instanceof FlareStackBlock)) return null;
            p.move(0, 1, 0);
        }
        return null;
    }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int i) { return FluidStack.EMPTY; }
    @Override public int getTankCapacity(int i) { return cap() == null ? 0 : cap.getTankCapacity(i); }
    @Override public boolean isFluidValid(int i, FluidStack f) { return cap() != null && cap.isFluidValid(i, f); }
    @Override public int fill(FluidStack f, FluidAction a) { return cap() == null ? 0 : cap.fill(f, a); }
    @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }
}
