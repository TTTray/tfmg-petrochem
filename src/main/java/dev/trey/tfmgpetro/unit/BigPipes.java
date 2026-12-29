package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * All big pipes that hang together are one line. It holds nothing and does nothing by itself: what a pump or a machine pushes in at one end comes out
 * at the others in the same tick, and what a pump sucks out comes straight from the tanks and machines at the other ends.
 */
public final class BigPipes {
    private static final int LONGEST = 8192;
    /** So much higher than its outlet a machine brings its products by itself. Everything else wants a pump. */
    private static final int LIFT = 2;
    private static final Map<Level, Long2ObjectOpenHashMap<Net>> ALL = new IdentityHashMap<>();

    /** What the line touches: the block, and from where. */
    private record End(BlockPos at, BlockPos from, BlockCapabilityCache<IFluidHandler, Direction> cache) {}

    public static final class Net {
        private final ServerLevel level;
        private final List<BlockPos> blocks = new ArrayList<>();
        private final List<End> ends = new ArrayList<>();
        private final LongOpenHashSet chunks = new LongOpenHashSet();
        private boolean busy;
        private long tick, second;
        private int moved, sum, rate;
        private FluidStack last = FluidStack.EMPTY;

        private Net(ServerLevel l) { level = l; }
        public int size() { return blocks.size(); }
        public int ends() { return ends.size(); }

        private int room() {
            long t = level.getGameTime();
            if (t != tick) { tick = t; moved = 0; }
            if (t - second >= 20 || t < second) { rate = t - second < 40 ? sum / 20 : 0; sum = 0; second = t; }
            return Math.max(0, Config.bigPipeRate() - moved);
        }
        private void count(FluidStack f, int n) { moved += n; sum += n; last = f.copyWithAmount(1); }
        /** mB per tick in the last second. */
        public int rate() { room(); return rate; }

        /** Every tank and machine at the ends once, though the line may touch it twice. */
        private List<IFluidHandler> others(@Nullable BlockPos from, int top) {
            List<IFluidHandler> l = new ArrayList<>();
            Set<Object> seen = new HashSet<>();
            for (End e : ends) {
                if (e.at.equals(from) || e.at.getY() > top || !(e.cache.getCapability() instanceof IFluidHandler h) || h instanceof Tap) continue;
                if (seen.add(whose(e.at, h))) l.add(h);
            }
            return l;
        }
        private Object whose(BlockPos p, IFluidHandler h) {
            if (dev.trey.tfmgpetro.tank.TankIndex.of(level).get(p) instanceof Object t) return t;
            return level.getBlockEntity(p) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity f ? f.getController() : h;
        }

        /** @return how much of it the other ends take */
        int push(FluidStack f, IFluidHandler.FluidAction a, @Nullable BlockPos from, int top) {
            int left = Math.min(f.getAmount(), room());
            if (busy || left <= 0) return 0;
            busy = true;
            try {
                record Way(IFluidHandler h, int most) {}
                List<Way> to = new ArrayList<>();
                for (IFluidHandler h : others(from, top)) { int n = h.fill(f.copyWithAmount(left), IFluidHandler.FluidAction.SIMULATE); if (n > 0) to.add(new Way(h, n)); }
                to.sort(Comparator.comparingInt(Way::most)); // who takes little leaves the rest to the others
                int all = 0;
                for (int i = 0; i < to.size(); i++) {
                    int n = Math.min(to.get(i).most, (left - all + to.size() - i - 1) / (to.size() - i));
                    if (n > 0) all += a.execute() ? to.get(i).h.fill(f.copyWithAmount(n), a) : n;
                }
                if (all > 0 && a.execute()) count(f, all);
                return all;
            } finally { busy = false; }
        }

        /** @param like only this, or whatever comes first */
        FluidStack pull(@Nullable FluidStack like, int most, IFluidHandler.FluidAction a, @Nullable BlockPos from) {
            int left = Math.min(most, room());
            if (busy || left <= 0) return FluidStack.EMPTY;
            busy = true;
            try {
                int all = 0;
                for (IFluidHandler h : others(from, Integer.MAX_VALUE)) {
                    if (all >= left) break;
                    FluidStack g = like == null ? h.drain(left - all, a) : h.drain(like.copyWithAmount(left - all), a);
                    if (g.isEmpty()) continue;
                    if (like == null) like = g.copy();
                    all += g.getAmount();
                }
                if (all == 0) return FluidStack.EMPTY;
                if (a.execute()) count(like, all);
                return like.copyWithAmount(all);
            } finally { busy = false; }
        }

        Component status() {
            int r = rate();
            if (r > 0) return Component.translatable("tfmgpetro.pipe.flows", last.getHoverName(), String.format("%,d", r), size()).withStyle(ChatFormatting.AQUA);
            return Component.translatable(ends.size() < 2 ? "tfmgpetro.pipe.loose" : "tfmgpetro.pipe.still", size(), ends.size()).withStyle(ChatFormatting.YELLOW);
        }

        private void apart() {
            var m = ALL.get(level);
            if (m != null) for (BlockPos p : blocks) m.remove(p.asLong(), this);
        }
    }

