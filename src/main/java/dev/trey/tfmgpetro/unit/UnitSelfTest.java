package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

/** The units on real blocks: from hot gas to ethylene, and the water round and round. */
public final class UnitSelfTest {
    /** Only what a hand, a hopper and a chunk that comes and goes do to them. */
    public static void hand(ServerLevel l, BiConsumer<String, Boolean> check) { TowerSelfTest.run(l, check); SiteSelfTest.run(l, check); HandSelfTest.run(l, check); }

    /** A finished unit. Towers stand with their north west corner at p; a column gets so many trays. */
    static UnitBlockEntity put(ServerLevel l, UnitKind k, BlockPos p, Direction front, int sections) {
        if (k.walls()) {
            int layers = k == UnitKind.COLUMN ? sections : k.layers();
            TowerBlockEntity t = TowerBlockEntity.raise(l, p, k == UnitKind.QUENCH ? 5 : 4, layers * 2 + 2, 2, false, switch (k) { case QUENCH -> Units.SPRAY.get(); case AMINE -> Units.PACKING.get(); case GLYCOL -> Units.DRYING.get(); default -> Units.TRAY.get(); });
            t.flanges(k == UnitKind.QUENCH || k == UnitKind.GLYCOL ? 2 : 3);
            return t;
        }
        BlockState s = Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, front);
        l.setBlock(p, s, 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(p);
        if (sections > u.sections()) u.grow(sections);
        return u;
    }

    private static int fill(ServerLevel l, BlockPos p, @Nullable Direction side, String fluid, int n) {
        IFluidHandler h = l.getCapability(Capabilities.FluidHandler.BLOCK, p, side);
        return h == null ? -1 : h.fill(Job.of(fluid, n), FluidAction.EXECUTE);
    }

    /** Through whichever flange takes it. */
    private static int fill(UnitBlockEntity u, String fluid, int n) {
        int sum = 0;
        for (UnitPort p : u.ports()) sum += Math.max(0, fill((ServerLevel) u.getLevel(), u.at(p), u.side(p.face()), fluid, n - sum));
        return sum;
    }

    private static FluidStack out(UnitBlockEntity u, UnitPort.Role role, int product) {
        for (UnitPort p : u.ports()) if (p.role() == role && p.out() == product) return at((ServerLevel) u.getLevel(), u.at(p), u.side(p.face()));
        return FluidStack.EMPTY;
    }

    /** Low corner of the big pipe in front of a flange, counted like the flange itself. */
    private static int[] before(UnitKind k, int n, UnitPort p) {
        int wide = k.tower ? k.wide : k.wide * n;
        return switch (p.face()) { case LEFT -> new int[]{-2, p.u(), p.b()}; case RIGHT -> new int[]{wide, p.u(), p.b()}; case BEHIND -> new int[]{p.r(), p.u(), k.deep}; case FRONT -> new int[]{p.r(), p.u(), -2}; case TOP -> new int[]{p.r(), k.high, p.b()}; };
    }

    private static MainBlock.End end(ServerLevel l, BlockPos corner, Direction d) { return l.getBlockState(corner).getValue(MainBlock.ENDS.get(d)); }

    private static FluidStack at(ServerLevel l, BlockPos p, @Nullable Direction side) { return l.getCapability(Capabilities.FluidHandler.BLOCK, p, side).getFluidInTank(0); }
    private static int parts(ServerLevel l, BlockPos a, BlockPos b) { int n = 0; for (BlockPos p : BlockPos.betweenClosed(a, b)) if (l.getBlockState(p).is(Units.PART.get())) n++; return n; }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = true;
        BlockPos o = new BlockPos(900, 80, 400);
        for (int x = o.getX() - 48; x <= o.getX() + 48; x += 16) for (int z = o.getZ() - 48; z <= o.getZ() + 48; z += 16) l.getChunk(new BlockPos(x, 80, z));

