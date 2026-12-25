package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tank farm and pipelines: which tank is sent where, one product at a time on every line. */
final class Farm {
    static final int MOST = 40, MOST_ORDERS = 30;
    /** What opens and shuts the way out of a tank. */
    static final List<Kind> WAYS = List.of(Kind.VALVE, Kind.METER, Kind.TAP, Kind.PUMP, Kind.LINE);
    private static final int IDLE = 60, REST = 120;

    static final class Route {
        String from, way, line, to;
        /** Percent the far tank is filled to and the near one is emptied to; buckets sent in one go. */
        int full = 95, keep = 5, lot = 200;
        boolean auto = true;
        /** On its way, with the second it gets there. */
        final ArrayDeque<double[]> flight = new ArrayDeque<>();
        long restUntil;

        Route(String from, String way, String line, String to) {
            this.from = from;
            this.way = way;
            this.line = line;
            this.to = to;
        }

        boolean uses(String tag) { return tag.equals(from) || tag.equals(way) || tag.equals(line) || tag.equals(to); }
        double flying() { return flight.stream().mapToDouble(x -> x[1]).sum(); }
        /** Routes that share a line wait for each other. */
        Object group() { return line.isEmpty() ? way : line; }
    }

    static final class Order {
        final Route route;
        double left;
        Order(Route route, double left) { this.route = route; this.left = left; }
    }

    static final class Job {
        final Route route;
        /** Null when it runs by itself. */
        @Nullable final Order order;
        double left, sent, counted = Double.NaN;
        int idle;
        Job(Route route, @Nullable Order order, double left) { this.route = route; this.order = order; this.left = left; }
    }

    final List<Route> routes = new ArrayList<>();
    final List<Order> orders = new ArrayList<>();
    final Map<Object, Job> jobs = new HashMap<>();

    // ---- from the window

    @Nullable
    String add(Plant p, String from, String way, String line, String to) {
        if (routes.size() >= MOST) return "There are " + MOST + " routes already";
        if (from.equals(to)) return "From and to are the same tank";
        for (String t : new String[]{from, to}) if (!p.devices.containsKey(t) || p.devices.get(t).kind != Kind.TANK) return "Pick a tank to send from and one to send to";
        if (!p.devices.containsKey(way) || !WAYS.contains(p.devices.get(way).kind)) return "Pick a valve, tap, pump or line that opens the way";
        if (!line.isEmpty() && (!p.devices.containsKey(line) || p.devices.get(line).kind != Kind.LINE)) return line + " is no pipeline";
        for (Route r : routes) if (r.from.equals(from) && r.to.equals(to) && r.way.equals(way)) return "That route is there already";
        Route r = new Route(from, way, p.devices.get(way).kind == Kind.LINE ? way : line, to);
        r.auto = false; // first have a look at it
        routes.add(r);
        p.automatic.add(way);
        return null;
    }

    @Nullable
    String send(Plant p, Route r, double buckets) {
        if (!(buckets >= 1)) return "How many buckets?";
        if (orders.size() >= MOST_ORDERS) return "There are enough orders waiting";
        String no = wrong(p, r);
        if (!no.isEmpty()) return no;
        r.restUntil = 0;
        orders.add(new Order(r, Math.min(buckets, 1e6) * 1000));
        return null;
    }

    void stop(Plant p, Route r) {
        orders.removeIf(o -> o.route == r);
        for (Job j : List.copyOf(jobs.values())) if (j.route == r) end(p, j, "stopped");
    }

    void drop(Plant p, Route r) {
        stop(p, r);
        routes.remove(r);
    }

    void renamed(String was, String now) {
        for (Route r : routes) {
            if (r.from.equals(was)) r.from = now;
            if (r.way.equals(was)) r.way = now;
            if (r.line.equals(was)) r.line = now;
            if (r.to.equals(was)) r.to = now;
        }
    }

    void gone(Plant p, String tag) { for (Route r : List.copyOf(routes)) if (r.uses(tag)) drop(p, r); }

    // ---- every second

    private static double get(Plant p, String tag, String prop) { return p.tag(tag, prop); }

    /** What fits into the far tank, counting what is on its way. */
    private static double room(Plant p, Route r) { return get(p, r.to, "most") * r.full / 100 - get(p, r.to, "amount") - r.flying(); }
    private static double stock(Plant p, Route r) { return get(p, r.from, "amount") - get(p, r.from, "most") * r.keep / 100; }

