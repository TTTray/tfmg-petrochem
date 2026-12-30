package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.Motors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.function.BiConsumer;

/** The plant language on made-up devices, then a few real blocks. */
public final class DcsSelfTest {
    private static Plant plant() {
        Plant p = new Plant(1234, "test");
        p.testing = true;
        Kind[] kinds = {Kind.TANK, Kind.MOTOR, Kind.PUMP, Kind.TAP, Kind.FLOW, Kind.FLARE, Kind.LINE};
        for (int i = 0; i < kinds.length; i++) {
            String tag = kinds[i].prefix + "-1";
            p.link(tag, kinds[i], Level.OVERWORLD, new BlockPos(i, 0, 0), "test");
            for (String r : kinds[i].reads) p.devices.get(tag).values.put(r, 0.0);
        }
        return p;
    }

    private static void go(Plant p, int seconds) { for (int i = 0; i < seconds; i++) p.second(null); }
    private static double v(Plant p, String tag, String prop) { return p.devices.get(tag).values.get(prop); }
    private static void put(Plant p, String tag, String prop, double v) { p.devices.get(tag).values.put(prop, v); }
    private static double calc(Plant p, String e) { return new Expr(e, (t, r) -> p.wrong(t, r, false)).get(p); }

    private static String wrong(Plant p, String text) {
        try {
            Script.parse(text).check(p);
            return "";
        } catch (Script.Wrong e) {
            return "line " + e.line + ": " + e.getMessage();
        }
    }

    /** A new name changes nothing else, and nobody loses a sequence without a word. */
    private static void names(BiConsumer<String, Boolean> check) {
        Plant two = plant();
        two.load("note \"old\"\n", false, "test");
        String mark = DcsNet.mark(two.text), first = "note \"first\"\n", second = "note \"second\"\n";
        DcsNet.change(two, "save", List.of(first, "0", mark), "one");
        var word = DcsNet.change(two, "save", List.of(second, "0", mark), "two");
        boolean safe = two.text.equals(first) && word.contains("Message") && word.getString("Text").equals(first);
        DcsNet.change(two, "save", List.of(second, "0", DcsNet.mark(first)), "two");
        check.accept("two people at the program: nobody wipes out the other's without knowing", safe && two.text.equals(second));
        Plant p = plant();
        p.load("sequence \"Go\"\n  wait 60s\nend\n", true, "test");
        p.start("Go", "test");
        go(p, 2);
        Plant.Device m = p.devices.get("M-1");
        m.auto = false;
        m.waiting.put("speed", 64.0);
        p.raise(1, "M-1: NO SIGNAL", "system");
        p.link("M-9", Kind.MOTOR, Level.OVERWORLD, m.pos, "test");
        Plant.Device n = p.devices.get("M-9");
        boolean kept = n != null && !p.devices.containsKey("M-1") && !n.auto && n.waiting.get("speed") == 64 && n.values.size() == Kind.MOTOR.reads.size() && p.alarms.stream().noneMatch(a -> a.active && a.text.startsWith("M-1:"));
        boolean told = p.log.stream().anyMatch(x -> x.contains("Sequence Go cancelled"));
        check.accept("dcs: a renamed device stays on manual and keeps what it was told, its old alarm ends, a sequence that is cut short says so: " + kept + told, kept && told);
    }

    /** A tripped motor says why, and is quiet again once it has been reset. */
    private static void motors(BiConsumer<String, Boolean> check) {
        Plant p = plant();
        boolean ok = true;
        StringBuilder how = new StringBuilder();
        for (int why = 1; why <= 3; why++) {
            put(p, "M-1", "trip", why);
            go(p, 1);
            var on = p.alarms.stream().filter(a -> a.active && a.text.startsWith("M-1: T")).map(a -> a.text).toList();
            ok &= on.size() == 1 && on.getFirst().contains(why == 1 ? "TOO MANY VOLTS" : why == 2 ? "OVERLOAD" : "TOO FEW VOLTS");
            how.append(on);
        }
        put(p, "M-1", "trip", 0);
        go(p, 1);
        ok &= p.alarms.stream().noneMatch(a -> a.active && a.text.startsWith("M-1: T"));
        check.accept("dcs: a motor that has tripped raises an alarm with the reason, which ends with the reset " + how, ok);
    }

