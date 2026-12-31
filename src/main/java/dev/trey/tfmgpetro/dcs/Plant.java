package dev.trey.tfmgpetro.dcs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One control system: its devices, its program, its alarms and its log. Runs once a second, whether or not anybody or any chunk is there. */
public final class Plant implements Expr.Env, Script.Tags {
    /** Seconds without news after which a value counts as old. */
    static final int OLD = 10;
    static final int MOST_LOG = 300, MOST_ALARMS = 100, SAMPLES = 360, SAMPLE_EVERY = 5, STEPS = 2000;
    static final Pattern TAG = Pattern.compile("[A-Z][A-Z0-9_]{0,7}(-[A-Z0-9_]{1,7})?");
    private static final Set<String> WORDS = Set.of("ON", "OFF", "YES", "NO", "TRUE", "FALSE", "AND", "OR", "NOT", "HOUR", "MIN", "MAX", "ABS", "ROUND", "SIGNAL", "AGE", "TAG");
    private static final Pattern IN_TEXT = Pattern.compile("\\{([^{}]+)}");

    static final class Device {
        final String tag;
        final Kind kind;
        final ResourceKey<Level> level;
        final BlockPos pos;
        final Map<String, Double> values = new HashMap<>();
        /** Told to it while nobody could hear. */
        final Map<String, Double> waiting = new LinkedHashMap<>();
        long seen;
        boolean gone, auto = true;
        /** Place on the plant page, -1 = not put anywhere yet. */
        int x = -1, y = -1;
        String blocked = "";
        /** The part of the plant it belongs to, for the plant page; empty for none. */
        String area = "";
        /** What is in a tank, empty if nothing. */
        String what = "";
        final float[] past = new float[SAMPLES];

        Device(String tag, Kind kind, ResourceKey<Level> level, BlockPos pos) {
            this.tag = tag;
            this.kind = kind;
            this.level = level;
            this.pos = pos;
            Arrays.fill(past, Float.NaN);
        }
    }

    static final class Alarm {
        final String text, by;
        /** 0 low, 1 high, 2 critical */
        final int priority;
        final long since;
        boolean active = true, seen;
        long over;

        Alarm(int priority, String text, String by, long since) {
            this.priority = priority;
            this.text = text;
            this.by = by;
            this.since = since;
        }
    }

    /** A line drawn on the plant page between two devices. */
    record Pipe(String from, String to) {}

    /** Where a running rule is. */
    private static final class Frame {
        final List<Script.Node> list;
        int at, again;
        Frame(List<Script.Node> list, int again) {
            this.list = list;
            this.again = again;
        }
    }

    private static final class Run {
        final Script.Node node;
        final String name;
        /** NaN = not known yet */
        double last = 0;
        long trueSince = -1, next, waitTo = -1;
        final List<Frame> stack = new ArrayList<>();
        double rampFrom = Double.NaN;
        long rampStart;
        // for hold
        double error = Double.NaN, out = Double.NaN;
        final Set<String> raised = new HashSet<>();
        /** Which tank fill and empty are busy with, -1 none. */
        int tank = -1;
        Run(Script.Node node) {
            this.node = node;
            name = node.kind == Script.Kind.HOLD ? "hold " + node.target : node.kind == Script.Kind.FILL || node.kind == Script.Kind.EMPTY ? node.kind.name().toLowerCase(Locale.ROOT) + " " + node.args[0] : node.words(0);
        }
    }

    public final int code;
    String name;
    boolean needsName;
    @Nullable UUID owner;
    String ownerName = "";
    final Set<String> members = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    /** Where the computer stands; the program rests without one. */
    @Nullable net.minecraft.core.GlobalPos computer;
    final Map<String, Device> devices = new TreeMap<>();
    final List<Alarm> alarms = new ArrayList<>();
    final ArrayDeque<String> log = new ArrayDeque<>();
    final Set<Pipe> pipes = new java.util.LinkedHashSet<>();
    final Map<String, Double> memory = new HashMap<>();
    /** What is written, what runs, and what is wrong with it. */
    String text = "", error = "";
    boolean enabled;
    int revision, samples;
    long clock;
    /** Seconds since the emergency stop, -1 if there was none. */
    int tripped = -1;
    String why = "";
    final Saver saver = new Saver();
    final Farm farm = new Farm();
    /** Whether files outside the game may look and steer, see LiveLink. */
    boolean linked;
    @Nullable private LiveLink link;
    private final List<Run> runs = new ArrayList<>();
    final Set<String> automatic = new HashSet<>();
    @Nullable private MinecraftServer server;
    private double hour = 12;
    private int steps;
    /** A try without touching anything: what would be told to whom. */
    @Nullable private List<String> dry;
    /** For the self-test: devices without blocks. */
    boolean testing;

    Plant(int code, String name) {
        this.code = code;
        this.name = name;
    }

    @Nullable MinecraftServer server() { return server; }

    // ---- code on computers of other mods, see code/ControlRoom

    /** Told of what happens here: the name of the event and what belongs to it. */
    public final Set<java.util.function.BiConsumer<String, Object[]>> ears = new java.util.LinkedHashSet<>();
    private final Map<String, Long> lastLogged = new HashMap<>();
    static final int MOST_SHARED = 64;

    private void event(String name, Object... with) { if (dry == null) for (var e : List.copyOf(ears)) e.accept(name, with); }

