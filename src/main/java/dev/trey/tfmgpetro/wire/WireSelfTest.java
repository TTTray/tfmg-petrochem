package dev.trey.tfmgpetro.wire;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.power.BatteryBlockEntity;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.unit.UnitBlock;
import dev.trey.tfmgpetro.unit.UnitBlockEntity;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.patryk3211.powergrid.electricity.GlobalElectricNetworks;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.electricswitch.SwitchBlockEntity;
import org.patryk3211.powergrid.electricity.gauge.VoltageGaugeBlockEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.function.BiConsumer;

/** Real Power Grid circuits, solved by Power Grid. Counts the power on both sides of our terminals. */
public final class WireSelfTest {
    static final BlockPos O = new BlockPos(620, 61, 420);
    static final List<SmartBlockEntity> ALL = new ArrayList<>();

    static <T extends SmartBlockEntity> T put(ServerLevel l, BlockPos p, BlockState s) {
        l.setBlock(p, s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? s.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH) : s, 3);
        @SuppressWarnings("unchecked") T t = (T) l.getBlockEntity(p);
        ALL.add(t);
        return t;
    }

    static BlockState pg(String id) { return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("powergrid", id)).defaultBlockState(); }

    static CreativeSourceBlockEntity source(ServerLevel l, BlockPos p, float volts) {
        CreativeSourceBlockEntity s = put(l, p, pg("creative_voltage_source"));
        s.setValue(volts);
        return s;
    }

    static SmartBlockEntity coil(ServerLevel l, BlockPos p, double ohms) {
        SmartBlockEntity b = put(l, p, pg("creative_resistor"));
        b.tick();
        Links2.inside(b).setResistance(ohms);
        return b;
    }

    private static void wire(ServerLevel l, SmartBlockEntity a, int i, SmartBlockEntity b, int j) { GlobalElectricNetworks.makeSimpleConnection(l, new BlockWireEndpoint(a.getBlockPos(), i), new BlockWireEndpoint(b.getBlockPos(), j), 0.05F); }
    static void pair(ServerLevel l, SmartBlockEntity a, SmartBlockEntity b) { wire(l, a, 0, b, 0); wire(l, a, 1, b, 1); }

    static void ticks(ServerLevel l, int n) {
        for (int i = 0; i < n; i++) {
            ((net.minecraft.world.level.storage.ServerLevelData) l.getLevelData()).setGameTime(l.getGameTime() + 1);
            GlobalElectricNetworks.preTick(l);
            for (SmartBlockEntity b : ALL) if (!b.isRemoved()) b.tick();
            GlobalElectricNetworks.postTick(l);
        }
    }

    static void clear(ServerLevel l) {
        ALL.clear();
        for (BlockPos p : BlockPos.betweenClosed(O.offset(-2, 0, -2), O.offset(20, 16, 14))) if (!l.getBlockState(p).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        ticks(l, 2);
    }

    private static boolean near(double a, double b, double part) { return Math.abs(a - b) <= Math.abs(b) * part + 1e-6; }
    static double out(CreativeSourceBlockEntity s) { return Links2.power(s); }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        if (net.neoforged.fml.ModList.get().isLoaded("sable")) // Power Grid names it in these classes, without it they cannot be looked into
            for (Class<?> c : new Class<?>[]{BlockWireEndpoint.class, org.patryk3211.powergrid.electricity.wire.powercord.SocketEndpoint.class, org.patryk3211.powergrid.electricity.wire.powercord.AutoCordEndpoint.class})
            check.accept("wires: a world with long wires in loaded chunks opens again: " + c.getSimpleName() + " waits for the chunk", java.util.Arrays.stream(c.getDeclaredMethods()).anyMatch(m -> m.getName().contains("reallyThere")));
        for (BlockPos p : BlockPos.betweenClosed(O.offset(-3, -1, -3), O.offset(21, -1, 15))) l.setBlock(p, Blocks.STONE.defaultBlockState(), 3);
        clear(l);
        double worth = Rates.machine();

        // a motor at different voltages
        var s = source(l, O, 240);
        Motors.testPlace(MotorKind.SMALL, l, O.offset(4, 0, 0), Direction.SOUTH);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(O.offset(4, 0, 0));
        ALL.add(m);
        m.set(256, true);
        pair(l, s, m);
        ticks(l, 400);
        double idle = m.use() / worth, at240 = out(s), amps240 = at240 / 240;
        boolean runs = m.running() && Math.abs(m.getSpeed()) == 256 && Math.abs(Wiring.volts(m) - 240) < 1;
        m.rate(480);
        s.setValue(480);
        ticks(l, 100);
        double at480 = out(s), amps480 = at480 / 480;
        check.accept(String.format("motor on wires: runs on 240 V and idles at %.0f W (its FE say %.0f); at 480 V the same watts with %.2f A for %.2f", at240, idle, amps480, amps240), runs && at240 >= idle * 0.98 && near(at240, idle, 0.08) && near(at480, at240, 0.05) && near(amps480, amps240 / 2, 0.06));
        // What it costs, in ns per tick, once everything has been compiled.
        long[] t = new long[3];
        for (int round = 0; round < 2; round++) {
            t = new long[3];
            for (int i = 0; i < 4000; i++) {
                ((net.minecraft.world.level.storage.ServerLevelData) l.getLevelData()).setGameTime(l.getGameTime() + 1);
                long a = System.nanoTime();
                GlobalElectricNetworks.preTick(l);
                long b = System.nanoTime();
                m.tick();
                long c = System.nanoTime();
                GlobalElectricNetworks.postTick(l);
                t[0] += c - b;
                t[1] += b - a + System.nanoTime() - c;
            }
            Plug p = ((OnWire) m).plug();
            long a = System.nanoTime();
            for (int i = 0; i < 4000; i++) p.draw(38);
            t[2] = System.nanoTime() - a;
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] cost: a motor on wires {} ns per tick, {} of them for the wires; Power Grid itself {} ns for that circuit", t[0] / 4000, t[2] / 4000, t[1] / 4000);
        ticks(l, 50);
        // Drained and empty: how hard does it pull?
        s.setValue(240);
        m.rate(240);
        double full = MotorKind.SMALL.use(256) / worth;
        drain(m);
        double most = 0, first = 0;
        for (int i = 0; i < 40; i++) { ticks(l, 1); most = Math.max(most, out(s)); if (i == 1) first = out(s); }
        s.setValue(60);
        ticks(l, 700);
        double low = 0;
        for (int i = 0; i < 20; i++) { drain(m); ticks(l, 1); low = out(s); }
        check.accept(String.format("motor on wires: fills up softly, %.0f W after a tick, never over %.0f W; at 60 V it gets %.0f W, a tenth", first, most, low), first < full / 2 && most <= full * 1.1 && near(low, full * 60 * 60 / 192 / 192, 0.1));

        // SU for watts against Power Grid's own motor
        double ours = MotorKind.LARGE.stress() * 256 / (MotorKind.LARGE.use(256) / worth), theirs = 94.24778 / org.patryk3211.powergrid.collections.ModdedConfigs.server().kinetics.torqueForStress.getF();
        check.accept(String.format("motor on wires: %.2f SU for a watt, Power Grid's own motor %.2f. By way of FE one gets %.1f times the rotation back", ours, theirs, Rates.gain()), near(ours, theirs * Config.wireEfficiency(), 0.01));

        // the pages in JEI tell the same
        var book = dev.trey.tfmgpetro.power.Worth.machines();
        String told = book.stream().filter(b -> b.item().is(Motors.of(MotorKind.LARGE).item().get())).findFirst().orElseThrow().in().toString();
        boolean sane = dev.trey.tfmgpetro.power.Worth.ways().stream().allMatch(w -> Double.isFinite(w.rate()) && w.rate() > 0);
        var fe2 = dev.trey.tfmgpetro.power.Worth.Kind.FE;
        var wt = dev.trey.tfmgpetro.power.Worth.Kind.WATT;
        check.accept("power pages: " + book.size() + " machines, the large motor takes " + told + ", over wires " + Math.round(dev.trey.tfmgpetro.power.Worth.back(wt) * 100) + "% come back, over wires and FE " + Math.round(dev.trey.tfmgpetro.power.Worth.back(wt, fe2) * 100) + "%",
                sane && book.size() >= 12 && told.contains(dev.trey.tfmgpetro.power.Worth.show(MotorKind.LARGE.use(256) / Rates.machine()) + " W") && near(dev.trey.tfmgpetro.power.Worth.back(wt), 1, 0.01) && dev.trey.tfmgpetro.power.Worth.back(wt, fe2) >= Rates.gain() * 0.99);

        // the bigger ones: a click on the block under the terminals finds those of the motor, in every direction
        clear(l);
        BlockPos big = O.offset(8, 1, 4);
        boolean box = true;
        for (MotorKind k : new MotorKind[]{MotorKind.MEDIUM, MotorKind.LARGE}) for (Direction d : Direction.Plane.HORIZONTAL) {
            Motors.testPlace(k, l, big, d);
            BlockPos roof = Wiring.under(k).at(big, d);
            var e = org.patryk3211.powergrid.electricity.base.IElectric.getAt(l, roof);
            for (int i = 0; i < 2; i++) {
                var at = org.patryk3211.powergrid.electricity.base.IElectric.getTerminalPos(l, big, i);
                box &= e != null && e.terminalCount() == 2 && e.terminalIndexAt(l.getBlockState(roof), at.subtract(roof.getX(), roof.getY(), roof.getZ())) == i && e.getBehaviour(l, roof, l.getBlockState(roof)) != null;
            }
            l.setBlock(big, Blocks.AIR.defaultBlockState(), 3);
        }
        Motors.testPlace(MotorKind.LARGE, l, big, Direction.SOUTH);
        var core = (MotorBlockEntity) l.getBlockEntity(big);
        ALL.add(core);
        s = source(l, O, 480);
        core.set(256, true);
        core.rate(480);
        pair(l, s, core);
        ticks(l, 300);
        check.accept("bigger motors: terminals where their art has them, in every direction; the large one runs on 480 V", box && core.running() && Math.abs(core.getSpeed()) == 256);

        // a big motor at the end of a thin line: no more than the line can carry, and no flicker
        clear(l);
        Motors.testPlace(MotorKind.LARGE, l, big, Direction.SOUTH);
        core = (MotorBlockEntity) l.getBlockEntity(big);
        ALL.add(core);
        s = source(l, O, 480);
        core.set(256, true);
        core.rate(480);
        GlobalElectricNetworks.makeSimpleConnection(l, new BlockWireEndpoint(O, 0), new BlockWireEndpoint(big, 0), 10);
        wire(l, s, 1, core, 1);
        double lo = 1e9, hi = 0, sum = 0, swing = 0;
        int calm = 0, let = 0;
        double here = 0, there = 0;
        for (int start = 0; start < 6; start++) { // out of rest, out of different troubles
            s.setValue(new int[]{480, 0, 300, 590, 200, 470}[start]);
            ticks(l, start * 7);
            s.setValue(480);
            if (start == 3) core.set(0, true);
            ticks(l, 5);
            core.set(256, true);
            for (int i = 0; i < 900; i++) { drain(core); ticks(l, 1); if (i < 150 || ((OnWire) core).plug().probes) { calm = 0; if (i >= 150) let++; continue; } if (calm++ < 60) continue; double w = Wiring.volts(core); if (calm == 61) { here = w; there = w; } here = Math.min(here, w); there = Math.max(there, w); swing = Math.max(swing, there - here); lo = Math.min(lo, w); hi = Math.max(hi, w); sum += core.energy(); }
        }
        check.accept(String.format("large motor on a thin line: %.0f to %.0f V of 480 are left, from six different starts, swinging %.1f V, letting go %.1f%% of the time", lo, hi, swing, let / 45.0), lo > 270 && hi < 440 && swing < 5 && sum > 0 && let < 450);

        // battery: filled from 300 V, gives at 240
        clear(l);
        double fe = Rates.stored();
        s = source(l, O, 300);
        BatteryBlockEntity bat = put(l, O.offset(4, 0, 0), Power.BATTERY.get().defaultBlockState());
        pair(l, s, bat);
        double given = 0;
        int was = bat.stored();
        for (int i = 0; i < 200; i++) { ticks(l, 1); given += out(s); }
        int got = bat.stored() - was;
        double rate = got / 200.0;
        check.accept(String.format("battery: took %,d FE for %,.0f watt ticks at 300 V, %.0f%% of it, at %.0f FE per tick", got, given, got * 100 / (given * fe), rate), got > 0 && got <= given * fe && got > given * fe * 0.95 && rate <= Config.batteryRate() * 1.05);
        s.setValue(240);
        ticks(l, 30);
        was = bat.stored();
        ticks(l, 40);
        boolean floats = Math.abs(bat.stored() - was) <= 40;
        clear(l);
        bat = put(l, O.offset(4, 0, 0), Power.BATTERY.get().defaultBlockState());
        bat.testFill(0.5);
        var load = coil(l, O, 200);
        pair(l, bat, load);
        ticks(l, 40);
        double[] heat = new double[2], v = new double[2], spent = new double[2];
        for (int k = 0; k < 2; k++) {
            if (k == 1) { Links2.inside(load).setResistance(240 * 240 / (Config.batteryRate() / fe) / 5); ticks(l, 60); }
            was = bat.stored();
            for (int i = 0; i < 100; i++) { ticks(l, 1); v[k] = Wiring.volts(bat); heat[k] += Links2.load(load) * (1 + 0.1 / Links2.inside(load).getResistance()); } // with what the two wires burn
            spent[k] = was - bat.stored();
        }
        check.accept(String.format("battery: floats at its own voltage; gives %,.0f FE for %,.0f watt ticks with the wires, %.0f V under that load; asked for five times too much %,.0f FE for %,.0f, down to %.0f V", spent[0], heat[0], v[0], spent[1], heat[1], v[1]),
                floats && Math.min(heat[0], heat[1]) > 0 && near(spent[0], heat[0] * fe, 0.02) && near(spent[1], heat[1] * fe, 0.02) && v[0] > 200 && v[1] < 200 && v[1] > 60 && spent[1] <= Config.batteryRate() * 105.0 && spent[1] > Config.batteryRate() * 80.0);
        bat.testFill(0);
        ticks(l, 20);
        double empty = Links2.load(load);
        check.accept(String.format("battery: empty it gives nothing (%.2f W)", empty), empty < 1);

        // Power Grid's own connector stuck on a battery leads to the terminals of the battery
        clear(l);
        s = source(l, O, 300);
        bat = put(l, O.offset(4, 0, 0), Power.BATTERY.get().defaultBlockState());
        SmartBlockEntity plug = put(l, O.offset(4, 0, 1), pg("device_connector").setValue(BlockStateProperties.FACING, Direction.NORTH));
        ticks(l, 2);
        pair(l, s, plug);
        ticks(l, 60);
        check.accept(String.format("battery: Power Grid's device connector on it works like its own terminals, %.0f V, %,d FE", Wiring.volts(bat), bat.stored()), near(Wiring.volts(bat), 300 - Config.batteryRate() / fe / 300 * 0.1, 0.02) && bat.stored() > 60 * Config.batteryRate() * 0.8);

        // a line of pylons between two circuits
        clear(l);
        BlockPos a = O.offset(4, 0, 0), z = O.offset(4, 0, 10);
        for (BlockPos p : new BlockPos[]{a, z}) { l.setBlock(p, Power.PYLON.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH), 2); Power.PYLON.get().setPlacedBy(l, p, l.getBlockState(p), null, net.minecraft.world.item.ItemStack.EMPTY); }
        var g = dev.trey.tfmgpetro.power.Grid.of(l);
        String no = g.join(l, a, z);
        g.out(z, true);
        SmartBlockEntity in = (SmartBlockEntity) l.getBlockEntity(a), end = (SmartBlockEntity) l.getBlockEntity(z);
        ALL.add(in);
        ALL.add(end);
        s = source(l, O, 480);
        Motors.testPlace(MotorKind.SMALL, l, O.offset(8, 0, 10), Direction.SOUTH);
        m = (MotorBlockEntity) l.getBlockEntity(O.offset(8, 0, 10));
        ALL.add(m);
        m.set(256, true);
        pair(l, s, in);
        pair(l, end, m);
        ticks(l, 500);
        check.accept(String.format("pylons: wires into one, wires out of the other: %.0f V and %.0f V, the motor there runs%s", Wiring.volts(in), Wiring.volts(end), no == null || no.isEmpty() ? "" : " " + no), m.running() && near(Wiring.volts(in), 480, 0.02) && near(Wiring.volts(end), Config.wireVolts(), 0.05));
        for (BlockPos p : new BlockPos[]{a, z}) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);

        // the feeder breaker
        clear(l);
        s = source(l, O, 240);
        FeederBlockEntity f = put(l, O.offset(4, 0, 0), WireContent.FEEDER.get().defaultBlockState());
        load = coil(l, O.offset(8, 0, 0), 100);
        wire(l, s, 0, f, 0);
        wire(l, s, 1, f, 1);
        wire(l, f, 2, load, 0);
        wire(l, f, 3, load, 1);
        ticks(l, 20);
        double on = Links2.load(load);
        boolean reads = near(f.watts(), on, 0.03) && near(f.volts(), 240, 0.01) && near(f.amps(), f.watts() / 240, 0.01);
        f.set(false);
        ticks(l, 5);
        double off = Links2.load(load);
        ticks(l, 110); // its circuit is taken apart meanwhile
        f.set(true);
        ticks(l, 10);
        double again = Links2.load(load);
        f.limit(1);
        ticks(l, 40);
        boolean trips = f.tripped() && !f.on() && Links2.load(load) < 1 && l.getBlockState(f.getBlockPos()).getValue(FeederBlock.TRIPPED);
        l.setBlock(f.getBlockPos().west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        f.limit(0);
        f.set(true);
        ticks(l, 5);
        boolean held = f.open() && !f.tripped();
        l.setBlock(f.getBlockPos().west(), Blocks.AIR.defaultBlockState(), 3);
        ticks(l, 10);
        check.accept(String.format("feeder breaker: %.0f W through it, %.3f W when open, %.0f W closed again after a while", on, off, again), reads && on > 100 && off < 0.1 && near(again, on, 0.01));
        check.accept("feeder breaker: trips over its limit, a signal holds it open, closes again without one", trips && held && !f.open() && Links2.load(load) > 100);

        // the control room
        var gauge = (VoltageGaugeBlockEntity) (SmartBlockEntity) put(l, O.offset(4, 0, 3), pg("voltage_gauge"));
        pair(l, s, gauge);
        var lv = (SwitchBlockEntity) (SmartBlockEntity) put(l, O.offset(6, 0, 3), pg("mv_switch"));
        ticks(l, 10);
        var r = new HashMap<String, Double>();
        Kind.at(l, f.getBlockPos()).kind().testRead(l, f.getBlockPos(), r);
        boolean fed = Kind.at(l, f.getBlockPos()).kind() == Kind.FEEDER && r.size() == Kind.FEEDER.reads.size() && near(r.get("volts"), 240, 0.01) && r.get("power") > 100 && r.get("on") == 1 && r.get("energy") > 0;
        Kind.FEEDER.write(l, f.getBlockPos(), "limit", 60);
        Kind.FEEDER.write(l, f.getBlockPos(), "on", 0);
        r.clear();
        Kind k = Kind.at(l, gauge.getBlockPos()).kind();
        k.testRead(l, gauge.getBlockPos(), r);
        boolean measures = k == Kind.VOLTS && near(r.get("volts"), 240, 0.02);
        Kind sw = Kind.at(l, lv.getBlockPos()).kind();
        sw.write(l, lv.getBlockPos(), "on", 1);
        r.clear();
        sw.testRead(l, lv.getBlockPos(), r);
        boolean flips = sw == Kind.SWITCH && r.get("on") == 1 && !l.getBlockState(lv.getBlockPos()).getValue(BlockStateProperties.OPEN);
        check.accept("control room: reads and switches a feeder breaker, reads a voltage gauge, flips a switch of Power Grid", fed && f.limit() == 60 && !f.on() && measures && flips);

        // kept when saved
        var saved = f.saveWithFullMetadata(l.registryAccess());
        var copy = (FeederBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(f.getBlockPos(), f.getBlockState(), saved, l.registryAccess());
        check.accept("feeder breaker: limit, state and meter survive a save", copy != null && copy.limit() == 60 && !copy.on() && copy.used() == f.used() && f.used() > 0);

        // the electrolyzer
        clear(l);
        BlockPos u = O.offset(6, 0, 4);
        l.setBlock(u, Units.of(UnitKind.ELECTROLYZER).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.SOUTH), 3);
        UnitBlockEntity el = (UnitBlockEntity) l.getBlockEntity(u);
        el.finish();
        ALL.add(el);
        s = source(l, O, 480);
        pair(l, s, el);
        ticks(l, 400);
        el.testTanks()[0].fill(new FluidStack(Fluids.WATER, 4000), IFluidHandler.FluidAction.EXECUTE);
        double asks = out(s);
        ticks(l, 200);
        int water = 4000 - el.testTanks()[0].getFluidAmount(), h2 = el.testTanks()[1].getFluidAmount(), o2 = el.testTanks()[2].getFluidAmount();
        double runsAt = out(s) * worth;
        check.accept(String.format("electrolyzer: %d mB of water to %d of hydrogen and %d of oxygen on wires, %.0f FE worth per tick", water, h2, o2, runsAt), water >= 1500 && h2 == water && Math.abs(o2 * 2 - water) <= 2 && runsAt > Config.electrolyzerPower() * 0.5 && runsAt < Config.electrolyzerPower() * 1.4);
        BreakerSelfTest.run(l, check);
        VoltsSelfTest.run(l, check);
        WireFieldTest.hands(l, check);
        WireFieldTest.generator(l, check);
        clear(l);
        TerminalSelfTest.run(l, check);
        TransformerSelfTest.run(l, check);
        SteadySelfTest.run(l, check);
        dev.trey.tfmgpetro.power.StationSelfTest.run(l, check);
        TfmgPetro.LOG.info("[tfmgpetro selftest] wires done, asked {} W with full tanks", Math.round(asks));
    }

    /** Pictures only: a real hanging wire, a motor, a post or pylon, volts of a creative source, a full battery. */
    public static void scene(ServerLevel l, String[] a) {
        int[] n = new int[a.length];
        for (int i = 2; i < a.length; i++) try { n[i] = Integer.parseInt(a[i]); } catch (NumberFormatException e) { n[i] = 0; }
        BlockPos p = new BlockPos(n[3], n[4], n[5]);
        switch (a[1]) {
            case "wire" -> {
                var item = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("powergrid:" + a[2])), 1);
                var w = org.patryk3211.powergrid.electricity.wire.HangingWireEntity.create(l, new BlockWireEndpoint(p, n[6]), new BlockWireEndpoint(new BlockPos(n[7], n[8], n[9]), n[10]), item, null);
                if (a.length > 11) w.setColor(net.minecraft.world.item.DyeColor.byName(a[11], net.minecraft.world.item.DyeColor.BLACK));
                l.addFreshEntity(w);
            }
            case "motor" -> { Motors.testPlace(MotorKind.valueOf(a[2]), l, p, Direction.byName(a[6])); if (l.getBlockEntity(p) instanceof MotorBlockEntity m) m.set(n[7], true); }
            case "tall" -> { var b = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("tfmgpetro:" + a[2])); l.setBlock(p, b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.byName(a[6])), 3); b.setPlacedBy(l, p, l.getBlockState(p), null, net.minecraft.world.item.ItemStack.EMPTY); }
            case "volts" -> { if (l.getBlockEntity(p) instanceof CreativeSourceBlockEntity s) s.setValue(n[2]); }
            case "limit" -> { if (l.getBlockEntity(p) instanceof FeederBlockEntity f) { f.limit(Math.max(0, n[2])); if (n[2] < 0) f.set(false); } }
            case "charge" -> { if (l.getBlockEntity(p) instanceof BatteryBlockEntity b) b.testFill(n[2] / 100.0); }
            case "say" -> { if (l.getBlockEntity(p) instanceof SmartBlockEntity b) TfmgPetro.LOG.info("[shots] {} at {}: {} V, {}", b.getBlockState().getBlock().getDescriptionId(), p, Wiring.volts(b), b instanceof MotorBlockEntity m ? m.getSpeed() + " RPM" : b instanceof FeederBlockEntity f ? f.volts() + " V " + f.amps() + " A" : ""); }
            default -> {}
        }
    }

    /** Pictures only: every machine on wires there is, wherever a ship has taken it, says how it is or has its breaker switched. */
    public static void everywhere(ServerLevel l, String what) {
        int wires = 0;
        for (var e : l.getAllEntities()) if (e instanceof org.patryk3211.powergrid.electricity.wire.HangingWireEntity w && !w.isRemoved()) wires++;
        StringBuilder s = new StringBuilder();
        for (SmartBlockEntity b : KNOWN.stream().filter(b -> !b.isRemoved()).toList()) {
            if (b instanceof FeederBlockEntity f) { if (what.equals("@off")) f.set(false); if (what.equals("@on")) f.set(true); s.append(String.format(" [breaker %s %s %.0f V %.2f A]", b.getBlockPos().toShortString(), f.on(), f.volts(), f.amps())); }
            else s.append(String.format(" [%s %s %.0f V%s]", b.getBlockState().getBlock().getDescriptionId().replaceAll(".*\\.", ""), b.getBlockPos().toShortString(), Wiring.volts(b), b instanceof MotorBlockEntity m ? " " + m.getSpeed() + " RPM" : b instanceof BatteryBlockEntity x ? " " + x.stored() + " FE" : ""));
        }
        TfmgPetro.LOG.info("[shots] {}: {} wires,{}", what, wires, s);
    }
    /** Filled by our block entities when they load, only while pictures are taken. */
    static final java.util.Set<SmartBlockEntity> KNOWN = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    static void known(SmartBlockEntity b) { if (Boolean.getBoolean("tfmgpetro.shots") && b.getLevel() instanceof ServerLevel) KNOWN.add(b); }

    static void drain(MotorBlockEntity m) { m.testEmpty(); }

    /** What Power Grid itself says went through its own blocks. */
    static final class Links2 {
        static double power(CreativeSourceBlockEntity s) {
            for (var n : s.getElectricBehaviour().getInternalNodes()) if (n instanceof org.patryk3211.powergrid.electricity.sim.node.VoltageSourceCoupling c) return Double.isFinite(c.getCurrent()) ? Math.abs(c.getCurrent() * c.getVoltage()) : 0;
            return 0;
        }
        /** Watts in a creative resistor. */
        static double load(SmartBlockEntity b) {
            var w = inside(b);
            return w.getNetwork() == null ? 0 : w.power();
        }
        static org.patryk3211.powergrid.electricity.sim.ElectricWire inside(SmartBlockEntity b) {
            for (Class<?> c = b.getClass(); c != null; c = c.getSuperclass()) for (var f : c.getDeclaredFields()) if (org.patryk3211.powergrid.electricity.sim.ElectricWire.class.isAssignableFrom(f.getType())) try {
                f.setAccessible(true);
                return (org.patryk3211.powergrid.electricity.sim.ElectricWire) f.get(b);
            } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
            throw new IllegalStateException("no wire in it");
        }
    }

    private WireSelfTest() {}
}
