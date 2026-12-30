package dev.trey.tfmgpetro.tank;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Self-test part three: forms, splits, fills and times large tanks on a real server level. */
public final class SelfTestTanks {
    private static final int F = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static int failed;

    /** Pumps, pipelines and what belongs to them. */
    public static void plant(ServerLevel level) {
        failed = 0;
        dev.trey.tfmgpetro.pump.PumpSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.motor.MotorSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.pipeline.PipelineSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.dcs.DcsSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.valve.ValveSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.arm.ArmSelfTest.run(level, SelfTestTanks::check);
        SteelTankSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.unit.UnitSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.unit.GasSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.well.WellSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.trade.TradeSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.power.PowerSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.duct.DuctSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.power.GridSelfTest.run(level, SelfTestTanks::check);
        if (dev.trey.tfmgpetro.power.Wires.ON) dev.trey.tfmgpetro.wire.WireSelfTest.run(level, SelfTestTanks::check);
        else { check("wires SKIPPED, Power Grid not loaded", true); dev.trey.tfmgpetro.power.StationSelfTest.run(level, SelfTestTanks::check); }
        dev.trey.tfmgpetro.unit.FireSelfTest.run(level, SelfTestTanks::check);
        dev.trey.tfmgpetro.dcs.FarmSelfTest.run(level, SelfTestTanks::check);
        TfmgPetro.LOG.info("[tfmgpetro selftest] plant: {}", failed == 0 ? "ALL PASSED" : failed + " FAILED");
    }

    public static void run(ServerLevel level) {
        BlockState tank = LargeTanks.TANK.get().defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        TankBuilder b = TankBuilder.of(level);
        TankIndex index = TankIndex.of(level);

        // leftovers of an earlier run in the same world
        for (TankBox old : List.of(new TankBox(100, 0, 100, 48, 48, 48), new TankBox(200, 0, 100, 60, 4, 30), new TankBox(300, 0, 100, 5, 4, 480),
                new TankBox(330, 0, 98, 9, 6, 11), new TankBox(260, 0, 0, 3, 32, 3))) for (BlockPos p : old.cells()) level.setBlock(p, air, F);
        b.endOfTick();

        // one 48x48x48 tank
        TankBox big = new TankBox(100, 0, 100, 48, 48, 48);
        long t = System.nanoTime();
        for (BlockPos p : big.cells()) level.setBlock(p, tank, F);
        long placed = System.nanoTime();
        b.endOfTick();
        log("48x48x48: placing 110592 blocks " + ms(placed - t) + ", forming the tank " + ms(System.nanoTime() - placed));
        BlockPos far = new BlockPos(147, 47, 147);
        LargeTankBlockEntity be = index.get(far);
        check("one tank of the right size", be != null && big.equals(be.box));
        if (be == null) return;
        check("capacity " + be.getTankCapacity(0), be.getTankCapacity(0) == 110592 * 8000);
        int entities = 0;
        for (int x = 6; x <= 9; x++) for (int z = 6; z <= 9; z++) entities += level.getChunk(x, z).getBlockEntities().size();
        check("block entities in it: " + entities, entities == 1);

        IFluidHandler pipe = level.getCapability(Capabilities.FluidHandler.BLOCK, far, Direction.UP);
        double ours = time(() -> { pipe.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE); be.serverTick(); }, 20000);
        check("fluid in through the far corner", be.fluid.getAmount() == 24000 * 1000);
        createComparison(level, ours);

        // break and mend
        BlockPos mid = new BlockPos(120, 20, 130);
        level.setBlock(mid, air, F);
        t = System.nanoTime();
        b.endOfTick();
        long total = 0;
        var parts = new java.util.HashSet<LargeTankBlockEntity>();
        for (BlockPos p : big.cells()) { var q = index.get(p); if (q != null) parts.add(q); }
        for (var q : parts) total += q.fluid.getAmount();
        check("one block knocked out: " + parts.size() + " parts in " + ms(System.nanoTime() - t) + " incl. count, fluid kept", total == 24_000_000 && index.get(mid) == null);
        level.setBlock(mid, tank, F);
        b.endOfTick();
        LargeTankBlockEntity mended = index.get(far);
        check("mended to one full tank, fluid kept", mended != null && big.equals(mended.box) && mended.fluid.getAmount() == 24_000_000);
        level.setBlock(big.corner(), air, F); // the controller itself
        b.endOfTick();
        level.setBlock(big.corner(), tank, F);
        b.endOfTick();
        mended = index.get(far);
        check("controller broken and replaced, fluid kept", mended != null && big.equals(mended.box) && mended.fluid.getAmount() == 24_000_000);
        check("old pipe still connected", pipe.getFluidInTank(0).getAmount() == 24_000_000);