    /** Like the program does it: not on a device on manual, not past an interlock, not after an emergency stop. Logged once a minute for each setting, a loop would fill the log. */
    @Nullable
    public String fromCode(String tag, String prop, double v, String who) {
        Device d = devices.get(tag);
        long now = System.currentTimeMillis();
        String key = tag + "." + prop;
        boolean say = now - lastLogged.getOrDefault(key, 0L) > 60_000;
        if (d != null && d.kind == Kind.CODE) say = false;
        String no = set(tag, prop, v, say ? who : "", false);
        if (say && no == null) lastLogged.put(key, now);
        return no;
    }

    /** Makes the value if there is none of that name yet. */
    @Nullable
    public String share(String tag, double v, String who) {
        if (v != v || Double.isInfinite(v)) return "that is not a number";
        Device d = devices.get(tag);
        if (d == null) {
            if (!TAG.matcher(tag).matches() || WORDS.contains(tag)) return "a tag looks like PC-1 or PC-BOILER";
            if (computer == null) return "the plant has no computer";
            if (devices.values().stream().filter(x -> x.kind == Kind.CODE).count() >= MOST_SHARED) return "no more than " + MOST_SHARED + " shared values";
            d = new Device(tag, Kind.CODE, computer.dimension(), computer.pos());
            d.values.put("value", v);
            d.seen = clock;
            devices.put(tag, d);
            log(tag + " shared by " + who);
            again();
            return null;
        }
        if (d.kind != Kind.CODE) return tag + " is a device, not a shared value";
        d.values.put("value", v);
        return null;
    }

    // ---- every second

    void second(@Nullable MinecraftServer s) {
        server = s;
        clock++;
        if (s != null) hour = (s.overworld().getDayTime() / 1000.0 + 6) % 24;
        for (Device d : devices.values()) read(d);
        if (clock % SAMPLE_EVERY == 0) {
            for (Device d : devices.values()) d.past[samples % SAMPLES] = (float) (old(d) ? Double.NaN : d.values.getOrDefault(d.kind.reads.getFirst(), Double.NaN));
            samples++;
        }
        for (Device d : devices.values()) {
            String about = d.tag + ": NO SIGNAL";
            boolean lost = d.gone || old(d) && automatic.contains(d.tag);
            if (lost) raise(1, about, "system"); else clear(about, "system");
            if (d.kind == Kind.UNIT && !old(d)) if (d.values.getOrDefault("trip", 0.0) != 0) raise(2, d.tag + ": TRIPPED", "system"); else clear(d.tag + ": TRIPPED", "system");
            if (d.kind == Kind.UNIT && !old(d)) if (d.values.getOrDefault("misfit", 0.0) != 0) raise(2, d.tag + ": OUTPUTS DO NOT FIT", "system"); else clear(d.tag + ": OUTPUTS DO NOT FIT", "system");
            if (d.kind == Kind.MOTOR && !old(d)) for (int i = 1; i <= 3; i++) {
                String why = d.tag + List.of(": TRIPPED, TOO MANY VOLTS", ": TRIPPED, OVERLOAD", ": TOO FEW VOLTS").get(i - 1);
                if (d.values.getOrDefault("trip", 0.0) == i) raise(i == 3 ? 1 : 2, why, "system"); else clear(why, "system");
            }
            if (d.kind != Kind.LIGHT || old(d)) continue;
            double c = d.values.getOrDefault("charge", 100.0);
            if (c < 25 && d.values.getOrDefault("on", 0.0) != 0) raise(1, d.tag + ": LOW RESERVE", "system"); else if (c > 30) clear(d.tag + ": LOW RESERVE", "system");
        }
        steps = 0;
        for (Device d : devices.values()) d.blocked = "";
        if (tripped >= 0) trip();
        if (enabled && (computer != null || testing)) for (Run r : runs) {
            try {
                switch (r.node.kind) {
                    case HOLD -> hold(r);
                    case FILL, EMPTY -> farm(r);
                    case SEQUENCE -> sequence(r);
                    default -> rule(r);
                }
            } catch (RuntimeException e) {
                enabled = false;
                error = "stopped at '" + r.name + "': " + e.getMessage();
                log("PROGRAM " + error);
                break;
            }
        }
        if (computer != null || testing) {
            farm.second(this);
            saver.second(this);
        }
        for (Device d : devices.values()) if (!d.blocked.isEmpty() && d.kind.sets.contains("on") && d.values.getOrDefault("on", 0.0) != 0) tell(d, "on", 0);
        horns();
        if (!linked) link = null;
        else if (s != null) {
            if (link == null) link = new LiveLink(s, code);
            link.second(this, s);
        }
    }

    /** Sirens sound for alarms that are on and that nobody has acknowledged. */
    private void horns() {
        if (server == null) return;
        int worst = 0;
        for (Alarm a : alarms) if (a.active && !a.seen) worst = Math.max(worst, a.priority + 1);
        for (Device d : devices.values()) if (d.kind == Kind.SIREN && !d.gone && server.getLevel(d.level) instanceof ServerLevel l && l.isLoaded(d.pos)) {
            double from = d.values.getOrDefault("level", 0.0);
            dev.trey.tfmgpetro.power.SirenBlock.tone(l, d.pos, from > 0 && worst >= from ? worst : 0);
        }
    }

    /** From every siren of the plant, once for each player. */
    void announce(String text, String who) {
        if (dry != null) { dry.add("announce: " + text); return; }
        log("ANNOUNCED " + text + (who.isEmpty() ? "" : ", by " + who));
        Set<UUID> told = new HashSet<>();
        if (server != null) for (Device d : devices.values()) if (d.kind == Kind.SIREN && !d.gone && server.getLevel(d.level) instanceof ServerLevel l && l.isLoaded(d.pos)) dev.trey.tfmgpetro.power.SirenBlock.say(l, d.pos, told, name, text);
    }

