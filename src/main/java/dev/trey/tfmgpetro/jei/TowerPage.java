package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.unit.Job;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The page of a tower: one looks into it. What goes in is on the left, each product leaves at its height on the right, the trays between them are drawn, and below is what one needs to build it. */
final class TowerPage {
    private static final int X = 54, WIDE = 32, TOP = 8, RIGHT = 100;

    /** Of the wall. With what is below it must stay under 152, or a small window cuts the page off. */
    private static int tall(UnitKind k) { return k == UnitKind.COLUMN ? 108 : 80; }
    static int height(UnitKind k) { return TOP + tall(k) + 34; }

    /** Layers of what is inside. */
    static int layers(UnitKind k, Job j) { return k == UnitKind.COLUMN ? Math.max(k.layers(), Math.max(j.out().size() - 2, (j.blocks() + 2) / 3)) : k.layers(); }
    /** With room to stand between them, as at the test tower. */
    static int rings(int layers) { return layers * 3 + 2; }

    private static int row(UnitKind k, int i, int of) { return TOP + tall(k) * (2 * (k == UnitKind.COLUMN ? of - 1 - i : i) + 1) / (2 * of) - 9; }
    /** Feeds from below: the feed itself lowest, what helps it above, what comes back on top. */
    private static int in(UnitKind k, int i) { return TOP + tall(k) - 19 - i * 19; }

    static void slots(UnitCategory c, UnitKind k, IRecipeLayoutBuilder b, Job j, IDrawable slot) {
        c.put(b, RecipeIngredientRole.INPUT, 4, in(k, 0), j.like());
        int n = 1;
        for (var e : c.extras(j)) c.put(b, RecipeIngredientRole.INPUT, 4, in(k, n++), List.of(e.what()));
        for (var e : c.returns(j)) c.put(b, RecipeIngredientRole.OUTPUT, 4, in(k, n++), List.of(e.what()));
        for (int i = 0; i < j.out().size(); i++) c.put(b, RecipeIngredientRole.OUTPUT, RIGHT, row(k, i, j.out().size()), List.of(j.out().get(i)));
        int layers = layers(k, j), x = 4, y = height(k) - 18;
        ItemStack inside = (k == UnitKind.COLUMN ? Units.TRAY.get() : Units.of(k).item().get()).asItem().getDefaultInstance();
        for (ItemStack s : List.of(Units.BASE.toStack(16), Units.SHELL.toStack().copyWithCount(12 * rings(layers) - 2 - j.out().size() + (k == UnitKind.COLUMN && layers < j.out().size() - 1 ? 1 : 0)), Units.HATCH.toStack(2), inside.copyWithCount(4 * layers), Units.HEAD.toStack(), Units.OUTLET.toStack(j.out().size()))) {
            b.addSlot(RecipeIngredientRole.CATALYST, x + 1, y + 1).setBackground(slot, -1, -1).addItemStack(s);
            x += 27;
        }
    }

    private static TextureAtlasSprite sprite(String id) { return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.parse(id)); }
    /** @param to right or left */
    private static void arrow(GuiGraphics g, int x0, int x1, int y, boolean to) {
        g.fill(x0, y, x1, y + 1, 0xFF606468);
        int tip = to ? x1 - 1 : x0;
        for (int i = 1; i < 4; i++) { int x = to ? tip - i : tip + i; g.fill(x, y - i, x + 1, y + i + 1, 0xFF606468); }
    }

    static void draw(UnitCategory c, UnitKind k, Job j, GuiGraphics g) {
        var font = Minecraft.getInstance().font;
        int all = j.out().size(), layers = layers(k, j), bottom = TOP + tall(k);
        // wall, dome and foot
        TextureAtlasSprite wall = sprite("tfmg:block/steel_fluid_tank"), steel = sprite("tfmg:block/steel_block");
        for (int y = TOP; y < bottom; y += 16) for (int x = 0; x < WIDE; x += 16) g.blit(X + x, Math.min(y, bottom - 16), 0, 16, 16, wall);
        g.fill(X, TOP - 1, X + WIDE, TOP, 0xFF1C1F22);
        g.fill(X + 3, TOP - 4, X + WIDE - 3, TOP - 1, 0xFF4A5055);
        g.fill(X + 8, TOP - 7, X + WIDE - 8, TOP - 4, 0xFF5C636A);
        g.blit(X - 2, bottom, 0, 16, 4, steel); g.blit(X + 12, bottom, 0, 16, 4, steel); g.blit(X + WIDE - 14, bottom, 0, 16, 4, steel);
        // the inside
        g.fill(X + 4, TOP + 2, X + WIDE - 4, bottom - 1, 0xFF23272A);
        for (int gap = 0; gap < all - 1; gap++) { // between two outputs, from the lowest up
            int lines = Math.clamp(k == UnitKind.COLUMN ? layers / Math.max(1, all - 1) : layers / Math.max(1, all - 1), 1, 3);
            int step = tall(k) / all, from = bottom - step / 2 - gap * step;
            for (int l = 0; l < lines; l++) {
                int y = from - step * (l + 1) / (lines + 1);
                g.fill(X + 4, y, X + WIDE - 4, y + 2, 0xFFC27058);
                for (int x = X + 7; x < X + WIDE - 6; x += 6) g.fill(x, y - 1, x + 2, y, 0xFFE0B45A);
            }
        }
        // out
        for (int i = 0; i < all; i++) {
            int y = row(k, i, all) + 9;
            g.fill(X + WIDE - 1, y - 3, X + WIDE + 3, y + 3, 0xFF7A8087);
            g.fill(X + WIDE + 3, y - 4, X + WIDE + 5, y + 4, 0xFFB9BEC4);
            arrow(g, X + WIDE + 5, RIGHT - 1, y, true);
            g.drawString(font, j.out().get(i).getAmount() + " mB", RIGHT + 21, y - 4, 0xFF404040, false);
        }
        // in
        int n = 1;
        side(g, k, 0, j.amount() + "", null, true);
        for (var e : c.extras(j)) side(g, k, n++, e.what().getAmount() + "", e.note(), true);
        for (var e : c.returns(j)) side(g, k, n++, e.what().getAmount() + "", e.note(), false);
        // what to build
        Component inside = Units.of(k).item().get().getDescription();
        String rate = k == UnitKind.COLUMN ? Config.unitColumnRate() + "" : k == UnitKind.QUENCH ? Config.unitQuenchRate() / 2 + "" : Math.round(dev.trey.tfmgpetro.unit.Gear.of(k).rate()) + "";
        g.drawString(font, k == UnitKind.COLUMN ? Component.translatable("tfmgpetro.jei.trays", layers, rings(layers), rate) : Component.translatable("tfmgpetro.jei.layers", layers, inside, rings(layers), rate), 4, bottom + 6, 0xFF404040, false);
        if (k == UnitKind.COLUMN && !j.cold()) { g.drawString(font, Component.translatable("tfmgpetro.jei.heat"), 4, TOP + 2, 0xFF808080, false); g.drawString(font, Component.translatable("tfmgpetro.jei.heat2"), 4, TOP + 12, 0xFF808080, false); }
    }
    private static void side(GuiGraphics g, UnitKind k, int i, String amount, String note, boolean in) {
        var font = Minecraft.getInstance().font;
        int y = in(k, i);
        g.drawString(font, amount, 24, y + 1, 0xFF404040, false);
        if (note == null) arrow(g, 24, X - 1, y + 13, in);
        else g.drawString(font, note, 24, y + 10, 0xFF808080, false);
    }

    private TowerPage() {}
}
