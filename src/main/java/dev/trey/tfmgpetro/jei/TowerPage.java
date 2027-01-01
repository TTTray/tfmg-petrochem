package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.unit.Job;
import dev.trey.tfmgpetro.unit.TowerPlan;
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

/** Six 18-pixel product slots, a footprint selector, then six parts with room for four-digit counts. */
final class TowerPage {
    static final int HEIGHT = 151;
    private static final int X = 55, EDGE = 85, RIGHT = 107, BUTTON = 109, PARTS = 123, INK = 0xFF383C40;

    static int button(double x, double y) {
        if (y >= BUTTON && y < BUTTON + 13) for (int n = 3; n <= 5; n++) {
            int start = (n - 3) * 26;
            if (x >= start && x < start + 25) return n;
        }
        return 0;
    }

    private static int in(int i) { return 89 - i * 19; }
    // Keep the output slots apart even when the first two rings are adjacent.
    private static int center(TowerPlan plan, int i) {
        int last = plan.outlets().size() - 1;
        if (last == 0) return 95;
        int top = plan.outlets().getLast().ring() > plan.rings() ? 9 : Math.min(19, 99 - last * 18);
        int highest = plan.outlets().getLast().ring();
        int center = 99;
        for (int n = 1; n <= i; n++) {
            int ring = plan.outlets().get(n).ring();
            int at = 99 - (ring - 1) * (99 - top) / Math.max(1, highest - 1);
            center = Math.clamp(at, top + 18 * (last - n), center - 18);
        }
        return center;
    }

    static void slots(UnitCategory c, UnitKind k, IRecipeLayoutBuilder b, Job j, IDrawable slot, TowerPlan plan) {
        c.put(b, RecipeIngredientRole.INPUT, 2, in(0), j.like());
        int n = 1;
        for (var e : c.extras(j)) c.put(b, RecipeIngredientRole.INPUT, 2, in(n++), List.of(e.what()));
        for (var e : c.returns(j)) c.put(b, RecipeIngredientRole.OUTPUT, 2, in(n++), List.of(e.what()));
        for (int i = 0; i < plan.outlets().size(); i++)
            c.put(b, RecipeIngredientRole.OUTPUT, RIGHT, center(plan, i) - 9, List.of(j.out().get(plan.outlets().get(i).product())));
        ItemStack inside = k == UnitKind.COLUMN ? Units.TRAY.toStack() : Units.of(k).item().toStack();
        int x = 5;
        // Keep JEI's ingredient links stable. Counts are drawn separately so a click updates them immediately.
        for (ItemStack s : List.of(Units.BASE.toStack(), Units.SHELL.toStack(), Units.HATCH.toStack(), inside, Units.HEAD.toStack(), Units.OUTLET.toStack())) {
            b.addSlot(RecipeIngredientRole.CATALYST, x + 1, PARTS + 1).setBackground(slot, -1, -1).addItemStack(s);
            x += 28;
        }
    }

