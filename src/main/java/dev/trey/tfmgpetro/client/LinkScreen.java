package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.dcs.DcsNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** Type a plant code and give the thing a tag. */
final class LinkScreen extends Screen {
    private static final int W = 230;
    private DcsNet.View view;
    private EditBox code, tag;

    private LinkScreen(DcsNet.View v) {
        super(text("link"));
        view = v;
    }

    private static Component text(String key) { return Component.translatable("tfmgpetro.dcs." + key); }

    static void show(DcsNet.View v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof LinkScreen s && s.view.at().equals(v.at())) {
            String c = s.code.getValue(), t = s.tag == null ? "" : s.tag.getValue();
            s.view = v;
            s.rebuildWidgets();
            if (v.data().getInt("Code") == 0 && !v.data().getString("Message").equals("unlinked")) { // keep what was typed
                s.code.setValue(c);
                if (s.tag != null) s.tag.setValue(t);
            }
        } else mc.setScreen(new LinkScreen(v));
    }

    private boolean device() { return view.data().contains("Kind"); }
    private boolean linked() { return view.data().getInt("Code") != 0; }
    private int high() { return 104 + (device() ? 24 : 0) + (view.data().getInt("Kept") >= 0 && view.data().contains("Kept") ? 24 : 0); }

    @Override
    protected void init() {
        var d = view.data();
        int x = (width - W) / 2, y = (height - high()) / 2 + 28;
        int now = linked() ? d.getInt("Code") : d.getInt("Guess");
        code = addRenderableWidget(new EditBox(font, x + 90, y, W - 100, 18, text("plant_code")));
        code.setMaxLength(4);
        code.setFilter(s -> s.chars().allMatch(Character::isDigit));
        code.setValue(now == 0 ? "" : String.valueOf(now));
        y += 24;
        tag = null;
        if (device()) {
            tag = addRenderableWidget(new EditBox(font, x + 90, y, W - 100, 18, text("tag")));
            tag.setMaxLength(16);
            tag.setValue(linked() ? d.getString("Tag") : d.getString("GuessTag"));
            y += 24;
        }
        if (d.contains("Kept") && d.getInt("Kept") >= 0) {
            addRenderableWidget(Button.builder(text(d.getInt("Kept") == 1 ? "keep_on" : "keep_off"), b -> send("keep")).bounds(x + 10, y, W - 20, 18).build());
            y += 24;
        }
        int b = (W - 30) / 3;
        y += 14;
        addRenderableWidget(Button.builder(text("do_link"), z -> send("link")).bounds(x + 10, y, b, 20).build());
        addRenderableWidget(Button.builder(text("unlink"), z -> send("unlink")).bounds(x + 15 + b, y, b, 20).build()).active = device() && linked();
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, z -> onClose()).bounds(x + 20 + 2 * b, y, b, 20).build());
        setInitialFocus(now == 0 ? code : tag == null ? code : tag);
    }

    private void send(String verb) { PacketDistributor.sendToServer(new DcsNet.Act(view.at(), verb, verb.equals("keep") ? List.of() : List.of(code.getValue(), tag == null ? "" : tag.getValue()))); }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key != 257 && key != 335) return super.keyPressed(key, scan, mods);
        send("link");
        return true;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        int x = (width - W) / 2, y = (height - high()) / 2;
        g.fill(x, y, x + W, y + high(), 0xE0202226);
        g.renderOutline(x, y, W, high(), 0xFF6B7075);
        g.fill(x + 1, y + 1, x + W - 1, y + 18, 0xFF33373C);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int x = (width - W) / 2, y = (height - high()) / 2;
        g.drawCenteredString(font, title, width / 2, y + 5, 0xFFFFFF);
        g.drawString(font, text("plant_code"), x + 12, y + 33, 0xD0D6DA);
        if (device()) g.drawString(font, text("tag"), x + 12, y + 57, 0xD0D6DA);
        String m = view.data().getString("Message");
        boolean good = m.equals("linked") || m.equals("unlinked");
        if (!m.isEmpty()) g.drawCenteredString(font, text(m), width / 2, y + high() - 50, good ? 0x56D678 : 0xFF7060);
        else if (linked()) g.drawCenteredString(font, text("linked"), width / 2, y + high() - 50, 0x56D678);
    }
}
