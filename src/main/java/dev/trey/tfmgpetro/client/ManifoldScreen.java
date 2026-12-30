package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.valve.ManifoldPanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Six lines, one for every side of a Manifold, see {@link ManifoldPanel}. The side whose line one points at lights up on the block. Changes apply at once. */
final class ManifoldScreen extends Screen {
    private static final int W = 270, TOP = 34, ROW = 22, H = TOP + 6 * ROW + 32;
    private static final int[] ORDER = {1, 0, 2, 3, 4, 5}; // the one on top first
    /** What the pointer is on; {@link ManifoldRenderer} asks. */
    static BlockPos litAt;
    static int litSide = -1;

    private ManifoldPanel.View view;
    private final EditBox[] shares = new EditBox[6];
    private final Button[] ways = new Button[6];
    /** Set while the window itself writes into the fields. */
    private boolean own;
    private int age;

    private ManifoldScreen(ManifoldPanel.View v) {
        super(Component.translatable("block.tfmgpetro.manifold"));
        view = v;
    }

    static void show(ManifoldPanel.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ManifoldScreen s && s.view.at().equals(v.at())) { s.view = v; s.fill(); }
        else if (v.open()) mc.setScreen(new ManifoldScreen(v));
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }
    private int row(int side) { for (int i = 0; i < 6; i++) if (ORDER[i] == side) return top() + TOP + i * ROW; return 0; }

    @Override
    protected void init() {
        for (int k = 0; k < 6; k++) {
            int side = k;
            EditBox b = shares[k] = new EditBox(font, left() + 142, row(k) + 2, 34, 16, Component.translatable("tfmgpetro.manifold.share"));
            b.setMaxLength(3);
            b.setFilter(s -> s.chars().allMatch(c -> c >= '0' && c <= '9'));
            b.setResponder(s -> { if (!own && !s.isEmpty()) send(side, ManifoldPanel.SHARE, Math.min(100, Integer.parseInt(s))); });
            addRenderableWidget(b);
            ways[k] = addRenderableWidget(Button.builder(Component.empty(), x -> send(side, ManifoldPanel.INLET, view.rows().get(side).in() ? 0 : 1)).bounds(left() + 216, row(k) + 1, 46, 18).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 - 50, top() + H - 26, 100, 20).build());
        fill();
    }

    /** What the server says goes into the fields, but not over what is being typed. */
    private void fill() {
        own = true;
        for (int i = 0; i < 6; i++) {
            if (shares[i] == null) break;
            var r = view.rows().get(i);
            if (!shares[i].isFocused()) shares[i].setValue(Integer.toString(r.share()));
            shares[i].visible = !r.in();
            ways[i].setMessage(Component.translatable(r.in() ? "tfmgpetro.manifold.way_in" : "tfmgpetro.manifold.way_out"));
        }
        own = false;
    }

    private void send(int side, int what, int value) { PacketDistributor.sendToServer(new ManifoldPanel.Edit(view.at(), side, what, value)); }

    private int over(double x, double y) {
        if (x < left() || x >= left() + W) return -1;
        for (int i = 0; i < 6; i++) if (y >= row(i) && y < row(i) + ROW) return i;
        return -1;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int side = over(x, y);
        if (side < 0 || view.rows().get(side).in() || sy == 0) return super.mouseScrolled(x, y, sx, sy);
        String had = shares[side].getValue();
        // Goes through the field, so it is sent like something typed.
        shares[side].setValue(Integer.toString(Math.clamp((had.isEmpty() ? 0 : Integer.parseInt(had)) + (sy > 0 ? 1 : -1) * (hasShiftDown() ? 1 : 5), 0, 100)));
        return true;
    }

    @Override public void tick() { if (++age % 20 == 0) send(0, ManifoldPanel.ASK, 0); }
    @Override public void removed() { litAt = null; litSide = -1; }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        int x = left(), y = top();
        g.fill(x, y, x + W, y + H, 0xE0202226);
        g.renderOutline(x, y, W, H, 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
        int on = over(mx, my);
        if (on >= 0) g.fill(x + 3, row(on), x + W - 3, row(on) + ROW - 2, 0xFF3A4048);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int x = left();
        litSide = over(mx, my);
        litAt = view.at();
        g.drawCenteredString(font, title, width / 2, top() + 5, 0xFFFFFF);
        g.drawString(font, Component.translatable("tfmgpetro.manifold.share"), x + 142, top() + 22, 0xFF9AA3AA, false);
        for (int i = 0; i < 6; i++) {
            var r = view.rows().get(i);
            int y = row(i);
            dot(g, x + 8, y + 5, 0xFF000000 | r.color());
            boolean free = r.what().getString().isEmpty();
            String name = free ? Component.translatable("tfmgpetro.manifold.free").getString() : r.what().getString();
            if (font.width(name) > 114) name = font.plainSubstrByWidth(name, 108) + "...";
            g.drawString(font, name, x + 23, y + 6, free ? 0xFF7C858C : 0xFFFFFFFF, false);
            if (!r.in()) g.drawString(font, r.percent() < 0 ? "-" : r.percent() + "%", x + 182, y + 6, 0xFF56D678, false);
        }
    }

    /** Round, nine pixels wide. */
    private static void dot(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 2, y, x + 7, y + 9, color);
        g.fill(x + 1, y + 1, x + 8, y + 8, color);
        g.fill(x, y + 2, x + 9, y + 7, color);
    }
}
