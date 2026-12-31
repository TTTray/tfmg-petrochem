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
    public static boolean all(boolean sneaking) { return sneaking || net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && ClientConfig.fullGoggles(); }
    public static void more(List<Component> lines) { lines.add(Component.literal("     ").append(Component.translatable("tfmgpetro.goggles.more").withStyle(net.minecraft.ChatFormatting.DARK_GRAY))); }

    /** Hints that came after it go before the line that there is more. */
    public static void last(List<Component> lines) {
        String more = Component.translatable("tfmgpetro.goggles.more").getString();
        if (lines.removeIf(c -> c.getString().strip().equals(more))) more(lines);
    }

    public static void line(List<Component> t, Component text) { t.add(Component.literal("    ").append(text)); }

    /** Name, one status and (if needed) one instruction. Detail is still available in full. */
    public static boolean brief(List<Component> t, Component status) {
        line(t, action(status));
        compact(t);
        return true;
    }

    public static Component action(Component status) {
        String advice = switch (key(status)) {
            case "tfmgpetro.frac.no_rotation", "tfmgpetro.rig.no_rotation", "tfmgpetro.table.no_rotation" -> "idle";
            case "tfmgpetro.valve.empty", "tfmgpetro.doser.empty" -> "no_flow";
            case "tfmgpetro.unit.no_feed" -> "no_feed";
            case "tfmgpetro.instrument.none" -> "empty";
            default -> null;
        };
        return advice == null ? status : Component.translatable("tfmgpetro.goggles." + advice).setStyle(status.getStyle());
    }

    public static void compact(List<Component> t) {
        t.removeIf(c -> key(c).equals("tfmgpetro.goggles.more"));
        boolean shaft = t.stream().anyMatch(c -> key(c).startsWith("tfmgpetro.goggles.shaft_"));
        wrap(t);
        // Make room for the connection hint when a fault needs a second line.
        if (shaft && t.size() > 3 && key(t.getFirst()).startsWith("block.")) t.removeFirst();
        if (t.size() > 3) t.subList(3, t.size()).clear();
        for (int i = 0; i < t.size(); i++) {
            String text = t.get(i).getString().strip();
            if (text.length() > MOST) t.set(i, Component.literal("    " + text.substring(0, MOST - 1) + "…"));
        }
        more(t);
    }

    /** Look for a matching shaft, even when it is standing still. */
    public static void shaft(List<Component> t, net.minecraft.world.level.block.entity.BlockEntity be, String where) {
        var l = be.getLevel();
        var s = be.getBlockState();
        if (l == null || !(s.getBlock() instanceof com.simibubi.create.content.kinetics.base.IRotate r)) return;
        for (var d : net.minecraft.core.Direction.values()) {
            var q = be.getBlockPos().relative(d);
            if (r.hasShaftTowards(l, be.getBlockPos(), s, d) && l.isLoaded(q) && dev.trey.tfmgpetro.unit.UnitBlockEntity.driven(l, q, d)) return;
        }
        line(t, Component.translatable("tfmgpetro.goggles.shaft_" + where).withStyle(net.minecraft.ChatFormatting.GOLD));
    }

    private static String key(Component c) {
        if (c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tr) return tr.getKey();
        for (Component part : c.getSiblings()) {
            String k = key(part);
            if (!k.isEmpty()) return k;
        }
        return "";
    }

    /** Only our blocks. Other mods on the same Create overlay keep their own layout. */
    public static void display(Object source, List<Component> t, boolean sneak) {
        if (!(source instanceof net.minecraft.world.level.block.entity.BlockEntity be)
                || !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getNamespace().equals(TfmgPetro.MODID)) return;
        if (all(sneak)) { wrap(t); return; }
        if (source instanceof dev.trey.tfmgpetro.pipeline.SorterBlockEntity sorter) {
            int n = 0;
            for (int i = 0; i < 3; i++) if (!sorter.filter(i).isEmpty()) n++;
            if (t.size() > 1) t.subList(1, t.size()).clear();
            line(t, Component.translatable("tfmgpetro.goggles.filters", n));
        }
        // Severed connections take precedence over ratings, side lists and coordinates.
        for (int i = 1; i < t.size(); i++) {
            String k = key(t.get(i));
            if (k.startsWith("tfmgpetro.duct.miss_") || k.startsWith("tfmgpetro.cabinet.") ||
                    k.equals("tfmgpetro.terminal.duct1") || k.equals("tfmgpetro.terminal.tray1")) {
                if (i > 1) t.subList(1, i).clear();
                break;
            }
        }
        t.removeIf(c -> {
            String k = key(c);
            return k.startsWith("tfmgpetro.duct.high") || k.startsWith("tfmgpetro.duct.low")
                    || k.startsWith("tfmgpetro.wire.side_") || switch (k) {
                case "tfmgpetro.tower.built", "tfmgpetro.tower.built_in", "tfmgpetro.tower.gives", "tfmgpetro.tower.way_in",
                     "tfmgpetro.wire.screws", "tfmgpetro.wire.front", "tfmgpetro.wire.top", "tfmgpetro.wire.none",
                     "tfmgpetro.feeder.used", "tfmgpetro.duct.of" -> true;
                default -> false;
            };
        });
        if (t.size() == 1 && source instanceof dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock.Sign)
            line(t, Component.translatable("tfmgpetro.goggles.pipeline"));
        if (t.size() < 4 &&
                (source instanceof dev.trey.tfmgpetro.valve.CreativePump.Entity || source instanceof dev.trey.tfmgpetro.pipeline.TapBlockEntity
                        || source instanceof dev.trey.tfmgpetro.dcs.ScreenBlockEntity)
                && t.stream().allMatch(c -> c.getString().strip().length() <= MOST)) return;
        compact(t);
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
