package dev.trey.tfmgpetro.unit;

import com.simibubi.create.api.boiler.BoilerHeater;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** A distillation tower of real blocks. It looks at what was built only when something was placed or broken, and works once a second like every unit. */
public class TowerBlockEntity extends UnitBlockEntity {
    /** Rings it can have. */
    public static final int HIGH = 78;
    /** Trays closer than this leave no room to stand. */
    static final int GAP = 2;
    private int rings, windows;
    private final BitSet trays = new BitSet();
    private boolean head, open, loose;
    /** Whether there are different things inside. */
    private boolean mixed;
    /** The lowest piece of an open door. */
    @Nullable private BlockPos door;
    /** The first gap in the wall, null if there is none. */
    @Nullable private BlockPos gap;
    /** An output: where, its ring, how many trays are below it, and which way it points. */
    public record Tap(BlockPos at, int ring, int floor, Direction out) {}
    /** From below. */
    private List<Tap> taps = List.of();
    /** Whether something sits on the head. */
    private boolean dome;
    /** Rings somebody put a walkway around, and those where it was taken off. */
    private final BitSet decks = new BitSet(), bare = new BitSet();
    /** Where the walkways are now. */
    private final BitSet walks = new BitSet();
    /** A tower saved before the outputs were blocks of their own: what its flanges gave, while it is looked over for the first time. */
    @Nullable private Map<BlockPos, Integer> before;
    private List<UnitPort> ports = List.of();
    /** What it makes or made last, lightest last. For the client, which shows it on the trays. */
    private final List<FluidStack> made = new ArrayList<>();

    public TowerBlockEntity(BlockPos p, BlockState s) { super(p, s); }

    public int size() { return Math.max(3, TowerBlock.size(getBlockState())); }
    public int rings() { return rings; }
    public int trays() { return trays.cardinality(); }
    public boolean tray(int y) { return trays.get(y); }
    public int windows() { return windows; }
    public boolean complete() { return rings > 0 && gap == null; }
    public List<FluidStack> made() { return made; }
    @Override public int height() { return rings + 1 + (head ? 1 : 0); }

    // ---- where it is

    @Override boolean has(BlockPos p) { return over(p) && p.getY() - worldPosition.getY() < height(); }
    private boolean over(BlockPos p) { int x = p.getX() - worldPosition.getX(), z = p.getZ() - worldPosition.getZ(); return x >= 0 && z >= 0 && x < size() && z < size() && p.getY() >= worldPosition.getY(); }
    @Override AABB box() { return AABB.encapsulatingFullBlocks(worldPosition, worldPosition.offset(size() - 1, Math.max(1, height()) - 1, size() - 1)); }
    @Override protected AABB createRenderBoundingBox() { return box().inflate(4, 24, 4); }

    /** The tower a block is part of, or would be. */
    @Nullable
    static TowerBlockEntity around(Level level, BlockPos p) {
        if (UnitIndex.of(level).get(p) instanceof TowerBlockEntity t) return t;
        for (UnitBlockEntity u : UnitIndex.of(level).all) if (u instanceof TowerBlockEntity t && !t.isRemoved() && t.over(p) && p.getY() <= t.worldPosition.getY() + t.rings + 2) return t;
        return null;
    }

    private BlockPos at(int x, int y, int z) { return worldPosition.offset(x, y, z); }

    // ---- the foundation

