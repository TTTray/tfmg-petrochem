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
    /** Flanges for which somebody chose what they give: 1 and up a product, -1 the coolant. The others go by their height. */
    private final Map<BlockPos, Integer> chosen = new TreeMap<>();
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
    void scan() {
        look = false;
        int n = size();
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) if (x + z > 0) {
            BlockState s = level.getBlockState(at(x, 0, z));
            if (!s.is(Units.BASE.get()) || TowerBlock.size(s) != n) { undo(); return; }
        }
        List<int[]> ring = Round.ring(n);
        int had = rings, hadTrays = trays.cardinality(), up = 1;
        boolean hadHead = head, hadOpen = open;
        trays.clear();
        ports = new ArrayList<>();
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
            boolean fresh = false, bare = true;
            for (int[] c : ring) { BlockState s = level.getBlockState(at(c[0], up, c[1])); bare &= !(s.getBlock() instanceof TowerBlock.Hatch) && TowerBlock.Shell.look(s) != TowerBlock.Shell.Look.PORT; }
            for (int[] c : ring) {
                BlockPos p = at(c[0], up, c[1]);
                BlockState s = level.getBlockState(p);
                if (!(s.getBlock() instanceof TowerBlock.Shell b)) continue;
                fresh |= whole && TowerBlock.size(s) == 0;
                BlockState t = b.cut(s, whole ? n : 0, c[0], c[1]);
                if (whole && auto(c, up, tray) && TowerBlock.Shell.look(t) != TowerBlock.Shell.Look.PORT && t.is(Units.SHELL.get())) t = t.setValue(TowerBlock.Shell.LOOK, TowerBlock.Shell.Look.PORT);
                if (whole) { t = t.setValue(TowerBlock.Shell.TRAY, tray); if (t.hasProperty(TowerBlock.Shell.BAND)) t = t.setValue(TowerBlock.Shell.BAND, TowerBlock.Shell.Band.at(up, bare)); }
                if (whole && t.hasProperty(TowerBlock.Hatch.DOOR)) {
                    t = t.setValue(TowerBlock.Hatch.LINK, TowerBlock.Hatch.Link.of(level.getBlockState(p.above()).is(Units.HATCH.get()), level.getBlockState(p.below()).is(Units.HATCH.get())));
                    if (t.getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN && door == null) door = p;
                    open |= t.getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN;
                    loose |= t.getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.SHUT;
                }
                put(p, s, t);
                TowerBlock.Shell.Look l = TowerBlock.Shell.look(t);
                if (l == TowerBlock.Shell.Look.WINDOW) windows++;
                if (l == TowerBlock.Shell.Look.PORT) ports.add(new UnitPort(UnitPort.Role.OUT, c[0], up, c[1], face(Round.out(n, c[0], c[1])), 0));
            }
            for (int x = 1; x < n - 1; x++) for (int z = 1; z < n - 1; z++) {
                BlockState s = level.getBlockState(at(x, up, z));
                if (s.getBlock() instanceof TowerBlock.Tray b) put(at(x, up, z), s, b.cut(s, tray ? n : 0, x, z));
            }
            if (fresh && level instanceof ServerLevel l) closed(l, up);
        }
        rings = up - 1;
        head = rings > 0;
        for (int x = 0; x < n && head; x++) for (int z = 0; z < n && head; z++) head = level.getBlockState(at(x, up, z)).is(Units.HEAD.get());
        if (head) {
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) { BlockState s = level.getBlockState(at(x, up, z)); put(at(x, up, z), s, Units.HEAD.get().cut(s, n, x, z)); }
            ports.add(new UnitPort(UnitPort.Role.OUT, n / 2, up, n / 2, UnitPort.Face.TOP, 0));
        }
        if (is != null && is != kind) { become(is); return; }
        if (head && kind == UnitKind.COLUMN && rings > 1) { // the coolant comes back at the top, on the side of the products
            BlockPos p = at(n - 1, rings, (n - 1) / 2);
            BlockState s = level.getBlockState(p);
            if (s.is(Units.SHELL.get()) && TowerBlock.Shell.look(s) != TowerBlock.Shell.Look.PORT) {
                put(p, s, s.setValue(TowerBlock.Shell.LOOK, TowerBlock.Shell.Look.PORT));
                ports.add(new UnitPort(UnitPort.Role.OUT, n - 1, rings, (n - 1) / 2, UnitPort.Face.RIGHT, 0));
            }
        }
        if (made.isEmpty() && !trays.isEmpty()) expect();
        loosen(up + (head ? 1 : 0), Math.max(had, up) + 2);
        chosen.keySet().removeIf(p -> !(TowerBlock.Shell.look(level.getBlockState(p)) == TowerBlock.Shell.Look.PORT));
        roles();
        UnitIndex.of(level).put(this);
        if (fresh) for (UnitPort p : ports) level.invalidateCapabilities(at(p)); // a pipe may still hold on to what stood here before this chunk was loaded again
        fresh = false;
        if (open != hadOpen) leak();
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
        boolean shell = b instanceof TowerBlock.Shell, hatch = b instanceof TowerBlock.Hatch;
        if (!shell && !(b instanceof TowerBlock.Tray) && !(b instanceof TowerBlock.Head)) return false;
        if (level.isClientSide) return true;
        int y = clicked.getY() - worldPosition.getY();
        BlockState at = level.getBlockState(clicked);
        MutableComponent no = hatch ? hatch(clicked, at, stack, player) : shell ? ring(y, stack, player) : b instanceof TowerBlock.Tray inner ? tray(inner, y, at, stack, player) : head(y, stack, player);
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
            if (!s.canBeReplaced() || !level.isInWorldBounds(p) || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(p), e -> net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(Round.wall(size(), c[0], c[1], false, false).move(p.getX(), p.getY(), p.getZ()), net.minecraft.world.phys.shapes.Shapes.create(e.getBoundingBox()), net.minecraft.world.phys.shapes.BooleanOp.AND)).isEmpty()) return say("in_the_way", p.toShortString());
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

    // ---- flanges

    private static UnitPort.Face face(Direction d) { return switch (d) { case WEST -> UnitPort.Face.LEFT; case EAST -> UnitPort.Face.RIGHT; case NORTH -> UnitPort.Face.FRONT; case SOUTH -> UnitPort.Face.BEHIND; default -> UnitPort.Face.TOP; }; }
    @Override public Direction side(UnitPort.Face f) { return switch (f) { case LEFT -> Direction.WEST; case RIGHT -> Direction.EAST; case FRONT -> Direction.NORTH; case BEHIND -> Direction.SOUTH; case TOP -> Direction.UP; }; }
    @Override public BlockPos at(UnitPort p) { return at(p.r(), p.u(), p.b()); }
    @Override public List<UnitPort> ports() { return ports; }
    // The tower brings its own: on the side away from the rungs one for what is on every tray and one at the bottom, on the north side two for what goes in.
    private boolean outlet(int x, int z) { return x == size() - 1 && z == (size() - 1) / 2; }
    private boolean inlet(int x, int z) { return x == (size() - 1) / 2 && z == 0; }
    private boolean auto(int[] c, int y, boolean tray) {
        if (inlet(c[0], c[1])) return y <= 2;
        return outlet(c[0], c[1]) && (y == 1 || tray);
    }
    /** Client: a sign over each of those. @param gives 0 for a way in, otherwise which product */
    public record Sign(BlockPos at, Direction out, int gives) {}
    public List<Sign> signs = List.of();
    public Component text(Sign s) {
        int y = s.at.getY() - worldPosition.getY();
        if (s.gives == 0) return Component.translatable(y == 1 ? "tfmgpetro.tower.in" : "tfmgpetro.tower.in_water");
        if (s.gives < 0) return Component.translatable("tfmgpetro.tower.out_water");
        if (s.out == Direction.UP) return Component.translatable("tfmgpetro.tower.on_top", s.gives <= made.size() ? made.get(s.gives - 1).getHoverName() : Component.translatable("tfmgpetro.tower.product", s.gives));
        return s.gives <= made.size() ? made.get(s.gives - 1).getHoverName() : Component.translatable("tfmgpetro.tower.product", s.gives);
    }

    /** How many things it makes now, or still has. */
    private int kinds() { int n = made.size(); for (int i = 0; i < OUTS; i++) if (!out[i].isEmpty()) n = Math.max(n, i + 1); return n == 0 && kind == UnitKind.COLUMN ? OUTS : n; }

    /** Before it has seen a feed its flanges are named after what crude oil gives. */
    private void expect() {
        FluidStack crude = Job.of("tfmg:crude_oil", 1);
        Job k = null;
        for (Job j : Job.all(level, kind)) if (k == null && j.blocks() <= tall() && j.feed().test(crude)) k = j;
        if (kind != UnitKind.COLUMN) k = Job.all(level, kind).stream().findFirst().orElse(null);
        else if (k == null) k = simpler(crude);
        if (k == null) return;
        for (FluidStack f : k.out()) made.add(f.copyWithAmount(1));
        shownKinds = made.size();
    }

    /** What leaves at a height: the more trays are below, the lighter. Right under the head the coolant comes back. */
    private int by(int y) {
        int n = Math.max(1, kinds());
        if (y == rings && rings > 1 && (kind == UnitKind.COLUMN || kind == UnitKind.QUENCH)) return -1;
        int rank = y > rings ? n : 1 + share(y, n);
        return kind == UnitKind.COLUMN ? rank : n + 1 - rank; // the others count what they are for first: the gas, which leaves at the top
    }
    /** Which of so many products there is at a height: the heaviest below all trays, the lightest above them. */
    private int share(int y, int of) {
        int all = Math.max(1, trays.cardinality()), steps = Math.max(0, all < of - 1 ? of - 2 : of - 1); // with a tray too few the lightest has only the flange on top, but none is left out
        return (trays.get(0, y + 1).cardinality() * steps * 2 + all) / (2 * all);
    }
    private int gives(BlockPos p) { Integer c = chosen.get(p); return c == null ? inlet(p.getX() - worldPosition.getX(), p.getZ() - worldPosition.getZ()) && p.getY() - worldPosition.getY() <= 2 ? 0 : by(p.getY() - worldPosition.getY()) : c > 0 ? Math.min(c, OUTS) : c; }
    private void roles() {
        List<UnitPort> l = new ArrayList<>();
        for (UnitPort p : ports) { int g = gives(at(p)); l.add(new UnitPort(g < 0 ? UnitPort.Role.BACK : g == 0 ? p.u() == 1 ? UnitPort.Role.FEED : UnitPort.Role.COOL : UnitPort.Role.OUT, p.r(), p.u(), p.b(), p.face(), Math.max(0, g - 1))); }
        ports = List.copyOf(l);
    }
    private static final FluidTank NONE = new FluidTank(0);
    private FluidTank from(BlockPos p) { int g = gives(p); return g < 0 ? back : g == 0 ? NONE : out[g - 1]; }

    /** The next thing this flange can give. */
    MutableComponent turn(BlockPos p) {
        Integer c = chosen.get(p);
        int most = Math.max(1, kinds());
        if (c == null) chosen.put(p.immutable(), 1);
        else if (c > 0 && c < most) chosen.put(p.immutable(), c + 1);
        else if (c > 0) chosen.put(p.immutable(), -1);
        else chosen.remove(p);
        roles();
        level.invalidateCapabilities(p);
        level.playSound(null, p, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.2F);
        setChanged();
        sendData();
        return what(p);
    }
    MutableComponent what(BlockPos p) {
        int g = gives(p);
        if (g == 0) return say(p.getY() - worldPosition.getY() == 1 ? "in" : "in_water").withStyle(ChatFormatting.AQUA);
        Component f = g < 0 ? Component.translatable("tfmgpetro.tower.coolant") : g <= made.size() ? made.get(g - 1).getHoverName() : Component.translatable("tfmgpetro.tower.product", g);
        return say(chosen.containsKey(p) ? "chosen" : "by_height", f).withStyle(chosen.containsKey(p) ? ChatFormatting.AQUA : ChatFormatting.GREEN);
    }

    /** Every flange takes whatever the tower can use, and gives what it stands for. */
    record Flange(TowerBlockEntity t, BlockPos p) implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { return t.from(p).getFluid(); }
        @Override public int getTankCapacity(int i) { return ROOM; }
        @Override public boolean isFluidValid(int i, FluidStack f) { return t.tankFor(f, false) != null; }
        @Override public int fill(FluidStack f, FluidAction a) {
            FluidTank x = t.isRemoved() ? null : t.tankFor(f, false);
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
        boolean wall = TowerBlock.Shell.look(s) == TowerBlock.Shell.Look.PORT && s.getBlock() instanceof TowerBlock.Shell, top = s.getBlock() instanceof TowerBlock.Head && TowerBlock.Head.middle(s);
        if (!wall && !top || side != null && side != (top ? Direction.UP : TowerBlock.Shell.out(s))) return null;
        return UnitIndex.of(l).get(p) instanceof TowerBlockEntity t ? new Flange(t, p.immutable()) : null;
    }

    /** How far up the first flange for a product is, 0 if there is none. */
    @Override int up(int product) {
        for (UnitPort p : ports) if (gives(at(p)) == product + 1) return p.u();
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
    /** With enough trays the whole split, with fewer a simple one. */
    @Override
    @Nullable
    Job job() {
        Job j = super.job();
        return j != null || kind != UnitKind.COLUMN || feed.isEmpty() ? j : simpler(feed.getFluid());
    }
    /** What it makes of a feed it has too few trays for. */
    @Nullable
    private Job simpler(FluidStack f) {
        Job j = null;
        for (Job x : Job.all(level, kind)) if (!x.cold() && x.feed().test(f) && (j == null || x.blocks() < j.blocks())) j = x;
        if (j == null) return null;
        simple = j.blocks() / 3;
        return j.fewer(Math.max(2, trays.cardinality() * j.out().size() / Math.max(1, simple)));
    }
    /** Trays it would take for all products, 0 if it has them. */
    private int simple;

    @Override int tall() { return kind == UnitKind.COLUMN ? trays.cardinality() * 3 : Integer.MAX_VALUE; }
    /** Pumps for reflux and products: the more trays, the higher they have to lift. */
    @Override public float calculateStressApplied() { return lastStressApplied = kind.walls() && head ? (float) (dev.trey.tfmgpetro.Config.unitTowerStress(trays.cardinality()) * (size() - 1) / 2) : 0; }
    @Override public Direction drive() { return Direction.NORTH; }

    /** What it still lacks before it can work. */
    @Override
    @Nullable
    Component lacks() {
        if (rings == 0) return say("no_shell");
        if (gap != null) return say("gap", gap.toShortString());
        if (!head) return say("no_head");
        if (open) return say("open");
        if (mixed) return say("mixed");
        if (trays.cardinality() < kind.layers()) return kind == UnitKind.COLUMN ? say("few", kind.layers(), trays.cardinality()) : say("few_in", kind.layers(), Units.of(kind).item().get().getDescription(), trays.cardinality());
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
        if (kind == UnitKind.COLUMN && j.blocks() > tall()) hint(say("simple", simple, trays.cardinality()));
        made.clear();
        for (FluidStack f : j.out()) made.add(f.copyWithAmount(1));
        if (shownKinds != made.size()) { shownKinds = made.size(); roles(); }
        if (kind == UnitKind.QUENCH) return wide(size()) / 2; // the full rate of a wide one
        if (kind != UnitKind.COLUMN) return wide(size());
        feel();
        if (feed.getFluid().is(Job.fluid("hot_crude_oil"))) heatNow = Math.max(1, heatNow); // it has been through a heater
        double warm = j.cold() ? 1 : heatNow <= 0 ? 0.5 : heatNow < 1 ? 0.75 : heatNow < 2 ? 1 : 1.5;
        if (warm < 1) hint(say("heat", size()));
        return wide(size()) * warm;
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
        mine.add(line(say(kind == UnitKind.COLUMN ? "built" : "built_in", size(), size(), rings, trays(), Units.of(kind).item().get().getDescription()).withStyle(ChatFormatting.GRAY)));
        if (lookedAt != null && TowerBlock.Shell.look(level.getBlockState(lookedAt)) == TowerBlock.Shell.Look.PORT || lookedAt != null && TowerBlock.Head.middle(level.getBlockState(lookedAt)) && level.getBlockState(lookedAt).is(Units.HEAD.get())) mine.add(line(what(lookedAt)));
        if (loose) mine.add(line(say("loose").withStyle(ChatFormatting.YELLOW)));
        t.addAll(Math.min(1, t.size()), mine);
        return true;
    }
    private static Component line(Component c) { return Component.literal("     ").append(c); }
    /** For the outline that shows where a block is missing. */
    @Nullable public BlockPos gap() { return gap; }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putInt("Rings", rings);
        t.putLongArray("Trays", trays.toLongArray());
        t.putBoolean("Head", head);
        t.putBoolean("Open", open);
        ListTag l = new ListTag();
        chosen.forEach((p, c) -> { CompoundTag x = new CompoundTag(); BlockPos d = p.subtract(worldPosition); x.putIntArray("At", new int[]{d.getX(), d.getY(), d.getZ()}); x.putInt("Gives", c); l.add(x); });
        t.put("Chosen", l);
        ListTag m = new ListTag();
        for (FluidStack f : made) m.add(f.saveOptional(r));
        t.put("Made", m);
        if (!client) return;
        t.putInt("Windows", windows);
        t.putIntArray("Signs", ports.stream().flatMapToInt(p -> java.util.stream.IntStream.of(p.r() | p.u() << 4 | p.b() << 12 | p.face().ordinal() << 16, gives(at(p)))).toArray());
        t.putBoolean("Loose", loose);
        if (door != null) t.putLong("Door", door.subtract(worldPosition).asLong());
        if (gap != null) t.putLong("Gap", gap.subtract(worldPosition).asLong());
    }
    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        int had = height();
        rings = Math.clamp(t.getInt("Rings"), 0, HIGH);
        trays.clear();
        trays.or(BitSet.valueOf(t.getLongArray("Trays")));
        head = t.getBoolean("Head");
        open = t.getBoolean("Open");
        chosen.clear();
        for (Tag x : t.getList("Chosen", Tag.TAG_COMPOUND)) { int[] d = ((CompoundTag) x).getIntArray("At"); if (d.length == 3) chosen.put(at(d[0], d[1], d[2]), ((CompoundTag) x).getInt("Gives")); }
        made.clear();
        for (Tag x : t.getList("Made", Tag.TAG_COMPOUND)) { FluidStack f = FluidStack.parseOptional(r, (CompoundTag) x); if (!f.isEmpty()) made.add(f); }
        if (!client) return;
        windows = t.getInt("Windows");
        int[] g = t.getIntArray("Signs");
        List<Sign> l = new ArrayList<>();
        for (int i = 0; i + 1 < g.length; i += 2) l.add(new Sign(at(g[i] & 15, g[i] >> 4 & 255, g[i] >> 12 & 15), side(UnitPort.Face.values()[g[i] >> 16]), g[i + 1]));
        signs = List.copyOf(l);
        loose = t.getBoolean("Loose");
        door = t.contains("Door") ? BlockPos.of(t.getLong("Door")).offset(worldPosition) : null;

        gap = t.contains("Gap") ? BlockPos.of(t.getLong("Gap")).offset(worldPosition) : null;
        if (had != height() && level != null) { UnitIndex.of(level).put(this); invalidateRenderBoundingBox(); }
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
        if (ports) t.flanges(1);
        return t;
    }
    /** Flanges on the east side, one for every product and one for the coolant, and one on the west for what goes in. */
    void flanges(int count) {
        int n = size(), z = n / 2;
        for (int i = 0; i <= count; i++) flange(at(n - 1, i == count ? rings : 1 + i * Math.max(1, (rings - 2) / Math.max(1, count - 1)), z), i == count ? null : i + 1);
        flange(at(n / 2, 5, 0), null);
        scan();
    }
    private void flange(BlockPos p, @Nullable Integer gives) {
        BlockState s = level.getBlockState(p);
        TowerBlock.Shell.look(level, p, s, TowerBlock.Shell.Look.PORT);
        if (gives != null) chosen.put(p, gives);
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
