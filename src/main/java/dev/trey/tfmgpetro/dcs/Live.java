package dev.trey.tfmgpetro.dcs;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Map;
import java.util.TreeMap;

/** The plant as the client last heard of it: enough to check a program and to show what a condition comes to right now. */
public final class Live implements Expr.Env, Script.Tags {
    public record Dev(String tag, Kind kind, CompoundTag data) {
        public double get(String prop) { return data.getCompound("Values").getFloat(prop); }
        public double main() { return get(kind.reads.getFirst()); }
        public boolean old() { return data.getBoolean("Old"); }
        public boolean stops() { return kind.sets.contains("on"); }
        public boolean on() { return !stops() || get("on") != 0; }
        public String area() { return data.getString("Area"); }
        /** Open or running, and still nothing goes through. */
        public boolean idle() { return (kind == Kind.PUMP || kind == Kind.VALVE || kind == Kind.LINE || kind == Kind.TAP) && !old() && on() && main() == 0; }
        /** "72%", "1024 mB/t" */
        public String text() { return stops() && !on() ? "STOP" : idle() ? "NO FLOW" : kind.unit.equals("W") ? dev.trey.tfmgpetro.duct.DuctNet.show(main(), "W") : show(main()) + (kind.unit.equals("%") ? "%" : kind.unit.isEmpty() ? "" : " " + kind.unit); }
    }

    public final Map<String, Dev> devices = new TreeMap<>();

    private Live() {}
    /** Only what belongs to one part of the plant; all of it for an empty name. */
    public Live only(String area) {
        if (area.isEmpty()) return this;
        Live l = new Live();
        devices.forEach((t, d) -> { if (d.area().equals(area)) l.devices.put(t, d); });
        return l;
    }
    public java.util.List<String> areas() { return devices.values().stream().map(Dev::area).filter(s -> !s.isEmpty()).distinct().sorted().toList(); }
    public Map<String, Kind> kinds() { Map<String, Kind> m = new TreeMap<>(); devices.forEach((t, d) -> m.put(t, d.kind)); return m; }

    public Live(CompoundTag view) {
        for (Tag t : view.getList("Devices", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            devices.put(c.getString("Tag"), new Dev(c.getString("Tag"), Kind.values()[Math.clamp(c.getByte("Kind"), 0, Kind.values().length - 1)], c));
        }
    }

    public static String show(double v) { return Plant.show(v); }

    /** What a sum or condition is now: a number, yes, no, ? or empty if it cannot be worked out. */
    public String now(String text, boolean condition) {
        try {
            double v = new Expr(text, (t, p) -> wrong(t, p, false)).get(this);
            return v != v ? "?" : condition ? v != 0 ? "yes" : "no" : show(v);
        } catch (Expr.Bad e) {
            return "";
        }
    }

    @Override
    public double tag(String tag, String prop) {
        Dev d = devices.get(tag);
        return d == null || d.old() ? Double.NaN : d.get(d.kind.prop(prop, false));
    }

    @Override public double memory(String name) { return Double.NaN; }
    @Override public double signal(String tag) { return devices.containsKey(tag) && !devices.get(tag).old() ? 1 : 0; }
    @Override public double age(String tag) { return devices.containsKey(tag) ? devices.get(tag).data.getInt("Age") : 1e6; }
    @Override public double hour() { return Double.NaN; }
    @Override public String wrong(String tag, String prop, boolean write) { return Kind.wrong(tag, devices.containsKey(tag) ? devices.get(tag).kind : null, prop, write); }
}
