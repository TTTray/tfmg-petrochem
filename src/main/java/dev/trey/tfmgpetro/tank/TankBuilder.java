package dev.trey.tfmgpetro.tank;

import dev.trey.tfmgpetro.Config;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Forms, grows and splits tanks. Placed and broken blocks are only noted down; once at the end of the tick everything is
 * worked out as boxes, never by scanning the tank. Placing a 48x48 layer or blowing a hole in a tank is one rebuild.
 */
public final class TankBuilder {
    private static final Map<ServerLevel, TankBuilder> LEVELS = new WeakHashMap<>();
    /** Swapping a tank block for a controller block: tell clients, skip neighbour updates and drops. */
    private static final int SWAP = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    /** More loose pieces than this in one tick (a huge explosion) are left unmerged instead of stalling the server. */
    private static final int MAX_PIECES = 600;

    private final ServerLevel level;
    private final TankIndex index;
    private final LongLinkedOpenHashSet added = new LongLinkedOpenHashSet();
    private final LongLinkedOpenHashSet removedUnknown = new LongLinkedOpenHashSet();
    /** Tanks that lost blocks this tick. Held here because a broken controller is gone from the index at once. */
    private final Map<LargeTankBlockEntity, LongLinkedOpenHashSet> broken = new IdentityHashMap<>();

    /** A tank being worked out. */
    private static final class Piece {
        TankBox box;
        FluidStack fluid = FluidStack.EMPTY;
        long amount;
        int body = -1, accent = -1;
        boolean windows = true;
        TankExtras extras = TankExtras.NONE;
        boolean gone;

        Piece(TankBox box) { this.box = box; }

        static Piece of(LargeTankBlockEntity t, TankBox box) {
            Piece p = new Piece(box);
            p.fluid = t.fluid;
            p.amount = t.fluid.getAmount();
            p.body = t.body;
            p.accent = t.accent;
            p.windows = t.windows;
            p.extras = t.extras;
            return p;
        }

        boolean dyed() { return body != -1 || accent != -1; }

        boolean fits(Piece o) {
            return (amount == 0 || o.amount == 0 || FluidStack.isSameFluidSameComponents(fluid, o.fluid))
                    && extras.allows(o.fluid.copyWithAmount(o.amount == 0 ? 0 : 1)) && o.extras.allows(fluid.copyWithAmount(amount == 0 ? 0 : 1))
                    && extras.allows(o.extras.lock())
                    && (!dyed() || !o.dyed() || body == o.body && accent == o.accent);
        }

        /** Takes over the other piece's contents and look; the box is set by the caller. */
        void absorb(Piece o) {
            if (amount == 0) fluid = o.fluid;
            amount += o.amount;
            extras = extras.join(o.extras);
            if (o.box.volume() > box.volume()) windows = o.windows;
            if (!dyed()) {
                body = o.body;
                accent = o.accent;
            }
            o.gone = true;
        }
    }

