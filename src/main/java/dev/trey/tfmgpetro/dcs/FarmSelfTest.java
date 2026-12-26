package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.Motors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.BiConsumer;

/** Tank farm and low power on made-up devices that behave like the real ones, then a real motor. */
public final class FarmSelfTest {
    private static Plant plant(String... devices) {
        Plant p = new Plant(4321, "farm");
        p.testing = true;
        for (String d : devices) {
            String[] x = d.split("=");
            Kind k = Kind.valueOf(x[1]);
            p.link(x[0], k, Level.OVERWORLD, new BlockPos(p.devices.size(), 0, 0), "test");
            for (String r : k.reads) p.devices.get(x[0]).values.put(r, 0.0);
        }
        return p;
    }

    private static double v(Plant p, String tag, String prop) { return p.devices.get(tag).values.get(prop); }
    private static void put(Plant p, String tag, String prop, double v) { p.devices.get(tag).values.put(prop, v); }

    private static void tank(Plant p, String tag, double buckets, double most, String what) {
        put(p, tag, "amount", buckets * 1000);
        put(p, tag, "most", most * 1000);
        put(p, tag, "level", buckets * 100 / most);
        p.devices.get(tag).what = buckets > 0 ? what : "";
    }

    /** One line, V-1 from TK-1 and V-2 from TK-2; what goes in comes out 20 seconds later in the tank for that product. */
    private static final class World {
        final Plant p;
        final ArrayDeque<double[]> line = new ArrayDeque<>();
        int time, both;
        double spilled;
        World(Plant p) { this.p = p; }

        void second() {
            time++;
            p.second(null);
            if (v(p, "V-1", "on") != 0 && v(p, "V-2", "on") != 0) both++;
            for (int i = 1; i <= 2; i++) {
                double flow = v(p, "V-" + i, "on") != 0 ? Math.min(500 * 20, v(p, "TK-" + i, "amount")) : 0;
                put(p, "V-" + i, "flow", flow / 20);
                if (flow > 0) line.add(new double[]{time + 20, flow, i});
                tank(p, "TK-" + i, (v(p, "TK-" + i, "amount") - flow) / 1000, 1000, i == 1 ? "a:diesel" : "a:jet");
            }
            while (!line.isEmpty() && line.peek()[0] <= time) {
                double[] b = line.poll();
                String to = "TK-" + (int) (10 + b[2]);
                double now = v(p, to, "amount") + b[1], most = v(p, to, "most");
                spilled += Math.max(0, now - most);
                tank(p, to, Math.min(now, most) / 1000, most / 1000, b[2] == 1 ? "a:diesel" : "a:jet");
            }
        }
    }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        Plant p = plant("TK-1=TANK", "TK-2=TANK", "TK-11=TANK", "TK-12=TANK", "V-1=VALVE", "V-2=VALVE", "PL-1=LINE", "MV-1=METER");
        tank(p, "TK-1", 900, 1000, "a:diesel");
        tank(p, "TK-2", 900, 1000, "a:jet");
        tank(p, "TK-11", 300, 500, "a:diesel");
        tank(p, "TK-12", 100, 500, "a:jet");
        World w = new World(p);
        w.second();
        String no = p.farm.add(p, "TK-1", "V-1", "PL-1", "TK-11"), bad = p.farm.add(p, "TK-1", "TK-2", "", "TK-11"), two = p.farm.add(p, "TK-2", "V-2", "PL-1", "TK-12");
        for (int i = 0; i < 5; i++) w.second();
        boolean rests = v(p, "V-1", "on") == 0 && v(p, "V-2", "on") == 0;
        for (Farm.Route r : p.farm.routes) r.auto = true;
        w.second();
        boolean lowest = v(p, "V-2", "on") == 1 && v(p, "V-1", "on") == 0;
        for (int i = 0; i < 400; i++) w.second();
        double d = v(p, "TK-11", "level"), j = v(p, "TK-12", "level");
        check.accept("farm: two products share one line, the lowest tank first, and nothing runs over: " + Plant.show(d) + "%, " + Plant.show(j) + "%", no == null && bad != null && two == null && rests && lowest && w.both == 0 && w.spilled == 0 && d > 85 && d <= 96 && j > 85 && j <= 96);