    boolean old(Device d) { return d.gone || d.seen == 0 || clock - d.seen > OLD; }

    private void read(Device d) {
        if (testing) { d.seen = clock; return; }
        ServerLevel level = server == null ? null : server.getLevel(d.level);
        if (level == null || !d.kind.live() && !level.isLoaded(d.pos)) return;
        boolean there = d.kind.read(level, d.pos, d.values);
        if (d.gone == there) log(d.tag + (there ? " is back" : " is gone"));
        d.gone = !there;
        if (!there) return;
        if (d.kind == Kind.TANK) d.what = Kind.what(level, d.pos);
        d.seen = clock;
        if (d.waiting.isEmpty()) return;
        d.waiting.forEach((p, v) -> d.kind.write(level, d.pos, p, v));
        d.waiting.clear();
        d.kind.read(level, d.pos, d.values);
    }

    /** Straight to the device, or kept until it can be reached. */
    private void tell(Device d, String prop, double v) {
        if (dry != null) { dry.add(d.tag + "." + prop + " = " + show(v)); return; }
        d.values.put(prop, v);
        event("dcs_set", d.tag, prop, v);
        if (testing) return;
        ServerLevel level = server == null ? null : server.getLevel(d.level);
        if (level != null && (d.kind.live() || level.isLoaded(d.pos))) {
            d.kind.write(level, d.pos, prop, v);
            d.kind.read(level, d.pos, d.values);
        } else d.waiting.put(prop, v);
    }

    /** @return what stopped it, null if nothing did */
    @Nullable
    String set(String tag, String prop, double v, String who, boolean byHand) {
        Device d = devices.get(tag);
        if (d == null) return "there is no " + tag;
        if (v != v) return "the value is not known";
        prop = d.kind.prop(prop, true);
        if (prop.isEmpty()) return tag + " cannot be set";
        if (!byHand && !d.auto) return tag + " is on manual";
        boolean starts = prop.equals("on") ? v != 0 : v != 0 && !d.kind.sets.contains("on");
        if (starts && tripped >= 0 && List.of(Kind.MOTOR, Kind.PUMP, Kind.TAP, Kind.LINE, Kind.ARM, Kind.VALVE, Kind.UNIT, Kind.METER).contains(d.kind)) return "emergency stop: " + why;
        if (prop.equals("on") && v != 0 && !d.blocked.isEmpty()) return d.blocked;
        if (prop.equals("on")) v = v == 0 ? 0 : 1;
        if (byHand && automatic.contains(tag) && d.auto && dry == null) {
            d.auto = false;
            log(tag + " to MANUAL by " + who);
        }
        double before = d.waiting.getOrDefault(prop, d.values.getOrDefault(prop, Double.NaN));
        if (Math.abs(before - v) < 0.5 && dry == null) return null;
        tell(d, prop, v);
        if (dry == null && !who.isEmpty()) log(tag + "." + prop + " " + show(before) + " -> " + (prop.equals("on") ? v == 0 ? "off" : "on" : show(v)) + " by " + who + (d.waiting.isEmpty() ? "" : " (waits, not loaded)"));
        return null;
    }

    void auto(Device d, boolean on, String who) {
        if (d.auto == on) return;
        d.auto = on;
        log(d.tag + " to " + (on ? "AUTO" : "MANUAL") + " by " + who);
    }

    // ---- emergency stop

    void shutdown(String reason, String who) {
        if (dry != null) { dry.add("EMERGENCY STOP: " + reason); return; }
        if (tripped >= 0) return;
        tripped = 0;
        why = reason;
        log("EMERGENCY STOP by " + who + ": " + reason);
        event("dcs_stop", reason, who);
        raise(2, "EMERGENCY STOP: " + reason, "stop");
        for (Run r : runs) if (r.node.kind == Script.Kind.SEQUENCE && !r.stack.isEmpty()) cancel(r, "the emergency stop");
        trip();
    }

    void reset(String who) {
        if (tripped < 0) return;
        tripped = -1;
        clear("EMERGENCY STOP: " + why, "stop");
        event("dcs_reset", who);
        log("Emergency stop reset by " + who + ". Nothing starts by itself");
    }

    /** First what turns, then what is open, then the leftovers to the flare. */
    private void trip() {
        int stage = tripped++;
        if (stage > 2) stage = 2; // keeps whatever comes back later stopped
        for (Device d : devices.values()) {
            boolean off = d.kind == Kind.MOTOR || d.kind == Kind.PUMP || stage >= 1 && (d.kind == Kind.TAP || d.kind == Kind.LINE || d.kind == Kind.ARM || d.kind == Kind.VALVE || d.kind == Kind.UNIT || d.kind == Kind.METER);
            if (off && d.waiting.getOrDefault("on", d.values.getOrDefault("on", 0.0)) != 0) {
                tell(d, "on", 0);
                log(d.tag + " stopped by the emergency stop");
            } else if (tripped == 3 && d.kind == Kind.FLARE) {
                tell(d, "start", 5);
                log(d.tag + " burns off what is left");
            }
        }
    }

    // ---- the program

