package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.dcs.Live;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The pages of the control system. Draws on a wall and in a window alike. */
final class Lcd {
    interface Canvas {
        void rect(int x0, int y0, int x1, int y1, int color);
        void text(String s, int x, int y, int color);
        int width(String s);
    }

    static final int BG = 0xFF10181E, PANEL = 0xFF1A262E, LINE = 0xFF344854, TEXT = 0xFFD6E2E6, DIM = 0xFF78909A, GREEN = 0xFF56D678, RED = 0xFFEE4E3E, AMBER = 0xFFFFB240, BLUE = 0xFF54A8EC;
    private static final int[] PENS = {GREEN, AMBER, BLUE, 0xFFC890FF, 0xFFFF8FA0, 0xFF70E0D8};
    static final String[] PAGES = {"PLANT", "TRENDS", "ALARMS", "OVERVIEW"};

    static boolean blink() { return System.currentTimeMillis() / 500 % 2 == 0; }

    static void page(Canvas c, int w, int h, CompoundTag v, int page) {
        c.rect(0, 0, w, h, BG);
        if (!v.contains("Code")) {
            centre(c, "NOT LINKED", w / 2, h / 2 - 9, AMBER);
            if (w > 100) centre(c, "click to enter a plant code", w / 2, h / 2 + 3, DIM);
            return;
        }
        int alarm = v.getInt("Alarm");
        boolean stop = v.contains("Tripped");
        c.rect(0, 0, w, 12, stop && blink() ? 0xFF7A1E16 : PANEL);
        String right = stop ? "EMERGENCY STOP" : alarm > 0 ? v.getInt("Unseen") + " NEW" : PAGES[page];
        c.text(cut(c, v.getString("Name"), w - 10 - c.width(right)), 3, 2, TEXT);
        c.text(right, w - 3 - c.width(right), 2, stop ? 0xFFFFFFFF : alarm > 0 && v.getInt("Unseen") > 0 ? blink() ? RED : DIM : DIM);
        Live live = new Live(v);
        switch (page) {
            case 0 -> {
                int foot = h >= 100 ? 24 : 0;
                plant(c, 0, 13, w, h - 13 - foot, live, v, null);
                if (foot > 0) alarms(c, 0, h - foot, w, foot, v, false);
            }
            case 1 -> trends(c, 0, 13, w, h - 13, live);
            case 2 -> alarms(c, 0, 13, w, h - 13, v, true);
            default -> overview(c, 0, 13, w, h - 13, live);
        }
    }

    static void centre(Canvas c, String s, int x, int y, int color) { c.text(s, x - c.width(s) / 2, y, color); }