        // an order of so many buckets
        for (Farm.Route r : p.farm.routes) r.auto = false;
        tank(p, "TK-11", 0, 500, "");
        double had = v(p, "TK-1", "amount");
        boolean ordered = p.farm.send(p, p.farm.routes.getFirst(), 200) == null;
        for (int i = 0; i < 90; i++) w.second();
        double sent = (had - v(p, "TK-1", "amount")) / 1000;
        tank(p, "TK-11", 10, 500, "a:jet");
        String wrong = p.farm.send(p, p.farm.routes.getFirst(), 10);
        check.accept("farm: an order of 200 buckets sends " + Plant.show(sent) + ", and nothing goes into a tank with another product", ordered && Math.abs(sent - 200) <= 10 && p.farm.orders.isEmpty() && v(p, "V-1", "on") == 0 && wrong != null && wrong.contains("another product"));

        // a metering valve sends to the bucket, more than one batch at a time
        tank(p, "TK-1", 3000, 4000, "a:diesel");
        tank(p, "TK-11", 0, 3000, "");
        put(p, "MV-1", "on", 1);
        p.farm.add(p, "TK-1", "MV-1", "PL-1", "TK-11");
        Farm.Route exact = p.farm.routes.getLast();
        exact.auto = false;
        p.farm.send(p, exact, 1337);
        double through = 0, open = 0;
        for (int i = 0; i < 400; i++) {
            p.second(null);
            if (open == 0 && v(p, "MV-1", "run") != 0) open = v(p, "MV-1", "batch") * 1000;
            if (v(p, "MV-1", "run") == 0) open = 0;
            double flow = Math.min(open, 10_000);
            open -= flow;
            through += flow;
            put(p, "MV-1", "sold", through / 1000);
            put(p, "MV-1", "flow", flow / 20);
            if (open == 0) put(p, "MV-1", "run", 0);
        }
        check.accept("farm: through a metering valve 1337 buckets are " + Plant.show(through / 1000), through == 1_337_000 && p.farm.orders.isEmpty() && p.farm.jobs.isEmpty());
        p.farm.drop(p, exact);

        // nothing comes: alarm and rest; the emergency stop ends it
        tank(p, "TK-11", 0, 500, "");
        p.farm.send(p, p.farm.routes.getFirst(), 50);
        for (int i = 0; i < 70; i++) p.second(null); // the valve opens, the world stands still
        boolean dry = p.alarms.stream().anyMatch(a -> a.active && a.text.contains("nothing flows")) && v(p, "V-1", "on") == 0;
        p.farm.routes.getFirst().restUntil = 0;
        w.second();
        w.second();
        boolean again = v(p, "V-1", "on") == 1;
        p.shutdown("test", "test");
        w.second();
        boolean stopped = v(p, "V-1", "on") == 0 && p.farm.jobs.isEmpty();
        p.reset("test");
        Plant c = Plant.load(p.save());
        c.testing = true;
        p.link("TK-1X", Kind.TANK, Level.OVERWORLD, p.devices.get("TK-1").pos, "test");
        boolean renamed = p.farm.routes.getFirst().from.equals("TK-1X");
        p.unlink(p.devices.get("TK-12"), "test");
        check.accept("farm: raises an alarm when nothing flows, stops with the emergency stop, is saved, follows new names", dry && again && stopped && c.farm.routes.size() == 2 && c.farm.orders.size() == 1 && c.farm.routes.get(1).line.equals("PL-1") && renamed && p.farm.routes.size() == 1);

