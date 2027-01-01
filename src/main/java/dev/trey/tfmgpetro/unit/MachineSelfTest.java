package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import dev.trey.tfmgpetro.GoggleText;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Third playtest: buckets, one wrong click, hot crude, what one looks at and what one bumps into. Everything by clicks where a player clicks. */
final class MachineSelfTest {
    private static ServerLevel l;
    private static FakePlayer p;

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }
    private static void hold(ItemStack s) { p.setItemInHand(InteractionHand.MAIN_HAND, s); }
    /** All the way a click takes in the game: first the block, then what is in the hand, which may pour it out. */
    private static void click(BlockPos at, Direction side) {
        var hit = new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5), side, at, false);
        if (!p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit).consumesAction()) {
            p.moveTo(hit.getLocation().x + side.getStepX() * 2, hit.getLocation().y - p.getEyeHeight() + side.getStepY() * 2, hit.getLocation().z + side.getStepZ() * 2);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, hit.getLocation());
            p.gameMode.useItem(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND);
        }
    }
    private static int count(Item i) { return p.getInventory().countItem(i); }
    /** Fluids that lie about where there should be none. */
    private static int puddles(BlockPos o) { int n = 0; for (BlockPos q : BlockPos.betweenClosed(o.offset(-9, -2, -9), o.offset(9, 13, 9))) if (!l.getFluidState(q).isEmpty()) n++; return n; }
    private static UnitBlockEntity machine(UnitKind k, BlockPos o) {
        l.setBlock(o, Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(o);
        u.finish();
        u.seconds(1);
        return u;
    }
    private static void clear(BlockPos o) {
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-12, -2, -12), o.offset(12, 22, 12))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
        p.getInventory().clearContent();
    }
    private static UnitPort flange(UnitBlockEntity u, UnitPort.Role role, int out) { return u.ports().stream().filter(x -> x.role() == role && x.out() == out).findFirst().orElseThrow(); }

    static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        l = level;
        UnitBlockEntity.testing = true;
        BlockPos o = new BlockPos(1200, 90, 1600);
        for (int x = -32; x <= 32; x += 16) for (int z = -32; z <= 32; z += 16) l.getChunk(o.offset(x, 0, z));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "filler"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(o.getX() + 0.5, 91, o.getZ() - 5.5, 0, 0);
        try {
            GoggleSelfTest.run(l, o, check);
            remnants(o, check);
            buckets(o, check);
            looks(o, check);
            breaking(o, check);
            crude(o, check);
            shapes(o, check);
            words(o, check);
            refusals(o, check);
        } finally {
            clear(o);
            UnitBlockEntity.testing = false;
        }
    }

    private static void remnants(BlockPos o, BiConsumer<String, Boolean> check) {
        for (int x = -48; x <= 48; x += 16) for (int z = -48; z <= 48; z += 16) l.getChunk(o.offset(x, 0, z));
        UnitBlockEntity u = machine(UnitKind.FURNACE, o);
        BlockPos real = o.relative(u.facing().getCounterClockWise());
        var checks = UnitIndex.of(l).checks;
        BlockPos lost = o.east(6);
        // Simulate a legacy chunk containing an invisible part without its foundation.
        l.setBlock(lost, Units.PART.get().defaultBlockState(), 2);
        checks.scan(l.getChunkAt(lost));
        checks.scan(l.getChunkAt(real));
        checks.tick(l);
        boolean loaded = l.getBlockState(lost).isAir() && l.getBlockState(real).is(Units.PART.get());
        l.setBlock(lost, Units.PART.get().defaultBlockState(), 2);
        hold(ItemStack.EMPTY);
        click(lost, Direction.UP);
        checks.tick(l);
        check.accept("machines: load and click remove a stray part but keep the row across a chunk boundary",
                loaded && l.getBlockState(lost).isAir() && UnitBlockEntity.of(l, real) == u);
        clear(o);
    }

    private static void buckets(BlockPos o, BiConsumer<String, Boolean> check) {
        StringBuilder bad = new StringBuilder();
        // every machine that wants a first filling, by hand, on any of its sides
        for (Object[] x : new Object[][]{{UnitKind.CHILLER, "tfmg:propane_bucket", 4}, {UnitKind.TRAIN, "tfmg:propylene_bucket", 8}, {UnitKind.COLDBOX, "tfmgpetro:mixed_refrigerant_bucket", 8}}) {
            UnitBlockEntity u = machine((UnitKind) x[0], o);
            if (u.kind == UnitKind.CHILLER || u.kind == UnitKind.TRAIN) {
                var lines = GoggleSelfTest.read(u);
                check.accept("machines: " + u.kind + " goggles explain the second LPG tower and the shaft " + lines,
                        GoggleSelfTest.fits(lines) && lines.toString().contains("goggles.propane") && lines.toString().contains("goggles.shaft_"));
            }
            Item full = item((String) x[1]);
            int want = (int) x[2];
            if (full == Items.AIR) { bad.append(x[1]).append(" is no item  "); continue; }
            BlockPos at = o.above().relative(u.facing().getOpposite());
            for (int i = 0; i < want + 1; i++) { hold(new ItemStack(full)); click(i % 2 == 0 ? o : at, i % 2 == 0 ? Direction.NORTH : Direction.UP); if (i < want && !p.getMainHandItem().is(Items.BUCKET)) bad.append(x[0]).append(" keeps bucket ").append(i).append("  "); }
            if (u.charge.getFluidAmount() != want * 1000 || !p.getMainHandItem().is(full) || puddles(o) > 0) bad.append(x[0]).append(' ').append(u.charge.getFluidAmount()).append(" mB, ").append(p.getMainHandItem()).append(", spilled ").append(puddles(o)).append("  ");
            clear(o);
        }
        check.accept("machines: chiller, chiller train and cold box are filled the first time with buckets, one more stays full, nothing on the floor " + bad, bad.isEmpty());

        // towers use the same: here the helper itself, the click is the tower's own
        StringBuilder towers = new StringBuilder();
        for (Object[] x : new Object[][]{{UnitKind.AMINE, "tfmgpetro:amine_solution_bucket", 4000}, {UnitKind.GLYCOL, "tfmgpetro:ethylene_glycol_bucket", 4000}, {UnitKind.QUENCH, "tfmgpetro:pyrolysis_fuel_oil_bucket", 4000}}) {
            UnitBlockEntity t = UnitSelfTest.put(l, (UnitKind) x[0], o, Direction.NORTH, 6);
            for (int i = 0; i < 4; i++) { hold(new ItemStack(item((String) x[1]))); if (!t.pour(p.getMainHandItem(), p, InteractionHand.MAIN_HAND, null)) towers.append(x[0]).append(" refuses  "); }
            if (t.charge.getFluidAmount() != (int) x[2]) towers.append(x[0]).append(' ').append(t.charge.getFluidAmount()).append("  ");
            TowerSelfTest.wipe(l, o);
            clear(o);
        }
        check.accept("machines: the same helper fills amine, glycol and quench tower with buckets " + towers, towers.isEmpty());

        // a stack: one goes in, the empty one goes into the pack; what it cannot use stays in the bucket
        UnitBlockEntity u = machine(UnitKind.EXCHANGER, o);
        hold(new ItemStack(item("tfmg:crude_oil_bucket")));
        click(o, Direction.NORTH);
        boolean fed = u.feed.getFluidAmount() == 1000 && u.feed.getFluid().is(Job.fluid("tfmg:crude_oil"));
        hold(new ItemStack(Items.LAVA_BUCKET));
        click(o.above(), Direction.UP);
        boolean lava = p.getMainHandItem().is(Items.LAVA_BUCKET) && puddles(o) == 0;
        hold(new ItemStack(Items.WATER_BUCKET));
        click(o, Direction.NORTH); // crude wants steam here, not water
        boolean water = p.getMainHandItem().is(Items.WATER_BUCKET) && puddles(o) == 0 && u.cool.isEmpty();
        check.accept("machines: a bucket nobody has a use for stays full and nothing lands on the floor: " + fed + lava + water, fed && lava && water);

        // out again, at the right flange and nowhere else
        u.out[0].setFluid(Job.of("preheated_crude_oil", 1500));
        UnitPort out = flange(u, UnitPort.Role.OUT, 0);
        hold(new ItemStack(Items.BUCKET, 3));
        click(o.above(), Direction.UP);
        boolean stays = count(Items.BUCKET) == 3 && u.out[0].getFluidAmount() == 1500;
        click(u.at(out), u.side(out.face()));
        click(u.at(out), u.side(out.face()));
        check.accept("machines: an empty bucket is filled at the outlet, only there and only whole: " + stays + " " + count(item("tfmgpetro:preheated_crude_oil_bucket")) + " " + u.out[0].getFluidAmount(), stays && count(Items.BUCKET) == 2 && count(item("tfmgpetro:preheated_crude_oil_bucket")) == 1 && u.out[0].getFluidAmount() == 500);
        clear(o);

        // diesel is a feed, and at the flange for fuel it is fuel
        u = machine(UnitKind.FURNACE, o);
        UnitPort fuel = flange(u, UnitPort.Role.FUEL, 0);
        hold(new ItemStack(item("tfmg:diesel_bucket")));
        click(u.at(fuel), u.side(fuel.face()));
        hold(new ItemStack(item("tfmg:diesel_bucket")));
        click(o.above(6), Direction.NORTH);
        boolean both = u.fuel.getFluidAmount() == 1000 && u.feed.getFluidAmount() == 1000;
        // an unfinished one and one with its door open take nothing
        u.door(3);
        hold(new ItemStack(item("tfmg:diesel_bucket")));
        click(o.above(6), Direction.NORTH);
        boolean open = u.feed.getFluidAmount() == 1000 && p.getMainHandItem().is(item("tfmg:diesel_bucket"));
        clear(o);
        l.setBlock(o, Units.of(UnitKind.CHILLER).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        hold(new ItemStack(item("tfmg:propane_bucket")));
        click(o, Direction.NORTH);
        check.accept("machines: diesel goes in as fuel at the fuel flange and as feed elsewhere; not through an open door, not before it is built: " + both + open, both && open && p.getMainHandItem().is(item("tfmg:propane_bucket")));
        clear(o);

        // Create's own Deployer, as it does it
        u = machine(UnitKind.CHILLER, o);
        boolean arm = false;
        try {
            var d = new com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer(l, null);
            d.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item("tfmg:propane_bucket")));
            Class<?> mode = Class.forName("com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity$Mode");
            var act = com.simibubi.create.content.kinetics.deployer.DeployerHandler.class.getDeclaredMethod("activate", d.getClass(), Vec3.class, BlockPos.class, Vec3.class, mode);
            act.setAccessible(true);
            act.invoke(null, d, Vec3.atCenterOf(o.north(2)), o, new Vec3(0, 0, 1), java.util.Arrays.stream(mode.getEnumConstants()).filter(m -> m.toString().equals("USE")).findFirst().orElseThrow());
            arm = u.charge.getFluidAmount() == 1000 && d.getMainHandItem().is(Items.BUCKET);
        } catch (ReflectiveOperationException e) { dev.trey.tfmgpetro.TfmgPetro.LOG.error("deployer", e); }
        check.accept("machines: a Deployer empties a bucket into a machine: " + u.charge.getFluidAmount(), arm && puddles(o) == 0);
        clear(o);
    }

    private static void breaking(BlockPos o, BiConsumer<String, Boolean> check) {
        StringBuilder bad = new StringBuilder();
        for (GameType how : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) for (UnitKind k : new UnitKind[]{UnitKind.SEPARATOR, UnitKind.CHILLER, UnitKind.FURNACE, UnitKind.COOLING, UnitKind.COLDBOX, UnitKind.SMALL_GENERATOR}) {
            p.setGameMode(how);
            UnitBlockEntity u = machine(k, o);
            u.feed.setFluid(Job.of("minecraft:water", 5000));
            int door = u.door(), in = u.insides();
            hold(ItemStack.EMPTY);
            BlockPos hit = o.above(k.high / 2).relative(Direction.SOUTH);
            p.gameMode.destroyBlock(hit);
            String at = how + " " + k + ": ";
            if (l.getBlockEntity(o) != u || u.isRemoved() || u.sections() != 0 || u.layers() + Integer.bitCount(u.pieces()) != Site.kit(k).walls() + Site.kit(k).parts().size() - 1) { bad.append(at).append("came down  "); clear(o); continue; }
            if (u.feed.getFluidAmount() != 5000) bad.append(at).append("lost what was in it  ");
            // the part that came off, clicked on again, and it is as it was
            ItemStack part = ItemStack.EMPTY;
            int kinds = 0;
            for (ItemStack s : p.getInventory().items) if (!s.isEmpty()) { part = s.copy(); kinds++; }
            p.getInventory().clearContent();
            if (kinds != 1) bad.append(at).append(kinds).append(" different parts  ");
            hold(part);
            click(o, Direction.NORTH);
            if (u.sections() != 1 || u.door() != door || u.insides() != in || u.lacks() != null) bad.append(at).append("not whole again with ").append(part).append(", ").append(u.look()).append("  ");
            // the foundation too, unless sneaking
            hold(ItemStack.EMPTY);
            p.gameMode.destroyBlock(o);
            if (l.getBlockEntity(o) != u || Site.kit(k).walls() + Site.kit(k).parts().size() > 1 && u.pieces() + u.layers() == 0) bad.append(at).append("foundation came down  ");
            p.setShiftKeyDown(true);
            p.gameMode.destroyBlock(o);
            p.setShiftKeyDown(false);
            int left = 0;
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-9, 0, -9), o.offset(9, 12, 9))) if (!l.getBlockState(q).isAir()) left++;
            if (left > 0) bad.append(at).append(left).append(" blocks left standing  ");
            clear(o);
        }
        p.setGameMode(GameType.SURVIVAL);
        var pipe = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:fluid_pipe")).defaultBlockState();
        l.setBlock(o.above(9), pipe, 2);
        UnitBlockEntity u = machine(UnitKind.SEPARATOR, o);
        hold(new ItemStack(Items.IRON_PICKAXE));
        float soft = l.getBlockState(o.above(9)).getDestroyProgress(p, l, o.above(9)), hard = l.getBlockState(o.south()).getDestroyProgress(p, l, o.south());
        clear(o);
        check.accept("machines: one click takes off one part, it goes on again with a click, and all of it only comes down sneaking; a wall is harder than a pipe, " + hard + " to " + soft + " " + bad, bad.isEmpty() && hard > 0 && hard * 2 < soft);
    }

    /** The green box goes where a shaft is missing, the stack is solid, and smoke has a setting. */
    private static void looks(BlockPos o, BiConsumer<String, Boolean> check) {
        UnitBlockEntity u = machine(UnitKind.FURNACE, o);
        Direction d = u.drive();
        BlockPos in = o.relative(d);
        var shaft = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:shaft")).defaultBlockState();
        boolean free = !UnitBlockEntity.driven(l, in, d) && GoggleSelfTest.read(u).toString().contains("goggles.shaft_row");
        hold(new ItemStack(item("create:shaft"), 2));
        click(o, d);
        boolean placed = l.getBlockState(in).is(shaft.getBlock()) && UnitBlockEntity.driven(l, in, d) && u.shaftHint() == null;
        l.setBlock(in, shaft.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, d.getClockWise().getAxis()), 2);
        boolean across = !UnitBlockEntity.driven(l, in, d);
        check.accept("machines: the green box goes away once a shaft that connects is there, not for one that lies across " + free + placed + across, free && placed && across);
        // the stack over the middle block of a row of three
        BlockPos mid = o.relative(d.getCounterClockWise(), 1).relative(d.getOpposite(), 1);
        java.util.function.Predicate<BlockPos> solid = q -> !l.getBlockState(q).getCollisionShape(l, q).isEmpty();
        boolean column = true, beside = false;
        for (int y = 11; y < 20; y++) {
            column &= l.getBlockState(mid.above(y)).is(Units.STACK.get()) && solid.test(mid.above(y));
            for (int r : new int[]{-1, 1}) beside |= solid.test(mid.above(y).relative(d.getCounterClockWise(), r));
        }
        boolean no = !solid.test(mid.above(20));
        l.setBlock(mid.above(14), Blocks.AIR.defaultBlockState(), 3);
        boolean fell = l.getBlockState(mid.above(19)).isAir() && l.getBlockState(mid.above(13)).is(Units.STACK.get());
        u.seconds(1);
        boolean back = solid.test(mid.above(19));
        check.accept("machines: a furnace stack is solid up to its rim and not beside it, and comes back " + column + !beside + no + fell + back, column && !beside && no && fell && back);
        // a second section: the stack moves to the middle of the longer row, half in each of the two blocks there
        Direction right = d.getCounterClockWise();
        machine(UnitKind.FURNACE, o.relative(right, 7));
        u.grow(2);
        u.seconds(1);
        check.accept("machines: growing one furnace leaves its neighbor's stack standing", l.getBlockState(mid.relative(right, 7).above(19)).is(Units.STACK.get()));
        BlockPos row = o.relative(d.getOpposite(), 1);
        var two = l.getBlockState(row.relative(right, 2).above(19));
        var three = l.getBlockState(row.relative(right, 3).above(19));
        boolean halves = two.is(Units.STACK.get()) && three.is(Units.STACK.get()) && two.getValue(StackBlock.SHIFT) != 0 && three.getValue(StackBlock.SHIFT) != 0 && l.getBlockState(row.relative(right, 1).above(19)).isAir();
        check.accept("machines: a longer furnace has its stack in the new middle " + halves, halves);
        p.setGameMode(GameType.CREATIVE);
        for (int i = 0; i < 4 && u.sections() > 1; i++) u.giveBack(p);
        u.seconds(1);
        boolean gone = true;
        for (int y = 11; y < 20; y++) gone &= l.getBlockState(row.relative(right, 3).above(y)).isAir();
        check.accept("machines: the stack goes when the furnace is taken apart", gone);
        p.setGameMode(GameType.SURVIVAL);
        clear(o);
        check.accept("machines: smoke is 2 unless set, clearly more at 5, more with a higher setting and less far away", dev.trey.tfmgpetro.ClientConfig.smoke() == 2 && dev.trey.tfmgpetro.ClientConfig.smokePerTick(5, 0, false) >= 2 * dev.trey.tfmgpetro.ClientConfig.smokePerTick(3, 0, false) && dev.trey.tfmgpetro.ClientConfig.smokeMost(5) > dev.trey.tfmgpetro.ClientConfig.smokeMost(2) && dev.trey.tfmgpetro.ClientConfig.smokePerTick(0, 0, false) == 0 && dev.trey.tfmgpetro.ClientConfig.smokePerTick(3, 0, false) > dev.trey.tfmgpetro.ClientConfig.smokePerTick(1, 0, false) && dev.trey.tfmgpetro.ClientConfig.smokePerTick(1, 100 * 100, false) < dev.trey.tfmgpetro.ClientConfig.smokePerTick(1, 0, false));
    }

    private static void crude(BlockPos o, BiConsumer<String, Boolean> check) {
        int[] burnt = new int[2], made = new int[2];
        boolean dry = true;
        for (int i = 0; i < 2; i++) {
            UnitBlockEntity f = machine(UnitKind.FURNACE, o);
            for (int s = 0; s < 80; s++) {
                f.feed.setFluid(Job.of(i == 0 ? "tfmg:crude_oil" : "preheated_crude_oil", 16_000));
                f.fuel.setFluid(Job.of("tail_gas", 16_000));
                f.seconds(1);
                burnt[i] += 16_000 - f.fuel.getFluidAmount();
                made[i] += f.out[0].getFluid().is(Job.fluid("hot_crude_oil")) ? f.out[0].getFluidAmount() : 0;
                f.out[0].setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
            }
            dry &= f.cool.isEmpty();
            clear(o);
        }
        int rate = dev.trey.tfmgpetro.Config.unitFurnaceRate() * Job.HEATS * 20;
        check.accept("machines: a furnace makes crude hot without water, " + made[0] + " and " + made[1] + " mB, and preheated crude takes a third less fuel: " + burnt[0] + " and " + burnt[1], dry && made[0] == made[1] && made[0] % rate == 0 && made[0] >= 15 * rate && Math.abs(burnt[1] * 3 - burnt[0] * 2) <= 3 * 80);

        // stabilized crude goes the same way, and keeps what it is
        StringBuilder way = new StringBuilder();
        for (String[] s : new String[][]{{"stabilized_crude", "preheated_stabilized_crude"}, {"preheated_stabilized_crude", "hot_stabilized_crude"}, {"stabilized_crude", "hot_stabilized_crude"}}) {
            boolean warms = s[1].startsWith("pre");
            UnitBlockEntity u = machine(warms ? UnitKind.EXCHANGER : UnitKind.FURNACE, o);
            for (int i = 0; i < 60 && u.out[0].isEmpty(); i++) {
                u.feed.setFluid(Job.of(s[0], 8000));
                if (warms) u.cool.setFluid(Job.of("steam", 4000)); else u.fuel.setFluid(Job.of("tail_gas", 16_000));
                u.seconds(1);
            }
            way.append(s[0]).append(" > ").append(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(u.out[0].getFluid().getFluid()).getPath()).append(u.out[0].getFluid().is(Job.fluid(s[1])) ? "; " : " WRONG; ");
            clear(o);
        }
        check.accept("machines: stabilized crude is preheated and heated too: " + way, !way.toString().contains("WRONG"));

        UnitBlockEntity x = machine(UnitKind.EXCHANGER, o);
        x.feed.setFluid(Job.of("tfmg:crude_oil", 4800));
        x.cool.setFluid(Job.of("minecraft:water", 900)); // from what it did before
        x.seconds(1);
        boolean asks = x.out[0].isEmpty() && x.cool.isEmpty() && x.tankFor(Job.of("minecraft:water", 1), false) == null && x.tankFor(Job.of("steam", 1), false) == x.cool;
        x.cool.setFluid(Job.of("steam", 4000));
        x.seconds(2);
        check.accept("machines: the exchanger warms crude with half as much steam and gives the water back: " + asks + " " + x.look(), asks && x.out[0].getFluid().is(Job.fluid("preheated_crude_oil")) && x.out[0].getFluidAmount() == 4800 && x.out[1].getFluid().is(Job.WATER) && x.out[1].getFluidAmount() == 1200 && x.cool.getFluidAmount() == 1600);
        x.feed.setFluid(Job.of("hot_light_charge_gas", 100));
        x.seconds(1);
        boolean back = x.cool.isEmpty() && x.tankFor(Job.of("steam", 1), false) == null;
        check.accept("machines: with hot gas again it wants water again", back);
        // steam made with a burner must cost more than it saves: 20 mB of it is a whole level of a boiler, the fuel of one Blaze Burner
        double perLevel = 20 / 0.5 / (dev.trey.tfmgpetro.Config.unitFurnaceRate() * Job.HEATS), saved = dev.trey.tfmgpetro.Config.unitFurnaceFuel() / 3.0 * perLevel;
        check.accept("machines: a boiler level of steam saves " + saved + " mB of fuel per tick, the steam comes back only as water", saved < 2);
        clear(o);
    }

    private static VoxelShape bump(BlockPos q) { return l.getBlockState(q).getCollisionShape(l, q, CollisionContext.empty()); }
    private static double volume(VoxelShape s) { return s.toAabbs().stream().mapToDouble(b -> b.getXsize() * b.getYsize() * b.getZsize()).sum(); }

    private static void shapes(BlockPos o, BiConsumer<String, Boolean> check) {
        // the cooling tower: a hatch, open, in, shut again from inside
        UnitBlockEntity u = machine(UnitKind.COOLING, o);
        BlockPos sill = u.doorCells().getFirst();
        Direction out = u.side(Site.way(UnitKind.COOLING).face()), in = out.getOpposite();
        hold(new ItemStack(item("create:wrench")));
        click(sill, out);
        hold(ItemStack.EMPTY);
        click(sill.above(), out);
        boolean open = u.door() == 3;
        StringBuilder way = new StringBuilder();
        AABB me = new AABB(-0.3, 0, -0.3, 0.3, 1.8, 0.3);
        double[] floor = {0, 0.25, 0.5, 0.5, 0.5};
        for (int i = 0; i < 5; i++) for (double d = i == 0 ? -0.2 : -0.5; d < 0.5; d += 0.1) { // step by step to the middle of it
            Vec3 at = Vec3.atBottomCenterOf(sill.relative(in, i - 1)).add(in.getStepX() * d, 0, in.getStepZ() * d);
            if (i > 3) break;
            double y = -1;
            for (double t = 0; t <= 0.6 && y < 0; t += 0.0625) if (l.noCollision(me.move(at).move(0, t + 0.001, 0))) y = t;
            if (y < 0) way.append("no way at ").append(i).append(' ').append(Math.round(d * 10)).append("  ");
        }
        boolean frame = !l.getBlockState(sill.above()).getShape(l, sill.above()).isEmpty();
        click(sill.above(), in); // from inside
        boolean shut = u.door() == 1 && !l.noCollision(me.move(Vec3.atBottomCenterOf(sill)).move(0, 0.6, 0));
        check.accept("machines: a cooling tower has a door one can open, walk through to the middle, and shut from inside: " + open + frame + shut + " " + way, open && frame && shut && way.isEmpty());
        // from before it had doors: whole, packed, and it still runs
        u.door(0);
        check.accept("machines: a packed cooling tower from before it had a door goes on", u.lacks() == null);
        u.inside(0);
        boolean asks = u.lacks() != null;
        check.accept("machines: a new one asks for its door", asks);
        clear(o);

        u = machine(UnitKind.ELECTROLYZER, o);
        double sum = 0;
        for (int r = 0; r < 4; r++) for (int b = 0; b < 2; b++) for (int y = 0; y < 3; y++) sum += volume(bump(o.relative(u.facing().getCounterClockWise(), UnitKind.ELECTROLYZER.left() + r).relative(u.facing().getOpposite(), b).above(y)));
        VoxelShape touch = l.getBlockState(o).getShape(l, o, CollisionContext.empty());
        boolean studs = !dev.trey.tfmgpetro.power.Wires.ON || !Shapes.joinIsNotEmpty(bump(o), touch, net.minecraft.world.phys.shapes.BooleanOp.ONLY_FIRST) && volume(touch) > volume(bump(o));
        check.accept("machines: the electrolyzer is no longer one big block, " + Math.round(sum * 10) / 10.0 + " of 24 blocks, and its terminals can still be clicked", sum > 3 && sum < 16 && studs);
        clear(o);
    }

    /** Trey pumped Natural Gas into the top of the big furnace: the goggles have to say why nothing happens. */
    private static void refusals(BlockPos o, BiConsumer<String, Boolean> check) {
        clear(o);
        UnitBlockEntity u = machine(UnitKind.BIG_FURNACE, o);
        UnitPort in = flange(u, UnitPort.Role.FEED, 0), burner = u.ports().stream().filter(x -> x.role() == UnitPort.Role.FUEL).findFirst().orElseThrow();
        var top = l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, u.at(in), u.side(in.face()));
        var back = l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, u.at(burner), u.side(burner.face()));
        var run = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        int gas = top.fill(Job.of("natural_gas", 1000), run);
        List<Component> shortBox = GoggleSelfTest.read(u);
        String read = shortBox.stream().map(Component::getString).collect(java.util.stream.Collectors.joining(" | "));
        check.accept("refused: natural gas into the feed is named, with what the furnace takes: " + gas + " " + read, gas == 0 && GoggleSelfTest.fits(shortBox)
                && read.contains("Natural Gas cannot be cracked") && read.contains("Takes ") && (read.contains("Ethane") || read.contains("and more")) && read.contains("Diesel") && !read.contains("…"));
        int fuel = back.fill(Job.of("natural_gas", 1000), run), feed = top.fill(Job.of("ethane", 1000), run);
        check.accept("refused: the same gas burns at the back, ethane goes in on top: " + fuel + " " + feed, fuel == 1000 && feed == 1000);
        back.fill(Job.of("minecraft:water", 1000), run);
        check.accept("refused: water as fuel is said too: " + GoggleSelfTest.read(u), GoggleSelfTest.read(u).toString().contains("refused.burn"));
        // what a player's client gets
        UnitBlockEntity seen = new UnitBlockEntity(o, l.getBlockState(o));
        seen.setLevel(l);
        seen.handleUpdateTag(u.getUpdateTag(l.registryAccess()), l.registryAccess());
        List<Component> still = new ArrayList<>(), turns = new ArrayList<>();
        still.add(Component.literal("name"));
        seen.details(still, seen.refusal());
        boolean ours = seen.ownStress();
        seen.setSpeed(256);
        turns.add(Component.literal("name"));
        seen.details(turns, seen.refusal());
        String a = still.toString(), b = turns.toString();
        check.accept("goggles: In comes first, and the stress is there once, standing or turning: " + still.stream().map(Component::getString).toList(), still.get(1).toString().contains("goggles.in_")
                && a.contains("refused.burn") && ours && a.contains("unit.needs") && !seen.ownStress() && !b.contains("unit.needs"));
        clear(o);
    }

    private static void words(BlockPos o, BiConsumer<String, Boolean> check) {
        List<Component> t = new ArrayList<>(List.of(Component.literal("     ").append(Component.literal("Slow, a quarter of its rate. ").withStyle(ChatFormatting.GRAY)).append(Component.literal("Its fan wants a shaft: low at the front, on the left of the machine").withStyle(ChatFormatting.YELLOW)), Component.literal("     short")));
        GoggleText.wrap(t);
        boolean fits = t.size() == 4 && t.stream().allMatch(c -> c.getString().strip().length() <= 45 && c.getString().startsWith("     ")) && t.getLast().getString().equals("     short");
        check.accept("machines: long goggle lines go on below: " + t.stream().map(Component::getString).toList(), fits);

        UnitBlockEntity u = machine(UnitKind.FURNACE, o);
        UnitPort p1 = flange(u, UnitPort.Role.OUT, 1);
        BlockPos at = u.at(p1);
        Direction side = u.side(p1.face());
        boolean only = u.flange(new BlockHitResult(at.getCenter(), side, at, false)) == p1 && u.flange(new BlockHitResult(at.getCenter(), Direction.UP, at, false)) == null && u.flange(null) == null;
        String empty = u.label(p1).toString();
        u.feed.setFluid(Job.of("tfmg:naphtha", 1000));
        String naphtha = u.label(p1).toString();
        u.feed.setFluid(Job.of("tfmg:crude_oil", 1000));
        String crude = u.label(p1).toString();
        check.accept("machines: a flange is named only when one looks straight at it, and by what comes out of what goes in: " + only, only && empty.contains("furnace.out1") && naphtha.contains("pyrolysis_fuel_oil") && crude.contains("port.nothing"));
        clear(o);
    }

    private MachineSelfTest() {}
}
