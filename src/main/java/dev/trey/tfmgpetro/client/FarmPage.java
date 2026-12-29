package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.dcs.Live;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** Draws the FARM and the POWER page of the control window. */
final class FarmPage {
    static final int ROUTE = 22, MOTOR = 12;
    static final String[] RANKS = {"never", "first", "middle", "last"};

    private static Fluid fluid(String id) { ResourceLocation l = ResourceLocation.tryParse(id); return id.isEmpty() || l == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(l); }
    static String name(String id) { Fluid f = fluid(id); return f == Fluids.EMPTY ? "empty" : new FluidStack(f, 1).getHoverName().getString(); }
    static String what(Live live, String tank) { return live.devices.get(tank) == null ? "" : live.devices.get(tank).data().getString("What"); }

    /** The fluid itself, tiled. */
    private static void fill(GuiGraphics g, String id, int x0, int y0, int x1, int y1) {
        Fluid f = fluid(id);
        if (f == Fluids.EMPTY || x1 <= x0 || y1 <= y0) return;
        var look = IClientFluidTypeExtensions.of(f);
        TextureAtlasSprite s = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture());
        int c = look.getTintColor(new FluidStack(f, 1000));
        g.enableScissor(x0, y0, x1, y1);
        RenderSystem.enableBlend();
        for (int y = y1 - 16; y > y0 - 16; y -= 16) for (int x = x0; x < x1; x += 16) g.blit(x, y, 0, 16, 16, s, (c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1);
        g.disableScissor();
    }

    static String buckets(double mb) { return mb >= 1e7 ? Math.round(mb / 1e6) + "k B" : Math.round(mb / 1000) + " B"; }

