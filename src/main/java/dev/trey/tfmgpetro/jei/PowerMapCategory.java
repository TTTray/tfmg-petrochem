package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.power.Wires;
import dev.trey.tfmgpetro.power.Worth;
import dev.trey.tfmgpetro.power.Worth.Kind;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Rotation on top, the watts of Power Grid at the left, FE at the right, and on the ways between them what does it and at what price. */
final class PowerMapCategory implements IRecipeCategory<PowerMapCategory.Map> {
    record Map() {}
    static final RecipeType<Map> TYPE = RecipeType.create(TfmgPetro.MODID, "power_map", Map.class);
    private static final int W = 190, SU = 0xFF9A6B1F, WATT = 0xFF2B66A8, FE = 0xFFA8362B, TEXT = 0xFF404040, DIM = 0xFF707070;

    /** A step on the map: which machines do it, where their slot is, and what one of the first thing is worth. */
    private record Step(Kind from, Kind to, int x, int y) {}
    private static List<Step> steps() {
        Step make = new Step(Kind.SU, Kind.FE, 106, 17), use = new Step(Kind.FE, Kind.SU, 106, 37);
        return Wires.ON ? List.of(new Step(Kind.SU, Kind.WATT, 8, 17), new Step(Kind.WATT, Kind.SU, 8, 37), make, use, new Step(Kind.WATT, Kind.FE, 48, 57), new Step(Kind.FE, Kind.WATT, 48, 77)) : List.of(make, use);
    }

    private final IDrawable icon, slot;

    PowerMapCategory(IGuiHelper g) {
        icon = g.createDrawableItemStack(Power.PYLON.toStack());
        slot = g.getSlotDrawable();
    }

    @Override public RecipeType<Map> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("tfmgpetro.jei.power_map"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return W; }
    @Override public int getHeight() { return 130; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder b, Map m, IFocusGroup f) {
        for (Step s : steps()) {
            var items = Worth.ways(s.from, s.to).stream().map(Worth.Way::machine).toList();
            if (!items.isEmpty()) b.addSlot(RecipeIngredientRole.INPUT, s.x + 1, s.y + 1).setBackground(slot, -1, -1).addItemStacks(items);
        }
    }

    private static void box(GuiGraphics g, Font font, String s, int x, int y, int w, int color) {
        g.fill(x, y, x + w, y + 15, 0xFF202020);
        g.fill(x + 1, y + 1, x + w - 1, y + 14, color);
        g.drawString(font, s, x + (w - font.width(s)) / 2, y + 4, 0xFFFFFFFF, true);
    }

    /** What one of it takes or gives, a range if the machines differ. */
    private static String[] says(Step s) {
        var rates = Worth.ways(s.from, s.to).stream().mapToDouble(Worth.Way::rate).summaryStatistics();
        if (rates.getCount() == 0) return new String[]{"no machine", "for this"};
        // Making is told as a price: that much rotation for one.
        boolean price = s.from == Kind.SU;
        double lo = price ? 1 / rates.getMax() : rates.getMin(), hi = price ? 1 / rates.getMin() : rates.getMax();
        String unit = price || s.to == Kind.SU ? " SU" : s.to == Kind.WATT ? " W" : " FE/t", one = "1 " + (price ? s.to : s.from).name().replace("WATT", "W").replace("FE", "FE/t");
        return new String[]{one + (price ? " takes" : " gives"), (hi - lo < lo * 0.01 ? "" : Worth.show(lo) + "-") + Worth.show(hi) + unit};
    }

    private static void arrow(GuiGraphics g, int x, int y, int dx, int dy, int color) {
        for (int i = 0; i < 4; i++) if (dx == 0) g.fill(x - i, y - dy * i, x + i + 1, y - dy * i + 1, color); else g.fill(x - dx * i, y - i, x - dx * i + 1, y + i + 1, color);
        if (dx == 0) g.fill(x, Math.min(y, y - dy * 9), x + 1, Math.max(y, y - dy * 9), color); else g.fill(Math.min(x, x - dx * 9), y, Math.max(x, x - dx * 9), y + 1, color);
    }

    @Override
    public void draw(Map m, IRecipeSlotsView v, GuiGraphics g, double mx, double my) {
        Font font = Minecraft.getInstance().font;
        box(g, font, "ROTATION", 0, 0, W, SU);
        if (Wires.ON) box(g, font, "WATTS", 0, 59, 44, WATT);
        box(g, font, "FE", 146, 59, 44, FE);
        for (Step s : steps()) {
            String[] t = says(s);
            int color = s.from == Kind.SU ? SU : s.from == Kind.WATT ? WATT : FE;
            g.drawString(font, t[0], s.x + 21, s.y + 1, DIM, false);
            g.drawString(font, t[1], s.x + 21, s.y + 10, TEXT, false);
            if (s.y < 50) arrow(g, s.x - 5, s.from == Kind.SU ? s.y + 14 : s.y + 3, 0, s.from == Kind.SU ? 1 : -1, color);
            else if (s.from == Kind.WATT) arrow(g, 142, 66, 1, 0, color); else arrow(g, 34, 86, -1, 0, color);
        }
        g.fill(0, 97, W, 98, 0xFF909090);
        g.drawString(font, "Rotation back, before friction", 0, 100, DIM, false);
        int y = 110;
        if (Wires.ON) {
            y = line(g, font, "Over wires", Worth.back(Kind.WATT), 0, y, y);
            line(g, font, "Over FE", Worth.back(Kind.FE), 100, y - 10, y);
            line(g, font, "Wires to FE", Worth.back(Kind.WATT, Kind.FE), 0, y, y);
            line(g, font, "FE to wires", Worth.back(Kind.FE, Kind.WATT), 100, y, y);
        } else line(g, font, "Over FE", Worth.back(Kind.FE), 0, y, y);
    }

    private static int line(GuiGraphics g, Font font, String way, double part, int x, int y, int from) {
        if (part <= 0) return from + 10;
        String s = Math.round(part * 100) + "%";
        g.drawString(font, way, x, y, TEXT, false);
        g.drawString(font, s, x + 90 - font.width(s), y, part > 1.005 ? 0xFFC02010 : 0xFF2C7A2C, false);
        return from + 10;
    }
}
