package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.well.ScannerItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** What the seismic scanner has found: north is up, you are in the middle. */
final class ScannerScreen extends Screen {
    private static final int CELL = 6, MAP = ScannerItem.SIDE * CELL, W = MAP + 150, H = MAP + 30, TEXT = 0xFFE8EDF0, DIM = 0xFF8A989F, OIL = 0xE0A030, GAS = 0x4090E0;
    private final ScannerItem.Map map;

    private ScannerScreen(ScannerItem.Map m) { super(Component.translatable("item.tfmgpetro.seismic_scanner")); map = m; }

    static void show(ScannerItem.Map m) { if (m.cells().length == ScannerItem.SIDE * ScannerItem.SIDE) Minecraft.getInstance().setScreen(new ScannerScreen(m)); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    private static int mix(int a, int b, double t) {
        int r = 0xFF;
        for (int s = 16; s >= 0; s -= 8) r = r << 8 | (int) ((a >> s & 255) * (1 - t) + (b >> s & 255) * t);
        return r;
    }

    private static int color(int cell, boolean stripe) {
        int oil = ScannerItem.oil(cell), gas = ScannerItem.gas(cell), ground = 0x1C2224;
        if (oil + gas == 0) return 0xFF000000 | ground;
        int c = mix(GAS, OIL, oil / (double) (oil + gas)) & 0xFFFFFF;
        double t = 0.25 + 0.75 * Math.max(oil, gas) / 100;
        if (ScannerItem.tight(cell)) t = stripe ? t * 0.55 : 0.12;
        return mix(ground, c, t);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int x = (width - W) / 2, y = (height - H) / 2, ox = x + 6, oy = y + 22;
        g.fill(x, y, x + W, y + H, 0xF0202226);
        g.renderOutline(x, y, W, H, 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
        g.drawString(font, title, x + 6, y + 5, TEXT, false);
        for (int i = 0; i < map.cells().length; i++) {
            int cx = ox + i % ScannerItem.SIDE * CELL, cy = oy + i / ScannerItem.SIDE * CELL, c = map.cells()[i];
            if (!ScannerItem.tight(c)) { g.fill(cx, cy, cx + CELL, cy + CELL, color(c, true)); continue; }
            g.fill(cx, cy, cx + CELL, cy + CELL / 2, color(c, true)); // shale is striped like shale
            g.fill(cx, cy + CELL / 2, cx + CELL, cy + CELL, color(c, false));
        }
        int m = ScannerItem.HALF * CELL + CELL / 2;
        g.fill(ox + m - 5, oy + m, ox + m + 6, oy + m + 1, 0xFFFFFFFF);
        g.fill(ox + m, oy + m - 5, ox + m + 1, oy + m + 6, 0xFFFFFFFF);
        g.renderOutline(ox - 1, oy - 1, MAP + 2, MAP + 2, 0xFF14181B);
        g.drawString(font, "N", ox + m - 2, oy + 2, 0xFFFFFFFF, true);
        int tx = ox + MAP + 8, ty = oy;
        boolean on = mx >= ox && mx < ox + MAP && my >= oy && my < oy + MAP;
        int i = on ? (mx - ox) / CELL : ScannerItem.HALF, j = on ? (my - oy) / CELL : ScannerItem.HALF, c = map.cells()[j * ScannerItem.SIDE + i];
        g.drawString(font, on ? "There:" : "Where you stand:", tx, ty, DIM, false);
        g.drawString(font, "X " + (map.at().getX() + (i - ScannerItem.HALF) * ScannerItem.STEP) + "  Z " + (map.at().getZ() + (j - ScannerItem.HALF) * ScannerItem.STEP), tx, ty + 11, TEXT, false);
        int oil = ScannerItem.oil(c), gas = ScannerItem.gas(c);
        if (oil + gas == 0) g.drawString(font, "Nothing", tx, ty + 26, DIM, false);
        else {
            g.drawString(font, "Oil " + oil + "%", tx, ty + 26, 0xFF000000 | OIL, false);
            g.drawString(font, "Gas " + gas + "%", tx, ty + 37, 0xFF000000 | GAS, false);
            g.drawString(font, ScannerItem.tight(c) ? "Shale: needs fracking" : "Flows by itself", tx, ty + 48, ScannerItem.tight(c) ? 0xFFE0705C : 0xFF56D678, false);
        }
        String[] legend = {"Orange is oil, blue is gas,", "the brighter the richer.", "Striped is shale: wide,", "but it has to be fracked.", "", "Hover over a spot for", "its coordinates."};
        for (int k = 0; k < legend.length; k++) g.drawString(font, legend[k], tx, oy + MAP - 78 + k * 11, DIM, false);
    }
}
