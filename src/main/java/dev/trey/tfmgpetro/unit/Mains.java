package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Water mains: all pieces that touch are one tank, so length costs nothing and nothing ticks. */
final class Mains {
    private static final int PIECE = 64_000, LONGEST = 4096;

    static final class Net implements IFluidHandler {
        private final List<MainBlockEntity> members = new ArrayList<>();
        private FluidStack fluid = FluidStack.EMPTY;

        int size() { return members.size(); }
        boolean isEmpty() { return fluid.isEmpty(); }
        FluidStack share(int i) { int n = fluid.getAmount(), k = members.size(), x = n / k + (i < n % k ? 1 : 0); return x == 0 ? FluidStack.EMPTY : fluid.copyWithAmount(x); }
        private void dirty() { for (MainBlockEntity m : members) m.setChanged(); }

        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { return fluid; }
        @Override public int getTankCapacity(int i) { return (int) Math.min(2_000_000_000L, (long) PIECE * members.size()); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return true; }

        @Override
        public int fill(FluidStack f, FluidAction a) {
            if (f.isEmpty() || members.isEmpty() || !fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid, f)) return 0;
            int n = Math.min(f.getAmount(), getTankCapacity(0) - fluid.getAmount());
            if (n > 0 && a.execute()) {
                fluid = f.copyWithAmount(fluid.getAmount() + n);
                dirty();
            }
            return n;
        }

        @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.isSameFluidSameComponents(f, fluid) ? drain(f.getAmount(), a) : FluidStack.EMPTY; }

        @Override
        public FluidStack drain(int most, FluidAction a) {
            int n = Math.min(most, fluid.getAmount());
            if (n <= 0) return FluidStack.EMPTY;
            FluidStack out = fluid.copyWithAmount(n);
            if (a.execute()) {
                fluid = n == fluid.getAmount() ? FluidStack.EMPTY : fluid.copyWithAmount(fluid.getAmount() - n);
                dirty();
            }
            return out;
        }
    }

    /** Everybody takes a share home; the next one to ask joins them up anew. */
    static void dissolve(@Nullable Net n) {
        if (n == null) return;
        for (MainBlockEntity m : n.members) if (m.net == n) m.own = n.share(m.index);
        for (MainBlockEntity m : n.members) if (m.net == n) m.net = null;
        n.members.clear();
        n.fluid = FluidStack.EMPTY;
    }

    static void loosen(Level level, BlockPos corner) {
        if (piece(level, corner) instanceof MainBlockEntity m) dissolve(m.net);
        for (Direction d : Direction.values()) if (piece(level, corner.relative(d, 2)) instanceof MainBlockEntity m) dissolve(m.net);
    }

    @Nullable private static MainBlockEntity piece(Level level, BlockPos p) { return level.isLoaded(p) && level.getBlockEntity(p) instanceof MainBlockEntity m && !m.isRemoved() ? m : null; }

    @Nullable
    static Net at(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (level.isClientSide || !(s.getBlock() instanceof MainBlock)) return null;
        MainBlockEntity m = piece(level, MainBlock.corner(s, p));
        return m == null ? null : m.net != null ? m.net : join(level, m);
    }

    private static Net join(Level level, MainBlockEntity first) {
        Set<BlockPos> seen = new HashSet<>(Set.of(first.getBlockPos()));
        List<MainBlockEntity> found = new ArrayList<>(List.of(first));
        FluidStack what = first.own;
        for (int i = 0; i < found.size() && found.size() < LONGEST; i++) for (Direction d : Direction.values()) {
            BlockPos q = found.get(i).getBlockPos().relative(d, 2);
            if (!seen.add(q) || !(piece(level, q) instanceof MainBlockEntity o)) continue;
            dissolve(o.net);
            // Two mains with different fluids can touch without mixing.
            if (!what.isEmpty() && !o.own.isEmpty() && !FluidStack.isSameFluidSameComponents(what, o.own)) continue;
            if (what.isEmpty()) what = o.own;
            found.add(o);
        }
        Net n = new Net();
        int sum = 0;
        for (MainBlockEntity m : found) {
            m.index = n.members.size();
            m.net = n;
            n.members.add(m);
            sum += m.own.getAmount();
            m.own = FluidStack.EMPTY;
        }
        n.fluid = sum == 0 ? FluidStack.EMPTY : what.copyWithAmount(sum);
        return n;
    }

    /** Units take what they need out of mains that touch their feet, and give back what comes out of them. */
    static void serve(UnitBlockEntity u) {
        var box = u.box();
        Set<Net> nets = new LinkedHashSet<>();
        int top = (int) Math.min(box.maxY, box.minY + 4);
        for (BlockPos p : BlockPos.betweenClosed((int) box.minX - 1, (int) box.minY, (int) box.minZ - 1, (int) box.maxX, top - 1, (int) box.maxZ))
            if ((p.getX() < box.minX || p.getX() >= box.maxX) != (p.getZ() < box.minZ || p.getZ() >= box.maxZ) && u.getLevel().getBlockState(p).getBlock() instanceof MainBlock && at(u.getLevel(), p) instanceof Net n) nets.add(n);
        if (nets.isEmpty()) return;
        FluidTank gives = u.kind == UnitKind.COOLING ? u.out[0] : u.back;
        boolean given = false;
        for (Net n : nets) {
            if (n.isEmpty()) continue;
            if (!gives.isEmpty() && FluidStack.isSameFluidSameComponents(gives.getFluid(), n.fluid)) {
                given = true;
                gives.drain(n.fill(gives.getFluid(), IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
            } else if (u.tankFor(n.fluid, false) instanceof FluidTank t) n.drain(t.fill(n.fluid, IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
        if (!given && !gives.isEmpty()) for (Net n : nets) if (n.isEmpty()) {
            gives.drain(n.fill(gives.getFluid(), IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
            break;
        }
    }

    private Mains() {}
}
