package dev.trey.freight.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Locale;

/** What both windows are made of. */
abstract class Panel extends Screen {
    static final int TEXT = 0xFFE8EDF0, DIM = 0xFF8A989F, GOLD = 0xFFF2C21A, GREEN = 0xFF56D678, RED = 0xFFE0705C, AMBER = 0xFFE08A3C, W = 344, H = 222;
    int x, y, mouseX, mouseY;
    private int age;
    Component tip;
    /** What the buttons depend on. */
    String made = "";

    Panel(Component title) { super(title); }

    abstract String key();
    abstract void send(String verb, int n, String s);
    abstract void buttons();
    abstract void paint(GuiGraphics g);

    @Override
    protected final void init() {
        made = key();
        x = (width - W) / 2;
        y = (height - H) / 2;
        buttons();
    }

    /** Typing is not thrown away by news from the server. */
    void news() { if (!key().equals(made) && !(getFocused() instanceof EditBox e && e.isFocused() && children().contains(e))) rebuildWidgets(); }

    Button button(String s, int bx, int by, int w, Runnable r) { return addRenderableWidget(Button.builder(Component.literal(s), b -> { setFocused(null); r.run(); }).bounds(bx, by, w, 18).build()); }

    EditBox field(int bx, int by, int w, String value, int most) {
        EditBox e = addRenderableWidget(new EditBox(font, bx, by + 1, w, 16, Component.empty()));
        e.setMaxLength(most);
        e.setValue(value);
        e.moveCursorToStart(false);
        return e;
    }

    void tabs(String[][] all, String now, java.util.function.Consumer<String> to) {
        int at = x + 4, w = (W - 8) / all.length;
        for (String[] t : all) {
            button(t[1], at, y + 20, w - 2, () -> to.accept(t[0])).active = !t[0].equals(now);
            at += w;
        }
    }

    @Override public void tick() { if (++age % 10 == 0) send("poll", 0, ""); }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(x, y, x + W, y + H, 0xF0202226);
        g.renderOutline(x, y, W, H, 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        mouseX = mx;
        mouseY = my;
        tip = null;
        paint(g);
        if (tip != null) g.renderTooltip(font, font.split(tip, 220), mx, my);
    }

    boolean over(int bx, int by, int w, int h) { return mouseX >= bx && mouseX < bx + w && mouseY >= by && mouseY < by + h; }
    /** Over as many lines as it takes. @return where the next one goes */
    int wrap(GuiGraphics g, String s, int bx, int by, int color, int w) {
        for (var part : font.split(Component.literal(s), w)) { g.drawString(font, part, bx, by, color, false); by += 11; }
        return by;
    }

    void text(GuiGraphics g, String s, int bx, int by, int color) { g.drawString(font, s, bx, by, color, false); }

    /** Cut to fit, and told in full to whoever points at it. */
    void text(GuiGraphics g, String s, int bx, int by, int color, int w) {
        boolean fits = font.width(s) <= w;
        g.drawString(font, fits ? s : font.plainSubstrByWidth(s, w - 6) + "..", bx, by, color, false);
        if (!fits && over(bx, by, w, 9)) tip = Component.literal(s);
    }

    void right(GuiGraphics g, String s, int to, int by, int color) { g.drawString(font, s, to - font.width(s), by, color, false); }

    static FluidStack fluid(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r == null || BuiltInRegistries.FLUID.get(r) == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(BuiltInRegistries.FLUID.get(r), 1000); }
    static ItemStack item(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(r)); }
    static String nameOf(String id) { return !fluid(id).isEmpty() ? fluid(id).getHoverName().getString() : item(id).isEmpty() ? id : item(id).getHoverName().getString(); }
    static String much(int n, boolean fluid) { return fluid ? n % 1000 == 0 || n >= 1_000_000 ? String.format(Locale.ROOT, "%,d", n / 1000) : String.format(Locale.ROOT, "%.1f", n / 1000.0) : String.format(Locale.ROOT, "%,d", n); }

    /** A payment with its picture. "bank" has a coin of its own. */
    void pay(GuiGraphics g, String pay, int n, String credits, int bx, int by, int w, int color) {
        boolean bank = pay.equals("bank");
        if (bank) { g.fill(bx + 3, by + 3, bx + 13, by + 13, 0xFFB98439); g.fill(bx + 4, by + 4, bx + 12, by + 12, 0xFFF1CF74); g.fill(bx + 7, by + 5, bx + 9, by + 11, 0xFF8D5F2A); }
        else g.renderItem(item(pay), bx, by);
        text(g, String.format(Locale.ROOT, "%,d ", n) + (bank ? credits : nameOf(pay)), bx + 20, by + 5, color, w - 20);
    }

    static void bar(GuiGraphics g, int bx, int by, int w, double part, int color) {
        g.fill(bx, by, bx + w, by + 2, 0xFF14181B);
        g.fill(bx, by, bx + (int) (w * Math.clamp(part, 0, 1)), by + 2, color);
    }

    static java.util.List<CompoundTag> list(CompoundTag d, String key) { return d.getList(key, 10).stream().map(t -> (CompoundTag) t).toList(); }
}
