package dev.trey.tfmgpetro.wire;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorBlockEntity.Fault;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.pump.PumpKind;
import dev.trey.tfmgpetro.unit.BigMotorBlockEntity;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;

import java.util.HashMap;
import java.util.UUID;
import java.util.function.BiConsumer;

import static dev.trey.tfmgpetro.wire.WireSelfTest.*;

/** Motors of every size against volts that fit, are too high, too low or gone, with nothing on the shaft and with a pump. */
final class VoltsSelfTest {
    private static CreativeSourceBlockEntity s;
    private static FeederBlockEntity f;

    /** Source, breaker, motor with its shaft to the east, and a large pump there if asked for: 81,920 SU at 256 RPM. */
    private static MotorBlockEntity build(ServerLevel l, MotorKind k, float volts, boolean pump) {
        clear(l);
        s = source(l, O, volts);
        f = put(l, O.offset(3, 0, 0), WireContent.FEEDER.get().defaultBlockState());
        f.limit(0);
        BlockPos at = O.offset(9, 1, 5);
        if (pump) BigPumps.testPlace(PumpKind.LARGE, l, at.offset(3, -1, 0), Direction.NORTH);
        Motors.testPlace(k, l, at, Direction.EAST);
        for (BlockPos p : BlockPos.betweenClosed(O.offset(4, 0, 1), O.offset(16, 4, 10))) if (l.getBlockEntity(p) instanceof KineticBlockEntity b && !ALL.contains(b)) ALL.add(b);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(at);
        m.set(256, true);
        m.rate(240); // chosen: it trips instead of taking on what comes
        pair(l, s, f);
        for (int i = 0; i < 2; i++) org.patryk3211.powergrid.electricity.GlobalElectricNetworks.makeSimpleConnection(l, new org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint(f.getBlockPos(), 2 + i), new org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint(at, i), 0.01F);
        return m;
    }

