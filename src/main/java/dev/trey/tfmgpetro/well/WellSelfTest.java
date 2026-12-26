package dev.trey.tfmgpetro.well;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.unit.Job;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** Real holes in real ground, down through the bedrock. */
public final class WellSelfTest {
    /** The nearest place of a kind. */
    private static BlockPos place(ServerLevel l, int from, Predicate<Field> what) {
        for (int r = 0; r < 4000; r += 40) for (int z = -r; z <= r; z += 40) if (what.test(Field.at(l, from + r, z))) return new BlockPos(from + r, 0, z);
        throw new IllegalStateException("no such place");
    }

    /** A block of stone up to y 0 with a rig three above it. */
    private static RigBlockEntity rig(ServerLevel l, BlockPos p, int gap) {
        for (int x = -16; x <= 16; x += 16) for (int z = -16; z <= 16; z += 16) l.getChunk(p.offset(x, 0, z));
        int low = l.getMinBuildHeight();
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, low, -2), p.offset(2, 0, 2))) l.setBlock(q, (q.getY() < low + 3 ? Blocks.BEDROCK : q.getY() < -40 ? Blocks.DEEPSLATE : Blocks.STONE).defaultBlockState(), 2);
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, 1, -2), p.offset(2, 8, 2))) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        l.setBlock(p.above(1 + gap), Wells.RIG.get().defaultBlockState(), 3);
        RigBlockEntity r = (RigBlockEntity) l.getBlockEntity(p.above(1 + gap));
        r.setSpeed(256);
        return r;
    }

    private static void fill(RigBlockEntity r, int casing) {
        r.hatch.insertItem(0, new ItemStack(Wells.BIT.get()), false);
        for (int i = 0; i < 2; i++) r.hatch.insertItem(1, new ItemStack(Wells.PIPE.get(), 10), false);
        for (int n = casing; n > 0; n -= 64) r.hatch.insertItem(2, new ItemStack(Wells.CASING_ITEM.get(), Math.min(64, n)), false);
        r.mud.fill(Job.of("drilling_mud", 8000), FluidAction.EXECUTE);
    }

    private static void drill(RigBlockEntity r, int most) {
        r.look();
        for (int i = 0; i < most && r.drills(); i++) r.step();
    }

    private static WellheadBlockEntity well(ServerLevel l, BlockPos p) {
        RigBlockEntity r = rig(l, p, 2);
        fill(r, 128);
        drill(r, 200);
        return l.getBlockEntity(p.above()) instanceof WellheadBlockEntity w ? w : null;
    }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        int oil = 0, gas = 0, both = 0, shale = 0, none = 0;
        for (int i = 0; i < 40_000; i++) {
            Field f = Field.at(l, i % 200 * 97 - 9000, i / 200 * 89 - 9000);
            if (f.empty()) none++; else if (f.tight()) shale++; else if (f.oil() > 0 && f.gas() > 0) both++; else if (f.oil() > 0) oil++; else gas++;
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] fields: oil {}%, gas {}%, both {}%, shale {}%, nothing {}%", oil / 400, gas / 400, both / 400, shale / 400, none / 400);
        check.accept("fields: every kind is there, and there are places with nothing", oil > 3000 && gas > 3000 && both > 400 && shale > 6000 && none > 3000 && Field.at(l, 1234, 567).equals(Field.at(l, 1234, 567)) && java.util.stream.IntStream.range(0, 50).anyMatch(i -> !Field.at(l.getSeed(), i * 97, 0).equals(Field.at(l.getSeed() + 1, i * 97, 0))));
        ScannerItem.Map map = ScannerItem.scan(l, new BlockPos(500, 60, 500));
        check.accept("scanner: its middle is where you stand", map.cells()[ScannerItem.HALF * ScannerItem.SIDE + ScannerItem.HALF] == Field.at(l, 500, 500).pack());

        Wellbook.of(l).clear();
        // ---- the rig
        int low = l.getMinBuildHeight();
        BlockPos o = place(l, 6000, f -> f.oil() > 60 && f.gas() == 0 && !f.tight());
        RigBlockEntity r = rig(l, o, 2);
        r.look();
        String bare = r.why();
        fill(r, 40);
        l.setBlock(o.below(20), Blocks.OAK_PLANKS.defaultBlockState(), 2);
        drill(r, 200);
        String stopped = r.why();
        boolean kept = l.getBlockState(o.below(20)).is(Blocks.OAK_PLANKS) && l.getBlockState(o.below(19)).is(Wells.CASING.get());
        l.setBlock(o.below(20), Blocks.STONE.defaultBlockState(), 2);
        drill(r, 200);
        String empty = r.why();
        check.accept("rig: says what is missing, stops at what somebody has built and leaves it: " + bare + " / " + stopped + " / " + empty, bare.startsWith("no_bit") && stopped.startsWith("in_the_way") && kept && empty.startsWith("no_casing"));
        // another rig goes on where this one stopped
        l.destroyBlock(r.getBlockPos(), false);
        r = rigAgain(l, o);
        fill(r, 64);
        r.look();
        int from = r.depth();
        drill(r, 200);
        boolean lined = true;
        for (int y = 0; y > low; y--) lined &= l.getBlockState(o.atY(y)).is(Wells.CASING.get());
        check.accept("rig: goes on at " + from + " blocks, through the bedrock to the bottom, lines the hole and leaves a wellhead: " + r.why(), from == 40 && r.why().startsWith("finished") && lined && l.getBlockState(o.above()).is(Wells.WELLHEAD.get()) && r.bit.getDamageValue() > 40);
        boolean theirs = l.getBlockState(o.atY(low)).is(Wells.deposit()) && Wells.deposit() != Blocks.AIR;
        WellheadBlockEntity w = (WellheadBlockEntity) l.getBlockEntity(o.above());
        w.second();
        var back = l.getCapability(Capabilities.FluidHandler.BLOCK, o.above(), Direction.SOUTH);
        var front = l.getCapability(Capabilities.FluidHandler.BLOCK, o.above(), Direction.NORTH);
        int o1 = back.getFluidInTank(0).getAmount();
        check.accept("well: oil flows by itself, at the back: " + w.oilFlow() + " mB per tick, " + w.field, o1 > 0 && back.getFluidInTank(0).is(Job.of("tfmg:crude_oil", 1).getFluid()) && front.getFluidInTank(0).isEmpty() && w.oilFlow() == Math.round(Config.wellOil() * w.field.oil() / 100.0));
        double p0 = w.pressure;
        for (int i = 0; i < 40_000; i++) { back.drain(100_000, FluidAction.EXECUTE); w.second(); }
        double p1 = w.pressure;
        int weak = w.oilFlow();
        w.setSpeed(256);
        back.drain(100_000, FluidAction.EXECUTE);
        w.second();
        int pumped = w.oilFlow();
        w.setSpeed(0);
        check.accept("well: weakens to a steady rest and no further, a shaft on top brings it up again: " + p0 + " to " + p1 + ", " + weak + " then " + pumped, p0 > 0.99 && Math.abs(p1 - Config.declineTo()) < 0.01 && weak > 0 && pumped > weak * 2);
        l.setBlock(o.above().east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        back.drain(100_000, FluidAction.EXECUTE);
        w.second();
        boolean shut = w.oilFlow() == 0;
        l.setBlock(o.above().east(), Blocks.AIR.defaultBlockState(), 3);
        w.second();
        Map<String, Double> read = new HashMap<>();
        Kind.WELL.testRead(l, o.above(), read);
        Kind.WELL.write(l, o.above(), "on", 0);
        back.drain(100_000, FluidAction.EXECUTE);
        w.second();
        boolean held = w.oilFlow() == 0;
        Kind.WELL.write(l, o.above(), "on", 1);
        check.accept("well: shut by redstone and from the control room: " + read, shut && held && read.get("oil") > 0 && read.get("on") == 1);

        // TFMG's own pumpjack on the same hole
        l.setBlock(o.above(), Blocks.AIR.defaultBlockState(), 3);
        String found = "nothing";
        Block base = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("tfmg:pumpjack_base"));
        l.setBlock(o.above(), base.defaultBlockState(), 3);
        try {
            var be = l.getBlockEntity(o.above());
            be.getClass().getMethod("findDeposit").invoke(be);
            found = String.valueOf(be.getClass().getField("deposit").get(be));
        } catch (ReflectiveOperationException | NullPointerException e) { found = e.toString(); }
        check.accept("well: a pumpjack of TFMG finds its oil at the bottom through our casing: " + found, theirs && found.equals(String.valueOf(o.atY(low))));
        l.setBlock(o.above(), Blocks.AIR.defaultBlockState(), 3);
        r = rigAgain(l, o);
        fill(r, 1);
        r.look();
        r.look();
        w = (WellheadBlockEntity) l.getBlockEntity(o.above());
        check.accept("well: a new wellhead on an old hole does not make it new: " + (w == null ? null : w.pressure), w != null && Math.abs(w.pressure - p1) < 0.01);

        // ---- gas, and two wells close together
        BlockPos g = place(l, 10_000, f -> f.gas() > 60 && f.oil() == 0 && !f.tight());
        WellheadBlockEntity gw = well(l, g);
        gw.second();
        int alone = gw.gasFlow();
        var gasOut = l.getCapability(Capabilities.FluidHandler.BLOCK, g.above(), Direction.NORTH);
        boolean raw = gasOut.getFluidInTank(0).is(Job.of("raw_gas", 1).getFluid());
        WellheadBlockEntity near = well(l, g.offset(10, 0, 0));
        near.second();
        gasOut.drain(100_000, FluidAction.EXECUTE);
        gw.second();
        check.accept("well: raw gas at the front, and a second well next to it halves it: " + alone + " then " + gw.gasFlow(), raw && l.getBlockState(g.atY(low)).is(Wells.TAPPED.get()) && alone > 90 && Math.abs(gw.gasFlow() - alone / 2) <= 1);

        // ---- shale
        BlockPos s = place(l, 14_000, f -> f.tight() && f.gas() > 60);
        WellheadBlockEntity sw = well(l, s);
        sw.second();
        boolean nothing = sw.gasFlow() == 0 && sw.status().getString().length() > 5;
        var in = l.getCapability(Capabilities.FluidHandler.BLOCK, s.above(), Direction.NORTH.getCounterClockWise());
        boolean only = in.fill(Job.of("frac_fluid", 1000), FluidAction.EXECUTE) == 0;
        for (int i = 0; i < 10; i++) { in.fill(Job.of("pressurized_frac_fluid", 1000), FluidAction.EXECUTE); sw.second(); }
        double slow = sw.pumped;
        int seconds = 0;
        while (!sw.cracked && seconds < 1000) { in.fill(Job.of("pressurized_frac_fluid", Config.fracRate() * 20), FluidAction.EXECUTE); sw.second(); seconds++; }
        sw.second();
        var left = l.getCapability(Capabilities.FluidHandler.BLOCK, s.above(), Direction.NORTH.getClockWise());
        check.accept("shale: gives nothing until it is fracked, too slowly most leaks away, then it flows and gives dirty water back: " + (int) slow + " of 10000, then " + seconds + " s, " + sw.gasFlow() + " mB, " + left.getFluidInTank(0), nothing && only && Math.abs(slow - 2000) < 1 && sw.cracked && seconds > 100 && seconds < 160 && sw.gasFlow() > 90 && left.getFluidInTank(0).is(Job.of("produced_water", 1).getFluid()) && left.getFluidInTank(0).getAmount() > 150_000);
        var gasS = l.getCapability(Capabilities.FluidHandler.BLOCK, s.above(), Direction.NORTH);
        for (int i = 0; i < 40_000; i++) { gasS.drain(100_000, FluidAction.EXECUTE); sw.second(); }
        double tired = sw.pressure;
        while (sw.pressure < 0.9 && seconds < 2000) { in.fill(Job.of("pressurized_frac_fluid", Config.fracRate() * 20), FluidAction.EXECUTE); sw.second(); seconds++; }
        check.accept("shale: never runs dry, and a second frack brings it back: " + tired + " to " + sw.pressure, Math.abs(tired - Config.declineTo()) < 0.01 && sw.pressure > 0.99);
        var saved = sw.saveWithoutMetadata(l.registryAccess());
        WellheadBlockEntity again = new WellheadBlockEntity(s.above(), l.getBlockState(s.above()));
        again.loadWithComponents(saved, l.registryAccess());
        l.setBlock(s, Blocks.STONE.defaultBlockState(), 3);
        gasS.drain(100_000, FluidAction.EXECUTE);
        sw.second();
        check.accept("well: is saved, and gives nothing once it is off its hole", again.cracked && again.field.equals(sw.field) && sw.gasFlow() == 0);

        long t0 = System.nanoTime();
        for (int i = 0; i < 20_000; i++) gw.second();
        long t1 = System.nanoTime();
        for (int i = 0; i < 200; i++) ScannerItem.scan(l, g);
        long t2 = System.nanoTime();
        TfmgPetro.LOG.info("[tfmgpetro selftest] a well costs {} ns once a second, a scan {} us", (t1 - t0) / 20_000, (t2 - t1) / 200_000);
        for (BlockPos p : new BlockPos[]{o, g, g.offset(10, 0, 0), s}) l.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 3);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(30)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static RigBlockEntity rigAgain(ServerLevel l, BlockPos p) {
        l.setBlock(p.above(3), Blocks.AIR.defaultBlockState(), 2);
        l.setBlock(p.above(3), Wells.RIG.get().defaultBlockState(), 3);
        RigBlockEntity r = (RigBlockEntity) l.getBlockEntity(p.above(3));
        r.setSpeed(256);
        return r;
    }

    /** Screenshot test: a rig wherever it is now, on the ground or on a ship. */
    public static void scene(ServerLevel l, String[] a) {
        var rigs = new java.util.ArrayList<RigBlockEntity>();
        for (var h : RigBlockEntity.ALL) if (!h.isRemoved() && h.getLevel() == l) rigs.add(h);
        for (RigBlockEntity r : rigs) {
            if (a[1].equals("fill")) fill(r, 128);
            TfmgPetro.LOG.info("[shots] rig at {} says {} mouth {} depth {} speed {}", r.getBlockPos(), r.why(), r.mouth(), r.depth(), r.getSpeed());
        }
        if (a[1].equals("well")) {
            BlockPos p = new BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]));
            TfmgPetro.LOG.info("[shots] at {}: {} {}", p, l.getBlockState(p), l.getBlockEntity(p) instanceof WellheadBlockEntity w ? w.field + " " + w.status().getString() : "");
        }
        if (a[1].equals("scan")) { var p = l.getServer().getPlayerList().getPlayers().getFirst(); net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, ScannerItem.scan(l, new BlockPos(3000, 60, 1200))); }
    }

    private WellSelfTest() {}
}
