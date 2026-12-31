package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.leak.Flames;
import dev.trey.tfmgpetro.leak.Leaks;
import dev.trey.tfmgpetro.leak.Shots;
import dev.trey.tfmgpetro.leak.Shown;
import dev.trey.tfmgpetro.leak.Slick;
import dev.trey.tfmgpetro.leak.Source;
import dev.trey.tfmgpetro.leak.Spill;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.LargeTanks;
import dev.trey.tfmgpetro.tank.TankBox;
import dev.trey.tfmgpetro.tank.TankBuilder;
import dev.trey.tfmgpetro.tank.TankIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.UUID;
import java.util.function.BiConsumer;

/** Holes, spills and burning puddles, played with real arrows, doors, flint and steel, and tanks set block by block. */
final class LeakSelfTest {
    private static ServerLevel l;
    private static FakePlayer p;

    private static FluidStack fluid(String id, int n) { return new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)), n); }
    private static LargeTankBlockEntity tank(BlockPos at, int w, int h, String fluid, int percent) {
        for (BlockPos q : new TankBox(at.getX(), at.getY(), at.getZ(), w, h, w).cells()) l.setBlock(q, LargeTanks.TANK.get().defaultBlockState(), 3);
        TankBuilder.of(l).endOfTick();
        LargeTankBlockEntity t = TankIndex.of(l).get(at);
        if (percent > 0) t.fill(fluid(fluid, (int) (t.getTankCapacity(0) / 100L * percent)), FluidAction.EXECUTE);
        return t;
    }
    /** As the level ticks it. */
    @SuppressWarnings("unchecked")
    private static void ticks(LargeTankBlockEntity t, int n) {
        var ticker = (BlockEntityTicker<LargeTankBlockEntity>) ((EntityBlock) t.getBlockState().getBlock()).getTicker(l, t.getBlockState(), t.getType());
        for (int i = 0; i < n && !t.isRemoved(); i++) ticker.tick(l, t.getBlockPos(), t.getBlockState(), t);
    }
    /** An arrow flies until it hits something. */
    private static Arrow arrow(LivingEntity who, Vec3 from, Vec3 to, boolean burning) {
        Arrow a = new Arrow(l, who, Items.ARROW.getDefaultInstance(), null);
        return fly(a, from, to, burning);
    }
    private static <T extends Projectile> T fly(T a, Vec3 from, Vec3 to, boolean burning) {
        a.setPos(from);
        if (burning) a.igniteForSeconds(100);
        Vec3 d = to.subtract(from);
        a.shoot(d.x, d.y, d.z, 2, 0);
        for (int i = 0; i < 40 && !a.isRemoved() && (i < 2 || a.getDeltaMovement().lengthSqr() > 0.01); i++) a.tick();
        a.discard();
        return a;
    }
    private static void click(BlockPos at, Direction side, Vec3 where, ItemStack with) {
        p.setItemInHand(InteractionHand.MAIN_HAND, with);
        p.gameMode.useItemOn(p, l, with, InteractionHand.MAIN_HAND, new BlockHitResult(where, side, at, false));
    }
    private static void click(BlockPos at, Direction side, ItemStack with) { click(at, side, at.getCenter().relative(side, 0.5), with); }
    private static Spill spill(LargeTankBlockEntity t) { return Leaks.testAt(l, Source.at(l, t.getBlockPos())); }
    private static int count(BlockPos at, int w, int h) { int n = 0; for (BlockPos q : new TankBox(at.getX(), at.getY(), at.getZ(), w, h, w).cells()) if (LargeTanks.isTank(l.getBlockState(q))) n++; return n; }
    private static void clear(BlockPos o) {
        Leaks.testClear(l);
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-24, 0, -24), o.offset(24, 20, 24))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-24, -3, -24), o.offset(24, -1, 24))) l.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
        TankBuilder.of(l).endOfTick();
        Leaks.testClear(l);
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60)).forEach(Entity::discard);
    }
    private static ItemStack plates(int n) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("tfmg:heavy_plate")), n); }

    static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        l = level;
        p = new FakePlayer(l, new GameProfile(new UUID(7, 8), "Archer"));
        BlockPos o = new BlockPos(1800, 80, 400);
        BlockPos away = o.east(4096);
        if (!l.isLoaded(away)) check.accept("leaks: an old landing in an unloaded chunk stays unloaded", dev.trey.tfmgpetro.leak.Cells.of(l, new long[]{away.asLong()}, 1, true).at.isEmpty() && !l.isLoaded(away));
        for (int x = -48; x <= 48; x += 16) for (int z = -48; z <= 48; z += 16) l.getChunk(o.offset(x, 0, z));
        p.setPos(o.getX() + 0.5, o.getY() + 5, o.getZ() - 20);
        var was = Config.tankFires();
        int limit = Config.holesPerMachine();
        try {
            Config.HOLES.set(Config.HOLES.getDefault());
            check.accept("leak: the new default allows 64 holes", Config.holesPerMachine() == 64);
            check.accept("leak: what a server had chosen for holes stays, only the old 6 becomes 64", Config.holesByDefault(null) == 64 && Config.holesByDefault("  holesPerMachine = 6\n") == 64 && Config.holesByDefault("\tholesPerMachine = 0\n") == 0 && Config.holesByDefault("holesPerMachine = 20") == 20);
            arrows(o, check); many(o, check); chances(o, check); doors(o, check); beside(o, check); bangs(o, check); mods(o, check);
        } finally { Config.HOLES.set(limit); Config.setTankFires(Config.TankFires.OFF); clear(o); Config.setTankFires(was); }
    }

    private static void arrows(BlockPos o, BiConsumer<String, Boolean> check) {
        clear(o);
        BlockPos at = o.offset(-2, 0, -2);
        LargeTankBlockEntity t = tank(at, 5, 6, "tfmg:diesel", 100);
        int full = t.fluid().getAmount();
        Vec3 from = new Vec3(o.getX() + 0.5, o.getY() + 1.6, o.getZ() - 10), to = new Vec3(o.getX() + 0.5, o.getY() + 1.6, o.getZ());
        var skeleton = EntityType.SKELETON.create(l);
        skeleton.setPos(from);

        Config.setTankFires(Config.TankFires.OFF);
        arrow(p, from, to, true);
        l.setBlock(o.offset(0, 0, -3), Blocks.FIRE.defaultBlockState(), 3);
        Leaks.testBeside(l);
        check.accept("leak: OFF: a burning arrow and a fire beside it do nothing to a tank, and nothing is kept in mind", !t.burning() && Leaks.testCount(l) == 0 && t.fluid().getAmount() == full);
        l.removeBlock(o.offset(0, 0, -3), false);

        Config.setTankFires(Config.TankFires.SAFE);
        arrow(p, from, to, true);
        boolean lit = t.burning();
        t.putOut();
        check.accept("leak: SAFE: the arrow lights the tank and leaves no hole", lit && Leaks.testCount(l) == 0);

        Config.setTankFires(Config.TankFires.LEAKS);
        arrow(skeleton, from, to, true);
        boolean mob = t.burning() || Leaks.testCount(l) > 0;
        arrow(p, from, to, false);
        check.accept("leak: mobs do nothing, a plain player arrow punctures without igniting", !mob && !t.burning() && spill(t) != null && spill(t).holes().size() == 1);
        Leaks.testClear(l);

        arrow(p, from, to, true);
        Spill s = spill(t);
        boolean hole = s != null && s.holes().size() == 1 && Math.abs(s.holes().getFirst().at().y - to.y) < 0.6 && s.holes().getFirst().out() == Direction.NORTH;
        Leaks.testSeconds(l, 2);
        int small = s == null ? 0 : s.size();
        boolean jet = s != null && s.burning() && s.jets().size() == 1 && s.jets().getFirst().burns() && s.jets().getFirst().range() >= 0.5;
        Leaks.testSeconds(l, 20);
        ticks(t, 200);
        check.accept("leak: LEAKS: a player's burning arrow makes a hole, a burning jet and a burning puddle that grows (" + small + " to " + (s == null ? 0 : s.size()) + " blocks), and diesel does not go off", hole && jet && t.burning() && t.extras().fuse() == 0 && s.size() > small && count(at, 5, 6) == 150);
        if (s == null) return;

        steady(s, check);

        // it hurts whoever stands in it
        var cow = EntityType.COW.create(l);
        cow.setPos(BlockPos.of(s.ground().at.getLong(0)).getBottomCenter());
        l.addFreshEntity(cow);
        float health = cow.getHealth();
        Leaks.testSeconds(l, 1);
        check.accept("leak: the burning puddle hurts and lights what stands in it", cow.isOnFire() && cow.getHealth() < health);
        cow.discard();

        // patched, but only once it is out
        Vec3 h = s.holes().getFirst().at();
        ItemStack plates = plates(3);
        click(BlockPos.containing(h.x, h.y, h.z + 0.5), Direction.NORTH, h, plates);
        boolean no = s.holes().size() == 1 && plates.getCount() == 3;
        BlockPos wet = BlockPos.of(s.ground().at.getLong(Math.min(2, s.size() - 1)));
        l.setBlock(wet, Blocks.WATER.defaultBlockState(), 3);
        for (int i = 0; i < 20 && s.burning(); i++) Leaks.testSeconds(l, 1);
        boolean out = !s.burning();
        l.setBlock(wet, Blocks.AIR.defaultBlockState(), 3);
        click(at, Direction.WEST, new ItemStack(Items.WATER_BUCKET));
        out &= !t.burning();
        Leaks.testSeconds(l, 1);
        int before = t.fluid().getAmount();
        Leaks.testSeconds(l, 1);
        int high = before - t.fluid().getAmount();
        click(BlockPos.containing(h.x, h.y, h.z + 0.5), Direction.NORTH, h, plates);
        before = t.fluid().getAmount();
        Leaks.testSeconds(l, 3);
        check.accept("leak: water puts puddle and tank out, then a Heavy Plate closes the hole, not before: " + no + out + " " + s.holes().size() + ", " + plates.getCount() + " plates left", no && out && s.holes().isEmpty() && plates.getCount() == 2 && t.fluid().getAmount() == before && s.jets().isEmpty());

        // a puddle below a tank that cannot burn itself
        clear(o);
        t = tank(at, 5, 6, "minecraft:water", 100);
        Leaks.lost(l, t.hot(), at.offset(2, 0, 0), fluid("tfmg:diesel", 8000), false);
        Leaks.testSeconds(l, 1);
        s = spill(t);
        boolean cold = s != null && !s.burning();
        arrow(p, from, to, true);
        check.accept("leak: a burning arrow into the wall above a puddle lights the puddle, also when the tank holds water", cold && s.burning() && !t.burning());

        // the rate goes by what is above the hole
        clear(o);
        t = tank(at, 5, 6, "minecraft:water", 100);
        Leaks.tear(l, Source.at(l, at), at.offset(4, 1, 2), Direction.EAST);
        int a = drained(t);
        t.drain((int) (t.getTankCapacity(0) * 0.6), FluidAction.EXECUTE);
        int b = drained(t);
        t.drain((int) (t.getTankCapacity(0) * 0.2), FluidAction.EXECUTE);
        int c = drained(t);
        check.accept("leak: a full tank leaks harder than a low one, and not at all below the hole: " + high + ", " + a + ", " + b + ", " + c + " mB a second", high > 0 && a > b && b > 0 && c == 0);
        for (Direction side : Direction.Plane.HORIZONTAL) for (BlockPos piece : t.box().layerInside(side).cells())
            Leaks.tear(l, Source.at(l, at), piece, side);
        long now = System.nanoTime();
        t.fill(fluid("minecraft:water", 9_000_000), FluidAction.EXECUTE);
        Leaks.testSeconds(l, 200);
        TfmgPetro.LOG.info("[tfmgpetro selftest] leak: {} us a second for {} holes and a puddle of {} blocks", (System.nanoTime() - now) / 200_000, spill(t).holes().size(), spill(t).size());
        check.accept("leak: one spill at the configured limit", spill(t).holes().size() == Config.holesPerMachine() && Leaks.testCount(l) == 1);
        // the piece of wall with a hole in it is taken out
        for (BlockPos q : new TankBox(at.getX(), at.getY(), at.getZ(), 5, 6, 5).cells()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        TankBuilder.of(l).endOfTick();
        int n = 0;
        while (Leaks.testCount(l) > 0 && n < 3000) { Leaks.testSeconds(l, 1); n++; }
        check.accept("leak: without the tank only a puddle is left, and that dries up after " + n + " s", n > 60 && n < 3000);
    }
    /** Ten arrows across a five-block wall, including the glass. All arrive in the same server tick. */
    private static void row(BlockPos at, int i) {
        Vec3 hit = Vec3.atLowerCornerOf(at).add(0.30 + 0.44 * (i % 10), 0.5 + i / 10, 0);
        arrow(p, hit.add(0, 0, -1.5), hit.add(0, 0, 0.5), false);
    }

    private static void many(BlockPos o, BiConsumer<String, Boolean> check) {
        clear(o);
        Config.setTankFires(Config.TankFires.LEAKS);
        BlockPos at = o.offset(-2, 0, -2);
        LargeTankBlockEntity t = tank(at, 5, 7, "minecraft:water", 0);
        for (int i = 0; i < 40; i++) row(at, i);
        Leaks.testSeconds(l, 2);
        Spill s = spill(t);
        check.accept("leak: 40 arrows leave 40 dry holes including the window", s != null && s.holes().size() == 40
                && s.jets().isEmpty() && s.amount() == 0 && Leaks.testCount(l) == 1 && t.hasWindows()
                && s.holes().stream().anyMatch(h -> h.block().equals(at.east(2)) && Math.abs(h.at().x - at.getX() - 2.5) < 0.01));
        if (s == null || s.holes().size() != 40) return;
        t.fill(fluid("minecraft:water", t.getTankCapacity(0)), FluidAction.EXECUTE);
        int small = drained(t);
        boolean all = s.jets().size() == 40;
        t.fill(fluid("minecraft:water", small), FluidAction.EXECUTE);
        row(at, 5);
        int big = drained(t);
        Spill.Hole torn = s.holes().get(5);
        check.accept("leak: refilling starts 40 streams, another arrow widens one and drains more", all && s.holes().size() == 40
                && torn.size() == 2 && big > small && s.jets().stream().anyMatch(j -> j.at().equals(torn.at()) && j.wide() > 0.07F));
        check.accept("leak: new watchers see holes and jets, a puddle update resends neither", !s.jets().isEmpty() && Shown.testSync(s));
        var saved = Leaks.testSaved(l);
        check.accept("leak: all 40 positions and sizes survive save and load", !saved.isEmpty() && Leaks.testRead(l, saved).holes().equals(s.holes()));
        if (!saved.isEmpty()) {
            var old = saved.getList("All", 10).getCompound(0).getList("Holes", 10);
            while (old.size() > 6) old.remove(old.size() - 1);
            for (int i = 0; i < 6; i++) old.getCompound(i).remove("Size");
            var read = Leaks.testRead(l, saved).holes();
            check.accept("leak: a six-hole save without sizes loads at original width", read.size() == 6 && read.stream().allMatch(h -> h.size() == 1) && read.get(5).at().equals(torn.at()));
        }
        for (int i = 0; i < 6; i++) row(at, 5);
        ItemStack plates = plates(2);
        boolean capped = s.holes().get(5).size() == 4;
        click(torn.block(), torn.out(), torn.at(), plates);
        check.accept("leak: even the largest tear takes one steel plate", capped && plates.getCount() == 1 && s.holes().size() == 39
                && s.holes().stream().noneMatch(h -> h.at().equals(torn.at())));
        Vec3 roof = at.offset(2, 7, 2).getBottomCenter();
        arrow(p, roof.add(0, 1.5, 0), roof.add(0, -1, 0), false);
        Leaks.testSeconds(l, 1);
        check.accept("leak: a roof hit leaves a dry patchable hole", s.holes().size() == 40 && s.holes().getLast().out() == Direction.UP && s.jets().size() == 39);
        for (int i = 40; i < 64; i++) row(at, i);
        Spill.Hole second = s.holes().get(1);
        row(at, 64);
        check.accept("leak: shot 65 merges the two oldest and hits its own spot", s.holes().size() == 64 && s.holes().getFirst().at().equals(second.at())
                && s.holes().getFirst().size() == 2 && s.holes().getLast().block().equals(at.offset(2, 6, 0)) && Leaks.testCount(l) == 1);

        clear(o);
        BlockPos bottom = o.above(3);
        LargeTankBlockEntity smallTank = tank(bottom, 1, 1, "minecraft:water", 4);
        for (int i = 0; i < 16; i++) {
            Vec3 hit = Vec3.atLowerCornerOf(bottom).add(0.14 + i % 4 * 0.24, 0, 0.14 + i / 4 * 0.24);
            arrow(p, hit.add(0, -1.5, 0), hit.add(0, 0.5, 0), false);
        }
        int had = smallTank.fluid().getAmount(), out = drained(smallTank);
        s = spill(smallTank);
        check.accept("leak: 16 holes underneath share the last " + had + " mB, drained " + out, s != null && s.holes().size() == 16
                && out > 0 && out <= had && s.amount() > 0 && s.amount() <= out && s.jets().getFirst().out() == Direction.DOWN);

        clear(o);
        TowerBlockEntity tower = TowerBlockEntity.raise(l, o, 5, 12, 3, false);
        tower.feed.setFluid(fluid("minecraft:water", 200));
        for (int i = 1; i <= 12; i++) {
            Vec3 hit = o.offset(2, i, 0).getCenter();
            arrow(p, hit.add(0, 0, -1.8), hit, false);
        }
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, tower.fire);
        check.accept("leak: 12 tower holes share at most the 200 mB left", s != null && s.holes().size() == 12 && tower.feed.isEmpty()
                && s.amount() > 0 && s.amount() <= 200 && Leaks.testCount(l) == 1);
        Leaks.testSeconds(l, 1);
        check.accept("leak: an empty tower has holes but no jets", s != null && s.holes().size() == 12 && s.jets().isEmpty());

        clear(o);
        UnitBlockEntity furnace = UnitSelfTest.put(l, UnitKind.FURNACE, o, Direction.SOUTH, 1);
        Vec3 front = new Vec3(furnace.box().getCenter().x, o.getY() + 1.5, furnace.box().maxZ);
        for (int i = 0; i < 2; i++) arrow(p, front.add(0, 0, 1.5), front.add(0, 0, -1), false);
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, furnace.fire);
        check.accept("leak: two shots into the same empty machine wall widen one hole", s != null && s.holes().size() == 1 && s.holes().getFirst().size() == 2 && s.jets().isEmpty());
    }

    private static void steady(Spill s, BiConsumer<String, Boolean> check) {
        int count = s.size();
        var cells = s.ground();
        float[] mesh = Slick.mesh(cells, count, BlockPos.of(cells.at.getLong(0)));
        boolean rim = false, deep = false, soft = false;
        for (int i = 6; i < mesh.length; i += Slick.STRIDE) {
            rim |= mesh[i] == 0;
            deep |= mesh[i] > 0.85F;
            soft |= mesh[i] > 0 && mesh[i] < 0.7F;
        }
        check.accept("leak 147: transparent rim, feathered edge and dense center", rim && deep && soft);
        Flames flames = new Flames();
        flames.update(cells, count / 2, true, false, s.jets());
        for (int i = 0; i < 32; i++) flames.tick();
        var old = java.util.List.copyOf(flames.all);
        flames.update(cells, count, true, false, s.jets());
        flames.tick();
        boolean kept = old.size() > 1 && flames.all.containsAll(old);
        for (var f : old) kept &= f.height(0) > 0 && Math.abs(f.height(1) - f.height(0)) < 0.36F;
        for (int i = 0; i < 32; i++) flames.tick();
        flames.update(cells, count, true, false, s.jets());
        flames.tick();
        for (var f : old) kept &= flames.all.contains(f) && f.height(0) == f.height(1);
        flames.update(cells, count, true, false, java.util.List.of());
        flames.tick();
        check.accept("leak 158: growing diesel keeps its feet and eases the old jet out", kept && old.stream().anyMatch(f -> f.out != null && f.height(1) < f.height(0)));
        flames.update(cells, 0, false, false, java.util.List.of());
        for (int i = 0; i < 32; i++) flames.tick();
        check.accept("leak 158: flames retire when the fuel is gone", flames.all.isEmpty());
    }

    /** Exercise the cannon callback with a player projectile even without CBC installed. */
    private static void chances(BlockPos o, BiConsumer<String, Boolean> check) {
        clear(o);
        Config.setTankFires(Config.TankFires.LEAKS);
        BlockPos at = o.offset(-2, 0, -2);
        LargeTankBlockEntity t = tank(at, 5, 6, "tfmg:diesel", 100);
        Vec3 to = o.above().getCenter(), from = to.add(0, 0, -10);
        Arrow round = new Arrow(l, p, Items.ARROW.getDefaultInstance(), null);
        double hot = Config.HOT_IGNITION.get(), plain = Config.BULLET_IGNITION.get();
        try {
            Config.HOT_IGNITION.set(0.0);
            Config.BULLET_IGNITION.set(1.0);
            arrow(p, from, to, true);
            boolean cold = !t.burning() && spill(t) != null && spill(t).holes().size() == 1;
            Config.HOT_IGNITION.set(1.0);
            arrow(p, from, to, true);
            check.accept("leak: zero chance leaves a hole, hitting it again gets no second roll", cold && !t.burning() && spill(t).holes().size() == 1);
            Config.BULLET_IGNITION.set(0.0);
            Shots.cannon(round, wall(at.offset(1, 1, 0)));
            Shots.hit(l, wall(at.offset(1, 1, 0)), round);
            cold = !t.burning() && spill(t) != null && spill(t).holes().size() == 2 && spill(t).holes().getLast().size() == 1;
            Config.BULLET_IGNITION.set(1.0);
            Config.HOT_IGNITION.set(0.0);
            Shots.cannon(round, wall(at.offset(3, 1, 0)));
            check.accept("leak: ordinary shots at 0 and 1 use their own setting", cold && t.burning() && spill(t).holes().size() == 3);
            clear(o);
            t = tank(at, 5, 6, "minecraft:water", 100);
            Config.HOT_IGNITION.set(1.0);
            Shots.cannon(round, wall(at.offset(1, 1, 0)));
            arrow(p, from, to, true);
            Leaks.testSeconds(l, 2);
            check.accept("leak: at 100 percent neither shot can light water", !t.burning() && spill(t) != null && !spill(t).burning() && spill(t).holes().size() == 2);
        } finally {
            round.discard();
            Config.HOT_IGNITION.set(hot);
            Config.BULLET_IGNITION.set(plain);
        }
    }
    private static BlockHitResult wall(BlockPos pos) { return new BlockHitResult(pos.getCenter().relative(Direction.NORTH, 0.5), Direction.NORTH, pos, false); }

    private static int drained(LargeTankBlockEntity t) { int n = t.fluid().getAmount(); Leaks.testSeconds(l, 1); return n - t.fluid().getAmount(); }

    /** Oil out of the open door of a tower, and somebody with flint and steel. */
    private static void doors(BlockPos o, BiConsumer<String, Boolean> check) {
        clear(o);
        Config.setTankFires(Config.TankFires.OFF);
        TowerBlockEntity t = TowerBlockEntity.raise(l, o, 5, 12, 3, false);
        BlockPos door = o.offset(2, 1, 4); // South wall, clear of the feed, ladder and automatic outlets.
        p.moveTo(o.getX() + 2.5, o.getY() + 1, o.getZ() + 7, 180, 0);
        ItemStack hatches = new ItemStack(Units.HATCH.get(), 2);
        click(door, Direction.SOUTH, hatches);
        click(door.above(), Direction.SOUTH, hatches);
        t.scan();
        t.feed.setFluid(fluid("tfmg:crude_oil", 16_000));
        click(door, Direction.SOUTH, ItemStack.EMPTY);
        // The synchronous test does not advance scheduled block ticks during the swing.
        for (BlockPos part : java.util.List.of(door, door.above())) l.getBlockState(part).tick(l, part, l.random);
        t.scan();
        t.seconds(1);
        Leaks.testSeconds(l, 1);
        Spill s = Leaks.testAt(l, t.fire);
        if (s == null) { check.accept("leak: an open tower door makes a puddle " + l.getBlockState(door) + " " + t.look() + " feed=" + t.feed.getFluidAmount(), false); return; }
        int one = s.size();
        for (int i = 0; i < 20; i++) { t.seconds(1); Leaks.testSeconds(l, 1); }
        int all = s.size();
        Leaks.testSeconds(l, 60);
        int later = s.size();
        BlockPos floor = BlockPos.of(s.ground().at.getLong(0)).below();
        click(floor, Direction.UP, new ItemStack(Items.FLINT_AND_STEEL));
        Leaks.testSeconds(l, 2);
        check.accept("leak: out of an open door the puddle grows with what ran out and is still there a minute later, also with fires OFF, where it does not burn: " + one + ", " + all + ", " + later + " blocks", one > 0 && all > one * 2 && later > all / 3 && !s.burning());
        l.setBlock(floor.above(), Blocks.AIR.defaultBlockState(), 3);

        Leaks.testClear(l);
        t.feed.setFluid(fluid("tfmg:crude_oil", 500));
        t.cool.setFluid(fluid("minecraft:water", 16_000));
        t.seconds(1);
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, t.fire);
        check.accept("leak 147: crude over more water, same stream and puddle", matches(s, "tfmg:crude_oil") && !Leaks.testSaved(l).isEmpty());
        t.cool.setFluid(FluidStack.EMPTY);

        // less in it, a smaller puddle
        Leaks.testClear(l);
        t.feed.setFluid(fluid("tfmg:crude_oil", 3000));
        for (int i = 0; i < 20; i++) { t.seconds(1); Leaks.testSeconds(l, 1); }
        int few = Leaks.testAt(l, t.fire).size();

        // lit at its edge
        Config.setTankFires(Config.TankFires.LEAKS);
        t.feed.setFluid(fluid("tfmg:crude_oil", 16_000));
        t.seconds(1);
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, t.fire);
        BlockPos rim = BlockPos.of(s.ground().at.getLong(s.size() - 1));
        click(rim.below(), Direction.UP, new ItemStack(Items.FLINT_AND_STEEL));
        boolean flame = l.getBlockState(rim).getBlock() instanceof BaseFireBlock;
        boolean burns = false, tower = false;
        for (int i = 0; i < 6; i++) { t.seconds(1); Leaks.testSeconds(l, 1); burns |= s.burning(); tower |= t.burns(); }
        int one2 = 0;
        for (Spill x : Leaks.testAll(l)) if (x.burning()) one2++;
        check.accept("leak: flint and steel at its edge sets all of it on fire, one fire, and that runs up to the door and lights the tower: " + few + " blocks from a little, " + flame + burns + tower, few < all && flame && burns && tower && one2 == 1);
        click(door, Direction.SOUTH, ItemStack.EMPTY);
        // The synchronous test does not advance scheduled block ticks during the swing.
        for (BlockPos part : java.util.List.of(door, door.above())) l.getBlockState(part).tick(l, part, l.random);
        t.scan();
        int n = 0;
        for (; n < 200 && (t.burns() || s.burning()); n++) { t.seconds(1); Leaks.testSeconds(l, 1); }
        check.accept("leak: with the door shut the tower goes out, and the puddle once it has burned off: after " + n + " s", n < 150 && !t.burns());

        // gasoline goes off
        Leaks.testClear(l);
        for (var x : t.tanks()) x.setFluid(FluidStack.EMPTY);
        t.feed.setFluid(fluid("tfmg:gasoline", 16_000));
        click(door, Direction.SOUTH, ItemStack.EMPTY);
        // The synchronous test does not advance scheduled block ticks during the swing.
        for (BlockPos part : java.util.List.of(door, door.above())) l.getBlockState(part).tick(l, part, l.random);
        t.scan();
        t.seconds(2);
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, t.fire);
        double had = s.amount();
        var cow = EntityType.COW.create(l);
        cow.setPos(BlockPos.of(s.ground().at.getLong(0)).getBottomCenter());
        l.addFreshEntity(cow);
        float health = cow.getHealth();
        rim = BlockPos.of(s.ground().at.getLong(s.size() - 1));
        arrow(p, new Vec3(rim.getX() + 0.5, rim.getY() + 8, rim.getZ() - 1), rim.getBottomCenter(), true);
        check.accept("leak: a burning arrow into a gasoline puddle: a bang, no block lost, and it burns", s.burning() && cow.getHealth() < health && s.amount() < had && t.complete() && l.getBlockState(rim.below()).is(Blocks.STONE));
        cow.discard();
        Fires.hose(l, s, 1_000_000, false);
        check.accept("leak: a fire monitor or extinguisher puts the puddle out", !s.burning());

        // the door of a machine
        clear(o);
        UnitBlockEntity u = UnitSelfTest.put(l, UnitKind.FURNACE, o, Direction.SOUTH, 1);
        u.feed.setFluid(fluid("tfmg:diesel", 16_000));
        BlockPos d = u.doorCells().getFirst();
        u.bolt(d, null);
        click(d, u.side(Site.way(UnitKind.FURNACE).face()), ItemStack.EMPTY);
        u.seconds(3);
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, u.fire);
        check.accept("leak: the door of a furnace spills the same way: " + (s == null ? "nothing" : s.size() + " blocks"), u.door() == 3 && s != null && s.size() > 3 && s.jets().size() >= 1);

        Leaks.testClear(l);
        u.feed.setFluid(FluidStack.EMPTY);
        u.cool.setFluid(fluid("minecraft:water", 16_000));
        u.seconds(1);
        Leaks.testSeconds(l, 1);
        s = Leaks.testAt(l, u.fire);
        boolean water = matches(s, "minecraft:water");
        if (!water) { check.accept("leak 152: cooling water alone", false); return; }
        Leaks.spark(l, s.hot().getCenter());
        water = !s.burning();
        u.feed.setFluid(fluid("tfmg:naphtha", 400));
        u.seconds(1);
        Leaks.testSeconds(l, 1);
        boolean oil = matches(s, "tfmg:naphtha") && !Leaks.testSaved(l).isEmpty();
        u.seconds(1);
        Leaks.testSeconds(l, 1);
        Leaks.spark(l, s.hot().getCenter());
        check.accept("leak 152: naphtha covers the earlier water and stays on top when more water comes out", water && oil && s.surface().is(fluid("tfmg:naphtha", 1).getFluid()) && s.burning());
        Leaks.testSeconds(l, 5);
        check.accept("leak 152: after the slick burns off the water is still there and cannot burn", !s.burning() && s.amount() > 0 && s.surface().is(net.minecraft.tags.FluidTags.WATER));
    }
    private static boolean matches(Spill s, String id) {
        return s != null && s.size() > 0 && s.surface().is(fluid(id, 1).getFluid()) && !s.jets().isEmpty()
                && FluidStack.isSameFluidSameComponents(s.surface(), s.jets().getFirst().of());
    }

    private static void beside(BlockPos o, BiConsumer<String, Boolean> check) {
        clear(o);
        Config.setTankFires(Config.TankFires.SAFE);
        // o.z is on the chunk boundary. One fire touches the north and south tanks.
        LargeTankBlockEntity north = tank(o.offset(-1, 0, -3), 3, 3, "tfmg:diesel", 50);
        LargeTankBlockEntity south = tank(o.offset(-1, 0, 1), 3, 3, "tfmg:diesel", 50);
        click(o.below(), Direction.UP, new ItemStack(Items.FLINT_AND_STEEL));
        Leaks.testBeside(l);
        boolean both = north.burning() && south.burning();
        north.putOut();
        south.putOut();
        Leaks.testClear(l);
        Leaks.testReloadFires(l, o.north()); // machine chunk last
        Leaks.testSeconds(l, 1);
        boolean waits = !north.burning() && !south.burning();
        Leaks.testBeside(l);
        boolean across = north.burning() && south.burning();
        north.putOut();
        south.putOut();
        Leaks.testClear(l);
        Leaks.testReloadFires(l, o); // fire chunk last
        Leaks.testBeside(l);
        check.accept("leak: one fire lights both neighbors and recovers in either chunk load order " + both + waits + across,
                both && waits && across && north.burning() && south.burning());
        clear(o);
        LargeTankBlockEntity t = tank(o.offset(-8, 0, 0), 3, 3, "tfmg:diesel", 50);
        TowerBlockEntity w = TowerBlockEntity.raise(l, o.offset(4, 0, 0), 5, 8, 3, false);
        w.feed.setFluid(fluid("tfmg:diesel", 8000));
        click(o.offset(-7, -1, -1), Direction.UP, new ItemStack(Items.FLINT_AND_STEEL));
        click(o.offset(6, -1, -1), Direction.UP, new ItemStack(Items.FLINT_AND_STEEL));
        boolean fires = l.getBlockState(o.offset(-7, 0, -1)).getBlock() instanceof BaseFireBlock && l.getBlockState(o.offset(6, 0, -1)).getBlock() instanceof BaseFireBlock;
        Leaks.testSeconds(l, 1);
        boolean wait = !t.burning() && !w.burns();
        Leaks.testBeside(l);
        check.accept("leak: a real fire beside a sealed tank and a sealed tower lights all of it after a few seconds: " + fires + wait + t.burning() + w.burns(), fires && wait && t.burning() && w.burns());
        t.putOut();
        w.fire.putOut();
        l.removeBlock(o.offset(-7, 0, -1), false);
        l.removeBlock(o.offset(6, 0, -1), false);
        Leaks.testBeside(l);
        check.accept("leak: once that fire is gone nobody looks any more", !t.burning() && !w.burns() && Leaks.testCount(l) == 0);
        // a creeper
        var creeper = EntityType.CREEPER.create(l);
        creeper.setPos(o.getX() - 6.5, o.getY(), o.getZ() - 1.5);
        l.explode(creeper, creeper.getX(), creeper.getY(), creeper.getZ(), 3, Level.ExplosionInteraction.NONE);
        boolean mob = t.burning();
        l.explode(null, creeper.getX(), creeper.getY(), creeper.getZ(), 3, Level.ExplosionInteraction.NONE);
        check.accept("leak: a creeper does not light a tank, TNT does", !mob && t.burning());
        t.putOut();
    }

    private static void bangs(BlockPos o, BiConsumer<String, Boolean> check) {
        // LEAKS: nothing breaks, but it spills
        clear(o);
        Config.setTankFires(Config.TankFires.LEAKS);
        BlockPos at = o.offset(-2, 0, -2);
        LargeTankBlockEntity t = tank(at, 5, 5, "tfmg:gasoline", 100);
        click(at.offset(2, 1, 0), Direction.NORTH, new ItemStack(Items.FLINT_AND_STEEL));
        ticks(t, Config.fuseSeconds() * 20 + 2);
        Leaks.testSeconds(l, 5);
        Spill s = spill(t);
        check.accept("leak: LEAKS: a tank of gasoline goes off, no block is lost, it is torn and the spill burns", count(at, 5, 5) == 125 && s != null && s.holes().size() == 2 && s.burning() && t.extras().fuse() == 0);

        // FULL: Trey's burning 5 x 5 tank
        Config.setTankFires(Config.TankFires.FULL);
        int[] left = new int[2], hurt = new int[2];
        for (int i = 0; i < 2; i++) {
            clear(o);
            t = tank(at, 5, 9, "tfmg:gasoline", i == 0 ? 10 : 100);
            LargeTankBlockEntity next = tank(o.offset(9, 0, -1), 3, 3, "tfmg:diesel", 50);
            click(at.offset(2, 1, 0), Direction.NORTH, new ItemStack(Items.FLINT_AND_STEEL));
            Spill before = null;
            if (i == 1) {
                Leaks.tear(l, Source.at(l, at), at.offset(2, 6, 0), Direction.NORTH);
                Leaks.testSeconds(l, 1);
                before = spill(t);
                if (before != null && !before.burning()) before = null;
            }
            long now = System.nanoTime();
            ticks(t, Config.fuseSeconds() * 20 + 2);
            TankBuilder.of(l).endOfTick();
            now = System.nanoTime() - now;
            left[i] = count(at, 5, 9);
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-24, -3, -24), o.offset(24, -1, 24))) if (l.getBlockState(q).isAir() || l.getBlockState(q).getBlock() instanceof BaseFireBlock) hurt[i]++;
            if (i == 0) continue;
            int items = l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(30)).size();
            s = Leaks.testAll(l).stream().filter(Spill::burning).findFirst().orElse(null);
            check.accept("leak 158: the blast keeps the same burning spill and retires its jets", before != null && s == before && s.burning() && s.jets().isEmpty() && s.holes().isEmpty());
            int wide = s == null ? 0 : s.size();
            boolean lit = next.isRemoved() || next.burning() || TankIndex.of(l).get(o.offset(9, 0, -1)) == null;
            Leaks.testSeconds(l, 20);
            check.accept("leak: FULL: a full 5 x 5 x 9 tank of gasoline is gone (" + left[1] + " of 225 blocks left), what is left burns on " + wide + " blocks, neighbor lit=" + lit + ", spill still burning=" + (s != null && s.burning()) + ", " + items + " items lie around", left[1] < 40 && wide > 60 && s.burning() && lit && items < 60);
            TfmgPetro.LOG.info("[tfmgpetro selftest] leak: that explosion took {} ms, {} blocks of ground", now / 1_000_000, hurt[1]);
        }
        check.accept("leak: more fuel is a bigger bang: " + hurt[0] + " blocks of ground with a tenth, " + hurt[1] + " full", left[0] < 40 && hurt[1] > hurt[0] * 1.5);

        // TNT at a tank of diesel: what no longer fits lies outside
        clear(o);
        t = tank(at, 5, 5, "tfmg:diesel", 100);
        l.explode(null, at.getX() + 2.5, at.getY() + 1.5, at.getZ() - 0.6, 4, Level.ExplosionInteraction.TNT);
        TankBuilder.of(l).endOfTick();
        Leaks.testSeconds(l, 1);
        int lost = 125 - count(at, 5, 5);
        check.accept("leak: TNT breaks " + lost + " blocks out of a tank, what was in them runs out and burns", lost > 0 && Leaks.testAll(l).stream().anyMatch(x -> x.burning() && x.size() > 5));
    }

    /** The guns and cannons, if they are here. */
    private static void mods(BlockPos o, BiConsumer<String, Boolean> check) {
        BlockPos at = o.offset(-2, 0, -2);
        Vec3 from = new Vec3(o.getX() + 0.5, o.getY() + 1.6, o.getZ() - 10), to = new Vec3(o.getX() + 0.5, o.getY() + 1.6, o.getZ());
        Config.setTankFires(Config.TankFires.LEAKS);
        for (String id : new String[]{"ntgl:projectile", "cgs:incendiary", "createbigcannons:ap_shot", "createbigcannons:machine_gun_bullet", "createbigcannons:ap_autocannon"}) {
            ResourceLocation key = ResourceLocation.parse(id);
            if (!ModList.get().isLoaded(key.getNamespace())) continue;
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
            if (type == null) { TfmgPetro.LOG.info("[tfmgpetro selftest] leak: no {}, there are {}", id, BuiltInRegistries.ENTITY_TYPE.keySet().stream().filter(k -> k.getNamespace().equals(key.getNamespace())).toList()); continue; }
            clear(o);
            LargeTankBlockEntity t = tank(at, 5, 6, "tfmg:diesel", 100);
            Entity shot = type.create(l);
            String what = "";
            try { what = shoot(shot, from, to); } catch (Throwable x) { what = x.toString(); }
            Spill s = Leaks.testAll(l).stream().findFirst().orElse(null);
            check.accept("leak: " + id + ": " + (s == null ? "no hole" : s.holes().size() + " holes, burning " + t.burning()) + ", " + (150 - count(at, 5, 6)) + " blocks lost " + what, s != null && (s.holes().size() > 0 || s.size() > 0 || count(at, 5, 6) < 150));
        }
    }
    private static String shoot(Entity shot, Vec3 from, Vec3 to) throws ReflectiveOperationException {
        shot.setPos(from);
        Vec3 d = to.subtract(from).normalize().scale(4);
        if (shot instanceof Projectile a) {
            for (Class<?> c = shot.getClass(); c != null; c = c.getSuperclass()) if (c.getSimpleName().equals("AbstractCannonProjectile")) c.getMethod("setChargePower", float.class).invoke(shot, 4F);
            a.setOwner(p);
            for (Class<?> c = shot.getClass(); c != null; c = c.getSuperclass()) if (c.getSimpleName().equals("AbstractAutocannonProjectile")) c.getMethod("setLifetime", int.class).invoke(shot, 100);
        } else for (Class<?> c = shot.getClass(); c != null; c = c.getSuperclass()) if (c.getSimpleName().equals("ProjectileEntity")) {
            var owner = c.getDeclaredField("owner");
            owner.setAccessible(true);
            owner.set(shot, p);
            // its own way of telling everybody what it hits
            var hit = c.getDeclaredMethod("onHit", net.minecraft.world.phys.HitResult.class, Vec3.class, Vec3.class);
            hit.setAccessible(true);
            var ray = l.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, shot));
            try { hit.invoke(shot, ray, from, to); } catch (java.lang.reflect.InvocationTargetException x) { return "(the shot itself: " + x.getCause() + ")"; } // it was made without a gun
            return "";
        }
        shot.setDeltaMovement(d);
        for (int i = 0; i < 12 && !shot.isRemoved(); i++) shot.tick();
        shot.discard();
        return "";
    }

    private LeakSelfTest() {}
}
