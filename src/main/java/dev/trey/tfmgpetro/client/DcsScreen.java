package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.dcs.DcsNet;
import dev.trey.tfmgpetro.dcs.Live;
import dev.trey.tfmgpetro.dcs.Script;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The window of the control system. */
final class DcsScreen extends Screen {
    enum Tab { START, PLANT, FARM, POWER, TRENDS, ALARMS, BLOCKS, SCRIPT, LOG, SETUP }

    private static final int SIDE = 128;
    private static Tab tab = Tab.PLANT;
    private DcsNet.View view;
    private Live live;
    private int x, y, w, h, age;
    /** The program as it is being written; null until it was asked for. */
    private String draft;
    private boolean changed;
    private String message = "";
    private boolean good;
    private List<String> dry = List.of();
    private int scroll, sideScroll;
    // plant page
    private String chosen, pipeFrom;
    private boolean drawing, dragging, moved;
    /** The rule that is being clicked together, which of its devices is being picked on the plan (1 what to watch, 2 what to switch), and whose group is being changed. */
    private dev.trey.tfmgpetro.dcs.Quick quick;
    private int picking;
    private String grouping;
    /** The part of the plant that is shown, empty for all of it. */
    private String area = "";
    private EditBox field;
    private String setting = "";
    private final Set<String> pens = new HashSet<>();
    // farm page: what the new route is made of, and the route that is picked
    private final String[] pick = {"", "", "", ""};
    private int route = -1, listAt;
    // block page
    private Script script = new Script();
    private final ArrayDeque<String> undo = new ArrayDeque<>();
    private Script.Node editing, carried;
    private int editingField;
    private Row pressed;
    private double pressX, pressY;
    private String openTag;
    private MultiLineEditBox page;

    private DcsScreen(DcsNet.View v) {
        super(Component.literal(v.data().getString("Name")));
        view = v;
        live = new Live(v.data());
        if (may() && v.data().getBoolean("NeedsName")) tab = Tab.SETUP;
        else if (live.devices.isEmpty()) tab = Tab.START;
    }

    static void show(DcsNet.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (v.what() == DcsNet.OPEN) mc.setScreen(new DcsScreen(v));
        else if (mc.screen instanceof DcsScreen s && s.view.at().equals(v.at())) s.fresh(v);
    }

    /** For the screenshot test. */
    static void turn(String to) {
        String[] a = to.split(":");
        if (Minecraft.getInstance().screen instanceof DcsScreen s) {
            s.go(Tab.valueOf(a[0]));
            if (a.length > 1 && s.tab == Tab.FARM) { s.route = 0; s.rebuildWidgets(); } else if (a.length > 1) s.choose(a[1]);
        }
    }

    /** For the screenshot test: the mouse goes from the "announce" tool to the third row, then a field is filled in from the tag list. */
    static void hand(int step) {
        if (!(Minecraft.getInstance().screen instanceof DcsScreen s)) return;
        int k = Script.Kind.ANNOUNCE.ordinal();
        double tx = s.x + 20, ty = s.rowsY() + k * s.pitch() + 4, rx = s.rowsX() + 60, ry = s.rowsY() + 4 * ROW + 2;
        if (step == 0) {
            s.mouseClicked(tx, ty, 0);
            s.mouseDragged(rx, ry, 0, rx - tx, ry - ty);
            s.mouseReleased(rx, ry, 0);
            s.mouseClicked(tx, s.rowsY() + Script.Kind.SET.ordinal() * s.pitch() + 4, 0);
            s.mouseReleased(rx, ry + ROW, 0);
            s.edit(s.rows().get(5).node, 0);
            s.openTag = "TP-1";
            List<String[]> l = s.tagList();
            for (int i = 0; i < l.size(); i++) if (l.get(i)[2].equals("TP-1.amount")) s.clickTag(i);
        } else if (step == 1) {
            s.endEdit();
            s.rebuildWidgets();
            s.send("dry", s.draft);
        }
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps blocks now:\n{}", s.draft.lines().limit(9).collect(java.util.stream.Collectors.joining("\n")));
    }

    private void fresh(DcsNet.View v) {
        view = v;
        CompoundTag d = v.data();
        live = new Live(d);
        if (d.contains("Message")) say(d.getString("Message"), false);
        if (d.contains("Good")) say(d.getString("Good"), true);
        if (d.contains("Dry")) {
            dry = strings(d, "Dry");
            sideScroll = 0;
        }
        if (d.contains("Text")) mark = DcsNet.mark(d.getString("Text"));
        if (d.contains("Text") && (draft == null || !changed || d.contains("Good"))) {
            draft = d.getString("Text");
            changed = false;
            parse();
            if (tab == Tab.SCRIPT) rebuildWidgets();
        }
        if (chosen != null && !live.devices.containsKey(chosen)) choose(null);
        else if (tab == Tab.PLANT && chosen == null && !dragging && !sequencesShown.equals(shownSequences())) rebuildWidgets();
    }

    private void say(String s, boolean ok) {
        message = s;
        good = ok;
    }

