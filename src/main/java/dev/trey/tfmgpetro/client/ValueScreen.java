package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.plant.ValuePanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** One slider, see {@link ValuePanel}. Changes apply at once. */
final class ValueScreen extends Screen {
    private static final int W = 230, H = 106;
    private ValuePanel.View view;
    private int value, age;
    private boolean dirty;

    private ValueScreen(ValuePanel.View v) {
        super(v.title());
        view = v;
        value = v.value();
    }

    static void show(ValuePanel.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ValueScreen s && s.view.at().equals(v.at()) && s.view.part() == v.part()) s.view = v;
        else if (v.open()) mc.setScreen(new ValueScreen(v));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2 + 10, y = (height - H) / 2 + 44, w = W - 20, most = Math.max(1, view.most());
        addRenderableWidget(new AbstractSliderButton(x, y, w, 20, label(), value / (double) most) {
            @Override protected void updateMessage() { setMessage(label()); }

            @Override
            protected void applyValue() {
                // The slider has a field of its own that is called value, where its handle is: 0 to 1.
                ValueScreen.this.value = ValuePanel.snap(value, most, view.step());
                dirty = true;
            }

            @Override
            public boolean mouseScrolled(double x, double y, double sx, double sy) {
                int now = Math.clamp(ValueScreen.this.value + (sy > 0 ? 1L : -1L) * view.step(), 0, most);
                if (now == ValueScreen.this.value) return true;
                ValueScreen.this.value = now;
                value = now / (double) most;
                dirty = true;
                updateMessage();
                return true;
            }
        });
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(x + w / 2 - 50, y + 30, 100, 20).build());
    }

    private Component label() { return Component.translatable(view.unit(), value); }

    @Override
    public void tick() {
        if (++age % 5 == 0 && dirty || age % 20 == 0) send();
    }

    private void send() {
        PacketDistributor.sendToServer(new ValuePanel.Edit(view.at(), dirty, value, view.part()));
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
        g.drawCenteredString(font, view.status(), width / 2, y + 27, 0xFFFFFF);
    }
}
