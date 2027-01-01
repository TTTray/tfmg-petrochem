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
import net.neoforged.neoforge.fluids.FluidStack;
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
// a skid beside it: reel, pump heads and a mixer in a row, tanks and a barrel against them
        BlockPos k = s.offset(4, 1, 0);
        l.setBlock(k, Wells.INTERFACE.get().defaultBlockState().setValue(InterfaceBlock.FACING, Direction.WEST), 3);
        InterfaceBlockEntity reel = (InterfaceBlockEntity) l.getBlockEntity(k);
        Wellbook.of(l).remove(sw.getBlockPos()); // as in a copied world: it stands there, but nobody listed it
        for (int i = 0; i < 4; i++) reel.second();
        boolean lost = reel.well() == null;
        sw.second();
        for (int i = 0; i < 4; i++) reel.second(); // stands still, hooks up, looks round
        check.accept("skid: finds a well that was not on the list as soon as the well has run once", lost && sw.getBlockPos().equals(reel.well()));
        String alone2 = reel.why();
        Block tank = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:fluid_tank"));
        FracBlockEntity[] row = new FracBlockEntity[4];
        for (int i = 0; i < 4; i++) {
            l.setBlock(k.east(i + 1), (i < 3 ? Wells.PUMP : Wells.MIXER).get().defaultBlockState(), 3);
            row[i] = (FracBlockEntity) l.getBlockEntity(k.east(i + 1));
        }
        reel.second();
        String stands = reel.why();
        for (FracBlockEntity f : row) f.setSpeed(256);
        reel.second();
        String bare2 = reel.why();
        BlockPos m = k.east(4);
        l.setBlock(m.above(), tank.defaultBlockState(), 3);
        l.setBlock(m.north(), tank.defaultBlockState(), 3);
        l.setBlock(m.south(), Blocks.BARREL.defaultBlockState(), 3);
        l.setBlock(k.above(), tank.defaultBlockState(), 3);
        var water = l.getCapability(Capabilities.FluidHandler.BLOCK, m.above(), Direction.DOWN);
        var glycol = l.getCapability(Capabilities.FluidHandler.BLOCK, m.north(), Direction.SOUTH);
        var barrel = l.getCapability(Capabilities.ItemHandler.BLOCK, m.south(), Direction.NORTH);
        var dirt = l.getCapability(Capabilities.FluidHandler.BLOCK, k.above(), Direction.DOWN);
        glycol.fill(Job.of("ethylene_glycol", 8000), FluidAction.EXECUTE);
        for (int i = 0; i < 10; i++) barrel.insertItem(i, new ItemStack(Items.SAND, 64), false);
        check.accept("skid: a reel finds the well and says what is missing: " + alone2 + " / " + stands + " / " + bare2, alone2.equals("no_pumps") && stands.equals("no_rotation") && bare2.equals("no_fluid") && s.above().equals(reel.well()));
        // one pump head stands still: too slow
        row[2].setSpeed(0);
        for (int i = 0; i < 10; i++) { water.fill(Job.of("minecraft:water", 8000), FluidAction.EXECUTE); reel.second(); sw.second(); }
        String slowly = reel.why();
        double slow = sw.pumped;
        row[2].setSpeed(256);
        int seconds = 0, sandBefore = 0, sandAfter = 0;
        for (int i = 0; i < 27; i++) sandBefore += barrel.getStackInSlot(i).getCount();
        while (!sw.cracked && seconds < 1000) { water.fill(Job.of("minecraft:water", 8000), FluidAction.EXECUTE); reel.second(); sw.second(); dirt.drain(100_000, FluidAction.EXECUTE); seconds++; }
        for (int i = 0; i < 27; i++) sandAfter += barrel.getStackInSlot(i).getCount();
        reel.second();
        reel.second();
        FluidStack back2 = dirt.getFluidInTank(0).copy();
        sw.second();
        check.accept("skid: two pump heads are too slow and most leaks away, three crack the rock with a block of sand a bucket and get dirty water back: " + slowly + " " + (int) slow + " of 20000, then " + seconds + " s, sand " + sandBefore + " to " + sandAfter + ", " + sw.gasFlow() + " mB of gas, back " + back2 + ", " + reel.why(),
                nothing && slowly.equals("slow") && Math.abs(slow - 4000) < 1 && sw.cracked && seconds > 120 && seconds < 150 && Math.abs(sandBefore - sandAfter - 396) < 70 && sw.gasFlow() > 90 && back2.is(Job.of("produced_water", 1).getFluid()) && (reel.why().equals("fresh") || reel.why().equals("takes_back")));
        var gasS = l.getCapability(Capabilities.FluidHandler.BLOCK, s.above(), Direction.NORTH);
        for (int i = 0; i < 40_000; i++) { gasS.drain(100_000, FluidAction.EXECUTE); sw.second(); }
        double tired = sw.pressure;
        // mixed at home this time, in a tank against a pump head
        for (int i = 0; i < 4; i++) l.setBlock(i == 0 ? m : i == 1 ? m.above() : i == 2 ? m.north() : m.south(), Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(k.east(2).above(), tank.defaultBlockState(), 3);
        var ready = l.getCapability(Capabilities.FluidHandler.BLOCK, k.east(2).above(), Direction.DOWN);
        while (sw.pressure < 0.95 && seconds < 2000) { ready.fill(Job.of("frac_fluid", 8000), FluidAction.EXECUTE); reel.second(); sw.second(); dirt.drain(100_000, FluidAction.EXECUTE); seconds++; }
        check.accept("shale: never runs dry, and a second frack with fluid from a tank brings it back: " + tired + " to " + sw.pressure, Math.abs(tired - Config.declineTo()) < 0.01 && sw.pressure > 0.99);
        // his way: Frac Fluid out of a Basin under a Mechanical Mixer, right beside a pump head
        BlockPos h = k.offset(2, 0, 6);
        l.setBlock(h, Wells.PUMP.get().defaultBlockState(), 3);
        l.setBlock(h.east(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:basin")).defaultBlockState(), 3);
        l.setBlock(h.east().above(2), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_mixer")).defaultBlockState(), 3);
        var basin = (com.simibubi.create.content.processing.basin.BasinBlockEntity) l.getBlockEntity(h.east());
        var mixer = (com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity) l.getBlockEntity(h.east().above(2));
        var intoFluid = l.getCapability(Capabilities.FluidHandler.BLOCK, h.east(), Direction.UP);
        var intoItems = l.getCapability(Capabilities.ItemHandler.BLOCK, h.east(), Direction.UP);
        FracBlockEntity head = (FracBlockEntity) l.getBlockEntity(h);
        mixer.setSpeed(256);
        int took = 0, ticks = 0;
        for (; ticks < 2000 && took < 4000; ticks++) {
            intoFluid.fill(Job.of("minecraft:water", 1000), FluidAction.EXECUTE);
            intoFluid.fill(Job.of("ethylene_glycol", 5), FluidAction.EXECUTE);
            if (ticks % 5 == 0) net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(intoItems, new ItemStack(Items.SAND), false);
            basin.tick();
            mixer.setSpeed(256); // no shaft here, and a kinetic block forgets a speed nothing gives it
            mixer.tick();
            if (ticks % 20 == 0) { head.help(); took += head.give(8000); }
        }
        var wrong = head.pipes.fill(Job.of("minecraft:water", 100), FluidAction.EXECUTE);
        check.accept("frac: a basin and a Mechanical Mixer make the fluid and the pump head beside it takes it: " + took + " mB in " + ticks + " ticks; water at the head: " + wrong + " " + head.refused.what().getHoverName().getString(),
                took >= 4000 && wrong == 0 && !head.refused.what().isEmpty());
        check.accept("frac: the old mixer is not made or offered any more", l.getServer().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("tfmgpetro", "crafting/frac_mixer")).isEmpty() && !Wells.items().contains(Wells.MIXER_ITEM.get()));
        for (BlockPos p : new BlockPos[]{h, h.east(), h.east().above(2)}) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        long h0 = System.nanoTime();
        for (int i = 0; i < 20_000; i++) reel.second();
        TfmgPetro.LOG.info("[tfmgpetro selftest] a hooked up reel with three pump heads costs {} ns once a second", (System.nanoTime() - h0) / 20_000);
        for (BlockPos p : BlockPos.betweenClosed(k.offset(0, 0, -1), k.offset(4, 1, 1))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        var saved = sw.saveWithoutMetadata(l.registryAccess());
        WellheadBlockEntity again = new WellheadBlockEntity(s.above(), l.getBlockState(s.above()));
        again.loadWithComponents(saved, l.registryAccess());
        l.setBlock(s, Blocks.STONE.defaultBlockState(), 3);
        gasS.drain(100_000, FluidAction.EXECUTE);
        sw.second();
        check.accept("well: is saved, and gives nothing once it is off its hole", again.cracked && again.field.equals(sw.field) && sw.gasFlow() == 0);

        // ---- a string that is through: one click with a wellhead, wherever, and the stems above the ground come back
        BlockPos c = g.offset(40, 0, 0);
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-1, -5, -1), c.offset(1, 0, 1))) l.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
        l.setBlock(c.below(4), Wells.HEAD_ITEM.get().getBlock().defaultBlockState(), 3);
        for (int i = -3; i < 9; i++) l.setBlock(c.above(i), Wells.STEM_ITEM.get().getBlock().defaultBlockState(), 3);
        var who = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(l);
        who.getInventory().clearContent();
        var caps = new net.minecraft.world.item.ItemStack(Wells.WELLHEAD_ITEM.get(), 1);
        DrillStringBlock.cap(caps, l, c.above(3), who);
        boolean waits = caps.getCount() == 1 && !l.getBlockState(c.above()).is(Wells.WELLHEAD.get());
        l.setBlock(c.below(5), Wells.TAPPED.get().defaultBlockState(), 3);
        DrillStringBlock.cap(caps, l, c.above(3), who);
        int stems = who.getInventory().countItem(Wells.STEM_ITEM.get());
        check.accept("well: a wellhead clicked onto the string goes on at the ground once it is through, and gives " + stems + " stems back", waits && caps.isEmpty() && l.getBlockState(c.above()).is(Wells.WELLHEAD.get()) && l.getBlockState(c.above(2)).isAir() && DrillStringBlock.is(l.getBlockState(c)) && stems == 8);
        who.getInventory().clearContent();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-1, -5, -1), c.offset(1, 9, 1))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);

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
        for (InterfaceBlockEntity h : InterfaceBlockEntity.ALL) if (!h.isRemoved() && h.getLevel() == l) TfmgPetro.LOG.info("[shots] reel at {} says {} well {}: {}", h.getBlockPos(), h.why(), h.well(), h.status().getString());
        if (a[1].equals("shale")) { BlockPos p = new BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4])); if (l.getBlockEntity(p) instanceof WellheadBlockEntity w) w.field = new Field(0, 90, true); }
        if (a[1].equals("stock")) for (InterfaceBlockEntity h : InterfaceBlockEntity.ALL) if (h.getLevel() == l && !h.isRemoved()) for (BlockPos p : BlockPos.betweenClosed(h.getBlockPos().offset(-8, -2, -8), h.getBlockPos().offset(8, 6, 8))) {
            var f = l.getCapability(Capabilities.FluidHandler.BLOCK, p, null);
            if (l.getBlockEntity(p) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity && f != null && f.getFluidInTank(0).isEmpty() && p.distManhattan(h.getBlockPos()) > 1) f.fill(Job.of("frac_fluid", 1_000_000), FluidAction.EXECUTE);
        }
        if (a[1].equals("scan")) { var p = l.getServer().getPlayerList().getPlayers().getFirst(); net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, ScannerItem.scan(l, new BlockPos(3000, 60, 1200))); }
    }

    private WellSelfTest() {}
}