    private static List<String> strings(CompoundTag t, String key) { return t.getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString).toList(); }

    private void send(String verb, String... args) { PacketDistributor.sendToServer(new DcsNet.Act(view.at(), verb, List.of(args))); }
    private boolean may() { return view.data().getBoolean("May"); }

    private void go(Tab t) {
        tab = t;
        scroll = sideScroll = 0;
        message = "";
        editing = carried = null;
        quick = null;
        grouping = null;
        picking = 0;
        dry = List.of();
        if (t == Tab.BLOCKS) parse();
        rebuildWidgets();
    }

    private void choose(String tag) {
        chosen = tag;
        setting = "";
        rebuildWidgets();
    }

    // ---- layout

    @Override
    protected void init() {
        w = Math.min(width - 8, 620);
        h = Math.min(height - 8, 340);
        x = (width - w) / 2;
        y = (height - h) / 2;
        page = null;
        field = null;
        if (draft == null) send("text");
        int side = x + w - SIDE + 4, sw = SIDE - 8, foot = y + h - 20;
        switch (tab) {
            case START -> button("Write a program", side, foot, sw, () -> { go(Tab.BLOCKS); write(); }).active = may() && !live.devices.isEmpty();
            case PLANT -> {
                if (quick != null) quickButtons(side, sw, foot);
                else if (grouping != null) groupButtons(side, sw, foot);
                else if (chosen != null && live.devices.get(chosen) != null) device(side, sw);
                else {
                    ListTag seq = view.data().getList("Sequences", Tag.TAG_COMPOUND);
                    int room = Math.max(0, (foot - 44 - (y + 112)) / 20), n = Math.min(seq.size(), room);
                    for (int i = 0; i < n; i++) {
                        CompoundTag q = seq.getCompound(i);
                        String name = q.getString("Name");
                        boolean runs = q.contains("At");
                        button((runs ? "\u00a7e" + q.getInt("At") + "/" + q.getInt("Of") + " " : "\u00a7a> \u00a7r") + name, side, foot - 44 - (n - 1 - i) * 20, sw, () -> { send("seq", name, runs ? "0" : "1"); later(); }).active = may();
                    }
                    sequencesShown = shownSequences();
                    button(drawing ? "Done drawing" : "Draw pipes", side, foot - 22, sw, () -> { drawing = !drawing; pipeFrom = null; rebuildWidgets(); }).active = may();
                    if (view.data().contains("Tripped")) button("Reset stop", side, foot, sw, () -> send("reset")).active = may();
                    else button("EMERGENCY STOP", side, foot, sw, () -> send("stop")).active = may();
                }
            }
            case FARM -> farmButtons(side, sw, foot);
            case POWER -> {
                boolean on = view.data().getCompound("Saver").getBoolean("On");
                button(on ? "Slowing down: ON" : "Slowing down: OFF", side, foot, sw, () -> { send("saver", on ? "0" : "1"); later(); }).active = may();
            }
            case ALARMS -> {
                field = addRenderableWidget(new EditBox(font, side, foot - 44, sw, 16, Component.empty()));
                field.setMaxLength(120);
                field.setHint(Component.literal("Say something"));
                button("Announce", side, foot - 24, sw, () -> { if (!field.getValue().isBlank()) send("say", field.getValue()); field.setValue(""); }).active = may();
                button("Acknowledge all", side, foot, sw, () -> send("ack")).active = may();
            }
            case BLOCKS, SCRIPT -> {
                int b = (sw - 4) / 2;
                button("Save", side, foot - 22, b, () -> save(false)).active = may();
                button("Run", side + b + 4, foot - 22, b, () -> save(true)).active = may();
                button("Dry run", side, foot, b, () -> { if (draft != null) send("dry", draft); }).active = may();
                button(tab == Tab.SCRIPT ? "Copy" : "Undo", side + b + 4, foot, b, () -> { if (tab == Tab.SCRIPT) { minecraft.keyboardHandler.setClipboard(draft == null ? "" : draft); say("Copied", true); } else back(); });
                button("Write it for me", side, foot - 44, sw, this::write).active = may();
                if (tab == Tab.SCRIPT) {
                    page = new MultiLineEditBox(font, x + 4, y + 18, w - SIDE - 8, h - 34, Component.literal("rule \"...\""), Component.empty());
                    page.setCharacterLimit(Script.MOST_CHARS);
                    page.setValue(draft == null ? "" : draft);
                    page.setValueListener(s -> {
                        if (s.equals(draft)) return;
                        draft = s;
                        changed = true;
                        check();
                    });
                    addRenderableWidget(page);
                    check();
                } else if (editing != null) {
                    field = addRenderableWidget(new EditBox(font, x + 4, y + h - 20, w - SIDE - 8, 16, Component.empty()));
                    field.setMaxLength(300);
                    field.setValue(editing.args[editingField]);
                    // The field may outlive the editing by a moment, and still get a click or a key.
                    Script.Node of = editing;
                    int n = editingField;
                    field.setResponder(s -> of.args[n] = clean(of, n, s));
                    setInitialFocus(field);
                }
            }
            case SETUP -> {
                field = addRenderableWidget(new EditBox(font, x + 8, y + 62, 150, 16, Component.empty()));
                field.setMaxLength(24);
                boolean first = may() && view.data().getBoolean("NeedsName");
                if (first) {
                    field.setHint(Component.literal("Enter a plant name"));
                    setInitialFocus(field);
                }
                button(first ? "Name plant" : "Rename plant", x + 164, y + 60, 90, () -> {
                    if (field.getValue().isBlank()) return;
                    send("name", field.getValue());
                    field.setValue("");
                    if (first) go(Tab.START);
                }).active = may();
                button("Add / take off player", x + 258, y + 60, Math.min(120, w - 264), () -> send("member", field.getValue())).active = may();
                boolean on = view.data().getBoolean("Linked");
                button(on ? "Live link: ON" : "Live link: OFF", x + 8, y + 82, 100, () -> { send("linked", on ? "0" : "1"); later(); }).active = may();
            }
            default -> {}
        }
    }

    private CompoundTag farm() { return view.data().getCompound("Farm"); }
    private ListTag routes() { return farm().getList("Routes", Tag.TAG_COMPOUND); }

    /** Tags that fit a place of a route: from, through, pipeline, to. */
    private List<String> fits(int i) {
        List<String> l = new ArrayList<>(live.devices.values().stream().filter(d -> i == 0 || i == 3 ? d.kind() == dev.trey.tfmgpetro.dcs.Kind.TANK : i == 2 ? d.kind() == dev.trey.tfmgpetro.dcs.Kind.LINE
                : List.of("VALVE", "METER", "TAP", "PUMP", "LINE").contains(d.kind().name())).map(Live.Dev::tag).toList());
        if (i == 2) l.addFirst("");
        return l;
    }

    private void farmButtons(int side, int sw, int foot) {
        int at = y + 34;
        if (route >= routes().size()) route = -1;
        if (route < 0) {
            String[] names = {"From", "Through", "Pipeline", "To"};
            for (int i = 0; i < 4; i++) {
                int n = i;
                List<String> l = fits(i);
                if (!l.contains(pick[i])) pick[i] = l.isEmpty() ? "" : l.get(i == 3 && l.size() > 1 ? 1 : 0);
                button(names[i] + ": " + (pick[i].isEmpty() ? i == 2 ? "none" : "-" : pick[i]), side, at + i * 20, sw, () -> { int k = l.indexOf(pick[n]); if (!l.isEmpty()) pick[n] = l.get((k + (hasShiftDown() ? l.size() - 1 : 1)) % l.size()); rebuildWidgets(); }).active = !l.isEmpty();
            }
            button("Add route", side, at + 84, sw, () -> { send("route", pick); later(); }).active = may() && !pick[0].isEmpty() && !pick[1].isEmpty() && !pick[3].isEmpty();
            return;
        }
        CompoundTag r = routes().getCompound(route);
        java.util.function.BiConsumer<String, String> tell = (what, n) -> { send("farm", String.valueOf(route), what, n, r.getString("From"), r.getString("To")); later(); };
        String[][] set = {{"send", ""}, {"full", r.getInt("Full") + ""}, {"keep", r.getInt("Keep") + ""}, {"lot", r.getInt("Lot") + ""}};
        for (int i = 0; i < set.length; i++) {
            String what = set[i][0];
            EditBox e = addRenderableWidget(new EditBox(font, side + 44, at + i * 20 + 1, 40, 16, Component.literal(what)));
            e.setMaxLength(6);
            e.setFilter(s -> s.matches("[0-9]*"));
            e.setValue(set[i][1]);
            button(i == 0 ? "Send" : "Set", side + 88, at + i * 20, sw - 88, () -> { if (!e.getValue().isEmpty()) tell.accept(what, e.getValue()); }).active = may();
        }
        boolean auto = r.getBoolean("Auto");
        button(auto ? "AUTO (to by hand)" : "By hand (to AUTO)", side, at + 84, sw, () -> tell.accept("auto", auto ? "0" : "1")).active = may();
        int b = (sw - 4) / 2;
        button("Stop", side, foot - 22, sw, () -> tell.accept("stop", "0")).active = may();
        button("Remove", side, foot, b, () -> { tell.accept("drop", "0"); route = -1; }).active = may();
        button("Back", side + b + 4, foot, b, () -> { route = -1; rebuildWidgets(); });
    }

    /** The buttons are made anew when a step is done. */
    private String sequencesShown = "";
    private String shownSequences() {
        StringBuilder b = new StringBuilder();
        for (Tag t : view.data().getList("Sequences", Tag.TAG_COMPOUND)) b.append(((CompoundTag) t).getString("Name")).append(((CompoundTag) t).getInt("At")).append(';');
        return b.toString();
    }

    private Button button(String s, int bx, int by, int bw, Runnable r) { return addRenderableWidget(Button.builder(Component.literal(s), b -> r.run()).bounds(bx, by, bw, 18).build()); }

    /** Everything about one device on the right. */
    private void device(int side, int sw) {
        Live.Dev d = live.devices.get(chosen);
        int foot = y + h - 20, b = (sw - 4) / 2;
        button("Unlink", side, foot, b, () -> { send("drop", chosen); choose(null); }).active = may();
        button("Back", side + b + 4, foot, b, () -> choose(null));
        int at = foot - 22;
        button("Make a rule", side, at, b + 14, () -> { quick = new dev.trey.tfmgpetro.dcs.Quick(d.tag(), d.kind(), d.main()); picking = d.kind() == dev.trey.tfmgpetro.dcs.Kind.SIREN ? 0 : 2; rebuildWidgets(); }).active = may() && !d.kind().reads.isEmpty();
        button("Group", side + b + 18, at, b - 14, () -> { grouping = chosen; rebuildWidgets(); }).active = may();
        at -= 22;
        if (d.data().getBoolean("Used")) {
            boolean auto = d.data().getBoolean("Auto");
            button(auto ? "AUTO (to manual)" : "MANUAL (to auto)", side, at, sw, () -> { send("auto", chosen, auto ? "0" : "1"); later(); }).active = may();
            at -= 22;
        }
        if (d.stops()) {
            button("Start", side, at, b, () -> send("set", chosen, "on", "1")).active = may();
            button("Stop", side + b + 4, at, b, () -> send("set", chosen, "on", "0")).active = may();
            at -= 22;
        }
        if (d.kind().sets.contains("on1")) {
            for (int i = 1; i <= 4; i++) {
                String p = "on" + i;
                boolean is = d.get(p) != 0;
                button((is ? "\u00a7a" : "\u00a7c") + i, side + (i - 1) * (sw + 2) / 4, at, (sw - 6) / 4, () -> { send("set", chosen, p, is ? "0" : "1"); later(); }).active = may();
            }
            at -= 22;
        }
        for (String p : d.kind().sets) {
            if (p.startsWith("on")) continue;
            EditBox e = addRenderableWidget(new EditBox(font, side + 44, at + 1, 40, 16, Component.literal(p)));
            e.setMaxLength(7);
            e.setFilter(s -> s.matches("-?[0-9]*"));
            e.setValue(Live.show(d.get(p)));
            button("Set", side + 88, at, sw - 88, () -> { if (!e.getValue().isEmpty()) send("set", chosen, p, e.getValue()); }).active = may();
            at -= 22;
        }
    }

    // ---- a rule by clicking

    private int cardX() { return x + 14; }
    private EditBox box(String v, int bx, int by, int bw, String allowed, java.util.function.Consumer<String> to) {
        EditBox e = addRenderableWidget(new EditBox(font, bx, by, bw, 16, Component.empty()));
        e.setMaxLength(16);
        e.setFilter(s -> s.matches(allowed));
        e.setValue(v);
        e.setResponder(to);
        return e;
    }
    private void again(Runnable r) { r.run(); rebuildWidgets(); }

    private void quickButtons(int side, int sw, int foot) {
        var all = live.kinds();
        button("Cancel", side, foot, sw, () -> { quick = null; picking = 0; rebuildWidgets(); });
        if (picking > 0) return;
        String no = quick.wrong(all);
        button("Add rule and run", side, foot - 22, sw, () -> {
            if (draft == null) return;
            String now = (draft.isBlank() ? "" : draft.stripTrailing() + "\n\n") + quick.text(live.kinds(), draft);
            undo.push(draft);
            draft = now;
            changed = true;
            save(true);
            quick = null;
            rebuildWidgets();
        }).active = may() && no.isEmpty() && draft != null;
        int cx = cardX(), cy = y + 40, high = 24;
        var k = all.get(quick.when);
        button(quick.when, cx + 34, cy, 60, () -> again(() -> picking = 1));
        if (k != null) button(quick.prop, cx + 98, cy, 60, () -> again(() -> quick.prop = k.reads.get((k.reads.indexOf(quick.prop) + 1) % k.reads.size())));
        button(quick.above ? "is above" : "is below", cx + 162, cy, 60, () -> again(() -> { quick.above = !quick.above; String s = quick.value; quick.value = quick.until; quick.until = s; }));
        box(quick.value, cx + 226, cy + 1, 44, "-?[0-9]*", s -> { quick.value = s; checkQuick(); });
        box(quick.secs, cx + 34, cy + high + 1, 30, "[0-9]*", s -> quick.secs = s);
        cy += 2 * high;
        button(quick.then.isEmpty() ? "choose.." : quick.then, cx + 34, cy, 60, () -> again(() -> picking = 2));
        if (!quick.way(all).isEmpty()) button(quick.way(all), cx + 98, cy, 60, () -> again(() -> quick.way++));
        if (quick.number(all)) box(quick.amount, cx + 162, cy + 1, 44, "-?[0-9]*", s -> { quick.amount = s; checkQuick(); });
        cy += high;
        button(quick.back ? "[x]" : "[  ]", cx, cy, 26, () -> again(() -> quick.back = !quick.back));
        if (quick.back) box(quick.until, cx + 226, cy + 1, 44, "-?[0-9]*", s -> { quick.until = s; checkQuick(); });
        button(quick.alarm ? "[x]" : "[  ]", cx, cy + high, 26, () -> again(() -> quick.alarm = !quick.alarm));
    }
    /** The button wakes up as soon as the last number is there. */
    private void checkQuick() { boolean ok = quick.wrong(live.kinds()).isEmpty() && may() && draft != null; for (var w : children()) if (w instanceof Button b && b.getMessage().getString().equals("Add rule and run")) b.active = ok; }

    private void quickCard(GuiGraphics g, Lcd.Canvas c) {
        int cx = cardX(), cy = y + 45, high = 24;
        var all = live.kinds();
        g.drawString(font, "A new rule", cx, y + 25, Lcd.AMBER, false);
        g.drawString(font, "When", cx, cy, Lcd.TEXT, false);
        g.drawString(font, "now " + live.now(quick.when + "." + quick.prop, false), cx + 276, cy, Lcd.DIM, false);
        g.drawString(font, "for", cx, cy + high, Lcd.TEXT, false);
        g.drawString(font, "seconds on end (0: at once)", cx + 70, cy + high, Lcd.DIM, false);
        g.drawString(font, "then", cx, cy + 2 * high, Lcd.TEXT, false);
        boolean off = quick.number(all) || quick.way(all).equals("on");
        g.drawString(font, "and " + (quick.then.isEmpty() ? "back" : quick.then + (off ? " off" : " on")) + " again when it is " + (quick.above ? "below" : "above"), cx + 32, cy + 3 * high, quick.back ? Lcd.TEXT : Lcd.DIM, false);
        g.drawString(font, "and an alarm", cx + 32, cy + 4 * high, quick.alarm ? Lcd.TEXT : Lcd.DIM, false);
        String no = quick.wrong(all);
        if (!no.isEmpty()) { g.drawString(font, no, cx, cy + 5 * high, Lcd.AMBER, false); return; }
        String[] lines = quick.text(all, draft == null ? "" : draft).split("\n");
        for (int i = 0; i < lines.length && cy + 5 * high + i * 10 < y + h - 10; i++) g.drawString(font, lines[i], cx + 4, cy + 5 * high + i * 10, Lcd.DIM, false);
    }

    private void groupButtons(int side, int sw, int foot) {
        button("Cancel", side, foot, sw, () -> { grouping = null; rebuildWidgets(); });
        java.util.function.Consumer<String> to = s -> { send("area", grouping, s); area = ""; grouping = null; later(); rebuildWidgets(); };
        EditBox e = box("", cardX(), y + 57, 100, "[A-Za-z0-9 _-]*", s -> {});
        button("New group", cardX() + 106, y + 56, 74, () -> { if (!e.getValue().isBlank()) to.accept(e.getValue()); });
        List<String> l = new ArrayList<>(live.areas());
        l.add("");
        for (int i = 0; i < l.size() && y + 82 + i / 3 * 22 < y + h - 24; i++) { String s = l.get(i); button(s.isEmpty() ? "no group" : s, cardX() + i % 3 * 104, y + 82 + i / 3 * 22, 100, () -> to.accept(s)); }
    }

    /** The parts of the plant, over the plan. @return the one under the mouse, null for none */
    private String areas(GuiGraphics g, double mx, double my) {
        List<String> l = new ArrayList<>(live.areas());
        if (l.isEmpty()) return null;
        l.addFirst("");
        int cx = x + 5;
        for (String s : l) {
            String t = s.isEmpty() ? "ALL" : s;
            int tw = font.width(t) + 8;
            if (cx + tw > x + w - SIDE - 2) break;
            if (g != null) { g.fill(cx, y + 20, cx + tw, y + 32, s.equals(area) ? Lcd.AMBER : Lcd.LINE); g.drawString(font, t, cx + 4, y + 22, s.equals(area) ? Lcd.BG : Lcd.TEXT, false); }
            if (mx >= cx && mx < cx + tw && my >= y + 20 && my < y + 32) return s;
            cx += tw + 3;
        }
        return null;
    }
    private int planY() { return y + 18 + (live.areas().isEmpty() ? 0 : 15); }
    private int planH() { return y + h - 16 - planY(); }
    private Live shown() { if (!area.isEmpty() && !live.areas().contains(area)) area = ""; return live.only(area); }

    /** The button says something else once the answer is here. */
    private void later() { rebuildAt = age + 6; }
    private int rebuildAt = -1;

    @Override
    public void tick() {
        if (++age % 10 == 0) send("poll");
        if (age == rebuildAt) rebuildWidgets();
    }

    // ---- program

    /** Adds a start-up, a shutdown and alarms for what is linked. Nothing runs until it is saved. */
    private void write() {
        java.util.Map<String, dev.trey.tfmgpetro.dcs.Kind> all = new java.util.TreeMap<>();
        live.devices.forEach((t, d) -> all.put(t, d.kind()));
        String more = dev.trey.tfmgpetro.dcs.Writer.write(all, draft == null ? "" : draft);
        if (more.isEmpty()) { say(all.isEmpty() ? "Link some devices first" : "Nothing to add", false); return; }
        String now = (draft == null || draft.isBlank() ? "" : draft.stripTrailing() + "\n\n") + more + "\n";
        if (now.length() > Script.MOST_CHARS) { say("That would be too long", false); return; }
        if (draft != null) undo.push(draft);
        draft = now;
        changed = true;
        parse();
        rebuildWidgets();
        say("Added. Look it over, then press Run", true);
    }

    private void parse() {
        if (draft == null) return;
        try {
            script = Script.parse(draft);
            check();
        } catch (Script.Wrong e) {
            script = null;
            say("Line " + e.line + ": " + e.getMessage() + ". Put it right on the SCRIPT page first", false);
        }
    }

    private int wrongLine;

    private void check() {
        wrongLine = 0;
        if (draft == null) return;
        try {
            Script.parse(draft).check(live);
            if (!good) message = "";
        } catch (Script.Wrong e) {
            wrongLine = e.line;
            say("Line " + e.line + ": " + e.getMessage(), false);
        }
    }

    /** The program of the plant this draft began with. */
    private String mark = "";

    private void save(boolean run) { if (draft != null) send("save", draft, run ? "1" : "0", mark); }

    /** After every change to the blocks. */
    private void blocksChanged(String before) {
        undo.push(before);
        while (undo.size() > 50) undo.removeLast();
        draft = script.text();
        changed = true;
        good = false;
        // Numbers the lines anew, so a mistake lights up at the right block.
        number();
        check();
    }

    private void number() {
        int[] n = {0};
        String[] lines = draft.split("\n", -1);
        for (Script.Node t : script.top) {
            while (n[0] < lines.length && lines[n[0]].isBlank()) n[0]++;
            number(t, n);
        }
    }

    private static void number(Script.Node t, int[] n) {
        t.line = ++n[0];
        if (!t.kind.opens) return;
        for (Script.Node b : t.body) number(b, n);
        if (t.other != null) {
            n[0]++;
            for (Script.Node b : t.other) number(b, n);
        }
        n[0]++;
    }

    private void back() {
        if (undo.isEmpty()) return;
        draft = undo.pop();
        changed = true;
        editing = null;
        parse();
        rebuildWidgets();
    }

    /** Keeps a field in one piece: texts in quotes, one word where one word belongs. */
    private static String clean(Script.Node n, int i, String s) {
        s = s.replace("\n", " ");
        boolean text = switch (n.kind) { case RULE, INTERLOCK, SEQUENCE, START, LOG, ANNOUNCE, SHUTDOWN -> true; case ALARM -> i == 1; default -> false; };
        return text ? "\"" + s.replace("\"", "") + "\"" : s;
    }

    // ---- blocks

    /** @param end 0 the block itself, 1 "else", 2 "end" */
    private record Row(Script.Node node, List<Script.Node> list, int index, int deep, int end) {}

    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        if (script != null) rows(script.top, 0, out);
        return out;
    }

    private static void rows(List<Script.Node> list, int deep, List<Row> out) {
        for (int i = 0; i < list.size(); i++) {
            Script.Node n = list.get(i);
            out.add(new Row(n, list, i, deep, 0));
            if (!n.kind.opens) continue;
            rows(n.body, deep + 1, out);
            if (n.other != null) {
                out.add(new Row(n, list, i, deep, 1));
                rows(n.other, deep + 1, out);
            }
            out.add(new Row(n, list, i, deep, 2));
        }
    }

    private static final int ROW = 15, TOOLS = 74;
    private int rowsX() { return x + 6 + TOOLS; }
    private int rowsY() { return y + 20; }
    private int rowsEnd() { return y + h - (editing != null ? 24 : 16); }

    private static int colour(Script.Kind k) {
        return switch (k) {
            case RULE -> 0xFFB07A2A; case INTERLOCK -> 0xFFA83A30; case SEQUENCE, START -> 0xFF2F8A86; case HOLD, FILL, EMPTY -> 0xFF7A4FB0;
            case WHEN, WHENFOR, EVERY -> 0xFFC09A28; case IF, REPEAT -> 0xFF3A78B8; case SET, RAMP -> 0xFF3C8A50;
            case WAIT, UNTIL -> 0xFF50707C; case ALARM, BLOCK, SHUTDOWN -> 0xFFB04A3C; case LOG, NOTE, ANNOUNCE -> 0xFF5C646A;
        };
    }

    private int width(Script.Node n) {
        int wide = 8;
        String[] parts = n.kind.form.split("\\{}", -1);
        for (int i = 0; i < parts.length; i++) wide += font.width(parts[i]) + (i < n.args.length ? font.width(n.args[i]) + 6 : 0);
        return wide;
    }

    /** @return the field under the mouse, -1 for none */
    private int draw(GuiGraphics g, Script.Node n, int bx, int by, int mx, int my, boolean ghost) {
        int k = colour(n.kind), wide = width(n), hit = -1, cx = bx + 4;
        g.fill(bx, by, bx + wide, by + ROW - 1, ghost ? k & 0xB0FFFFFF : k);
        g.fill(bx, by, bx + wide, by + 1, 0x50FFFFFF);
        if (n.line == wrongLine && wrongLine > 0 && !ghost) g.renderOutline(bx - 1, by - 1, wide + 2, ROW + 1, 0xFFFF5040);
        String[] parts = n.kind.form.split("\\{}", -1);
        for (int i = 0; i < parts.length; i++) {
            g.drawString(font, parts[i], cx, by + 3, 0xFFFFFFFF, false);
            cx += font.width(parts[i]);
            if (i >= n.args.length) continue;
            int fw = font.width(n.args[i]) + 4;
            boolean over = mx >= cx && mx < cx + fw && my >= by && my < by + ROW - 1;
            if (over) hit = i;
            g.fill(cx, by + 1, cx + fw, by + ROW - 2, n == editing && i == editingField ? 0xFFF2F4C0 : over ? 0xFFFFFFFF : 0xFFE2E8EA);
            g.drawString(font, n.args[i], cx + 2, by + 3, 0xFF101418, false);
            cx += fw + 2;
        }
        if (!ghost && (n.kind == Script.Kind.WHEN || n.kind == Script.Kind.WHENFOR || n.kind == Script.Kind.IF || n.kind == Script.Kind.UNTIL)) {
            String now = live.now(n.args[0], true);
            if (!now.isEmpty()) g.drawString(font, "now " + now, bx + wide + 5, by + 3, now.equals("yes") ? Lcd.GREEN : Lcd.DIM, false);
        } else if (!ghost && n.kind == Script.Kind.HOLD) g.drawString(font, "now " + live.now(n.args[0], false), bx + wide + 5, by + 3, Lcd.DIM, false);
        return hit;
    }

    private void blocks(GuiGraphics g, int mx, int my) {
        int px = x + 4, py = rowsY();
        for (Script.Kind k : Script.Kind.values()) {
            boolean over = carried == null && mx >= px && mx < px + TOOLS - 4 && my >= py && my < py + pitch() - 1;
            g.fill(px, py, px + TOOLS - 4, py + pitch() - 1, over ? colour(k) | 0xFF303030 : colour(k));
            g.drawString(font, tool(k), px + 3, py + (pitch() - 8) / 2, 0xFFFFFFFF, false);
            py += pitch();
        }
        if (script == null) return;
        List<Row> rows = rows();
        int top = rowsY(), end = rowsEnd(), rx = rowsX();
        scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() * ROW - (end - top) + ROW));
        g.enableScissor(rx - 2, top, x + w - SIDE, end);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = top + i * ROW - scroll, bx = rx + r.deep * 10;
            if (ry + ROW < top || ry > end) continue;
            for (int d = 0; d < r.deep; d++) g.fill(rx + d * 10, ry - 1, rx + d * 10 + 3, ry + ROW - 1, 0xFF40505A);
            if (r.end == 0) draw(g, r.node, bx, ry, my >= top && my < end ? mx : -1, my, false);
            else {
                String s = r.end == 1 ? "else" : r.node.kind == Script.Kind.IF && r.node.other == null ? "end   + else" : "end";
                g.fill(bx, ry, bx + (r.end == 1 ? 40 : 26), ry + (r.end == 1 ? ROW - 1 : ROW - 4), colour(r.node.kind));
                g.drawString(font, s, bx + 4, ry + 2, 0xFFFFFFFF, false);
            }
        }
        if (rows.isEmpty()) g.drawString(font, draft == null ? "Loading" : "Drag a rule in from the left", rx + 6, top + 10, Lcd.DIM, false);
        if (carried != null && mx >= rx - 2 && mx < x + w - SIDE) {
            int i = Math.clamp((my - top + scroll + ROW / 2) / ROW, 0, rows.size());
            g.fill(rx - 2, top + i * ROW - scroll - 2, x + w - SIDE, top + i * ROW - scroll, 0xFFFFFFFF);
        }
        g.disableScissor();
        if (carried != null) draw(g, carried, mx - 6, my - 6, -1, -1, true);
    }

    /** All kinds of blocks have to fit. */
    private int pitch() { return Math.clamp((h - 36) / Script.Kind.values().length, 9, 14); }

    private static String tool(Script.Kind k) {
        return switch (k) { case WHENFOR -> "when .. for"; case UNTIL -> "wait until"; case SHUTDOWN -> "shutdown"; case NOTE -> "# note"; default -> k.name().toLowerCase(Locale.ROOT); };
    }

    private static Script.Node fresh(Script.Kind k) {
        Script.Node n = new Script.Node(k, k.fresh());
        if (k == Script.Kind.RULE || k == Script.Kind.INTERLOCK) n.body.add(new Script.Node(Script.Kind.WHEN, Script.Kind.WHEN.fresh()));
        if (k == Script.Kind.INTERLOCK) n.body.add(new Script.Node(Script.Kind.BLOCK, Script.Kind.BLOCK.fresh()));
        return n;
    }

    private void drop(int my) {
        List<Row> rows = rows();
        int i = Math.clamp((my - rowsY() + scroll + ROW / 2) / ROW, 0, rows.size());
        List<Script.Node> into = script.top;
        int at = script.top.size();
        if (i < rows.size()) {
            Row r = rows.get(i);
            if (r.end == 0) { into = r.list; at = r.index; }
            else if (r.end == 1) { into = r.node.body; at = into.size(); }
            else { into = r.node.other != null ? r.node.other : r.node.body; at = into.size(); }
        }
        if (carried.kind.top && carried.kind != Script.Kind.NOTE && into != script.top) {
            // Whole rules go below the one you let go over.
            at = 0;
            for (int j = 0; j < i; j++) if (rows.get(j).list == script.top) at = rows.get(j).index + 1;
            into = script.top;
        }
        if (!carried.kind.top && into == script.top) {
            // Just below a rule means at its end.
            if (at > 0 && script.top.get(at - 1).kind.opens) { into = script.top.get(at - 1).body; at = into.size(); }
            else { say("That block goes inside a rule or sequence", false); return; }
        }
        into.add(at, carried);
    }

    // ---- mouse

    private Row rowAt(double mx, double my) {
        if (mx < rowsX() - 2 || mx >= x + w - SIDE || my < rowsY() || my >= rowsEnd()) return null;
        int i = (int) (my - rowsY() + scroll) / ROW;
        List<Row> rows = rows();
        return i < rows.size() ? rows.get(i) : null;
    }

    private int fieldAt(Row r, double mx) {
        int cx = rowsX() + r.deep * 10 + 4;
        String[] parts = r.node.kind.form.split("\\{}", -1);
        for (int i = 0; i < r.node.args.length; i++) {
            cx += font.width(parts[i]);
            int fw = font.width(r.node.args[i]) + 4;
            if (mx >= cx && mx < cx + fw) return i;
            cx += fw + 2;
        }
        return -1;
    }

    private void edit(Script.Node n, int f) {
        endEdit();
        editing = n;
        editingField = f;
        editingBefore = draft;
        rebuildWidgets();
        if (field == null) return;
        if (n.args[f].startsWith("\"")) field.setValue(n.args[f].substring(1, Math.max(1, n.args[f].length() - 1)));
        field.moveCursorToEnd(false);
        field.setHighlightPos(0);
        setFocused(field);
    }

    private String editingBefore = "";

    private void endEdit() {
        if (editing == null) return;
        if (editing.args[editingField].isBlank()) editing.args[editingField] = editing.kind.fresh()[editingField];
        editing = null;
        if (!script.text().equals(editingBefore)) blocksChanged(editingBefore);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int tx = tabX();
        if (button == 0 && may() && mx >= x + 4 && mx < tx - 2 && my >= y + 2 && my < y + 15) {
            endEdit();
            go(Tab.SETUP);
            field.setValue(view.data().getBoolean("NeedsName") ? "" : view.data().getString("Name"));
            field.moveCursorToEnd(false);
            field.setHighlightPos(0);
            setFocused(field);
            return true;
        }
        if (my >= y + 2 && my < y + 15) for (Tab t : Tab.values()) {
            int tw = font.width(t.name()) + 7;
            if (mx >= tx && mx < tx + tw) {
                endEdit();
                go(t);
                return true;
            }
            tx += tw + 2;
        }
        if (tab == Tab.START && mx >= x + 4 && mx < x + w - SIDE && my >= listAt) {
            if (StartPage.links(font, live, view.data(), draft, w - SIDE - 8, my - listAt)) { send("nearby"); return true; }
            Tab to = StartPage.at(font, live, view.data(), draft, w - SIDE - 8, my - listAt);
            if (to != null) go(to);
            return true;
        }
        if (mx >= x + 4 && mx < x + w - SIDE && my >= listAt && my < y + h - 12) {
            if (tab == Tab.FARM) {
                int i = (int) (my - listAt + scroll) / FarmPage.ROUTE;
                route = i < routes().size() && i != route ? i : -1;
                rebuildWidgets();
                return true;
            }
            List<Live.Dev> m = FarmPage.motors(live);
            int i = (int) (my - listAt + scroll) / FarmPage.MOTOR;
            if (tab == Tab.POWER && may() && i < m.size()) {
                CompoundTag ranks = view.data().getCompound("Saver").getCompound("Ranks");
                String t = m.get(i).tag();
                send("rank", t, String.valueOf(((ranks.contains(t) ? ranks.getInt(t) : 2) + 1) % 4));
                return true;
            }
        }
        if (tab == Tab.BLOCKS && may()) {
            if (mx >= x + 4 && mx < x + TOOLS && my >= rowsY() && script != null && draft != null) {
                int i = (int) (my - rowsY()) / pitch();
                if (i < Script.Kind.values().length) {
                    endEdit();
                    beforeDrag = draft;
                    carried = fresh(Script.Kind.values()[i]);
                    rebuildWidgets();
                    return true;
                }
            }
            Row r = script == null ? null : rowAt(mx, my);
            if (r != null) {
                if (r.end == 2 && r.node.kind == Script.Kind.IF && r.node.other == null && mx > rowsX() + r.deep * 10 + 26) {
                    String before = draft;
                    r.node.other = new ArrayList<>();
                    blocksChanged(before);
                    return true;
                }
                int f = r.end == 0 ? fieldAt(r, mx) : -1;
                if (button == 1 && r.end == 0) {
                    endEdit();
                    String before = draft;
                    r.list.add(r.index + 1, r.node.copy());
                    blocksChanged(before);
                } else if (f >= 0) edit(r.node, f);
                else if (r.end == 0) {
                    endEdit();
                    pressed = r;
                    pressX = mx;
                    pressY = my;
                    rebuildWidgets();
                }
                return true;
            }
        }
        if ((tab == Tab.BLOCKS || tab == Tab.SCRIPT) && dry.isEmpty() && mx >= x + w - SIDE + 2 && my >= y + 30 && my < y + h - 66) {
            clickTag((int) (my - y - 30 + sideScroll) / 10);
            return true;
        }
        if (!dry.isEmpty() && mx >= x + w - SIDE + 2 && my >= y + 18 && my < y + 30) {
            dry = List.of();
            return true;
        }
        if (super.mouseClicked(mx, my, button)) return true;
        if (tab == Tab.PLANT && picking == 2 && mx >= x + w - SIDE && my < y + 80) { picking = 0; quick.then = ""; quick.alarm = true; rebuildWidgets(); return true; }
        if (tab == Tab.PLANT && mx < x + w - SIDE && my > y + 17) {
            if (quick != null && picking == 0 || grouping != null) return true;
            if (areas(null, mx, my) instanceof String s) { area = s; choose(null); return true; }
            String hit = null;
            for (var e : Lcd.places(shown(), x + 2, planY(), w - SIDE - 2, planH()).entrySet()) if (Math.abs(mx - e.getValue()[0]) < 26 && my > e.getValue()[1] - 20 && my < e.getValue()[1] + 23) hit = e.getKey();
            if (picking > 0) {
                if (hit == null) return true;
                if (picking == 1) { quick.when = hit; quick.prop = live.devices.get(hit).kind().reads.getFirst(); }
                else if (dev.trey.tfmgpetro.dcs.Quick.ways(live.devices.get(hit).kind()).isEmpty()) { say(hit + " can only be read", false); return true; }
                else { quick.then = hit; quick.way = 0; }
                picking = 0;
                message = "";
                rebuildWidgets();
                return true;
            }
            if (drawing && hit != null) {
                if (pipeFrom == null) pipeFrom = hit;
                else {
                    send("pipe", pipeFrom, hit);
                    pipeFrom = null;
                }
                return true;
            }
            moved = false;
            dragging = hit != null;
            pressX = mx;
            pressY = my;
            if (hit == null || !hit.equals(chosen)) choose(hit);
            return true;
        }
        if (tab == Tab.TRENDS && mx >= x + w - SIDE && my >= y + 30) {
            int i = (int) (my - y - 30 + sideScroll) / 10;
            List<String> tags = List.copyOf(live.devices.keySet());
            if (i < tags.size() && !pens.remove(tags.get(i))) pens.add(tags.get(i));
            return true;
        }
        return false;
    }

    private String beforeDrag = "";

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (pressed != null && Math.hypot(mx - pressX, my - pressY) > 4) {
            beforeDrag = draft;
            carried = pressed.node;
            pressed.list.remove(pressed.index);
            pressed = null;
        }
        if (carried != null) return true;
        if (dragging && may() && (moved || Math.hypot(mx - pressX, my - pressY) > 4)) {
            moved = true;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        pressed = null;
        if (carried != null) {
            if (mx >= rowsX() - 2 && mx < x + w - SIDE) drop((int) my); // anywhere else throws it away
            carried = null;
            blocksChanged(beforeDrag);
            return true;
        }
        if (dragging && moved && chosen != null) {
            // On a grid, so that what belongs in one line gets into one line.
            int aw = w - SIDE - 2 - 48, ah = planH() - 46;
            send("place", chosen, String.valueOf(Math.clamp(Math.round((mx - x - 2 - 24) * 40 / aw) * 25, 0, 1000)), String.valueOf(Math.clamp(Math.round((my - planY() - 22) * 20 / ah) * 50, 0, 1000)));
        }
        dragging = moved = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= x + w - SIDE) sideScroll = Math.max(0, sideScroll - (int) (sy * 20));
        else if (tab == Tab.SCRIPT) return super.mouseScrolled(mx, my, sx, sy);
        else scroll = Math.max(0, scroll - (int) (sy * 30));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (tab == Tab.BLOCKS && editing != null && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE)) {
            endEdit();
            rebuildWidgets();
            return true;
        }
        if (tab == Tab.BLOCKS && editing == null && key == GLFW.GLFW_KEY_Z && hasControlDown()) {
            back();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** The list on the right: tags, with their readings under the one that is open. Clicking puts them into the text. */
    private List<String[]> tagList() {
        List<String[]> out = new ArrayList<>();
        for (Live.Dev d : live.devices.values()) {
            out.add(new String[]{d.tag(), d.text(), d.tag()});
            if (d.tag().equals(openTag)) for (String p : d.kind().reads) out.add(new String[]{"  ." + p + (d.kind().sets.contains(p) ? " *" : ""), Live.show(d.get(p)), d.tag() + "." + p});
        }
        return out;
    }

    private void clickTag(int i) {
        List<String[]> l = tagList();
        if (i < 0 || i >= l.size()) return;
        String[] e = l.get(i);
        boolean head = !e[0].startsWith(" ");
        if (head) openTag = e[2].equals(openTag) ? null : e[2];
        if (head && openTag != null) return;
        if (tab == Tab.BLOCKS && field != null) {
            // "TAG" in a new block stands for the one you are about to pick.
            String s = field.getValue();
            int at = s.indexOf("TAG");
            if (at >= 0) {
                int to = at + 3;
                if (e[2].contains(".") && to < s.length() && s.charAt(to) == '.') while (to < s.length() && (s.charAt(to) == '.' || Character.isLetter(s.charAt(to)))) to++;
                field.setValue(s.substring(0, at) + e[2] + s.substring(to));
            } else field.insertText(e[2]);
            setFocused(field);
        } else if (tab == Tab.SCRIPT && page != null) {
            for (char c : e[2].toCharArray()) page.charTyped(c, 0);
        }
    }

    // ---- drawing

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        endEdit();
        super.removed();
    }

    private int tabX() {
        int all = -2;
        for (Tab t : Tab.values()) all += font.width(t.name()) + 9;
        return x + w - 4 - all;
    }

    private boolean naming(double mx, double my) { return may() && my >= y + 2 && my < y + 15 && mx >= x + 2 && mx < Math.min(tabX() - 2, x + 9 + font.width(view.data().getString("Name") + "  " + view.data().getInt("Code"))); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, 0xFF6E4E26);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFFB98A45);
        g.fill(x, y, x + w, y + h, Lcd.BG);
        g.fill(x, y, x + w, y + 17, Lcd.PANEL);
        Lcd.Canvas c = canvas(g);
        int tx = tabX();
        String whole = view.data().getString("Name") + "  " + view.data().getInt("Code"), code = "" + view.data().getInt("Code");
        g.drawString(font, font.width(whole) <= tx - x - 10 ? whole : font.width(code) <= tx - x - 10 ? code : "", x + 5, y + 5, naming(mx, my) ? Lcd.BLUE : Lcd.TEXT, false);
        if (naming(mx, my)) setTooltipForNextRenderPass(Component.literal("Click to give this plant a name"));
        for (Tab t : Tab.values()) {
            int tw = font.width(t.name()) + 7;
            boolean on = t == tab, bell = t == Tab.ALARMS && view.data().getInt("Unseen") > 0 && Lcd.blink();
            g.fill(tx, y + 2, tx + tw, y + 15, on ? Lcd.BLUE : bell ? Lcd.RED : Lcd.LINE);
            g.drawString(font, t.name(), tx + 4, y + 5, on ? Lcd.BG : Lcd.TEXT, false);
            tx += tw + 2;
        }
        int sx = x + w - SIDE;
        boolean side = tab != Tab.LOG && tab != Tab.SETUP;
        if (side) g.fill(sx, y + 17, x + w, y + h, Lcd.PANEL);
        g.enableScissor(x, y + 17, x + w, y + h);
        switch (tab) {
            case START -> {
                listAt = StartPage.draw(g, font, c, live, view.data(), draft, x + 6, y + 21, w - SIDE - 8, mx, my);
                StartPage.side(g, font, live, view.data(), sx + 5, y + 22);
            }
            case PLANT -> {
                if (quick != null && picking == 0) { quickCard(g, c); side(g, "Click a name to", "pick another device", "on the plan."); break; }
                if (grouping != null) { g.drawString(font, "Which part of the plant does " + grouping + " belong to?", cardX(), y + 38, Lcd.AMBER, false); side(g, "The plan can show one", "group at a time: a", "tower, a tank farm,", "the power house."); break; }
                Lcd.plant(c, x + 2, planY(), w - SIDE - 2, planH(), shown(), view.data(), drawing ? pipeFrom : chosen);
                areas(g, -1, -1);
                if (picking > 0) side(g, "Click it on the plan.", "", picking == 2 ? "Only an alarm? Then" : "", picking == 2 ? "click here." : "");
                if (dragging && moved) g.renderOutline(mx - 14, my - 12, 28, 24, 0xFFFFFFFF);
                String s = view.data().contains("Tripped") ? "EMERGENCY STOP: " + view.data().getString("Tripped") : picking > 0 ? picking == 1 ? "Click the device to watch" : "When " + quick.when + " is too " + (quick.above ? "high" : "low") + ": click what should be switched" : !message.isEmpty() ? message : drawing ? pipeFrom == null ? "Click the device the pipe starts at" : "Now the one it goes to. Again to take a pipe away" : "";
                g.drawString(font, Lcd.cut(c, s, w - SIDE - 10), x + 5, y + h - 12, view.data().contains("Tripped") || !message.isEmpty() ? Lcd.RED : Lcd.AMBER, false);
                if (picking > 0) {} else if (chosen != null) details(g, c, sx + 4); else summary(g, c, sx + 4);
            }
            case TRENDS -> {
                Lcd.trends(c, x, y + 18, w - SIDE, h - 20, live, pens.isEmpty() ? null : pens);
                g.drawString(font, "Last 30 min. Click:", sx + 4, y + 20, Lcd.DIM, false);
                list(g, live.devices.values().stream().map(d -> new String[]{(pens.contains(d.tag()) ? "> " : "") + d.tag(), d.text(), pens.contains(d.tag()) ? "1" : ""}).toList(), sx, y + 30, y + h - 4);
            }
            case FARM -> {
                listAt = FarmPage.farm(g, font, c, live, farm(), x + 6, y + 21, w - SIDE - 8, y + h - 14, route, scroll = Math.clamp(scroll, 0, Math.max(0, routes().size() * FarmPage.ROUTE - 40)));
                g.drawString(font, Lcd.cut(c, message, w - SIDE - 10), x + 5, y + h - 11, Lcd.RED, false);
                g.drawString(font, route < 0 ? "New route" : "Route " + routes().getCompound(Math.min(route, Math.max(0, routes().size() - 1))).getString("From") + " > " + routes().getCompound(Math.min(route, Math.max(0, routes().size() - 1))).getString("To"), sx + 5, y + 22, Lcd.AMBER, false);
                if (route >= 0) { String[] s = {"Buckets", "Fill to %", "Keep %", "One lot"}; for (int i = 0; i < 4; i++) g.drawString(font, s[i], sx + 5, y + 39 + i * 20, Lcd.TEXT, false); }
                else { String[] s = {"Click a name for", "the next one.", "Click a route to", "send, change or", "remove it."}; for (int i = 0; i < s.length; i++) g.drawString(font, s[i], sx + 5, y + 146 + i * 11, Lcd.DIM, false); }
            }
            case POWER -> {
                listAt = FarmPage.power(g, font, c, live, view.data().getCompound("Saver"), x + 6, y + 21, w - SIDE - 8, y + h - 6, scroll = Math.clamp(scroll, 0, Math.max(0, FarmPage.motors(live).size() * FarmPage.MOTOR - 40)));
                double use = FarmPage.motors(live).stream().filter(d -> !d.old()).mapToDouble(d -> d.get("power")).sum();
                double made = live.devices.values().stream().filter(d -> d.kind() == dev.trey.tfmgpetro.dcs.Kind.GENERATOR && !d.old()).mapToDouble(d -> d.get("power")).sum();
                String[] s = {"Motors use", Live.show(use) + " FE/t", made > 0 ? "Made: " + dev.trey.tfmgpetro.duct.DuctNet.show(made, "W") : "", "Click a motor to", "choose when it is", "slowed: first, in the", "middle, last, never.", "", "Never below a quarter", "of its speed."};
                for (int i = 0; i < s.length; i++) g.drawString(font, s[i], sx + 5, y + 22 + i * 11, i == 1 ? Lcd.AMBER : Lcd.DIM, false);
            }
            case ALARMS -> {
                alarms(g, c);
                String[] what = {"Blue: low", "Amber: high", "Red: critical", "", "Gray ones are over.", "Blinking ones wait", "to be acknowledged."};
                for (int i = 0; i < what.length; i++) g.drawString(font, what[i], sx + 5, y + 22 + i * 11, i < 3 ? Lcd.PRIORITY[i] : Lcd.DIM, false);
            }
            case BLOCKS, SCRIPT -> {
                program(g, c, sx);
                if (tab == Tab.BLOCKS) blocks(g, mx, my);
            }
            case LOG -> log(g, c);
            case SETUP -> setup(g, c);
        }
        g.disableScissor();
    }

    private void side(GuiGraphics g, String... s) { for (int i = 0; i < s.length; i++) g.drawString(font, s[i], x + w - SIDE + 6, y + 23 + i * 11, Lcd.DIM, false); }

    private Lcd.Canvas canvas(GuiGraphics g) {
        return new Lcd.Canvas() {
            @Override public void rect(int x0, int y0, int x1, int y1, int color) { g.fill(x0, y0, x1, y1, color); }
            @Override public void text(String s, int x, int y, int color) { g.drawString(font, s, x, y, color, false); }
            @Override public int width(String s) { return font.width(s); }
        };
    }

    private void summary(GuiGraphics g, Lcd.Canvas c, int sx) {
        CompoundTag d = view.data();
        int gone = (int) live.devices.values().stream().filter(Live.Dev::old).count();
        String[] s = {live.devices.size() + " devices", gone + " without signal", "Program " + (d.getBoolean("Runs") ? "running" : "not running"), d.getInt("Unseen") + " new alarms", "", "Click a device to", "control it, drag it to", "move it."};
        int[] k = {Lcd.TEXT, gone > 0 ? Lcd.AMBER : Lcd.DIM, d.getBoolean("Runs") ? Lcd.GREEN : Lcd.DIM, d.getInt("Unseen") > 0 ? Lcd.RED : Lcd.DIM, 0, Lcd.DIM, Lcd.DIM, Lcd.DIM};
        for (int i = 0; i < s.length; i++) g.drawString(font, s[i], sx + 2, y + 23 + i * 11, k[i], false);
    }

    private void details(GuiGraphics g, Lcd.Canvas c, int sx) {
        Live.Dev d = live.devices.get(chosen);
        if (d == null) return;
        int k = Lcd.colour(d), ly = y + 22;
        g.drawString(font, d.tag() + "  " + d.kind().name().toLowerCase(Locale.ROOT), sx, ly, Lcd.TEXT, false);
        String state = d.data().getBoolean("Gone") ? "GONE" : d.old() ? d.data().contains("Age") ? "NO SIGNAL for " + d.data().getInt("Age") + " s" : "NOT SEEN YET" : d.data().contains("Blocked") ? "BLOCKED" : !d.on() ? "STOPPED" : "OK";
        g.drawString(font, state, sx, ly += 11, k, false);
        if (d.data().contains("Blocked")) g.drawString(font, Lcd.cut(c, d.data().getString("Blocked"), SIDE - 8), sx, ly += 11, Lcd.RED, false);
        if (d.data().contains("Waiting")) g.drawString(font, Lcd.cut(c, "waits: " + d.data().getString("Waiting"), SIDE - 8), sx, ly += 11, Lcd.AMBER, false);
        ly += 4;
        for (String p : d.kind().reads) {
            g.drawString(font, p, sx, ly += 11, Lcd.DIM, false);
            String v = p.startsWith("on") || p.equals("dry") || p.equals("match") || p.equals("joined") || p.equals("trip") || p.equals("run") || p.equals("short") || d.kind() == dev.trey.tfmgpetro.dcs.Kind.LIGHT && p.equals("load") ? d.get(p) != 0 ? "yes" : "no" : Live.show(d.get(p));
            g.drawString(font, v, sx + SIDE - 10 - font.width(v), ly, Lcd.TEXT, false);
        }
        // Names of the boxes; they stand where device() puts them.
        int at = y + h - 20 - 44 - (d.data().getBoolean("Used") ? 22 : 0) - (d.stops() ? 22 : 0);
        for (String p : d.kind().sets) if (!p.startsWith("on")) {
            g.drawString(font, p, sx, at + 5, Lcd.TEXT, false);
            at -= 22;
        }
    }

    private void list(GuiGraphics g, List<String[]> l, int sx, int top, int end) {
        sideScroll = Math.clamp(sideScroll, 0, Math.max(0, l.size() * 10 - (end - top)));
        g.enableScissor(sx, top, x + w, end);
        for (int i = 0; i < l.size(); i++) {
            int ly = top + i * 10 - sideScroll;
            if (ly < top - 10 || ly > end) continue;
            String[] e = l.get(i);
            g.drawString(font, e[0], sx + 4, ly, e[0].startsWith(" ") ? Lcd.DIM : Lcd.TEXT, false);
            g.drawString(font, e[1], x + w - 4 - font.width(e[1]), ly, Lcd.DIM, false);
        }
        g.disableScissor();
    }

    private void program(GuiGraphics g, Lcd.Canvas c, int sx) {
        boolean runs = view.data().getBoolean("Runs");
        if (!dry.isEmpty()) {
            g.drawString(font, "Dry run  [close]", sx + 4, y + 20, Lcd.AMBER, false);
            List<String> lines = new ArrayList<>();
            for (String s : dry) font.getSplitter().splitLines(s.stripLeading(), SIDE - 10, net.minecraft.network.chat.Style.EMPTY).forEach(t -> lines.add(t.getString()));
            int top = y + 32, end = y + h - 68;
            sideScroll = Math.clamp(sideScroll, 0, Math.max(0, lines.size() * 10 - (end - top)));
            g.enableScissor(sx, top, x + w, end);
            for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), sx + 4, top + i * 10 - sideScroll, Lcd.TEXT, false);
            g.disableScissor();
        } else {
            g.drawString(font, runs ? changed ? "Running the old one" : "Running" : "Not running", sx + 4, y + 20, runs ? Lcd.GREEN : Lcd.DIM, false);
            list(g, tagList(), sx, y + 30, y + h - 68);
        }
        if (editing == null) g.drawString(font, Lcd.cut(c, message.isEmpty() ? changed ? "Not saved yet" : "" : message, w - SIDE - 8), x + 5, y + h - 12, message.isEmpty() ? Lcd.DIM : good ? Lcd.GREEN : Lcd.RED, false);
    }

    private void alarms(GuiGraphics g, Lcd.Canvas c) {
        ListTag all = view.data().getList("Alarms", Tag.TAG_COMPOUND);
        SimpleDateFormat f = new SimpleDateFormat("HH:mm:ss");
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() * 11 - (h - 24)));
        for (int i = 0; i < all.size(); i++) {
            CompoundTag a = all.getCompound(i);
            int ly = y + 21 + i * 11 - scroll, k = a.getBoolean("On") ? Lcd.PRIORITY[Math.clamp(a.getByte("P"), 0, 2)] : Lcd.DIM;
            if (ly < y + 17 || ly > y + h - 10) continue;
            if (a.getBoolean("Seen") || Lcd.blink()) g.fill(x + 4, ly, x + 7, ly + 8, Lcd.PRIORITY[Math.clamp(a.getByte("P"), 0, 2)]);
            g.drawString(font, f.format(new Date(a.getLong("At"))), x + 11, ly, Lcd.DIM, false);
            g.drawString(font, Lcd.cut(c, a.getString("Text"), w - SIDE - 66), x + 60, ly, k, false);
        }
        if (all.isEmpty()) g.drawString(font, "No alarms", x + 8, y + 24, Lcd.GREEN, false);
    }

    private void log(GuiGraphics g, Lcd.Canvas c) {
        List<String> all = strings(view.data(), "Log");
        SimpleDateFormat f = new SimpleDateFormat("MM-dd HH:mm:ss");
        scroll = Math.clamp(scroll, 0, Math.max(0, all.size() * 10 - (h - 24)));
        for (int i = 0; i < all.size(); i++) {
            int ly = y + 21 + i * 10 - scroll;
            if (ly < y + 17 || ly > y + h - 8) continue;
            String[] s = all.get(all.size() - 1 - i).split(" ", 2);
            String when;
            try {
                when = f.format(new Date(Long.parseLong(s[0])));
            } catch (NumberFormatException e) {
                when = "";
            }
            g.drawString(font, when, x + 5, ly, Lcd.DIM, false);
            g.drawString(font, Lcd.cut(c, s.length > 1 ? s[1] : "", w - 92), x + 86, ly, s.length > 1 && (s[1].startsWith("ALARM") || s[1].startsWith("EMERG")) ? Lcd.RED : Lcd.TEXT, false);
        }
    }

    private void setup(GuiGraphics g, Lcd.Canvas c) {
        CompoundTag d = view.data();
        List<String> members = strings(d, "Members");
        String[] s = {"Plant code " + d.getInt("Code") + ", owner " + (d.getString("Owner").isEmpty() ? "nobody" : d.getString("Owner")), "Anyone can look. Only the owner and the players below can change things:",
                members.isEmpty() ? "nobody added yet" : String.join(", ", members)};
        for (int i = 0; i < 3; i++) g.drawString(font, Lcd.cut(c, s[i], w - 16), x + 8, y + 24 + i * 11, i == 1 ? Lcd.DIM : Lcd.TEXT, false);
        String[] link = view.data().getBoolean("Linked") ? new String[] {"Files in tfmgpetro/live/" + d.getInt("Code") + " of the world show this plant and", "may steer it like you do. Whoever can write there can."} : new String[] {"Lets a program or an assistant outside the game see", "and steer this plant through files in the world folder."};
        for (int i = 0; i < 2; i++) g.drawString(font, Lcd.cut(c, link[i], w - 122), x + 114, y + 82 + i * 10, view.data().getBoolean("Linked") ? Lcd.AMBER : Lcd.DIM, false);
        String[] how = {"Linking: sneak + click a pump, motor, tank, gauge, tap, flare or terminal with empty hands.", "A device that is not loaded shows its last value in gray. Orders wait until it is back.",
                "Pipelines always answer, loaded or not.", "", "Admins: /tfmgpetro dcs export " + d.getInt("Code") + " writes the program to a file in the world folder, import reads it back. A file with a mistake changes nothing."};
        int at = y + 108;
        for (String line : how) {
            for (var part : font.split(Component.literal(line.isEmpty() ? " " : line), w - 16)) {
                if (at > y + h - 24) return;
                g.drawString(font, part, x + 8, at, Lcd.DIM, false);
                at += 11;
            }
        }
        if (!message.isEmpty()) g.drawString(font, Lcd.cut(c, message, w - 16), x + 8, y + h - 12, Lcd.RED, false);
    }
}
