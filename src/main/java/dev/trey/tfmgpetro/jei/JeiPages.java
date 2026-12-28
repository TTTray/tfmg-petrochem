package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.unit.Job;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** A page for what every big unit does, and words on the things that have no recipe. Only loaded by JEI. */
@JeiPlugin
public final class JeiPages implements IModPlugin {
    static final Map<UnitKind, RecipeType<Job>> TYPES = new EnumMap<>(UnitKind.class);
    static {
        // Both chillers do the same.
        for (UnitKind k : UnitKind.values()) if (k != UnitKind.CHILLER && k != UnitKind.BIG_FURNACE) TYPES.put(k, RecipeType.create(TfmgPetro.MODID, k.id, Job.class));
    }
    private static IJeiRuntime runtime;

    @Override public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "jei"); }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) { TYPES.forEach((k, t) -> r.addRecipeCategories(new UnitCategory(k, t, r.getJeiHelpers().getGuiHelper()))); r.addRecipeCategories(new PowerMapCategory(r.getJeiHelpers().getGuiHelper()), new PowerCategory(r.getJeiHelpers().getGuiHelper())); }

    @Override
    public void registerRecipes(IRecipeRegistration r) {
        var level = Minecraft.getInstance().level;
        if (level != null) TYPES.forEach((k, t) -> r.addRecipes(t, Job.all(level, k).stream().filter(j -> !j.like().isEmpty()).toList()));
        r.addRecipes(PowerMapCategory.TYPE, List.of(new PowerMapCategory.Map()));
        r.addRecipes(PowerCategory.TYPE, dev.trey.tfmgpetro.power.Worth.machines());
        for (ItemLike i : List.of(dev.trey.tfmgpetro.trade.Trade.METER_ITEM.get(), dev.trey.tfmgpetro.site.Site.FERTILIZER.get(), dev.trey.tfmgpetro.site.Site.ROAD.get(), dev.trey.tfmgpetro.dcs.Dcs.TABLET.get(),
                dev.trey.tfmgpetro.well.Wells.SCANNER.get(), dev.trey.tfmgpetro.well.Wells.RIG_ITEM.get(), dev.trey.tfmgpetro.well.Wells.CASING_ITEM.get(), dev.trey.tfmgpetro.well.Wells.PIPE.get(), dev.trey.tfmgpetro.well.Wells.BIT.get(), dev.trey.tfmgpetro.well.Wells.PUMP_ITEM.get(), dev.trey.tfmgpetro.well.Wells.MIXER_ITEM.get(), dev.trey.tfmgpetro.well.Wells.INTERFACE_ITEM.get(), Units.PIPE_ITEM.get(), Units.STEEL_PIPE_ITEM.get())) info(r, i.asItem());
        for (UnitKind k : UnitKind.values()) info(r, Units.of(k).item().get());
    }

    /** What the tooltip says, with room to read it. */
    private static void info(IRecipeRegistration r, Item i) {
        String key = "tooltip.tfmgpetro." + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getPath() + ".";
        List<Component> l = new java.util.ArrayList<>();
        for (int n = 1; net.minecraft.client.resources.language.I18n.exists(key + n); n++) l.add(Component.translatable(key + n).append("."));
        if (!l.isEmpty()) r.addIngredientInfo(i, l.toArray(Component[]::new));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        TYPES.forEach((k, t) -> r.addRecipeCatalyst(Units.of(k).item().get(), t));
        r.addRecipeCatalyst(Units.of(UnitKind.CHILLER).item().get(), TYPES.get(UnitKind.TRAIN));
        r.addRecipeCatalyst(Units.of(UnitKind.BIG_FURNACE).item().get(), TYPES.get(UnitKind.FURNACE));
    }

    @Override public void onRuntimeAvailable(IJeiRuntime r) { runtime = r; }

    /** Screenshot test. */
    /** Pictures: how something is made. */
    public static void recipe(net.minecraft.world.item.ItemStack what) { runtime.getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.OUTPUT, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, what)); }
    public static void open(String kind) {
        if (kind.equals("USES")) { runtime.getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory().createFocus(mezz.jei.api.recipe.RecipeIngredientRole.INPUT, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, new net.minecraft.world.item.ItemStack(dev.trey.tfmgpetro.motor.Motors.of(dev.trey.tfmgpetro.motor.MotorKind.MEDIUM).item().get()))); return; }
        runtime.getRecipesGui().showTypes(List.of(kind.equals("MAP") ? PowerMapCategory.TYPE : kind.equals("POWER") ? PowerCategory.TYPE : TYPES.get(UnitKind.valueOf(kind)))); }
}
