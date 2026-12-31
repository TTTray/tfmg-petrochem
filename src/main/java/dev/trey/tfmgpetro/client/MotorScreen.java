package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.motor.MotorPanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** What you get for clicking a motor with an empty hand. Changes apply at once. */
final class MotorScreen extends Screen {
    private static final int W = 230, H = 186;
    private MotorPanel.View view;
    private int speed, age, rated;
    private boolean on, dirty, picked;

    private MotorScreen(MotorPanel.View v) {
        super(text("title"));
        view = v;
        speed = v.speed();
        on = v.on();
        rated = v.rated();
    }

    static void show(MotorPanel.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof MotorScreen s && s.view.at().equals(v.at())) s.view = v;
        else if (v.open()) mc.setScreen(new MotorScreen(v));
    }

    private static Component text(String key, Object... args) { return Component.translatable("tfmgpetro.motor." + key, args); }

    @Override
    protected void init() {
        int x = (width - W) / 2 + 10, y = (height - H) / 2 + 58, w = W - 20;
        Speed slider = addRenderableWidget(new Speed(x, y, w));
        int b = (w - 12) / 5;
        int[] steps = {-16, -1, 0, 1, 16};
        for (int i = 0; i < 5; i++) {
            int d = steps[i];
            addRenderableWidget(Button.builder(d == 0 ? text(on ? "stop" : "start") : Component.literal((d > 0 ? "+" : "") + d), btn -> {
                if (d == 0) {
                    on = !on;
                    btn.setMessage(text(on ? "stop" : "start"));
                } else slider.to(speed + d);
                dirty = true;
                send();
            }).bounds(x + i * (b + 3), y + 24, b, 20).build());
        }
        // The volts it is made for: the same steps as on the dial at the motor.
        int[] volts = minecraft.level != null && minecraft.level.getBlockEntity(view.at()) instanceof dev.trey.tfmgpetro.motor.MotorBlockEntity m ? m.kind.steps(view.kit()) : dev.trey.tfmgpetro.motor.MotorKind.LARGE.steps(view.kit());
        for (int i = 0, each = (w + 3) / volts.length; i < volts.length; i++) {
            int v = volts[i];
            Button one = Button.builder(Component.literal(dev.trey.tfmgpetro.motor.MotorBlockEntity.show(v)), btn -> { rated = v; dirty = picked = true; send(); rebuildWidgets(); }).bounds(x + i * each, y + 60, each - 3, 20).build();
            one.active = v != rated;
            addRenderableWidget(one);
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> onClose()).bounds(x + w / 2 - 50, y + 98, 100, 20).build());
    }

    @Override
    public void tick() {
        if (++age % 5 == 0 && dirty || age % 10 == 0) send(); // the volts are read live
    }

    private void send() {
        PacketDistributor.sendToServer(new MotorPanel.Edit(view.at(), dirty, speed, on, picked ? rated : 0));
        dirty = picked = false;
    }

    @Override public void removed() { if (dirty) send(); }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(x, y, x + W, y + H, 0xE0202226);
        g.renderOutline(x, y, W, H, 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
        // the buffer
        int full = W - 22, part = (int) ((long) full * view.energy() / Math.max(1, view.buffer()));
        g.fill(x + 10, y + 38, x + W - 10, y + 50, 0xFF101416);
        g.fill(x + 11, y + 39, x + 11 + part, y + 49, 0xFF8E2A22);
        g.fill(x + 11, y + 39, x + 11 + part, y + 42, 0xFFC04A3C);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int y = (height - H) / 2;
        g.drawCenteredString(font, title, width / 2, y + 5, 0xFFFFFF);
        var status = font.split(view.status(), W - 16);
        for (int i = 0; i < Math.min(2, status.size()); i++) g.drawCenteredString(font, status.get(i), width / 2, y + (status.size() > 1 ? 19 + 9 * i : 24), 0xFFFFFF);
        // Beside the setting: what is really there, and what it runs on.
        String set = dev.trey.tfmgpetro.motor.MotorBlockEntity.show(view.rated());
        g.drawCenteredString(font, view.volts() < 0 ? text("window.novolts", set) : text("window.volts", set, dev.trey.tfmgpetro.motor.MotorBlockEntity.show(view.volts())), width / 2, y + 106, 0xFFA8B0B4);
        var on = font.split(view.runsOn(), W - 16);
        if (!on.isEmpty()) g.drawCenteredString(font, on.getFirst(), width / 2, y + 141, 0xFF8FD0E8);
        g.drawCenteredString(font, text("stored", view.energy(), view.buffer()), width / 2, y + 40, 0xFFFFFF);
    }

    private final class Speed extends AbstractSliderButton {
        Speed(int x, int y, int w) {
            super(x, y, w, 20, text("speed", speed), (speed + 256) / 512.0);
        }

        void to(int rpm) {
            speed = Math.clamp(rpm, -256, 256);
            value = (speed + 256) / 512.0;
            updateMessage();
        }

        @Override protected void updateMessage() { setMessage(text("speed", speed)); }

        @Override
        protected void applyValue() {
            // Dragging moves in steps of eight, the buttons below are for the rest.
            speed = Math.clamp(Math.round((value * 512 - 256) / 8) * 8, -256, 256);
            dirty = true;
        }
    }
}
