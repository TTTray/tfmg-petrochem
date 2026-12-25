package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.trade.PriceList;
import dev.trey.tfmgpetro.trade.Trade;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** A middling order for one thing, and everything it can be paid with. */
final class DockCategory implements IRecipeCategory<PriceList.Entry> {
    static final RecipeType<PriceList.Entry> TYPE = RecipeType.create(TfmgPetro.MODID, "export_dock", PriceList.Entry.class);
    private static final int PER_ROW = 8;
    private final IDrawable icon, slot;

    DockCategory(IGuiHelper g) {
        icon = g.createDrawableItemStack(Trade.DOCK_ITEM.toStack());
        slot = g.getSlotDrawable();
    }

    @Override public RecipeType<PriceList.Entry> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Trade.DOCK_ITEM.get().getDescription(); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 164; }
    @Override public int getHeight() { return 116; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder b, PriceList.Entry e, IFocusGroup f) {
        var in = b.addSlot(RecipeIngredientRole.INPUT, 5, 3).setBackground(slot, -1, -1);
        if (e.item().isEmpty()) in.setFluidRenderer(1, false, 16, 16).addIngredients(NeoForgeTypes.FLUID_STACK, java.util.List.of(e.fluid())); else in.addItemStack(e.item());
        for (int i = 0; i < Math.min(e.pays().size(), 3 * PER_ROW); i++) b.addSlot(RecipeIngredientRole.OUTPUT, 5 + i % PER_ROW * 19, 36 + i / PER_ROW * 19).setBackground(slot, -1, -1).addItemStack(e.pays().get(i));
        for (int i = 0; i < Math.min(e.huge().size(), 2); i++) b.addSlot(RecipeIngredientRole.OUTPUT, 5 + i * 76, 96).setBackground(slot, -1, -1).addItemStack(e.huge().get(i));
    }

    @Override
    public void draw(PriceList.Entry e, IRecipeSlotsView s, GuiGraphics g, double mx, double my) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, "A usual order: " + (e.item().isEmpty() ? String.format(Locale.ROOT, "%,d buckets", e.amount() / 1000) : e.amount() + " pieces"), 26, 7, 0xFF404040, false);
        g.drawString(font, "pays one of these:", 4, 25, 0xFF808080, false);
        if (e.huge().isEmpty()) return;
        g.drawString(font, "Huge orders:", 4, 85, 0xFF808080, false);
        for (int i = 0; i < Math.min(e.huge().size(), 2); i++) g.drawString(font, String.format(Locale.ROOT, "%,d B", e.buckets().get(i)), 26 + i * 76, 100, 0xFF404040, false);
    }
}