    /** Null if it is fine; otherwise the line and what is wrong. */
    @Nullable
    String load(String text, boolean run, String who) {
        this.text = text;
        revision++;
        for (Run r : runs) if (r.node.kind == Script.Kind.SEQUENCE && !r.stack.isEmpty()) cancel(r, "a change of the program or the devices");
        runs.clear();
        automatic.clear();
        for (Farm.Route r : farm.routes) automatic.add(r.way);
        for (Alarm a : alarms) if (a.active && (a.by.startsWith("rule ") || a.by.startsWith("sequence "))) over(a);
        error = "";
        try {
            Script s = Script.parse(text);
            s.check(this);
            for (Script.Node n : s.top) {
                if (n.kind == Script.Kind.NOTE) continue;
                runs.add(new Run(n));
                targets(n);
            }
        } catch (Script.Wrong e) {
            error = "line " + e.line + ": " + e.getMessage();
        }
        boolean was = enabled;
        enabled = run && error.isEmpty();
        if (!who.isEmpty()) log("Program " + (enabled ? "loaded and running" : was ? "changed and stopped" : "saved, not running") + ", by " + who);
        return error.isEmpty() ? null : error;
    }

    private void targets(Script.Node n) {
        if (n.kind == Script.Kind.SEQUENCE) return; // somebody starts it on purpose, so a hand on a device does not fight with it
        automatic.addAll(n.ways);
        if (n.target != null && !n.target.startsWith("$")) automatic.add(n.target);
        n.body.forEach(this::targets);
        if (n.other != null) n.other.forEach(this::targets);
    }

    /** Runs every rule once as if it had just come true, without doing anything. */
    List<String> dryRun(String text) {
        List<String> out = new ArrayList<>();
        try {
            Script s = Script.parse(text);
            s.check(this);
            dry = out;
            steps = 0;
            for (Script.Node n : s.top) {
                if (n.kind == Script.Kind.NOTE) continue;
                if (n.kind == Script.Kind.HOLD) { out.add("hold " + n.args[0] + ": now " + show(n.a.get(this)) + ", wanted " + show(n.b.get(this))); continue; }
                if (n.kind == Script.Kind.SEQUENCE) { out.add(n.text()); dryList(n.body, out); continue; }
                if (n.kind == Script.Kind.FILL || n.kind == Script.Kind.EMPTY) {
                    int i = pick(n, -1);
                    out.add(n.text() + ": " + (i < 0 ? "all done now" : "now " + n.tanks.get(i) + " through " + n.ways.get(i)));
                    continue;
                }
                Script.Node t = Script.trigger(n);
                double now = t.kind == Script.Kind.EVERY ? 1 : t.a.get(this);
                out.add(n.text() + ": " + (t.kind == Script.Kind.EVERY ? "every " + show(t.a.get(this)) + " s" : now != now ? "not known now" : now != 0 ? "true now" : "false now"));
                dryList(n.body, out);
                if (out.size() > 200) break;
            }
        } catch (Script.Wrong e) {
            out.add("line " + e.line + ": " + e.getMessage());
        } catch (RuntimeException e) {
            out.add("does not run: " + e.getMessage());
        } finally {
            dry = null;
        }
        return out;
    }

    private void dryList(List<Script.Node> list, List<String> out) {
        for (Script.Node n : list) {
            if (out.size() > 200 || ++steps > STEPS) return;
            int from = out.size();
            switch (n.kind) {
                case SET -> { if (n.target.startsWith("$")) out.add(n.target + " = " + show(n.a.get(this))); else refuse(n, set(n.target, n.prop, n.a.get(this), "", false), out); }
                case RAMP -> refuse(n, set(n.target, n.prop, n.a.get(this), "", false), out);
                case ALARM, LOG, ANNOUNCE -> out.add(n.kind.name().toLowerCase(Locale.ROOT) + ": " + fill(n.words(n.args.length - 1)));
                case SHUTDOWN -> shutdown(fill(n.words(0)), "");
                case IF -> {
                    double v = n.a.get(this);
                    out.add(n.text() + ": " + (v != v ? "not known, skipped" : v != 0 ? "yes" : "no"));
                    if (v == v) if (v != 0) dryList(n.body, out); else if (n.other != null) dryList(n.other, out);
                }
                case REPEAT -> dryList(n.body, out);
                case BLOCK, WAIT, UNTIL, START -> out.add(n.text());
                default -> {}
            }
            for (int i = from; i < out.size(); i++) if (!out.get(i).startsWith("  ")) out.set(i, "  " + out.get(i));
        }
    }

    private static void refuse(Script.Node n, @Nullable String no, List<String> out) { if (no != null) out.add(n.text() + ": would not, " + no); }

    /** Sums count too: a page of brackets costs more than a plain rule. */
    private boolean spend(Script.Node n) {
        steps += 1 + (n.a == null ? 0 : n.a.cost / 4) + (n.b == null ? 0 : n.b.cost / 4);
        return steps <= STEPS;
    }