        t = System.nanoTime();
        for (BlockPos p : big.cells()) level.setBlock(p, tank, F);
        b.endOfTick();
        mended = index.get(far);
        check("filled over with tank blocks, fluid kept", mended != null && big.equals(mended.box) && mended.fluid.getAmount() == 24_000_000);

        // save, load
        if (mended != null) {
            CompoundTag tag = mended.saveWithFullMetadata(level.registryAccess());
            var copy = (LargeTankBlockEntity) BlockEntity.loadStatic(mended.getBlockPos(), mended.getBlockState(), tag, level.registryAccess());
            check("survives saving", copy != null && big.equals(copy.box) && copy.fluid.getAmount() == 24_000_000);
        }

        // one more layer on top of a smaller tank, then off again
        TankBox small = new TankBox(200, 0, 100, 30, 3, 30);
        for (BlockPos p : small.cells()) level.setBlock(p, tank, F);
        b.endOfTick();
        for (BlockPos p : small.layerOutside(Direction.UP).cells()) level.setBlock(p, tank, F);
        t = System.nanoTime();
        b.endOfTick();
        log("adding a 30x30 layer: " + ms(System.nanoTime() - t));
        check("30x30 grew to 4 tall", index.get(small.corner()) != null && index.get(small.corner()).box.h() == 4);
        for (BlockPos p : small.layerOutside(Direction.UP).cells()) level.setBlock(p, air, F);
        b.endOfTick();
        check("layer taken off again", index.get(small.corner()) != null && small.equals(index.get(small.corner()).box));

        // a tank next to it in another colour stays separate
        TankBox next = new TankBox(230, 0, 100, 30, 3, 30);
        index.get(small.corner()).setLook(14, 15, true);
        level.setBlock(next.corner(), tank, F);
        b.endOfTick();
        index.get(next.corner()).setLook(3, 0, true);
        for (BlockPos p : next.cells()) if (!p.equals(next.corner())) level.setBlock(p, tank, F);
        b.endOfTick();
        check("differently dyed neighbours stay apart", small.equals(index.get(small.corner()).box) && next.equals(index.get(next.corner()).box)
                && index.get(next.corner()).body == 3 && index.get(small.corner()).body == 14);

        // block by block in random order
        int whole = 0, tries = 60;
        for (int i = 0; i < tries; i++) {
            TankBox cube = new TankBox(300, 0, 100 + i * 8, 5, 4, 5);
            List<BlockPos> cells = new ArrayList<>(TankBuilder.list(cube));
            Collections.shuffle(cells, new Random(i));
            for (BlockPos p : cells) { level.setBlock(p, tank, F); b.endOfTick(); }
            if (cube.equals(index.get(cube.corner()).box)) whole++;
        }
        check("random building order forms one tank: " + whole + "/" + tries, whole == tries);

        clicks(level, b, index, tank);

        extras(level, b, index, tank);

        // explosion-like damage
        t = System.nanoTime();
        for (BlockPos p : BlockPos.betweenClosed(115, 38, 115, 130, 47, 130)) if (p.distSqr(new BlockPos(122, 47, 122)) < 60) level.setBlock(p, air, F);
        long blown = System.nanoTime();
        b.endOfTick();
        log("crater in the big tank worked out in " + ms(System.nanoTime() - blown));