        TowerSelfTest.run(l, check);
        SiteSelfTest.run(l, check);
        HandSelfTest.run(l, check);
        UnitBlockEntity.testing = true;

        // cracking: naphtha to hot gas, quenched
        BlockPos f = o.offset(0, 0, 20);
        UnitBlockEntity fur = put(l, UnitKind.FURNACE, f, Direction.SOUTH, 3);
        fill(fur, "tfmg:naphtha", 10_000);
        fill(fur, "minecraft:water", 10_000);
        int fuel = fill(fur, "tail_gas", 16_000);
        fur.seconds(30);
        boolean cold = fur.feed.getFluidAmount() == 10_000;
        for (int i = 0; i < 40; i++) { fill(fur, "tail_gas", 16_000); fur.seconds(1); }
        int took = 10_000 - fur.feed.getFluidAmount();
        FluidStack hot = fur.out[0].getFluid();
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: furnace '{}', out {} {}", fur.look(), hot, fur.out[1].getFluid());
        check.accept("units: the furnace warms up for a minute, then makes hot gas out of naphtha: " + took + " to " + hot.getAmount(), fuel == 16_000 && cold && took > 4000 && hot.is(Job.fluid("hot_heavy_charge_gas")) && Math.abs(hot.getAmount() - took * 1.2) < 3 && Math.abs(fur.out[1].getFluidAmount() - took * 0.1) < 3);
        BlockPos q = f.offset(20, 0, 0);
        UnitBlockEntity qu = put(l, UnitKind.QUENCH, q, Direction.EAST, 8);
        fill(qu, "hot_heavy_charge_gas", 2500);
        fill(qu, "pyrolysis_fuel_oil", 3000);
        fill(qu, "minecraft:water", 16_000);
        qu.seconds(3);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: quench '{}', {} {}", qu.look(), qu.out[0].getFluid(), qu.out[1].getFluid());
        check.accept("units: the quench tower gives charge gas, some fuel oil and warm water", qu.out[0].getFluid().is(Job.fluid("heavy_charge_gas")) && qu.out[0].getFluidAmount() == 2500 && qu.out[1].getFluidAmount() == 150 && qu.back.getFluidAmount() == 5000 && qu.back.getFluid().is(Job.fluid("warm_water")));

        exchanger(l, f.offset(-14, 0, 14), check);
        control(l, f.offset(34, 0, 14), check);

        // the loop: quench - warm main - cooling tower - cold main - quench
        BlockPos w = q;
        UnitBlockEntity cool = put(l, UnitKind.COOLING, q.offset(6, 0, 0), Direction.SOUTH, 2);
        fill(cool, "warm_water", 5000);
        cool.seconds(2);
        check.accept("units: two cooling cells turn 5,000 warm into 4,900 cold", cool.out[0].getFluidAmount() == 4900 && cool.out[0].getFluid().is(Job.WATER));
        // mains
        BlockPos m = o.offset(0, 30, -20);
        for (int i = 0; i < 9; i++) MainItem.lay(l, m.east(i * 2));
        MainItem.lay(l, m.offset(8, 2, 0));
        IFluidHandler end = l.getCapability(Capabilities.FluidHandler.BLOCK, m.offset(17, 1, 1), null);
        int in = end.fill(Job.of("minecraft:water", 100_001), FluidAction.EXECUTE), room = end.getTankCapacity(0);
        boolean same = at(l, m, null).getAmount() == 100_001;
        boolean line = end(l, m, Direction.WEST) == MainBlock.End.RIM && end(l, m, Direction.EAST) == MainBlock.End.ARM && end(l, m.offset(2, 0, 0), Direction.EAST) == MainBlock.End.ARM && end(l, m.offset(8, 0, 0), Direction.UP) == MainBlock.End.RIM && end(l, m.offset(8, 0, 0), Direction.WEST) == MainBlock.End.RIM;
        l.destroyBlock(m.offset(9, 0, 1), false); // takes out the piece in the middle, with its tenth
        boolean ends = end(l, m.offset(6, 0, 0), Direction.EAST) == MainBlock.End.RIM && end(l, m.offset(6, 0, 0), Direction.WEST) == MainBlock.End.ARM;
        int one = at(l, m, null).getAmount(), two = at(l, m.offset(16, 0, 0), null).getAmount(), three = at(l, m.offset(8, 2, 0), null).getAmount();
        MainItem.lay(l, m.offset(8, 0, 0));
        int again = at(l, m, null).getAmount();
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: main {} of {}, parted {} {} {}, joined {}", in, room, one, two, three, again);
        check.accept("units: a water main is one tank from end to end, falls into fair shares and joins again", in == 100_001 && room == 640_000 && same && Math.abs(one - 40_000) < 5 && Math.abs(two - 40_000) < 5 && three > 9_990 && again == one + two + three);