    /** What will never do, whatever is in the tanks now. */
    static String wrong(Plant p, Route r) {
        for (String t : new String[]{r.from, r.way, r.to}) if (!p.devices.containsKey(t)) return t + " is gone";
        for (String t : new String[]{r.from, r.way, r.to}) if (p.old(p.devices.get(t))) return "no signal from " + t;
        Plant.Device way = p.devices.get(r.way);
        if (!way.auto) return r.way + " is on manual";
        if (!way.blocked.isEmpty()) return way.blocked;
        String a = p.devices.get(r.from).what, b = p.devices.get(r.to).what;
        if (!a.isEmpty() && !b.isEmpty() && !a.equals(b)) return "another product is in " + r.to;
        return "";
    }

    /** Empty if it can go now. */
    private static String waits(Plant p, Route r) {
        String no = wrong(p, r);
        if (!no.isEmpty()) return no;
        if (p.clock < r.restUntil) return "nothing came, tries again in " + (r.restUntil - p.clock) + " s";
        if (!(stock(p, r) > 0)) return r.from + " has none left to give";
        if (!(room(p, r) > 0)) return r.to + " is full";
        return "";
    }

    void second(Plant p) {
        for (Route r : routes) while (!r.flight.isEmpty() && r.flight.peek()[0] <= p.clock) r.flight.poll();
        if (p.tripped >= 0) {
            for (Job j : List.copyOf(jobs.values())) end(p, j, "emergency stop");
            return;
        }
        for (Job j : List.copyOf(jobs.values())) run(p, j);
        Set<Object> seen = new HashSet<>();
        for (Route r : routes) if (seen.add(r.group()) && !jobs.containsKey(r.group())) next(p, r.group());
    }

    /** Orders first, in the order they came; then the tank that is lowest. */
    private void next(Plant p, Object group) {
        for (Order o : orders) if (o.route.group().equals(group) && waits(p, o.route).isEmpty()) { begin(p, new Job(o.route, o, o.left)); return; }
        Route best = null;
        for (Route r : routes) {
            // Ten percent of slack, so nothing starts for a few buckets.
            if (!r.auto || !r.group().equals(group) || !waits(p, r).isEmpty() || room(p, r) < get(p, r.to, "most") * 0.1 || stock(p, r) < Math.min(r.lot * 1000.0, get(p, r.from, "most") * 0.1)) continue;
            if (best == null || get(p, r.to, "level") < get(p, best.to, "level")) best = r;
        }
        if (best != null) begin(p, new Job(best, null, best.lot * 1000.0));
    }

    private void begin(Plant p, Job j) {
        jobs.put(j.route.group(), j);
        // Whatever else feeds this line is shut first: one product at a time.
        for (Route r : routes) if (r != j.route && r.group().equals(j.route.group()) && !r.way.equals(j.route.way)) shut(p, r);
        p.log("Sending " + name(p, j.route) + " from " + j.route.from + " to " + j.route.to + (j.order == null ? "" : ", " + Plant.show(j.left / 1000) + " buckets ordered"));
        run(p, j);
    }

    private static String name(Plant p, Route r) { String s = p.devices.containsKey(r.from) ? p.devices.get(r.from).what : ""; return s.isEmpty() ? "nothing" : s.substring(s.indexOf(':') + 1).replace('_', ' '); }

    private static void shut(Plant p, Route r) {
        Plant.Device d = p.devices.get(r.way);
        if (d != null) p.set(r.way, d.kind == Kind.METER ? "run" : "on", 0, "", false);
    }