    private void rule(Run r) {
        Script.Node t = Script.trigger(r.node);
        boolean lock = r.node.kind == Script.Kind.INTERLOCK;
        if (!spend(t)) return;
        String by = "rule " + r.name;
        if (t.kind == Script.Kind.EVERY) {
            double every = t.a.get(this);
            if (r.stack.isEmpty() && every == every && clock >= r.next) {
                r.next = clock + Math.max(1, (long) every);
                r.raised.clear();
                r.stack.add(new Frame(r.node.body, 0));
                go(r, by);
                if (r.stack.isEmpty()) finished(r, by);
                return;
            }
        } else {
            double now = t.a.get(this);
            // Not known: leave everything as it is.
            if (now == now) {
                if (now == 0) {
                    r.trueSince = -1;
                    if (r.last != 0) for (Alarm a : alarms) if (a.active && a.by.equals(by)) over(a);
                    r.last = 0;
                } else {
                    if (r.trueSince < 0) r.trueSince = clock;
                    double wait = t.b == null ? 0 : t.b.get(this);
                    if (r.last == 0 && clock - r.trueSince >= wait) {
                        r.last = 1;
                        if (r.stack.isEmpty() && !lock) r.stack.add(new Frame(r.node.body, 0));
                        if (lock) for (Script.Node n : r.node.body) if (n.kind == Script.Kind.ALARM) alarm(n, by);
                    }
                }
            }
            if (lock) {
                if (r.last != 0) for (Script.Node n : r.node.body) if (n.kind == Script.Kind.BLOCK) {
                    Device d = devices.get(n.target);
                    if (d == null) continue;
                    if (d.values.getOrDefault("on", 0.0) != 0) log(d.tag + " stopped by interlock: " + r.name);
                    d.blocked = "interlock: " + r.name;
                }
                return;
            }
        }
        if (r.stack.isEmpty()) return;
        go(r, by);
        if (r.stack.isEmpty() && t.kind == Script.Kind.EVERY) finished(r, by);
    }

    /** An alarm of a rule that runs again and again is over when a run goes by without it. */
    private void finished(Run r, String by) { for (Alarm a : alarms) if (a.active && a.by.equals(by) && !r.raised.contains(a.text)) over(a); }

    /** Until the rule is done, has to wait, or this second's work is used up. */
    private void go(Run r, String by) {
        while (!r.stack.isEmpty()) {
            Frame f = r.stack.getLast();
            if (f.at >= f.list.size()) {
                if (--f.again > 0) {
                    f.at = 0;
                    if (++steps > STEPS) return;
                } else r.stack.removeLast();
                continue;
            }
            Script.Node n = f.list.get(f.at);
            if (!spend(n)) return;
            switch (n.kind) {
                case WAIT -> {
                    if (r.waitTo < 0) {
                        double s = n.a.get(this);
                        r.waitTo = clock + (long) Math.clamp(s != s ? 0 : s, 0, 1e6);
                    }
                    if (clock < r.waitTo) return;
                    r.waitTo = -1;
                }
                case UNTIL -> { double v = n.a.get(this); if (v != v || v == 0) return; }
                case RAMP -> { if (!ramp(r, n, by)) return; }
                case SET -> {
                    double v = n.a.get(this);
                    if (n.target.startsWith("$")) { if (v == v && (memory.containsKey(n.target) || memory.size() < 100)) memory.put(n.target, v); }
                    else said(set(n.target, n.prop, v, by, false), n, by);
                }
                case ALARM -> alarm(n, by, r);
                case LOG -> log(fill(n.words(0)));
                case ANNOUNCE -> announce(fill(n.words(0)), "");
                case SHUTDOWN -> shutdown(fill(n.words(0)), by);
                case START -> { String no = start(n.words(0), by); if (no != null) log(by + ": " + no); }
                case IF -> {
                    double v = n.a.get(this);
                    f.at++;
                    List<Script.Node> into = v != v ? null : v != 0 ? n.body : n.other;
                    if (into != null && !into.isEmpty()) r.stack.add(new Frame(into, 0));
                    continue;
                }
                case REPEAT -> {
                    double v = n.a.get(this);
                    f.at++;
                    if (v >= 1 && !n.body.isEmpty()) r.stack.add(new Frame(n.body, (int) Math.min(v, 1000)));
                    continue;
                }
                default -> {}
            }
            f.at++;
        }
    }

    private void said(@Nullable String no, Script.Node n, String by) { if (no != null && (!no.endsWith("on manual") || by.startsWith("sequence "))) log(by + ": '" + n.text() + "' refused, " + no); }

    private boolean ramp(Run r, Script.Node n, String by) {
        double to = n.a.get(this), over = n.b.get(this), now = tag(n.target, n.prop.isEmpty() ? devices.get(n.target).kind.sets.getFirst() : n.prop);
        if (to != to || over != over) return true;
        if (r.rampFrom != r.rampFrom) {
            if (now != now) return true;
            r.rampFrom = now;
            r.rampStart = clock;
        }
        double part = over <= 0 ? 1 : Math.min(1, (clock - r.rampStart) / over);
        String no = set(n.target, n.prop, r.rampFrom + (to - r.rampFrom) * part, part < 1 && r.rampStart != clock ? "" : by, false);
        if (part < 1 && no == null) return false;
        said(no, n, by);
        r.rampFrom = Double.NaN;
        return true;
    }

    // ---- sequences: a rule without a "when", that somebody or a rule starts

    @Nullable
    private Run sequence(String name) {
        for (Run r : runs) if (r.node.kind == Script.Kind.SEQUENCE && r.name.equals(name)) return r;
        return null;
    }

    /** @return why not, null if it runs now */
    @Nullable
    String start(String name, String who) {
        Run r = sequence(name);
        if (r == null) return "there is no sequence " + name;
        if (!enabled) return "the program is not running";
        if (tripped >= 0) return "emergency stop: " + why;
        if (!r.stack.isEmpty()) return null;
        r.waitTo = -1;
        r.rampFrom = Double.NaN;
        r.stack.add(new Frame(r.node.body, 0));
        log("Sequence " + name + " started by " + who);
        return null;
    }

    void cancel(String name, String who) {
        Run r = sequence(name);
        if (r != null && !r.stack.isEmpty()) cancel(r, who);
    }