        saver(l, check);
    }

    private static void saver(ServerLevel l, BiConsumer<String, Boolean> check) {
        // Three motors on one supply. Each has a buffer; what is used goes with the speed.
        Plant p = plant("M-1=MOTOR", "M-2=MOTOR", "M-3=MOTOR", "M-4=MOTOR", "M-5=MOTOR", "BT-1=BATTERY");
        for (int i = 1; i <= 5; i++) { put(p, "M-" + i, "on", 1); put(p, "M-" + i, "speed", 256); put(p, "M-" + i, "energy", i == 4 ? 0 : 100); put(p, "M-" + i, "rpm", i == 4 ? 0 : 256); }
        put(p, "BT-1", "charge", 80);
        put(p, "M-5", "energy", 12);
        put(p, "M-5", "cut", 1);
        for (int i = 0; i < 20; i++) p.second(null);
        boolean calm = p.saver.level == 0; // M-4 has no wire at all and M-5 is behind an open breaker; both do not count
        p.saver.ranks.put("M-1", 1);
        p.saver.ranks.put("M-3", 0);
        double[] charge = {30};
        double supply = 1500;
        int changes = 0, was = 0, least = 0;
        for (int i = 0; i < 900; i++) {
            if (i == 500) supply = 4000;
            double use = 0;
            for (int m = 1; m <= 3; m++) use += 1000 * p.saver.share("M-" + m);
            charge[0] = Math.clamp(charge[0] + (supply - use) / 1500, 0, 100);
            put(p, "BT-1", "charge", charge[0]);
            put(p, "BT-1", "in", supply);
            put(p, "BT-1", "out", use);
            p.second(null);
            if (p.saver.level != was) changes++;
            was = p.saver.level;
            if (i == 499) least = (int) charge[0];
            if (i == 499 && (p.saver.level < 4 || p.saver.share("M-1") > 0.3 || p.saver.share("M-3") != 1 || p.saver.share("M-2") >= 1 || p.memory("$saving") != p.saver.level || p.alarms.stream().noneMatch(a -> a.active && a.text.contains("POWER LOW")))) calm = false;
        }
        boolean back = p.saver.level == 0 && p.saver.share("M-1") == 1 && p.alarms.stream().noneMatch(a -> a.active && a.text.contains("POWER LOW"));
        check.accept("low power: slows the least important first, never those told not to, keeps the battery at " + least + "%, and comes back to full speed; " + changes + " changes in 15 minutes", calm && least > 5 && back && changes < 40);
        p.saver.enabled = false;
        put(p, "BT-1", "charge", 1);
        put(p, "BT-1", "in", 0);
        for (int i = 0; i < 30; i++) p.second(null);
        boolean off = p.saver.level == 0;
        p.saver.enabled = true;
        // one battery fills another: nothing is lost, nothing is slowed
        p.link("BT-2", Kind.BATTERY, Level.OVERWORLD, new BlockPos(99, 0, 0), "test");
        for (String r : Kind.BATTERY.reads) put(p, "BT-2", r, 0);
        put(p, "BT-1", "charge", 10); put(p, "BT-1", "out", 4000);
        put(p, "BT-2", "charge", 60); put(p, "BT-2", "in", 3900);
        for (int i = 0; i < 30; i++) p.second(null);
        check.accept("low power: a battery that fills another one is no shortage", p.saver.level == 0);
        check.accept("low power: can be switched off", off);

        // the motor itself
        BlockPos at = new BlockPos(40, 160, 40);
        Motors.testPlace(dev.trey.tfmgpetro.motor.MotorKind.SMALL, l, at, Direction.EAST);
        boolean slowed = false, forgets = false;
        if (l.getBlockEntity(at) instanceof MotorBlockEntity m) {
            m.set(200, true);
            m.slow(0.5F);
            slowed = m.wanted() == 100 && m.target() == 200;
            m.slow(1);
            forgets = m.wanted() == 200;
        }
        l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        check.accept("low power: a motor runs slower and keeps the speed it was set to", slowed && forgets);
    }

    /** Screenshot test: two products on one line, driven by a motor that gets its power over pylons. */
    public static void scene(net.minecraft.server.level.ServerPlayer player, int step) {
        ServerLevel l = player.serverLevel();
        BlockPos s = new BlockPos(0, -60, 0), end = s.east(61), pc = new BlockPos(14, -60, 14);
        if (step == 0) {
            BlockPos e = dev.trey.tfmgpetro.pipeline.PipelineSelfTest.build(l, s, 60, 1000);
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps line ends at {}", e);
            String jet = "tfmgpetro:jet_fuel", diesel = "tfmg:diesel";
            dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(l, s.offset(-2, 0, -6), jet, 90);
            dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(l, s.offset(-2, 0, 2), diesel, 80);
            for (int i = 0; i < 2; i++) {
                l.setBlock(s.offset(0, 0, i * 2 - 1), dev.trey.tfmgpetro.valve.Valves.VALVE.get().defaultBlockState().setValue(dev.trey.tfmgpetro.valve.ControlValveBlock.FACING, i == 0 ? Direction.SOUTH : Direction.NORTH), 3);
                Kind.VALVE.write(l, s.offset(0, 0, i * 2 - 1), "amount", 512);
            }
            dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sorter(l, e.east(), Direction.EAST, "", jet, diesel);
            dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(l, e.offset(1, 0, -5), jet, 20);
            dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(l, e.offset(1, 0, 1), diesel, 35);
            Motors.testPlace(dev.trey.tfmgpetro.motor.MotorKind.MEDIUM, l, s.offset(5, 0, 2), Direction.NORTH);
            var bat = dev.trey.tfmgpetro.power.Power.BATTERY.get().defaultBlockState();
            for (int i = 0; i < 3; i++) l.setBlock(s.offset(5, 0, 5 + i), bat, 3);
            for (int i = 0; i < 4; i++) l.setBlock(s.offset(-30, 0, 38 + i), bat, 3);
            ((dev.trey.tfmgpetro.power.BatteryBlockEntity) l.getBlockEntity(s.offset(-30, 0, 38))).testFill(0.9);
            dev.trey.tfmgpetro.power.GridSelfTest.string(l, s.offset(-29, 0, 38), s.offset(-24, 0, 90), s.offset(40, 0, 60), s.offset(5, 0, 8));
        } else if (step == 1) {
            l.setBlock(pc, Dcs.COMPUTER.get().defaultBlockState().setValue(ComputerBlock.FACING, Direction.NORTH), 3);
            Dcs.COMPUTER.get().setPlacedBy(l, pc, l.getBlockState(pc), player, net.minecraft.world.item.ItemStack.EMPTY);
            Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
            for (Plant q : Dcs.of(player.server).plants.values()) if (q.computer != null && q.computer.pos().equals(pc)) p = q;
            p.name = "Tank farm";
            Object[][] all = {{"TK-1", s.offset(0, 1, -4)}, {"TK-2", s.offset(0, 1, 4)}, {"V-1", s.north()}, {"V-2", s.south()}, {"PL-1", s}, {"TK-11", end.offset(2, 1, -3)}, {"TK-12", end.offset(2, 1, 3)}, {"M-1", s.offset(5, 0, 2)}, {"P-1", s.offset(5, 0, 0)},
                    {"BT-1", s.offset(-30, 0, 38)}, {"BT-2", s.offset(5, 0, 5)}, {"PY-1", s.offset(-29, 0, 38)}, {"PY-2", s.offset(5, 0, 8)}};
            for (Object[] a : all) {
                Kind.At k = Kind.at(l, (BlockPos) a[1]);
                String no = k == null ? "nothing at " + a[1] + ", " + l.getBlockState((BlockPos) a[1]) : p.link((String) a[0], k.kind(), l.dimension(), k.pos(), "Trey");
                if (no != null) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps {} not linked: {}", a[0], no);
            }
            p.set("M-1", "speed", 256, "Trey", true);
            p.set("M-1", "on", 1, "Trey", true);
            p.second(player.server);
            for (int i = 1; i <= 2; i++) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps route {}", p.farm.add(p, "TK-" + i, "V-" + i, "PL-1", "TK-1" + i));
            p.farm.routes.forEach(r -> { r.auto = true; r.lot = 60; });
        } else if (step == 2) DcsNet.openMain(player, pc);
        else {
            Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
            for (Plant q : Dcs.of(player.server).plants.values()) if (q.computer != null && q.computer.pos().equals(pc)) p = q;
            for (Plant.Device d : p.devices.values()) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps {} {} {}", d.tag, d.what, d.values);
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps saver {} {}, log {}", p.saver.level, p.saver.why, p.log.stream().map(x -> x.substring(14)).toList());
            if (step == 4) { // the supply goes
                p.set("PY-1", "on", 0, "Trey", true);
                ((dev.trey.tfmgpetro.power.BatteryBlockEntity) l.getBlockEntity(s.offset(5, 0, 5))).testFill(0.12);
            } else if (step == 5) {
                p.set("PY-1", "on", 1, "Trey", true);
                ((dev.trey.tfmgpetro.power.BatteryBlockEntity) l.getBlockEntity(s.offset(5, 0, 5))).testFill(0.6);
            }
        }
    }

    private FarmSelfTest() {}
}
