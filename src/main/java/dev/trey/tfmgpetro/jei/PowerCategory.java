package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.power.Worth;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** What a single machine takes and gives. */
final class PowerCategory implements IRecipeCategory<Worth.Machine> {
    static final RecipeType<Worth.Machine> TYPE = RecipeType.create(TfmgPetro.MODID, "power", Worth.Machine.class);
    private final IDrawable icon, slot, arrow;

    PowerCategory(IGuiHelper g) {
        icon = g.createDrawableItemStack(new ItemStack(Motors.of(MotorKind.MEDIUM).item().get()));
        slot = g.getSlotDrawable();
        arrow = g.getRecipeArrow();
    }

    @Override public RecipeType<Worth.Machine> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("tfmgpetro.jei.power"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return 190; }
    @Override public int getHeight() { return 34; }
    @Override public void setRecipe(IRecipeLayoutBuilder b, Worth.Machine m, IFocusGroup f) { b.addSlot(RecipeIngredientRole.INPUT, 1, 3).setBackground(slot, -1, -1).addItemStack(m.item()); }

    @Override
    public void draw(Worth.Machine old, IRecipeSlotsView v, GuiGraphics g, double mx, double my) {
        // The settings may have changed since JEI made its list.
        Worth.Machine m = Worth.machines().stream().filter(x -> x.item().is(old.item().getItem())).findFirst().orElse(old);
        lines(g, m.in(), 24);
        arrow.draw(g, 92, 3);
        lines(g, m.out(), 122);
        g.drawString(Minecraft.getInstance().font, m.note(), 0, 24, 0xFF707070, false);
    }

    private static void lines(GuiGraphics g, List<String> l, int x) { for (int i = 0; i < l.size(); i++) g.drawString(Minecraft.getInstance().font, l.get(i), x, (l.size() == 1 ? 7 : 2) + i * 10, 0xFF404040, false); }
}
