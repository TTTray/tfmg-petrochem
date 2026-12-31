package dev.trey.tfmgpetro.leak;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.tank.TankRemote;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;

/** Everything that ran out of one tank or machine: its holes, one puddle, and one fire on all of it. Works once a second. */
public final class Spill implements Fires.Burning {
    /** mB on one block of ground. */
    static final int DEEP = 400;
    /** @param block the piece of wall it is in */
    public record Hole(BlockPos block, Vec3 at, Direction out, int size) {
        public Hole { size = Math.clamp(size, 1, 4); }
        public double radius() { return 0.13 * Math.sqrt(size); }
        Hole widen(int extra) { return new Hole(block, at, out, size + extra); }
    }
    /** What runs out right now. @param range how far it shoots  @param fall how far down the ground is  @param wide half the width of it */
    public record Jet(Vec3 at, Direction out, float range, float fall, float wide, FluidStack of, boolean burns) {}

    final int id;
    final ServerLevel level;
    BlockPos core;
    final List<Hole> holes = new ArrayList<>();
    // Save in shot order, visit in height order so dry holes need no work.
    private Map<BlockPos, List<Hole>> byHeight;
    private AABB room;
    private List<Jet> jets = List.of(), doors = new ArrayList<>();
    /** Whose fluid it is that lies there, how much, and how much of that burns or goes off. */
    FluidStack of = FluidStack.EMPTY;
    private FluidStack under = FluidStack.EMPTY;
    double amount, fuel, light;
    /** Gas that hangs around a leak. */
    double cloud;
    private boolean wild;
    private long[] from = {};
    /** Seconds it has been burning, 0 if it does not; seconds until its source can light it, or it its source, after somebody put one of them out. */
    private int burning, calm, calmSource;
    private boolean burnedBefore;
    /** Its source went off already. */
    boolean blown;
    private Cells cells;
    private int cellsFor = -1, age, checked;
    boolean changed = true;
    private boolean sendHoles = true, sendJets = true;

    Spill(ServerLevel level, int id, BlockPos core) { this.level = level; this.id = id; this.core = core.immutable(); }

    void holesChanged() { byHeight = null; changed = sendHoles = true; }
    void moved(BlockPos pos) {
        core = pos.immutable();
        holesChanged();
        sendJets = true;
    }