    private static void sequences(BiConsumer<String, Boolean> check) {
        Plant p = plant();
        for (String[] d : new String[][]{{"TK-2", "TANK"}, {"TP-2", "TAP"}}) {
            Kind k = Kind.valueOf(d[1]);
            p.link(d[0], k, Level.OVERWORLD, new BlockPos(20 + p.devices.size(), 0, 0), "test");
            for (String r : k.reads) p.devices.get(d[0]).values.put(r, 0.0);
        }
        String text = """
                sequence "Start up"
                  set M-1 on
                  ramp M-1.speed to 100 over 4s
                  wait until TK-1 > 10
                  set P-1 on
                end

                rule "Call"
                  when TK-1 > 80
                  start "Shut down"
                end

                sequence "Shut down"
                  set P-1 off
                  wait 2s
                  set M-1 off
                end
                """;
        boolean same = false;
        try { same = Script.parse(text).text().equals(text); } catch (Script.Wrong e) { dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] dcs {} {}", e.line, e.getMessage()); }
        boolean loads = p.load(text, true, "test") == null;
        go(p, 5);
        boolean rests = v(p, "M-1", "on") == 0;
        p.start("Start up", "test");
        go(p, 8);
        boolean waits = v(p, "M-1", "speed") == 100 && v(p, "P-1", "on") == 0 && p.sequences().getCompound(0).getInt("At") == 3 && p.sequences().getCompound(0).getInt("Of") == 4;
        put(p, "TK-1", "level", 20);
        go(p, 2);
        boolean done = v(p, "P-1", "on") == 1 && !p.sequences().getCompound(0).contains("At") && p.devices.get("M-1").auto;
        put(p, "TK-1", "level", 85);
        go(p, 5);
        check.accept("dcs: a sequence rests until started, waits for a reading, and a rule can start one", same && loads && rests && waits && done && v(p, "P-1", "on") == 0 && v(p, "M-1", "on") == 0);
        p.start("Start up", "test");
        go(p, 1);
        p.shutdown("test", "test");
        go(p, 3);
        String no = p.start("Start up", "test");
        check.accept("dcs: the emergency stop cancels a sequence and none starts before the reset: " + no, v(p, "M-1", "on") == 0 && !p.sequences().getCompound(0).contains("At") && no != null && no.contains("emergency"));
        p.reset("test");
        check.accept("dcs: mistakes in sequences and farms", wrong(p, "rule \"a\"\n when on\n start \"b\"\nend").startsWith("line 3: there is no sequence") && wrong(p, "sequence \"a\"\n when on\nend").startsWith("line 2")
                && wrong(p, "fill TK-1 TK-2 through TP-1 up to 90").contains("2 and 1") && wrong(p, "fill TK-1 through TK-2 up to 90").startsWith("line 1") && wrong(p, "sequence \"a\"\nend\nsequence \"a\"\nend").startsWith("line 3"));

        put(p, "TK-1", "level", 50);
        put(p, "TK-2", "level", 93);
        p.load("fill TK-1 TK-2 through TP-1 TP-2 up to 95", true, "test");
        go(p, 2);
        boolean first = v(p, "TP-1", "on") == 1 && v(p, "TP-2", "on") == 0;
        put(p, "TK-1", "level", 95);
        go(p, 1);
        boolean slack = v(p, "TP-1", "on") == 0 && v(p, "TP-2", "on") == 0;
        put(p, "TK-2", "level", 60);
        go(p, 1);
        boolean second = v(p, "TP-1", "on") == 0 && v(p, "TP-2", "on") == 1;
        put(p, "TK-1", "level", 10);
        put(p, "TK-2", "level", 94);
        go(p, 1);
        boolean stays = v(p, "TP-2", "on") == 1;
        p.load("empty TK-1 TK-2 through TP-1 TP-2 down to 20", true, "test");
        go(p, 1);
        check.accept("dcs: a tank farm fills one tank after the other and empties them the same way", first && slack && second && stays && v(p, "TP-1", "on") == 0 && v(p, "TP-2", "on") == 1);
    }

    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        names(check);
        motors(check);
        sequences(check);
        writer(check);
        code(check);
        Plant p = plant();
        go(p, 1);
        put(p, "TK-1", "level", 42.0);
        check.accept("dcs: sums and conditions", calc(p, "1 + 2 * 3 - 4 / 2") == 5 && calc(p, "TK-1 > 40 and not (TK-1.level >= 50 or M-1.on)") == 1 && calc(p, "min(3, max(1, 2)) * 2m") == 240 && calc(p, "-(2 - 5) = 3") == 1 && calc(p, "TK-1 < 50%") == 1);
        p.devices.get("FT-1").gone = true;
        check.accept("dcs: an unknown reading is neither yes nor no", Double.isNaN(calc(p, "FT-1 > 5")) && calc(p, "FT-1 > 5 and off") == 0 && calc(p, "FT-1 > 5 or on") == 1 && Double.isNaN(calc(p, "not FT-1 > 5")) && calc(p, "signal(FT-1)") == 0);
        p.devices.get("FT-1").gone = false;
        String[][] bad = {{"rule \"a\"\n  when TK-9 > 5\nend", "line 2: there is no device TK-9"}, {"rule \"a\"\n  when TK-1 > \nend", "line 2"}, {"rule \"a\"\n when TK-1 > 5\n set TK-1 5\nend", "line 3: TK-1 can only be read"},
                {"rule \"a\"\n when TK-1 > 5", "line 1: 'end' is missing"}, {"set M-1 on", "line 1"}, {"rule \"a\"\n set M-1 on\nend", "line 1: this needs a 'when'"}, {"rule \"a\"\n when TK-1.weight > 5\nend", "line 2: TK-1 has no reading weight"},
                {"rule \"a\"\n when on\n jump\nend", "line 3: 'jump'"}, {"interlock \"a\"\n when on\n set M-1 on\nend", "line 3"}, {"hold TK-1 at 5 with M-1.on from 0 to 1", "line 1"}, {"rule \"a\"\n when " + "(".repeat(500) + "\nend", "line 2: too many"}, {"rule \"a\"\n when " + "- ".repeat(5000) + "1\nend", "line 2: too many"}};
        boolean all = true;
        for (String[] b : bad) if (!wrong(p, b[0]).startsWith(b[1])) {
            all = false;
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] dcs wanted '{}' got '{}'", b[1], wrong(p, b[0]));
        }
        check.accept("dcs: mistakes are found with their line", all);

        String text = """
                # keeps the tank from running over
                rule "High level"
                  when TK-1 > 95 for 3s
                  alarm high "TK-1 at {TK-1.level}%"
                  set M-1 off
                  wait 5s
                  if TP-1.on
                    set TP-1.amount 0
                  else
                    log "tap was shut"
                  end
                  repeat 3
                    set $count $count + 1
                  end
                  ramp M-1.speed to 200 over 10s
                end

                interlock "Tank empty"
                  when TK-1 < 5
                  block P-1
                end
                """;
        boolean same = false;
        try {
            same = Script.parse(text).text().equals(text) && Script.parse(Script.parse(text).text()).text().equals(text);
        } catch (Script.Wrong e) {
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] dcs {} {}", e.line, e.getMessage());
        }
        check.accept("dcs: text and blocks are the same thing", same);
        check.accept("dcs: a good program loads", p.load(text, true, "test") == null && p.enabled);
        for (String[] s : new String[][]{{"M-1", "on"}, {"TP-1", "on"}, {"P-1", "on"}}) put(p, s[0], s[1], 1);
        put(p, "TP-1", "amount", 500);
        put(p, "M-1", "speed", 100);
        put(p, "TK-1", "level", 97);
        go(p, 3);
        boolean early = v(p, "M-1", "on") == 1;
        go(p, 1);
        check.accept("dcs: 'for 3s' waits, then the rule stops the motor and raises the alarm", early && v(p, "M-1", "on") == 0 && p.alarmLevel() == 2 && p.alarms.getFirst().text.equals("TK-1 at 97%"));
        go(p, 6);
        check.accept("dcs: wait, if, repeat and memory", v(p, "TP-1", "amount") == 0 && p.memory("$count") == 3);
        go(p, 4);
        double half = v(p, "M-1", "speed");
        go(p, 8);
        check.accept("dcs: ramp climbs steadily, " + half + " on the way", half > 120 && half < 180 && v(p, "M-1", "speed") == 200);
        put(p, "TK-1", "level", 50);
        go(p, 1);
        boolean stillShown = p.alarmLevel() == 2 && !p.alarms.getFirst().active;
        p.acknowledge("test");
        check.accept("dcs: an alarm ends by itself but stays until somebody has seen it", stillShown && p.alarmLevel() == 0);
        put(p, "TK-1", "level", 2);
        go(p, 1);
        String no = p.set("P-1", "on", 1, "test", true);
        boolean off = v(p, "P-1", "on") == 0;
        put(p, "TK-1", "level", 20);
        go(p, 1);
        check.accept("dcs: an interlock stops, says why, and lets go again: " + no, off && no != null && no.contains("Tank empty") && p.set("P-1", "on", 1, "test", true) == null);
        p.devices.get("P-1").auto = true;

        // by hand
        p.set("M-1", "speed", 50, "test", true);
        check.accept("dcs: a hand on the controls takes it out of automatic", !p.devices.get("M-1").auto && p.set("M-1", "speed", 80, "rule x", false) != null && v(p, "M-1", "speed") == 50);
        p.auto(p.devices.get("M-1"), true, "test");

        // keep a level
        for (boolean drains : new boolean[]{false, true}) {
            p = plant();
            p.load("hold TK-1 at 60 with M-1.speed from " + (drains ? "256 to 0" : "0 to 256"), true, "test");
            double l = 20, worst = 0;
            for (int i = 0; i < 1800; i++) {
                put(p, "TK-1", "level", l);
                p.second(null);
                l = Math.clamp(l + (v(p, "M-1", "speed") / 256 * 0.6 - 0.25) * (drains ? -1 : 1), 0, 100);
                if (i > 1500) worst = Math.max(worst, Math.abs(l - 60));
            }
            check.accept("dcs: holds a tank at 60% by " + (drains ? "draining" : "filling") + ", off by " + Plant.show(worst), worst < 1.5);
        }
        p = plant();
        p.load("hold FT-1 at 500 with M-1.speed from 0 to 256", true, "test");
        double f = 0, worst = 0;
        for (int i = 0; i < 120; i++) {
            put(p, "FT-1", "flow", f);
            p.second(null);
            f = v(p, "M-1", "speed") * 4;
            if (i > 60) worst = Math.max(worst, Math.abs(f - 500));
        }
        check.accept("dcs: holds a flow without swinging, off by " + worst, worst < 15);

        // no signal
        p = plant();
        p.load("rule \"r\"\n when TK-1 < 10\n set M-1 on\nend", true, "test");
        put(p, "TK-1", "level", 50);
        go(p, 1);
        p.devices.get("TK-1").gone = true;
        put(p, "TK-1", "level", 0);
        go(p, 3);
        check.accept("dcs: without a signal nothing is done and an alarm comes", v(p, "M-1", "on") == 0 && p.alarms.stream().anyMatch(a -> a.active && a.text.contains("NO SIGNAL")));

        // emergency stop
        p = plant();
        for (String t : new String[]{"M-1", "P-1", "TP-1", "PL-1"}) put(p, t, "on", 1);
        p.shutdown("fire", "test");
        boolean first = v(p, "M-1", "on") == 0 && v(p, "P-1", "on") == 0 && v(p, "PL-1", "on") == 1;
        go(p, 3);
        String refused = p.set("M-1", "on", 1, "test", true);
        boolean stopped = v(p, "TP-1", "on") == 0 && v(p, "PL-1", "on") == 0 && v(p, "FL-1", "start") == 5 && p.alarmLevel() == 3;
        p.reset("test");
        check.accept("dcs: emergency stop goes in order and holds until reset", first && stopped && refused != null && p.set("M-1", "on", 1, "test", true) == null);

        // a hungry program
        p = plant();
        p.load("rule \"r\"\n every 1s\n repeat 1000\n  repeat 1000\n   repeat 1000\n    set $n $n + 1\n   end\n  end\n end\nend", true, "test");
        long t0 = System.nanoTime();
        go(p, 100);
        double ms = (System.nanoTime() - t0) / 1e8;
        check.accept(String.format("dcs: a runaway program is cut off, %.3f ms a second", ms), ms < 5 && p.memory("$n") > 1000 && p.enabled);
        // a full plant
        p = plant();
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 100; i++) big.append("rule \"r").append(i).append("\"\n when TK-1 > ").append(i).append(" and FT-1.flow < 100 or M-1.speed > 300\n set $x").append(i).append(" 1\nend\n");
        p.load(big.toString(), true, "test");
        for (int i = 2; i < 194; i++) p.link("TK-" + i, Kind.TANK, Level.OVERWORLD, new BlockPos(i, 5, 0), "test");
        go(p, 200);
        t0 = System.nanoTime();
        go(p, 200);
        check.accept(String.format("dcs: 200 devices and 100 rules take %.3f ms a second", (System.nanoTime() - t0) / 2e8), p.devices.size() == 199);

        // dry run and saving
        p = plant();
        p.load(text, true, "test");
        var dry = p.dryRun(text);
        check.accept("dcs: a dry run tells but does not touch", dry.stream().anyMatch(x -> x.contains("M-1.on = 0")) && dry.stream().anyMatch(x -> x.contains("block P-1")) && p.memory.isEmpty() && p.alarms.isEmpty());
        p.owner = java.util.UUID.randomUUID();
        p.pipes.add(new Plant.Pipe("TK-1", "P-1"));
        Plant fresh = new Plant(9999, "Plant");
        fresh.needsName = true;
        DcsNet.change(fresh, "name", List.of("   "), "test");
        check.accept("dcs: blank name keeps first-use prompt after reload", Plant.load(fresh.save()).needsName);
        DcsNet.change(fresh, "name", List.of("  South Works  "), "test");
        Plant renamed = Plant.load(fresh.save());
        check.accept("dcs: named plants stay named after reload", !renamed.needsName && renamed.name.equals("South Works"));
        Plant q = Plant.load(p.save());
        check.accept("dcs: saves and loads", q.devices.keySet().equals(p.devices.keySet()) && q.text.equals(p.text) && q.enabled && q.pipes.equals(p.pipes) && q.owner.equals(p.owner) && q.save().equals(p.save()));

        clicked(check);
        // real blocks
        BlockPos o = new BlockPos(40, 120, 40);
        for (BlockPos b : BlockPos.betweenClosed(o.offset(-3, 0, -3), o.offset(8, 4, 8))) level.setBlock(b, Blocks.AIR.defaultBlockState(), 18);
        Motors.testPlace(dev.trey.tfmgpetro.motor.MotorKind.SMALL, level, o, Direction.EAST);
        level.setBlock(o.offset(5, 0, 0), Dcs.BOX.get().defaultBlockState().setValue(ControlBoxBlock.FACING, Direction.UP), 3);
        Plant r = new Plant(4321, "real");
        Kind.At motor = Kind.at(level, o), box = Kind.at(level, o.offset(5, 0, 0));
        r.link("M-1", motor.kind(), level.dimension(), motor.pos(), "test");
        r.link("IO-1", box.kind(), level.dimension(), box.pos(), "test");
        r.second(level.getServer());
        r.set("M-1", "speed", 96, "test", true);
        r.set("M-1", "on", 0, "test", true);
        r.set("IO-1", "out", 9, "test", true);
        level.setBlock(o.offset(5, 0, 1), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        r.second(level.getServer());
        MotorBlockEntity m = (MotorBlockEntity) level.getBlockEntity(o);
        check.accept("dcs: real motor and redstone box obey and report", m.target() == 96 && !m.on() && level.getSignal(o.offset(5, 0, 0), Direction.DOWN) == 9 && r.devices.get("IO-1").values.get("in") == 15);
        // a wall of screens
        for (int x = 0; x < 3; x++) for (int y = 0; y < 2; y++) level.setBlock(o.offset(x, y, 5), Dcs.LCD.get().defaultBlockState().setValue(ScreenBlock.FACING, Direction.SOUTH), 3);
        ScreenBlockEntity main = ((ScreenBlockEntity) level.getBlockEntity(o.offset(2, 0, 5))).main();
        boolean wall = main != null && main.wide() == 3 && main.high() == 2 && main.getBlockPos().equals(o.offset(0, 1, 5));
        level.setBlock(o.offset(1, 1, 5), Blocks.AIR.defaultBlockState(), 3);
        check.accept("dcs: panels join to a wall and part again", wall && ((ScreenBlockEntity) level.getBlockEntity(o.offset(0, 1, 5))).wide() == 1);
        for (BlockPos b : BlockPos.betweenClosed(o.offset(-3, 0, -3), o.offset(8, 4, 8))) level.setBlock(b, Blocks.AIR.defaultBlockState(), 18);
        r.second(level.getServer());
        check.accept("dcs: what was broken is reported gone", r.devices.get("M-1").gone && r.alarmLevel() == 2);
    }

    /** For the screenshot test: a control room for the plant that stands there, with a program. */
    public static void scene(net.minecraft.server.level.ServerPlayer player, int step) {
        ServerLevel level = player.serverLevel();
        BlockPos c = new BlockPos(2, -60, 14);
        if (step == 0) {
            level.setBlock(c, Dcs.COMPUTER.get().defaultBlockState().setValue(ComputerBlock.FACING, Direction.NORTH).setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 12), 3);
            Dcs.COMPUTER.get().setPlacedBy(level, c, level.getBlockState(c), player, net.minecraft.world.item.ItemStack.EMPTY);
            Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
            for (int x = 4; x < 9; x++) for (int y = 0; y < 3; y++) level.setBlock(new BlockPos(x, -58 + y, 15), Dcs.LCD.get().defaultBlockState().setValue(ScreenBlock.FACING, Direction.NORTH), 3);
            for (int x = 5; x < 8; x++) level.setBlock(new BlockPos(x, -60, 12), Dcs.DESK.get().defaultBlockState().setValue(ScreenBlock.FACING, Direction.NORTH).setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 12), 3);
            ((ScreenBlockEntity) level.getBlockEntity(new BlockPos(8, -58, 15))).main().join(p.code);
            for (int x = 5; x < 8; x++) {
                ScreenBlockEntity d = (ScreenBlockEntity) level.getBlockEntity(new BlockPos(x, -60, 12));
                d.join(p.code);
                for (int i = 5; i < x + 1; i++) d.turn();
            }
            Object[][] all = {{"TK-1", -3, -60, 0, 0, 400}, {"PL-1", 0, -60, 0, 170, 400}, {"P-101", 6, -60, 0, 360, 400}, {"M-101", 6, -60, 2, 360, 950}, {"PT-1", 9, -59, 0, 500, 0}, {"FT-1", 11, -59, 0, 660, 0},
                    {"TP-1", 12, -60, 1, 700, 950}, {"TK-3", 11, -60, 5, 1000, 950}, {"TK-2", 18, -60, 0, 1000, 400}, {"P-102", 10, -60, -5, 180, 950}, {"IO-1", 3, -60, 14, 0, 950}};
            level.setBlock(new BlockPos(3, -60, 14), Dcs.BOX.get().defaultBlockState().setValue(ControlBoxBlock.FACING, Direction.NORTH), 3);
            for (Object[] a : all) {
                Kind.At at = Kind.at(level, new BlockPos((int) a[1], (int) a[2], (int) a[3]));
                String no = at == null ? "nothing there" : p.link((String) a[0], at.kind(), level.dimension(), at.pos(), "Trey");
                if (no != null) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps {} not linked: {}", a[0], no);
                else { p.devices.get(a[0]).x = (int) a[4]; p.devices.get(a[0]).y = (int) a[5]; }
            }
            // power: two posts, a battery bank that feeds a breaker panel, a siren
            var pw = dev.trey.tfmgpetro.power.Power.LIGHT_POST.get();
            for (Object[] a : new Object[][]{{pw, -4, 12, "LP-1"}, {dev.trey.tfmgpetro.power.Power.SOLAR_POST.get(), -4, 18, "LP-2"}}) {
                BlockPos at = new BlockPos((int) a[1], -60, (int) a[2]);
                var st = ((dev.trey.tfmgpetro.power.PostBlock) a[0]).defaultBlockState().setValue(dev.trey.tfmgpetro.power.PostBlock.FACING, Direction.NORTH).setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 12);
                level.setBlock(at, st, 3);
                ((dev.trey.tfmgpetro.power.PostBlock) a[0]).setPlacedBy(level, at, st, player, net.minecraft.world.item.ItemStack.EMPTY);
                for (int i = 0; i < 300; i++) if (level.getGameTime() >= 0 && level.getBlockEntity(at) instanceof dev.trey.tfmgpetro.power.PostBlockEntity pe) pe.put(1_000_000, false);
                p.link((String) a[3], Kind.LIGHT, level.dimension(), at, "Trey");
            }
            for (int i = 0; i < 3; i++) level.setBlock(new BlockPos(-3 + i, -60, 15), dev.trey.tfmgpetro.power.Power.BATTERY.get().defaultBlockState().setValue(dev.trey.tfmgpetro.power.BatteryBlock.FACING, Direction.NORTH).setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 12), 3);
            for (int i = 0; i < 2; i++) level.setBlock(new BlockPos(-1, -59 + i, 15), dev.trey.tfmgpetro.power.Power.BATTERY.get().defaultBlockState().setValue(dev.trey.tfmgpetro.power.BatteryBlock.FACING, Direction.NORTH).setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 12), 3);
            if (level.getBlockEntity(new BlockPos(-3, -60, 15)) instanceof dev.trey.tfmgpetro.power.BatteryBlockEntity be) be.testFill(0.7);
            p.link("BT-1", Kind.BATTERY, level.dimension(), new BlockPos(-3, -60, 15), "Trey");
            level.setBlock(new BlockPos(-2, -60, 14), dev.trey.tfmgpetro.power.Power.BREAKER.get().defaultBlockState().setValue(dev.trey.tfmgpetro.power.BreakerBlock.FACING, Direction.NORTH), 3);
            p.link("CB-1", Kind.BREAKER, level.dimension(), new BlockPos(-2, -60, 14), "Trey");
            dev.trey.tfmgpetro.motor.Motors.testPlace(dev.trey.tfmgpetro.motor.MotorKind.SMALL, level, new BlockPos(-2, -59, 14), Direction.EAST);
            level.setBlock(new BlockPos(9, -56, 14), dev.trey.tfmgpetro.power.Power.SIREN.get().defaultBlockState().setValue(dev.trey.tfmgpetro.power.SirenBlock.FACING, Direction.NORTH), 3);
            p.link("SN-1", Kind.SIREN, level.dimension(), new BlockPos(9, -56, 14), "Trey");
            for (String s : new String[]{"TK-1 PL-1", "PL-1 P-101", "P-101 TK-2", "M-101 P-101", "TP-1 TK-3"}) p.pipes.add(new Plant.Pipe(s.split(" ")[0], s.split(" ")[1]));
            p.name = "Refinery North";
        } else if (step == 1) {
            Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
            String text = """
                    # Keeps the base tank full without running it over
                    rule "Base tank full"
                      when TK-3 > 90 for 3s
                      alarm high "TK-3 at {TK-3.level}%"
                      set TP-1.amount 0
                    end

                    rule "Base tank low"
                      when TK-3 < 60 or hour > 20 and TK-3 < 80
                      set TP-1.amount 256
                      if P-101.on
                        ramp M-101.speed to 256 over 30s
                      else
                        log "P-101 is held"
                      end
                    end

                    interlock "TK-1 empty"
                      when TK-1 < 5
                      block M-101
                      alarm critical "TK-1 is empty"
                    end

                    hold FT-1.flow at 800 with M-101.speed from 64 to 256
                    """;
            String no = p.load(text, true, "Trey");
            java.util.Random r = new java.util.Random(4);
            int k = 0;
            for (Plant.Device d : p.devices.values()) { // half an hour to look at
                double v = d.kind.span * (0.3 + 0.05 * k++), last = v;
                for (int i = 0; i < Plant.SAMPLES; i++) d.past[i] = (float) (last = Math.clamp(last + (v - last) * 0.03 + r.nextGaussian() * d.kind.span * 0.012, 0, d.kind.span));
            }
            p.samples = Plant.SAMPLES;
            p.raise(0, "Filter on P-102 due", "test");
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps dcs program: {}; {}", no, p.devices.values().stream().map(d -> d.tag + " " + d.values).toList());
        } else if (step == 4) {
            Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
            p.raise(1, "TK-3 low level", "test");
            p.announce("Tanker leaves dock 2 in five minutes", "Trey");
            for (String t : new String[]{"LP-1", "LP-2", "BT-1", "CB-1", "SN-1", "P-101", "P-102"}) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps {} {}", t, p.devices.get(t).values);
        } else if (step == 5) {
            Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
            String no = p.load("""
                    sequence "Start up"
                      announce "Starting up, stand clear"
                      set PL-1 on
                      wait 1s
                      set M-101 on
                      ramp M-101.speed to 200 over 60s
                      log "Plant is running"
                    end

                    sequence "Shut down"
                      ramp M-101.speed to 0 over 20s
                      set M-101 off
                      wait until P-101.flow < 5
                      set PL-1 off
                    end

                    rule "Base tank full"
                      when TK-3 > 95
                      start "Shut down"
                    end

                    fill TK-1 through TP-1 up to 95
                    """, true, "Trey");
            if (no != null) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps program: {}", no);
            p.start("Start up", "Trey");
        } else if (step == 2) DcsNet.openMain(player, c);
        else if (step == 3) DcsNet.openLink(player, new BlockPos(11, -59, 0), "");
    }

    /** Screenshot test: a cracking plant of big units on the screen, with the program that wrote itself. */
    public static void unitScene(net.minecraft.server.level.ServerPlayer player, BlockPos c, String[] tags, BlockPos[] at) {
        ServerLevel level = player.serverLevel();
        level.setBlock(c, Dcs.COMPUTER.get().defaultBlockState().setValue(ComputerBlock.FACING, Direction.SOUTH), 3);
        Dcs.COMPUTER.get().setPlacedBy(level, c, level.getBlockState(c), player, net.minecraft.world.item.ItemStack.EMPTY);
        Plant p = Dcs.of(player.server).plants.lastEntry().getValue();
        for (Plant q : Dcs.of(player.server).plants.values()) if (q.computer != null && q.computer.pos().equals(c)) p = q;
        p.name = "Cracker";
        java.util.Map<String, Kind> all = new java.util.TreeMap<>();
        for (int i = 0; i < tags.length; i++) {
            Kind.At k = Kind.at(level, at[i]);
            if (k == null) continue;
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps link {} {}", tags[i], p.link(tags[i], k.kind(), level.dimension(), k.pos(), "Trey"));
            all.put(tags[i], k.kind());
            p.devices.get(tags[i]).x = 90 + 170 * (i % 5);
            p.devices.get(tags[i]).y = 200 + 420 * (i / 5);
        }
        for (int i = 0; i + 1 < Math.min(4, tags.length); i++) p.pipes.add(new Plant.Pipe(tags[i], tags[i + 1]));
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps program {}", p.load(Writer.write(all, ""), true, "Trey"));
        p.start("Start plant", "Trey");
        DcsNet.openMain(player, c);
    }

    /** The program that writes itself has to be right for any plant. */
    /** What code on a computer may do; the peripheral itself only hands it on. */
    static void code(BiConsumer<String, Boolean> check) {
        Plant p = plant();
        p.computer = net.minecraft.core.GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO);
        java.util.List<String> heard = new java.util.ArrayList<>();
        p.ears.add((n, w) -> heard.add(n));
        boolean made = p.share("PC-1", 2, "code") == null && p.share("M-1", 2, "code") != null && p.share("no tag", 2, "code") != null && p.share("PC-2", Double.NaN, "code") != null;
        String no = p.load("rule \"Code\"\n  when PC-1 > 4\n  set M-1 64\n  alarm high \"PC-1 is high\"\nend\n", true, "test");
        go(p, 2);
        boolean rests = v(p, "M-1", "speed") == 0;
        p.share("PC-1", 5, "code");
        go(p, 2);
        boolean acts = v(p, "M-1", "speed") == 64 && heard.contains("dcs_alarm") && heard.contains("dcs_set");
        Plant again = Plant.load(p.save());
        boolean kept = again.devices.get("PC-1") != null && again.devices.get("PC-1").kind == Kind.CODE && again.devices.get("PC-1").values.get("value") == 5;
        p.auto(p.devices.get("M-1"), false, "test");
        boolean manual = p.fromCode("M-1", "speed", 32, "code") != null && v(p, "M-1", "speed") == 64;
        p.auto(p.devices.get("M-1"), true, "test");
        p.shutdown("test", "test");
        go(p, 1);
        boolean stopped = p.fromCode("M-1", "on", 1, "code") != null && heard.contains("dcs_stop");
        check.accept("dcs: values shared by code start rules, are kept, and code gets past neither manual nor the emergency stop: " + made + rests + acts + kept + manual + stopped + (no == null ? "" : no), made && no == null && rests && acts && kept && manual && stopped);
        // the live link may do what the owner may: past manual, and take back the emergency stop
        boolean held = LiveLink.order(p, null, "on M-1") != null;
        p.devices.get("M-1").auto = false;
        boolean all = LiveLink.order(p, null, "reset") == null && p.tripped < 0 && LiveLink.order(p, null, "set m-1.speed 40") == null && v(p, "M-1", "speed") == 40
                && LiveLink.order(p, null, "auto M-1") == null && p.devices.get("M-1").auto && LiveLink.order(p, null, "bla") != null && LiveLink.order(p, null, "set QQ-1 4") != null;
        p.linked = true;
        check.accept("dcs: the live link steers like the owner, and is kept: " + held + all, held && all && Plant.load(p.save()).linked);
    }

    static void writer(BiConsumer<String, Boolean> check) {
        Plant p = new Plant(77, "writer");
        p.testing = true;
        int n = 0;
        java.util.Map<String, Kind> all = new java.util.TreeMap<>();
        for (String t : new String[]{"C-1", "C-2", "QT-1", "CF-1", "CT-1", "CH-1", "HX-1", "BIG-1"}) all.put(t, Kind.UNIT);
        for (Kind k : Kind.values()) if (k != Kind.UNIT) for (int i = 1; i < 3; i++) all.put(k.prefix + "-" + i, k);
        for (var e : all.entrySet()) {
            p.link(e.getKey(), e.getValue(), Level.OVERWORLD, new BlockPos(n++, 0, 5), "test");
            for (String r : e.getValue().reads) p.devices.get(e.getKey()).values.put(r, 0.0);
        }
        String text = Writer.write(all, "");
        String no = p.load(text, true, "test");
        put(p, "CF-1", "limit", 100);
        p.start("Start plant", "test");
        go(p, 5);
        boolean waits = v(p, "CT-1", "on") == 1 && v(p, "QT-1", "on") == 1 && v(p, "CF-1", "on") == 0;
        put(p, "QT-1", "cooling", 80);
        go(p, 5);
        boolean lit = v(p, "CF-1", "on") == 1 && v(p, "CF-1", "limit") == 40;
        put(p, "CF-1", "heat", 100);
        go(p, 90);
        boolean full = v(p, "CF-1", "limit") == 100;
        put(p, "QT-1", "full", 95);
        go(p, 15);
        boolean less = v(p, "CF-1", "limit") == 25;
        put(p, "QT-1", "full", 10);
        go(p, 40);
        boolean more = v(p, "CF-1", "limit") == 100;
        p.start("Stop plant", "test");
        go(p, 80);
        boolean off = v(p, "CF-1", "on") == 0 && v(p, "QT-1", "on") == 0 && v(p, "CT-1", "on") == 0;
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] dcs: writer {}, {} lines, waits {} lit {} full {} less {} more {} off {}", no, text.lines().count(), waits, lit, full, less, more, off);
        check.accept("dcs: the program that writes itself starts a cracking plant in order, looks after it and stops it", no == null && waits && lit && full && less && more && off);
        java.util.Map<String, Kind> one = new java.util.TreeMap<>();
        boolean fits = Writer.write(all, text).isEmpty() && Writer.write(one, "").isEmpty();
        for (var e : all.entrySet()) { // each device by itself
            one.clear();
            one.put(e.getKey(), e.getValue());
            fits &= p.load(Writer.write(one, ""), false, "") == null;
        }
        // the example in the manual
        String manual = "sequence \"Start cracking\"\n  set CT-1 on\n  set QT-1 on\n  wait until QT-1.cooling > 50\n  set CF-1.limit 40\n  set CF-1 on\n  wait until CF-1.heat > 95\n  ramp CF-1.limit to 100 over 60s\nend\n\nrule \"Quench is full\"\n  when QT-1.full > 90\n  set CF-1.limit 25\nend\n";
        check.accept("dcs: it fits any single device, adds nothing twice, and the manual's example is right", fits && p.load(manual, false, "") == null);
    }

    /** A real unit on a real plant, clicked on one of its unseen blocks. */
    public static void units(ServerLevel l, dev.trey.tfmgpetro.unit.UnitBlockEntity u, BlockPos piece, BiConsumer<String, Boolean> check) {
        Kind.At at = Kind.at(l, piece);
        Plant p = new Plant(4321, "units");
        p.computer = net.minecraft.core.GlobalPos.of(l.dimension(), BlockPos.ZERO);
        boolean found = at != null && at.kind() == Kind.UNIT && at.pos().equals(u.getBlockPos()) && p.freeTag(at.prefix()).equals("QT-1");
        String no = found ? p.link("QT-1", at.kind(), l.dimension(), at.pos(), "test") : "not found";
        if (no != null) { check.accept("dcs: links a quench tower: " + no, false); return; }
        p.load("rule \"Slow\"\n  when QT-1.feed > 10\n  set QT-1.limit to 25\nend\n", true, "test");
        go2(p, l, 2);
        boolean slow = u.limit() == 25 && p.devices.get("QT-1").values.get("limit") == 25;
        p.set("QT-1", "on", 0, "test", true);
        boolean stops = u.held();
        p.shutdown("test", "test");
        go2(p, l, 1);
        boolean refused = p.set("QT-1", "on", 1, "test", true) != null && u.held();
        p.reset("test");
        boolean again = p.set("QT-1", "on", 1, "test", true) == null && !u.held();
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] dcs: unit {}, {}", p.devices.get("QT-1").values, p.error);
        check.accept("dcs: a big unit is linked by any of its blocks, read, turned down by a rule, stopped and started: " + slow + stops + refused + again, slow && stops && refused && again);
        u.limit(100);
    }

    private static void go2(Plant p, ServerLevel l, int n) { for (int i = 0; i < n; i++) p.second(l.getServer()); }

    private DcsSelfTest() {}

    private static void clicked(BiConsumer<String, Boolean> check) {
        // a rule put together by clicking has to be one the program understands, whatever was clicked
        StringBuilder odd = new StringBuilder();
        int rules = 0;
        for (Kind x : Kind.values()) for (Kind y : Kind.values()) {
            java.util.Map<String, Kind> two = new java.util.TreeMap<>(java.util.Map.of("A-1", x, "B-1", y));
            for (int way = 0; way < Math.max(1, Quick.ways(y).size()); way++) for (boolean above : new boolean[]{true, false}) {
                Quick q = new Quick("A-1", x, x.span / 2);
                if (!above) { q.above = false; String v = q.value; q.value = q.until; q.until = v; }
                if (!Quick.ways(y).isEmpty()) q.then = "B-1";
                q.way = way;
                q.alarm = q.then.isEmpty() || way == 1;
                q.amount = "5";
                q.secs = "3";
                String no = q.wrong(two);
                if (!no.isEmpty()) { odd.append(x).append(y).append(": ").append(no).append("  "); continue; }
                String first = q.text(two, ""), both = first + "\n" + q.text(two, first);
                try { Script.parse(both).check((tag, prop, write) -> Kind.wrong(tag, two.get(tag), prop, write)); rules++; } catch (Script.Wrong e) { odd.append(x).append(' ').append(y).append(' ').append(q.way(two)).append(" line ").append(e.line).append(": ").append(e.getMessage()).append("  "); }
            }
        }
        check.accept("dcs: " + rules + " rules clicked together are all good programs " + (odd.length() > 600 ? odd.substring(0, 600) : odd), odd.isEmpty() && rules > 1000);
    }
}
