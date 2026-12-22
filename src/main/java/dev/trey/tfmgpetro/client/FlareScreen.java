package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.ClientConfig;
import dev.trey.tfmgpetro.flare.FlarePanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** What you get for clicking a flare with an empty hand. Changes apply at once. */
final class FlareScreen extends Screen {
    private static final int W = 230, H = 196;
    private final FlarePanel.View view;
    private Component status;
    private int start, limit, size, redstone, age;
    private boolean dirty;

    private FlareScreen(FlarePanel.View v) {
        super(text("title"));
        view = v;
        status = v.status();
        start = v.settings().start();
        limit = v.settings().limit();
        size = v.settings().size();
        redstone = v.settings().redstone();
    }

    static void show(FlarePanel.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof FlareScreen s && s.view.cap().equals(v.cap())) s.status = v.status();
        else if (v.open()) mc.setScreen(new FlareScreen(v));
    }

    private static Component text(String key, Object... args) { return Component.translatable("tfmgpetro.flare." + key, args); }

    @Override
    protected void init() {
        int x = (width - W) / 2 + 10, y = (height - H) / 2 + 44, w = W - 20;
        int step = Math.max(1, view.most() / 20);
        addRenderableWidget(new Slider(x, y, w, 5, 100, 5, start, v -> text("start", v), v -> start = v));
        addRenderableWidget(new Slider(x, y + 24, w, step, step * 20, step, limit, v -> text("limit", v), v -> limit = v));
        addRenderableWidget(new Slider(x, y + 48, w, 25, view.largest(), 25, size, v -> text("size", v), v -> size = v));
        addRenderableWidget(CycleButton.<Integer>builder(v -> text("redstone." + v)).withValues(0, 1, 2).withInitialValue(redstone)
                .create(x, y + 72, w, 20, text("redstone"), (b, v) -> { redstone = v; dirty = true; }));
        // Not a setting of this flare: how you see all of them.
        addRenderableWidget(CycleButton.<ClientConfig.FlareGraphics>builder(v -> text("graphics." + v.name().toLowerCase(java.util.Locale.ROOT)))
                .withValues(ClientConfig.FlareGraphics.values()).withInitialValue(ClientConfig.flames()).create(x, y + 96, w, 20, text("graphics"), (b, v) -> ClientConfig.setFlames(v)));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x + w / 2 - 50, y + 124, 100, 20).build());
    }

    @Override
    public void tick() {
        // Not on every pixel of a drag. Asking again now and then keeps the status fresh.
        if (++age % 5 == 0 && dirty || age % 20 == 0) send();
    }

    private void send() {
        PacketDistributor.sendToServer(new FlarePanel.Edit(view.cap(), dirty, new FlarePanel.Settings(start, limit, size, redstone)));
        dirty = false;
    }

    @Override public void removed() { if (dirty) send(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(x, y, x + W, y + H, 0xE0202226);
        g.renderOutline(x, y, W, H, 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int y = (height - H) / 2;
        g.drawCenteredString(font, title, width / 2, y + 5, 0xFFFFFF);
        var lines = font.split(status, W - 20);
        for (int i = 0; i < Math.min(2, lines.size()); i++) g.drawCenteredString(font, lines.get(i), width / 2, y + (lines.size() > 1 ? 22 : 27) + 10 * i, 0xFFFFFF);
    }

    private final class Slider extends AbstractSliderButton {
        final int from, to, step;
        final IntFunction<Component> label;
        final IntConsumer set;

        Slider(int x, int y, int w, int from, int to, int step, int now, IntFunction<Component> label, IntConsumer set) {
            super(x, y, w, 20, label.apply(now), (now - from) / (double) (to - from));
            this.from = from;
            this.to = to;
            this.step = step;
            this.label = label;
            this.set = set;
        }

        private int number() { return Math.clamp(from + Math.round(value * (to - from) / step) * step, from, to); }
        @Override protected void updateMessage() { setMessage(label.apply(number())); }

        @Override
        protected void applyValue() {
            set.accept(number());
            dirty = true;
        }
    }
}