    /** @return where the list of routes starts */
    static int farm(GuiGraphics g, Font font, Lcd.Canvas c, Live live, CompoundTag farm, int x, int y, int w, int end, int chosen, int scroll) {
        int at = y;
        for (Live.Dev d : live.devices.values()) {
            if (d.kind() != Kind.LINE || at > y + 3 * 15) continue;
            List<String> strip = d.data().getList("Strip", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
            g.drawString(font, d.tag(), x, at + 1, d.on() ? Lcd.TEXT : Lcd.RED, false);
            int x0 = x + 44, x1 = x + w - 72, n = Math.max(1, strip.size());
            g.fill(x0 - 1, at - 1, x1 + 1, at + 10, Lcd.LINE);
            g.fill(x0, at, x1, at + 9, 0xFF0A0F13);
            for (int i = 0, k; i < strip.size(); i = k) {
                k = i + 1;
                while (k < strip.size() && strip.get(k).equals(strip.get(i))) k++;
                int a = x0 + (x1 - x0) * i / n, b = x0 + (x1 - x0) * k / n;
                fill(g, strip.get(i), a, at, b, at + 9);
                String s = name(strip.get(i));
                if (!strip.get(i).isEmpty() && font.width(s) < b - a - 6) g.drawString(font, s, (a + b - font.width(s)) / 2, at + 1, 0xFFFFFFFF, true);
            }
            g.drawString(font, Live.show(d.main()) + " mB/t", x1 + 6, at + 1, Lcd.DIM, false);
            at += 15;
        }
        if (at > y) at += 2;
        int cell = 58, across = Math.max(1, w / cell), i = 0, top = at;
        List<Live.Dev> tanks = live.devices.values().stream().filter(d -> d.kind() == Kind.TANK).toList();
        for (Live.Dev d : tanks) {
            if (i >= across * 2) break;
            int tx = x + i % across * cell, ty = top + i / across * 62, h = 36;
            g.fill(tx, ty + 9, tx + 50, ty + 9 + h, d.old() ? Lcd.DIM : 0xFF8FA0A8);
            g.fill(tx + 1, ty + 10, tx + 49, ty + 8 + h, 0xFF0A0F13);
            int full = (int) Math.round((h - 2) * Math.clamp(d.main(), 0, 100) / 100);
            fill(g, d.data().getString("What"), tx + 1, ty + 8 + h - full, tx + 49, ty + 8 + h);
            g.drawString(font, d.tag(), tx, ty, Lcd.TEXT, false);
            String p = Live.show(d.main()) + "%";
            g.drawString(font, p, tx + 25 - font.width(p) / 2, ty + 23, 0xFFFFFFFF, true);
            g.drawString(font, Lcd.cut(c, name(d.data().getString("What")), cell - 4), tx, ty + 11 + h, d.old() ? Lcd.DIM : Lcd.AMBER, false);
            i++;
        }
        at = top + (Math.min(i, across * 2) + across - 1) / across * 62 + 2;
        if (tanks.isEmpty()) {
            g.drawString(font, "Link tanks, valves and pipeline terminals first: sneak + click them with empty hands", x, at, Lcd.DIM, false);
            at += 14;
        }
        ListTag routes = farm.getList("Routes", Tag.TAG_COMPOUND);
        g.enableScissor(x - 2, at, x + w, end);
        for (int k = 0; k < routes.size(); k++) {
            CompoundTag r = routes.getCompound(k);
            int ry = at + k * ROUTE - scroll;
            if (ry > end || ry + ROUTE < at) continue;
            boolean runs = r.getBoolean("Runs");
            g.fill(x - 2, ry, x + w - 4, ry + ROUTE - 2, k == chosen ? 0xFF2A3E4A : Lcd.PANEL);
            g.fill(x - 2, ry, x, ry + ROUTE - 2, runs ? Lcd.GREEN : r.getBoolean("Wrong") ? Lcd.RED : r.getBoolean("Auto") ? Lcd.BLUE : Lcd.DIM);
            String way = r.getString("From") + " > " + r.getString("Way") + (r.getString("Line").isEmpty() || r.getString("Line").equals(r.getString("Way")) ? "" : " > " + r.getString("Line")) + " > " + r.getString("To");
            String what = name(what(live, r.getString("From")));
            g.drawString(font, Lcd.cut(c, what, 96), x + 4, ry + 2, Lcd.AMBER, false);
            g.drawString(font, Lcd.cut(c, way, w - 146), x + 104, ry + 2, Lcd.TEXT, false);
            String auto = r.getBoolean("Auto") ? "AUTO" : "by hand";
            g.drawString(font, auto, x + w - 8 - font.width(auto), ry + 2, r.getBoolean("Auto") ? Lcd.BLUE : Lcd.DIM, false);
            g.drawString(font, Lcd.cut(c, r.getString("State") + (r.getDouble("Flying") >= 1000 ? "   " + buckets(r.getDouble("Flying")) + " on the way" : ""), w - 14), x + 4, ry + 11, runs ? Lcd.GREEN : r.getBoolean("Wrong") ? Lcd.RED : Lcd.DIM, false);
        }
        g.disableScissor();
        if (routes.isEmpty() && !tanks.isEmpty()) g.drawString(font, "No routes yet. Choose on the right what goes where", x, at + 4, Lcd.DIM, false);
        return at;
    }

    static List<Live.Dev> motors(Live live) { return live.devices.values().stream().filter(d -> d.kind() == Kind.MOTOR).toList(); }

    /** @return where the list of motors starts */
    static int power(GuiGraphics g, Font font, Lcd.Canvas c, Live live, CompoundTag saver, int x, int y, int w, int end, int scroll) {
        int level = saver.getInt("Level"), at = y;
        boolean on = saver.getBoolean("On");
        g.fill(x - 2, at, x + w - 4, at + 26, level > 0 ? Lcd.blink() ? 0xFF6A3A10 : 0xFF50300E : 0xFF173024);
        g.drawString(font, level > 0 ? "POWER LOW, motors slowed, step " + level + " of 10" : "POWER OK", x + 4, at + 4, level > 0 ? Lcd.AMBER : Lcd.GREEN, false);
        g.drawString(font, Lcd.cut(c, level > 0 ? saver.getString("Why") : on ? "Motors slow down when power runs short" : "Nothing is slowed down, that is switched off", w - 14), x + 4, at + 14, on || level > 0 ? Lcd.DIM : Lcd.AMBER, false);
        at += 32;
        List<String[]> rows = new ArrayList<>();
        for (Live.Dev d : live.devices.values()) {
            if (at > y + 32 + 9 * 13 || at > end - 70) break;
            double full = d.kind() == Kind.BATTERY ? d.main() : d.kind() == Kind.PYLON ? d.get("level") : -1;
            if (d.kind() == Kind.GENERATOR || d.kind() == Kind.TRANSFORMER) {
                double load = d.get("load");
                g.drawString(font, d.tag(), x, at, d.old() ? Lcd.DIM : Lcd.TEXT, false);
                g.fill(x + 50, at, x + 150, at + 8, Lcd.LINE);
                g.fill(x + 50, at, x + 50 + (int) Math.clamp(load, 0, 100), at + 8, d.old() ? Lcd.DIM : load > 95 ? Lcd.RED : load > 80 ? Lcd.AMBER : Lcd.GREEN);
                String v = dev.trey.tfmgpetro.duct.DuctNet.show(d.get("volts"), "V"), p = dev.trey.tfmgpetro.duct.DuctNet.show(d.get("power"), "W");
                g.drawString(font, Lcd.cut(c, d.get("on") == 0 ? "HELD" : p + "   " + v + (d.kind() == Kind.TRANSFORMER ? " > " + dev.trey.tfmgpetro.duct.DuctNet.show(d.get("low"), "V") : "   " + Live.show(d.get("rpm")) + " RPM"), w - 164), x + 156, at, load > 95 ? Lcd.RED : Lcd.DIM, false);
                at += 13;
                continue;
            }
            if (d.kind() == Kind.FEEDER || d.kind() == Kind.CABINET) {
                double part = d.get("limit") > 0 ? d.get("amps") * 100 / d.get("limit") : 0;
                boolean shut = d.get("on") != 0;
                g.drawString(font, d.tag(), x, at, d.old() ? Lcd.DIM : Lcd.TEXT, false);
                g.fill(x + 50, at, x + 150, at + 8, Lcd.LINE);
                g.fill(x + 50, at, x + 50 + (int) Math.clamp(part, 0, 100), at + 8, d.old() ? Lcd.DIM : part > 90 ? Lcd.RED : part > 70 ? Lcd.AMBER : Lcd.GREEN);
                g.drawString(font, Lcd.cut(c, d.get("trip") != 0 ? "TRIPPED" : !shut ? "OPEN   " + dev.trey.tfmgpetro.duct.DuctNet.show(d.get("volts"), "V") : dev.trey.tfmgpetro.duct.DuctNet.show(d.get("power"), "W") + "   " + dev.trey.tfmgpetro.duct.DuctNet.show(d.get("volts"), "V") + "   " + String.format("%.1f A", d.get("amps")), w - 164), x + 156, at, d.get("trip") != 0 || !shut ? Lcd.RED : Lcd.DIM, false);
                at += 13;
                continue;
            }
            if (full < 0) continue;
            String s = d.kind() == Kind.BATTERY ? Live.show(full) + "%   +" + Live.show(d.get("in")) + "  -" + Live.show(d.get("out")) : (d.get("short") != 0 ? "SHORT   " : "") + "+" + Live.show(d.get("in")) + "  -" + Live.show(d.get("out"));
            g.drawString(font, d.tag(), x, at, d.old() ? Lcd.DIM : Lcd.TEXT, false);
            g.fill(x + 50, at, x + 150, at + 8, Lcd.LINE);
            g.fill(x + 50, at, x + 50 + (int) Math.clamp(full, 0, 100), at + 8, d.old() ? Lcd.DIM : full < 20 ? Lcd.RED : full < 35 ? Lcd.AMBER : Lcd.GREEN);
            g.drawString(font, Lcd.cut(c, s, w - 164), x + 156, at, d.get("short") != 0 ? Lcd.RED : Lcd.DIM, false);
            at += 13;
        }
        at += 4;
        List<Live.Dev> motors = motors(live);
        String[] head = {"Motor", "Set to", "Runs at", "FE/t", "Supply", "Slowed"};
        int[] tab = {0, 60, 110, 170, 220, 270};
        for (int i = 0; i < head.length; i++) g.drawString(font, head[i], x + tab[i] * Math.min(w, 350) / 350, at, Lcd.DIM, false);
        at += 12;
        g.enableScissor(x - 2, at, x + w, end);
        for (int i = 0; i < motors.size(); i++) {
            Live.Dev d = motors.get(i);
            int ry = at + i * MOTOR - scroll;
            if (ry > end || ry + MOTOR < at) continue;
            double share = d.data().getFloat("Share");
            int rank = saver.getCompound("Ranks").contains(d.tag()) ? saver.getCompound("Ranks").getInt(d.tag()) : 2;
            String[] s = {d.tag(), d.on() ? Live.show(d.get("speed")) : "off", Live.show(d.get("rpm")), Live.show(d.get("power")), d.get("trip") != 0 ? "tripped" : d.get("cut") != 0 ? "cut off" : Live.show(d.get("energy")) + "%", RANKS[Math.clamp(rank, 0, 3)]};
            g.fill(x - 2, ry - 1, x + w - 4, ry + MOTOR - 2, i % 2 == 0 ? Lcd.PANEL : Lcd.BG);
            for (int k = 0; k < s.length; k++) g.drawString(font, s[k], x + tab[k] * Math.min(w, 350) / 350, ry + 1, d.old() ? Lcd.DIM : k == 2 && share < 1 ? Lcd.AMBER : k == 4 && (d.get("cut") != 0 || d.get("trip") != 0) ? Lcd.RED : k == 5 ? Lcd.BLUE : Lcd.TEXT, false);
        }
        g.disableScissor();
        if (motors.isEmpty()) g.drawString(font, "No motors linked", x, at, Lcd.DIM, false);
        return at;
    }

    private FarmPage() {}
}
