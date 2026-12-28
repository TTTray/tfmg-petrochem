package dev.trey.tfmgpetro.dcs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A rule put together by clicking: when something goes above or below a value, do that, and undo it when it has come back. */
public final class Quick {
    public String when = "", prop = "", then = "";
    public boolean above = true, back = true, alarm;
    public String value = "90", secs = "0", until = "75", amount = "";
    /** Which of {@link #ways} of the other device. */
    public int way;

    /** @param d what was clicked */
    public Quick(String tag, Kind k, double now) {
        when = tag;
        prop = k.reads.getFirst();
        if (k.unit.equals("%")) return;
        long half = Math.max(1, Math.round(Math.max(now, k.span / 100) * 1.1));
        value = String.valueOf(half);
        until = String.valueOf(Math.min(half - 1, Math.round(half * 0.8)));
    }

    /** Everything one can tell a device: on, off, or a number for one of its settings. */
    public static List<String> ways(Kind k) {
        List<String> l = new ArrayList<>();
        if (k.sets.contains("on")) { l.add("on"); l.add("off"); }
        for (String s : k.sets) if (!s.startsWith("on")) l.add(s);
        return l;
    }
    public String way(Map<String, Kind> all) {
        Kind k = all.get(then);
        List<String> l = k == null ? List.of() : ways(k);
        return l.isEmpty() ? "" : l.get(Math.floorMod(way, l.size()));
    }
    /** Whether that needs a number. */
    public boolean number(Map<String, Kind> all) { String w = way(all); return !w.isEmpty() && !w.equals("on") && !w.equals("off"); }

    /** What is wrong with it, empty if nothing. */
    public String wrong(Map<String, Kind> all) {
        if (!all.containsKey(when)) return "Pick what to watch";
        if (!all.containsKey(then) && !alarm) return "Pick what to switch, or tick the alarm";
        if (!value.matches("-?[0-9]+")) return "What value?";
        if (all.containsKey(then) && number(all) && !amount.matches("-?[0-9]+")) return "How much for " + way(all) + "?";
        if (back && !until.matches("-?[0-9]+")) return "Until what value?";
        if (back && (above ? Long.parseLong(until) >= Long.parseLong(value) : Long.parseLong(until) <= Long.parseLong(value))) return above ? "It has to come back below a smaller value" : "It has to come back above a larger value";
        return "";
    }

    /** @param program what is written already, so that no name comes twice */
    public String text(Map<String, Kind> all, String program) {
        String what = when + (all.get(when).reads.getFirst().equals(prop) ? "" : " " + prop), w = way(all), name = what + (above ? " above " : " below ") + value;
        for (int i = 2; program.contains("\"" + name + "\""); i++) name = what + (above ? " above " : " below ") + value + " (" + i + ")";
        StringBuilder s = new StringBuilder("rule \"" + name + "\"\n  when " + when + "." + prop + (above ? " > " : " < ") + value + (secs.matches("[1-9][0-9]*") ? " for " + secs + "s" : "") + "\n");
        boolean acts = all.containsKey(then);
        if (acts) s.append("  set ").append(then).append(number(all) ? "." + w + " " + amount : " " + w).append('\n');
        if (alarm) s.append("  alarm high \"").append(what).append(above ? " is above " : " is below ").append(value).append("\"\n");
        s.append("end\n");
        if (!back || !acts || number(all) && !all.get(then).sets.contains("on")) return s.toString();
        String rest = number(all) ? "off" : w.equals("on") ? "off" : "on";
        return s + "\nrule \"" + name + ", over\"\n  when " + when + "." + prop + (above ? " < " : " > ") + until + "\n  set " + then + " " + rest + "\nend\n";
    }
}