    private static TextureAtlasSprite sprite(String id) { return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.parse(id)); }
    private static void arrow(GuiGraphics g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 1, INK);
        for (int i = 1; i < 4; i++) g.fill(x1 - i, y - i + 1, x1 - i + 1, y + i, INK);
    }

    private static void tray(GuiGraphics g, int y) {
        g.fill(X + 4, y, EDGE - 4, y + 2, 0xFFC27058);
        for (int x = X + 6; x < EDGE - 5; x += 6) g.fill(x, y - 1, x + 2, y, 0xFFE0B45A);
    }

    private static void interval(GuiGraphics g, int bottom, int top, int count) {
        if (count == 0) return;
        if (count <= 4 && (bottom - top) / (count + 1) >= 3) {
            for (int i = 1; i <= count; i++) tray(g, bottom - (bottom - top) * i / (count + 1));
            return;
        }
        int y = (top + bottom) / 2;
        tray(g, y - 6);
        tray(g, y + 6);
        for (int x : new int[]{X, EDGE - 4}) for (int i = 0; i < 4; i++)
            g.fill(x + i, y - i + 1, x + i + 1, y - i + 4, 0xFF23272A);
        g.drawCenteredString(Minecraft.getInstance().font, "x " + count, (X + EDGE) / 2, y - 4, 0xFFFFDF92);
    }

    static void draw(UnitCategory c, UnitKind k, Job j, GuiGraphics g, TowerPlan plan, int size, int hover) {
        var font = Minecraft.getInstance().font;
        var wall = sprite("tfmg:block/steel_fluid_tank");
        int top = center(plan, plan.outlets().size() - 1);
        boolean dome = plan.outlets().getLast().ring() > plan.rings();
        int start = dome ? top + 8 : top - 3;
        for (int y = start; y < 104; y += 16) for (int x : new int[]{X, EDGE - 16}) g.blit(x, Math.min(y, 88), 0, 16, 16, wall);
        g.fill(X + 4, start, EDGE - 4, 104, 0xFF23272A);
        g.fill(X + 3, start - 3, EDGE - 3, start, 0xFF4A5055);
        g.fill(X + 8, start - 6, EDGE - 8, start - 3, 0xFF696F76);
        g.fill(X - 2, 104, EDGE + 2, 108, 0xFF666B70);
        int ring = 0, bottom = 104;
        for (int i = 0; i < plan.outlets().size(); i++) {
            var out = plan.outlets().get(i);
            int y = center(plan, i);
            interval(g, bottom, Math.max(start, y), plan.between(ring, out.ring()));
            if (out.ring() > plan.rings()) {
                g.fill(67, y - 5, 73, start - 5, 0xFF747C86);
                g.fill(65, y - 6, 75, y - 4, INK);
                arrow(g, 73, RIGHT - 1, y - 3);
                g.drawString(font, Component.translatable("tfmgpetro.jei.head"), 81, y - 1, INK, false);
            } else {
                g.fill(EDGE - 2, y - 3, EDGE + 2, y + 3, 0xFF7A8087);
                arrow(g, EDGE + 2, RIGHT - 1, y + 4);
                String label = "" + out.ring();
                g.drawString(font, label, 96 - font.width(label) / 2, y - 6, INK, false);
            }
            g.drawString(font, j.out().get(out.product()).getAmount() + " mB", RIGHT + 20, y - 4, INK, false);
            bottom = y;
            ring = out.ring();
        }
        interval(g, bottom, start, plan.between(ring, plan.rings()));
        int n = 1;
        side(g, 0, j.amount(), null);
        for (var e : c.extras(j)) side(g, n++, e.what().getAmount(), e.note());
        for (var e : c.returns(j)) side(g, n++, e.what().getAmount(), e.note());
        var kit = plan.kit(size);
        g.drawString(font, Component.translatable(k == UnitKind.COLUMN ? "tfmgpetro.jei.tray_count" : "tfmgpetro.jei.layer_count", plan.trays().size()), 1, 1, INK, false);
        g.drawString(font, Component.translatable("tfmgpetro.jei.ring_count", plan.rings()), 1, 11, INK, false);
        int rate = k == UnitKind.COLUMN ? Config.unitColumnRate() * j.ease() : k == UnitKind.QUENCH ? Config.unitQuenchRate() / 2 : dev.trey.tfmgpetro.unit.Gear.of(k).rate();
        g.drawString(font, rate + " mB/t", 1, 21, INK, false);
        if (k == UnitKind.COLUMN && !j.cold()) {
            g.drawString(font, Component.translatable("tfmgpetro.jei.heat"), 1, 31, INK, false);
            g.drawString(font, Component.translatable("tfmgpetro.jei.heat2"), 1, 41, INK, false);
        }
        for (int f = 3; f <= 5; f++) {
            int x = (f - 3) * 26;
            g.fill(x, BUTTON, x + 25, BUTTON + 13, f == size ? 0xFF326257 : f == hover ? 0xFF697988 : 0xFF44494E);
            g.drawCenteredString(font, f + "x" + f, x + 12, BUTTON + 3, f == size ? 0xFFFFE398 : 0xFFFFFFFF);
        }
        g.drawString(font, Component.translatable("tfmgpetro.jei.refund", kit.returned()), 80, BUTTON + 3, INK, false);
        int x = 14;
        for (int count : new int[]{kit.bases(), kit.shells(), kit.hatches(), kit.inside(), kit.heads(), kit.outputs()}) {
            String label = Integer.toString(count);
            g.drawString(font, label, x - font.width(label) / 2, 142, INK, false);
            x += 28;
        }
    }

    private static void side(GuiGraphics g, int i, int amount, String note) {
        var font = Minecraft.getInstance().font;
        int y = in(i);
        g.drawString(font, "" + amount, 22, y + 1, INK, false);
        if (note == null) arrow(g, 22, X - 1, y + 13);
        else g.drawString(font, note, 22, y + 10, INK, false);
    }

    private TowerPage() {}
}
