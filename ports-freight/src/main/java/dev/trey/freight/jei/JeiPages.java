package dev.trey.freight.jei;

import dev.trey.freight.Freight;
import dev.trey.freight.Prices;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Locale;

/** What can be ordered at a dock and what it pays. */
@JeiPlugin
public final class JeiPages implements IModPlugin {
    private static final RecipeType<Prices.Entry> TYPE = RecipeType.create(Freight.MODID, "dock", Prices.Entry.class);
    private static IJeiRuntime runtime;

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(Freight.MODID, "jei"); }
    @Override public void registerCategories(IRecipeCategoryRegistration r) { r.addRecipeCategories(new Orders(r.getJeiHelpers().getGuiHelper())); }
    @Override public void onRuntimeAvailable(IJeiRuntime r) { runtime = r; }

    @Override
    public void registerRecipes(IRecipeRegistration r) {
        r.addRecipes(TYPE, Prices.all());
        r.addIngredientInfo(Freight.CRATE.toStack(), VanillaTypes.ITEM_STACK, Component.translatable("portsfreight.jei.crate"));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        r.addRecipeCatalyst(Freight.BOAT_ITEM.toStack(), TYPE);
        r.addRecipeCatalyst(Freight.AIR_ITEM.toStack(), TYPE);
    }

    /** Screenshot test. */
    public static void open() { runtime.getRecipesGui().showTypes(List.of(TYPE)); }

    /** A middling order for one thing, and everything it can be paid with. */
    private static final class Orders implements IRecipeCategory<Prices.Entry> {
        private static final int PER_ROW = 8;
        private final IDrawable icon, slot;

        Orders(IGuiHelper g) {
            icon = g.createDrawableItemStack(Freight.BOAT_ITEM.toStack());
            slot = g.getSlotDrawable();
        }

        @Override public RecipeType<Prices.Entry> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Component.translatable("portsfreight.jei.dock"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 164; }
        @Override public int getHeight() { return 116; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder b, Prices.Entry e, IFocusGroup f) {
            var in = b.addSlot(RecipeIngredientRole.INPUT, 5, 3).setBackground(slot, -1, -1);
            if (e.item().isEmpty()) in.setFluidRenderer(1, false, 16, 16).addIngredients(NeoForgeTypes.FLUID_STACK, List.of(e.fluid())); else in.addItemStack(e.item());
            for (int i = 0; i < Math.min(e.pays().size(), 3 * PER_ROW); i++) b.addSlot(RecipeIngredientRole.OUTPUT, 5 + i % PER_ROW * 19, 36 + i / PER_ROW * 19).setBackground(slot, -1, -1).addItemStack(e.pays().get(i));
            for (int i = 0; i < Math.min(e.huge().size(), 2); i++) b.addSlot(RecipeIngredientRole.OUTPUT, 5 + i * 76, 96).setBackground(slot, -1, -1).addItemStack(e.huge().get(i));
        }

        @Override
        public void draw(Prices.Entry e, IRecipeSlotsView s, GuiGraphics g, double mx, double my) {
            var font = Minecraft.getInstance().font;
            g.drawString(font, "A usual order: " + (e.item().isEmpty() ? String.format(Locale.ROOT, "%,d buckets", e.amount() / 1000) : e.amount() + " pieces"), 26, 7, 0xFF404040, false);
            g.drawString(font, e.pays().isEmpty() ? "pays into your account" : e.pays().size() == 1 ? "pays:" : "pays one of these:", 4, 25, 0xFF808080, false);
            if (e.huge().isEmpty()) return;
            g.drawString(font, "Huge orders:", 4, 85, 0xFF808080, false);
            for (int i = 0; i < Math.min(e.huge().size(), 2); i++) g.drawString(font, String.format(Locale.ROOT, "%,d B", e.buckets().get(i)), 26 + i * 76, 100, 0xFF404040, false);
        }
    }
}