        boolean painted = Mains.paint(l, m.offset(5, 1, 1), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RED_DYE), net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(l))
                && l.getBlockState(m).getValue(MainBlock.PAINT) && l.getBlockEntity(m.offset(16, 0, 0)) instanceof MainBlockEntity pe && pe.color == 15;
        check.accept("units: straight pieces go on, bends and ends have flanges, one dye colours the line: " + line + " " + ends + " " + painted, line && ends && painted);

        // the skid has ordinary flanges, the train takes its water from the steel pipe that was put right onto its flange
        BlockPos a = o.offset(-20, 0, 20);
        UnitBlockEntity ch = put(l, UnitKind.CHILLER, a, Direction.SOUTH, 1);
        fill(ch, "minecraft:water", 8000);
        fill(ch, "tfmg:propane", 4000);
        fill(ch, "tfmg:cooling_fluid", 2000);
        ch.seconds(4);
        check.accept("units: a skid chills 24 mB per tick with propane for 16,384 SU", ch.out[0].getFluid().is(Job.fluid("chilled_coolant")) && ch.out[0].getFluidAmount() == 1920 && ch.charge.getFluidAmount() == 4000 && ch.back.getFluidAmount() == 3840 && ch.calculateStressApplied() * 256 == 16_384);
        UnitBlockEntity tr = put(l, UnitKind.TRAIN, o.offset(-20, 0, -8), Direction.SOUTH, 3);
        Direction to = tr.side(UnitPort.Face.LEFT);
        BlockPos c = tr.mainAt(tr.ports().stream().filter(p -> p.role() == UnitPort.Role.COOL).findFirst().orElseThrow());
        for (int i = 0; i < 3; i++) MainItem.lay(l, c.relative(to, i * 2), Units.STEEL_MAIN.get(), to, 0);
        fill(l, c, null, "minecraft:water", 100_000);
        fill(tr, "tfmg:cooling_fluid", 32_000);
        fill(tr, "tfmg:propylene", 20_000);
        tr.seconds(1);
        boolean less = tr.out[0].isEmpty();
        fill(tr, "tfmg:propylene", 24_000);
        tr.seconds(3);
        boolean joined = end(l, c, to.getOpposite()) == MainBlock.End.RIM && end(l, c, to) == MainBlock.End.ARM && end(l, c.relative(to, 4), to) == MainBlock.End.RIM;
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: train '{}', pipe joined {}, {} left in it", tr.look(), joined, at(l, c, null).getAmount());
        check.accept("units: a train of three wants 24,000 mB of refrigerant, then chills 300 mB per tick with water from a big pipe for 92,160 SU", less && joined && tr.charge.getFluidAmount() == 24_000
                && tr.out[0].getFluid().is(Job.fluid("chilled_coolant")) && tr.out[0].getFluidAmount() >= 12_000 && at(l, c, null).getAmount() < 80_000 && tr.calculateStressApplied() * 256 == 92_160);
        // Create's own pipes have to take hold of every flange and of every side of a big pipe
        StringBuilder loose = new StringBuilder();
        for (UnitBlockEntity u : UnitIndex.of(l).all) {
            u.seconds(1);
            for (UnitPort p : u.ports()) for (BlockPos x : u.cells(p)) if (!com.simibubi.create.content.fluids.FluidPropagator.hasFluidCapability(l, x, u.side(p.face()))) loose.append(u.kind).append(p.role()).append(' ');
        }
        for (int i = 0; i < 8; i++) if (!com.simibubi.create.content.fluids.FluidPropagator.hasFluidCapability(l, MainBlock.at(c, i), Direction.UP)) loose.append("pipe").append(i).append(' ');
        BlockPos above = MainBlock.at(c, 7).above();
        l.setBlock(above.above(), Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(above, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:fluid_pipe")).defaultBlockState(), 3);
        l.setBlock(above.above(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:fluid_pipe")).defaultBlockState(), 3);
        boolean holds = l.getBlockState(above).getValue(net.minecraft.world.level.block.PipeBlock.DOWN);
        boolean small = end(l, c, Direction.UP) == MainBlock.End.NONE && l.getBlockState(above.below()).getValue(MainBlock.Rest.PORTS.get(Direction.Axis.Y)) && !l.getBlockState(MainBlock.at(c, 3)).getValue(MainBlock.Rest.PORTS.get(Direction.Axis.Y));
        l.setBlock(above.above(), Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(above, Blocks.AIR.defaultBlockState(), 3);
        small &= end(l, c, Direction.UP) == MainBlock.End.NONE && !l.getBlockState(above.below()).getValue(MainBlock.Rest.PORTS.get(Direction.Axis.Y));
        check.accept("units: a small pipe gets a small nozzle on a big one, which goes away with it", small);
        check.accept("units: Create's pipes join every flange and every side of a big pipe " + loose + holds, loose.isEmpty() && holds);
        // pipes on neighbouring flanges must not run into each other
        StringBuilder bad = new StringBuilder();
        for (UnitKind k : UnitKind.values()) if (!k.walls()) for (int n = k.tower ? k.least : 1; n <= k.most; n++) {
            var big = UnitPort.of(k, n, 6).stream().filter(UnitPort::big).toList();
            for (UnitPort x : big) for (UnitPort y : big) if (x != y) {
                int[] a1 = before(k, n, x), b1 = before(k, n, y);
                int[] d = {Math.abs(a1[0] - b1[0]), Math.abs(a1[1] - b1[1]), Math.abs(a1[2] - b1[2])};
                if (java.util.Arrays.stream(d).filter(i -> i < 2).count() >= 2 && d[0] <= 2 && d[1] <= 2 && d[2] <= 2) bad.append(k).append(n).append(x.role()).append(y.role()).append(' ');
            }
        }
        check.accept("units: big pipes on neighbouring flanges stay apart " + bad, bad.isEmpty());
        // what makes a loop with another unit lies on one grid of 2 x 2, or the second line would arrive one block aside
        boolean grid = true;
        for (UnitKind k : UnitKind.values()) if (k != UnitKind.FURNACE && !k.walls()) for (int n = k.tower ? k.least : 1; n <= k.most; n++) {
            int[] zero = null;
            for (UnitPort p : UnitPort.of(k, n, 2)) if (p.big() && (k == UnitKind.COOLING || p.role() == UnitPort.Role.COOL || p.role() == UnitPort.Role.BACK)) {
                int[] at = before(k, n, p);
                if (zero == null) zero = at;
                for (int i = 0; i < 3; i++) grid &= (at[i] - zero[i]) % 2 == 0;
            }
        }
        check.accept("units: both lines of a cooling loop fit", grid);
        for (UnitBlockEntity u : java.util.List.copyOf(UnitIndex.of(l).all)) u.fallApart();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-34, 0, -24), o.offset(40, 34, 30))) if (l.getBlockState(p).getBlock() instanceof MainBlock) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        UnitBlockEntity.testing = false;
    }

    /** The way round with less water and fuel. */
    private static void exchanger(ServerLevel l, BlockPos p, BiConsumer<String, Boolean> check) {
        UnitBlockEntity hx = put(l, UnitKind.EXCHANGER, p, Direction.SOUTH, 1);
        fill(hx, "hot_heavy_charge_gas", 4800);
        fill(hx, "minecraft:water", 4000);
        hx.seconds(2);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: exchanger '{}', {} {}", hx.look(), hx.out[0].getFluid(), hx.out[1].getFluid());
        check.accept("units: the exchanger takes 120 mB of hot gas per tick and makes half as much steam out of a quarter of water", hx.out[0].getFluid().is(Job.fluid("tempered_heavy_charge_gas")) && hx.out[0].getFluidAmount() == 4800
                && hx.out[1].getFluid().is(Job.fluid("steam")) && hx.out[1].getFluidAmount() == 2400 && hx.cool.getFluidAmount() == 2800 && hx.back.isEmpty() && hx.calculateStressApplied() == 0);
        UnitBlockEntity qu = put(l, UnitKind.QUENCH, p.offset(12, 0, 0), Direction.SOUTH, 8);
        fill(qu, "tempered_heavy_charge_gas", 2400);
        fill(qu, "minecraft:water", 8000);
        qu.seconds(1);
        check.accept("units: a quench tower needs half the water for tempered gas and no oil", qu.out[0].getFluid().is(Job.fluid("heavy_charge_gas")) && qu.out[0].getFluidAmount() == 2400 && qu.cool.getFluidAmount() == 5600);
        // fuel for a minute, once with water and once with steam
        int[] burnt = new int[2];
        for (int i = 0; i < 2; i++) {
            UnitBlockEntity f = put(l, UnitKind.FURNACE, p.offset(24 + 6 * i, 0, 0), Direction.SOUTH, 1);
            fill(f, i == 0 ? "minecraft:water" : "steam", 16_000);
            fill(f, "tail_gas", 16_000);
            fill(f, "tfmg:naphtha", 16_000);
            f.seconds(100);
            burnt[i] = 16_000 - f.fuel.getFluidAmount();
            if (i == 1) check.accept("units: a furnace on steam burns a fifth less: " + burnt[0] + " and " + burnt[1], burnt[1] * 5 == burnt[0] * 4 && f.out[0].getFluidAmount() > 8000 && f.cool.getFluidAmount() < 13_000);
        }
    }

    /** Held, turned down, tripped, slow to start; and linked to a control system. */
    private static void control(ServerLevel l, BlockPos p, BiConsumer<String, Boolean> check) {
        UnitBlockEntity qu = put(l, UnitKind.QUENCH, p, Direction.SOUTH, 8);
        Runnable feed = () -> { qu.out[0].setFluid(FluidStack.EMPTY); qu.out[1].setFluid(FluidStack.EMPTY); qu.back.setFluid(FluidStack.EMPTY); fill(qu, "hot_light_charge_gas", 16_000); fill(qu, "pyrolysis_fuel_oil", 4000); fill(qu, "minecraft:water", 16_000); };
        feed.run();
        qu.hold(true);
        qu.seconds(1);
        boolean held = qu.rate() == 0 && qu.feed.getFluidAmount() == 16_000;
        qu.hold(false);
        qu.limit(50);
        qu.seconds(1);
        boolean half = qu.rate() == 60;
        qu.limit(100);
        check.accept("units: can be held and turned down to half", held && half);

        // with the setting off nothing happens, with it on the tower shuts itself down and its gas goes to the flare
        var flare = p.offset(9, 0, 0);
        l.setBlock(flare, dev.trey.tfmgpetro.flare.Flares.CAP.get().defaultBlockState(), 3);
        qu.cool.setFluid(FluidStack.EMPTY);
        qu.seconds(30);
        boolean off = !qu.tripped();
        int had = qu.feed.getFluidAmount();
        dev.trey.tfmgpetro.Config.testTrips = true;
        qu.seconds(12);
        boolean trips = qu.tripped();
        fill(qu, "minecraft:water", 16_000);
        int before = qu.feed.getFluidAmount();
        for (int i = 0; i < 12 && qu.feed.getFluidAmount() == before; i++) qu.seconds(1);
        boolean waits = qu.tripped() && qu.rate() == 0 && qu.feed.getFluidAmount() < had;
        var near = dev.trey.tfmgpetro.flare.FlareRemote.near(l, p, 96);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: tripped '{}', gas {} to {}, flare {}", qu.look(), had, qu.feed.getFluidAmount(), near == null ? null : near.getBlockPos().toShortString());
        dev.trey.tfmgpetro.Config.testTrips = false;
        qu.hold(false);
        feed.run();
        qu.seconds(1);
        check.accept("units: trips are off by default; switched on, a tower without water stops, burns its gas off at the flare, waits for somebody and starts again: " + off + trips + waits, off && trips && waits && near != null && !qu.tripped() && qu.rate() > 0);

        dev.trey.tfmgpetro.Config.testStartup = 10;
        qu.hold(true);
        qu.seconds(60);
        qu.hold(false);
        feed.run();
        qu.seconds(1);
        int first = qu.rate();
        for (int i = 0; i < 10; i++) { feed.run(); qu.seconds(1); }
        dev.trey.tfmgpetro.Config.testStartup = -1;
        check.accept("units: with a start-up time it begins at a tenth and gets to full rate by itself: " + first + " to " + qu.rate(), first == 12 && qu.rate() == 120);

        // a small pipe on a big flange
        UnitBlockEntity tr = put(l, UnitKind.TRAIN, p.offset(0, 0, -16), Direction.SOUTH, 1);
        UnitPort big = tr.ports().stream().filter(x -> x.big() && x.role() == UnitPort.Role.BACK).findFirst().orElseThrow();
        BlockPos at = tr.cells(big)[2].relative(tr.side(big.face()));
        l.setBlock(at, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:fluid_pipe")).defaultBlockState(), 3);
        tr.seconds(1);
        int n = (int) tr.ports().stream().filter(UnitPort::big).takeWhile(x -> x != big).count();
        boolean small = tr.smallPipe(n, 2) && !tr.smallPipe(n, 0);
        l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        tr.seconds(1);
        check.accept("units: a small pipe on a big flange gets a small nozzle, which goes away with it", small && !tr.anySmall());
        dev.trey.tfmgpetro.dcs.DcsSelfTest.units(l, qu, p.above(10), check);
        l.setBlock(flare, Blocks.AIR.defaultBlockState(), 3);
    }

    private static BlockPos flange(ServerLevel l, String x, String y, String z, String role) {
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(new BlockPos(Integer.parseInt(x), Integer.parseInt(y), Integer.parseInt(z)));
        return u.mainAt(u.ports().stream().filter(p -> p.big() && p.role().name().equals(role)).findFirst().orElseThrow());
    }

    /** Screenshot test: the shortest way for a big pipe from one flange to another that touches no other pipe. */
    private static void route(ServerLevel l, BlockPos from, BlockPos to, Block what, int color) {
        java.util.Set<BlockPos> keep = new java.util.HashSet<>(); // room in front of the other flanges
        for (UnitBlockEntity u : UnitIndex.of(l).all) for (UnitPort p : u.ports()) if (p.big()) {
            BlockPos m = u.mainAt(p);
            if (m.equals(from) || m.equals(to)) continue;
            keep.add(m);
            for (Direction d : Direction.values()) keep.add(m.relative(d, 2));
        }
        record Step(BlockPos at, Direction way, int cost, Step before) {}
        java.util.PriorityQueue<Step> todo = new java.util.PriorityQueue<>(java.util.Comparator.comparingInt(Step::cost));
        java.util.Set<String> done = new java.util.HashSet<>();
        todo.add(new Step(from, null, 0, null));
        Step end = null;
        while (!todo.isEmpty() && end == null) {
            Step t = todo.poll();
            if (!done.add(t.at + " " + t.way)) continue;
            if (t.at.equals(to)) { end = t; break; }
            for (Direction d : Direction.values()) {
                BlockPos q = t.at.relative(d, 2);
                if (t.way == d.getOpposite() || done.contains(q + " " + d)) continue;
                boolean free = !keep.contains(q) && q.distManhattan(from) < 60 && q.getY() >= from.getY() && q.getY() < from.getY() + 6 && Mains.touching(l, q).isEmpty();
                for (int i = 0; i < 8 && free; i++) free = l.getBlockState(MainBlock.at(q, i)).isAir();
                if (free) todo.add(new Step(q, d, t.cost + 1 + (d == t.way || t.way == null ? 0 : 4), t));
            }
        }
        int n = 0;
        for (Step p = end; p != null; p = p.before, n++) MainItem.lay(l, p.at, what, Direction.NORTH, color);
        TfmgPetro.LOG.info("[shots] pumps route {} to {}: {} pieces", from.toShortString(), to.toShortString(), n);
    }

    /** Screenshot test: name, sections, place, side. */
    public static void scene(ServerLevel l, String[] a) {
        if (a[1].equals("all")) {
            for (UnitBlockEntity u : UnitIndex.of(l).all) TfmgPetro.LOG.info("[shots] pumps unit {} {} at {}, in the world {}: {}", u.kind.id, u.sections(), u.getBlockPos().toShortString(), dev.trey.tfmgpetro.arm.Ports.where(l, u.getBlockPos()), u.look());
            return;
        }
        BlockPos p = new BlockPos(Integer.parseInt(a[3]), Integer.parseInt(a[4]), Integer.parseInt(a[5]));
        switch (a[1]) {
            case "main", "steel" -> MainItem.lay(l, p, a[1].equals("main") ? Units.MAIN.get() : Units.STEEL_MAIN.get(), Direction.byName(a.length > 6 && Direction.byName(a[6]) != null ? a[6] : "north"), Integer.parseInt(a[2]));
            case "route" -> route(l, flange(l, a[3], a[4], a[5], a[6]), flange(l, a[7], a[8], a[9], a[10]), a[11].equals("steel") ? Units.STEEL_MAIN.get() : Units.MAIN.get(), Integer.parseInt(a[2]));
            case "tap" -> TfmgPetro.LOG.info("[shots] pumps tap {}: {}", a[6], fill(l, flange(l, a[3], a[4], a[5], a[8]), null, a[6], Integer.parseInt(a[7])));
            case "port" -> { // a line of so many pieces out of the flange with this role: @unit port 5 x y z ROLE steel|copper colour
                if (l.getBlockEntity(p) instanceof UnitBlockEntity u) for (UnitPort t : u.ports()) if (t.big() && t.role().name().equals(a[6])) {
                    for (int i = 0; i < Integer.parseInt(a[2]); i++) MainItem.lay(l, u.mainAt(t).relative(u.side(t.face()), i * 2), a[7].equals("steel") ? Units.STEEL_MAIN.get() : Units.MAIN.get(), u.side(t.face()), Integer.parseInt(a[8]));
                    TfmgPetro.LOG.info("[shots] pumps port {} {} at {}", u.kind.id, a[6], u.mainAt(t).toShortString());
                    break;
                }
            }
            case "tower" -> { // size x y z rings every, a window ring every so many (0 none), flanges, "head" or not, fluid
                int n = Integer.parseInt(a[2]), rings = Integer.parseInt(a[6]), panes = Integer.parseInt(a[8]);
                TowerBlockEntity t = TowerBlockEntity.raise(l, p, n, rings, Integer.parseInt(a[7]), false);
                if (panes > 0) for (int y = 2; y < rings; y += panes) for (int h = 0; h < 2; h++) for (int[] c : Round.ring(n)) { BlockPos q = p.offset(c[0], y + h, c[1]); if (y + h < rings) TowerBlock.Shell.look(l, q, l.getBlockState(q), TowerBlock.Shell.Look.WINDOW); }
                if (!a[9].equals("0")) t.flanges(Integer.parseInt(a[9]));
                if (a[10].equals("open")) { for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) l.setBlock(p.offset(x, rings + 1, z), Blocks.AIR.defaultBlockState(), 2); }
                if (a.length > 11) { t.feed.setFluid(Job.of(a[11], 16000)); t.cool.setFluid(Job.of(a.length > 12 ? a[12] : "minecraft:water", 16000)); }
                t.scan();
                t.seconds(1);
                TfmgPetro.LOG.info("[shots] pumps tower {} rings {} trays: {}", t.rings(), t.trays(), t.look());
            }
            case "door" -> { BlockState d = l.getBlockState(p); if (d.getBlock() instanceof TowerBlock.Hatch h) h.all(l, p, TowerBlock.Hatch.Door.valueOf(a[2])); }
            case "feed" -> { if (l.getBlockEntity(p) instanceof TowerBlockEntity t) { t.feed.setFluid(Job.of(a[6], 16000)); t.cool.setFluid(Job.of(a[7], 16000)); t.seconds(1); TfmgPetro.LOG.info("[shots] pumps tower {} rings {} trays {} flanges: {}", t.rings(), t.trays(), t.ports().size(), t.look()); } }
            case "panes" -> { if (l.getBlockEntity(p) instanceof TowerBlockEntity t) { for (int y : new int[]{6, 7, 9, 10, 12, 13}) for (int[] c : Round.ring(t.size())) { BlockPos q = p.offset(c[0], y, c[1]); if (l.getBlockState(q).is(Units.SHELL.get())) TowerBlock.Shell.look(l, q, l.getBlockState(q), TowerBlock.Shell.Look.WINDOW); } t.scan(); TfmgPetro.LOG.info("[shots] pumps tower now {}", t.look()); } }
            case "fill" -> { if (l.getBlockEntity(p) instanceof UnitBlockEntity u) TfmgPetro.LOG.info("[shots] pumps fill {}: {}", a[6], fill(u, a[6], Integer.parseInt(a[7]))); else TfmgPetro.LOG.info("[shots] pumps fill {}: {}", a[6], fill(l, p, a.length > 8 ? Direction.byName(a[8]) : null, a[6], Integer.parseInt(a[7]))); }
            case "site" -> { // sections layers x y z side, door 0-3, pieces inside: a unit that is not finished
                UnitBlockEntity u = put(l, UnitKind.valueOf(a[9]), p, Direction.byName(a[6]), 0);
                u.raise(Integer.parseInt(a[2]), Integer.parseInt(a[7]), Integer.parseInt(a[8]));
            }
            case "open" -> { if (UnitIndex.of(l).get(p) instanceof UnitBlockEntity u) { u.door(1); u.knock(p, net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(l)); } }
            case "look" -> { if (l.getBlockEntity(p) instanceof UnitBlockEntity u) TfmgPetro.LOG.info("[shots] pumps unit {} {}: {}", u.kind.id, u.sections(), u.look()); else TfmgPetro.LOG.info("[shots] pumps unit none at {}", p); }
            default -> put(l, UnitKind.valueOf(a[1]), p, Direction.byName(a[6]), Integer.parseInt(a[2]));
        }
    }

    private UnitSelfTest() {}
}