    static String cut(Canvas c, String s, int w) {
        if (c.width(s) <= w) return s;
        while (!s.isEmpty() && c.width(s + "..") > w) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    static int colour(Live.Dev d) { return d.data().contains("Blocked") ? RED : d.old() ? DIM : !d.on() ? RED : d.stops() && d.main() == 0 ? AMBER : GREEN; }

    /** Where every device is drawn, the middle of it. Places are kept in thousandths of the page, so they fit any screen. */
    static Map<String, int[]> places(Live live, int x, int y, int w, int h) {
        Map<String, int[]> out = new HashMap<>();
        List<Live.Dev> loose = new ArrayList<>();
        int mx = 24, top = 22, low = 24;
        for (Live.Dev d : live.devices.values()) {
            int px = d.data().getShort("X"), py = d.data().getShort("Y");
            if (px < 0) loose.add(d);
            else out.put(d.tag(), new int[]{x + mx + px * Math.max(1, w - 2 * mx) / 1000, y + top + py * Math.max(1, h - top - low) / 1000});
        }
        // Those nobody has put anywhere take the free spots, row by row.
        // Many of them move closer together, so the last rows do not fall off the page.
        int across = Math.max(1, (w - 6) / 58), most = Math.max(across, (w - 6) / 42), tall = Math.max(1, h - top - low), cell = 0;
        while (across < most && (loose.size() + across - 1) / across > tall / 48 + 1) across++;
        int rows = (loose.size() + across - 1) / across, pitch = rows > tall / 48 + 1 ? Math.max(34, tall / (rows - 1)) : 48, near = Math.min(50, w / across - 2);
        for (Live.Dev d : loose) {
            int[] p;
            boolean taken;
            do {
                p = new int[]{x + w * (2 * (cell % across) + 1) / (2 * across), y + top + cell / across * pitch};
                cell++;
                taken = false;
                for (int[] q : out.values()) if (Math.abs(q[0] - p[0]) < near && Math.abs(q[1] - p[1]) < Math.min(42, pitch - 2)) taken = true;
            } while (taken && cell < 400);
            out.put(d.tag(), p);
        }
        return out;
    }

    static void plant(Canvas c, int x, int y, int w, int h, Live live, CompoundTag v, @javax.annotation.Nullable String chosen) {
        Map<String, int[]> at = places(live, x, y, w, h);
        for (Tag t : v.getList("Pipes", Tag.TAG_STRING)) {
            String[] s = t.getAsString().split(" ");
            int[] a = at.get(s[0]), b = at.get(s[1]);
            if (a == null || b == null) continue;
            Live.Dev da = live.devices.get(s[0]), db = live.devices.get(s[1]);
            int k = !da.on() || !db.on() ? 0xFF8A3A32 : da.old() || db.old() ? LINE : 0xFF3E8F56, m = (a[0] + b[0]) / 2;
            if (Math.abs(a[1] - b[1]) < 5) { seg(c, a[0], a[1], b[0], a[1], k); continue; } // as good as in line
            if (Math.abs(a[0] - b[0]) < 5) { seg(c, a[0], a[1], a[0], b[1], k); continue; }
            seg(c, a[0], a[1], m, a[1], k);
            seg(c, m, a[1], m, b[1], k);
            seg(c, m, b[1], b[0], b[1], k);
        }
        int missing = 0;
        for (Live.Dev d : live.devices.values()) {
            int[] p = at.get(d.tag());
            if (p[1] + 24 > y + h) { missing++; continue; } // no room
            symbol(c, d, p[0], p[1], d.tag().equals(chosen));
        }
        if (missing > 0) {
            String more = cut(c, missing + " more: bigger screen", w - 4);
            c.rect(x + 1, y + h - 11, x + 5 + c.width(more), y + h, PANEL);
            c.text(more, x + 3, y + h - 9, AMBER);
        }
        if (live.devices.isEmpty()) {
            centre(c, "No devices yet", x + w / 2, y + h / 2 - 10, TEXT);
            if (w > 200) centre(c, "Sneak + click pumps, tanks and gauges with empty hands", x + w / 2, y + h / 2 + 4, DIM);
        }
    }

    private static void seg(Canvas c, int x0, int y0, int x1, int y1, int k) { c.rect(Math.min(x0, x1) - 1, Math.min(y0, y1) - 1, Math.max(x0, x1) + 2, Math.max(y0, y1) + 2, k); }

    private static void symbol(Canvas c, Live.Dev d, int x, int y, boolean chosen) {
        int k = colour(d);
        if (chosen) c.rect(x - 26, y - 20, x + 27, y + 23, 0xFF2A3E4A);
        switch (d.kind()) {
            case TANK -> {
                box(c, x - 13, y - 9, x + 14, y + 12, PANEL, d.old() ? DIM : TEXT);
                int full = (int) Math.round(Math.clamp(d.main(), 0, 100) * 19 / 100);
                c.rect(x - 12, y + 11 - full, x + 13, y + 11, d.old() ? LINE : 0xFF96582F);
                centre(c, Math.round(d.main()) + "%", x, y - 2, TEXT);
                centre(c, d.tag(), x, y - 19, DIM);
                return;
            }
            case MOTOR, PUMP -> {
                // round, as far as pixels go
                c.rect(x - 6, y - 9, x + 7, y + 10, k);
                c.rect(x - 9, y - 6, x + 10, y + 7, k);
                c.rect(x - 8, y - 8, x + 9, y + 9, k);
                c.rect(x - 7, y - 6, x + 8, y + 7, PANEL);
                c.rect(x - 5, y - 7, x + 6, y + 8, PANEL);
                if (d.kind() == Kind.MOTOR) c.text("M", x - 2, y - 3, k);
                else for (int i = 0; i < 8; i++) c.rect(x - 3 + i, y - 5 + i / 2 + i / 4, x - 2 + i, y + 6 - i / 2 - i / 4, k);
            }
            case FLARE -> {
                c.rect(x - 1, y - 1, x + 2, y + 11, TEXT);
                int f = d.main() > 0 ? AMBER : LINE;
                c.rect(x - 3, y - 5, x + 4, y, f);
                c.rect(x - 2, y - 9, x + 3, y, f);
            }
            case UNIT -> unit(c, d, x, y, k);
            case LINE, TAP, VALVE, METER -> {
                for (int i = 0; i < 9; i++) {
                    int half = Math.max(1, 6 - Math.abs(i < 5 ? i : 9 - i) * 6 / 5 + (i == 4 ? 0 : 0));
                    c.rect(x - 9 + i, y - half, x - 8 + i, y + half + 1, k);
                    c.rect(x + 9 - i, y - half, x + 10 - i, y + half + 1, k);
                }
            }
            default -> {
                String s = d.text();
                int w = Math.max(c.width(s), c.width(d.tag())) / 2 + 3;
                box(c, x - w, y - 11, x + w + 1, y + 11, PANEL, d.old() ? DIM : LINE);
                centre(c, d.tag(), x, y - 9, DIM);
                centre(c, s, x, y + 1, d.old() ? DIM : GREEN);
                return;
            }
        }
        centre(c, d.tag(), x, y - 19, DIM);
        centre(c, d.text(), x, y + 13, k);
    }

    /** What the big units look like from far away, told apart by how their tag starts. */
    private static void unit(Canvas c, Live.Dev d, int x, int y, int k) {
        if (d.get("trip") != 0) k = blink() ? RED : AMBER;
        String t = d.tag();
        if (t.startsWith("CT")) { // two cells with their fans
            for (int i = -1; i < 1; i++) { box(c, x + i * 11, y - 5, x + i * 11 + 11, y + 11, PANEL, k); c.rect(x + i * 11 + 2, y - 8, x + i * 11 + 9, y - 6, k); }
            c.rect(x - 9, y + 5, x + 10, y + 9, BLUE);
        } else if (t.startsWith("CF")) { // the box, its stack and the fire
            box(c, x - 10, y - 2, x + 11, y + 11, PANEL, k);
            c.rect(x - 2, y - 11, x + 3, y - 2, k);
            for (int i = -1; i < 2; i++) c.rect(x + i * 6 - 1, y + 9 - (int) (d.get("heat") / 15), x + i * 6 + 2, y + 10, d.get("heat") > 0 ? AMBER : LINE);
        } else if (t.startsWith("CH") || t.startsWith("HX")) { // lying vessels
            box(c, x - 12, y - 7, x + 13, y + 1, PANEL, k);
            box(c, x - 12, y + 2, x + 13, y + 10, PANEL, k);
            c.rect(x - 9, y - 4, x + 10, y - 2, BLUE);
        } else { // a tower with its trays
            box(c, x - 5, y - 11, x + 6, y + 11, PANEL, k);
            for (int i = 0; i < 4; i++) c.rect(x - 3 + i % 2 * 2, y - 7 + i * 4, x + 3 + i % 2 * 2 - 1, y - 6 + i * 4, d.on() ? GREEN : LINE);
        }
    }

    static void box(Canvas c, int x0, int y0, int x1, int y1, int in, int edge) {
        c.rect(x0, y0, x1, y1, edge);
        c.rect(x0 + 1, y0 + 1, x1 - 1, y1 - 1, in);
    }

    static void trends(Canvas c, int x, int y, int w, int h, Live live) { trends(c, x, y, w, h, live, null); }

    static void trends(Canvas c, int x, int y, int w, int h, Live live, @javax.annotation.Nullable java.util.Set<String> only) {
        int foot = 12, bottom = y + h - foot, high = h - foot - 6;
        for (int i = 0; i <= 4; i++) c.rect(x + 4, bottom - high * i / 4, x + w - 4, bottom - high * i / 4 + 1, 0xFF1E2C34);
        int pen = 0, tx = x + 5;
        for (Live.Dev d : live.devices.values()) {
            int[] past = d.data().getIntArray("Past");
            if (past.length < 2 || only != null && !only.contains(d.tag()) || only == null && pen >= PENS.length) continue;
            int k = PENS[pen++ % PENS.length], room = w - 10, last = Integer.MIN_VALUE;
            double most = d.kind().span * 10;
            for (int p : past) most = Math.max(most, p);
            for (int i = 0; i < past.length; i++) {
                if (past[i] < 0) { last = Integer.MIN_VALUE; continue; }
                int x0 = x + 5 + room * i / past.length, x1 = Math.max(x0 + 1, x + 5 + room * (i + 1) / past.length), py = bottom - 1 - (int) (past[i] * (high - 1) / most);
                if (last != Integer.MIN_VALUE && Math.abs(last - py) > 1) c.rect(x0, Math.min(last, py), x0 + 1, Math.max(last, py) + 1, k);
                c.rect(x0, py, x1, py + 1, k);
                last = py;
            }
            String s = d.tag() + " " + d.text();
            if (tx + c.width(s) < x + w - 2) c.text(s, tx, bottom + 3, k);
            tx += c.width(s) + 8;
        }
        if (pen == 0) centre(c, "Nothing to show yet", x + w / 2, y + h / 2 - 8, DIM);
    }

    static final int[] PRIORITY = {BLUE, AMBER, RED};

    static void alarms(Canvas c, int x, int y, int w, int h, CompoundTag v, boolean page) {
        ListTag all = v.getList("Alarms", Tag.TAG_COMPOUND);
        if (!page) c.rect(x, y, x + w, y + h, PANEL);
        if (all.isEmpty()) {
            if (page) centre(c, "No alarms", x + w / 2, y + h / 2 - 8, GREEN);
            else c.text("No alarms", x + 5, y + 8, DIM);
            return;
        }
        for (int i = 0; i < all.size() && 2 + i * 11 + 9 <= h; i++) {
            CompoundTag a = all.getCompound(i);
            int k = PRIORITY[Math.clamp(a.getByte("P"), 0, 2)], ly = y + 2 + i * 11;
            boolean on = a.getBoolean("On"), seen = a.getBoolean("Seen");
            if (seen || blink()) c.rect(x + 3, ly, x + 6, ly + 8, on ? k : LINE);
            c.text(cut(c, a.getString("Text"), w - 14), x + 9, ly, on ? k : DIM);
        }
    }

    static void overview(Canvas c, int x, int y, int w, int h, Live live) {
        int cols = Math.max(1, w / 118), i = 0;
        for (Live.Dev d : live.devices.values()) {
            int cw = w / cols, cx = x + (i % cols) * cw, cy = y + 2 + (i / cols) * 11;
            if (cy + 10 > y + h) break;
            c.text(d.tag(), cx + 4, cy, TEXT);
            String s = d.text();
            c.text(s, cx + cw - 6 - c.width(s), cy, colour(d));
            i++;
        }
    }

    private Lcd() {}
}