    /** Looks for the largest square of loose base blocks around this one. A foundation that has no wall yet grows with it. */
    static void found(ServerLevel level, BlockPos p) {
        if (!level.getBlockState(p).is(Units.BASE.get()) || TowerBlock.size(level.getBlockState(p)) > 0) return;
        for (int n = 5; n >= 3; n--) for (int dx = 0; dx < n; dx++) for (int dz = 0; dz < n; dz++) {
            BlockPos o = p.offset(-dx, 0, -dz);
            boolean all = true;
            for (int x = 0; x < n && all; x++) for (int z = 0; z < n && all; z++) all = free(level, o.offset(x, 0, z));
            if (!all) continue;
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) if (UnitIndex.of(level).get(o.offset(x, 0, z)) instanceof TowerBlockEntity t) t.undo();
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) if (x + z > 0) level.setBlock(o.offset(x, 0, z), Units.BASE.get().cut(Units.BASE.get().defaultBlockState(), n, x, z), Block.UPDATE_ALL);
            level.setBlock(o, Units.of(UnitKind.COLUMN).block().get().defaultBlockState().setValue(Round.SIZE, Round.Size.of(n)), Block.UPDATE_ALL);
            level.playSound(null, p, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1.5F, 0.6F);
            return;
        }
    }
    private static boolean free(Level level, BlockPos p) {
        if (!level.isLoaded(p)) return false;
        BlockState s = level.getBlockState(p);
        if (s.is(Units.BASE.get()) && TowerBlock.size(s) == 0) return true;
        return (s.is(Units.BASE.get()) || s.getBlock() instanceof TowerBlock.Core) && UnitIndex.of(level).get(p) instanceof TowerBlockEntity t && t.rings == 0;
    }

    private boolean busy;
    /** Back to loose blocks. What is in it is lost, as with any tank that is broken. */
    private void undo() {
        if (busy) return;
        busy = true;
        loosen(1, rings + 2); // no further: another tower may stand above
        for (int x = 0; x < size(); x++) for (int z = 0; z < size(); z++) if (x + z > 0 && level.getBlockState(at(x, 0, z)).is(Units.BASE.get())) level.setBlock(at(x, 0, z), Units.BASE.get().defaultBlockState(), Block.UPDATE_ALL);
        UnitIndex.of(level).drop(this);
        if (level.getBlockState(worldPosition).getBlock() instanceof TowerBlock.Core) level.setBlock(worldPosition, Units.BASE.get().defaultBlockState(), Block.UPDATE_ALL);
    }
    private void loosen(int from, int to) {
        for (int y = from; y <= to; y++) { // one head went over all of it, so only one comes down
            BlockPos p = at(size() / 2, y, size() / 2);
            if (level.getBlockState(p).is(Units.HEAD.get()) && TowerBlock.Head.middle(level.getBlockState(p))) level.destroyBlock(p, true);
            for (int x = 0; x < size(); x++) for (int z = 0; z < size(); z++) if (level.getBlockState(at(x, y, z)).is(Units.HEAD.get())) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int y = from; y <= to; y++) for (int x = 0; x < size(); x++) for (int z = 0; z < size(); z++) {
            BlockPos p = at(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof TowerBlock b && TowerBlock.size(s) > 0) put(p, s, b.cut(s, 0, 0, 0));
        }
    }
    /** A block changes its looks; nobody around has to know. */
    private void put(BlockPos p, BlockState was, BlockState now) {
        if (was == now) return;
        if (was.hasBlockEntity() && !now.hasBlockEntity()) level.removeBlockEntity(p);
        level.setBlock(p, now, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (was.hasBlockEntity() != now.hasBlockEntity()) level.invalidateCapabilities(p);
    }

    @Override void placed() { look = true; UnitIndex.of(level).put(this); }
    /** The corner itself was broken. */
    @Override void fallApart() { if (!busy && !level.isClientSide) undo(); }
    @Override void giveBack(Player player) {}

    // ---- looking at what was built

    private boolean fresh = true;
    /** Just read from the save: the one time to look for ways in that nothing hangs on. */
    private boolean loaded;
    void scan() {
        look = false;
        int n = size();
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) if (x + z > 0) {
            BlockState s = level.getBlockState(at(x, 0, z));
            if (!s.is(Units.BASE.get()) || TowerBlock.size(s) != n) { undo(); return; }
        }
        List<int[]> ring = Round.ring(n);
        int had = rings, hadTrays = trays.cardinality(), up = 1;
        BitSet stood = (BitSet) walks.clone();
        walks.clear();
        boolean hadHead = head, hadOpen = open;
        trays.clear();
        List<UnitPort> ways = new ArrayList<>();
        List<Tap> found = new ArrayList<>();
        gap = null;
        open = loose = false;
        door = null;
        mixed = false;
        UnitKind is = null;
        windows = 0;
        for (; up <= HIGH; up++) {
            BlockPos hole = null;
            int walls = 0;
            for (int[] c : ring) {
                BlockPos p = at(c[0], up, c[1]);
                if (level.getBlockState(p).getBlock() instanceof TowerBlock.Shell) walls++; else if (hole == null) hole = p;
            }
            if (walls == 0) break;
            boolean whole = hole == null, tray = whole;
            if (!whole && gap == null) gap = hole;
            for (int x = 1; x < n - 1 && tray; x++) for (int z = 1; z < n - 1 && tray; z++) tray = level.getBlockState(at(x, up, z)).getBlock() instanceof TowerBlock.Tray b && level.getBlockState(at(1, up, 1)).is(b);
            if (tray) {
                trays.set(up);
                UnitKind k = ((TowerBlock.Tray) level.getBlockState(at(1, up, 1)).getBlock()).makes;
                if (is == null) is = k; else mixed |= is != k;
            }
            boolean fresh = false, deck = whole && deck(ring, up);
            boolean[] bay = deck ? bays(ring, up) : null;
            if (deck) walks.set(up);
            for (int i = 0; i < ring.size(); i++) {
                int[] c = ring.get(i);
                int walk = !deck ? 0 : bay[i] ? 3 : bay[(i + 1) % bay.length] || bay[(i + bay.length - 1) % bay.length] ? 2 : 1;
                BlockPos p = at(c[0], up, c[1]);
                BlockState s = level.getBlockState(p);
                if (!(s.getBlock() instanceof TowerBlock.Shell b)) continue;
                fresh |= whole && TowerBlock.size(s) == 0;
                BlockState t = b.cut(s, whole ? n : 0, c[0], c[1]);
                if (before != null && whole) t = renew(p, t, Round.out(n, c[0], c[1]));
                if (whole) { t = t.setValue(TowerBlock.Shell.TRAY, tray); if (t.hasProperty(TowerBlock.Shell.BAND)) { t = t.setValue(TowerBlock.Shell.BAND, walk == 0 ? TowerBlock.Shell.Band.at(up) : TowerBlock.Shell.Band.values()[2 + walk]); } if (t.hasProperty(TowerBlock.Outlet.WALK)) t = t.setValue(TowerBlock.Outlet.WALK, TowerBlock.Outlet.Walk.values()[walk]); }
                if (whole && t.hasProperty(TowerBlock.Hatch.DOOR)) {
                    t = t.setValue(TowerBlock.Hatch.LINK, TowerBlock.Hatch.Link.of(level.getBlockState(p.above()).is(Units.HATCH.get()), level.getBlockState(p.below()).is(Units.HATCH.get())));
                    if (t.getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN && door == null) door = p;
                    open |= t.getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN;
                    loose |= t.getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.SHUT;
                }
                put(p, s, t);
                TowerBlock.Shell.Look l = TowerBlock.Shell.look(t);
                Direction away = whole && TowerBlock.size(s) == 0 && l == TowerBlock.Shell.Look.WALL ? Round.out(n, c[0], c[1]) : null;
                if (away != null && t.hasProperty(TowerBlock.Shell.LOOK) && TowerBlock.Shell.meets(level, p.relative(away), away.getOpposite())) { // the pump or pipe was there before the wall
                    TowerBlock.Shell.look(level, p, t, TowerBlock.Shell.Look.PORT);
                    l = TowerBlock.Shell.Look.PORT;
                }
                if (loaded && l == TowerBlock.Shell.Look.PORT && t.hasProperty(TowerBlock.Shell.LOOK)) { // a way in that nothing hangs on, left by an older version: wall again
                    BlockPos q = p.relative(whole ? Round.out(n, c[0], c[1]) : TowerBlock.Shell.out(t));
                    if (level.isLoaded(q) && level.getBlockState(q).isAir()) { TowerBlock.Shell.look(level, p, t, TowerBlock.Shell.Look.WALL); l = TowerBlock.Shell.Look.WALL; }
                }
                if (l == TowerBlock.Shell.Look.WINDOW) windows++;
                if (l == TowerBlock.Shell.Look.PORT) ways.add(new UnitPort(UnitPort.Role.FEED, c[0], up, c[1], face(Round.out(n, c[0], c[1])), 0));
                if (whole && t.getBlock() instanceof TowerBlock.Outlet) found.add(new Tap(p, up, trays.get(0, up + 1).cardinality(), Round.out(n, c[0], c[1])));
            }
            for (int x = 1; x < n - 1; x++) for (int z = 1; z < n - 1; z++) {
                BlockState s = level.getBlockState(at(x, up, z));
                if (s.getBlock() instanceof TowerBlock.Tray b) put(at(x, up, z), s, b.cut(s, tray ? n : 0, x, z));
            }
            if (fresh && level instanceof ServerLevel l) closed(l, up);
        }
        rings = up - 1;
        for (int y = stood.nextSetBit(0); y > 0; y = stood.nextSetBit(y + 1)) if (!walks.get(y)) {
            int up1 = walks.nextSetBit(y), down = walks.previousSetBit(y), to = up1 > 0 && (down < 0 || up1 - y <= y - down) ? up1 : down;
            if (to > 0 && Math.abs(to - y) <= 4) move(y, to);
        }
        head = rings > 0;
        for (int x = 0; x < n && head; x++) for (int z = 0; z < n && head; z++) head = level.getBlockState(at(x, up, z)).is(Units.HEAD.get());
        if (head) {
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) { BlockState s = level.getBlockState(at(x, up, z)); put(at(x, up, z), s, Units.HEAD.get().cut(s, n, x, z)); }
            BlockPos mid = at(n / 2, up, n / 2);
            if (before != null) dome = before.getOrDefault(mid, 0) > 0 && !level.getBlockState(mid.above()).isAir();
            BlockState m = level.getBlockState(mid);
            if (m.getValue(TowerBlock.Head.TAP) != dome) { put(mid, m, m.setValue(TowerBlock.Head.TAP, dome)); level.invalidateCapabilities(mid); }
            if (dome) found.add(new Tap(mid, up, trays.cardinality() + 1, Direction.UP));
        }
        if (is != null && is != kind) { become(is); return; }
        before = null;
        found.sort(Comparator.comparingInt(Tap::ring));
        boolean others = !found.equals(taps);
        taps = List.copyOf(found);
        inlets = List.copyOf(ways);
        fits = null;
        if (others) made.clear();
        loosen(up + (head ? 1 : 0), Math.max(had, up) + 2);
        roles();
        lamps();
        UnitIndex.of(level).put(this);
        if (fresh || others) for (UnitPort p : ports) level.invalidateCapabilities(at(p)); // a pipe may still hold on to what stood here before this chunk was loaded again
        fresh = loaded = false;
        if (open != hadOpen) leak();
        tell();
        setChanged();
        sendData();
        if (head && !hadHead || trays.cardinality() > hadTrays) level.playSound(null, at(n / 2, up, n / 2), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1.5F, 0.7F);
    }

    @Override
    @Nullable
    Lip lip() {
        if (door == null || level == null) return null;
        BlockState s = level.getBlockState(door);
        Direction out = TowerBlock.Shell.out(s);
        if (out == null) return null;
        boolean ns = out.getAxis() == Direction.Axis.Z;
        double m = size() / 2.0, wall = Round.flat(size()), along = size() == 4 ? m + (s.getValue(ns ? Round.X : Round.Z) < 2 ? -0.375 : 0.375) : m; // a door in a 4 wide tower is not in the middle of its block
        return new Lip(door, out, new net.minecraft.world.phys.Vec3(worldPosition.getX() + (ns ? along : m + out.getStepX() * wall), door.getY(), worldPosition.getZ() + (ns ? m + out.getStepZ() * wall : along)));
    }

    /** With other things inside it is another machine: the corner is exchanged, what it was filled with is gone. */
    private void become(UnitKind k) {
        CompoundTag t = saveCustomOnly(level.registryAccess());
        for (String s : new String[]{"Tanks", "Trip", "Made", "Chosen"}) t.remove(s);
        busy = true;
        UnitIndex.of(level).drop(this);
        level.setBlock(worldPosition, Units.of(k).block().get().defaultBlockState().setValue(Round.SIZE, Round.Size.of(size())), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(worldPosition) instanceof TowerBlockEntity now)) return;
        now.loadCustomOnly(t, level.registryAccess());
        now.scan();
    }

    /** A ring snaps shut. */
    private void closed(ServerLevel l, int y) {
        double r = size() / 2.0, x = worldPosition.getX() + r, z = worldPosition.getZ() + r;
        l.playSound(null, x, worldPosition.getY() + y, z, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.2F, 0.6F);
        for (int i = 0; i < 24; i++) { double a = Math.PI * i / 12; l.sendParticles(ParticleTypes.CRIT, x + Math.cos(a) * r, worldPosition.getY() + y + 0.5, z + Math.sin(a) * r, 1, 0, 0, 0, 0.1); }
    }

    // ---- building it

    /** @return whether this belongs on a tower; then it was placed, or a line says why not */
    boolean build(Block b, ItemStack stack, Player player, BlockPos clicked) {
        boolean shell = b instanceof TowerBlock.Shell, hatch = b instanceof TowerBlock.Hatch, tap = b instanceof TowerBlock.Outlet;
        if (!shell && !(b instanceof TowerBlock.Tray) && !(b instanceof TowerBlock.Head)) return false;
        if (level.isClientSide) return true;
        int y = clicked.getY() - worldPosition.getY();
        BlockState at = level.getBlockState(clicked);
        MutableComponent no = tap ? outlet(clicked, at, stack, player) : hatch ? hatch(clicked, at, stack, player) : shell ? ring(y, stack, player) : b instanceof TowerBlock.Tray inner ? tray(inner, y, at, stack, player) : head(y, stack, player);
        if (no != null) player.displayClientMessage(no.withStyle(ChatFormatting.YELLOW), true);
        else scan();
        return true;
    }

    /** The ring that is next, or what is missing of it. Only near the top: a tower is built from inside or from a scaffold, not from the ground. */
    @Nullable
    private MutableComponent ring(int y, ItemStack stack, Player player) {
        int to = gap != null ? gap.getY() - worldPosition.getY() : rings + 1;
        if (head && gap == null) return say("has_head");
        if (to > HIGH) return say("too_high", HIGH);
        if (to - y > 5) return say("climb");
        int placed = 0, left = 0;
        for (int[] c : Round.ring(size())) {
            BlockPos p = at(c[0], to, c[1]);
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof TowerBlock.Shell) continue;
            if (!s.canBeReplaced() || !level.isInWorldBounds(p) || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(p), e -> net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(Round.wall(size(), c[0], c[1], false, 0).move(p.getX(), p.getY(), p.getZ()), net.minecraft.world.phys.shapes.Shapes.create(e.getBoundingBox()), net.minecraft.world.phys.shapes.BooleanOp.AND)).isEmpty()) return say("in_the_way", p.toShortString());
            if (stack.isEmpty()) { left++; continue; }
            level.setBlock(p, Units.SHELL.get().defaultBlockState(), Block.UPDATE_ALL);
            stack.consume(1, player);
            placed++;
        }
        if (placed > 0) sound(at(0, to, 0));
        if (left > 0) player.displayClientMessage(say("left", left).withStyle(ChatFormatting.YELLOW), true);
        return null;
    }

    /** At the height of the wall that was clicked; clicked on another tray, three blocks above it. */
    @Nullable
    private MutableComponent tray(TowerBlock.Tray what, int y, BlockState clicked, ItemStack stack, Player player) {
        int n = size(), to = clicked.getBlock() instanceof TowerBlock.Tray ? y + 3 : y;
        if (to < 1) to = 2;
        if (to > rings) return say("no_wall");
        if (gap != null && gap.getY() - worldPosition.getY() == to) return say("ring_first");
        for (int i = to - GAP + 1; i < to + GAP; i++) if (trays.get(i)) return say(i == to ? "has_tray" : "too_close");
        int cost = (n - 2) * (n - 2), have = 0;
        List<BlockPos> put = new ArrayList<>();
        for (int x = 1; x < n - 1; x++) for (int z = 1; z < n - 1; z++) {
            BlockState s = level.getBlockState(at(x, to, z));
            if (s.is(what)) { have++; continue; }
            if (!s.canBeReplaced()) return say("in_the_way", at(x, to, z).toShortString());
            put.add(at(x, to, z));
        }
        if (stack.getCount() < cost - have && !player.isCreative()) return say("more_trays", cost - have);
        for (BlockPos p : put) level.setBlock(p, what.defaultBlockState(), Block.UPDATE_ALL);
        // Whoever stands there is lifted onto it.
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(at(0, to, 0)).expandTowards(n - 1, 0, n - 1))) if (e.getY() < worldPosition.getY() + to + 0.2 && e.getY() > worldPosition.getY() + to - 1) e.teleportTo(e.getX(), worldPosition.getY() + to + 0.2, e.getZ());
        stack.consume(cost - have, player);
        sound(at(n / 2, to, n / 2));
        return null;
    }

    @Nullable
    private MutableComponent head(int y, ItemStack stack, Player player) {
        int n = size(), to = rings + 1;
        if (head) return say("has_head");
        if (rings == 0 || gap != null) return say("ring_first");
        if (to - y > 5) return say("climb");
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) if (!level.getBlockState(at(x, to, z)).canBeReplaced()) return say("in_the_way", at(x, to, z).toShortString());
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) level.setBlock(at(x, to, z), Units.HEAD.get().cut(Units.HEAD.get().defaultBlockState(), n, x, z), Block.UPDATE_ALL);
        stack.consume(1, player);
        return null;
    }

    /** Takes the place of the piece of wall that was clicked. */
    @Nullable
    private MutableComponent hatch(BlockPos p, BlockState s, ItemStack stack, Player player) {
        if (!s.is(Units.SHELL.get()) || TowerBlock.size(s) == 0 || !Round.door(size(), s.getValue(Round.X), s.getValue(Round.Z))) return say("hatch_where");
        if (TowerBlock.Shell.look(s) == TowerBlock.Shell.Look.PORT) level.removeBlockEntity(p);
        TowerBlock.Hatch.Door as = TowerBlock.Hatch.Door.SHUT; // it joins the door above or below it, open or bolted as that is
        for (BlockPos q : new BlockPos[]{p.above(), p.below()}) if (level.getBlockState(q).is(Units.HATCH.get())) as = level.getBlockState(q).getValue(TowerBlock.Hatch.DOOR);
        level.setBlock(p, Units.HATCH.get().defaultBlockState().setValue(TowerBlock.Hatch.DOOR, as), Block.UPDATE_ALL);
        stack.consume(1, player);
        if (!player.isCreative()) player.getInventory().placeItemBackInInventory(Units.SHELL.toStack());
        sound(p);
        return null;
    }
    private void sound(BlockPos p) { level.playSound(null, p, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.9F); }

    // ---- what a player does to it that no block of its own is asked about

    @net.neoforged.fml.common.EventBusSubscriber(modid = dev.trey.tfmgpetro.TfmgPetro.MODID)
    static final class Hands {
        /** Sneak and click with an output: the game would not ask the block, and a loose output is of no use anyway. */
        @net.neoforged.bus.api.SubscribeEvent
        static void sneak(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
            Player who = e.getEntity();
            if (!who.isShiftKeyDown() || !who.mayBuild() || !e.getItemStack().is(Units.OUTLET.get().asItem())) return;
            if (!(e.getLevel().getBlockState(e.getPos()).getBlock() instanceof TowerBlock || e.getLevel().getBlockState(e.getPos()).getBlock() instanceof TowerBlock.Core)) return;
            TowerBlockEntity t = around(e.getLevel(), e.getPos());
            if (t == null) return;
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(e.getLevel().isClientSide));
            if (!e.getLevel().isClientSide) who.displayClientMessage(t.choose(), true);
        }
        /** A pipe or pump put against the foundation, or a foundation put against a pipe. */
        @net.neoforged.bus.api.SubscribeEvent
        static void placed(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e) {
            if (!(e.getEntity() instanceof Player who) || !(e.getLevel() instanceof ServerLevel l)) return;
            BlockPos p = e.getPos();
            BlockState s = l.getBlockState(p);
            if (TowerBlock.Shell.pipe(s.getBlock())) {
                for (Direction d : Direction.Plane.HORIZONTAL) if (l.isLoaded(p.relative(d)) && l.getBlockState(p.relative(d)).getBlock() instanceof TowerBlock.Base | l.getBlockState(p.relative(d)).getBlock() instanceof TowerBlock.Core && around(l, p.relative(d)) != null) { TowerBlock.Base.higher(l, p, who); return; }
            } else if (s.is(Units.BASE.get()) || s.getBlock() instanceof TowerBlock.Core) TowerBlock.Base.against(l, p, who);
        }
    }

    // ---- flanges

    private static UnitPort.Face face(Direction d) { return switch (d) { case WEST -> UnitPort.Face.LEFT; case EAST -> UnitPort.Face.RIGHT; case NORTH -> UnitPort.Face.FRONT; case SOUTH -> UnitPort.Face.BEHIND; default -> UnitPort.Face.TOP; }; }
    @Override public Direction side(UnitPort.Face f) { return switch (f) { case LEFT -> Direction.WEST; case RIGHT -> Direction.EAST; case FRONT -> Direction.NORTH; case BEHIND -> Direction.SOUTH; case TOP -> Direction.UP; }; }
    @Override public BlockPos at(UnitPort p) { return at(p.r(), p.u(), p.b()); }
    @Override public List<UnitPort> ports() { return ports; }
    /** The ways in. */
    private List<UnitPort> inlets = List.of();

    /** Around which ring there is a walkway: one in every twelve, the middle of a section if it is free, and wherever somebody wants one. */
    private boolean deck(List<int[]> ring, int y) {
        if (decks.get(y)) return true;
        if (bare.get(y)) return false;
        int s = (y - 2) / 12, over = -1, first = -1;
        for (int off : ALONG) {
            int at = s * 12 + 8 + off;
            if (at > HIGH || !clear(ring, at)) continue;
            // Nothing to come out of the wall at the knees or the chest of whoever walks there: then it moves a ring up or down.
            if (plain(ring, at + 1)) {
                if (plain(ring, at) && !pumps(ring, at + 2)) return at == y;
                if (over < 0) over = at; // one steps over what comes out here
            }
            if (first < 0) first = at;
        }
        return (over < 0 ? first : over) == y; // outputs everywhere: it stays all the same
    }
    private static final int[] ALONG = {0, 1, -1, 2, -2, 3, -3, -4, -5, -6};
    /** No output and no way in on this ring. */
    private boolean plain(List<int[]> ring, int y) {
        for (int[] c : ring) {
            BlockState s = level.getBlockState(at(c[0], y, c[1]));
            if (s.is(Units.OUTLET.get()) || TowerBlock.Shell.look(s) == TowerBlock.Shell.Look.PORT) return false;
        }
        return true;
    }
    private boolean pumps(List<int[]> ring, int y) {
        for (int[] c : ring) {
            Direction out = Round.out(size(), c[0], c[1]);
            if (out != null && pump(at(c[0], y, c[1]).relative(out))) return true;
        }
        return false;
    }
    private boolean pump(BlockPos q) { return level.isLoaded(q) && com.simibubi.create.content.fluids.pump.PumpBlock.isPump(level.getBlockState(q)); }
    /** Which way the walkway has to go out round a pipe or a pump that stands where one walks. */
    private boolean[] bays(List<int[]> ring, int y) {
        boolean[] bay = new boolean[ring.size()];
        for (int i = 0; i < bay.length; i++) {
            int[] c = ring.get(i);
            Direction out = Round.out(size(), c[0], c[1]);
            if (out == null || Round.ladder(size(), c[0], c[1])) continue;
            BlockPos q = at(c[0], y, c[1]).relative(out);
            bay[i] = inWay(q) || inWay(q.above()) || pump(q.above(2));
        }
        return bay;
    }
    private boolean inWay(BlockPos q) {
        if (!level.isLoaded(q)) return false;
        BlockState s = level.getBlockState(q);
        return !s.canBeReplaced() && !s.getCollisionShape(level, q).isEmpty();
    }
    /** Whoever stands on a walkway that moves goes with it. */
    private void move(int from, int to) {
        double m = size() / 2.0, x = worldPosition.getX() + m, z = worldPosition.getZ() + m, floor = worldPosition.getY() + from + 5.5 / 16;
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(x - m - 1, floor - 0.3, z - m - 1, x + m + 1, floor + 0.7, z + m + 1))) if (Math.hypot(e.getX() - x, e.getZ() - z) > m - 0.2 && e.onGround()) e.teleportTo(e.getX(), e.getY() + to - from, e.getZ());
    }
    boolean walkway(int y) { return y >= 1 && y <= rings && deck(Round.ring(size()), y); }
    /** A walkway has a place at this ring: there is no door in it. */
    private boolean clear(List<int[]> ring, int y) {
        if (y < 3 || bare.get(y)) return false;
        for (int[] c : ring) {
            BlockState s = level.getBlockState(at(c[0], y, c[1]));
            if (!(s.getBlock() instanceof TowerBlock.Shell) || s.getBlock() instanceof TowerBlock.Hatch) return false;
        }
        return true;
    }
    /** Clicked with a catwalk: puts one around this ring, or takes it off. */
    MutableComponent deck(int y) {
        List<int[]> ring = Round.ring(size());
        if (y < 1 || y > rings) return say("no_wall");
        // the walkway that is here or a ring away, or else the middle of a section, clear of its seams
        int mid = Math.min(rings, (y - 1) / 3 * 3 + 2);
        y = deck(ring, y) ? y : y > 1 && deck(ring, y - 1) ? y - 1 : y < rings && deck(ring, y + 1) ? y + 1 : mid;
        boolean on = deck(ring, y);
        if (!on && !clear(ring, y)) return say("deck_blocked").withStyle(ChatFormatting.YELLOW);
        decks.set(y, !on);
        bare.set(y, on);
        look = true;
        return say(on ? "deck_off" : "deck_on").withStyle(ChatFormatting.GREEN);
    }

    /** What becomes of the flanges of a tower from before: one output for each product something is joined to, a way in for the rest that is in use. */
    private BlockState renew(BlockPos p, BlockState t, @Nullable Direction out) {
        if (TowerBlock.Shell.look(t) != TowerBlock.Shell.Look.PORT || out == null) return t;
        int gave = before.getOrDefault(p, 0);
        if (level.getBlockState(p.relative(out)).isAir()) return t.setValue(TowerBlock.Shell.LOOK, TowerBlock.Shell.Look.WALL);
        if (gave <= 0) return t;
        for (var e : before.entrySet()) if (e.getValue() == gave && e.getKey().getY() < p.getY() && level.getBlockState(e.getKey()).is(Units.OUTLET.get())) return t.setValue(TowerBlock.Shell.LOOK, TowerBlock.Shell.Look.WALL);
        BlockState o = Units.OUTLET.get().defaultBlockState();
        return Units.OUTLET.get().cut(o, size(), t.getValue(Round.X), t.getValue(Round.Z));
    }
    /** The same for a tower that kept no list: heaviest below all trays, lightest above them, as it was then. */
    private int gave(int y, int rings, int n) {
        if (y == rings && rings > 1 && (kind == UnitKind.COLUMN || kind == UnitKind.QUENCH)) return -1;
        int rank = y > rings ? n : 1 + share(y, n);
        return kind == UnitKind.COLUMN ? rank : n + 1 - rank;
    }
    /** Which of so many products there is at a height: the heaviest below all trays, the lightest above them. */
    private int share(int y, int of) {
        int all = Math.max(1, trays.cardinality()), steps = Math.max(0, all < of - 1 ? of - 2 : of - 1);
        return (trays.get(0, y + 1).cardinality() * steps * 2 + all) / (2 * all);
    }

    // ---- outputs

    /** The outputs, lowest first. */
    public List<Tap> taps() { return taps; }
    @Nullable BlockPos dome() { return dome ? at(size() / 2, rings + 1, size() / 2) : null; }
    void dome(boolean on) { dome = on; look = true; setChanged(); }

    /** Put on a piece of wall, or on the head. */
    @Nullable
    private MutableComponent outlet(BlockPos p, BlockState s, ItemStack stack, Player player) {
        if (s.is(Units.HEAD.get())) {
            if (dome) return say("has_output");
            dome = true;
        } else {
            if (s.is(Units.OUTLET.get())) return say("has_output");
            if (!s.is(Units.SHELL.get()) || TowerBlock.size(s) == 0 || TowerBlock.Shell.out(s) == null || Round.ladder(size(), s.getValue(Round.X), s.getValue(Round.Z))) return say("output_where");
            if (TowerBlock.Shell.look(s) == TowerBlock.Shell.Look.PORT) level.removeBlockEntity(p);
            level.setBlock(p, Units.OUTLET.get().defaultBlockState(), Block.UPDATE_ALL);
            level.invalidateCapabilities(p);
            if (!player.isCreative()) player.getInventory().placeItemBackInInventory(Units.SHELL.toStack());
        }
        stack.consume(1, player);
        sound(p);
        return null;
    }

    /** What it would make of a feed with the outputs it has, and what is wrong if nothing. */
    private record Fit(@Nullable Job job, @Nullable Component wrong, List<Integer> bad) {}
    @Nullable private Fit fits;
    private FluidStack fitsFor = FluidStack.EMPTY;
    /** Tests and pictures: it puts on the outputs a feed wants by itself. */
    boolean suits;
    /** It is being packed for players. Whatever changes a block or asks to be sent now makes the whole chunk fall silent for good. */
    private boolean packing;
    boolean settled() { return fits != null; }
    private Fit fit() {
        if (packing) return fits != null && FluidStack.isSameFluidSameComponents(fitsFor, feed.getFluid()) ? fits : fit(feed.getFluid());
        if (suits && (fits == null || !FluidStack.isSameFluidSameComponents(fitsFor, feed.getFluid()))) {
            int k = Job.all(level, kind).stream().filter(j -> j.feed().test(feed.getFluid()) && j.blocks() <= tall()).mapToInt(j -> j.out().size()).max().orElse(0);
            if (k == 0) k = kind != UnitKind.COLUMN || Job.all(level, kind).stream().anyMatch(j -> j.feed().test(feed.getFluid()) && !j.cold()) ? Math.min(3, trays.cardinality() + 1) : Job.all(level, kind).stream().filter(j -> j.feed().test(feed.getFluid())).mapToInt(j -> j.out().size()).max().orElse(2);
            if (k != taps.size() || fit(feed.getFluid()).wrong != null) flanges(k);
        }
        if (fits == null || !FluidStack.isSameFluidSameComponents(fitsFor, feed.getFluid())) { fitsFor = feed.getFluid().copy(); fits = fit(feed.getFluid()); lamps(); if (fits.job != null) named(fits.job); sendData(); }
        return fits;
    }
    private Fit fit(FluidStack f) {
        int k = taps.size();
        List<Job> all = Job.all(level, kind).stream().filter(j -> j.feed().test(f)).toList();
        if (all.isEmpty()) return new Fit(null, null, List.of());
        Component name = f.getHoverName();
        int most = all.stream().mapToInt(j -> j.out().size()).max().orElse(0);
        Job j = all.stream().filter(x -> x.out().size() == k).findFirst().orElse(null);
        // A warm feed can be cut more roughly: what lies between two outputs leaves with one of them.
        Job rough = kind != UnitKind.COLUMN ? null : all.stream().filter(x -> !x.cold() && x.out().size() > k).max(Comparator.comparingInt(x -> x.out().size())).orElse(null);
        // Two outputs on crude stabilize it only with all the trays between them. Closer together they split it roughly, as they always did.
        if (j != null && j.ease() > 1 && rough != null && taps.get(1).floor - taps.get(0).floor < j.blocks() / 3) j = null;
        if (j == null && k >= 2 && rough != null) j = rough.fewer(k);
        else if (j != null && j.blocks() > tall()) { Job r = k >= 2 && rough != null ? rough.fewer(k) : null; if (r == null) return new Fit(null, say("few_trays", name, (j.blocks() + 2) / 3, trays.cardinality()), List.of()); j = r; }
        if (j == null) {
            String may = rough != null || all.stream().anyMatch(x -> !x.cold() && x.out().size() > 2) && kind == UnitKind.COLUMN ? "2 to " + most : all.stream().map(x -> x.out().size()).distinct().sorted().map(String::valueOf).collect(java.util.stream.Collectors.joining(" or "));
            return new Fit(null, say("outputs", name, may, k), List.of());
        }
        boolean whole = kind == UnitKind.COLUMN && all.contains(j);
        int needs = whole ? Math.max(1, j.blocks() / 3 / Math.max(1, k - 1)) : 1;
        for (int i = 1; i < k; i++) if (taps.get(i).floor - taps.get(i - 1).floor < needs) return new Fit(null, say("too_near", out(j, i).getHoverName(), out(j, i - 1).getHoverName(), needs), List.of(i - 1, i));
        return new Fit(j, null, List.of());
    }
    /** What the output that is number i from below gives. The towers for gas count what they are for first, and that leaves at the top. */
    private FluidStack out(Job j, int i) { return j.out().get(nth(i, j.out().size())); }
    private int nth(int i, int of) { return kind == UnitKind.COLUMN ? i : of - 1 - i; }

    // ---- what it is meant for, chosen with an output in the hand before anything is in it

    /** The first feed of the chosen recipe and how many outputs it has; empty for crude oil. */
    private String plan = "";
    private int planOuts;

    private static String id(Job j) { return j.like().isEmpty() ? "" : net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(j.like().getFirst().getFluid()).toString(); }
    /** What can be chosen: every split once. Those the finished tower is too short for are left out. */
    private List<Job> choices() {
        List<Job> l = new ArrayList<>();
        for (Job j : Job.all(level, kind)) if (!j.like().isEmpty() && l.stream().noneMatch(x -> id(x).equals(id(j)) && x.out().size() == j.out().size())) l.add(j);
        l.sort(Comparator.comparing((Job j) -> !j.feed().test(Job.of("tfmg:crude_oil", 1))));
        if (head) { List<Job> fit = l.stream().filter(j -> j.blocks() <= tall() || kind == UnitKind.COLUMN && !j.cold()).toList(); if (!fit.isEmpty()) return fit; }
        return l;
    }
    /** The recipe everything is laid out for: what was chosen, or what goes with the feed that is in it. */
    @Nullable
    private Job aim() {
        List<Job> all = choices();
        if (all.isEmpty()) return null;
        Job j = all.stream().filter(x -> id(x).equals(plan) && x.out().size() == planOuts).findFirst().orElse(all.getFirst());
        if (feed.isEmpty() || j.feed().test(feed.getFluid())) return j;
        return all.stream().filter(x -> x.feed().test(feed.getFluid())).findFirst().orElse(j);
    }
    /** Sneak and click with an output in the hand: the next thing it could be for. */
    MutableComponent choose() {
        List<Job> all = choices();
        if (!feed.isEmpty()) all = all.stream().filter(j -> j.feed().test(feed.getFluid())).toList();
        Job now = aim();
        if (all.isEmpty() || now == null) return say("no_choice").withStyle(ChatFormatting.YELLOW);
        int at = 0;
        for (int i = 0; i < all.size(); i++) if (id(all.get(i)).equals(id(now)) && all.get(i).out().size() == now.out().size()) at = i;
        Job j = all.get((at + 1) % all.size());
        plan = id(j);
        planOuts = j.out().size();
        made.clear();
        fits = null;
        ran = 0;
        roles();
        look = true;
        tell();
        setChanged();
        sendData();
        return say("chosen_for", j.like().getFirst().getHoverName(), j.out().size(), wantLayers(j)).withStyle(ChatFormatting.GREEN);
    }
    private int wantLayers(@Nullable Job j) { return Math.max(kind.layers(), kind == UnitKind.COLUMN && j != null ? (j.blocks() + 2) / 3 : 0); }

    /** Where the outputs of a split belong: the floor of each product from below (trays under it), and which output already has it. */
    record Layout(Job job, int[] floor, int[] tap) {}
    private int floor(int ring) { return ring > rings ? trays.cardinality() + 1 : trays.get(0, ring + 1).cardinality(); }
    /** Around the outputs that are there, wherever they are; null if they cannot all be part of it. */
    @Nullable
    Layout layout(@Nullable Job j) {
        if (j == null || rings == 0) return null;
        int t = trays.cardinality(), k = j.out().size();
        boolean whole = kind == UnitKind.COLUMN;
        if (whole && j.blocks() > tall()) { // too short for it: a warm feed can still be cut more roughly
            if (j.cold()) return null;
            k = Math.min(k, t + 2);
            j = j.fewer(k);
            whole = false;
        }
        int need = whole ? Math.max(1, j.blocks() / 3 / Math.max(1, k - 1)) : 1, top = t + 1;
        int[] here = new int[top + 1];
        java.util.Arrays.fill(here, -1);
        for (int i = 0; i < taps.size(); i++) {
            int f = floor(taps.get(i).ring);
            if (here[f] >= 0) return null; // two of them on one floor
            here[f] = i;
        }
        int span = need * (k - 1) > t ? top : t;
        double[][] cost = new double[k][top + 1];
        int[][] from = new int[k][top + 1];
        for (int i = 0; i < k; i++) for (int f = 0; f <= top; f++) {
            double best = 1e9;
            if (i == 0) { best = 0; for (int g = 0; g < f; g++) if (here[g] >= 0) best = 1e9; }
            else { // no output may be left out between two products
                int last = f - 1;
                while (last > 0 && here[last] < 0) last--;
                for (int g = f - need; g >= Math.max(0, last); g--) if (cost[i - 1][g] < best) { best = cost[i - 1][g]; from[i][f] = g; }
            }
            cost[i][f] = best + Math.abs(f - (k < 2 ? 0 : (double) i * span / (k - 1))) + (f > span && here[f] < 0 ? 100 : 0);
        }
        int end = -1;
        for (int f = top, above = 0; f >= 0; f--) {
            if (above == 0 && cost[k - 1][f] < 1e8 && (end < 0 || cost[k - 1][f] < cost[k - 1][end])) end = f;
            if (here[f] >= 0) above++;
        }
        if (end < 0) return null;
        int[] floor = new int[k], tap = new int[k];
        for (int i = k - 1, f = end; i >= 0; f = from[i][f], i--) { floor[i] = f; tap[i] = here[f]; }
        return new Layout(j, floor, tap);
    }
    /** The ring of a floor: that of its tray, or the next one where the wall is free. */
    private int ringOf(int floor) {
        if (floor > trays.cardinality()) return rings + 1;
        int y = 1;
        for (int n = 0, t = trays.nextSetBit(0); n < floor; n++, t = trays.nextSetBit(t + 1)) y = t;
        for (int r = y; r <= rings && floor(r) == floor; r++) { int ring = r; if (ports.stream().noneMatch(p -> p.u() == ring && p.role() == UnitPort.Role.FEED)) return r; }
        return y;
    }

    /** How many outputs it last ran with: then they keep their names. */
    private int ran;
    /** Which product each output will have, while some are still missing and nothing has run yet. */
    @Nullable private int[] order;
    private boolean planning() {
        Job j = aim();
        if (j == null || rings == 0 || taps.size() >= j.out().size() || taps.size() == ran && ran > 0 || level == null) return false;
        for (FluidTank x : out) if (!x.isEmpty()) return false; // what is in them stays where it is
        return feed.isEmpty() || fits == null || fits.job == null;
    }
    /** The names before anything has run. */
    private void expect() {
        Job a = aim();
        if (a == null) return;
        FluidStack like = !feed.isEmpty() ? feed.getFluid() : a.like().isEmpty() ? FluidStack.EMPTY : a.like().getFirst();
        Fit f = like.isEmpty() || planOuts > 0 && feed.isEmpty() ? null : fit(like);
        for (FluidStack x : (f == null || f.job == null ? a : f.job).out()) made.add(x.copyWithAmount(1));
        shownKinds = made.size();
    }

    private void named(Job j) { made.clear(); for (FluidStack x : j.out()) made.add(x.copyWithAmount(1)); shownKinds = made.size(); roles(); }

    /** What leaves there: 1 and up a product, 0 a way in, which also gives back the coolant. */
    private int gives(BlockPos p) {
        for (int i = 0; i < taps.size(); i++) if (taps.get(i).at.equals(p)) return 1 + Math.min(OUTS - 1, order != null && i < order.length ? order[i] : nth(i, Math.max(taps.size(), i + 1)));
        return 0;
    }
    private void roles() {
        Layout laid = planning() ? layout(aim()) : null;
        order = null;
        if (laid != null) { // named by where they will be once all are on
            made.clear();
            for (FluidStack x : laid.job.out()) made.add(x.copyWithAmount(1));
            shownKinds = made.size();
            order = new int[taps.size()];
            for (int i = 0; i < laid.tap.length; i++) if (laid.tap[i] >= 0) order[laid.tap[i]] = nth(i, laid.tap.length);
        } else if (made.isEmpty()) expect();
        List<UnitPort> l = new ArrayList<>(inlets);
        for (Tap t : taps) l.add(new UnitPort(UnitPort.Role.OUT, t.at.getX() - worldPosition.getX(), t.ring, t.at.getZ() - worldPosition.getZ(), face(t.out), gives(t.at) - 1));
        ports = List.copyOf(l);
    }
    /** Red where it does not fit. */
    private void lamps() {
        if (level == null || level.isClientSide) return;
        Fit f = fits;
        for (int i = 0; i < taps.size(); i++) {
            BlockState s = level.getBlockState(taps.get(i).at);
            boolean wrong = f != null && f.wrong != null && (f.bad.isEmpty() || f.bad.contains(i));
            if (s.is(Units.OUTLET.get()) && s.getValue(TowerBlock.Outlet.WRONG) != wrong) level.setBlock(taps.get(i).at, s.setValue(TowerBlock.Outlet.WRONG, wrong), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
    private static final FluidTank NONE = new FluidTank(0);
    private FluidTank from(BlockPos p) { int g = gives(p); return g == 0 ? back : out[g - 1]; }

    private Component product(int g) { return g <= made.size() ? made.get(g - 1).getHoverName() : say("product", g); }
    MutableComponent what(BlockPos p) {
        int g = gives(p);
        if (g != 0) return say("gives", product(g)).withStyle(ChatFormatting.GREEN);
        MutableComponent l = Component.empty();
        for (Want w : goesIn()) { if (!l.getSiblings().isEmpty()) l.append(", "); l.append(w.name); }
        return say("way_in", l).withStyle(ChatFormatting.AQUA);
    }
    /** Something that goes in, and whether it is in. */
    record Want(Component name, boolean in) {}
    /** Everything the ways in take, the feed first. */
    List<Want> goesIn() {
        List<Want> l = new ArrayList<>();
        Job j = aim();
        Gear g = Gear.of(kind);
        if (j != null && !j.like().isEmpty()) l.add(new Want(feed.isEmpty() ? j.like().getFirst().getHoverName() : feed.getFluid().getHoverName(), !feed.isEmpty()));
        String helper = g != null ? g.helper() : kind == UnitKind.COLUMN && j != null && j.cold() ? "chilled_coolant" : "minecraft:water";
        if (g != null && g.fills() != null) l.add(new Want(say("filling", buckets(g.fill()), Job.of(g.fills(), 1).getHoverName()), charge.getFluidAmount() >= g.fill()));
        if (helper != null) l.add(new Want(Job.of(helper, 1).getHoverName(), !cool.isEmpty()));
        if (kind == UnitKind.QUENCH) l.add(new Want(Job.of("pyrolysis_fuel_oil", 1).getHoverName(), !charge.isEmpty()));
        return l;
    }
    /** What comes back out of a way in, null if nothing does. */
    @Nullable
    private Component returns() {
        if (kind == UnitKind.QUENCH) return Job.of("warm_water", 1).getHoverName();
        Job j = aim();
        return kind != UnitKind.COLUMN ? null : Job.of(j != null && j.cold() ? "tfmg:cooling_fluid" : "warm_water", 1).getHoverName();
    }
    /** A click on a way in: what may go in, and what is not in yet. */
    MutableComponent intake(BlockPos p) {
        MutableComponent l = what(p), no = Component.empty();
        for (Want w : goesIn()) if (!w.in) { if (!no.getSiblings().isEmpty()) no.append(", "); no.append(w.name); }
        return no.getSiblings().isEmpty() ? l : l.append(". ").append(say("lacks", no).withStyle(ChatFormatting.YELLOW));
    }

    /** Client: a plate at each output. @param gives which product */
    public record Sign(BlockPos at, Direction out, int gives) {}
    public List<Sign> signs = List.of();
    public Component text(Sign s) { return product(s.gives); }

    /** Client: good places for the outputs that are still missing, for whoever holds one: ring, and what would leave there. */
    public List<Map.Entry<Integer, Component>> ghosts() {
        Job j = aim();
        if (j == null) return List.of();
        if (!feed.isEmpty()) { Fit f = fit(feed.getFluid()); if (f.job != null && f.job.out().size() == taps.size() && f.job.out().size() == j.out().size()) return List.of(); }
        Layout l = layout(j);
        List<Map.Entry<Integer, Component>> g = new ArrayList<>();
        if (l != null) for (int i = 0; i < l.floor.length; i++) if (l.tap[i] < 0) g.add(Map.entry(ringOf(l.floor[i]), out(l.job, i).getHoverName()));
        return g;
    }
    /** The ring for output i of k, spread over the trays; the last goes on the head if there are not enough. */
    private int spot(int i, int k) {
        int floors = trays.cardinality() + (k > trays.cardinality() + 1 ? 1 : 0), f = k < 2 ? 0 : (int) Math.round((double) i * floors / (k - 1));
        if (f > trays.cardinality()) return rings + 1;
        int y = 1;
        for (int n = 0, t = trays.nextSetBit(0); n < f; n++, t = trays.nextSetBit(t + 1)) y = t;
        return y;
    }

    /** Its outputs do not fit what is in it: the lamps on the base and the alarm in the control room. Gone by itself when they do. */
    @Override public boolean misfit() {
        if (level == null) return false;
        if (level.isClientSide) return misfit;
        return head && gap == null && !feed.isEmpty() && (taps.isEmpty() || fit().job == null);
    }
    private boolean misfit;

    /** What is not a pipe and holds something: into whatever tank wants it; at an output an empty one is filled. */
    boolean pour(ItemStack stack, Player player, net.minecraft.world.InteractionHand hand, BlockPos p) {
        if (com.simibubi.create.content.fluids.transfer.GenericItemEmptying.canItemBeEmptied(level, stack)) return pour(stack, player, hand, (UnitPort) null);
        if (stack.isEmpty() || stack.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM) == null) return false;
        if (level.isClientSide) return true;
        if (net.neoforged.neoforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, new Flange(this, p))) { setChanged(); sendData(); }
        return true;
    }

    /** An output only gives its product. Every other flange takes whatever the tower can use, and gives back the coolant. */
    record Flange(TowerBlockEntity t, BlockPos p) implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { return t.from(p).getFluid(); }
        @Override public int getTankCapacity(int i) { return ROOM; }
        @Override public boolean isFluidValid(int i, FluidStack f) { return t.gives(p) == 0 && t.tankFor(f, false) != null; }
        @Override public int fill(FluidStack f, FluidAction a) {
            if (!t.isRemoved() && !f.isEmpty() && t.gives(p) == 0 && t.belongs(f, false) == null) t.refuse(f, UnitPort.Role.FEED);
            FluidTank x = t.isRemoved() || t.gives(p) != 0 ? null : t.tankFor(f, false);
            int n = x == null ? 0 : x.fill(f, a);
            if (n > 0 && a.execute()) t.setChanged();
            return n;
        }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.isSameFluidSameComponents(f, t.from(p).getFluid()) ? drain(f.getAmount(), a) : FluidStack.EMPTY; }
        @Override public FluidStack drain(int n, FluidAction a) {
            FluidStack f = t.isRemoved() ? FluidStack.EMPTY : t.from(p).drain(n, a);
            if (!f.isEmpty() && a.execute()) t.setChanged();
            return f;
        }
    }
    @Nullable
    static IFluidHandler flange(Level l, BlockPos p, BlockState s, @Nullable Direction side) {
        boolean top = s.getBlock() instanceof TowerBlock.Head, wall = s.getBlock() instanceof TowerBlock.Outlet && TowerBlock.size(s) > 0 || s.getBlock() instanceof TowerBlock.Shell && TowerBlock.Shell.look(s) == TowerBlock.Shell.Look.PORT;
        if (!wall && !(top && TowerBlock.Head.middle(s) && s.getValue(TowerBlock.Head.TAP)) || side != null && side != (top ? Direction.UP : TowerBlock.Shell.out(s))) return null;
        return UnitIndex.of(l).get(p) instanceof TowerBlockEntity t ? new Flange(t, p.immutable()) : null;
    }

    /** How far up the first flange for a product is, 0 if there is none. */
    @Override int up(int product) {
        for (Tap t : taps) if (gives(t.at) == product + 1) return t.ring;
        return 0;
    }

    // ---- what it can do

    @Override
    public void tick() {
        if (look && !level.isClientSide && !isRemoved()) { scan(); if (isRemoved()) return; }
        super.tick();
        if (level.isClientSide) bubble();
    }
    @Override void doors(List<UnitPort> all) {}
    /** What it does with this feed goes by its outputs. */
    @Override @Nullable Job job() { return feed.isEmpty() ? null : fit().job; }
    @Override @Nullable Component unfit() { return feed.isEmpty() ? null : fit().wrong; }

    @Override int tall() { return kind == UnitKind.COLUMN ? trays.cardinality() * 3 : Integer.MAX_VALUE; }
    /** Pumps for reflux and products: the more trays, the higher they have to lift. */
    @Override public float calculateStressApplied() { return lastStressApplied = kind.walls() && head ? (float) (dev.trey.tfmgpetro.Config.unitTowerStress(trays.cardinality()) * (size() - 1) / 2) : 0; }
    @Override public Direction drive() { return Direction.NORTH; }

    @Override boolean watched() { for (int y = 12; y < rings + 12; y += 12) if (dev.trey.tfmgpetro.Near.anybody(level, at(0, Math.min(y, rings + 1), 0))) return true; return false; }
    @Override net.minecraft.network.chat.MutableComponent waits() {
        if (!kind.walls()) return super.waits();
        BlockPos wrong = null; // a pump on the wall that only draws; fine for the warm water, but none pushes anything in
        for (UnitPort x : inlets) {
            BlockPos q = at(x);
            if (!level.isLoaded(q)) continue;
            Direction out = TowerBlock.Shell.out(level.getBlockState(q));
            if (out == null || !level.isLoaded(q.relative(out))) continue;
            BlockState b = level.getBlockState(q.relative(out));
            if (!com.simibubi.create.content.fluids.pump.PumpBlock.isPump(b)) {
                if (!TowerBlock.Shell.pipe(b.getBlock()) && !BigPipeBlock.is(b)) continue; // nothing on it
                wrong = null; // a line that may well bring something
                break;
            }
            if (b.getValue(com.simibubi.create.content.fluids.pump.PumpBlock.FACING) != out) { wrong = null; break; }
            if (wrong == null) wrong = q.relative(out);
        }
        if (wrong != null) return say("pump_away", wrong.toShortString());
        Job j = aim();
        if (j == null) return super.waits();
        // the one next thing: the outputs, then what is poured in once, water or steam, and the feed
        Layout l = layout(j);
        if (l != null && taps.size() < l.job.out().size()) return nextOutput(l);
        if (l == null && !j.like().isEmpty()) { Component no = fit(j.like().getFirst()).wrong; if (no != null) return no.copy(); }
        Gear g = Gear.of(kind);
        Component need = null;
        if (g != null && g.fills() != null && charge.getFluidAmount() < g.fill()) need = say("filling", buckets(g.fill()), Job.of(g.fills(), 1).getHoverName());
        else {
            List<Want> all = goesIn();
            if (all.size() > 1 && !all.get(g != null && g.fills() != null ? 2 : 1).in && (g == null || g.helper() != null)) need = all.get(g != null && g.fills() != null ? 2 : 1).name;
            else if (!all.isEmpty()) need = all.getFirst().name;
        }
        if (need == null) return super.waits();
        return inlets.isEmpty() ? say("next_way_in", need) : say("next_pump", need);
    }
    private MutableComponent nextOutput(Layout l) {
        int i = 0;
        while (i < l.tap.length - 1 && l.tap[i] >= 0) i++;
        int ring = ringOf(l.floor[i]);
        Component name = out(l.job, i).getHoverName();
        return ring > rings ? say("next_output_head", taps.size() + 1, l.tap.length, name) : say("next_output", taps.size() + 1, l.tap.length, name, ring);
    }

    /** What it still lacks before it can work. */
    @Override
    @Nullable
    Component lacks() {
        if (rings == 0) return say("no_shell");
        if (gap != null) return say("gap", gap.toShortString());
        boolean few = trays.cardinality() < kind.layers();
        if (!head) {
            int want = wantLayers(aim()), n = trays.cardinality(), next = n == 0 ? 2 : trays.length() + 2;
            Component inside = kind == UnitKind.COLUMN ? say("tray_name") : Units.of(kind).item().get().getDescription();
            // with nothing inside yet it could still become any tower
            if (n < want) return rings < next ? say("next_wall", next) : n == 0 && kind == UnitKind.COLUMN && planOuts == 0 ? say("next_first", next) : say("next_layer", inside, next, n + 1, want);
            if (rings < trays.length() - 1) return say("next_wall", trays.length() - 1);
            return say("next_head", n);
        }
        if (open) return say("open");
        if (mixed) return say("mixed");
        if (suits && !feed.isEmpty()) fit();
        if (few) return kind == UnitKind.COLUMN ? say("few", kind.layers(), trays.cardinality()) : say("few_in", kind.layers(), Units.of(kind).item().get().getDescription(), trays.cardinality());
        if (taps.isEmpty()) { Layout l = layout(aim()); return l != null ? nextOutput(l) : say("no_outputs"); }
        return null;
    }

    private float heatNow;
    /** Burners below, like under a boiler: as many as the tower is wide keep it at its full rate, superheated ones push it further. */
    private void feel() {
        float h = 0;
        boolean warm = false;
        for (int x = 0; x < size(); x++) for (int z = 0; z < size(); z++) {
            float f = BoilerHeater.findHeat(level, at(x, -1, z), level.getBlockState(at(x, -1, z)));
            warm |= f >= 0;
            h += Math.max(0, f);
        }
        heatNow = h == 0 && warm ? 0.1F : h / size();
    }
    public static double wide(int n) { return n == 3 ? 0.5 : n == 4 ? 1 : 2; }
    @Override
    double flow(Job j) {
        made.clear();
        for (FluidStack f : j.out()) made.add(f.copyWithAmount(1));
        ran = taps.size();
        if (shownKinds != made.size()) { shownKinds = made.size(); roles(); }
        if (kind == UnitKind.QUENCH) return wide(size()) / 2; // the full rate of a wide one
        if (kind != UnitKind.COLUMN) return wide(size());
        feel();
        // Crude that has been through a furnace flashes as it comes in: twice the rate, and no burners.
        double warm = j.cold() ? 1 : feed.getFluid().is(Job.fluid("hot_crude_oil")) ? 2 : heatNow <= 0 ? 0.5 : heatNow < 1 ? 0.75 : heatNow < 2 ? 1 : 1.5;
        if (warm < 1) hint(say("heat", size()));
        return wide(size()) * warm * j.ease();
    }
    private int shownKinds = -1;

    // ---- what one sees and reads

    /** Client: nobody can look into it, so its inside is not drawn. Read by the threads that build chunks. */
    public volatile boolean closed;
    /** Client: so far away that its bolts are not drawn. */
    public volatile boolean distant;
    /** No window, no open door, no gap and a head on it. */
    public boolean tight() { return windows == 0 && door == null && gap == null && head && rings > 0; }
    public AABB room() { return box(); }
    /** Bit 1: its inside is not drawn, bit 2: its bolts are not. */
    public static int look(@Nullable Level level, BlockPos p) { return level != null && UnitIndex.of(level).get(p) instanceof TowerBlockEntity t ? (t.closed ? 1 : 0) | (t.distant ? 2 : 0) : 0; }

    private void bubble() {
        if (!runs() || windows == 0 || level.random.nextInt(4) != 0 || trays.isEmpty()) return;
        int y = trays.nextSetBit(level.random.nextInt(trays.length()));
        double r = level.random.nextDouble() * (size() / 2.0 - 0.5), a = level.random.nextDouble() * Math.PI * 2, m = size() / 2.0;
        level.addParticle(ParticleTypes.BUBBLE_POP, worldPosition.getX() + m + Math.cos(a) * r, worldPosition.getY() + y + 0.55, worldPosition.getZ() + m + Math.sin(a) * r, 0, 0.03, 0);
    }
    /** Which product stands on a tray, for the renderer. */
    public FluidStack on(int y) {
        if (kind != UnitKind.COLUMN) return kind == UnitKind.QUENCH ? cool.getFluid() : charge.getFluid();
        if (made.isEmpty() || !(runs() || !feed.isEmpty())) return FluidStack.EMPTY;
        return made.get(Math.min(made.size() - 1, share(y, made.size())));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        super.addToGoggleTooltip(t, sneaking);
        List<Component> mine = new ArrayList<>();
        boolean all = dev.trey.tfmgpetro.GoggleText.all(sneaking);
        if (all || !head) mine.add(line(say(kind == UnitKind.COLUMN ? "built" : "built_in", size(), size(), rings, trays(), Units.of(kind).item().get().getDescription()).withStyle(ChatFormatting.GRAY)));
        Job j = aim();
        if (!runs() && feed.isEmpty() && rings > 0 && j != null && !j.like().isEmpty() && choices().size() > 1) mine.add(line(say("for", j.like().getFirst().getHoverName(), j.out().size()).withStyle(ChatFormatting.GRAY)));
        if (lookedAt != null && (TowerBlock.Shell.look(level.getBlockState(lookedAt)) == TowerBlock.Shell.Look.PORT || level.getBlockState(lookedAt).is(Units.OUTLET.get()) || lookedAt.equals(dome()))) {
            if (gives(lookedAt) != 0) mine.add(line(what(lookedAt)));
            else wayIn(mine);
        }
        if (loose) mine.add(line(say("loose").withStyle(ChatFormatting.YELLOW)));
        // behind the fluids; in the short box nothing goes between the lines of a refusal
        if (all) t.addAll(Math.min(afterFluids, t.size()), mine);
        else if (refusal().isEmpty()) t.addAll(Math.min(1, t.size()), mine);
        dev.trey.tfmgpetro.GoggleText.wrap(t);
        return true;
    }
    /** For a way in that is looked at: everything that may go in there, what of it is in, and what comes back. */
    void wayIn(List<Component> mine) {
        mine.add(line(say("way_takes").withStyle(ChatFormatting.AQUA)));
        for (Want w : goesIn()) mine.add(line(say(w.in ? "want_in" : "want_no", w.name).withStyle(w.in ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));
        if (returns() != null) mine.add(line(say("way_back", returns()).withStyle(ChatFormatting.GRAY)));
    }
    private static Component line(Component c) { return Component.literal("     ").append(c); }
    /** For the outline that shows where a block is missing. */
    @Nullable public BlockPos gap() { return gap; }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        packing = true;
        try { pack(t, r, client); } finally { packing = false; }
    }
    private void pack(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putInt("Rings", rings);
        t.putLongArray("Trays", trays.toLongArray());
        t.putBoolean("Head", head);
        t.putBoolean("Open", open);
        t.putBoolean("Dome", dome);
        t.putLongArray("Decks", decks.toLongArray());
        t.putLongArray("Bare", bare.toLongArray());
        t.putInt("Outputs", 1); // since the outputs are blocks of their own
        t.putString("Plan", plan);
        t.putInt("PlanOuts", planOuts);
        t.putInt("Ran", ran);
        ListTag m = new ListTag();
        for (FluidStack f : made) m.add(f.saveOptional(r));
        t.put("Made", m);
        if (!client) return;
        t.putInt("Windows", windows);
        t.putIntArray("Signs", ports.stream().filter(p -> p.role() == UnitPort.Role.OUT).flatMapToInt(p -> java.util.stream.IntStream.of(p.r() | p.u() << 4 | p.b() << 12 | p.face().ordinal() << 16, gives(at(p)))).toArray());
        t.putBoolean("Loose", loose);
        t.putBoolean("Misfit", misfit());
        if (door != null) t.putLong("Door", door.subtract(worldPosition).asLong());
        if (gap != null) t.putLong("Gap", gap.subtract(worldPosition).asLong());
    }
    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        loaded = !client;
        super.read(t, r, client);
        int had = height();
        rings = Math.clamp(t.getInt("Rings"), 0, HIGH);
        trays.clear();
        trays.or(BitSet.valueOf(t.getLongArray("Trays")));
        head = t.getBoolean("Head");
        open = t.getBoolean("Open");
        dome = t.getBoolean("Dome");
        decks.clear();
        decks.or(BitSet.valueOf(t.getLongArray("Decks")));
        bare.clear();
        bare.or(BitSet.valueOf(t.getLongArray("Bare")));
        plan = t.getString("Plan");
        planOuts = t.getInt("PlanOuts");
        ran = t.getInt("Ran");
        made.clear();
        for (Tag x : t.getList("Made", Tag.TAG_COMPOUND)) { FluidStack f = FluidStack.parseOptional(r, (CompoundTag) x); if (!f.isEmpty()) made.add(f); }
        if (!client && rings > 0 && !t.contains("Outputs")) old(t);
        if (!client) return;
        windows = t.getInt("Windows");
        int[] g = t.getIntArray("Signs");
        List<Sign> l = new ArrayList<>();
        for (int i = 0; i + 1 < g.length; i += 2) l.add(new Sign(at(g[i] & 15, g[i] >> 4 & 255, g[i] >> 12 & 15), side(UnitPort.Face.values()[g[i] >> 16]), g[i + 1]));
        signs = List.copyOf(l);
        List<Tap> up = new ArrayList<>();
        for (Sign x : signs) up.add(new Tap(x.at, x.at.getY() - worldPosition.getY(), 0, x.out));
        up.sort(Comparator.comparingInt(Tap::ring));
        taps = List.copyOf(up);
        loose = t.getBoolean("Loose");
        misfit = t.getBoolean("Misfit");
        door = t.contains("Door") ? BlockPos.of(t.getLong("Door")).offset(worldPosition) : null;

        gap = t.contains("Gap") ? BlockPos.of(t.getLong("Gap")).offset(worldPosition) : null;
        if (had != height() && level != null) { UnitIndex.of(level).put(this); invalidateRenderBoundingBox(); }
    }

    /** What the flanges of a tower gave that was saved before the outputs were blocks. */
    private void old(CompoundTag t) {
        before = new TreeMap<>();
        int n = size(), kinds = Math.max(made.size(), kind == UnitKind.COLUMN ? 2 : 1);
        for (int y = 1; y <= rings; y++) for (int[] c : Round.ring(n)) if (Round.out(n, c[0], c[1]) != null) before.put(at(c[0], y, c[1]), c[0] == (n - 1) / 2 && c[1] == 0 && y <= 2 ? 0 : gave(y, rings, kinds));
        before.put(at(n / 2, rings + 1, n / 2), gave(rings + 1, rings, kinds));
        for (Tag x : t.getList("Chosen", Tag.TAG_COMPOUND)) { int[] d = ((CompoundTag) x).getIntArray("At"); if (d.length == 3) before.put(at(d[0], d[1], d[2]), ((CompoundTag) x).getInt("Gives")); }
        look = true;
    }

    // ---- tests and pictures

    /** A whole tower at once: size, rings, trays every so many blocks, and a flange for everything. The core is the north west corner. */
    static TowerBlockEntity raise(ServerLevel l, BlockPos o, int n, int rings, int every, boolean ports) { return raise(l, o, n, rings, every, ports, Units.TRAY.get()); }
    static TowerBlockEntity raise(ServerLevel l, BlockPos o, int n, int rings, int every, boolean ports, TowerBlock.Tray inside) {
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) l.setBlock(o.offset(x, 0, z), Units.BASE.get().defaultBlockState(), 3);
        found(l, o);
        TowerBlockEntity t = (TowerBlockEntity) l.getBlockEntity(o);
        for (int y = 1; y <= rings; y++) {
            for (int[] c : Round.ring(n)) l.setBlock(o.offset(c[0], y, c[1]), Units.SHELL.get().defaultBlockState(), 3);
            if (every > 0 && y >= 2 && (y - 2) % every == 0 && y < rings) for (int x = 1; x < n - 1; x++) for (int z = 1; z < n - 1; z++) l.setBlock(o.offset(x, y, z), inside.defaultBlockState(), 3);
        }
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) l.setBlock(o.offset(x, rings + 1, z), Units.HEAD.get().defaultBlockState(), 3);
        t.scan();
        t = (TowerBlockEntity) l.getBlockEntity(o);
        t.suits = !ports;
        if (ports) t.flanges(0); else t.ways();
        return t;
    }
    /** Outputs on the east side where they belong, as many as asked for or as crude oil gives, and two ways in on the north side. */
    void flanges(int count) {
        int n = size(), k = count > 0 ? count : kind == UnitKind.COLUMN ? Math.min(6, trays.cardinality() + 2) : Job.all(level, kind).getFirst().out().size();
        for (Tap t : taps) if (t.at.equals(dome())) dome = false; else TowerBlock.Outlet.off(level, t.at, null);
        for (int i = 0; i < k; i++) {
            int y = spot(i, k);
            if (y > rings) { dome = true; continue; }
            level.setBlock(at(n - 1, y, n / 2), Units.OUTLET.get().defaultBlockState(), 3);
        }
        ways();
    }
    private void ways() {
        for (int y = 1; y <= 2; y++) { BlockPos p = at((size() - 1) / 2, y, 0); if (level.getBlockState(p).is(Units.SHELL.get())) TowerBlock.Shell.look(level, p, level.getBlockState(p), TowerBlock.Shell.Look.PORT); }
        scan();
    }
    /** Ponder only. */
    public void show(int rings, int[] trays, boolean head, boolean works, List<FluidStack> made) {
        this.rings = rings;
        this.trays.clear();
        for (int y : trays) this.trays.set(y);
        this.head = head;
        this.made.clear();
        this.made.addAll(made);
        windows = 1;
        super.show(0, 0, works, 0, 1);
    }
}
