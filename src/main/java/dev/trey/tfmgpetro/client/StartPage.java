package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.dcs.Live;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** What is there, what is missing and what to do next. */
final class StartPage {
    private record Step(boolean done, String what, String how, DcsScreen.Tab to) {}

    private static boolean any(Live live, Predicate<Live.Dev> p) { return live.devices.values().stream().anyMatch(p); }

    private static List<Step> steps(Live live, CompoundTag view, @Nullable String program) {
        List<Step> l = new ArrayList<>();
        int n = live.devices.size();
        l.add(new Step(n >= 3, n == 0 ? "Click here: link everything within 32 blocks" : n + (n == 1 ? " device" : " devices") + " linked. Click: find more", "Put a Tank Transmitter on the side of every tank first. One by one: sneak + click a machine with empty hands, code " + view.getInt("Code"), null));
        if (n > 0) {
            String off = live.devices.values().stream().filter(Live.Dev::old).map(Live.Dev::tag).collect(Collectors.joining(", "));
            l.add(new Step(off.isEmpty(), off.isEmpty() ? "Every device answers" : "No answer from " + off, off.isEmpty() ? "Whatever is not loaded is shown in grey" : "Its chunk is not loaded or it is gone. A Light Post keeps a chunk loaded", DcsScreen.Tab.PLANT));
        }
        l.add(new Step(!view.getList("Pipes", Tag.TAG_STRING).isEmpty(), "Draw how it hangs together", "On PLANT drag the devices to their places. Then press Draw pipes and click two of them", DcsScreen.Tab.PLANT));
        l.add(new Step(view.getBoolean("Runs") && program != null && !program.isBlank(), "Let it run by itself", "On BLOCKS press Write it for me: a program out of what is linked. Then press Run", DcsScreen.Tab.BLOCKS));
        l.add(new Step(any(live, d -> d.kind() == Kind.SIREN), "Hear about trouble", "Link a Plant Siren. It sounds for alarms, and ALARMS lists them", DcsScreen.Tab.ALARMS));
        if (any(live, d -> d.kind() == Kind.MOTOR)) l.add(new Step(view.getCompound("Saver").getBoolean("On") && any(live, d -> d.kind() == Kind.BATTERY || d.kind() == Kind.PYLON), "Be ready for low power", "Link a battery or a power pylon. Motors then slow down before the power is gone", DcsScreen.Tab.POWER));
        if (any(live, d -> d.kind() == Kind.LINE)) l.add(new Step(!view.getCompound("Farm").getList("Routes", Tag.TAG_COMPOUND).isEmpty(), "Send products down the pipeline", "On FARM choose from, through, pipeline and to, one route for each product", DcsScreen.Tab.FARM));
        return l;
    }

    private static List<net.minecraft.util.FormattedCharSequence> hint(Font font, Step s, int w) { return s.done ? List.of() : font.split(net.minecraft.network.chat.Component.literal(s.how), w - 14); }
    /** What is done needs one line, what is not says how. */
    private static int high(Font font, Step s, int w) { return 16 + hint(font, s, w).size() * 10 + (s.done ? 0 : 3); }

    /** @return where the rows start */
    static int draw(GuiGraphics g, Font font, Lcd.Canvas c, Live live, CompoundTag view, @Nullable String program, int x, int y, int w, int mx, int my) {
        List<Step> l = steps(live, view, program);
        long done = l.stream().filter(Step::done).count();
        g.drawString(font, Lcd.cut(c, view.getString("Name") + ": " + (done == l.size() ? "all set, it looks after itself" : done + " of " + l.size() + " done. Click a line to go there"), w - 8), x, y + 2, done == l.size() ? Lcd.GREEN : Lcd.TEXT, false);
        int at = y + 16, ry = at;
        boolean next = true;
        for (Step s : l) {
            int h = high(font, s, w);
            boolean first = !s.done && next;
            if (first) next = false;
            boolean over = mx >= x - 2 && mx < x + w - 4 && my >= ry && my < ry + h - 2;
            g.fill(x - 2, ry, x + w - 4, ry + h - 2, over ? 0xFF2A3E4A : Lcd.PANEL);
            g.fill(x - 2, ry, x, ry + h - 2, s.done ? Lcd.GREEN : first ? Lcd.AMBER : Lcd.DIM);
            String mark = s.done ? "OK" : first ? "NEXT" : "";
            g.drawString(font, mark, x + w - 10 - font.width(mark), ry + 3, s.done ? Lcd.GREEN : Lcd.AMBER, false);
            g.drawString(font, Lcd.cut(c, s.what, w - 50), x + 5, ry + 3, s.done ? Lcd.DIM : Lcd.TEXT, false);
            int ty = ry + 14;
            for (var line : hint(font, s, w)) { g.drawString(font, line, x + 5, ty, Lcd.DIM, false); ty += 10; }
            ry += h;
        }
        return at;
    }

    /** What the pages are for. */
    static void side(GuiGraphics g, Font font, Live live, CompoundTag view, int x, int y) {
        String[][] all = {{"PLANT", "a picture of it"}, {"FARM", "tanks, pipelines"}, {"POWER", "batteries, motors"}, {"TRENDS", "last 30 minutes"}, {"ALARMS", "what went wrong"}, {"BLOCKS", "rules, as blocks"}, {"SCRIPT", "the same as text"}, {"LOG", "who did what"}, {"SETUP", "name and players"}};
        for (int i = 0; i < all.length; i++) {
            g.drawString(font, all[i][0], x, y + i * 21, Lcd.BLUE, false);
            g.drawString(font, all[i][1], x, y + i * 21 + 10, Lcd.DIM, false);
        }
    }

    @Nullable
    static DcsScreen.Tab at(Font font, Live live, CompoundTag view, @Nullable String program, int w, double down) {
        for (Step s : steps(live, view, program)) {
            down -= high(font, s, w);
            if (down < 0) return s.to;
        }
        return null;
    }

    /** Whether the first line was hit, which is a button. */
    static boolean links(Font font, Live live, CompoundTag view, @Nullable String program, int w, double down) { return down >= 0 && down < high(font, steps(live, view, program).getFirst(), w); }

    private StartPage() {}
}
