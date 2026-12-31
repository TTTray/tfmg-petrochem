package dev.trey.tfmgpetro.wire;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorBlockEntity.Fault;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.pump.PumpKind;
import dev.trey.tfmgpetro.unit.ElectricBlockEntity;
import dev.trey.tfmgpetro.unit.UnitKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static dev.trey.tfmgpetro.wire.TransformerSelfTest.*;
import static dev.trey.tfmgpetro.wire.WireSelfTest.*;

/** The voltage holds still and never goes over what the source is for, with the wires hung by hand as a player does; trips, and what a motor takes on. */
final class SteadySelfTest {
    /** What is fed every tick. */
    private static Runnable feed = () -> {};
    /** Screws watched: the machine, the first of the pair, the volts they are for, and the most and least seen. */
    private static final class Screws {
        final SmartBlockEntity be; final int first; final double rated;
        double max, min = 1e9;
        Screws(Object be, int first, double rated) { this.be = (SmartBlockEntity) be; this.first = first; this.rated = rated; }
        double volts() {
            var b = BlockEntityBehaviour.get(be, ElectricBehaviour.TYPE);
            return Math.abs(b.getTerminal(first).getVoltage() - b.getTerminal(first + 1).getVoltage());
        }
    }
    private static final List<Screws> watched = new ArrayList<>();
    private static final List<MotorBlockEntity> motors = new ArrayList<>();
    private static boolean tripped;

    private static Screws watch(Object be, int first, double rated) {
        Screws s = new Screws(be, first, rated);
        watched.add(s);
        return s;
    }
    /** Ticks, looking at every screw after each. @param settle ticks after which the least counts */
    private static void go(ServerLevel l, int n, int settle) {
        for (int i = 0; i < n; i++) {
            feed.run();
            ticks(l, 1);
            for (Screws s : watched) {
                double v = s.volts();
                s.max = Math.max(s.max, v);
                if (i >= settle && v > 5) s.min = Math.min(s.min, v);
            }
            for (MotorBlockEntity m : motors) tripped |= m.fault() == Fault.HIGH;
        }
    }
    private static String seen() {
        StringBuilder s = new StringBuilder();
        for (Screws w : watched) s.append(String.format(" %.0f..%.0f", w.min, w.max));
        return s.toString();
    }
    private static boolean steady() { return watched.stream().allMatch(w -> w.max <= w.rated * 1.02 && w.min >= w.rated * 0.97); }
    private static void begin(ServerLevel l) {
        fresh(l);
        watched.clear();
        motors.clear();
        feed = () -> {};
        tripped = false;
    }

