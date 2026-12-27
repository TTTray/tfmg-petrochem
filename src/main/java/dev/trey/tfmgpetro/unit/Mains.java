package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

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

        private int top = Integer.MIN_VALUE;
        /** Height of its highest piece. */
        int top() { if (top == Integer.MIN_VALUE) for (MainBlockEntity m : members) top = Math.max(top, m.getBlockPos().getY()); return top; }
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

    /** What pipes hold on to. They keep it for long, while the tank behind it is another one after every change of the line. */
    record Tap(Level level, BlockPos pos) implements IFluidHandler {
        @Nullable private Net net() { return level.isLoaded(pos) ? at(level, pos) : null; }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { Net n = net(); return n == null ? FluidStack.EMPTY : n.fluid; }
        @Override public int getTankCapacity(int i) { Net n = net(); return n == null ? PIECE : n.getTankCapacity(0); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return true; }
        @Override public int fill(FluidStack f, FluidAction a) { Net n = net(); return n == null ? 0 : n.fill(f, a); }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { Net n = net(); return n == null ? FluidStack.EMPTY : n.drain(f, a); }
        @Override public FluidStack drain(int most, FluidAction a) { Net n = net(); return n == null ? FluidStack.EMPTY : n.drain(most, a); }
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
        for (BlockPos q : touching(level, corner)) if (piece(level, q) instanceof MainBlockEntity m) dissolve(m.net);
    }

    /** The pieces whose ends lie against this one, also those that are one block aside. */
    static Set<BlockPos> touching(Level level, BlockPos corner) {
        Set<BlockPos> l = new LinkedHashSet<>();
        for (Direction d : Direction.values()) for (BlockPos q : MainBlock.before(corner, d)) if (level.isLoaded(q)) {
            BlockState s = level.getBlockState(q);
            if (MainBlock.is(s)) l.add(MainBlock.corner(s, q));
        }
        return l;
    }

    @Nullable private static MainBlockEntity piece(Level level, BlockPos p) { return level.isLoaded(p) && level.getBlockEntity(p) instanceof MainBlockEntity m && !m.isRemoved() ? m : null; }

    @Nullable
    static Net at(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (level.isClientSide || !MainBlock.is(s)) return null;
        MainBlockEntity m = piece(level, MainBlock.corner(s, p));
        return m == null ? null : m.net != null ? m.net : join(level, m);
    }

    private static Net join(Level level, MainBlockEntity first) {
        Set<BlockPos> seen = new HashSet<>(Set.of(first.getBlockPos()));
        List<MainBlockEntity> found = new ArrayList<>(List.of(first));
        FluidStack what = first.own;
        for (int i = 0; i < found.size() && found.size() < LONGEST; i++) for (BlockPos q : touching(level, found.get(i).getBlockPos())) {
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

    /** As much as one flange passes, in a second. */
    private static final int LEVEL = 32_000;

    /**
     * A tank and the big pipe that lies against it level out like two vessels that are joined, but nothing runs uphill: a tank
     * gives only what stands higher in it than the highest piece of the line, and takes only up to there. Everything else wants
     * a pump. Once a second, and only for pieces that touch a tank.
     * @return whether there is a tank at all
     */
    static boolean level(Level level, BlockPos corner, BlockState s) {
        boolean any = false;
        for (Direction d : Direction.values()) {
            MainBlock.End e = s.getValue(MainBlock.ENDS.get(d));
            if (!e.open() && e != MainBlock.End.PORT) continue;
            for (BlockPos q : MainBlock.before(corner, d)) {
                if (!level.isLoaded(q) || !tank(level.getBlockState(q))) continue;
                any = true;
                if (at(level, corner) instanceof Net n && level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, q, d.getOpposite()) instanceof IFluidHandler h) level(n, h, base(level, q));
                break;
            }
        }
        return any;
    }

    private static boolean tank(BlockState s) { return s.getBlock() instanceof com.simibubi.create.content.fluids.tank.FluidTankBlock || s.getBlock() instanceof dev.trey.tfmgpetro.tank.LargeTankBlock; }

    /** Bottom and height of a tank. */
    private static int[] base(Level level, BlockPos q) {
        if (dev.trey.tfmgpetro.tank.TankIndex.of(level).get(q) instanceof dev.trey.tfmgpetro.tank.LargeTankBlockEntity t && t.box() != null) return new int[]{t.box().y(), t.box().h()};
        if (level.getBlockEntity(q) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity f && f.getControllerBE() instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity c) return new int[]{c.getBlockPos().getY(), Math.max(1, c.getHeight())};
        return new int[]{q.getY(), 1};
    }

    private static void level(Net n, IFluidHandler h, int[] base) {
        if (h.getTanks() < 1) return;
        FluidStack there = h.getFluidInTank(0);
        if (!there.isEmpty() && !n.fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(there, n.fluid)) return;
        long a = there.getAmount(), ca = h.getTankCapacity(0), b = n.fluid.getAmount(), cb = n.getTankCapacity(0);
        if (ca <= 0 || a + b == 0) return;
        long move = a - Math.round((double) (a + b) / (ca + cb) * ca);
        // In mB of the tank: what stands above the line, and what fits in below its top.
        double slab = (double) ca / base[1], line = slab * (n.top() - base[0]);
        long k0 = move > 0 ? a - (long) Math.ceil(Math.max(0, line)) : (long) Math.floor(Math.min(ca, line + 2 * slab)) - a;
        long amount = Math.min(Math.abs(move), k0);
        if (amount < 20) return;
        int most = (int) Math.min(amount, LEVEL);
        var go = IFluidHandler.FluidAction.EXECUTE;
        if (move > 0) {
            int k = n.fill(there.copyWithAmount(most), IFluidHandler.FluidAction.SIMULATE);
            n.fill(h.drain(there.copyWithAmount(k), go), go);
        } else n.drain(h.fill(n.fluid.copyWithAmount(most), go), go);
    }

    /** At every flange with a main in front of it: takes what the unit needs there, or gives what comes out. */
    static void serve(UnitBlockEntity u, List<UnitPort> all) {
        for (UnitPort p : all) {
            if (!p.big() && !(u instanceof TowerBlockEntity)) continue;
            Direction d = u.side(p.face());
            BlockPos q = null;
            for (BlockPos c : u.cells(p)) if (u.getLevel().isLoaded(c.relative(d)) && MainBlock.is(u.getLevel().getBlockState(c.relative(d)))) { q = c.relative(d); break; }
            if (q == null || !(at(u.getLevel(), q) instanceof Net n)) continue;
            MainBlock.greet(u.getLevel(), q, d.getOpposite());
            var go = IFluidHandler.FluidAction.EXECUTE;
            if (u instanceof TowerBlockEntity t) {
                var flange = t.big(p);
                if (!n.fluid.isEmpty() && flange.isFluidValid(0, n.fluid)) n.drain(flange.fill(n.fluid, go), go);
                else flange.drain(n.fill(flange.getFluidInTank(0), go), go);
                continue;
            }
            var door = new UnitBlockEntity.Access(u, p);
            if (u.gives(p)) door.drain(n.fill(door.getFluidInTank(0), go), go);
            else n.drain(door.fill(n.fluid, go), go);
        }
    }

    /** One dye for everything that hangs together; a wet sponge takes it off. */
    static boolean paint(Level level, BlockPos p, ItemStack stack, Player player) {
        boolean clean = stack.is(Items.WET_SPONGE);
        DyeColor dye = clean ? null : DyeColor.getColor(stack);
        if (!clean && dye == null || !player.mayBuild()) return false;
        if (level.isClientSide || !(at(level, p) instanceof Net n)) return true;
        int c = clean ? 0 : dye.getId() + 1;
        boolean any = false;
        for (MainBlockEntity m : List.copyOf(n.members)) if (m.color != c) { any = true; MainBlock.paint(m, c); }
        if (any && !clean) stack.consume(1, player);
        if (any) level.playSound(null, p, clean ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    private Mains() {}
}
