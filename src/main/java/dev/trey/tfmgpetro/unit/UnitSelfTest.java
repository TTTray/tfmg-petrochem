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
    public static void pipes(ServerLevel l, BiConsumer<String, Boolean> check) { PipeSelfTest.run(l, check); HandSelfTest.run(l, check); }
    public static void hand(ServerLevel l, BiConsumer<String, Boolean> check) { TowerSelfTest.run(l, check); SiteSelfTest.run(l, check); HandSelfTest.run(l, check); MachineSelfTest.run(l, check); }

    /** A finished unit. Towers stand with their north west corner at p; a column gets so many trays. */
    static UnitBlockEntity put(ServerLevel l, UnitKind k, BlockPos p, Direction front, int sections) {
        if (k.walls()) {
            int layers = k == UnitKind.COLUMN ? sections : k.layers();
            TowerBlockEntity t = TowerBlockEntity.raise(l, p, k == UnitKind.QUENCH ? 5 : 4, layers * 2 + 2, 2, false, switch (k) { case QUENCH -> Units.SPRAY.get(); case AMINE -> Units.PACKING.get(); case GLYCOL -> Units.DRYING.get(); default -> Units.TRAY.get(); });
            if (k != UnitKind.COLUMN) t.flanges(0);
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

    private static FluidStack at(ServerLevel l, BlockPos p, @Nullable Direction side) { return l.getCapability(Capabilities.FluidHandler.BLOCK, p, side).getFluidInTank(0); }
    private static int parts(ServerLevel l, BlockPos a, BlockPos b) { int n = 0; for (BlockPos p : BlockPos.betweenClosed(a, b)) if (l.getBlockState(p).is(Units.PART.get())) n++; return n; }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
        for (UnitKind k : UnitKind.values()) Job.all(l, k);
        int made = Job.made;
        long asked = System.nanoTime();
        for (int i = 0; i < 1000; i++) for (UnitKind k : UnitKind.values()) Job.all(l, k);
        asked = (System.nanoTime() - asked) / (1000L * UnitKind.values().length);
        check.accept("units: what a machine can make is worked out once and then only looked up: " + (Job.made - made) + " times more, " + asked + " ns each", Job.made == made && asked < 20_000);
        BlockPos o = new BlockPos(900, 80, 400);
        for (int x = o.getX() - 48; x <= o.getX() + 48; x += 16) for (int z = o.getZ() - 48; z <= o.getZ() + 48; z += 16) l.getChunk(new BlockPos(x, 80, z));

        TowerSelfTest.run(l, check);
        SiteSelfTest.run(l, check);
        HandSelfTest.run(l, check);
        PipeSelfTest.run(l, check);
        MachineSelfTest.run(l, check);
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;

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
        // big pipes: they hold nothing, a push at one end arrives at the others at once
        BlockPos m = o.offset(0, 30, -20);
        var ta = dev.trey.tfmgpetro.pipeline.PipelineSelfTest.testTank(l, m.offset(-5, 0, -2));
        var tb = dev.trey.tfmgpetro.pipeline.PipelineSelfTest.testTank(l, m.offset(9, 0, -2));
        for (int i = 0; i < 9; i++) BigPipeBlock.lay(l, m.east(i), Units.PIPE.get(), Direction.EAST, 0);
        BigPipeBlock.lay(l, m.offset(4, 1, 0), Units.PIPE.get(), Direction.UP, 0);
        IFluidHandler top = l.getCapability(Capabilities.FluidHandler.BLOCK, m.offset(4, 1, 0), Direction.UP);
        int in = top.fill(Job.of("minecraft:water", 5001), FluidAction.EXECUTE), wa = ta.getFluidInTank(0).getAmount(), wb = tb.getFluidInTank(0).getAmount();
        boolean fair = in == 5001 && wa + wb == 5001 && Math.abs(wa - wb) <= 1, back = top.drain(2000, FluidAction.EXECUTE).getAmount() == 2000 && ta.getFluidInTank(0).getAmount() + tb.getFluidInTank(0).getAmount() == 3001;
        BlockState run = l.getBlockState(m.east(2)), tee = l.getBlockState(m.east(4)), last = l.getBlockState(m);
        boolean look = run.getValue(BigPipeBlock.NODE) == BigPipeBlock.Rims.NONE && run.getValue(BigPipeBlock.ARM.get(Direction.EAST)) && run.getValue(BigPipeBlock.ARM.get(Direction.WEST)) && tee.getValue(BigPipeBlock.NODE) == BigPipeBlock.Rims.ALL && tee.getValue(BigPipeBlock.ARM.get(Direction.UP)) && last.getValue(BigPipeBlock.NODE) != BigPipeBlock.Rims.NONE && last.getValue(BigPipeBlock.ARM.get(Direction.WEST));
        l.destroyBlock(m.offset(6, 0, 0), false);
        int before = tb.getFluidInTank(0).getAmount();
        boolean cut = top.fill(Job.of("minecraft:water", 1000), FluidAction.EXECUTE) == 1000 && tb.getFluidInTank(0).getAmount() == before && l.getBlockState(m.offset(5, 0, 0)).getValue(BigPipeBlock.ARM.get(Direction.WEST));
        BigPipeBlock.lay(l, m.offset(6, 0, 0), Units.PIPE.get(), Direction.EAST, 0);
        boolean again = top.fill(Job.of("minecraft:water", 1000), FluidAction.EXECUTE) == 1000 && tb.getFluidInTank(0).getAmount() == before + 500, other = top.fill(Job.of("tfmg:naphtha", 1000), FluidAction.EXECUTE) == 0;
        check.accept("big pipe: joins tanks, holds nothing, shares fairly, gives back, can be cut and mended, does not mix: " + fair + back + look + cut + again + other, fair && back && look && cut && again && other);
        boolean painted = BigPipes.paint(l, m.offset(5, 0, 0), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RED_DYE), net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(l)) && l.getBlockState(m).getValue(BigPipeBlock.PAINT) && BigPipeBlock.color(l, m.east(8)) == 15;
        for (int i = 0; i < 9; i++) BigPipeBlock.lay(l, m.offset(i, 0, 6), Units.PIPE.get(), Direction.EAST, 0);
        for (int i = 0; i < 9; i++) BigPipeBlock.lay(l, m.offset(i, 0, 7), Units.PIPE.get(), Direction.EAST, 0);
        boolean two = BigPipes.at(l, m.offset(1, 0, 6)) instanceof BigPipes.Net x6 && x6.size() == 9 && BigPipes.at(l, m.offset(1, 0, 7)) != x6;
        BlockPos sm = m.offset(3, 1, 6);
        for (int i = 1; i >= 0; i--) l.setBlock(sm.above(i), net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:fluid_pipe")).defaultBlockState(), 3);
        boolean small = l.getBlockState(sm).getValue(net.minecraft.world.level.block.PipeBlock.DOWN) && l.getBlockState(sm.below()).getValue(BigPipeBlock.ARM.get(Direction.UP));
        l.setBlock(sm, Blocks.AIR.defaultBlockState(), 3);
        small &= !l.getBlockState(sm.below()).getValue(BigPipeBlock.ARM.get(Direction.UP));
        check.accept("big pipe: one dye colours the line, two lines side by side stay two, small pipes join it: " + painted + two + small, painted && two && small);
        // clicked onto the ground one after the other, always looking the same way: a line with a bend, and one beside its middle stays by itself
        int[][] way = {{0, 0}, {1, 0}, {2, 0}, {3, 0}, {3, 1}, {3, 2}, {4, 2}, {5, 2}};
        for (int[] at : way) BigPipeBlock.drop(l, m.offset(at[0], 4, at[1]), Units.STEEL_PIPE.get(), Direction.Axis.Z);
        BigPipeBlock.drop(l, m.offset(1, 4, 1), Units.STEEL_PIPE.get(), Direction.Axis.Z);
        int far = BigPipes.at(l, m.offset(0, 4, 0)) instanceof BigPipes.Net x ? x.size() : 0, near = BigPipes.at(l, m.offset(1, 4, 1)) instanceof BigPipes.Net x ? x.size() : 0;
        check.accept("big pipe: laid by clicking the ground it follows the way, and one beside a line stays by itself: " + far + ", " + near, far == way.length && near == 1);
        BlockPos up = m.offset(10, 0, 4);
        BigPipeBlock.lay(l, up, Units.STEEL_PIPE.get(), Direction.UP, 0);
        for (int i = 0; i < 5; i++) { // always the lowest one is clicked, in its upper half
            BlockPos to = BigPipeItem.end(l, up, BigPipeItem.way(l.getBlockState(up), Direction.EAST, new net.minecraft.world.phys.Vec3(0.5, 0.2, 0)));
            if (to != null) BigPipeBlock.lay(l, to, Units.STEEL_PIPE.get(), Direction.UP, 0);
        }
        check.accept("big pipe: grows at its far end when its foot is clicked", BigPipes.at(l, up) instanceof BigPipes.Net x && x.size() == 6 && l.getBlockState(up.above(5)).is(Units.STEEL_PIPE.get()));
        for (BlockPos p : BlockPos.betweenClosed(m.offset(-6, 0, -3), m.offset(16, 6, 8))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        dev.trey.tfmgpetro.tank.TankBuilder.of(l).endOfTick();

        // the skid has ordinary flanges, the train takes its water from the steel pipe that was put right onto its flange
        BlockPos a = o.offset(-20, 0, 20);
        UnitBlockEntity ch = put(l, UnitKind.CHILLER, a, Direction.SOUTH, 1);
        fill(ch, "minecraft:water", 8000);
        fill(ch, "tfmg:propane", 4000);
        fill(ch, "tfmg:cooling_fluid", 2000);
        ch.seconds(4);
        check.accept("units: a skid chills 24 mB per tick with propane for the work of one large motor", ch.out[0].getFluid().is(Job.fluid("chilled_coolant")) && ch.out[0].getFluidAmount() == 1920 && ch.charge.getFluidAmount() == 4000 && ch.back.getFluidAmount() == 3840 && ch.calculateStressApplied() == dev.trey.tfmgpetro.Config.unitChillerStress());
        UnitBlockEntity tr = put(l, UnitKind.TRAIN, o.offset(-20, 0, -8), Direction.SOUTH, 3);
        fill(tr, "minecraft:water", 16_000);
        fill(tr, "tfmg:cooling_fluid", 32_000);
        fill(tr, "tfmg:propylene", 20_000);
        tr.seconds(1);
        boolean less = tr.out[0].isEmpty();
        fill(tr, "tfmg:propylene", 24_000);
        // its warm water runs over into the cooling tower through a big pipe, without a pump
        UnitPort warm = tr.ports().stream().filter(p -> p.role() == UnitPort.Role.BACK).findFirst().orElseThrow();
        BlockPos c = tr.at(warm).relative(tr.side(warm.face()));
        var sink = dev.trey.tfmgpetro.pipeline.PipelineSelfTest.testTank(l, c.offset(-2, 0, 4));
        for (int i = 0; i < 4; i++) BigPipeBlock.lay(l, c.south(i), Units.STEEL_PIPE.get(), Direction.SOUTH, 0);
        tr.seconds(3);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: train '{}', ran over {}", tr.look(), sink.getFluidInTank(0));
        check.accept("units: a train of three wants 24,000 mB of refrigerant, then chills for 92,160 SU and lets its warm water run out through a big pipe: " + less + sink.getFluidInTank(0), less && tr.charge.getFluidAmount() == 24_000
                && tr.out[0].getFluid().is(Job.fluid("chilled_coolant")) && sink.getFluidInTank(0).is(Job.fluid("warm_water")) && sink.getFluidInTank(0).getAmount() > 5000 && tr.calculateStressApplied() == 3 * dev.trey.tfmgpetro.Config.unitTrainStress());
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-2, 0, 0), c.offset(2, 4, 8))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        dev.trey.tfmgpetro.tank.TankBuilder.of(l).endOfTick();
        // Create's own pipes and big ones have to take hold of every flange
        StringBuilder loose = new StringBuilder();
        for (UnitBlockEntity u : UnitIndex.of(l).all) {
            u.seconds(1);
            for (UnitPort p : u.ports()) if (!com.simibubi.create.content.fluids.FluidPropagator.hasFluidCapability(l, u.at(p), u.side(p.face())) || !BigPipeBlock.fits(l, u.at(p).relative(u.side(p.face())), u.side(p.face()).getOpposite())) loose.append(u.kind).append(p.role()).append(' ');
        }
        check.accept("units: small and big pipes join every flange " + loose, loose.isEmpty());
        StringBuilder bad = new StringBuilder();
        for (UnitKind k : UnitKind.values()) if (!k.walls()) for (int n = k.tower ? k.least : 1; n <= k.most; n++) {
            var all = UnitPort.of(k, n, 6);
            for (UnitPort x : all) for (UnitPort y : all) if (x != y && x.face() == y.face() && Math.abs(x.r() - y.r()) + Math.abs(x.u() - y.u()) + Math.abs(x.b() - y.b()) < 1) bad.append(k).append(n).append(x.role()).append(y.role()).append(' ');
        }
        check.accept("units: every flange has a place of its own " + bad, bad.isEmpty());
        for (UnitBlockEntity u : java.util.List.copyOf(UnitIndex.of(l).all)) u.fallApart();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-34, 0, -24), o.offset(40, 34, 30))) if (l.getBlockState(p).getBlock() instanceof BigPipeBlock) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        UnitBlockEntity.testing = UnitBlockEntity.pushing = false;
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

        dev.trey.tfmgpetro.dcs.DcsSelfTest.units(l, qu, p.above(10), check);
        l.setBlock(flare, Blocks.AIR.defaultBlockState(), 3);
    }

    /** Screenshot test: name, sections, place, side. */
    public static void scene(ServerLevel l, String[] a) {
        if (a[1].equals("all")) {
            for (UnitBlockEntity u : UnitIndex.of(l).all) TfmgPetro.LOG.info("[shots] pumps unit {} {} at {}, in the world {}: {}", u.kind.id, u.sections(), u.getBlockPos().toShortString(), dev.trey.tfmgpetro.arm.Ports.where(l, u.getBlockPos()), u.look());
            return;
        }
        BlockPos p = new BlockPos(Integer.parseInt(a[3]), Integer.parseInt(a[4]), Integer.parseInt(a[5]));
        switch (a[1]) {
            case "main", "steel" -> BigPipeBlock.lay(l, p, a[1].equals("main") ? Units.PIPE.get() : Units.STEEL_PIPE.get(), Direction.byName(a.length > 6 && Direction.byName(a[6]) != null ? a[6] : "north"), Integer.parseInt(a[2]));
            case "port" -> { // a line of so many pieces out of the flange with this role: @unit port 5 x y z ROLE steel|copper colour
                if (l.getBlockEntity(p) instanceof UnitBlockEntity u) for (UnitPort t : u.ports()) if (t.role().name().equals(a[6])) {
                    for (int i = 1; i <= Integer.parseInt(a[2]); i++) BigPipeBlock.lay(l, u.at(t).relative(u.side(t.face()), i), a[7].equals("steel") ? Units.STEEL_PIPE.get() : Units.PIPE.get(), u.side(t.face()), Integer.parseInt(a[8]));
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