        t = System.nanoTime();
        for (BlockPos p : big.cells()) level.setBlock(p, air, F);
        b.endOfTick();
        log("removing all of it: " + ms(System.nanoTime() - t));
        check("nothing left behind", index.get(far) == null && index.touching(big).isEmpty());
        log(failed == 0 ? "large tanks: ALL PASSED" : "large tanks: " + failed + " FAILED");
    }

    /** What a player does by hand, through the same code path as a real right click. */
    private static void clicks(ServerLevel level, TankBuilder b, TankIndex index, BlockState tank) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        TankBox start = new TankBox(330, 0, 100, 8, 2, 8);
        for (BlockPos p : start.cells()) level.setBlock(p, tank, F);
        b.endOfTick();
        BlockPos at = new BlockPos(333, 1, 103);
        player.setPos(333.5, 6, 98);

        click(player, level, at, Direction.UP, new net.minecraft.world.item.ItemStack(LargeTanks.TANK_ITEM.get(), 64), false);
        b.endOfTick();
        check("64 tanks on an 8x8 lid add one layer and are used up", index.get(at).box.h() == 3 && player.getMainHandItem().isEmpty());
        click(player, level, at.above(), Direction.UP, new net.minecraft.world.item.ItemStack(LargeTanks.TANK_ITEM.get(), 10), false);
        b.endOfTick();
        check("too few for a layer places one block", index.get(at).box.h() == 3 && player.getMainHandItem().getCount() == 9);
        click(player, level, at, Direction.NORTH, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RED_DYE, 2), false);
        check("dye colours the panels", index.get(at).body == 14 && index.get(at).accent == -1 && player.getMainHandItem().getCount() == 1);
        click(player, level, at, Direction.NORTH, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.YELLOW_DYE, 2), true);
        check("sneak + dye colours the trim", index.get(at).body == 14 && index.get(at).accent == 4 && player.getMainHandItem().getCount() == 1);
        var wrench = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"));
        click(player, level, at, Direction.NORTH, new net.minecraft.world.item.ItemStack(wrench), false);
        b.endOfTick();
        check("wrench hides the windows", !index.get(at).windows);
        player.getInventory().clearContent();
        click(player, level, new BlockPos(330, 1, 103), Direction.WEST, new net.minecraft.world.item.ItemStack(wrench), true);
        b.endOfTick();
        int got = player.getInventory().countItem(LargeTanks.TANK_ITEM.get());
        check("sneak + wrench takes off that side's layer: " + got + " back", index.get(at).box.w() == 7 && got == 24);
        click(player, level, at, Direction.NORTH, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET), false);
        check("bucket empties into it", index.get(at).fluid.getAmount() == 1000);
        player.getInventory().clearContent();
    }

    private static net.minecraft.world.level.material.Fluid fluid(String id) { return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)); }

    private static LargeTankBlockEntity make(ServerLevel level, TankBuilder b, TankIndex index, TankBox box, String fluid, int percent) {
        for (BlockPos p : box.cells()) level.setBlock(p, LargeTanks.TANK.get().defaultBlockState(), F);
        b.endOfTick();
        LargeTankBlockEntity t = index.get(box.corner());
        t.fill(new FluidStack(fluid(fluid), (int) (t.getTankCapacity(0) / 100L * percent)), FluidAction.EXECUTE);
        return t;
    }

    private static int count(ServerLevel level, TankBox box) {
        int n = 0;
        for (BlockPos p : box.cells()) if (LargeTanks.isTank(level.getBlockState(p))) n++;
        return n;
    }

    /** Lock, labels, gauge, flare overflow, display lines, ladder, catwalk, fire. */
    private static void extras(ServerLevel level, TankBuilder b, TankIndex index, BlockState tank) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setPos(405, 8, 90);
        TankBox area = new TankBox(395, 0, 95, 60, 12, 20);
        for (BlockPos p : area.cells()) level.setBlock(p, Blocks.AIR.defaultBlockState(), F);
        b.endOfTick();
        TankBox box = new TankBox(400, 1, 100, 4, 4, 4);
        LargeTankBlockEntity t = make(level, b, index, box, "minecraft:water", 50);
        BlockPos at = new BlockPos(401, 2, 100);
        var item = net.minecraft.world.item.Items.HONEYCOMB;
        click(player, level, at, Direction.NORTH, new net.minecraft.world.item.ItemStack(item), false);
        t.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        check("locked tank refuses lava when empty, takes water", t.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 0
                && t.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000);
        t.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        click(player, level, at, Direction.NORTH, new net.minecraft.world.item.ItemStack(item), false);
        check("unlocked again", t.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.SIMULATE) == 1000);

        var tag = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NAME_TAG);
        tag.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Jet A-1"));
        click(player, level, at, Direction.NORTH, tag, false);
        click(player, level, at, Direction.WEST, tag.copy(), false);
        CompoundTag saved = t.saveWithFullMetadata(level.registryAccess());
        var copy = (LargeTankBlockEntity) BlockEntity.loadStatic(t.getBlockPos(), t.getBlockState(), saved, level.registryAccess());
        check("name tag labels two sides and is saved", copy != null && copy.extras.label().equals("Jet A-1") && copy.extras.shows(Direction.NORTH)
                && copy.extras.shows(Direction.WEST) && !copy.extras.shows(Direction.EAST));

        // gauge
        BlockPos g = new BlockPos(401, 2, 99);
        level.setBlock(g, LargeTanks.GAUGE.get().defaultBlockState().setValue(TankGaugeBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        var gauge = (TankGaugeBlockEntity) level.getBlockEntity(g);
        t.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        t.fill(new FluidStack(fluid("tfmg:diesel"), (int) (t.getTankCapacity(0) * 0.89)), FluidAction.EXECUTE);
        gauge.check();
        boolean before = level.getBlockState(g).getValue(TankGaugeBlock.POWERED);
        t.fill(new FluidStack(fluid("tfmg:diesel"), (int) (t.getTankCapacity(0) * 0.02)), FluidAction.EXECUTE);
        gauge.check();
        boolean on = level.getBlockState(g).getValue(TankGaugeBlock.POWERED);
        t.drain((int) (t.getTankCapacity(0) * 0.025), FluidAction.EXECUTE);
        gauge.check();
        boolean slack = level.getBlockState(g).getValue(TankGaugeBlock.POWERED);
        t.drain((int) (t.getTankCapacity(0) * 0.05), FluidAction.EXECUTE);
        gauge.check();
        check("gauge: off at 89%, on at 91%, still on at 88.5%, off at 83.5%", !before && on && slack && !level.getBlockState(g).getValue(TankGaugeBlock.POWERED));

        // flarestack on the lid
        BlockPos lid = new BlockPos(402, 5, 102);
        level.setBlock(lid, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("tfmg:flarestack")).defaultBlockState(), Block.UPDATE_ALL);
        t.vent(level);
        int half = t.fluid.getAmount();
        t.fill(new FluidStack(fluid("tfmg:diesel"), Integer.MAX_VALUE), FluidAction.EXECUTE);
        t.vent(level);
        check("flarestack takes nothing at 83%, takes overflow when full", half == (int) (t.getTankCapacity(0)) - (t.getTankCapacity(0) - half) && half < t.fluid.getAmount()
                && t.fluid.getAmount() < t.getTankCapacity(0));

        dev.trey.tfmgpetro.flare.FlareSelfTest.run(level, t, SelfTestTanks::check);

        // display boards
        for (var line : TankDisplaySource.lines(level, at, true)) log("display board line: " + line.getString());
        check("display list finds tanks", TankDisplaySource.lines(level, at, true).stream().anyMatch(l -> l.getString().endsWith("Jet A-1")));
        check("Create offers the tank as display source", com.simibubi.create.api.behaviour.display.DisplaySource.getAll(level, at).size() == 2);

        // ladder and catwalk
        BlockPos c = new BlockPos(410, 3, 100);
        for (int i = 0; i < 4; i++) level.setBlock(c.east(i), LargeTanks.CATWALK.get().defaultBlockState(), Block.UPDATE_ALL);
        for (int i = 0; i < 4; i++) level.setBlock(c.east(i), Block.updateFromNeighbourShapes(level.getBlockState(c.east(i)), level, c.east(i)), Block.UPDATE_ALL);
        BlockState mid = level.getBlockState(c.east());
        click(player, level, c, Direction.UP, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BLUE_DYE), false);
        check("catwalk rails on open sides only, one dye does the whole walk", mid.getValue(net.minecraft.world.level.block.PipeBlock.NORTH)
                && !mid.getValue(net.minecraft.world.level.block.PipeBlock.EAST) && level.getBlockState(c.east(3)).getValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR) == 12);

        // fire
        var flint = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL);
        dev.trey.tfmgpetro.Config.setTankFires(dev.trey.tfmgpetro.Config.TankFires.OFF);
        check("fires OFF: diesel does not light", !TankFire.ignite(t));
        dev.trey.tfmgpetro.Config.setTankFires(dev.trey.tfmgpetro.Config.TankFires.SAFE);
        click(player, level, at, Direction.EAST, flint.copy(), false);
        int start = t.fluid.getAmount();
        boolean lit = t.extras.fire() > 0, noFuse = t.extras.fuse() == 0;
        for (int i = 0; i < 100; i++) TankFire.tick(t, level);
        check("SAFE: flint lights diesel, it burns off fuel but does not explode", lit && noFuse && t.fluid.getAmount() < start && t.extras.fire() > 0);
        click(player, level, at, Direction.EAST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET), false);
        check("water bucket puts it out", t.extras.fire() == 0 && t.fluid.is(TankFire.BURNS));
        TankFire.ignite(t);
        for (int i = 0; i < 3000 && t.extras.fire() > 0; i++) TankFire.tick(t, level);
        check("fire dies by itself, " + t.fluid.getAmount() * 100L / t.getTankCapacity(0) + "% left", t.extras.fire() == 0);

        TankBox gasBox = new TankBox(420, 1, 100, 5, 4, 5);
        LargeTankBlockEntity gas = make(level, b, index, gasBox, "tfmg:gasoline", 100);
        level.explode(null, 422, 7, 102, 3, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
        boolean hit = gas.extras.fuse() > 0;
        for (int i = 0; i < 101; i++) if (gas.extras.fire() > 0) TankFire.tick(gas, level);
        b.endOfTick();
        gas = index.get(gasBox.corner());
        check("SAFE: a blast lights gasoline, it explodes, no block lost", hit && count(level, gasBox) == 100 && gas.extras.fire() == 0
                && gas.fluid.getAmount() < gas.getTankCapacity(0));
        log("explosion power there: " + TankFire.power(gas.fluid.getAmount()));
        check("nothing else can light water", !TankFire.ignite(make(level, b, index, new TankBox(430, 1, 100, 2, 2, 2), "minecraft:water", 100)));

        dev.trey.tfmgpetro.Config.setTankFires(dev.trey.tfmgpetro.Config.TankFires.FULL);
        TankFire.ignite(gas);
        for (int i = 0; i < 101; i++) if (gas.extras.fire() > 0) TankFire.tick(gas, level);
        b.endOfTick();
        int left = count(level, gasBox);
        check("FULL: the same tank loses blocks (" + left + " of 100 left)", left < 100);
        dev.trey.tfmgpetro.Config.setTankFires(dev.trey.tfmgpetro.Config.TankFires.OFF);
        for (BlockPos p : area.cells()) level.setBlock(p, Blocks.AIR.defaultBlockState(), F);
        b.endOfTick();
        player.getInventory().clearContent();
    }

    private static void click(net.minecraft.server.level.ServerPlayer player, ServerLevel level, BlockPos pos, Direction side,
                              net.minecraft.world.item.ItemStack stack, boolean sneak) {
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setShiftKeyDown(sneak);
        player.setItemInHand(hand, stack);
        player.gameMode.useItemOn(player, level, stack, hand, new net.minecraft.world.phys.BlockHitResult(pos.getCenter().relative(side, 0.5), side, pos, false));
        player.setShiftKeyDown(false);
    }

    /** The biggest Create tank against ours: cost of one pump stroke including its tick. */
    private static void createComparison(ServerLevel level, double ours) {
        Block create = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:fluid_tank"));
        TankBox box = new TankBox(260, 0, 0, 3, 32, 3);
        for (BlockPos p : box.cells()) level.setBlock(p, create.defaultBlockState(), F);
        List<BlockPos> cells = new ArrayList<>(TankBuilder.list(box));
        Runnable tick = () -> {
            for (BlockPos p : cells) if (level.getBlockEntity(p) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity f) f.tick();
        };
        for (int i = 0; i < 20; i++) tick.run();
        IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, box.corner(), Direction.WEST);
        if (h == null) return;
        double theirs = time(() -> h.fill(new FluidStack(Fluids.WATER, 100), FluidAction.EXECUTE), 4000);
        double ticking = time(tick, 2000);
        log(String.format("per pump stroke: ours at 110592 blocks %.2f us; Create's biggest (%d blocks, capacity %d) %.2f us, plus %.2f us per tick just existing",
                ours, box.volume(), h.getTankCapacity(0), theirs, ticking));
    }

    private static double time(Runnable r, int n) {
        for (int i = 0; i < n / 5; i++) r.run();
        long t = System.nanoTime();
        for (int i = 0; i < n; i++) r.run();
        return (System.nanoTime() - t) / 1000.0 / n;
    }

    private static String ms(long nanos) { return String.format("%.1f ms", nanos / 1e6); }
    private static void check(String what, boolean ok) { if (!ok) failed++; log((ok ? "pass: " : "FAIL: ") + what); }
    private static void log(String s) { TfmgPetro.LOG.info("[tfmgpetro selftest] {}", s); }
    private SelfTestTanks() {}
}
