package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.TreeMap;

/** Slows motors down while there is too little power, step by step and the least important first, and lets them speed up again when there is enough. */
final class Saver {
    static final int MOST = 10;
    /** The slowest a motor is made, as a share of what it is set to. */
    private static final double LEAST = 0.25;
    private static final int LOW = 3, EASY = 10, PATIENT = 300;

    boolean enabled = true;
    int level;
    String why = "";
    /** 0 never slowed, 1 first, 2 in the middle, 3 last. */
    final Map<String, Integer> ranks = new TreeMap<>();
    private int lowFor, fineFor, patience = EASY;
    private long eased = Long.MIN_VALUE / 2;

    int rank(String tag) { return ranks.getOrDefault(tag, 2); }

    /** How much of its speed a motor may have now. */
    double share(String tag) {
        int r = rank(tag);
        return !enabled || r == 0 ? 1 : 1 - (1 - LEAST) * Math.clamp((level - 3.0 * (r - 1)) / 4, 0, 1);
    }

    /** What says that power is short, empty if nothing does. */
    private static String low(Plant p) {
        // What one battery gives another is not lost.
        double all = p.devices.values().stream().filter(d -> d.kind == Kind.BATTERY && !p.old(d)).mapToDouble(d -> get(d, "out") - get(d, "in")).sum();
        for (Plant.Device d : p.devices.values()) {
            if (p.old(d)) continue;
            switch (d.kind) {
                case BATTERY -> { if (get(d, "charge") < 20 && get(d, "in") < get(d, "out") && all > (get(d, "out") - get(d, "in")) / 2) return d.tag + " at " + Plant.show(get(d, "charge")) + "% and falling"; }
                case GENERATOR, TRANSFORMER -> { if (get(d, "load") >= 97 && get(d, "limit") >= 100) return d.tag + " gives all it can"; }
                case PYLON -> { if (get(d, "short") != 0) return "too little comes through " + d.tag; }
                // One without a wire has nothing at all, one behind an open breaker neither; that is no reason to slow the others down.
                case MOTOR -> { if (get(d, "cut") == 0 && get(d, "trip") == 0 && get(d, "on") != 0 && get(d, "speed") != 0 && get(d, "energy") < 20 && (get(d, "energy") > 0 || get(d, "rpm") > 0)) return d.tag + " does not get enough"; }
                default -> {}
            }
        }
        return "";
    }

    private static boolean fine(Plant p) {
        for (Plant.Device d : p.devices.values()) {
            if (p.old(d)) continue;
            switch (d.kind) {
                case BATTERY -> { if (get(d, "charge") < 35 && get(d, "out") > 0 && get(d, "in") < get(d, "out") * 1.1) return false; }
                case GENERATOR, TRANSFORMER -> { if (get(d, "load") > 88) return false; }
                case PYLON -> { if (get(d, "out") > 0 && get(d, "level") < 20) return false; }
                case MOTOR -> { if (get(d, "cut") == 0 && get(d, "trip") == 0 && get(d, "on") != 0 && get(d, "speed") != 0 && get(d, "energy") < 60 && (get(d, "energy") > 0 || get(d, "rpm") > 0)) return false; }
                default -> {}
            }
        }
        return true;
    }

    private static double get(Plant.Device d, String prop) { return d.values.getOrDefault(prop, 0.0); }

    void second(Plant p) {
        if (!enabled) {
            if (level > 0) set(p, 0);
            return;
        }
        String now = low(p);
        if (!now.isEmpty()) {
            fineFor = 0;
            why = now;
            if (++lowFor >= LOW && level < MOST) {
                lowFor = 0;
                // Sped up too early: wait longer next time.
                if (p.clock - eased < 40) patience = Math.min(PATIENT, patience * 2);
                set(p, level + 1);
            }
        } else {
            lowFor = 0;
            fineFor = fine(p) ? fineFor + 1 : 0;
            if (level == 0) { if (fineFor >= PATIENT) patience = EASY; }
            else if (fineFor >= patience) {
                fineFor = 0;
                eased = p.clock;
                set(p, level - 1);
            }
        }
        if (p.testing || p.server() == null) return;
        for (Plant.Device d : p.devices.values()) if (d.kind == Kind.MOTOR && !d.gone && p.server().getLevel(d.level) instanceof ServerLevel l && l.isLoaded(d.pos) && l.getBlockEntity(d.pos) instanceof MotorBlockEntity m) m.slow((float) share(d.tag));
    }

    private void set(Plant p, int to) {
        if (level == 0 && to > 0) {
            p.raise(1, "POWER LOW: slowing down", "power");
            p.log("Power is low, motors are slowed down: " + why);
        } else if (level > 0 && to == 0) {
            p.clear("POWER LOW: slowing down", "power");
            p.log("Enough power again, motors at full speed");
        }
        level = to;
        p.memory.put("$saving", (double) to);
        if (to == 0) why = "";
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag(), r = new CompoundTag();
        t.putBoolean("On", enabled);
        t.putInt("Level", level);
        t.putString("Why", why);
        ranks.forEach(r::putInt);
        t.put("Ranks", r);
        return t;
    }

    void load(CompoundTag t) {
        enabled = !t.contains("On") || t.getBoolean("On");
        level = Math.clamp(t.getInt("Level"), 0, MOST);
        why = t.getString("Why");
        for (String k : t.getCompound("Ranks").getAllKeys()) ranks.put(k, Math.clamp(t.getCompound("Ranks").getInt(k), 0, 3));
    }
}
