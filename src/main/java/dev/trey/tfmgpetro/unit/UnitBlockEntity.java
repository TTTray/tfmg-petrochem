package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import dev.trey.tfmgpetro.arm.Ports;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** A whole unit: its sections, what is in it and what it does, once a second. All its other blocks are only there to be bumped into. */
public class UnitBlockEntity extends GeneratingKineticBlockEntity {
    /** Leftovers a unit gets rid of by itself when it is given something else to do. */
    private static final int FLUSH = 2_000;
    static final int ROOM = 16_000, CHARGE = 4_000, OUTS = 6;
    public final UnitKind kind;
    private int sections, store;
    /** Finished layers of the section that is being built, pieces put inside, and the door: 0 none, 1 shut, 2 bolted, 3 open. */
    private int layers, insides, door;
    /** Which parts of that section are in their place, a bit for each. */
    private int pieces;
    /** A loose shell was put down next to it. */
    boolean look = true;
    /** How far it still is from its place, up or down; and whether a new section is sliding in. */
    public float shift, before;
    /** Client: how far the door has swung open, 0 to 1, now and a tick ago; under 0 before it is known. */
    public float swing = -1, swung = -1;
    public boolean sliding;
    private boolean busy, runs;
    private float heat;
    private int rate;
    private Component why = Component.empty();
    /** Held from the control room, turned down (percent), how far started up, seconds without the cooling it had, and what tripped it. */
    private boolean stopped, cooled;
    private int limit = 100, dry;
    private float ready = 1;
    String trip = "";
    /** What it splits, what cools it, what it burns, and what stays in it. */
    final FluidTank feed = new FluidTank(ROOM), cool = new FluidTank(ROOM), fuel = new FluidTank(ROOM), charge = new FluidTank(CHARGE), back = new FluidTank(ROOM);
    final FluidTank[] out = new FluidTank[OUTS];
    private final double[] owed = new double[OUTS];
    private double owedBack;
    /** Client: which of its blocks the goggles are on. */
    @Nullable BlockPos lookedAt;
    /** What it split last, for the goggles: a fast machine is empty most of the time. */
    private FluidStack fed = FluidStack.EMPTY;
    public final Refused refused = new Refused();
    /** Client: where the fluids end in the long goggle box. */
    int afterFluids;

    public UnitBlockEntity(BlockPos p, BlockState s) {
        super(Units.ENTITY.get(), p, s);
        kind = ((UnitBlock) s.getBlock()).kind;
        for (int i = 0; i < OUTS; i++) out[i] = new FluidTank(ROOM);
        if (Gear.of(kind) instanceof Gear g && g.fill() > 0) charge.setCapacity(g.fill());
        if (kind == UnitKind.COOLING || kind == UnitKind.TRAIN || kind == UnitKind.BIG_FURNACE) for (FluidTank t : new FluidTank[]{feed, cool, back, out[0]}) t.setCapacity(2 * ROOM); // a second of a long row has to fit
    }

    // ---- where it stands

    public int sections() { return sections; }
    public Direction facing() { return getBlockState().getValue(UnitBlock.FACING); }
    public int layers() { return layers; }
    public int pieces() { return pieces; }
    final Site.Kit kit() { return Site.kit(kind); }
    /** A machine without walls stands on a skid that is there from the start. */
    boolean open() { return kit().walls() == 0 && !(this instanceof TowerBlockEntity); }
    /** Something of the next section stands already. */
    public boolean started() { return layers > 0 || pieces > 0 || sections == 0 && open(); }
    /** The foundation itself is only skid yet. */
    boolean bare() { return sections == 0 && open() && !filled(0, -kind.left(), 0, 0); }
    public int insides() { return insides; }
    public int door() { return door; }
    int wanted() { return Site.pieces(kind) * Math.max(1, sections); }
    public int height() { return kind.tower ? sections * kind.high + layers : sections > 0 || open() || pieces > 0 ? kind.high : layers; }
    public boolean runs() { return runs; }
    public float heat() { return heat; }

    /** The blocks of some of its sections, the foundation block left out. */
    static List<BlockPos> places(UnitKind k, BlockPos o, Direction front, int from, int to) {
        List<BlockPos> l = new ArrayList<>();
        Direction right = front.getCounterClockWise(), behind = front.getOpposite();
        for (int s = from; s < to; s++) for (int u = 0; u < k.high; u++) for (int b = 0; b < k.deep; b++) for (int r = 0; r < k.wide; r++) {
            BlockPos p = o.relative(right, k.left() + r + (k.tower ? 0 : s * k.wide)).relative(behind, b).above(u + (k.tower ? s * k.high : 0));
            if (!p.equals(o)) l.add(p);
        }
        return l;
    }

    /** Right, up and back from the lower left front corner. */
    int[] inside(BlockPos p) {
        Direction right = facing().getCounterClockWise(), behind = facing().getOpposite();
        BlockPos d = p.subtract(worldPosition);
        return new int[]{d.getX() * right.getStepX() + d.getZ() * right.getStepZ() - kind.left(), d.getY(), d.getX() * behind.getStepX() + d.getZ() * behind.getStepZ()};
    }

    boolean has(BlockPos p) {
        if (p.equals(worldPosition)) return true;
        int[] i = inside(p);
        if (i[0] < 0 || i[1] < 0 || i[2] < 0 || i[2] >= kind.deep || i[0] >= (kind.tower ? kind.wide : kind.wide * (sections + 1)) || !kind.tower && i[1] >= kind.high) return false;
        int section = kind.tower ? i[1] / kind.high : i[0] / kind.wide, layer = kind.tower ? i[1] % kind.high : i[1];
        return section < sections || section == sections && started() && (open() ? layer == 0 || filled(section, kind.tower ? i[0] : i[0] % kind.wide, layer, i[2]) : layer < layers);
    }

    private static final java.util.Map<UnitKind, List<Set<Integer>>> FILLS = new java.util.EnumMap<>(UnitKind.class);
    /** Whether a part that stands fills this block of an open machine: a third of it at least. */
    private boolean filled(int section, int r, int u, int b) {
        if (section < sections) return true;
        if (section > sections || pieces == 0) return false;
        List<Set<Integer>> all;
        synchronized (FILLS) {
            all = FILLS.computeIfAbsent(kind, k -> {
                List<Set<Integer>> l = new ArrayList<>();
                for (Site.Piece p : Site.kit(k).parts()) {
                    Set<Integer> in = new java.util.HashSet<>();
                    for (int x = 0; x < k.wide; x++) for (int y = 0; y < k.high; y++) for (int z = 0; z < k.deep; z++) {
                        double[] lo = {x * 16 - k.wide * 8, y * 16, k.deep * 8 - z * 16 - 16};
                        double share = 1;
                        for (int a = 0; a < 3; a++) share *= Math.max(0, Math.min(lo[a] + 16, p.box()[a + 3]) - Math.max(lo[a], p.box()[a])) / 16;
                        if (share > 0.33) in.add(x + 16 * y + 256 * z);
                    }
                    l.add(in);
                }
                return l;
            });
        }
        for (int i = 0; i < all.size(); i++) if ((pieces >> i & 1) != 0 && all.get(i).contains(r + 16 * u + 256 * b)) return true;
        return false;
    }

    private static boolean mine(BlockState s) { return s.is(Units.PART.get()) || s.is(Units.SHAFT.get()) || BigMotorBlockEntity.core(s); }
    /** What stands at a place of it: nearly always a plain part. */
    private BlockState cell(BlockPos p) { return this instanceof BigMotorBlockEntity m ? m.cellAt(p, sections > 0 || pieces == kit().all()) : this instanceof ElectricBlockEntity e && (p.equals(e.shaftAt()) || p.equals(e.shaftEnd())) ? Units.SHAFT.get().defaultBlockState().setValue(ShaftBlock.FACING, p.equals(e.shaftAt()) ? facing() : facing().getOpposite()) : Units.PART.get().defaultBlockState(); }

    /** Puts the blocks of the section that is being built where its parts are. */
    private void refit() {
        busy = true;
        BlockState part = Units.PART.get().defaultBlockState(), low = part.setValue(UnitPartBlock.LOW, true);
        for (int y = 0; y < kind.high; y++) for (BlockPos p : layer(sections, y, false)) {
            int[] i = inside(p);
            BlockState is = level.getBlockState(p);
            BlockState want = !started() ? null : filled(sections, i[0] % kind.wide, y, i[2]) ? cell(p) : y == 0 ? low : null;
            if (want == null) { if (mine(is)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL); }
            else if (is != want) level.setBlock(p, want, Block.UPDATE_ALL);
        }
        busy = false;
    }

    /** Where a part of the next section stands or would stand. */
    public AABB spot(int piece) {
        double[] b = kit().parts().get(piece).box();
        Direction right = facing().getCounterClockWise(), front = facing();
        double mid = kind.left() + kind.wide / 2.0 - 0.5 + (kind.tower ? 0 : sections * kind.wide), deep = (kind.deep - 1) / 2.0;
        Vec3 o = Vec3.atBottomCenterOf(worldPosition).add(right.getStepX() * mid - front.getStepX() * deep, kind.tower ? sections * kind.high : 0, right.getStepZ() * mid - front.getStepZ() * deep);
        AABB box = null;
        for (int i = 0; i < 6; i += 3) {
            double x = b[i] / 16, z = b[i + 2] / 16;
            Vec3 q = o.add(right.getStepX() * x + front.getStepX() * z, b[i + 1] / 16, right.getStepZ() * x + front.getStepZ() * z);
            AABB one = new AABB(q, q);
            box = box == null ? one : box.minmax(one);
        }
        return box;
    }
    /** Which places are still empty for this, or all of them. */
    public List<Integer> free(@Nullable net.minecraft.world.item.Item what) {
        List<Integer> l = new ArrayList<>();
        if (sections < kind.most) for (int i = 0; i < kit().parts().size(); i++) if ((pieces >> i & 1) == 0 && (what == null || kit().parts().get(i).item() == what)) l.add(i);
        return l;
    }
    private boolean needs(ItemStack s) { return !free(s.getItem()).isEmpty(); }