    boolean puncture(Hole hit, int limit) {
        int best = -1;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < holes.size(); i++) {
            Hole h = holes.get(i);
            if (h.out != hit.out) continue;
            double d = h.at.distanceToSqr(hit.at);
            if (d <= h.radius() * h.radius() && d < nearest) { nearest = d; best = i; }
        }
        if (limit == 1 && holes.size() == 1) best = 0;
        if (best >= 0) {
            Hole old = holes.get(best), wider = old.widen(1);
            if (!old.equals(wider)) { holes.set(best, wider); holesChanged(); }
            return false;
        }
        // Keep the new impact at the crosshair. Never trim an old save on load.
        if (holes.size() >= limit) {
            Hole oldest = holes.removeFirst();
            holes.set(0, holes.getFirst().widen(oldest.size));
        }
        holes.add(hit);
        holesChanged();
        return true;
    }

    // ---- what runs in

    void pour(FluidStack f, @Nullable BlockPos to) { pour(f, to, false); }
    private void pour(FluidStack f, @Nullable BlockPos to, boolean stream) {
        if (f.isEmpty()) return;
        if (f.is(Leaks.GAS)) { if (TankRemote.burns(f)) cloud = Math.min(64_000, cloud + f.getAmount()); return; }
        boolean burns = TankRemote.burns(f);
        int layer = Leaks.layer(f), surface = Leaks.layer(of);
        double most = (double) Config.largestPuddle() * DEEP * (wild ? 2.5 : 1);
        // At the area cap incoming oil can still displace water. Never count the water as fuel.
        double n = Math.min(f.getAmount(), Math.max(0, most - (burns ? fuel : amount)));
        if (n > 0) {
            amount = Math.min(most, amount + n);
            if (burns) fuel += n;
            else if (layer > Leaks.layer(under)) under = f.copyWithAmount(1);
            if (TankRemote.explodes(f)) light += n;
        }
        if (layer > surface || stream && layer == surface && !FluidStack.isSameFluidSameComponents(of, f)) {
            of = f.copyWithAmount(1);
            changed = true;
        }
        if (to != null) land(to);
    }
    private void land(BlockPos to) {
        long k = to.asLong();
        for (int i = 0; i < from.length; i++) {
            if (from[i] == k) return;
            if (wild && BlockPos.getX(from[i]) == to.getX() && BlockPos.getZ(from[i]) == to.getZ()) {
                from[i] = k; // crater below an old landing
                cellsFor = -1;
                changed = true;
                return;
            }
        }
        // Keep established landing spots as the head drops. Reserve five more for the burst.
        if (from.length >= (wild ? 13 : 8)) return;
        from = Arrays.copyOf(from, from.length + 1);
        from[from.length - 1] = k;
        cellsFor = -1;
        changed = true;
    }
    /** Retire the jets immediately. The existing fire and spill id survive the blast. */
    void burst() {
        holes.clear();
        holesChanged();
        jets = List.of();
        sendJets = true;
        cellsFor = -1;
    }
    /** After an explosion: all over the place, more than fits. */
    void flood(BlockPos to, FluidStack f) { wild = true; changed = true; cellsFor = -1; pour(f, to, true); }

    /** An open door or a hole. */
    Jet jet(Vec3 at, Direction out, double head, float wide, FluidStack f) {
        double fall = 0;
        BlockPos land = null, in = BlockPos.containing(at.relative(out, 0.3).add(0, 0.01, 0));
        float range = 0.05F;
        if (Cells.below(level, in) instanceof BlockPos q) { land = q; fall = at.y - q.getY(); }
        // as far as the pressure carries it, unless something is in the way
        double wants = out.getAxis().isVertical() ? 0 : Math.min(4, 0.6 * Math.sqrt(Math.max(0, head) * Math.max(0.3, fall)));
        for (double r = 0.5; r <= wants; r += 0.5) {
            BlockPos p = BlockPos.containing(at.add(out.getStepX() * (0.3 + r), 0.01, out.getStepZ() * (0.3 + r)));
            if (!level.isLoaded(p) || !Cells.open(level, p)) break;
            range = (float) r;
            if (p.equals(in)) continue;
            in = p;
            if (Cells.below(level, p) instanceof BlockPos q) { land = q; fall = at.y - q.getY(); }
        }
        pour(f, land, true);
        return new Jet(at, out, range, (float) fall, wide, f.copyWithAmount(1), false);
    }
    void door(Jet j) { if (doors.size() < 4) doors.add(j); }

    // ---- once a second

    /** @return whether there is anything left of it */
    boolean second() {
        if (!level.isLoaded(core)) return true;
        age++;
        List<Jet> now = new ArrayList<>(doors);
        doors.clear();
        if (!Config.leaks()) {
            if (!holes.isEmpty()) { holes.clear(); holesChanged(); }
            cloud = 0;
            if (burning > 0) putOut();
        }
        Source mine = Source.at(level, core);
        if (!holes.isEmpty()) run(mine, now);
        if (!holes.isEmpty() && now.isEmpty() && jets.isEmpty() && amount == 0 && cloud == 0 && burning == 0
                && calm == 0 && calmSource == 0 && !burnedBefore && (mine == null || !mine.fire().burning())) return true;
        List<Jet> before = jets;
        if (Config.leaks()) fires(now, mine); else burnedBefore = false;
        if (burning > 0) now.replaceAll(j -> TankRemote.burns(j.of) ? new Jet(j.at, j.out, j.range, j.fall, j.wide, j.of, true) : j);
        if (!same(before, now)) changed = sendJets = true;
        if (!now.isEmpty() && age % 2 == 0) level.playSound(null, BlockPos.containing(now.getFirst().at), SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.8F, 0.7F);
        jets = now;
        double part = amount <= 0 ? 0 : 1 - Math.min(1, (10 + area() * 2.5) / amount);
        less(part);
        cloud = cloud < 50 ? 0 : cloud * 0.8;
        if (amount <= 0) { of = under = FluidStack.EMPTY; wild = false; if (jets.isEmpty()) from = new long[0]; }
        cells();
        return amount > 0 || cloud > 0 || burning > 0 || !holes.isEmpty() || !jets.isEmpty();
    }
    /** Evaporates or burns off. */
    private void less(double part) {
        amount *= part;
        fuel = Math.min(amount, fuel * part);
        light = Math.min(fuel, light * part);
        if (amount < 60) amount = fuel = light = 0;
    }
    private static boolean same(List<Jet> a, List<Jet> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Jet x = a.get(i), y = b.get(i);
            if (x.burns != y.burns || x.wide != y.wide || x.out != y.out || x.fall != y.fall || x.range != y.range
                    || !x.at.equals(y.at) || !FluidStack.isSameFluidSameComponents(x.of, y.of)) return false;
        }
        return true;
    }

    private record Flow(Hole hole, double head, int mb) {}

    /** One snapshot and one drain per vessel, even when dozens of jets share it. */
    private static final class Drain {
        final Source.Vessel vessel;
        final List<Flow> flows = new ArrayList<>();
        int total;
        Drain(Source.Vessel vessel) { this.vessel = vessel; }
        int left() { return vessel.fluid().getAmount() - total; }
        void add(Hole h) {
            double head = vessel.head(h.at.y);
            int mb = Math.min(left(), (int) (Math.max(20, Config.holeRate() * Math.sqrt(head)) * h.size));
            total += mb;
            flows.add(new Flow(h, head, mb));
        }
    }

    private void run(@Nullable Source mine, List<Jet> now) {
        AABB bounds = mine == null ? null : mine.room();
        // Check ownership again after a rebuild. A tank can split into several smaller tanks.
        if (mine == null || !bounds.equals(room) || byHeight == null || byHeight.size() != 1 || !byHeight.containsKey(mine.core())) {
            room = bounds;
            Map<BlockPos, List<Hole>> groups = new LinkedHashMap<>();
            if (holes.removeIf(h -> {
                if (!level.isLoaded(h.block)) { room = null; return false; } // retry unloaded pieces
                Source owner = Source.at(level, h.block);
                if (owner == null) return true;
                groups.computeIfAbsent(owner.core(), k -> new ArrayList<>()).add(h);
                return false;
            })) holesChanged();
            for (List<Hole> group : groups.values()) group.sort(Comparator.comparingDouble(h -> h.at.y));
            byHeight = groups;
        }
        for (var group : byHeight.entrySet()) {
            Source owner = mine != null && mine.core().equals(group.getKey()) ? mine : Source.at(level, group.getKey());
            if (owner != null) drain(owner, group.getValue(), now);
        }
    }

    private void drain(Source mine, List<Hole> sorted, List<Jet> now) {
        List<Drain> drains = new ArrayList<>();
        for (Source.Vessel v : mine.vessels()) drains.add(new Drain(v));
        for (Hole h : sorted) {
            Drain best = null;
            for (Drain d : drains) if (d.left() > 0 && d.vessel.head(h.at.y) > 0.02 && (best == null || d.left() > best.left())) best = d;
            if (best == null) break;
            if (level.isLoaded(h.block)) best.add(h);
        }
        for (Drain d : drains) if (d.total > 0) {
            FluidStack got = d.vessel.tank().drain(d.vessel.fluid().copyWithAmount(d.total), FluidAction.EXECUTE);
            for (Flow flow : d.flows) {
                if (got.isEmpty()) break;
                Hole h = flow.hole;
                int n = Math.min(flow.mb, got.getAmount());
                now.add(jet(h.at, h.out, flow.head, (float) (0.07 * Math.sqrt(h.size)), got.copyWithAmount(n)));
                got.shrink(n);
            }
        }
    }

    // ---- fire

    private int area() { return amount <= 0 ? 0 : (int) Math.clamp(Math.ceil(Math.min(amount, (double) Config.largestPuddle() * DEEP) / DEEP), 1, Config.largestPuddle()); }
    Cells cells() {
        int n = from.length == 0 ? 0 : area();
        if (cells == null || cellsFor < 0 || n != cellsFor && (Math.abs(n - cellsFor) * 12 >= cellsFor || n == 0) || age - checked >= 10) {
            checked = age;
            if (cellsFor != n) changed = true;
            Cells next = Cells.of(level, from, n, wild);
            if (cells != null && cells.at.size() != next.at.size()) changed = true;
            cells = next;
            cellsFor = n;
            hot = null;
        }
        return cells;
    }
    private AABB hot;
    @Override
    public AABB hot() {
        // Rebuilding the spill cells invalidates the cached bounds.
        var current = cells();
        if (hot != null && !current.at.isEmpty()) return hot;
        AABB a = null;
        for (long c : current.at) { AABB b = new AABB(BlockPos.of(c)); a = a == null ? b : a.minmax(b); }
        if (a != null) return hot = a;
        for (Jet j : jets) { AABB b = new AABB(j.at, j.at).inflate(0.5); a = a == null ? b : a.minmax(b); }
        for (Hole j : holes) { AABB b = new AABB(j.at, j.at).inflate(0.5); a = a == null ? b : a.minmax(b); }
        return a == null ? new AABB(core) : a;
    }
    @Override public boolean burning() { return burning > 0; }
    @Override
    public void putOut() {
        burning = 0;
        calm = 10;
        changed = true;
        level.playSound(null, BlockPos.containing(hot().getCenter()), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2, 0.8F);
    }

    private static boolean feeds(List<Jet> jets) { for (Jet j : jets) if (TankRemote.burns(j.of)) return true; return false; }
    boolean pours() { return !jets.isEmpty(); }
    boolean burnable() { return fuel > 0 || cloud > 0 || feeds(jets); }

    /** One fire on the whole of it. Gas and light fuels go off first. @param quiet the bang was somewhere else */
    boolean light(boolean quiet) {
        if (burning > 0 || !Config.leaks() || !burnable()) return false;
        burning = 1;
        changed = true;
        cells();
        Fires.start(level, this);
        Vec3 c = middle();
        level.playSound(null, c.x, c.y, c.z, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 3, 0.7F);
        clearFlames();
        double bang = light + cloud;
        cloud = 0;
        if (!quiet && bang > 500 && Config.tankExplosions()) {
            less(1 - Math.min(0.5, light / Math.max(1, amount) / 2));
            Leaks.bang(level, c.x, c.y + 0.6, c.z, (float) Math.min(Math.min(5, Config.maxExplosionPower()), 1.5 + Math.sqrt(bang / 1000) / 2));
        }
        return true;
    }
    /** Vanilla flames here would flicker independently of the pool. Leave the surrounding fire alone. */
    void clearFlames() {
        if (fuel > 0) for (long p : cells().at) if (level.isLoaded(BlockPos.of(p)) && level.getBlockState(BlockPos.of(p)).getBlock() instanceof BaseFireBlock) level.removeBlock(BlockPos.of(p), false);
    }
    boolean burningAt(BlockPos p) { return burning > 0 && fuel > 0 && cells != null && cells.set.contains(p.asLong()); }
    private Vec3 middle() { return jets.isEmpty() || !cells().at.isEmpty() ? cells().at.isEmpty() ? hot().getCenter() : Vec3.atBottomCenterOf(BlockPos.of(cells.at.getLong(0))) : jets.getFirst().at; }

    private void fires(List<Jet> now, @Nullable Source mine) {
        boolean feeds = feeds(now), burns = mine != null && mine.fire().burning();
        if (burnedBefore && !burns) calmSource = 10;
        burnedBefore = burns;
        if (calm > 0) calm--;
        if (calmSource > 0) calmSource--;
        if (!burns && burning == 0 && holes.isEmpty() && now.isEmpty()) blown = false;
        if (burning == 0) {
            if (burns && feeds && calm == 0 || burnable() && spark()) { jets = now; light(false); }
            return;
        }
        burning++;
        Fires.keep(level, this);
        jets = now;
        int water = 0;
        for (long c : cells().at) {
            BlockPos p = BlockPos.of(c);
            if (!level.isLoaded(p)) continue;
            BlockState state = level.getBlockState(p);
            if (state.getFluidState().is(FluidTags.WATER)) water++;
            if (fuel > 0 && state.getBlock() instanceof BaseFireBlock) level.removeBlock(p, false);
        }
        if (water > 0 && Fires.hose(level, this, water * 1000, false)) return;
        if (!feeds && fuel <= 0) { putOut(); return; }
        boolean wet = Fires.wet(level, this);
        // Burn the slick first. Water underneath can remain after the last flame.
        double used = Math.min(feeds ? Math.max(0, fuel - 1) : fuel, area() * 14); // keep the film while the jet feeds it
        if (fuel > 0) light *= 1 - used / fuel;
        fuel -= used;
        amount -= used;
        if (fuel == 0 && !under.isEmpty() && TankRemote.burns(of)) { of = under; changed = true; }
        Vec3 c = middle();
        level.playSound(null, c.x, c.y, c.z, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 4, 0.7F);
        if (used > 0 || fuel > 0) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, hot().inflate(0.8, 0.5, 0.8))) if (near(e.getX(), e.getY(), e.getZ())) burn(e);
        for (Jet j : now) if (TankRemote.burns(j.of)) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(j.at, j.at.relative(j.out, 2.5)).inflate(0.5))) burn(e);
        if (!feeds && fuel <= 0) { putOut(); return; }
        if (wet) return;
        if (feeds && mine != null && burning >= 3 && calmSource == 0) mine.light(blown);
        if (burning >= 10 && burning % 5 == 0 && Config.firesSpread())
            Fires.igniteIn(level, hot().inflate(4, 2, 4), feeds || mine == null ? this : mine.fire()); // a shut door keeps its own fire out
        if (fuel > 0 && Config.tankFires() == Config.TankFires.FULL && burning % 3 == 0 && !cells().at.isEmpty()) {
            BlockPos p = BlockPos.of(cells.at.getLong(level.random.nextInt(cells.at.size()))).offset(level.random.nextInt(5) - 2, level.random.nextInt(2), level.random.nextInt(5) - 2);
            if (level.isLoaded(p) && level.isEmptyBlock(p) && !cells.set.contains(p.asLong()) && BaseFireBlock.canBePlacedAt(level, p, Direction.UP)) level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
        }
    }
    private void burn(LivingEntity e) { e.igniteForSeconds(4); e.hurt(level.damageSources().inFire(), 3); }
    /** In it, or right at its edge. */
    private boolean near(double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy >= -1; dy--) if (cells().set.contains(p.set(x + dx * 0.6, y + 0.1 + dy, z + dz * 0.6).asLong())) return true;
        return false;
    }

    /** Any flame at it lights it: a fire, lava, a campfire, a player who burns. */
    private boolean spark() {
        for (long c : cells().at) if (flame(level, BlockPos.of(c))) return true;
        for (long c : cells.edge) if (flame(level, BlockPos.of(c))) return true;
        if (cells.at.isEmpty()) for (Jet j : jets) if (flame(level, BlockPos.containing(j.at.relative(j.out, 0.5)))) return true;
        for (Player p : level.players()) if (p.isOnFire() && hot().inflate(0.5).intersects(p.getBoundingBox())) return true;
        return false;
    }
    static boolean flame(Level l, BlockPos p) {
        if (!l.isLoaded(p)) return false;
        BlockState s = l.getBlockState(p);
        return s.getBlock() instanceof BaseFireBlock || s.getFluidState().is(FluidTags.LAVA) || CampfireBlock.isLitCampfire(s);
    }

    // ---- saved and sent

    /** Saves and new chunk watchers always get a full snapshot. A missing list in an update means unchanged. */
    CompoundTag write(HolderLookup.Provider r, boolean client) { return write(r, client, false); }

    CompoundTag update(HolderLookup.Provider r) {
        CompoundTag data = write(r, true, true);
        changed = sendHoles = sendJets = false;
        return data;
    }

    private CompoundTag write(HolderLookup.Provider r, boolean client, boolean delta) {
        CompoundTag t = new CompoundTag();
        t.putInt("Id", id);
        t.putLong("Core", core.asLong());
        t.put("Of", of.saveOptional(r));
        t.putDouble("Amount", amount);
        t.putBoolean("Wild", wild);
        t.putLongArray("From", from);
        t.putInt("Burning", burning);
        if (!delta || sendHoles) {
            ListTag l = new ListTag();
            for (Hole h : holes) {
                CompoundTag x = new CompoundTag();
                x.putLong("Block", h.block.asLong());
                at(x, h.at, h.out);
                if (h.size > 1) x.putInt("Size", h.size);
                l.add(x);
            }
            t.put("Holes", l);
        }
        if (!client) {
            if (!under.isEmpty()) t.put("Under", under.save(r));
            t.putDouble("Fuel", fuel);
            t.putDouble("Light", light);
            t.putBoolean("Blown", blown);
            return t;
        }
        t.putInt("Area", from.length == 0 ? 0 : cells().at.size());
        t.putBoolean("GroundFire", burning > 0 && fuel > 0);
        if (delta && !sendJets) return t;
        ListTag l = new ListTag();
        for (Jet j : jets) { CompoundTag x = new CompoundTag(); at(x, j.at, j.out); x.putFloat("Range", j.range); x.putFloat("Fall", j.fall); x.putFloat("Wide", j.wide); x.put("Of", j.of.saveOptional(r)); x.putBoolean("Burns", j.burns); l.add(x); }
        t.put("Jets", l);
        return t;
    }
    private static void at(CompoundTag t, Vec3 v, Direction d) { t.putDouble("X", v.x); t.putDouble("Y", v.y); t.putDouble("Z", v.z); t.putByte("Out", (byte) d.get3DDataValue()); }
    static Vec3 at(CompoundTag t) { return new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z")); }
    static Direction out(CompoundTag t) { return Direction.from3DDataValue(t.getByte("Out")); }
    static List<Hole> holes(CompoundTag t) {
        List<Hole> l = new ArrayList<>();
        for (Tag x : t.getList("Holes", Tag.TAG_COMPOUND)) {
            CompoundTag h = (CompoundTag) x;
            l.add(new Hole(BlockPos.of(h.getLong("Block")), at(h), out(h), h.contains("Size") ? h.getInt("Size") : 1));
        }
        return l;
    }
    static Spill read(ServerLevel level, CompoundTag t, HolderLookup.Provider r) {
        Spill s = new Spill(level, t.getInt("Id"), BlockPos.of(t.getLong("Core")));
        s.of = FluidStack.parseOptional(r, t.getCompound("Of"));
        s.under = t.contains("Under") ? FluidStack.parseOptional(r, t.getCompound("Under")) : TankRemote.burns(s.of) ? FluidStack.EMPTY : s.of;
        s.amount = t.getDouble("Amount");
        s.fuel = t.getDouble("Fuel");
        s.light = t.getDouble("Light");
        s.wild = t.getBoolean("Wild");
        s.blown = t.getBoolean("Blown");
        s.from = t.getLongArray("From");
        s.burning = t.getInt("Burning");
        s.holes.addAll(holes(t));
        return s;
    }

    public List<Hole> holes() { return holes; }
    public List<Jet> jets() { return jets; }
    public FluidStack surface() { return of; }
    public double amount() { return amount; }
    public int size() { return cells().at.size(); }
    public Cells ground() { return cells(); }
}
