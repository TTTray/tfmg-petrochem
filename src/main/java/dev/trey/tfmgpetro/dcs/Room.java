package dev.trey.tfmgpetro.dcs;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

/** What code from outside may see and do in a control room, in plain maps and lists. Server thread only. */
public final class Room {
    private final Plant p;
    private final Dcs all;

    private Room(Plant p, Dcs all) {
        this.p = p;
        this.all = all;
    }

    @Nullable
    public static Room of(ScreenBlockEntity s) {
        Plant p = s.plant();
        return p == null ? null : new Room(p, Dcs.of(s.getLevel().getServer()));
    }

    private static String up(String tag) { return tag.toUpperCase(Locale.ROOT); }

    public int code() { return p.code; }
    public String name() { return p.name; }
    public boolean stopped() { return p.tripped >= 0; }
    public String reason() { return p.why; }
    public void hear(BiConsumer<String, Object[]> ear, boolean on) { if (on) p.ears.add(ear); else p.ears.remove(ear); }

    public Map<String, Object> devices() {
        Map<String, Object> out = new HashMap<>();
        for (Plant.Device d : p.devices.values()) out.put(d.tag, device(d));
        return out;
    }

    @Nullable public Map<String, Object> device(String tag) { return p.devices.get(up(tag)) instanceof Plant.Device d ? device(d) : null; }

    private Map<String, Object> device(Plant.Device d) {
        Map<String, Object> m = new HashMap<>(), v = new HashMap<>();
        for (String r : d.kind.reads) if (d.values.get(r) instanceof Double x && x == x) v.put(r, x);
        m.put("kind", d.kind.name().toLowerCase(Locale.ROOT));
        m.put("unit", d.kind.unit);
        m.put("values", v);
        m.put("main", d.kind.reads.isEmpty() ? "" : d.kind.reads.getFirst());
        m.put("sets", List.copyOf(d.kind.sets));
        m.put("signal", !p.old(d));
        m.put("manual", !d.auto);
        if (!d.what.isEmpty()) m.put("contents", d.what);
        if (!d.blocked.isEmpty()) m.put("blocked", d.blocked);
        return m;
    }

    /** NaN if it is not known; an exception if there is no such thing. */
    public double read(String tag, String prop) {
        String no = p.wrong(up(tag), prop, false);
        if (no != null) throw new IllegalArgumentException(no);
        return p.tag(up(tag), prop);
    }

    @Nullable public String write(String tag, String prop, double v, String who) { return dirty(p.fromCode(up(tag), prop, v, who)); }
    @Nullable public String share(String tag, double v, String who) { return dirty(p.share(up(tag), v, who)); }

    /** Oldest first, one reading every five seconds, at most half an hour. */
    @Nullable
    public List<Double> history(String tag) {
        Plant.Device d = p.devices.get(up(tag));
        if (d == null) return null;
        List<Double> out = new ArrayList<>();
        for (int i = Math.max(0, p.samples - Plant.SAMPLES); i < p.samples; i++) if (d.past[i % Plant.SAMPLES] == d.past[i % Plant.SAMPLES]) out.add((double) d.past[i % Plant.SAMPLES]);
        return out;
    }

    public List<Object> alarms() {
        List<Object> out = new ArrayList<>();
        for (Plant.Alarm a : p.alarms.reversed()) if (a.active || !a.seen) out.add(Map.of("text", a.text, "by", a.by, "priority", a.priority + 1, "active", a.active, "acknowledged", a.seen, "since", a.since));
        return out;
    }

    public void acknowledge(String who) { p.acknowledge(who); all.setDirty(); }
    public void raise(int priority, String text) { p.raise(Math.clamp(priority, 1, 3) - 1, cut(text), "code"); all.setDirty(); }
    public void clear(String text) { p.clear(cut(text), "code"); all.setDirty(); }
    public void stop(String reason, String who) { p.shutdown(cut(reason), who); all.setDirty(); }
    public void announce(String text, String who) { p.announce(cut(text), who); }
    public void log(String text, String who) { p.log(who + ": " + cut(text)); all.setDirty(); }
    private static String cut(String s) { return s.length() > 120 ? s.substring(0, 120) : s; }

    public List<String> log() { return List.copyOf(p.log); }

    public List<Object> sequences() {
        List<Object> out = new ArrayList<>();
        for (var x : p.sequences()) if (x instanceof net.minecraft.nbt.CompoundTag t) {
            Map<String, Object> m = new HashMap<>();
            for (String k : t.getAllKeys()) m.put(k.toLowerCase(Locale.ROOT), t.get(k) instanceof net.minecraft.nbt.NumericTag n ? n.getAsDouble() : t.getString(k));
            out.add(m);
        }
        return out;
    }

    @Nullable public String start(String sequence, String who) { return dirty(p.start(sequence, who)); }
    public void cancel(String sequence, String who) { p.cancel(sequence, who); all.setDirty(); }

    public String program() { return p.text; }
    public boolean runs() { return p.enabled && p.computer != null; }
    public String error() { return p.error; }

    /** Changes nothing if there is a mistake in it. */
    @Nullable
    public String program(String text, boolean run, String who) {
        try {
            Script.parse(text).check(p);
        } catch (Script.Wrong e) {
            return "line " + e.line + ": " + e.getMessage();
        }
        return dirty(p.load(text, run, who));
    }

    public List<String> dryRun(String text) { return p.dryRun(text); }

    private <T> T dirty(T t) {
        all.setDirty();
        return t;
    }
}
