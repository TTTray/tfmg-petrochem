package dev.trey.tfmgpetro;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Goggle boxes grow to the left and off the screen when a line is long, so long lines go on below. */
public final class GoggleText {
    static final int MOST = 45;

    /** Whether a box tells everything: for whoever sneaks, or has it switched on for good. Otherwise it says what a thing does or lacks right now, and that there is more. */
    public static boolean all(boolean sneaking) { return sneaking || !net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || ClientConfig.fullGoggles(); }
    public static void more(List<Component> lines) { lines.add(Component.literal("     ").append(Component.translatable("tfmgpetro.goggles.more").withStyle(net.minecraft.ChatFormatting.DARK_GRAY))); }

    /** Hints that came after it go before the line that there is more. */
    public static void last(List<Component> lines) {
        String more = Component.translatable("tfmgpetro.goggles.more").getString();
        if (lines.removeIf(c -> c.getString().strip().equals(more))) more(lines);
    }

    /** Breaks every line that is too long between two words; what comes after stands a little further in. Colors stay. */
    public static void wrap(List<Component> lines) {
        for (int i = 0; i < lines.size(); i++) {
            Component c = lines.get(i);
            if (c.getString().strip().length() <= MOST) continue;
            List<Component> l = cut(c);
            lines.remove(i);
            lines.addAll(i, l);
            i += l.size() - 1;
        }
    }

    private static List<Component> cut(Component c) {
        List<Component> l = new ArrayList<>();
        String text = c.getString();
        String margin = " ".repeat(text.length() - text.stripLeading().length());
        MutableComponent[] now = {Component.literal(margin)};
        int[] n = {0};
        c.visit((Style style, String s) -> {
            for (String word : s.split("(?<= )")) {
                if (n[0] == 0 && word.isBlank()) continue;
                if (n[0] > 0 && n[0] + word.stripTrailing().length() > MOST) { l.add(now[0]); now[0] = Component.literal(margin + "  "); n[0] = 2; }
                now[0].append(Component.literal(word).withStyle(style));
                n[0] += word.length();
            }
            return Optional.<Object>empty();
        }, Style.EMPTY);
        l.add(now[0]);
        return l;
    }

    private GoggleText() {}
}