    private void cancel(Run r, String who) {
        String at = step(r);
        r.stack.clear();
        for (Alarm a : alarms) if (a.active && a.by.equals("sequence " + r.name)) over(a);
        log("Sequence " + r.name + " cancelled by " + who + (at.isEmpty() ? "" : " at: " + at));
    }

    private void sequence(Run r) {
        if (r.stack.isEmpty()) return;
        go(r, "sequence " + r.name);
        if (!r.stack.isEmpty()) return;
        for (Alarm a : alarms) if (a.active && a.by.equals("sequence " + r.name)) over(a);
        if (tripped < 0) log("Sequence " + r.name + " finished");
    }

    private static String step(Run r) {
        if (r.stack.isEmpty()) return "";
        Frame f = r.stack.getLast();
        return f.at < f.list.size() ? f.list.get(f.at).text() : "";
    }

    /** For the windows: name, step it is at, how many there are (0 while it rests) and what it is doing. */
    ListTag sequences() {
        ListTag l = new ListTag();
        for (Run r : runs) if (r.node.kind == Script.Kind.SEQUENCE) {
            CompoundTag c = new CompoundTag();
            c.putString("Name", r.name);
            c.putInt("Of", r.node.body.size());
            if (!r.stack.isEmpty()) {
                c.putInt("At", Math.min(r.node.body.size(), r.stack.getFirst().at + (r.stack.size() > 1 ? 0 : 1)));
                c.putString("Now", step(r));
            }
            l.add(c);
        }
        return l;
    }

    // ---- tank farm: one tank after the other

    /** The tank to go on with: the one it is at until that is done, then the first that has something left to do. Unknown ones are passed over. */
    private int pick(Script.Node n, int now) {
        double to = n.a.get(this);
        if (to != to) return -1;
        boolean fill = n.kind == Script.Kind.FILL;
        if (now >= 0 && can(n, now, fill ? to : -to, fill)) return now;
        // Five percent of slack, so a tank that somebody draws from does not start and stop all the time.
        for (int i = 0; i < n.tanks.size(); i++) if (can(n, i, (fill ? to : -to) - (now == i ? 0 : 5), fill)) return i;
        return -1;
    }

    private boolean can(Script.Node n, int i, double to, boolean fill) {
        double is = tag(n.tanks.get(i), "level");
        Device way = devices.get(n.ways.get(i));
        return is == is && way != null && !old(way) && way.auto && way.blocked.isEmpty() && (fill ? is : -is) < to;
    }

    private void farm(Run r) {
        if (!spend(r.node) || tripped >= 0) return;
        int now = pick(r.node, r.tank);
        if (now != r.tank && now >= 0) log(r.node.kind.name().toLowerCase(Locale.ROOT) + ": now " + r.node.tanks.get(now));
        r.tank = now;
        // Open the next one first, so what feeds them never pushes against closed valves.
        if (now >= 0) set(r.node.ways.get(now), "on", 1, "", false);
        for (int i = 0; i < r.node.ways.size(); i++) if (i != now) set(r.node.ways.get(i), "on", 0, "", false);
    }

    /** Keeps a reading at a value by turning something up and down. Which way round it works follows from "from 0 to 256" or "from 256 to 0". */
    private void hold(Run r) {
        Script.Node n = r.node;
        if (!spend(n)) return;
        Device d = devices.get(n.target);
        double is = n.a.get(this), want = n.b.get(this), lo = n.c.get(this), hi = n.d.get(this);
        if (d == null || is != is || want != want || lo != lo || hi != hi || !d.auto || !d.blocked.isEmpty() || tripped >= 0) {
            r.error = r.out = Double.NaN; // starts from where things are, without a jump
            return;
        }
        double span = spanOf(n.args[0]), err = (want - is) / span;
        if (r.out != r.out) r.out = (d.values.getOrDefault(d.kind.prop(n.prop, true), lo) - lo) / (hi == lo ? 1 : hi - lo);
        // A tank fills slowly and wants a firm hand; a flow answers at once and would swing.
        boolean slow = span == 100;
        if (r.error == r.error) r.out += (slow ? 4 : 0.3) * (err - r.error);
        r.out = Math.clamp(r.out + (slow ? 0.01 : 0.3) * err, 0, 1);
        r.error = err;
        set(n.target, n.prop, Math.round(lo + (hi - lo) * r.out), "", false);
    }

    private double spanOf(String reading) {
        for (String w : Expr.split(reading)) {
            Device d = devices.get(w.toUpperCase(Locale.ROOT));
            if (d == null) continue;
            int dot = reading.indexOf('.');
            return d.kind.span(d.kind.prop(dot < 0 ? "" : reading.substring(dot + 1).strip().split("\\W")[0].toLowerCase(Locale.ROOT), false));
        }
        return 100;
    }

    // ---- alarms and log

    private void alarm(Script.Node n, String by) { raise(List.of("low", "high", "critical").indexOf(n.args[0]), fill(n.words(1)), by); }

    private void alarm(Script.Node n, String by, Run r) {
        r.raised.add(fill(n.words(1)));
        alarm(n, by);
    }

    void raise(int priority, String text, String by) {
        for (Alarm a : alarms) if (a.active && a.text.equals(text) && a.by.equals(by)) return;
        alarms.add(new Alarm(priority, text, by, System.currentTimeMillis()));
        while (alarms.size() > MOST_ALARMS) {
            int i = 0;
            while (i < alarms.size() - 1 && alarms.get(i).active) i++;
            alarms.remove(i);
        }
        log("ALARM " + text);
        event("dcs_alarm", priority + 1, text, by);
    }

