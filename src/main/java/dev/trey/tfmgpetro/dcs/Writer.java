package dev.trey.tfmgpetro.dcs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Writes a program for whatever is linked: start up, shut down, and rules that look after it. A beginning to change, or good enough as it is. */
public final class Writer {
    private final StringBuilder out = new StringBuilder();
    private final String had;

    private Writer(String had) { this.had = had; }

    /** @param program what is written already; nothing with the same name is written twice  @return the new part, empty if there is nothing to add */
    public static String write(Map<String, Kind> devices, String program) {
        Writer w = new Writer(program);
        w.all(devices);
        return w.out.toString().strip();
    }

    private static List<String> of(Map<String, Kind> all, Kind k, String... prefix) {
        List<String> l = new ArrayList<>();
        all.forEach((tag, kind) -> {
            if (kind != k) return;
            if (prefix.length == 0) l.add(tag);
            // C-1 is a column, CF-1 a furnace: the letters before the number have to be the whole of it.
            for (String p : prefix) if (tag.replaceAll("[-_0-9].*", "").equals(p)) l.add(tag);
        });
        return l;
    }

    private void part(String kind, String name, List<String> lines) {
        String head = kind + " \"" + name + "\"";
        if (lines.isEmpty() || had.contains("\"" + name + "\"")) return;
        out.append(head).append('\n');
        for (String s : lines) out.append("  ").append(s).append('\n');
        out.append("end\n\n");
    }

    private static List<String> each(List<String> tags, Function<String, String> f) { return tags.stream().map(f).toList(); }

    private void all(Map<String, Kind> d) {
        List<String> furnace = of(d, Kind.UNIT, "CF"), quench = of(d, Kind.UNIT, "QT"), column = of(d, Kind.UNIT, "C"), tower = of(d, Kind.UNIT, "CT"), chiller = of(d, Kind.UNIT, "CH"), exchanger = of(d, Kind.UNIT, "HX");
        List<String> units = new ArrayList<>(d.entrySet().stream().filter(e -> e.getValue() == Kind.UNIT).map(Map.Entry::getKey).toList()), line = of(d, Kind.LINE), pump = of(d, Kind.PUMP), motor = of(d, Kind.MOTOR);
        List<String> rest = new ArrayList<>(units);
        for (List<String> l : List.of(furnace, quench, column, tower, chiller, exchanger)) rest.removeAll(l);

        // Water first, then what needs it, the fire last.
        List<String> up = new ArrayList<>();
        if (!line.isEmpty() || !pump.isEmpty() || !motor.isEmpty() || !units.isEmpty()) {
            up.add("announce \"Starting up, stand clear\"");
            up.addAll(each(line, t -> "set " + t + " on"));
            up.addAll(each(motor, t -> "set " + t + " on"));
            up.addAll(each(pump, t -> "set " + t + " on"));
            for (List<String> l : List.of(tower, chiller, exchanger, quench, column, rest)) up.addAll(each(l, t -> "set " + t + " on"));
            up.addAll(each(quench, t -> "wait until " + t + ".cooling > 30"));
            for (String t : furnace) { up.add("set " + t + ".limit 40"); up.add("set " + t + " on"); }
            up.addAll(each(furnace, t -> "wait until " + t + ".heat > 95"));
            up.addAll(each(furnace, t -> "ramp " + t + ".limit to 100 over 60s"));
            up.add("log \"Plant is running\"");
        }
        part("sequence", "Start plant", up);

        List<String> down = new ArrayList<>();
        if (!up.isEmpty()) {
            down.add("announce \"Shutting down\"");
            down.addAll(each(furnace, t -> "ramp " + t + ".limit to 0 over 20s"));
            down.addAll(each(furnace, t -> "set " + t + " off"));
            if (!furnace.isEmpty() && !quench.isEmpty()) down.add("wait 30s");
            for (List<String> l : List.of(exchanger, quench, column, rest)) down.addAll(each(l, t -> "set " + t + " off"));
            down.addAll(each(pump, t -> "set " + t + " off"));
            down.addAll(each(motor, t -> "set " + t + " off"));
            for (List<String> l : List.of(chiller, tower)) down.addAll(each(l, t -> "set " + t + " off"));
            down.addAll(each(line, t -> "set " + t + " off"));
            down.add("log \"Plant is down\"");
        }
        part("sequence", "Stop plant", down);

        // Nowhere to go with the gas: less fire instead of a full stop.
        for (String t : quench) {
            List<String> l = new ArrayList<>(List.of("when " + t + ".full > 90 for 10s", "alarm high \"" + t + " cannot get rid of its gas\""));
            l.addAll(each(furnace, f -> "set " + f + ".limit 25"));
            part("rule", t + " backs up", l);
            if (!furnace.isEmpty()) part("rule", t + " is free again", new ArrayList<>(java.util.stream.Stream.concat(java.util.stream.Stream.of("when " + t + ".full < 50 for 30s"), furnace.stream().map(f -> "if " + f + ".limit > 0\n    set " + f + ".limit 100\n  end")).toList()));
        }
        for (String t : quench) part("rule", t + " runs dry", List.of("when " + t + ".cooling < 10 and " + t + ".flow > 0 for 5s", "alarm critical \"" + t + " is running out of water\""));
        for (String t : column) part("rule", t + " backs up", List.of("when " + t + ".full > 95 for 30s", "alarm low \"" + t + " has a full outlet\""));
        for (String t : of(d, Kind.TANK)) {
            part("rule", t + " high", List.of("when " + t + " > 95", "alarm high \"" + t + " at {" + t + ".level}%\""));
            part("rule", t + " low", List.of("when " + t + " < 5", "alarm low \"" + t + " is nearly empty\""));
        }
        for (String t : pump) part("rule", t + " dry", List.of("when " + t + ".dry for 10s", "alarm high \"" + t + " pumps nothing\""));
        for (String t : of(d, Kind.BATTERY)) part("rule", t + " low", List.of("when " + t + " < 15", "alarm high \"" + t + " at {" + t + ".charge}%\""));
        for (String t : of(d, Kind.CABINET)) part("rule", t + " tripped", List.of("when " + t + ".trip > 0", "alarm high \"" + t + " has tripped, more than {" + t + ".limit} A\""));
        for (String t : of(d, Kind.GENERATOR)) part("rule", t + " overloaded", List.of("when " + t + ".load > 95 for 10s", "alarm high \"" + t + " gives all it can: {" + t + ".power} W\""));
        for (String t : of(d, Kind.FEEDER)) part("rule", t + " tripped", List.of("when " + t + ".trip > 0", "alarm high \"" + t + " has tripped, more than {" + t + ".limit} A\""));
        for (String t : of(d, Kind.DOCK)) part("rule", t + " orders", List.of("when " + t + ".orders > 0 and hour > 6 and hour < 7", "log \"" + t + ": {" + t + ".orders} orders, {" + t + ".left} buckets\""));
    }
}