    /** A part goes where it belongs. @return what is wrong, null if nothing */
    @Nullable
    MutableComponent install(ItemStack stack, boolean simulate) {
        List<Integer> l = free(stack.getItem());
        if (l.isEmpty()) return say("has_part");
        int n = l.getFirst();
        if (kit().parts().get(n).after() > layers) return say("walls_first");
        if (open()) {
            boolean last = Integer.bitCount(pieces) + 1 == kit().parts().size();
            int was = pieces;
            pieces |= 1 << n;
            MutableComponent no = null;
            for (int y = 0; y < kind.high && no == null; y++) for (BlockPos p : layer(sections, y, false)) {
                BlockState s = level.getBlockState(p);
                int[] i = inside(p);
                if (!mine(s) && (!level.isInWorldBounds(p) || !level.isLoaded(p) || !s.canBeReplaced())) { no = say("in_the_way", p.toShortString()); break; }
                if ((last || filled(sections, i[0] % kind.wide, y, i[2])) && !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(p).deflate(0.01)).isEmpty()) { no = say("step_back"); break; }
            }
            if (no != null || simulate) pieces = was;
            if (no != null) return no;
        }
        if (simulate) return null;
        AABB at = spot(n);
        pieces |= 1 << n;
        BlockPos c = BlockPos.containing(at.getCenter());
        level.playSound(null, c, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5F, 1.1F);
        level.playSound(null, c, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1.2F, 0.8F);
        if (level instanceof net.minecraft.server.level.ServerLevel w) w.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, at.getCenter().x, at.getCenter().y, at.getCenter().z, 30, at.getXsize() / 3, at.getYsize() / 3, at.getZsize() / 3, 0.1);
        complete();
        if (started() && open()) refit();
        changed();
        return null;
    }
    /** All walls and all parts: that makes a section. */
    private void complete() {
        if (layers < kit().walls() || pieces != kit().all()) return;
        if (open()) { busy = true; for (int y = 0; y < kind.high; y++) for (BlockPos p : layer(sections, y, false)) level.setBlock(p, cell(p), Block.UPDATE_ALL); busy = false; }
        layers = pieces = 0;
        sections++;
        UnitIndex.of(level).put(this);
        doorsFor = -1;
        level.playSound(null, worldPosition, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1.5F, 0.7F);
    }

    AABB box() {
        Direction right = facing().getCounterClockWise(), behind = facing().getOpposite();
        BlockPos a = worldPosition.relative(right, kind.left()), b = a.relative(right, (kind.tower ? 1 : Math.max(1, sections + (layers > 0 || pieces > 0 ? 1 : 0))) * kind.wide - 1).relative(behind, kind.deep - 1).above(Math.max(1, height()) - 1);
        return AABB.encapsulatingFullBlocks(a, b);
    }

    Set<Long> sectionsTouched() {
        Set<Long> s = new java.util.HashSet<>();
        AABB b = box();
        for (int x = SectionPos.blockToSectionCoord(b.minX); x <= SectionPos.blockToSectionCoord(b.maxX - 0.1); x++) for (int y = SectionPos.blockToSectionCoord(b.minY); y <= SectionPos.blockToSectionCoord(b.maxY - 0.1); y++)
            for (int z = SectionPos.blockToSectionCoord(b.minZ); z <= SectionPos.blockToSectionCoord(b.maxZ - 0.1); z++) s.add(SectionPos.asLong(x, y, z));
        return s;
    }

    @Override public void onLoad() { super.onLoad(); UnitIndex.of(level).put(this); }
    @Override public void clearRemoved() { super.clearRemoved(); if (level != null) UnitIndex.of(level).put(this); }
    @Override public void invalidate() { if (level != null) UnitIndex.of(level).drop(this); super.invalidate(); }
    @Override public void onChunkUnloaded() { if (level != null) UnitIndex.of(level).drop(this); super.onChunkUnloaded(); }
    @Override protected AABB createRenderBoundingBox() { return box().inflate(3, 14, 3); }

    // ---- building it

    void placed() { if (open()) refit(); changed(); }

    private void fillIn(int from, int to) {
        doorsFor = -1;
        UnitIndex.of(level).put(this);
        for (BlockPos p : places(kind, worldPosition, facing(), from, to)) level.setBlock(p, cell(p), Block.UPDATE_ALL);
        changed();
    }

    private void takeOut(int from, int to) {
        busy = true;
        for (BlockPos p : places(kind, worldPosition, facing(), from, to)) if (mine(level.getBlockState(p))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        busy = false;
    }

    private void changed() {
        UnitIndex.of(level).put(this);
        setChanged();
        if (hasNetwork()) getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
        sendData();
    }

    private boolean room(int from, int to) {
        for (BlockPos p : places(kind, worldPosition, facing(), from, to)) if (!level.isInWorldBounds(p) || !level.isLoaded(p) || !level.getBlockState(p).canBeReplaced() && !(has(p) && mine(level.getBlockState(p)))) return false;
        return true;
    }

    /** The blocks of one layer; only those at the edge, where the shells go, or all. */
    private List<BlockPos> layer(int section, int y, boolean edge) {
        List<BlockPos> l = new ArrayList<>();
        Direction right = facing().getCounterClockWise(), behind = facing().getOpposite();
        for (int b = 0; b < kind.deep; b++) for (int r = 0; r < kind.wide; r++) {
            if (edge && !Site.edge(kind, r, b)) continue;
            BlockPos p = worldPosition.relative(right, kind.left() + r + (kind.tower ? 0 : section * kind.wide)).relative(behind, b).above(y + (kind.tower ? section * kind.high : 0));
            if (!p.equals(worldPosition)) l.add(p);
        }
        return l;
    }
    private static boolean loose(BlockState s) { return s.is(Units.SHELL.get()) && TowerBlock.size(s) == 0; }
    static MutableComponent say(String key, Object... with) { return Component.translatable("tfmgpetro.tower." + key, with); }

    /** The unit that waits for a shell at this place. */
    @Nullable
    static UnitBlockEntity waiting(net.minecraft.world.level.Level level, BlockPos p) {
        for (UnitBlockEntity u : UnitIndex.of(level).all) if (!(u instanceof TowerBlockEntity) && !u.isRemoved() && u.sections < u.kind.most && u.layers < u.kit().walls() && u.next().contains(p.getCenter())) return u;
        return null;
    }
    /** A shell clicked on something right beside a unit under construction goes into that unit, instead of lying about as a loose block. Sneak to place it all the same. */
    public static void beside(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        Player who = e.getEntity();
        ItemStack s = e.getItemStack();
        if (!s.is(Units.SHELL.get().asItem()) || who.isShiftKeyDown() || !who.mayBuild() || who instanceof com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer) return;
        BlockState on = e.getLevel().getBlockState(e.getPos());
        if (on.getBlock() instanceof TowerBlock || on.hasBlockEntity()) return; // those know themselves what a shell is for
        BlockPos p = on.canBeReplaced() || e.getFace() == null ? e.getPos() : e.getPos().relative(e.getFace());
        for (UnitBlockEntity u : UnitIndex.of(e.getLevel()).all) {
            if (u instanceof TowerBlockEntity || u.isRemoved() || !u.started() && u.sections > 0 || u.sections >= u.kind.most || u.open() || u.layers >= u.kit().walls()) continue;
            AABB room = u.next();
            if (room.contains(p.getCenter()) || !new AABB(room.minX - 2, u.worldPosition.getY() - 1, room.minZ - 2, room.maxX + 2, room.maxY + 1, room.maxZ + 2).contains(p.getCenter())) continue;
            if (!e.getLevel().isClientSide) u.take(s, who);
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(e.getLevel().isClientSide));
            return;
        }
    }
    /** The room of the next layer. */
    public AABB next() {
        List<BlockPos> l = layer(sections, layers, false);
        AABB b = new AABB(l.getFirst());
        for (BlockPos p : l) b = b.minmax(new AABB(p));
        return b;
    }

    /** Puts up the next layer, as far as the shells go. @return what is wrong, null if nothing */
    @Nullable
    MutableComponent build(ItemStack stack, @Nullable Player player) {
        if (sections >= kind.most) return say("whole");
        if (open()) return say("no_shell_here");
        if (layers >= kind.high) return say("part_first", missing());
        List<BlockPos> ring = layer(sections, layers, true);
        for (BlockPos p : layer(sections, layers, false)) {
            BlockState s = level.getBlockState(p);
            if (loose(s) && ring.contains(p)) continue;
            if (!level.isInWorldBounds(p) || !level.isLoaded(p) || !s.canBeReplaced() || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(p).deflate(0.01)).isEmpty()) return say("in_the_way", p.toShortString());
        }
        int left = 0;
        for (BlockPos p : ring) {
            if (loose(level.getBlockState(p))) continue;
            if (stack.isEmpty()) { left++; continue; }
            level.setBlock(p, Units.SHELL.get().defaultBlockState(), Block.UPDATE_ALL);
            if (player == null) stack.shrink(1); else stack.consume(1, player);
        }
        if (left == 0) { snap(); return null; }
        level.playSound(null, ring.getFirst(), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.9F);
        return say("left", left);
    }
    /** The parts that are still missing, for a line of text. */
    Component missing() {
        java.util.Map<net.minecraft.world.item.Item, Integer> n = new java.util.LinkedHashMap<>();
        for (int i : free(null)) n.merge(kit().parts().get(i).item(), 1, Integer::sum);
        MutableComponent c = Component.empty();
        n.forEach((i, k) -> { if (!c.getSiblings().isEmpty()) c.append(", "); if (k > 1) c.append(k + " x "); c.append(i.getDescription()); });
        return c;
    }
    private boolean ringed() { if (open() || layers >= kind.high) return false; for (BlockPos p : layer(sections, layers, true)) if (!loose(level.getBlockState(p))) return false; return true; }

    /** A full ring turns into a slice of the machine. */
    private void snap() {
        List<BlockPos> all = layer(sections, layers, false);
        layers++;
        UnitIndex.of(level).put(this);
        busy = true;
        for (BlockPos p : all) level.setBlock(p, cell(p), Block.UPDATE_ALL);
        busy = false;
        complete();
        doorsFor = -1;
        BlockPos c = all.get(all.size() / 2);
        level.playSound(null, c, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.2F, 0.6F);
        if (level instanceof net.minecraft.server.level.ServerLevel l) for (BlockPos p : all) l.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 2, 0.4, 0.3, 0.4, 0.1);
        changed();
    }

    /** Shells, the door and what goes inside, by hand. */
    boolean take(ItemStack stack, Player player) {
        if (stack.is(net.minecraft.world.item.Items.WATER_BUCKET) && fire.burning()) {
            if (!level.isClientSide) fire.putOut();
            return true;
        }
        if (stack.is(net.minecraft.world.item.Items.FLINT_AND_STEEL) || stack.is(net.minecraft.world.item.Items.FIRE_CHARGE)) return !level.isClientSide && fire.light(false);
        if (this instanceof TowerBlockEntity) return false;
        boolean shell = stack.is(Units.SHELL.get().asItem()), hatch = stack.is(Units.HATCH.get().asItem()), part = needs(stack), piece = !part && Site.pieces(kind) > 0 && stack.is(Site.piece(kind));
        // a part that has no place here any more still gets an answer
        boolean other = !part && !piece && kit().parts().stream().anyMatch(x -> stack.is(x.item()));
        if (!shell && !hatch && !piece && !part && !other || !player.mayBuild()) return false;
        if (level.isClientSide) return true;
        // A Deployer cannot open doors, so it does as a hopper does.
        if ((hatch || piece) && player instanceof com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer) { stack.shrink(stock(stack, false)); return true; }
        MutableComponent no;
        if (other) no = say("has_part");
        else if (part) { no = install(stack, false); if (no == null) stack.consume(1, player); }
        else if (shell) no = build(stack, player);
        else if (hatch) {
            no = Site.way(kind) == null ? say("no_door_here") : sections == 0 ? say("walls_first") : door > 0 ? say("has_door") : null;
            if (no == null) { door = 1; stack.consume(1, player); level.playSound(null, doorCells().getFirst(), SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 1, 0.9F); changed(); }
        } else {
            int n = Math.min(stack.getCount(), wanted() - insides);
            boolean caps = Site.way(kind) == null; // they go in at the ends, there is no door
            no = sections == 0 && caps ? say("walls_first") : sections == 0 || door == 0 && !caps ? say("door_later") : n <= 0 ? say("inside_full") : !caps && door != 3 && insides < Site.pieces(kind) ? say("open_first") /* what a longer unit needs goes in from its new end, nobody has to drain it */ : null;
            if (no == null) {
                insides += n;
                stack.consume(n, player);
                level.playSound(null, caps ? worldPosition : doorCells().getFirst(), SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1, 0.8F);
                changed();
                player.displayClientMessage(say("inside", insides, wanted()).withStyle(ChatFormatting.GREEN), true);
            }
        }
        if (no != null) player.displayClientMessage(no.withStyle(ChatFormatting.YELLOW), true);
        return true;
    }

    // ---- with a bucket

    /** How much of its filling it needs before it works. */
    private int once() { return Gear.of(kind) instanceof Gear g ? g.fill() : kind == UnitKind.QUENCH ? CHARGE / 2 : filling(); }
    static int buckets(int mB) { return (mB + 999) / 1000; }

    /**
     * A click with a bucket or anything else Create can empty or fill: full it goes into the tank it belongs in, empty it is filled at a flange that gives.
     * Towers and machines alike, players and Deployers alike.
     * @param at the flange that was clicked, null if it was none
     * @return whether that was it; if not, the item does what it does anywhere else
     */
    public boolean pour(ItemStack stack, Player player, net.minecraft.world.InteractionHand hand, @Nullable UnitPort at) {
        if (stack.isEmpty() || !player.mayBuild()) return false;
        return com.simibubi.create.content.fluids.transfer.GenericItemEmptying.canItemBeEmptied(level, stack) ? pourIn(stack, player, hand, at) : takeOut(stack, player, hand, at);
    }

    private boolean pourIn(ItemStack stack, Player player, net.minecraft.world.InteractionHand hand, @Nullable UnitPort at) {
        FluidStack f = com.simibubi.create.content.fluids.transfer.GenericItemEmptying.emptyItem(level, stack.copy(), true).getFirst();
        if (f.isEmpty()) return false;
        FluidTank t = belongs(f, at != null && at.role() == UnitPort.Role.FUEL);
        if (t == null) t = belongs(f, true);
        boolean whole = this instanceof TowerBlockEntity || sections > 0;
        if (t == null && stack.getItem() instanceof net.minecraft.world.item.BlockItem) return false; // a full tank one wants to put down here
        if (level.isClientSide) return true; // never on the floor
        Component name = f.getHoverName();
        if (t == null) refuse(f, UnitPort.Role.FEED);
        MutableComponent no = t == null ? turnedAway(f, UnitPort.Role.FEED.ordinal()) : !whole ? Component.translatable("tfmgpetro.bucket.build_first")
                : lip() != null ? Component.translatable("tfmgpetro.bucket.door") : !in(t, f) ? Component.translatable("tfmgpetro.bucket.other", t.getFluid().getHoverName(), name)
                : t.getSpace() < f.getAmount() ? Component.translatable("tfmgpetro.bucket.full", name) : null;
        if (no != null) { player.displayClientMessage(no.withStyle(ChatFormatting.YELLOW), true); return true; }
        ItemStack left = stack.copy();
        var done = com.simibubi.create.content.fluids.transfer.GenericItemEmptying.emptyItem(level, left, false);
        t.fill(f, IFluidHandler.FluidAction.EXECUTE);
        give(player, hand, left, done.getSecond());
        level.playSound(null, at == null ? worldPosition : at(at), com.simibubi.create.foundation.fluid.FluidHelper.getEmptySound(f), SoundSource.BLOCKS, 0.7F, 1);
        int want = t == charge ? once() : t.getCapacity(), has = t.getFluidAmount();
        player.displayClientMessage((t == charge && has >= want ? Component.translatable("tfmgpetro.bucket.enough", has / 1000, name) : Component.translatable("tfmgpetro.bucket.in", has / 1000, buckets(want), name)).withStyle(ChatFormatting.GREEN), true);
        changed();
        return true;
    }

    private boolean takeOut(ItemStack stack, Player player, net.minecraft.world.InteractionHand hand, @Nullable UnitPort at) {
        if (!com.simibubi.create.content.fluids.transfer.GenericItemFilling.canItemBeFilled(level, stack)) return false;
        boolean bucket = stack.is(net.minecraft.world.item.Items.BUCKET), out = at != null && gives(at);
        if (!bucket && !out) return false;
        if (level.isClientSide) return true;
        FluidTank t = out ? tank(at) : null;
        int n = t == null || t.isEmpty() ? -1 : com.simibubi.create.content.fluids.transfer.GenericItemFilling.getRequiredAmountForItem(level, stack, t.getFluid().copy());
        MutableComponent no = t == null ? Component.translatable("tfmgpetro.bucket.where") : t.isEmpty() || n > t.getFluidAmount() ? Component.translatable("tfmgpetro.bucket.little") : n <= 0 ? Component.translatable("tfmgpetro.bucket.cannot") : null;
        if (no != null) { player.displayClientMessage(no.withStyle(ChatFormatting.YELLOW), true); return true; }
        FluidStack f = t.getFluid().copy();
        ItemStack left = stack.copy(), full = com.simibubi.create.content.fluids.transfer.GenericItemFilling.fillItem(level, n, left, f.copy());
        t.drain(n, IFluidHandler.FluidAction.EXECUTE);
        give(player, hand, left, full);
        level.playSound(null, at(at), com.simibubi.create.foundation.fluid.FluidHelper.getFillSound(f), SoundSource.BLOCKS, 0.7F, 1);
        player.displayClientMessage(f.getHoverName().copy().withStyle(ChatFormatting.GREEN), true);
        changed();
        return true;
    }

    /** What is left of the stack stays in the hand, the bucket goes there too if there is room. */
    private static void give(Player player, net.minecraft.world.InteractionHand hand, ItemStack left, ItemStack now) {
        if (player.isCreative()) return;
        if (left.isEmpty()) { player.setItemInHand(hand, now); return; }
        player.setItemInHand(hand, left);
        player.getInventory().placeItemBackInInventory(now);
    }

    // ---- the door

    List<BlockPos> doorCells() {
        Site.Way w = Site.way(kind);
        if (w == null || sections == 0) return List.of();
        List<BlockPos> l = new ArrayList<>();
        for (int i = 0; i < w.tall(); i++) l.add(at(new UnitPort(UnitPort.Role.OUT, w.r(), w.u() + i, w.face() == UnitPort.Face.BEHIND ? kind.deep - 1 : 0, w.face(), 0)));
        return l;
    }
    boolean isDoor(BlockPos p) { return door > 0 && doorCells().contains(p); }

    /** A hand on the door. A bar only comes off with a wrench. */
    void knock(BlockPos p, Player player) {
        if (door == 2) {
            player.displayClientMessage(say("is_bolted").withStyle(ChatFormatting.YELLOW), true);
            level.playSound(null, p, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1, 0.7F);
            return;
        }
        door = door == 3 ? 1 : 3;
        level.playSound(null, p, door == 3 ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1, 0.8F);
        leak();
        changed();
    }
    void bolt(BlockPos p, @Nullable Player player) {
        boolean on = door != 2;
        if (door == 3) level.playSound(null, p, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1, 0.8F);
        door = on ? 2 : 1;
        level.playSound(null, p, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1, on ? 0.6F : 0.9F);
        if (player != null) player.displayClientMessage(say(on ? "bolted" : "unbolted").withStyle(on ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
        leak();
        changed();
    }

    /** An open door: its lowest block, which way it opens, and the middle of its sill. */
    public record Lip(BlockPos at, Direction out, Vec3 edge) {}
    @Nullable
    Lip lip() {
        if (door != 3 || doorCells().isEmpty()) return null;
        BlockPos p = doorCells().getFirst();
        Direction out = side(Site.way(kind).face());
        return new Lip(p, out, Vec3.atBottomCenterOf(p).add(out.getStepX() * 0.5, 0, out.getStepZ() * 0.5));
    }
    private FluidStack spill = FluidStack.EMPTY;
    int drop;
    public int drop() { return drop; }
    public boolean pours() { return !spill.isEmpty(); }

    /** An open door lets everything out within seconds, and stops the unit until somebody shuts it and starts it again. */
    void leak() {
        FluidStack was = spill;
        spill = lip() instanceof Lip e && level instanceof net.minecraft.server.level.ServerLevel l ? fire.door(l, e) : FluidStack.EMPTY;
        if (was.isEmpty() != spill.isEmpty()) sendData();
    }

    // ---- taking it down

    /** What it was built from, without the foundation. */
    private List<ItemStack> parts() {
        List<ItemStack> l = new ArrayList<>();
        int shells = open() ? 0 : store + (sections * kind.high + layers) * Site.ring(kind) - (sections + layers > 0 ? 1 : 0); // the foundation stands in for one
        for (int i = 0; i < kit().parts().size(); i++) for (int n = sections + (pieces >> i & 1); n > 0; n -= 64) l.add(new ItemStack(kit().parts().get(i).item(), Math.min(64, n)));
        for (; shells > 0; shells -= 64) l.add(Units.SHELL.toStack(Math.min(64, shells)));
        if (door > 0) l.add(Units.HATCH.toStack());
        for (int n = insides; n > 0; n -= 64) l.add(new ItemStack(Site.piece(kind), Math.min(64, n)));
        return l;
    }

    /** One layer less, from the end; when nothing is left the foundation itself. */
    void giveBack(Player player) {
        java.util.function.Consumer<ItemStack> give = s -> player.getInventory().placeItemBackInInventory(s);
        if (store > 0) { give.accept(Units.SHELL.toStack(Math.min(64, store))); store -= Math.min(64, store); changed(); return; }
        if (sections + layers + pieces == 0 && door + insides > 0) { // the door and what is inside have waited for the part that was missing
            if (door > 0) give.accept(Units.HATCH.toStack());
            if (insides > 0) give.accept(new ItemStack(Site.piece(kind), insides));
            door = insides = 0;
            changed();
            return;
        }
        if (sections == 0 && layers == 0 && pieces == 0) {
            busy = false;
            if (!player.isCreative()) give.accept(Units.of(kind).item().get().getDefaultInstance());
            busy = true;
            for (int y = 0; y < kind.high; y++) for (BlockPos p : layer(0, y, false)) if (mine(level.getBlockState(p))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.destroyBlock(worldPosition, false);
            return;
        }
        if (layers == 0 && pieces == 0) { sections--; layers = kit().walls(); pieces = kit().all(); }
        int top = Integer.SIZE - 1 - Integer.numberOfLeadingZeros(pieces);
        if (pieces != 0 && (layers == 0 || kit().parts().get(top).after() == layers)) {
            pieces &= ~(1 << top);
            give.accept(new ItemStack(kit().parts().get(top).item()));
        } else {
            layers--;
            busy = true;
            for (BlockPos p : layer(sections, layers, false)) if (mine(level.getBlockState(p))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            busy = false;
            give.accept(Units.SHELL.toStack(Site.ring(kind) - (sections + layers == 0 ? 1 : 0)));
        }
        if (open()) refit();
        int most = Site.pieces(kind) * Math.max(1, sections + (layers + pieces > 0 ? 1 : 0));
        if (insides > most) { give.accept(new ItemStack(Site.piece(kind), insides - most)); insides = most; }
        doorsFor = -1;
        changed();
    }

    /** A player breaks a block of it: only the last part comes off, as with a wrench, and what is in it stays. All of it goes with its foundation, sneaking. @return whether the block itself goes */
    boolean broken(BlockPos p, Player player) {
        if (this instanceof TowerBlockEntity || player.isShiftKeyDown() && p.equals(worldPosition)) return true;
        if (level.isClientSide) return false;
        boolean bare = store + sections + layers + pieces + door + insides == 0;
        giveBack(player);
        if (!bare) player.displayClientMessage(say("one_part").withStyle(ChatFormatting.YELLOW), true);
        return false;
    }

    /** Somebody broke a piece of it: everything comes down as what it was made from. */
    void fallApart() {
        if (busy || level.isClientSide) return;
        busy = true;
        UnitIndex.of(level).drop(this);
        for (int s = 0; s <= Math.min(sections, kind.most - 1); s++) for (int y = 0; y < (s < sections || open() && started() ? kind.high : layers); y++) for (BlockPos p : layer(s, y, false)) if (mine(level.getBlockState(p))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        Block.popResource(level, worldPosition, Units.of(kind).item().get().getDefaultInstance());
        for (ItemStack s : parts()) Block.popResource(level, worldPosition, s);
        sections = layers = pieces = store = insides = door = 0;
        if (level.getBlockState(worldPosition).is(getBlockState().getBlock())) level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Only if the server wants it: normally every outlet needs a pump, like everything else of Create. */
    boolean pushes() { return pushing || Config.unitPumps() && (!kind.shaft() || kind == UnitKind.EXPANDER || getSpeed() != 0); }
    /** Whether something that turns already sits where the shaft of a machine facing {@code from} goes: then no green box is wanted. */
    public static boolean driven(net.minecraft.world.level.Level l, BlockPos p, Direction from) {
        BlockState s = l.getBlockState(p);
        return s.getBlock() instanceof com.simibubi.create.content.kinetics.base.IRotate r && r.hasShaftTowards(l, p, s, from.getOpposite());
    }
    /** Where the shaft goes in. */
    public Direction drive() { return facing(); }
    /** Client: SU at 256 RPM, for the goggles. */
    private int needs;
    private float step() { return Math.abs(getSpeed()) / 64 * 0.06F; }

    /** Shells that belts and hoppers brought go up a layer at a time. */
    private void lift() {
        if (sections >= kind.most || this instanceof TowerBlockEntity || open() || layers >= kind.high) return;
        int need = 0;
        for (BlockPos p : layer(sections, layers, true)) if (!loose(level.getBlockState(p))) need++;
        if (store < need) return;
        ItemStack s = Units.SHELL.toStack(need);
        if (build(s, null) == null) { store -= need; setChanged(); }
    }

    /** A unit like this one on a ship that hovers over an empty foundation is lowered onto it, however tall it is. */
    private void fromShip() {
        if (this instanceof TowerBlockEntity || sections + layers + pieces + store > 0 || getSpeed() == 0 || shift != 0) return;
        Vec3 here = worldPosition.getCenter();
        for (UnitBlockEntity u : UnitIndex.of(level).all) {
            if (u == this || u.kind != kind || u.sections <= sections || u.layers > 0 || u.pieces > 0 || u.shift != 0) continue;
            Vec3 there = Ports.where(level, u.worldPosition);
            if (there == null || Math.hypot(there.x - here.x, there.z - here.z) > Config.unitReach() || there.y < here.y - 2 || there.y > here.y + 40) continue;
            int n = u.sections;
            if (!room(sections, n)) continue;
            u.takeOut(0, n);
            u.busy = true;
            UnitIndex.of(level).drop(u);
            for (int i = 0; i < OUTS; i++) out[i].setFluid(u.out[i].getFluid().copy());
            feed.setFluid(u.feed.getFluid().copy());
            cool.setFluid(u.cool.getFluid().copy());
            fuel.setFluid(u.fuel.getFluid().copy());
            charge.setFluid(u.charge.getFluid().copy());
            back.setFluid(u.back.getFluid().copy());
            level.setBlock(u.worldPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            sections = n;
            insides = u.insides;
            door = u.door;
            store = u.store;
            shift = (float) (there.y - here.y);
            sliding = false;
            level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1, 0.5F);
            fillIn(0, n);
            return;
        }
    }

    /** How high the stack stands over the furnace, as the model has it. */
    static final int STACK = 9;
    private int stacked = -1;
    /** The blocks that make the stack solid, over the middle of the row: put where there is air, also for furnaces built before there were any, and moved when it grows. */
    private void stack() {
        if (shift != 0 || sections == 0 && stacked == 0) return;
        Direction right = facing().getCounterClockWise();
        int long_ = sections * kind.wide, a = (long_ - 1) / 2, b = long_ / 2; // one column in the middle, or two halves either side of it
        boolean all = stacked != sections;
        stacked = sections;
        BlockPos base = worldPosition.relative(facing().getOpposite(), kind.deep / 2).above(kind.high);
        for (int r = all ? 0 : a; r <= (all ? (sections + 1) * kind.wide - 1 : b); r++) {
            BlockPos foot = base.relative(right, r);
            if (!has(foot.below()) || !level.isInWorldBounds(foot)) continue; // the next furnace may stand right beside this one
            if (!level.isLoaded(foot)) { if (all) stacked = -1; continue; }
            if (sections == 0 || r != a && r != b) {
                if (level.getBlockState(foot).is(Units.STACK.get())) level.setBlock(foot, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                continue;
            }
            BlockState want = Units.STACK.get().defaultBlockState().setValue(StackBlock.SHIFT, a == b ? 0 : (r == a ? right : right.getOpposite()).get2DDataValue() + 1);
            for (int y = 0; y < STACK; y++) {
                BlockPos p = foot.above(y);
                if (!level.isInWorldBounds(p)) break;
                BlockState is = level.getBlockState(p);
                if (is == want) continue;
                if (!is.isAir() && !is.is(Units.STACK.get()) || !want.canSurvive(level, p)) break;
                level.setBlock(p, want, Block.UPDATE_ALL);
            }
        }
    }

    // ---- every tick

    @Override
    public void tick() {
        super.tick();
        before = shift;
        if (shift != 0) {
            float s = step();
            shift = Math.abs(shift) <= s ? 0 : shift - Math.signum(shift) * s;
            if (shift == 0) {
                sliding = false;
                if (!level.isClientSide) { level.playSound(null, worldPosition, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.5F, 0.5F); changed(); }
            }
        }
        if (level.isClientSide) {
            Units.puff.accept(this);
            fire.show(level);
            float wide = door == 3 ? 1 : 0;
            swung = swing < 0 ? wide : swing;
            swing = swing < 0 ? wide : swing < wide ? Math.min(wide, swing + 0.16F) : Math.max(wide, swing - 0.16F);
            return;
        }
        if (look && !(this instanceof TowerBlockEntity)) { look = false; if (sections < kind.most && ringed()) build(ItemStack.EMPTY, null); }
        if (shift == 0 && store > 0 && level.getGameTime() % 10 == 0) lift();
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) second();
    }

    /** Self-test only. */
    void testSecond() { second(); }
    public void testWork() { second(); }
    public FluidTank[] testTanks() { return new FluidTank[]{feed, out[0], out[1]}; }
    final UnitFire fire = new UnitFire(this);
    public boolean burns() { return fire.burning(); }
    private int doorsFor = -1;

    /** Gives the blocks of its flanges what Create's pipes look for, and tells the pipes when flanges have moved. */
    void doors(List<UnitPort> all) {
        if (portsFor == doorsFor) return;
        doorsFor = portsFor;
        Set<BlockPos> now = new java.util.HashSet<>();
        for (UnitPort p : all) now.add(at(p));
        BlockState part = Units.PART.get().defaultBlockState();
        for (BlockPos p : places(kind, worldPosition, facing(), 0, sections)) {
            BlockState s = level.getBlockState(p);
            if (!s.is(Units.PART.get())) continue;
            boolean door = now.contains(p);
            if (s.getValue(UnitPartBlock.DOOR) != door) {
                if (!door) level.removeBlockEntity(p);
                level.setBlock(p, part.setValue(UnitPartBlock.DOOR, door), Block.UPDATE_ALL);
            }
            if (door) level.invalidateCapabilities(p);
        }
        level.invalidateCapabilities(worldPosition);
    }

    private boolean fresh = true;
    private void second() {
        fromShip();
        if (kind.furnace()) stack();
        List<UnitPort> all = ports();
        if (fresh && !(this instanceof TowerBlockEntity)) for (BlockPos p : places(kind, worldPosition, facing(), 0, Math.min(kind.most, sections + 1))) if (level.isLoaded(p) && mine(level.getBlockState(p))) level.invalidateCapabilities(p); // whoever still holds on to this machine as it was before its chunk was loaded again
        fresh = false;
        doors(all);
        BigPipes.serve(this, all);
        boolean was = runs;
        rate = 0;
        why = Component.empty();
        leak();
        fire.second((net.minecraft.server.level.ServerLevel) level);
        if (fire.burning()) runs = stop("fire");
        else if (!trip.isEmpty()) { relieve(); runs = stop("tripped", Component.translatable("tfmgpetro.unit.trip_" + trip)); }
        else runs = stopped ? stop("held") : work();
        if ((stopped || !trip.isEmpty()) && kind.furnace()) heat = Math.max(0, heat - 1 / 180F);
        warm();
        watch();
        setChanged();
        if (kind == UnitKind.EXPANDER && was != runs) updateGeneratedRotation();
        if (was != runs || Near.anybody(level, worldPosition) || watched()) sendData();
    }
    /** Somebody is at another part of it, too far from here for the usual look round. */
    boolean watched() { return false; }
    /** It was built on or taken apart: what it said is old, and {@link #status} looks for itself until the next second. */
    void tell() { if (!runs) why = Component.empty(); }

    /** Only with the setting: whatever has stood still comes up to its full rate slowly. */
    private void warm() {
        int s = Config.unitStartup();
        if (s == 0 || kind.furnace() || kind == UnitKind.COOLING) ready = 1;
        else ready = Math.clamp(ready + (runs ? 1F / s : -0.2F / s), 0, 1);
    }

    /** Only with the setting: a unit that loses the water it ran with shuts itself down. */
    private void watch() {
        if (!cool.isEmpty() && runs) cooled = true;
        dry = cooled && cool.isEmpty() && !feed.isEmpty() && !stopped && kind != UnitKind.COOLING && !(kind.furnace() && Job.crude(feed.getFluid())) ? dry + 1 : 0;
        if (dry == 0 || !Config.unitTrips() || !trip.isEmpty() || dry < Config.unitTripSeconds()) return;
        trip = "cooling";
        runs = false;
        level.playSound(null, worldPosition, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3, 0.6F);
        sendData();
    }

    /** What is still in it goes to a flare close by, if there is one. Nothing is lost without. */
    private void relieve() {
        if (flare == null || flare.isRemoved()) {
            flare = null;
            if (search++ % 10 == 0) flare = dev.trey.tfmgpetro.flare.FlareRemote.near(level, worldPosition, Config.unitFlareReach());
        }
        if (flare == null) return;
        for (FluidTank t : tanks()) if (t != cool && t != charge && t != fuel && t != back && t.getFluid().is(Job.GAS)) {
            t.drain(flare.fill(t.getFluid().copyWithAmount(Math.min(4000, t.getFluidAmount())), IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
    }
    @Nullable private dev.trey.tfmgpetro.flare.FlareCapBlockEntity flare;
    private int search;

    @Nullable public static UnitBlockEntity of(net.minecraft.world.level.Level level, BlockPos p) { return UnitIndex.of(level).get(p); }

    // ---- from the control room

    public boolean tripped() { return !trip.isEmpty(); }
    /** Built so that what is in it cannot be worked: a tower whose outputs do not fit. */
    public boolean misfit() { return false; }
    public boolean held() { return stopped; }
    public int limit() { return limit; }
    public int rate() { return runs ? rate : 0; }
    public int percent(String what) {
        FluidTank t = switch (what) { case "feed" -> feed; case "cooling" -> cool; case "fuel" -> fuel; default -> null; };
        if (t != null) return (int) (100L * t.getFluidAmount() / t.getCapacity());
        int most = 0;
        for (FluidTank o : out) most = Math.max(most, (int) (100L * o.getFluidAmount() / o.getCapacity()));
        return Math.max(most, (int) (100L * back.getFluidAmount() / back.getCapacity()));
    }
    public int ready() { return Math.round(ready * 100); }

    /** Starting it also takes back a trip. */
    public void hold(boolean on) {
        if (!on) reset();
        if (stopped == on) return;
        stopped = on;
        setChanged();
        sendData();
    }

    public void limit(int percent) {
        limit = Math.clamp(percent, 0, 100);
        setChanged();
        sendData();
    }

    /** @return false if there was nothing to take back */
    public boolean reset() {
        if (trip.isEmpty()) return false;
        trip = "";
        cooled = false;
        dry = 0;
        setChanged();
        sendData();
        return true;
    }

    // ---- power, only for the electrolyzer

    private int power;
    /** FE one mB of water takes. */
    private static double perWater() { return (double) Config.electrolyzerPower() / Config.electrolyzerRate(); }
    private static int powerMost() { return Math.max(1000, Config.electrolyzerPower() * 60); }
    public int powerRoom() { return Math.max(0, powerMost() - power); }
    /** FE per tick of the last second. */
    public double powerUse() { return kind == UnitKind.ELECTROLYZER && runs ? rate * perWater() : 0; }
    public int power(int most, boolean simulate) {
        int n = Math.clamp(most, 0, powerRoom());
        if (!simulate && n > 0) { power += n; setChanged(); }
        return n;
    }

    record Socket(UnitBlockEntity u) implements net.neoforged.neoforge.energy.IEnergyStorage {
        @Override public int receiveEnergy(int n, boolean simulate) { return u.isRemoved() ? 0 : u.power(n, simulate); }
        @Override public int extractEnergy(int n, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return u.power; }
        @Override public int getMaxEnergyStored() { return powerMost(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }

    /** Clicked with an empty hand. */
    void ask(Player player) {
        if (!trip.isEmpty() && player.mayBuild()) { reset(); player.displayClientMessage(Component.translatable("tfmgpetro.unit.reset").withStyle(ChatFormatting.GREEN), true); }
        else player.displayClientMessage(status(), true);
    }

    @Nullable
    Job job() {
        FluidStack f = feed.getFluid();
        if (f.isEmpty()) return null;
        for (Job j : Job.all(level, kind)) if (j.feed().test(f) && j.blocks() <= tall()) return j;
        return null;
    }

    /** What is wrong with how it is built for this feed, null if nothing. */
    @Nullable Component unfit() { return null; }
    /** How hard a split it can do, in blocks of the old columns: three for every tray. */
    int tall() { return Integer.MAX_VALUE; }
    /** What it still lacks before it can work, null if nothing. */
    @Nullable
    Component lacks() {
        if (sections == 0) return layers < kit().walls() ? say("site", layers, kind.high) : say("part_first", missing());
        if (Site.way(kind) == null) return insides < wanted() ? say("no_insides_open", wanted() - insides, new ItemStack(Site.piece(kind)).getHoverName()) : null;
        if (door == 0 && (kind != UnitKind.COOLING || insides < wanted())) return say("no_door"); // those from before they had one go on
        if (door == 3 && insides >= wanted()) return say("open");
        if (insides < wanted()) return say(door == 3 ? "no_insides_door" : "no_insides", wanted() - insides, new ItemStack(Site.piece(kind)).getHoverName());
        return null;
    }
    /** Its rate against that of an ordinary one. */
    double flow(Job j) { return 1; }
    void rated(int n) { rate = n; }
    void hint(Component c) { if (why.getString().isEmpty()) why = c; }

    private boolean stop(String key, Object... with) {
        why = Component.translatable("tfmgpetro.unit." + key, with);
        return false;
    }

    /** @return whether it did something */
    private boolean work() {
        if (lacks() instanceof Component c) { why = c; return false; }
        if (!(this instanceof TowerBlockEntity) && sections < kind.least) return stop("short", sections, kind.least);
        if (this instanceof ElectricBlockEntity e) return e.works();
        Gear gear = Gear.of(kind);
        if (kind.furnace()) burn();
        if (feed.isEmpty()) { why = waits(); return false; }
        if (unfit() instanceof Component c) { why = c; return false; }
        Job j = job();
        if (j == null) {
            int needed = Job.all(level, kind).stream().filter(x -> x.feed().test(feed.getFluid())).mapToInt(Job::blocks).min().orElse(0);
            return needed > 0 ? stop("few_trays", (needed + 2) / 3, tall() / 3) : stop("no_feed");
        }
        double most, water = 0;
        double part = 1;
        FluidStack returns = Job.of("warm_water", 1);
        float turn = testing ? 1 : Math.min(1, Math.abs(getSpeed()) / 256);
        if (gear != null) {
            if (gear.stress() > 0 && turn == 0) return stop("no_rotation");
            if (gear.fills() != null && charge.getFluidAmount() < gear.fill()) return stop("wants_filling", buckets(gear.fill()), Job.of(gear.fills(), 1).getHoverName());
            if (gear.helper() != null && (cool.isEmpty() || !cool.getFluid().is(Job.fluid(gear.helper())) && !(kind == UnitKind.VAPORIZER && cool.getFluid().is(Job.fluid("warm_water"))))) return stop("wants_helper", Job.of(gear.helper(), 1).getHoverName());
            most = gear.rate() * 20 * (gear.stress() > 0 ? turn : 1);
            water = gear.helper() == null ? 0 : gear.ratio();
            returns = gear.back() == null ? FluidStack.EMPTY : Job.of(gear.back(), 1);
        } else switch (kind) {
            case COLUMN -> {
                boolean right = !cool.isEmpty() && j.cold() == cool.getFluid().is(Job.fluid("chilled_coolant"));
                most = Config.unitColumnRate() * 20 * (right ? 1 : 0.4);
                if (right) {
                    water = 1;
                    if (j.cold()) returns = Job.of("tfmg:cooling_fluid", 1);
                } else why = Component.translatable(j.cold() ? "tfmgpetro.unit.wants_cold" : "tfmgpetro.unit.wants_water");
            }
            case QUENCH -> {
                most = Config.unitQuenchRate() * 20;
                boolean tempered = feed.getFluid().is(Job.fluid("tempered_light_charge_gas")) || feed.getFluid().is(Job.fluid("tempered_heavy_charge_gas"));
                water = tempered ? 1 : 2; // the exchanger has taken out the other half
                if (!tempered && charge.getFluidAmount() < CHARGE / 2) { part = 0.8; why = Component.translatable("tfmgpetro.unit.wants_oil"); }
            }
            case FURNACE, BIG_FURNACE -> {
                if (heat < 0.9F) return stop(fuel.isEmpty() ? "no_fuel" : "warming", Math.round(heat * 100));
                boolean oil = Job.crude(feed.getFluid());
                most = Config.unitFurnaceRate() * 20 * sections * kind.fires() * (oil ? Job.HEATS : 1);
                water = oil ? 0 : cool.getFluid().is(Job.fluid("steam")) ? 0.5 : 0.25;
                returns = FluidStack.EMPTY; // it leaves with the gas
            }
            case EXCHANGER -> {
                most = Config.unitExchangerRate() * 20;
                boolean oil = Job.crude(feed.getFluid());
                if (cool.getFluid().is(Job.fluid("steam")) != oil) cool.setFluid(FluidStack.EMPTY); // from the other feed
                if (cool.isEmpty()) return stop(oil ? "wants_steam" : "no_water");
                water = oil ? 0.5 : 0.25;
                returns = FluidStack.EMPTY; // it leaves as steam, or the steam as water
            }
            case COOLING -> {
                if (turn == 0) return stop("no_rotation");
                most = Config.unitCoolingRate() * 20 * sections * turn;
                returns = FluidStack.EMPTY;
            }
            default -> {
                if (turn == 0) return stop("no_rotation");
                charge.setCapacity(filling());
                if (charge.getFluidAmount() < filling()) return stop("no_refrigerant", buckets(filling()));
                boolean best = charge.getFluid().is(Job.fluid("tfmg:propylene")) || charge.getFluid().is(Job.fluid("tfmg:ethylene"));
                most = (kind == UnitKind.TRAIN ? Config.unitTrainRate() * sections : Config.unitChillerRate()) * 20 * turn * (best ? 1 : 0.6);
                water = 2;
            }
        }
        most *= flow(j);
        if (kind.drives()) {
            most *= Config.unitIdle() + (1 - Config.unitIdle()) * turn;
            if (turn == 0) why = Component.translatable(kind.furnace() ? "tfmgpetro.unit.no_fans" : "tfmgpetro.unit.no_pumps");
        }
        most *= limit / 100.0 * (Config.unitStartup() > 0 ? 0.1 + 0.9 * ready : 1);
        if (limit == 0) return stop("held");
        double n = Math.min(most, feed.getFluidAmount());
        if (water > 0) {
            if (gear == null && (cool.isEmpty() || j.cold() != cool.getFluid().is(Job.fluid("chilled_coolant")))) return stop("no_water");
            n = Math.min(n, cool.getFluidAmount() / water);
            if (!returns.isEmpty()) {
                if (!back.isEmpty() && !FluidStack.isSameFluidSameComponents(back.getFluid(), returns)) { if (back.getFluidAmount() > FLUSH) return stop("return_full"); back.setFluid(FluidStack.EMPTY); }
                if (this instanceof TowerBlockEntity) { if (back.getSpace() < 4000) back.drain(4000, IFluidHandler.FluidAction.EXECUTE); } // what nobody leads away boils off
                n = Math.min(n, back.getSpace() / water);
                if (back.getSpace() < 1) return stop("return_full");
            }
        }
        for (int i = 0; i < j.out().size() && i < OUTS; i++) {
            FluidStack o = j.out().get(i);
            if (!out[i].isEmpty() && !FluidStack.isSameFluidSameComponents(out[i].getFluid(), o)) {
                // What is left of another feed is flushed out, or a few drops would stop it for good.
                if (out[i].getFluidAmount() > FLUSH) return stop("full_old", out[i].getFluid().getHoverName());
                out[i].setFluid(FluidStack.EMPTY);
                owed[i] = 0;
            }
            n = Math.min(n, (out[i].getSpace() - owed[i]) * j.amount() / (o.getAmount() * part));
        }
        if (kind == UnitKind.ELECTROLYZER) {
            if (power < perWater()) return stop("no_power");
            n = Math.min(n, power / perWater());
        }
        int take = (int) n;
        if (take <= 0) {
            for (int i = 0; i < j.out().size() && i < OUTS; i++) if (out[i].getSpace() < 20) return stop("full", out[i].getFluid().getHoverName());
            return stop("no_feed");
        }
        fed = feed.getFluid().copyWithAmount(1);
        feed.drain(take, IFluidHandler.FluidAction.EXECUTE);
        if (kind == UnitKind.ELECTROLYZER) power = Math.max(0, power - (int) Math.ceil(take * perWater()));
        if (water > 0) {
            int w = (int) Math.ceil(take * water);
            int got = cool.drain(w, IFluidHandler.FluidAction.EXECUTE).getAmount();
            if (!returns.isEmpty()) {
                owedBack += got;
                int whole = (int) owedBack;
                owedBack -= back.fill(returns.copyWithAmount(whole), IFluidHandler.FluidAction.EXECUTE);
            }
        }
        for (int i = 0; i < j.out().size() && i < OUTS; i++) {
            owed[i] += (double) j.out().get(i).getAmount() * part * take / j.amount();
            int whole = (int) owed[i];
            if (whole > 0) owed[i] -= out[i].fill(j.out().get(i).copyWithAmount(whole), IFluidHandler.FluidAction.EXECUTE);
        }
        rate = take / 20;
        return true;
    }

    /** The gas gives back some of its pressure as rotation. */
    @Override public float getGeneratedSpeed() { return kind == UnitKind.EXPANDER && runs ? convertToDirection(128, facing()) : 0; }
    @Override public float calculateAddedStressCapacity() {
        float c = kind == UnitKind.EXPANDER && runs ? (float) Config.expanderPower() / 128 : 0;
        lastCapacityProvided = c;
        return c;
    }

    /** Warms up in a minute, cools in three. A warm furnace without a feed only idles. */
    private void burn() {
        boolean waiting = feed.isEmpty();
        int wants = Config.unitFurnaceFuel() * 20 * sections * kind.fires() / (waiting && heat >= 1 ? 5 : 1);
        if (limit < 100) wants = Math.max(wants / 5, wants * limit / 100);
        if (cool.getFluid().is(Job.fluid("steam"))) wants = wants * 4 / 5; // it does not have to boil its own
        if (feed.getFluid().is(Job.fluid("preheated_crude_oil"))) wants = wants * 2 / 3; // the exchanger has done a part of the work
        if (fuel.getFluidAmount() >= wants) {
            fuel.drain(wants, IFluidHandler.FluidAction.EXECUTE);
            heat = Math.min(1, heat + 1 / 60F);
        } else heat = Math.max(0, heat - 1 / 180F);
    }

    @Override public float calculateStressApplied() {
        if (this instanceof ElectricBlockEntity) return lastStressApplied = 0; // that is with its shaft
        float s = switch (kind) { case COOLING -> (float) Config.unitCoolingStress() * sections; case FURNACE, BIG_FURNACE -> (float) Config.unitFurnaceStress() * sections * kind.fires(); case CHILLER -> (float) Config.unitChillerStress(); case TRAIN -> (float) Config.unitTrainStress() * sections; case EXCHANGER, EXPANDER -> 0; default -> Gear.of(kind) instanceof Gear g ? (float) g.stress() : 8; };
        lastStressApplied = s;
        return s;
    }

    // ---- fluids

    private static boolean in(FluidTank t, FluidStack f) { return t.isEmpty() || FluidStack.isSameFluidSameComponents(t.getFluid(), f); }

    /** Refrigerant it needs once, every section of a train its own. */
    private int filling() { return kind == UnitKind.TRAIN ? 2 * CHARGE * sections : CHARGE; }

    /** The tank this fluid belongs in, null if it has no use for it. @param behind through its back */
    @Nullable
    FluidTank tankFor(FluidStack f, boolean behind) { return belongs(f, behind) instanceof FluidTank t && in(t, f) ? t : null; }
    /** The same, whatever is in that tank now. */
    @Nullable
    FluidTank belongs(FluidStack f, boolean behind) {
        if (f.isEmpty()) return null;
        boolean plain = f.isComponentsPatchEmpty();
        if (Gear.of(kind) instanceof Gear g) {
            if (g.fills() != null && f.is(Job.fluid(g.fills()))) return charge;
            if (g.helper() != null && plain && (f.is(Job.fluid(g.helper())) || kind == UnitKind.VAPORIZER && f.is(Job.fluid("warm_water")))) return cool;
        }
        if (kind.furnace() && f.is(Job.fluid("steam"))) return cool;
        if (kind == UnitKind.EXCHANGER && plain && (f.is(Job.WATER) || f.is(Job.fluid("steam")))) return feed.isEmpty() || Job.crude(feed.getFluid()) == f.is(Job.fluid("steam")) ? cool : null; // water for hot gas, steam for crude
        if (kind != UnitKind.COOLING && Gear.of(kind) == null && plain && (f.is(Job.WATER) || kind == UnitKind.COLUMN && f.is(Job.fluid("chilled_coolant")))) return cool;
        if (kind == UnitKind.QUENCH && f.is(Job.fluid("pyrolysis_fuel_oil"))) return charge;
        if (kind == UnitKind.TRAIN) charge.setCapacity(filling());
        if (kind == UnitKind.CHILLER || kind == UnitKind.TRAIN) for (String s : new String[]{"tfmg:propane", "tfmg:propylene", "ethane", "tfmg:ethylene"}) if (f.is(Job.fluid(s))) return charge;
        if (kind.furnace() && behind) return f.is(Job.FUEL) ? fuel : null;
        for (Job j : Job.all(level, kind)) if (j.feed().test(f)) return feed;
        return kind.furnace() && f.is(Job.FUEL) ? fuel : null;
    }

    /** How many products there are ports for: as many as the feed makes, or as there still are. */
    private int products() {
        int used = kind == UnitKind.SEPARATOR || kind == UnitKind.AMINE ? 3 : kind == UnitKind.GLYCOL || kind == UnitKind.ELECTROLYZER ? 2 : kind == UnitKind.COLUMN ? 2 : kind == UnitKind.QUENCH || kind.furnace() || kind == UnitKind.EXCHANGER ? 2 : 1;
        for (int i = 0; i < OUTS; i++) if (!out[i].isEmpty()) used = Math.max(used, i + 1);
        Job j = level == null ? null : job();
        return j == null ? used : Math.max(used == 2 && j.out().size() == 1 ? 1 : used, j.out().size());
    }

    private List<UnitPort> ports = List.of();
    private int portsFor = -1;

    public List<UnitPort> ports() {
        if (sections == 0) return List.of();
        int k = level != null && level.isClientSide ? shownProducts : products(), key = sections * 16 + k;
        if (key != portsFor) {
            ports = UnitPort.of(kind, sections, k);
            portsFor = key;
        }
        return ports;
    }
    private int shownProducts = 1;

    public Direction side(UnitPort.Face f) {
        Direction d = facing();
        return switch (f) { case FRONT -> d; case BEHIND -> d.getOpposite(); case RIGHT -> d.getCounterClockWise(); case LEFT -> d.getClockWise(); case TOP -> Direction.UP; };
    }

    public BlockPos at(UnitPort p) { return worldPosition.relative(facing().getCounterClockWise(), kind.left() + p.r()).relative(facing().getOpposite(), p.b()).above(p.u()); }

    @Nullable
    UnitPort port(BlockPos p, @Nullable Direction side) {
        for (UnitPort x : ports()) if (side == null || side(x.face()) == side) if (at(x).equals(p)) return x;
        return null;
    }

    /** How far up a product comes out, for what is tall enough to ask; 0: no matter. */
    int up(int product) { return 0; }

    /** What goes in or comes out there, in words: what is in it now, or what it is for. */
    public Component label(UnitPort p) {
        Component what = tank(p).isEmpty() ? purpose(p) : tank(p).getFluid().getHoverName();
        return Component.translatable(gives(p) ? "tfmgpetro.port.out" : "tfmgpetro.port.in", what);
    }
    private Component purpose(UnitPort p) {
        Gear g = Gear.of(kind);
        Job now = level == null || this instanceof TowerBlockEntity ? null : job(); // what is in it decides
        if (now != null && p.role() == UnitPort.Role.OUT) return p.out() < now.out().size() ? now.out().get(p.out()).getHoverName() : Component.translatable("tfmgpetro.port.nothing");
        if (now != null && kind == UnitKind.EXCHANGER && p.role() == UnitPort.Role.COOL) return Job.of(Job.crude(feed.getFluid()) ? "steam" : "minecraft:water", 1).getHoverName();
        String k = kind.name().toLowerCase(java.util.Locale.ROOT);
        var jobs = level == null ? List.<Job>of() : Job.all(level, kind);
        FluidStack one = switch (p.role()) {
            case OUT -> same(jobs.stream().map(j -> p.out() < j.out().size() ? j.out().get(p.out()) : FluidStack.EMPTY).toList());
            case FEED -> same(jobs.stream().flatMap(j -> j.like().stream()).toList());
            case COOL -> g != null && g.helper() != null ? Job.of(g.helper(), 1) : FluidStack.EMPTY;
            case BACK -> g != null && g.back() != null ? Job.of(g.back(), 1) : Job.of("warm_water", 1);
            case CHARGE -> g != null && g.fills() != null ? Job.of(g.fills(), 1) : FluidStack.EMPTY;
            case FUEL -> FluidStack.EMPTY;
        };
        Component c = !one.isEmpty() ? one.getHoverName() : Component.translatable("tfmgpetro.port." + switch (p.role()) {
            case OUT -> (kind == UnitKind.BIG_FURNACE ? "furnace" : k) + ".out" + p.out();
            case FEED -> (kind == UnitKind.BIG_FURNACE ? "furnace" : k) + ".feed";
            case COOL -> kind.furnace() ? "steam" : kind == UnitKind.EXCHANGER ? "exchanger.cool" : "water";
            case CHARGE -> kind == UnitKind.QUENCH ? "quench_oil" : "refrigerant";
            default -> "fuel";
        });
        return p.role() == UnitPort.Role.CHARGE ? Component.translatable("tfmgpetro.port.once", c) : c;
    }
    /** The one fluid they all are, or nothing. */
    private static FluidStack same(List<FluidStack> l) {
        FluidStack f = l.isEmpty() ? FluidStack.EMPTY : l.getFirst();
        for (FluidStack x : l) if (!FluidStack.isSameFluid(f, x)) return FluidStack.EMPTY;
        return f;
    }

    FluidTank tank(UnitPort p) { return switch (p.role()) { case FEED -> feed; case COOL -> cool; case FUEL -> fuel; case CHARGE -> charge; case BACK -> back; case OUT -> out[Math.min(p.out(), OUTS - 1)]; }; }
    public boolean gives(UnitPort p) { return p.role() == UnitPort.Role.OUT || p.role() == UnitPort.Role.BACK; }

    private static boolean crowns(FluidStack f) {
        for (var e : f.getComponentsPatch().entrySet()) {
            var id = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(e.getKey());
            if (id != null && id.getNamespace().equals("crowns")) return true;
        }
        return false;
    }

    /** One flange: takes only what belongs there, or gives only what comes out there. */
    record Access(UnitBlockEntity u, UnitPort port) implements IFluidHandler {
        private FluidTank tank() { return u.tank(port); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int i) { return tank().getFluid(); }
        @Override public int getTankCapacity(int i) { return tank().getCapacity(); }
        @Override public boolean isFluidValid(int i, FluidStack f) { return !u.gives(port) && u.tankFor(f, port.role() == UnitPort.Role.FUEL) == tank(); }
        @Override public int fill(FluidStack f, FluidAction a) {
            // Hot water of CROWNS is water with a note on it. Only if the owner wants it.
            if (u.kind == UnitKind.COOLING && f.is(Job.WATER) && Config.unitCrowns() && crowns(f)) f = Job.of("warm_water", f.getAmount());
            if (!u.isRemoved() && !f.isEmpty() && !u.gives(port) && u.belongs(f, port.role() == UnitPort.Role.FUEL) != tank()) u.refuse(f, port.role());
            if (u.isRemoved() || !isFluidValid(0, f)) return 0;
            int n = tank().fill(f, a);
            if (n > 0 && a.execute()) u.setChanged();
            return n;
        }
        @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.isSameFluidSameComponents(f, tank().getFluid()) ? drain(f.getAmount(), a) : FluidStack.EMPTY; }
        @Override public FluidStack drain(int n, FluidAction a) {
            FluidStack f = u.isRemoved() || !u.gives(port) ? FluidStack.EMPTY : tank().drain(n, a);
            if (!f.isEmpty() && a.execute()) u.setChanged();
            return f;
        }
    }

    /** The door and what goes in through it, when a hopper brings them: it shuts and bolts behind itself. @return how many are taken */
    private int stock(ItemStack s, boolean simulate) {
        if (sections == 0) return 0;
        boolean hatch = door == 0 && Site.way(kind) != null && s.is(Units.HATCH.get().asItem());
        int n = hatch ? 1 : Site.pieces(kind) > 0 && s.is(Site.piece(kind)) ? Math.clamp(s.getCount(), 0, Math.max(0, wanted() - insides)) : 0;
        if (n > 0 && !simulate) {
            if (hatch) door = 2; else insides += n;
            level.playSound(null, worldPosition, hatch ? SoundEvents.NETHERITE_BLOCK_PLACE : SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1, 0.8F);
            changed();
        }
        return n;
    }

    /** Belts and hoppers bring shells, parts, the door and what goes inside. */
    record Hatch(UnitBlockEntity u) implements IItemHandler {
        // Shells have a slot of their own: with a full stack of them waiting, a hopper would not even offer the part they wait for.
        @Override public int getSlots() { return 2; }
        @Override public ItemStack getStackInSlot(int i) { return i == 0 ? Units.SHELL.toStack(u.store) : ItemStack.EMPTY; }
        @Override public ItemStack insertItem(int i, ItemStack s, boolean simulate) {
            if (u.isRemoved() || s.isEmpty() || s.is(Units.SHELL.get().asItem()) != (i == 0)) return s;
            if (i != 0) return u.needs(s) ? u.install(s, simulate) == null ? s.copyWithCount(s.getCount() - 1) : s : s.copyWithCount(s.getCount() - u.stock(s, simulate));
            if (u.open()) return s;
            int n = Math.min(s.getCount(), Math.min(64, ((u.kind.most - u.sections) * u.kind.high - u.layers) * Site.ring(u.kind)) - u.store);
            if (n <= 0) return s;
            if (!simulate) { u.store += n; u.setChanged(); }
            return s.copyWithCount(s.getCount() - n);
        }
        @Override public ItemStack extractItem(int i, int n, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int i) { return 64; }
        @Override public boolean isItemValid(int i, ItemStack s) { return s.is(Units.SHELL.get().asItem()) ? i == 0 && !u.open() : i == 1 && (u.needs(s) || u.stock(s, true) > 0); }
    }

    // ---- what it says

    void refuse(FluidStack f, UnitPort.Role role) {
        if (level != null && !level.isClientSide && refused.note(level, f, role.ordinal())) { setChanged(); sendData(); }
    }

    private MutableComponent turnedAway(FluidStack f, int how) {
        UnitPort.Role role = UnitPort.Role.values()[how];
        String key = role == UnitPort.Role.FEED ? kind.furnace() ? "crack" : "use" : role == UnitPort.Role.FUEL ? "burn" : "flange";
        return Component.translatable("tfmgpetro.refused." + key, f.getHoverName());
    }

    /** "Natural Gas cannot be cracked", what it takes instead, and for gas at a furnace where that would go. */
    public List<Component> refusal() {
        if (!refused.on(level)) return List.of();
        FluidStack f = refused.what();
        UnitPort.Role role = UnitPort.Role.values()[refused.how()];
        List<Component> l = new ArrayList<>();
        l.add(turnedAway(f, refused.how()).withStyle(ChatFormatting.RED));
        if (role == UnitPort.Role.FEED) {
            List<FluidStack> takes = new ArrayList<>();
            for (Job j : Job.all(level, kind)) for (FluidStack x : j.like()) if (!kind.furnace() || !Job.crude(x)) takes.add(x);
            if (!takes.isEmpty()) l.add(Refused.takes(takes).copy().withStyle(ChatFormatting.GOLD));
            if (kind.furnace() && f.is(Job.FUEL)) l.add(Component.translatable("tfmgpetro.refused.goes_fuel").withStyle(ChatFormatting.GRAY));
        } else if (role == UnitPort.Role.FUEL) l.add(Component.translatable("tfmgpetro.refused.takes_fuel").withStyle(ChatFormatting.GOLD));
        return l;
    }

    /** "In: fluid mB (rate)", also while it has just taken all there was. */
    private Component inLine() {
        FluidStack f = feed.isEmpty() ? fed : feed.getFluid();
        return f.isEmpty() ? Component.translatable("tfmgpetro.goggles.in_none").withStyle(ChatFormatting.GRAY)
                : Component.translatable("tfmgpetro.goggles.in_rate", f.getHoverName(), feed.getFluidAmount(), runs ? rate : 0).withStyle(ChatFormatting.AQUA);
    }

    /** Complete, but with nothing in it. */
    MutableComponent waits() { return Component.translatable("tfmgpetro.unit.no_feed"); }

    public MutableComponent status() {
        if (runs) return Component.translatable("tfmgpetro.unit.runs", rate).withStyle(ChatFormatting.GREEN);
        Component no = why.getString().isEmpty() ? lacks() : why; // just put down, nobody has looked it over yet
        if (no == null && !trip.isEmpty()) no = Component.translatable("tfmgpetro.unit.tripped", Component.translatable("tfmgpetro.unit.trip_" + trip));
        if (no == null && !feed.isEmpty()) no = Component.translatable("tfmgpetro.unit.looks"); // full, it only has not had its turn yet
        return (no == null ? waits() : no.copy()).withStyle(ChatFormatting.YELLOW);
    }

    private static void line(List<Component> t, String key, FluidTank tank) {
        if (!tank.isEmpty()) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.unit." + key).withStyle(ChatFormatting.GRAY)).append(tank.getFluid().getHoverName().copy().withStyle(ChatFormatting.AQUA)).append(Component.literal("  " + tank.getFluidAmount() + " mB").withStyle(ChatFormatting.DARK_GRAY)));
    }

    @Nullable
    Component shaftHint() {
        if (level == null || sections == 0 && !kind.walls()) return null;
        boolean gen = this instanceof ElectricBlockEntity e && e.generator();
        if (!gen && (!kind.shaft() || kind == UnitKind.EXPANDER)) return null;
        Direction d = drive();
        BlockPos front = worldPosition.relative(d).above(gen ? kind.high / 2 : 0);
        if (level.isLoaded(front) && driven(level, front, d)) return null;
        if (gen) {
            BlockPos end = front.relative(d, -kind.deep - 1);
            if (level.isLoaded(end) && driven(level, end, d.getOpposite())) return null;
        }
        String where = gen ? "generator" : kind.walls() ? "tower" : kind.section != null ? "row" : "front";
        return Component.translatable("tfmgpetro.goggles.shaft_" + where).withStyle(ChatFormatting.GOLD);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        boolean all = dev.trey.tfmgpetro.GoggleText.all(sneaking);
        Component shaft = shaftHint();
        boolean chiller = kind == UnitKind.CHILLER || kind == UnitKind.TRAIN;
        boolean fill = chiller && sections > 0 && charge.getFluidAmount() < filling();
        List<Component> no = refusal();
        if ((all || !fill || shaft == null) && (all || no.isEmpty())) t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!all) {
            dev.trey.tfmgpetro.leak.Shown.tell(t, box()); // first, or the short form cuts it off
            if (!no.isEmpty()) for (Component c : no) t.add(Component.literal("     ").append(c));
            else if (fill && !burns() && !tripped() && !held() && lacks() == null)
                t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.goggles.fill", buckets(filling())).withStyle(ChatFormatting.YELLOW)));
            else t.add(Component.literal("     ").append(dev.trey.tfmgpetro.GoggleText.action(status())));
        }
        if (shaft != null) t.add(Component.literal("     ").append(shaft));
        if (fill || all && chiller) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.goggles.propane").withStyle(ChatFormatting.AQUA)));
        if (!all) {
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        details(t, no);
        // one stress line: Create's own once it turns, ours (at 256 RPM) while it stands
        if (!ownStress()) super.addToGoggleTooltip(t, sneaking);
        dev.trey.tfmgpetro.GoggleText.wrap(t);
        return true;
    }
    boolean ownStress() { return needs > 0 && getTheoreticalSpeed() == 0; }
    /** The long box, Create's own numbers left out: a server cannot make those. */
    void details(List<Component> t, List<Component> no) {
        // what goes in comes first, then the cooling, then what comes out
        if (sections > 0 && !(this instanceof ElectricBlockEntity) || this instanceof TowerBlockEntity) {
            t.add(Component.literal("     ").append(inLine()));
            line(t, cool.getFluid().is(Job.fluid("steam")) || kind == UnitKind.VAPORIZER ? "heating" : kind.furnace() || kind == UnitKind.EXCHANGER || kind == UnitKind.ELECTROLYZER ? "water" : "cooling", cool);
            line(t, "fuel", fuel);
            line(t, "charge", charge);
            for (int i = 0; i < OUTS; i++) if (!out[i].isEmpty()) {
                line(t, "out", out[i]);
                int up = up(i);
                if (up > 0) t.set(t.size() - 1, t.getLast().copy().append(Component.translatable("tfmgpetro.unit.up", up).withStyle(ChatFormatting.DARK_GRAY)));
            }
            line(t, "return", back);
        }
        dev.trey.tfmgpetro.GoggleText.wrap(t);
        afterFluids = t.size();
        for (Component c : no) t.add(Component.literal("     ").append(c));
        if (!(this instanceof TowerBlockEntity) && flange(eye.get()) instanceof UnitPort p) t.add(Component.literal("     ").append(label(p).copy().withStyle(gives(p) ? ChatFormatting.AQUA : ChatFormatting.GOLD)));
        if (kind.most > 1 && sections > 0) t.add(Component.literal("     ").append(Component.translatable(kind.tower ? "tfmgpetro.unit.tall" : "tfmgpetro.unit.long", sections, kind.most, kind.tower ? sections * kind.high : sections * kind.wide).withStyle(ChatFormatting.GRAY)));
        if (layers > 0 && sections > 0) t.add(Component.literal("     ").append(say("next", layers, kind.high).withStyle(ChatFormatting.GRAY)));
        if (started() && !free(null).isEmpty() && (sections > 0 || layers < kit().walls())) t.add(Component.literal("     ").append(say(sections > 0 ? "parts_next" : "parts", missing()).withStyle(ChatFormatting.GOLD)));
        if (door == 1) t.add(Component.literal("     ").append(say("loose").withStyle(ChatFormatting.YELLOW)));
        t.add(Component.literal("     ").append(status()));
        dev.trey.tfmgpetro.leak.Shown.tell(t, box());
        if (runs && !why.getString().isEmpty()) t.add(Component.literal("     ").append(why.copy().withStyle(ChatFormatting.YELLOW)));
        if (kind.furnace() && sections > 0) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.unit.heat", Math.round(heat * 100)).withStyle(ChatFormatting.GOLD)));
        if (ownStress()) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.unit.needs", String.format("%,d", needs)).withStyle(ChatFormatting.GRAY)));
        if (limit < 100) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.unit.limit", limit).withStyle(ChatFormatting.GRAY)));
        if (ready < 1) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.unit.ready", ready()).withStyle(ChatFormatting.GOLD)));
        if (!runs && !(this instanceof TowerBlockEntity) && !(this instanceof ElectricBlockEntity) && sections > 0) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.unit.does." + kind.name().toLowerCase(java.util.Locale.ROOT)).withStyle(ChatFormatting.GRAY)));
        if (kind.furnace() && sections > 0 && feed.isEmpty()) recipes(t);
        dev.trey.tfmgpetro.GoggleText.wrap(t);
    }
    /** Before anything is in it: what it makes of what, a line for each feed. */
    private void recipes(List<Component> t) {
        for (Job j : Job.all(level, kind)) {
            if (j.like().isEmpty()) continue;
            MutableComponent c = Component.literal("     ").append(j.like().getFirst().getHoverName().copy().withStyle(ChatFormatting.GOLD)).append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY));
            for (int i = 0; i < j.out().size(); i++) c.append(Component.literal(i > 0 ? ", " : "").withStyle(ChatFormatting.DARK_GRAY)).append(brief(j.out().get(i)).withStyle(ChatFormatting.GRAY));
            t.add(c);
        }
    }
    private static MutableComponent brief(FluidStack f) {
        String key = "tfmgpetro.short." + net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(f.getFluid()).getPath();
        return net.minecraft.locale.Language.getInstance().has(key) ? Component.translatable(key) : f.getHoverName().copy();
    }

    /** Client: what the crosshair is on. */
    public static java.util.function.Supplier<net.minecraft.world.phys.BlockHitResult> eye = () -> null;
    /** The flange one looks straight at. */
    @Nullable
    UnitPort flange(@Nullable net.minecraft.world.phys.BlockHitResult h) { return h == null ? null : port(h.getBlockPos(), h.getDirection()); }

    // ---- saving

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.putInt("Sections", sections);
        t.putInt("Store", store);
        t.putInt("Layers", layers);
        t.putInt("Parts", pieces);
        t.putInt("Insides", insides);
        t.putInt("Hatch", door);
        t.putFloat("Shift", shift);
        t.putBoolean("Sliding", sliding);
        t.putFloat("Heat", heat);
        t.putBoolean("Runs", runs);
        if (kind == UnitKind.ELECTROLYZER) t.putInt("Power", power);
        if (fire.left > 0) { t.putInt("Fire", fire.left); t.putInt("Fuse", fire.fuse); }
        t.putBoolean("Held", stopped);
        t.putBoolean("Cooled", cooled);
        t.putInt("Limit", limit);
        t.putFloat("Ready", ready);
        t.putString("Trip", trip);
        ListTag l = new ListTag();
        for (FluidTank x : tanks()) l.add(x.writeToNBT(r, new CompoundTag()));
        t.put("Tanks", l);
        if (!fed.isEmpty()) t.put("Fed", fed.save(r));
        refused.write(t, r);
        if (client) {
            t.putInt("Rate", rate);
            t.putInt("Needs", Math.round(calculateStressApplied() * 256));
            t.putInt("Drop", drop);
            if (!spill.isEmpty()) t.put("Spill", spill.save(r));
            t.putInt("Products", products());
            t.putString("Why", Component.Serializer.toJson(why, r));
        }
    }

    List<FluidTank> tanks() { List<FluidTank> l = new ArrayList<>(List.of(feed, cool, fuel, charge, back)); l.addAll(List.of(out)); return l; }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        fed = t.contains("Fed") ? FluidStack.parseOptional(r, t.getCompound("Fed")) : FluidStack.EMPTY;
        refused.read(t, r);
        int had = (sections * 100 + layers) * 64 + pieces;
        sections = Math.clamp(t.getInt("Sections"), 0, kind.most);
        store = t.getInt("Store");
        layers = Math.clamp(t.getInt("Layers"), 0, kind.high);
        pieces = t.getInt("Parts") & kit().all();
        insides = t.getInt("Insides");
        door = t.getInt("Hatch");
        // The client moves it by itself; only a new lift comes from the server.
        if (!client || had != (sections * 100 + layers) * 64 + pieces || t.getFloat("Shift") == 0) before = shift = t.getFloat("Shift");
        sliding = t.getBoolean("Sliding");
        heat = t.getFloat("Heat");
        runs = t.getBoolean("Runs");
        power = t.getInt("Power");
        fire.left = t.getInt("Fire");
        fire.fuse = t.getInt("Fuse");
        stopped = t.getBoolean("Held");
        cooled = t.getBoolean("Cooled");
        limit = t.contains("Limit") ? t.getInt("Limit") : 100;
        ready = t.contains("Ready") ? t.getFloat("Ready") : 1;
        trip = t.getString("Trip");
        ListTag l = t.getList("Tanks", Tag.TAG_COMPOUND);
        List<FluidTank> mine = tanks();
        for (int i = 0; i < l.size() && i < mine.size(); i++) mine.get(i).readFromNBT(r, l.getCompound(i));
        if (client) {
            rate = t.getInt("Rate");
            needs = t.getInt("Needs");
            drop = t.getInt("Drop");
            spill = t.contains("Spill") ? FluidStack.parseOptional(r, t.getCompound("Spill")) : FluidStack.EMPTY;
            shownProducts = Math.max(1, t.getInt("Products"));
            var c = Component.Serializer.fromJson(t.getString("Why"), r);
            why = c == null ? Component.empty() : c;
            if (had != (sections * 100 + layers) * 64 + pieces && level != null) { UnitIndex.of(level).put(this); invalidateRenderBoundingBox(); }
        }
    }

    /** For the renderer: changes when a flange comes or goes. */
    public int portsKey() { return (((sections * 16 + shownProducts) * 12 + layers) * 8 + door * 2 + (insides > 0 ? 1 : 0)) * 64 + pieces; }
    static boolean testing;
    /** Self-tests of the way machines push into big pipes, which is off in play: every outlet wants a pump. */
    static boolean pushing;

    /** Ponder only: so many sections, layers (or parts, where there are no walls) of the next one, and what is in it. */
    public void show(int n, int layers, boolean works, float warmth, int products) {
        sections = n;
        this.layers = open() ? 0 : layers;
        pieces = open() ? (1 << layers) - 1 : 0;
        door = n > 0 ? 2 : 0;
        insides = n > 0 ? wanted() : 0;
        shownProducts = products;
        before = shift = 0;
        sliding = false;
        runs = works;
        heat = warmth;
        UnitIndex.of(level).put(this);
        invalidateRenderBoundingBox();
    }
    /** Ponder and pictures. */
    public void piece(int mask) { pieces = mask; }
    public void door(int now) { door = now; }
    public void inside(int now) { insides = now; }

    void seconds(int n) { for (int i = 0; i < n; i++) second(); }
    String look() { return status().getString() + " " + feed.getFluidAmount() + " in, " + java.util.Arrays.stream(out).map(FluidTank::getFluidAmount).toList() + " out, " + back.getFluidAmount() + " back"; }

    /** Pictures: so many sections and layers, the door and whether everything is inside. */
    void raise(int n, int more, int door) {
        if (n > 0) grow(n);
        this.door = n > 0 ? door : 0;
        for (int i = 0; i < more; i++) if (open() || layers >= kind.high) install(new ItemStack(kit().parts().get(free(null).getFirst()).item()), false); else build(Units.SHELL.toStack(64), null);
        changed();
    }

    /** Tests and pictures: all of it at once, with everything inside and the door bolted. */
    public void finish() { grow(1); }
    void feedLayer() { lift(); }
    void stopForTest() { trip = ""; }
    void grow(int n) {
        int from = sections;
        sections = n;
        layers = pieces = 0;
        door = 2;
        insides = wanted();
        fillIn(from, n);
    }
}