    public static TankBuilder of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, TankBuilder::new);
    }

    public static void forget(ServerLevel level) { LEVELS.remove(level); }

    private TankBuilder(ServerLevel level) {
        this.level = level;
        this.index = TankIndex.of(level);
    }

    // -- notes taken during the tick -----------------------------------------------------------------------------------
    void placed(BlockPos pos) { added.add(pos.asLong()); }

    void removed(BlockPos pos) {
        if (bursting) return;
        long key = pos.asLong();
        // Loaded this very tick and not looked at yet.
        if (level.getBlockEntity(pos) instanceof LargeTankBlockEntity t && !t.isIndexed() && !broken.containsKey(t)) tryRestore(t);
        LargeTankBlockEntity tank = index.get(pos);
        if (tank == null) for (LargeTankBlockEntity t : broken.keySet()) {
            if (t.box.contains(pos)) {
                tank = t;
                break;
            }
        }
        boolean wasNew = added.remove(key);
        if (tank != null) broken.computeIfAbsent(tank, t -> new LongLinkedOpenHashSet()).add(key);
        else if (!wasNew) removedUnknown.add(key);
    }

    /** A controller came in from disk, or was put down by something that moves blocks with their data. */
    void loaded(LargeTankBlockEntity tank) {
        if (tank.isIndexed() || tryRestore(tank)) return;
        added.add(tank.getBlockPos().asLong());
        strays.add(tank.getBlockPos().asLong());
    }

    void recheck(LargeTankBlockEntity tank) {
        if (tank.box == null) return;
        broken.computeIfAbsent(tank, t -> new LongLinkedOpenHashSet());
    }

    private boolean bursting;
    /** All of a tank that explodes at once: much cheaper than one block after the other. What stays is made into tanks again at the end of the tick. */
    int burst(LargeTankBlockEntity tank, java.util.function.Predicate<BlockPos> stays) {
        TankBox b = tank.box;
        int n = 0;
        tank.unindex();
        bursting = true;
        try {
            for (BlockPos p : b.cells()) {
                if (!level.isLoaded(p) || !LargeTanks.isTank(level.getBlockState(p))) continue;
                boolean keep = stays.test(p);
                if (!keep || p.equals(tank.getBlockPos())) level.setBlock(p, keep ? LargeTanks.TANK.get().defaultBlockState() : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
                if (keep) added.add(p.asLong()); else n++;
            }
        } finally { bursting = false; }
        return n;
    }

    /** True while this class itself exchanges tank and controller blocks. */
    boolean swapping() { return swapping; }

    private boolean swapping;

    /** Trusts a saved shape only if its other corners are tank blocks: a rotated or half-copied tank fails this. */
    private boolean tryRestore(LargeTankBlockEntity tank) {
        TankBox b = tank.box;
        if (b == null) return false;
        for (int i = 1; i < 8; i++) {
            BlockPos c = new BlockPos((i & 1) == 0 ? b.x() : b.maxX(), (i & 2) == 0 ? b.y() : b.maxY(), (i & 4) == 0 ? b.z() : b.maxZ());
            if (level.isLoaded(c) && !LargeTanks.isTank(level.getBlockState(c))) {
                tank.box = null;
                return false;
            }
        }
        tank.index();
        return true;
    }

    // -- the rebuild ---------------------------------------------------------------------------------------------------
    public void endOfTick() {
        if (added.isEmpty() && removedUnknown.isEmpty() && broken.isEmpty()) return;
        List<Piece> pieces = new ArrayList<>();
        Set<LargeTankBlockEntity> replaced = new LinkedHashSet<>();

        findUnloadedOwners();
        for (var e : broken.entrySet()) {
            replaced.add(e.getKey());
            split(e.getKey(), e.getValue(), pieces);
        }
        collectAdded(pieces);
        added.clear();
        removedUnknown.clear();
        broken.clear();
        for (LargeTankBlockEntity t : replaced) t.unindex();

        if (pieces.size() <= MAX_PIECES) {
            mergePairs(pieces, replaced);
            mergeClusters(pieces, replaced);
        }
        swapping = true;
        try {
            commit(pieces, replaced);
        } finally {
            swapping = false;
        }
    }

    /** Blocks changed at the edge of a tank whose controller's chunk is not loaded: load it so the tank is known. */
    private void findUnloadedOwners() {
        for (long key : removedUnknown.toLongArray()) {
            BlockPos pos = BlockPos.of(key);
            loadControllersAround(pos);
            LargeTankBlockEntity tank = index.get(pos);
            if (tank != null) broken.computeIfAbsent(tank, t -> new LongLinkedOpenHashSet()).add(key);
        }
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (long key : added.toLongArray()) {
            for (Direction d : Direction.values()) {
                next.set(BlockPos.getX(key), BlockPos.getY(key), BlockPos.getZ(key)).move(d);
                if (added.contains(next.asLong()) || !level.isLoaded(next) || !LargeTanks.isTank(level.getBlockState(next))) continue;
                if (index.get(next) == null) loadControllersAround(next);
            }
        }
    }

    private void loadControllersAround(BlockPos pos) {
        int reach = (Config.maxTankWidth() + 15) >> 4;
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int x = cx - reach; x <= cx; x++) for (int z = cz - reach; z <= cz; z++) {
            for (BlockEntity be : new ArrayList<>(level.getChunk(x, z).getBlockEntities().values())) {
                if (be instanceof LargeTankBlockEntity t && !t.isIndexed() && !t.isRemoved() && !broken.containsKey(t)) tryRestore(t);
            }
        }
    }

    private void split(LargeTankBlockEntity tank, LongLinkedOpenHashSet cells, List<Piece> out) {
        List<TankBox> boxes = new ArrayList<>(List.of(tank.box));
        for (long key : cells) {
            int x = BlockPos.getX(key), y = BlockPos.getY(key), z = BlockPos.getZ(key);
            for (int i = 0; i < boxes.size(); i++) {
                if (!boxes.get(i).contains(x, y, z)) continue;
                TankBox hit = boxes.get(i);
                boxes.set(i, boxes.getLast());
                boxes.removeLast();
                hit.without(x, y, z, boxes);
                break;
            }
        }
        // Fluid goes to the biggest part first. What no longer fits is lost, like breaking a Create tank.
        boxes.sort(Comparator.comparingLong(TankBox::volume).reversed());
        long left = tank.fluid.getAmount();
        for (TankBox b : boxes) {
            Piece p = Piece.of(tank, b);
            p.amount = Math.min(left, LargeTankBlockEntity.capacityOf(b.volume()));
            left -= p.amount;
            if (!out.isEmpty() && b != boxes.getFirst()) p.extras = p.extras.withLabel("", 0); // the biggest part keeps the sign
            out.add(p);
        }
        if (left > 0 && !cells.isEmpty()) dev.trey.tfmgpetro.leak.Leaks.lost(level, tank.box.aabb(), BlockPos.of(cells.firstLong()), tank.fluid.copyWithAmount((int) left), tank.extras.fire() > 0);
    }

    private void collectAdded(List<Piece> out) {
        for (long key : added) {
            if (level.getBlockEntity(BlockPos.of(key)) instanceof LargeTankBlockEntity t && !t.isIndexed() && !broken.containsKey(t)) tryRestore(t);
        }
        LongLinkedOpenHashSet cells = new LongLinkedOpenHashSet();
        LongArrayList sorted = new LongArrayList(added);
        sorted.sort((a, b) -> {
            int c = Integer.compare(BlockPos.getY(a), BlockPos.getY(b));
            if (c == 0) c = Integer.compare(BlockPos.getZ(a), BlockPos.getZ(b));
            return c != 0 ? c : Integer.compare(BlockPos.getX(a), BlockPos.getX(b));
        });
        for (long key : sorted) {
            BlockPos pos = BlockPos.of(key);
            if (!LargeTanks.isTank(level.getBlockState(pos))) continue;
            LargeTankBlockEntity owner = index.get(pos);
            if (owner != null && !broken.containsKey(owner)) continue;
            if (owner != null && !broken.get(owner).contains(key)) continue;
            if (level.getBlockEntity(pos) instanceof LargeTankBlockEntity t && !t.isIndexed() && !t.fluid.isEmpty()) {
                out.add(Piece.of(t, TankBox.cell(pos))); // moved controller that lost its shape: keep its fluid
            } else cells.add(key);
        }
        // Greedy boxes: a run along x, then rows along z, then layers up.
        int maxW = Config.maxTankWidth(), maxH = Config.maxTankHeight();
        while (!cells.isEmpty()) {
            long first = cells.firstLong();
            int x = BlockPos.getX(first), y = BlockPos.getY(first), z = BlockPos.getZ(first), w = 1, h = 1, d = 1;
            while (w < maxW && cells.contains(BlockPos.asLong(x + w, y, z))) w++;
            while (d < maxW && all(cells, x, y, z + d, w, 1)) d++;
            while (h < maxH && all(cells, x, y + h, z, w, d)) h++;
            TankBox box = new TankBox(x, y, z, w, h, d);
            for (BlockPos p : box.cells()) cells.remove(p.asLong());
            out.add(new Piece(box));
        }
    }

    private static boolean all(LongLinkedOpenHashSet cells, int x, int y, int z, int w, int d) {
        for (int dz = 0; dz < d; dz++) for (int dx = 0; dx < w; dx++)
            if (!cells.contains(BlockPos.asLong(x + dx, y, z + dz))) return false;
        return true;
    }

    private static boolean allowed(TankBox b) {
        return b.w() <= Config.maxTankWidth() && b.d() <= Config.maxTankWidth() && b.h() <= Config.maxTankHeight();
    }

    /** Joins any two that share a whole face, over and over. Building row by row and layer by layer needs only this. */
    private void mergePairs(List<Piece> pieces, Set<LargeTankBlockEntity> replaced) {
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            boolean again = !p.gone;
            while (again) {
                again = false;
                for (Piece o : pieces) {
                    if (o == p || o.gone) continue;
                    if (tryJoin(p, o)) again = true;
                }
                for (LargeTankBlockEntity t : index.touching(p.box)) {
                    Piece o = Piece.of(t, t.box);
                    if (tryJoin(p, o)) {
                        t.unindex();
                        replaced.add(t);
                        again = true;
                    }
                }
            }
        }
        pieces.removeIf(p -> p.gone);
    }

    private static boolean tryJoin(Piece p, Piece o) {
        TankBox joined = p.box.join(o.box);
        if (joined == null || !allowed(joined) || !p.fits(o)) return false;
        p.absorb(o);
        p.box = joined;
        return true;
    }

    /** Catches odd building orders: a group of touching pieces that together fill a box exactly. */
    private void mergeClusters(List<Piece> pieces, Set<LargeTankBlockEntity> replaced) {
        Set<Piece> done = new java.util.HashSet<>();
        for (Piece start : new ArrayList<>(pieces)) {
            if (start.gone || !done.add(start)) continue;
            Map<LargeTankBlockEntity, Piece> tanks = new IdentityHashMap<>();
            List<Piece> group = new ArrayList<>(List.of(start));
            TankBox bounds = start.box;
            long volume = start.box.volume();
            boolean ok = true;
            for (int i = 0; ok && i < group.size(); i++) {
                Piece at = group.get(i);
                List<Piece> near = new ArrayList<>();
                for (Piece o : pieces) if (!o.gone && !group.contains(o) && o.box.touches(at.box)) near.add(o);
                for (LargeTankBlockEntity t : index.touching(at.box)) {
                    if (tanks.containsKey(t)) continue;
                    Piece o = Piece.of(t, t.box);
                    if (start.fits(o)) tanks.put(t, o);
                    near.add(o);
                }
                for (Piece o : near) {
                    if (!start.fits(o)) continue;
                    group.add(o);
                    bounds = bounds.bounds(o.box);
                    volume += o.box.volume();
                }
                ok = allowed(bounds) && group.size() <= MAX_PIECES;
            }
            if (!ok || group.size() < 2 || volume != bounds.volume()) continue;
            Piece sum = new Piece(new TankBox(0, 0, 0, 0, 0, 0));
            boolean fits = true;
            for (Piece o : group) {
                if (!(fits = sum.fits(o))) break;
                boolean gone = o.gone;
                sum.absorb(o);
                o.gone = gone;
            }
            if (!fits) continue;
            for (Piece o : group) o.gone = true;
            for (LargeTankBlockEntity t : tanks.keySet()) {
                t.unindex();
                replaced.add(t);
            }
            sum.box = bounds;
            pieces.removeIf(p -> p.gone);
            pieces.add(sum);
        }
    }

    private void commit(List<Piece> pieces, Set<LargeTankBlockEntity> replaced) {
        LongOpenHashSet corners = new LongOpenHashSet();
        for (Piece p : pieces) corners.add(p.box.corner().asLong());
        LongOpenHashSet comparators = new LongOpenHashSet();
        for (LargeTankBlockEntity t : replaced) comparators.addAll(t.comparators);
        for (LargeTankBlockEntity t : replaced) demote(t.getBlockPos(), corners);
        for (Piece p : pieces) {
            BlockPos corner = p.box.corner();
            if (!level.getBlockState(corner).is(LargeTanks.CONTROLLER.get())) {
                level.setBlock(corner, LargeTanks.CONTROLLER.get().defaultBlockState(), SWAP);
            }
            if (!(level.getBlockEntity(corner) instanceof LargeTankBlockEntity t)) continue;
            t.form(p.box, p.amount == 0 ? FluidStack.EMPTY : p.fluid.copyWithAmount((int) Math.min(Integer.MAX_VALUE, p.amount)),
                    p.body, p.accent, p.windows, p.extras);
        }
        for (long key : strays) demote(BlockPos.of(key), corners);
        strays.clear();
        for (long key : comparators) {
            LargeTankBlockEntity t = index.get(BlockPos.of(key));
            if (t != null) t.comparators.add(key);
        }
    }

    private final LongOpenHashSet strays = new LongOpenHashSet();

    /** Remembers controllers that were placed as plain blocks, so they turn into ordinary tank blocks if not a corner. */
    void placedController(BlockPos pos) { strays.add(pos.asLong()); }

    private void demote(BlockPos pos, LongOpenHashSet corners) {
        if (corners.contains(pos.asLong())) return;
        BlockState state = level.getBlockState(pos);
        if (!state.is(LargeTanks.CONTROLLER.get())) return;
        if (level.getBlockEntity(pos) instanceof LargeTankBlockEntity t && t.isIndexed()) return;
        level.setBlock(pos, LargeTanks.TANK.get().defaultBlockState(), SWAP);
    }

    @Nullable
    public static LargeTankBlockEntity find(net.minecraft.world.level.Level level, BlockPos pos) {
        return TankIndex.of(level).get(pos);
    }

    static Collection<BlockPos> list(TankBox box) {
        List<BlockPos> out = new ArrayList<>((int) box.volume());
        for (BlockPos p : box.cells()) out.add(p.immutable());
        return out;
    }
}