    /** What stands next to a line sees of it: goes straight through to the other ends. */
    record Tap(ServerLevel level, BlockPos pos, Direction side) implements IFluidHandler {
        @Nullable private Net net() { return at(level, pos); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { Net n = net(); return n == null ? FluidStack.EMPTY : n.pull(null, 1000, FluidAction.SIMULATE, pos.relative(side)); }
        @Override public int getTankCapacity(int i) { return Config.bigPipeRate(); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return true; }
        @Override public int fill(FluidStack f, FluidAction a) { Net n = f.isEmpty() ? null : net(); return n == null ? 0 : n.push(f, a, pos.relative(side), Integer.MAX_VALUE); }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { Net n = f.isEmpty() ? null : net(); return n == null ? FluidStack.EMPTY : n.pull(f, f.getAmount(), a, pos.relative(side)); }
        @Override public FluidStack drain(int most, FluidAction a) { Net n = net(); return n == null ? FluidStack.EMPTY : n.pull(null, most, a, pos.relative(side)); }
    }
    @Nullable static IFluidHandler tap(Level l, BlockPos p, @Nullable Direction side) { return side != null && l instanceof ServerLevel s ? new Tap(s, p.immutable(), side) : null; }

    @Nullable
    static Net at(Level l, BlockPos p) {
        if (!(l instanceof ServerLevel s) || !s.isLoaded(p) || !BigPipeBlock.is(s.getBlockState(p))) return null;
        Net n = ALL.computeIfAbsent(l, k -> new Long2ObjectOpenHashMap<>()).get(p.asLong());
        return n != null ? n : join(s, p.immutable());
    }

    private static Net join(ServerLevel l, BlockPos first) {
        Net n = new Net(l);
        var all = ALL.get(l);
        LongOpenHashSet seen = new LongOpenHashSet();
        seen.add(first.asLong());
        n.blocks.add(first);
        for (int i = 0; i < n.blocks.size(); i++) {
            BlockPos p = n.blocks.get(i);
            BlockState s = l.getBlockState(p);
            all.put(p.asLong(), n);
            n.chunks.add(ChunkPos.asLong(p));
            for (Direction d : Direction.values()) if (s.getValue(BigPipeBlock.ARM.get(d))) {
                BlockPos q = p.relative(d);
                n.chunks.add(ChunkPos.asLong(q));
                if (!l.isLoaded(q)) continue;
                BlockState o = l.getBlockState(q);
                if (BigPipeBlock.is(o)) { if (o.getValue(BigPipeBlock.ARM.get(d.getOpposite())) && n.blocks.size() < LONGEST && seen.add(q.asLong())) n.blocks.add(q); }
                else if (!o.isAir()) n.ends.add(new End(q, p, BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, l, q, d.getOpposite())));
            }
        }
        return n;
    }

    /** A piece came, went or turned an arm. */
    static void touch(Level l, BlockPos p) {
        var m = ALL.get(l);
        if (m == null) return;
        if (m.get(p.asLong()) instanceof Net n) n.apart();
        for (Direction d : Direction.values()) if (m.get(p.relative(d).asLong()) instanceof Net n) n.apart();
    }

    /** Something came to the side of a piece, or went from there. */
    static void met(Level l, BlockPos p, BlockPos q, boolean joined) {
        var m = ALL.get(l);
        if (m == null || !(m.get(p.asLong()) instanceof Net n)) return;
        boolean known = false;
        for (End e : n.ends) known |= e.at.equals(q) && e.from.equals(p);
        if (known != joined) n.apart();
    }

    static void chunk(ChunkEvent e) {
        var m = e.getLevel() instanceof Level l && !l.isClientSide ? ALL.get(l) : null;
        if (m == null || m.isEmpty()) return;
        long c = e.getChunk().getPos().toLong();
        Set<Net> gone = new HashSet<>();
        for (Net n : m.values()) if (n.chunks.contains(c)) gone.add(n);
        for (Net n : gone) n.apart();
    }
    static void unload(LevelEvent.Unload e) { if (e.getLevel() instanceof Level l) ALL.remove(l); }

    /** What a machine has made runs out into the pipe at its flange by itself, down to whatever lies no higher. */
    static void serve(UnitBlockEntity u, List<UnitPort> all) {
        if (!u.pushes()) return;
        for (UnitPort p : all) {
            Direction d = u.side(p.face());
            BlockPos c = u.at(p), q = c.relative(d);
            if (!u.getLevel().isLoaded(q)) continue;
            BlockState s = u.getLevel().getBlockState(q);
            if (!BigPipeBlock.is(s)) continue;
            if (!s.getValue(BigPipeBlock.ARM.get(d.getOpposite()))) BigPipeBlock.greet(u.getLevel(), q);
            if (!u.gives(p) || !(at(u.getLevel(), q) instanceof Net n)) continue;
            var from = u.tank(p);
            // A second's worth at once, a unit works once a second.
            for (int i = 0; i < 20 && !from.isEmpty(); i++) {
                n.moved = 0;
                int k = n.push(from.getFluid(), IFluidHandler.FluidAction.EXECUTE, c, c.getY() + LIFT);
                if (k == 0) break;
                from.drain(k, IFluidHandler.FluidAction.EXECUTE);
            }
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
        for (BlockPos q : List.copyOf(n.blocks)) if (BigPipeBlock.color(level, q) != c) { any = true; BigPipeBlock.color(level, q, c); }
        if (any && !clean) stack.consume(1, player);
        if (any) level.playSound(null, p, clean ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    private BigPipes() {}
}