    private void run(Plant p, Job j) {
        Route r = j.route;
        String no = wrong(p, r);
        if (!no.isEmpty()) { end(p, j, no); return; }
        Plant.Device way = p.devices.get(r.way);
        boolean exact = way.kind == Kind.METER;
        double flow = get(p, r.way, "flow") * 20, now = flow;
        if (exact) {
            double sold = get(p, r.way, "sold") * 1000;
            now = j.counted == j.counted ? Math.max(0, sold - j.counted) : 0;
            j.counted = sold;
        } else if (j.idle == 0 && j.sent == 0 && j.counted != j.counted) { // the reading is from before it was opened
            j.counted = 0;
            now = 0;
        }
        if (now > 0) {
            j.idle = 0;
            j.sent += now;
            j.left -= now;
            if (j.order != null) j.order.left = j.left;
            r.flight.add(new double[]{p.clock + travel(p, r), now});
            p.clear("TANK FARM: nothing flows from " + r.from, "farm");
        } else j.idle++;
        if (j.idle > IDLE) {
            p.raise(1, "TANK FARM: nothing flows from " + r.from, "farm");
            r.restUntil = p.clock + REST;
            end(p, j, "nothing flows");
            return;
        }
        double slack = exact ? 0 : flow / 2; // it takes until the next second to shut
        boolean done = exact ? j.left < 1 : j.left <= slack, open = exact && get(p, r.way, "run") != 0;
        if (done) { if (j.order != null) orders.remove(j.order); end(p, j, ""); return; }
        if (room(p, r) <= slack) { end(p, j, r.to + " is full"); return; }
        if (stock(p, r) <= slack) { end(p, j, r.from + " has none left to give"); return; }
        if (!exact) no = p.set(r.way, "on", 1, "", false);
        else if (!open) {
            // Only whole buckets, and never more than fits.
            double n = Math.clamp(Math.floor(Math.min(j.left, Math.min(room(p, r), stock(p, r))) / 1000), 0, 1000);
            if (n < 1) { if (j.left < 1000 && j.order != null) orders.remove(j.order); end(p, j, ""); return; }
            no = p.set(r.way, "on", 1, "", false);
            if (no == null) no = p.set(r.way, "batch", n, "", false);
            if (no == null) no = p.set(r.way, "run", 1, "", false);
        }
        if (no != null) end(p, j, no);
    }

    private void end(Plant p, Job j, String why) {
        jobs.remove(j.route.group());
        shut(p, j.route);
        p.log("Sent " + Plant.show(j.sent / 1000) + " buckets of " + name(p, j.route) + " from " + j.route.from + " to " + j.route.to + (why.isEmpty() ? "" : ": " + why));
    }

    private static double travel(Plant p, Route r) {
        Plant.Device l = p.devices.get(r.line);
        if (l == null) return 3;
        if (p.testing || p.server() == null || !(p.server().getLevel(l.level) instanceof ServerLevel s)) return 20;
        return PipelineTerminalBlock.remoteTravel(s, l.pos) + 3;
    }

    // ---- to the window and the disk

    String state(Plant p, Route r) {
        for (Job j : jobs.values()) if (j.route == r) return "SENDING, " + Plant.show(j.sent / 1000) + " B sent" + (j.order == null ? "" : ", " + Plant.show(j.left / 1000) + " to go");
        String no = waits(p, r);
        for (Order o : orders) if (o.route == r) return Plant.show(o.left / 1000) + " B ordered" + (no.isEmpty() ? ", waits for the line" : ", " + no);
        return !no.isEmpty() ? no : r.auto ? jobs.containsKey(r.group()) ? "waits for the line" : "nothing to do" : "off";
    }

    CompoundTag save(@Nullable Plant view) {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag(), o = new ListTag();
        for (Route r : routes) {
            CompoundTag c = new CompoundTag();
            c.putString("From", r.from);
            c.putString("Way", r.way);
            c.putString("Line", r.line);
            c.putString("To", r.to);
            c.putInt("Full", r.full);
            c.putInt("Keep", r.keep);
            c.putInt("Lot", r.lot);
            c.putBoolean("Auto", r.auto);
            if (view != null) {
                c.putString("State", state(view, r));
                c.putBoolean("Runs", jobs.values().stream().anyMatch(j -> j.route == r));
                c.putBoolean("Wrong", !wrong(view, r).isEmpty());
            }
            c.putDouble("Flying", r.flying());
            l.add(c);
        }
        for (Order x : orders) {
            CompoundTag c = new CompoundTag();
            c.putInt("Route", routes.indexOf(x.route));
            c.putDouble("Left", x.left);
            o.add(c);
        }
        t.put("Routes", l);
        t.put("Orders", o);
        return t;
    }

    void load(Plant p, CompoundTag t) {
        for (Tag x : t.getList("Routes", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Route r = new Route(c.getString("From"), c.getString("Way"), c.getString("Line"), c.getString("To"));
            r.full = c.getInt("Full");
            r.keep = c.getInt("Keep");
            r.lot = c.getInt("Lot");
            r.auto = c.getBoolean("Auto");
            // Nobody knows any more how far it had come; a minute is on the safe side for most lines.
            if (c.getDouble("Flying") > 0) r.flight.add(new double[]{p.clock + 60, c.getDouble("Flying")});
            routes.add(r);
        }
        for (Tag x : t.getList("Orders", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            int i = c.getInt("Route");
            if (i >= 0 && i < routes.size()) orders.add(new Order(routes.get(i), c.getDouble("Left")));
        }
    }
}