    void clear(String text, String by) { for (Alarm a : alarms) if (a.active && a.text.equals(text) && a.by.equals(by)) over(a); }

    private void over(Alarm a) {
        a.active = false;
        a.over = System.currentTimeMillis();
        event("dcs_alarm_over", a.text, a.by);
    }

    /** 0 nothing, otherwise 1 + the worst that is still on or that nobody has acknowledged. */
    int alarmLevel() {
        int worst = 0;
        for (Alarm a : alarms) if (a.active || !a.seen) worst = Math.max(worst, a.priority + 1);
        return worst;
    }

    int unseen() { return (int) alarms.stream().filter(a -> !a.seen).count(); }

    void acknowledge(String who) {
        int n = 0;
        for (Alarm a : alarms) if (!a.seen) {
            a.seen = true;
            n++;
        }
        if (n > 0) log(n + " alarm" + (n == 1 ? "" : "s") + " acknowledged by " + who);
    }

    void log(String what) {
        log.addLast(System.currentTimeMillis() + " " + (what.length() > 200 ? what.substring(0, 200) : what));
        while (log.size() > MOST_LOG) log.removeFirst();
    }

    /** "TK-7 at {TK-7.level}%" */
    private String fill(String t) {
        if (t.indexOf('{') < 0) return t;
        Matcher m = IN_TEXT.matcher(t);
        return m.replaceAll(x -> {
            try {
                return Matcher.quoteReplacement(show(new Expr(x.group(1), null).get(this)));
            } catch (Expr.Bad e) {
                return "?";
            }
        });
    }

    static String show(double v) { return v != v ? "?" : Math.abs(v - Math.rint(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v); }

    // ---- what the program can see

    @Override
    public double tag(String tag, String prop) {
        Device d = devices.get(tag);
        if (d == null || old(d)) return Double.NaN;
        String p = d.kind.prop(prop, false);
        return d.values.getOrDefault(p, Double.NaN);
    }

    @Override public double memory(String name) { return memory.getOrDefault(name, 0.0); }
    @Override public double signal(String tag) { Device d = devices.get(tag); return d != null && !old(d) ? 1 : 0; }
    @Override public double age(String tag) { Device d = devices.get(tag); return d == null || d.seen == 0 ? 1e6 : clock - d.seen; }
    @Override public double hour() { return hour; }

    @Override
    public String wrong(String tag, String prop, boolean write) {
        Device d = devices.get(tag);
        return Kind.wrong(tag, d == null ? null : d.kind, prop, write);
    }

    // ---- devices

    String freeTag(String prefix) {
        for (int i = 1; ; i++) if (!devices.containsKey(prefix + "-" + i)) return prefix + "-" + i;
    }

    @Nullable
    Device deviceAt(ResourceKey<Level> level, BlockPos pos) {
        for (Device d : devices.values()) if (d.kind != Kind.CODE && d.pos.equals(pos) && d.level.equals(level)) return d;
        return null;
    }

    /** @return what is wrong, null if it is linked now */
    @Nullable
    String link(String tag, Kind kind, ResourceKey<Level> level, BlockPos pos, String who) {
        tag = tag.strip().toUpperCase(Locale.ROOT);
        if (!TAG.matcher(tag).matches() || WORDS.contains(tag)) return "tag_wrong";
        Device had = deviceAt(level, pos), other = devices.get(tag);
        if (other != null && other != had) return "tag_taken";
        if (had == null && devices.size() >= dev.trey.tfmgpetro.Config.dcsDevices()) return "full";
        if (had != null && had.tag.equals(tag)) return null;
        Device d = new Device(tag, kind, level, pos);
        if (had != null) {
            devices.remove(had.tag);
            farm.renamed(had.tag, tag);
            if (saver.ranks.remove(had.tag) instanceof Integer r) saver.ranks.put(tag, r);
            d.what = had.what;
            d.x = had.x;
            d.y = had.y;
            // Another name is all that changes: on manual it stays on manual.
            d.auto = had.auto;
            d.gone = had.gone;
            d.seen = had.seen;
            d.values.putAll(had.values);
            d.waiting.putAll(had.waiting);
            System.arraycopy(had.past, 0, d.past, 0, SAMPLES);
            quiet(had.tag);
            for (Pipe p : List.copyOf(pipes)) if (p.from.equals(had.tag) || p.to.equals(had.tag)) {
                pipes.remove(p);
                pipes.add(new Pipe(p.from.equals(had.tag) ? tag : p.from, p.to.equals(had.tag) ? tag : p.to));
            }
        }
        devices.put(tag, d);
        log(had == null ? tag + " linked by " + who : had.tag + " renamed to " + tag + " by " + who);
        again();
        return null;
    }

    void unlink(Device d, String who) {
        farm.gone(this, d.tag);
        saver.ranks.remove(d.tag);
        devices.remove(d.tag);
        pipes.removeIf(p -> p.from.equals(d.tag) || p.to.equals(d.tag));
        quiet(d.tag);
        log(d.tag + " unlinked by " + who);
        again();
    }

    /** Nobody else would ever end the alarms of a tag that is not there any more. */
    private void quiet(String tag) { for (String s : new String[]{": NO SIGNAL", ": TRIPPED", ": LOW RESERVE"}) clear(tag + s, "system"); }

    /** The devices changed: does the program still fit? */
    private void again() {
        if (text.isBlank()) return;
        boolean was = enabled;
        load(text, was, "");
        if (was && !enabled) log("Program stopped, " + error);
    }

    boolean mayChange(net.minecraft.world.entity.player.Player p) {
        return !p.isSpectator() && (owner == null || p.getUUID().equals(owner) || members.contains(p.getGameProfile().getName()) || p.hasPermissions(2));
    }

    // ---- saving

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Code", code);
        t.putString("Name", name);
        if (needsName) t.putBoolean("NeedsName", true);
        if (owner != null) t.putUUID("Owner", owner);
        t.putString("OwnerName", ownerName);
        t.put("Members", strings(members));
        if (computer != null) {
            t.putString("ComputerLevel", computer.dimension().location().toString());
            t.put("Computer", LongTag.valueOf(computer.pos().asLong()));
        }
        t.putString("Text", text);
        t.putBoolean("Enabled", enabled);
        t.putBoolean("Linked", linked);
        t.putInt("Tripped", tripped);
        t.putString("Why", why);
        t.put("Log", strings(log));
        ListTag ds = new ListTag(), as = new ListTag(), ps = new ListTag();
        for (Device d : devices.values()) {
            CompoundTag c = new CompoundTag();
            c.putString("Tag", d.tag);
            c.putString("Kind", d.kind.name());
            c.putString("Level", d.level.location().toString());
            c.putLong("Pos", d.pos.asLong());
            c.putBoolean("Auto", d.auto);
            if (!d.what.isEmpty()) c.putString("What", d.what);
            c.putString("Area", d.area);
            c.putInt("X", d.x);
            c.putInt("Y", d.y);
            c.put("Values", numbers(d.values));
            c.put("Waiting", numbers(d.waiting));
            ds.add(c);
        }
        for (Alarm a : alarms) {
            CompoundTag c = new CompoundTag();
            c.putInt("Priority", a.priority);
            c.putString("Text", a.text);
            c.putString("By", a.by);
            c.putLong("Since", a.since);
            c.putLong("Over", a.over);
            c.putBoolean("Active", a.active);
            c.putBoolean("Seen", a.seen);
            as.add(c);
        }
        for (Pipe p : pipes) ps.add(StringTag.valueOf(p.from + " " + p.to));
        t.put("Devices", ds);
        t.put("Alarms", as);
        t.put("Pipes", ps);
        t.put("Memory", numbers(memory));
        t.put("Saver", saver.save());
        t.put("Farm", farm.save(null));
        return t;
    }