    private static boolean near(double a, double b, double part) { return Math.abs(a - b) <= Math.abs(b) * part; }
    /** Ticks until it does, at most so many. */
    private static int until(ServerLevel l, MotorBlockEntity m, boolean running, int most) {
        for (int i = 0; i < most; i++) { if (m.running() == running) return i; ticks(l, 1); }
        return most;
    }
    private static double watts(ServerLevel l, int n) { double w = 0; for (int i = 0; i < n; i++) { ticks(l, 1); w += out(s) / n; } return w; }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        FakePlayer p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "electrician"));
        p.setGameMode(GameType.SURVIVAL);
        double worth = Rates.machine();

        // idle and loaded: what it takes, how fast it stops behind an open breaker, and that it comes back
        for (MotorKind k : MotorKind.LOOSE) for (boolean pump : k == MotorKind.LARGE ? new boolean[]{false, true} : new boolean[]{false}) {
            MotorBlockEntity m = build(l, k, 240, pump);
            int start = until(l, m, true, 400);
            ticks(l, 100);
            double w = watts(l, 100), full = k.use(256) / worth, part = pump ? 81920 / 98304.0 : 0, idle = Config.motorIdle(k), want = full * (idle + (1 - idle) * part);
            f.set(false);
            int stop = until(l, m, false, 400);
            ticks(l, 10);
            boolean says = m.none();
            ticks(l, 200);
            boolean stays = !m.running();
            f.set(true);
            int again = until(l, m, true, 400);
            ticks(l, 100);
            check.accept(String.format("%s%s on 240 V: starts in %d ticks, takes %,.0f W of %,.0f; breaker off, it stops in %d ticks, breaker on, it runs in %d", k.id, pump ? " with a pump" : "", start, w, full, stop, again),
                    m.running() && near(w, want, pump ? 0.08 : 0.05) && stop <= 40 && says && stays && again < 150 && !m.none());
        }

        // too many volts
        MotorBlockEntity m = build(l, MotorKind.MEDIUM, 240, false);
        ticks(l, 200);
        boolean ran = m.running();
        s.setValue(290);
        ticks(l, 40);
        ran &= m.running();
        s.setValue(480);
        ticks(l, 10);
        boolean bang = m.fault() == Fault.HIGH && !m.running() && m.getSpeed() == 0;
        double after = watts(l, 20);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setPos(m.getBlockPos().getX() + 0.5, 61, m.getBlockPos().getZ() + 3);
        BlockHitResult hit = new BlockHitResult(m.getBlockPos().getCenter().add(0.3, 0.4, 0), Direction.UP, m.getBlockPos(), false); // on top: Create takes every click of a test player at a side with a dial as meant for that
        p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        ticks(l, 100);
        boolean set = m.rated() == 480 && m.running();
        s.setValue(25_000);
        ticks(l, 10);
        p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        boolean no = m.fault() == Fault.HIGH && m.rated() == 480;
        m.rate(240);
        s.setValue(240);
        ticks(l, 100);
        boolean latched = m.fault() == Fault.HIGH && !m.running();
        p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        ticks(l, 100);
        check.accept(String.format("medium motor set to 240 V: runs on 290, trips on 480 and takes %.2f W; one click sets it to 480 V, at 25,000 a click does not help; back at 240 V it waits for the click and runs", after), ran && bang && after < 1 && set && no && latched && m.running());
        // the dial and the control room
        ScrollValueBehaviour dial = BlockEntityBehaviour.get(m, ScrollValueBehaviour.TYPE);
        dial.setValue(2);
        s.setValue(480);
        ticks(l, 100);
        boolean dialed = m.rated() == 480 && m.running();
        s.setValue(25_000);
        ticks(l, 10);
        var r = new HashMap<String, Double>();
        Kind.MOTOR.testRead(l, m.getBlockPos(), r);
        boolean told = r.get("trip") == 1 && r.get("rated") == 480 && r.get("volts") > 24_000;
        s.setValue(120);
        ticks(l, 5);
        Kind.MOTOR.write(l, m.getBlockPos(), "rated", 120);
        Kind.MOTOR.write(l, m.getBlockPos(), "on", 1);
        ticks(l, 150);
        check.accept("medium motor: 480 V by its dial, trips on 25,000, the control room sees that, sets 120 V and resets it", dialed && told && m.rated() == 120 && dial.getValue() == 0 && m.running());
        var copy = (MotorBlockEntity) BlockEntity.loadStatic(m.getBlockPos(), m.getBlockState(), m.saveWithFullMetadata(l.registryAccess()), l.registryAccess());
        var old = m.saveWithFullMetadata(l.registryAccess());
        for (String x : new String[]{"Rated", "Kit", "Fault", "Seen", "Hand"}) old.remove(x);
        s.setValue(480);
        m.loadWithComponents(old, l.registryAccess());
        ticks(l, 100);
        check.accept("medium motor: rated volts survive a save; one from an older version takes on the volts it finds, " + m.rated(), copy != null && copy.rated() == 120 && m.rated() == 480 && m.running());

        // too few: nothing on the shaft it goes on, with a pump it stalls, says so, and comes back by itself
        m = build(l, MotorKind.LARGE, 240, true);
        ticks(l, 200);
        ran = m.running();
        s.setValue(170);
        ticks(l, 120);
        boolean weak = m.fault() == Fault.LOW && !m.running();
        s.setValue(240);
        ticks(l, 700);
        boolean back = m.running() && m.fault() == Fault.NONE;
        s.setValue(100);
        ticks(l, 60);
        check.accept("large motor with a pump: stalls at 170 V, comes back at 240 by itself, stops at 100", ran && weak && back && m.fault() == Fault.LOW);

        // far too much load
        m = build(l, MotorKind.MEDIUM, 240, true);
        double most = 0, full = MotorKind.MEDIUM.use(256) / worth;
        int n = 0;
        for (; n < 400 && m.fault() == Fault.NONE; n++) { ticks(l, 1); most = Math.max(most, out(s)); }
        ticks(l, 100);
        check.accept(String.format("medium motor on a pump twice too big: pulls %.1f times its full power, trips after %d ticks, then %.2f W", most / full, n, out(s)), m.fault() == Fault.JAM && most > full * 3.5 && most < full * 5.6 && out(s) < 1 && !m.running());

        // a thin line that cannot feed it: no standstill for good, no flicker
        m = build(l, MotorKind.LARGE, 0, true);
        thin(l);
        s.setValue(240);
        int switches = 0;
        boolean was = m.running();
        for (int i = 0; i < 3000; i++) { ticks(l, 1); if (m.running() != was) { switches++; was = !was; } }
        m.set(32, true);
        ticks(l, 1200);
        check.accept(String.format("large motor with a pump on a weak supply: %d starts and stops in 150 seconds; turned down to 32 RPM it runs at %.0f V", switches, Wiring.volts(m)), switches <= 40 && m.running() && m.fault() == Fault.NONE);

        // the kit
        m = build(l, MotorKind.LARGE, 13_800, false);
        ticks(l, 10);
        boolean trips = m.fault() == Fault.HIGH;
        s.setValue(0);
        ticks(l, 5);
        BlockPos roof = Wiring.under(MotorKind.LARGE).at(m.getBlockPos(), Direction.EAST);
        l.setBlock(roof.above(), Ducts.DUCT.get().defaultBlockState(), 3);
        boolean apart = !l.getBlockState(roof.above()).getValue(DuctBlock.ARM.get(Direction.DOWN));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Motors.KIT.get()));
        BlockHitResult top = new BlockHitResult(roof.getCenter().add(0, 0.4, 0), Direction.UP, roof, false);
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, top);
        boolean on = m.kit() && m.rated() == 13_800 && p.getMainHandItem().isEmpty() && l.getBlockState(roof.above()).getValue(DuctBlock.ARM.get(Direction.DOWN));
        m.reset();
        ticks(l, 5);
        boolean waits = !m.running() && m.fault() == Fault.NONE;
        DuctNet net = DuctNet.at(l, roof.above());
        double fed = 0;
        for (int i = 0; i < 150; i++) { fed += net.put(20_000); ticks(l, 1); }
        double before = net.energy(), used = 0;
        for (int i = 0; i < 100; i++) { used += net.put(20_000); ticks(l, 1); }
        used = (used + before - net.energy()) / 100;
        boolean duct = m.running() && near(used, MotorKind.LARGE.use(256) * Config.motorIdle(MotorKind.LARGE), 0.05);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"))));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, top);
        boolean off = !m.kit() && m.rated() == 240 && p.getInventory().contains(new ItemStack(Motors.KIT.get())) && !l.getBlockState(roof.above()).getValue(DuctBlock.ARM.get(Direction.DOWN));
        l.setBlock(roof.above(), Blocks.AIR.defaultBlockState(), 3);
        check.accept(String.format("high voltage kit: without it 13,800 V trip the large motor; clicked on, a power duct joins it and it idles at %.0f FE per tick; a wrench takes it off again", used), trips && apart && on && waits && duct && off);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Motors.KIT.get()));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, top);
        m.reset();
        s.setValue(13_800);
        ticks(l, 200);
        double w = watts(l, 50);
        check.accept(String.format("high voltage kit: runs on wires at 13,800 V, %.0f W, %.2f A", w, w / 13_800), m.running() && near(w, MotorKind.LARGE.use(256) / worth * Config.motorIdle(MotorKind.LARGE), 0.06));

        extra(l, p, check);

        // nothing but FE: no volts, the old idling, a stop when nothing comes, and portions are fine
        clear(l);
        Motors.testPlace(MotorKind.SMALL, l, O, Direction.EAST);
        m = (MotorBlockEntity) l.getBlockEntity(O);
        ALL.add(m);
        m.set(64, true);
        int got = 0;
        for (int i = 0; i < 200; i++) { m.receive(1000, false); ticks(l, 1); }
        for (int i = 0; i < 200; i++) { got += m.receive(1000, false); ticks(l, 1); }
        boolean cheap = m.running() && near(got / 200.0, MotorKind.SMALL.use(64) * Config.motorIdleFe(), 0.08);
        int stop = until(l, m, false, 400);
        boolean none = m.none();
        for (int i = 0; i < 40; i++) { m.receive(1000, false); ticks(l, 1); }
        boolean resumes = m.running();
        int stops = 0;
        for (int i = 0; i < 1200; i++) { if (i % 40 == 0) m.receive(1000, false); was = m.running(); ticks(l, 1); if (was && !m.running()) stops++; }
        check.accept(String.format("small motor on FE: idles at %.2f FE per tick, stops %d ticks after the last of it, comes back; fed every two seconds it stops %d times in a minute", got / 200.0, stop, stops), cheap && stop <= 40 && none && resumes && stops <= 1);
        clear(l);
    }

    /** The extra large one: put together by hand on its foundation, on a duct and on wires, with a pump on it, and taken apart again. */
    private static void extra(ServerLevel l, FakePlayer p, BiConsumer<String, Boolean> check) {
        clear(l);
        boolean hull = true;
        StringBuilder how = new StringBuilder();
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(O.offset(9, 0, 7)).inflate(12)).forEach(e -> e.discard()); // what other tests left
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos o = O.offset(9, 0, 7);
            l.setBlock(o, Units.of(UnitKind.BIG_MOTOR).block().get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d), 3);
            BigMotorBlockEntity u = (BigMotorBlockEntity) l.getBlockEntity(o);
            hull &= u.motor() == null;
            int parts = 0;
            for (var x : dev.trey.tfmgpetro.unit.Site.kit(UnitKind.BIG_MOTOR).parts()) {
                p.setPos(o.getX() + 0.5 + d.getStepX() * 3, 61, o.getZ() + 0.5 + d.getStepZ() * 3);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(x.item()));
                p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(o.getCenter().add(0, 0.2, 0), Direction.UP, o, false));
                if (p.getMainHandItem().isEmpty()) parts++;
            }
            hull &= parts == 5 && u.motor() != null && u.motor().getBlockPos().equals(o.above(2)) && l.getBlockState(o.above(2)).getValue(BlockStateProperties.HORIZONTAL_FACING) == d;
            hull &= Kind.at(l, o.relative(d.getOpposite(), 3).above()).kind() == Kind.MOTOR && Kind.at(l, o.relative(d.getOpposite(), 3).above()).pos().equals(o.above(2));
            hull &= l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, o.above(2), null) == null;
            p.getInventory().clearContent();
            l.destroyBlock(d == Direction.EAST ? o.above(2) : o.relative(d.getOpposite(), 2).above(2), false);
            int left = 0;
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-7, 0, -7), o.offset(7, 5, 7))) if (!l.getBlockState(q).isAir()) left++;
            String was = hull + " " + parts + " " + (u.isRemoved());
            var drops = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(9));
            hull &= left == 0 && drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 6;
            how.append(String.format("%s %s %d left %s; ", d, was, left, drops.stream().map(e -> e.getItem().toString()).toList()));
            drops.forEach(e -> e.discard());
        }
        check.accept("extra large motor: five parts on its foundation in every direction, linked from any block, takes no FE; broken anywhere it is six items again" + (hull ? "" : " " + how), hull);

        BlockPos o = O.offset(4, 0, 7);
        l.setBlock(o, Units.of(UnitKind.BIG_MOTOR).block().get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        BigMotorBlockEntity u = (BigMotorBlockEntity) l.getBlockEntity(o);
        u.finish();
        BigPumps.testPlace(PumpKind.LARGE, l, o.offset(3, 1, 0), Direction.NORTH);
        MotorBlockEntity m = u.motor();
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-8, 0, -4), o.offset(8, 5, 4))) if (l.getBlockEntity(q) instanceof KineticBlockEntity b && !ALL.contains(b)) ALL.add(b);
        m.set(256, true);
        ticks(l, 30);
        boolean waits = !m.running() && m.none();
        BlockPos back = o.offset(-7, 1, 0);
        for (int i = 0; i < 3; i++) l.setBlock(back.west(i), Ducts.DUCT.get().getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(l, p, InteractionHand.MAIN_HAND, new ItemStack(Ducts.DUCT.get()), new BlockHitResult(back.west(i).getCenter(), Direction.UP, back.west(i), true))), 3);
        DuctNet net = DuctNet.at(l, back);
        boolean joined = l.getBlockState(back).getValue(DuctBlock.ARM.get(Direction.EAST)) && u.duct() == net;
        for (int i = 0; i < 150; i++) { net.put(40_000); ticks(l, 1); }
        double before = net.energy(), used = 0;
        for (int i = 0; i < 200; i++) { used += net.put(40_000); ticks(l, 1); }
        used = (used + before - net.energy()) / 200;
        double part = m.load(), full = MotorKind.EXTRA.use(256), idle = Config.motorIdle(MotorKind.EXTRA), back2 = part * full * Config.motorSuPerFe() * Config.generatorFePerSu() / used;
        check.accept(String.format("extra large motor: %,.0f SU, on a power duct with a large pump on it %.0f%% load for %,.0f FE per tick; a generator would make %.0f%% of that again", MotorKind.EXTRA.stress() * 256, part * 100, used, back2 * 100),
                waits && joined && m.running() && Math.abs(m.getSpeed()) == 256 && MotorKind.EXTRA.stress() * 256 == 393_216 && near(part, 81_920 / 393_216.0, 0.02) && near(used, full * (idle + (1 - idle) * part), 0.03) && back2 < 0.8);
        for (int i = 0; i < 3; i++) l.setBlock(back.west(i), Blocks.AIR.defaultBlockState(), 3);
        int stop = until(l, m, false, 400);
        // wires to the two insulators in front
        s = source(l, O, 13_800);
        ticks(l, 2);
        m.rate(13_800);
        pair(l, s, u);
        ticks(l, 200);
        double w = watts(l, 50);
        boolean wired = m.running() && near(w, full / Rates.machine() * (idle + (1 - idle) * part), 0.05);
        s.setValue(4160);
        ticks(l, 60);
        boolean low = m.fault() == Fault.LOW;
        Kind.MOTOR.write(l, m.getBlockPos(), "rated", 4160);
        ticks(l, 400);
        boolean again = m.running() && m.rated() == 4160;
        s.setValue(13_800);
        ticks(l, 10);
        boolean trips = m.fault() == Fault.HIGH;
        m.rate(480);
        check.accept(String.format("extra large motor: stops %d ticks after its duct is gone; on wires at 13,800 V %,.0f W and %.1f A; 4,160 V are too few until it is set to them, 13,800 then trip it", stop, w, w / 13_800), stop <= 40 && wired && low && again && trips && m.rated() == 4160);
        l.setBlock(o, Blocks.AIR.defaultBlockState(), 3);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(9)).forEach(e -> e.discard());
        clear(l);
    }

    /** Ohms in the plus wire between a source and a breaker. */
    private static void thin(ServerLevel l) {
        for (var w : java.util.List.copyOf(org.patryk3211.powergrid.electricity.GlobalElectricNetworks.getWorldNetworks(l).globalGraph.getWires(BlockEntityBehaviour.get(s, org.patryk3211.powergrid.electricity.base.ElectricBehaviour.TYPE).getTerminal(0)))) if (w instanceof org.patryk3211.powergrid.electricity.sim.ElectricWire e && w.coupledNodes().contains(BlockEntityBehaviour.get(f, org.patryk3211.powergrid.electricity.base.ElectricBehaviour.TYPE).getTerminal(0))) e.setResistance(1);
    }

    private VoltsSelfTest() {}
}