    /** A motor as it is set down: nobody has chosen its volts. */
    private static MotorBlockEntity set(ServerLevel l, MotorKind k, BlockPos at, boolean pump) {
        if (pump) BigPumps.testPlace(PumpKind.LARGE, l, at.offset(3, -1, 0), Direction.NORTH);
        Motors.testPlace(k, l, at, Direction.EAST);
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -1, -3), at.offset(4, 3, 3))) if (l.getBlockEntity(p) instanceof KineticBlockEntity b && !ALL.contains(b)) ALL.add(b);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(at);
        if (!ALL.contains(m)) ALL.add(m);
        m.set(64, true);
        motors.add(m);
        return m;
    }
    private static BlockPos roof(MotorBlockEntity m) { return m.kind == MotorKind.SMALL ? m.getBlockPos() : Wiring.under(m.kind).at(m.getBlockPos(), Direction.EAST); }
    /** An empty hand on the motor, from above. */
    private static void touch(ServerLevel l, net.neoforged.neoforge.common.util.FakePlayer p, MotorBlockEntity m) {
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.setPos(m.getBlockPos().getX() + 0.5, 61, m.getBlockPos().getZ() + 3);
        p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(m.getBlockPos().getCenter().add(0.3, 0.4, 0), Direction.UP, m.getBlockPos(), false));
    }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        var p = hand(l);
        var worth = org.patryk3211.powergrid.collections.ModdedConfigs.server().electricity.forgeEnergyPerWatt;
        double was = worth.get();
        worth.set(0.184);
        try {
            unitTransformer(l, p, check);
            pylon(l, check);
            trips(l, p, check);
            weak(l, check);
            sources(l, check);
            screws(l, check);
        } finally { worth.set(was); begin(l); }
    }

    /** Trey's first build: duct on the high side, the top pair to a motor with the kit, the front pair to a plain one set to 480 V. */
    private static void unitTransformer(ServerLevel l, net.neoforged.neoforge.common.util.FakePlayer p, BiConsumer<String, Boolean> check) {
        begin(l);
        BlockPos o = O.offset(9, 0, 7);
        ElectricBlockEntity u = build(l, o, UnitKind.TRANSFORMER);
        BlockPos duct = o.relative(Direction.NORTH, 3).above();
        l.setBlock(duct, Ducts.DUCT.get().defaultBlockState(), 3);
        DuctBlock.greet(l, duct, Direction.SOUTH);
        MotorBlockEntity hv = set(l, MotorKind.LARGE, O.offset(4, 1, 9), false), lv = set(l, MotorKind.LARGE, O.offset(15, 1, 10), true);
        kit(l, hv);
        lv.rate(480);
        feed = () -> { if (DuctNet.at(l, duct) instanceof DuctNet d) d.put(1e6); };
        watch(u, 0, 13_800);
        watch(u, 2, 480);
        go(l, 20, 20);
        int a = join(l, o, 0, roof(hv), 0);
        go(l, 300, 100);
        int b = join(l, o, 2, roof(lv), 0);
        watch(hv, 0, 13_800);
        watch(lv, 0, 480);
        go(l, 300, 60);
        // on and off, up and down, for a minute
        for (int i = 0; i < 3; i++) {
            lv.set(256, true); go(l, 100, 40);
            lv.set(256, false); go(l, 100, 40);
            hv.set(64, false); go(l, 50, 20);
            lv.set(64, true); hv.set(64, true); go(l, 100, 40);
            touch(l, p, lv); go(l, 50, 20);
        }
        boolean first = lv.running() && hv.running() && hv.rated() == 13_800;
        // a second one joins on the low side, set down fresh and never set
        MotorBlockEntity two = set(l, MotorKind.MEDIUM, O.offset(15, 1, 3), false);
        lv.set(256, true);
        two.set(256, true);
        int c = join(l, roof(lv), 0, roof(two), 0);
        watch(two, 0, 480);
        go(l, 800, 100);
        check.accept(String.format("unit transformer, hand hung wires %d %d %d: a minute of starting and stopping and a second 480 V motor, trips %b, volts%s; the new motor took %d V", a, b, c, tripped, seen(), two.rated()),
                a == 2 && b == 2 && c == 2 && first && !tripped && steady() && two.rated() == 480 && lv.running() && two.running());
    }

    /** The second build: a pylon's screws at 240 V, motors that nobody set, from idle to full load. */
    private static void pylon(ServerLevel l, BiConsumer<String, Boolean> check) {
        begin(l);
        BlockPos a = O.offset(1, 0, 0), z = O.offset(1, 0, 6);
        for (BlockPos q : new BlockPos[]{a, z}) { l.setBlock(q, Power.PYLON.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 2); Power.PYLON.get().setPlacedBy(l, q, l.getBlockState(q), null, ItemStack.EMPTY); }
        var g = dev.trey.tfmgpetro.power.Grid.of(l);
        g.join(l, a, z);
        g.out(z, true);
        var in = (dev.trey.tfmgpetro.power.PylonBlockEntity) l.getBlockEntity(a);
        var out = (dev.trey.tfmgpetro.power.PylonBlockEntity) l.getBlockEntity(z);
        ALL.add(in);
        ALL.add(out);
        feed = () -> in.put(Config.lineRate(), false);
        MotorBlockEntity one = set(l, MotorKind.LARGE, O.offset(5, 1, 6), true);
        kit(l, one);
        go(l, 20, 20);
        watch(out, 0, Config.wireVolts());
        int n = join(l, z, 0, roof(one), 0);
        go(l, 100, 100);
        watch(one, 0, Config.wireVolts());
        go(l, 200, 0);
        boolean took = one.rated() == 240 && one.running() && !tripped;
        one.set(128, true); // a large pump at half speed, about 30 A: what one pair of 80 A wires is for
        go(l, 400, 40);
        MotorBlockEntity two = set(l, MotorKind.LARGE, O.offset(14, 1, 6), false), three = set(l, MotorKind.MEDIUM, O.offset(14, 1, 11), false);
        int m = join(l, roof(one), 0, roof(two), 0) + join(l, roof(two), 0, roof(three), 0);
        watch(two, 0, 240);
        watch(three, 0, 240);
        go(l, 600, 100);
        for (int i = 0; i < 3; i++) {
            two.set(256, true); go(l, 100, 40);
            two.set(64, false); three.set(64, false); go(l, 100, 40);
            two.set(64, true); three.set(64, true); go(l, 100, 40);
        }
        check.accept(String.format("pylon, %d wires: a motor with the kit takes on 240 V by itself %b; idle to a pump and three motors the volts stay%s", n + m, took, seen()),
                n + m == 6 && took && !tripped && steady() && one.running() && two.running() && three.running());
        // far more than the wires are for: down it goes, never up
        for (Screws w : watched) w.max = 0;
        one.set(256, true);
        two.set(256, true);
        three.set(256, true);
        go(l, 600, 0);
        check.accept("pylon, asked for more than its wire takes: never over 240 V" + seen(), !tripped && watched.stream().allMatch(w -> w.max <= 240 * 1.02));
    }

    private static void trips(ServerLevel l, net.neoforged.neoforge.common.util.FakePlayer p, BiConsumer<String, Boolean> check) {
        begin(l);
        CreativeSourceBlockEntity s = source(l, O, 480);
        MotorBlockEntity m = set(l, MotorKind.MEDIUM, O.offset(9, 1, 5), false);
        m.rate(480);
        join(l, s.getBlockPos(), 0, roof(m), 0);
        go(l, 100, 0);
        s.setValue(700);
        go(l, 15, 0);
        boolean bump = !tripped && m.fault() == Fault.NONE;
        s.setValue(480);
        go(l, 20, 0);
        s.setValue(700);
        go(l, 40, 0);
        boolean lasting = m.fault() == Fault.HIGH;
        s.setValue(480);
        go(l, 5, 0);
        touch(l, p, m);
        go(l, 100, 0);
        boolean back = m.running();
        s.setValue(13_800);
        int n = 0;
        for (; n < 20 && m.fault() != Fault.HIGH; n++) go(l, 1, 0);
        check.accept("480 V motor: a short rise to 700 V does nothing " + bump + ", a lasting one trips " + lasting + ", back " + back + ", 13,800 V trip it after " + n + " ticks", bump && lasting && back && n <= 5);

        // set by hand to the wrong volts: it keeps them, says what is there, and one click sets it
        s.setValue(240);
        go(l, 10, 0);
        m.reset();
        m.rate(120);
        go(l, 100, 0);
        List<String> says = keys(m);
        int kept = m.rated();
        touch(l, p, m);
        go(l, 100, 0);
        check.accept("motor set to 120 V by hand on 240: keeps " + kept + ", says " + says + ", one click: " + m.rated() + " V, runs " + m.running(), kept == 120 && says.contains("motor.set_to") && m.rated() == 240 && m.running());
        var saved = m.saveWithFullMetadata(l.registryAccess());
        saved.remove("Hand");
        saved.putInt("Rated", 240);
        m.loadWithComponents(saved, l.registryAccess());
        s.setValue(480);
        go(l, 100, 0);
        check.accept("motor saved before it knew who set it, on its first rating: takes on 480 V, " + m.rated() + " " + m.fault(), m.rated() == 480 && m.fault() == Fault.NONE);
    }

    /** A supply behind a lot of resistance: the volts are right until the motor works. */
    private static void weak(ServerLevel l, BiConsumer<String, Boolean> check) {
        begin(l);
        CreativeSourceBlockEntity s = source(l, O, 240);
        FeederBlockEntity f = put(l, O.offset(3, 0, 0), WireContent.FEEDER.get().defaultBlockState());
        f.limit(0);
        MotorBlockEntity m = set(l, MotorKind.LARGE, O.offset(9, 1, 5), true);
        m.set(256, true);
        pair(l, s, f);
        thin(l, s, f);
        join(l, f.getBlockPos(), 2, roof(m), 0);
        boolean said = false, told = false;
        for (int i = 0; i < 100; i++) {
            go(l, 20, 0);
            List<String> k = keys(m);
            said |= k.contains("motor.supply");
            told |= k.contains("motor.supply") && k.contains("motor.set_to");
        }
        check.accept("supply too weak: the goggles say so " + said + ", never to set the volts " + !told + ", still rated " + m.rated(), said && !told && m.rated() == 240);
    }

    /** The goggles and the window name what really pushed the FE, through the side it came in. */
    private static void sources(ServerLevel l, BiConsumer<String, Boolean> check) {
        begin(l);
        BlockPos at = O.offset(9, 0, 5);
        MotorBlockEntity m = set(l, MotorKind.SMALL, at, false);
        // A tank of energy that gives nothing stands on one side, what pushes on the other.
        set(l, MotorKind.SMALL, at.north(), false);
        l.setBlock(at.south(), Blocks.GOLD_BLOCK.defaultBlockState(), 3);
        var south = l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, at, Direction.SOUTH);
        var up = l.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, at, Direction.UP);
        for (int i = 0; i < 100; i++) { south.receiveEnergy(1000, false); go(l, 1, 0); }
        String one = m.runsOn().toString();
        l.setBlock(at.above(), Blocks.IRON_BLOCK.defaultBlockState(), 3);
        south.receiveEnergy(100, false);
        go(l, 2, 0);
        up.receiveEnergy(100, false);
        String two = m.runsOn().toString();
        go(l, 60, 0);
        String kept = m.runsOn().toString();
        check.accept("FE: named by the side it came through " + one.contains("gold_block") + ", two senders " + two.contains("fe_several") + ", none coming " + kept + ", measures " + m.measured(),
                one.contains("motor.fe_from") && one.contains("gold_block") && two.contains("motor.fe_several") && kept.contains("fe_stored") && m.measured() < 0);
    }

    /** What lights up for a wire in the hand, from any block of each machine: its own terminals. */
    private static void screws(ServerLevel l, BiConsumer<String, Boolean> check) {
        begin(l);
        StringBuilder how = new StringBuilder();
        boolean ok = true;
        for (MotorKind k : MotorKind.LOOSE) for (boolean kit : k == MotorKind.LARGE ? new boolean[]{false, true} : new boolean[]{false}) {
            begin(l);
            MotorBlockEntity m = set(l, k, O.offset(9, 1, 5), false);
            if (kit) kit(l, m);
            List<net.minecraft.world.phys.AABB> core = Wiring.screws(l, m.getBlockPos()), last = k.spots.isEmpty() ? core : Wiring.screws(l, k.spots.getLast().at(m.getBlockPos(), Direction.EAST));
            var roof = BlockEntityBehaviour.get(m, ElectricBehaviour.TYPE);
            boolean fine = core.size() == 2 && core.equals(last) && core.stream().allMatch(b -> b.minY >= roof(m).getY() + 0.5 && Math.abs(b.getCenter().x - roof(m).getX() - 0.5) < 0.6);
            ok &= fine && roof != null;
            how.append(k.id).append(kit ? " with kit " : " ").append(fine).append(", ");
        }
        begin(l);
        BlockPos o = O.offset(9, 0, 7);
        ElectricBlockEntity u = build(l, o, UnitKind.TRANSFORMER);
        boolean four = Wiring.screws(l, o).size() == 4 && Wiring.screws(l, o.above()).size() == 4;
        begin(l);
        l.setBlock(o, dev.trey.tfmgpetro.unit.Units.of(UnitKind.BIG_MOTOR).block().get().defaultBlockState(), 3);
        ((dev.trey.tfmgpetro.unit.BigMotorBlockEntity) l.getBlockEntity(o)).finish();
        ticks(l, 2);
        boolean big = Wiring.screws(l, o).size() == 2 && Wiring.screws(l, o.above(2)).size() == 2;
        check.accept("screws that light up: " + how + "transformer " + four + ", extra large " + big + ", none on the floor " + Wiring.screws(l, o.below()).isEmpty(), ok && four && big && Wiring.screws(l, o.below()).isEmpty());
    }

    /** Ohms in the plus wire between a source and a breaker. */
    private static void thin(ServerLevel l, SmartBlockEntity s, SmartBlockEntity f) {
        for (var w : List.copyOf(org.patryk3211.powergrid.electricity.GlobalElectricNetworks.getWorldNetworks(l).globalGraph.getWires(BlockEntityBehaviour.get(s, ElectricBehaviour.TYPE).getTerminal(0))))
            if (w instanceof org.patryk3211.powergrid.electricity.sim.ElectricWire e && w.coupledNodes().contains(BlockEntityBehaviour.get(f, ElectricBehaviour.TYPE).getTerminal(0))) e.setResistance(3);
    }

    private SteadySelfTest() {}
}