    static Plant load(CompoundTag t) {
        Plant p = new Plant(t.getInt("Code"), t.getString("Name"));
        p.needsName = t.getBoolean("NeedsName");
        if (t.hasUUID("Owner")) p.owner = t.getUUID("Owner");
        p.ownerName = t.getString("OwnerName");
        for (Tag m : t.getList("Members", Tag.TAG_STRING)) p.members.add(m.getAsString());
        if (t.contains("Computer")) p.computer = net.minecraft.core.GlobalPos.of(level(t.getString("ComputerLevel")), BlockPos.of(t.getLong("Computer")));
        for (Tag m : t.getList("Log", Tag.TAG_STRING)) p.log.add(m.getAsString());
        for (Tag x : t.getList("Devices", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Kind kind = Arrays.stream(Kind.values()).filter(k -> k.name().equals(c.getString("Kind"))).findFirst().orElse(null);
            if (kind == null) continue;
            Device d = new Device(c.getString("Tag"), kind, level(c.getString("Level")), BlockPos.of(c.getLong("Pos")));
            d.auto = c.getBoolean("Auto");
            d.what = c.getString("What");
            d.area = c.getString("Area");
            d.x = c.getInt("X");
            d.y = c.getInt("Y");
            for (String k : c.getCompound("Values").getAllKeys()) d.values.put(k, c.getCompound("Values").getDouble(k));
            for (String k : c.getCompound("Waiting").getAllKeys()) d.waiting.put(k, c.getCompound("Waiting").getDouble(k));
            p.devices.put(d.tag, d);
        }
        for (Tag x : t.getList("Alarms", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Alarm a = new Alarm(Math.clamp(c.getInt("Priority"), 0, 2), c.getString("Text"), c.getString("By"), c.getLong("Since"));
            a.over = c.getLong("Over");
            a.active = c.getBoolean("Active");
            a.seen = c.getBoolean("Seen");
            p.alarms.add(a);
        }
        for (Tag x : t.getList("Pipes", Tag.TAG_STRING)) {
            String[] s = x.getAsString().split(" ");
            if (s.length == 2) p.pipes.add(new Pipe(s[0], s[1]));
        }
        for (String k : t.getCompound("Memory").getAllKeys()) p.memory.put(k, t.getCompound("Memory").getDouble(k));
        p.saver.load(t.getCompound("Saver"));
        p.linked = t.getBoolean("Linked");
        p.farm.load(p, t.getCompound("Farm"));
        p.load(t.getString("Text"), t.getBoolean("Enabled"), "");
        p.tripped = t.contains("Tripped") ? t.getInt("Tripped") : -1;
        p.why = t.getString("Why");
        return p;
    }

    private static ResourceKey<Level> level(String id) { return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(id)); }

    static ListTag strings(Iterable<String> all) {
        ListTag l = new ListTag();
        for (String s : all) l.add(StringTag.valueOf(s));
        return l;
    }

    static CompoundTag numbers(Map<String, Double> m) {
        CompoundTag c = new CompoundTag();
        m.forEach(c::putDouble);
        return c;
    }
}
