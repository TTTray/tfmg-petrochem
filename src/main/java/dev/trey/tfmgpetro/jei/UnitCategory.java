package dev.trey.tfmgpetro.jei;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.unit.Job;
import dev.trey.tfmgpetro.unit.TowerPlan;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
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
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** What goes into a unit on the left, the unit in the middle, what comes out on the right, lightest on top like at the tower itself. */
final class UnitCategory implements IRecipeCategory<Job> {
    private static final int W = 170;
    private final UnitKind kind;
    private int footprint = 4;
    private final java.util.Map<Job, TowerPlan> plans = new java.util.WeakHashMap<>();
    private TowerPlan plan(Job j) { return plans.computeIfAbsent(j, job -> TowerPlan.of(kind, job)); }

    @Override public void createRecipeExtras(mezz.jei.api.gui.widgets.IRecipeExtrasBuilder builder, Job job, IFocusGroup focuses) {
        if (!kind.walls()) return;
        builder.addInputHandler(new mezz.jei.api.gui.inputs.IJeiInputHandler() {
            @Override public net.minecraft.client.gui.navigation.ScreenRectangle getArea() {
                return new net.minecraft.client.gui.navigation.ScreenRectangle(0, 0, W, TowerPage.HEIGHT);
            }
            @Override public boolean handleInput(double x, double y, mezz.jei.api.gui.inputs.IJeiUserInput input) {
                var key = input.getKey();
                if (key.getType() != com.mojang.blaze3d.platform.InputConstants.Type.MOUSE || key.getValue() != 0) return false;
                int choice = TowerPage.button(x, y);
                if (choice == 0) return false;
                if (!input.isSimulate()) footprint = choice;
                return true;
            }
        });
    }

    private final RecipeType<Job> type;
    private final IDrawable icon, slot, arrow;

    UnitCategory(UnitKind kind, RecipeType<Job> type, IGuiHelper g) {
        this.kind = kind;
        this.type = type;
        icon = g.createDrawableItemStack(Units.of(kind).item().toStack());
        slot = g.getSlotDrawable();
        arrow = g.getRecipeArrow();
    }

    /** Goes in besides the feed, for one lot of it. */
    record Extra(FluidStack what, String note) {}

    List<Extra> extras(Job j) {
        int n = j.amount();
        List<Extra> l = new ArrayList<>();
        boolean tempered = j.like().getFirst().getHoverName().getString().startsWith("Tempered");
        if (dev.trey.tfmgpetro.unit.Gear.of(kind) instanceof dev.trey.tfmgpetro.unit.Gear g) {
            if (g.helper() != null) l.add(new Extra(Job.of(g.helper(), Math.max(1, (int) (n * g.ratio()))), g.back() == null ? "heats" : kind == UnitKind.VAPORIZER ? "warms" : "cools"));
            if (g.fills() != null) l.add(new Extra(Job.of(g.fills(), g.fill()), "once"));
        }
        switch (kind) {
            case COLUMN -> l.add(new Extra(Job.of(j.cold() ? "chilled_coolant" : "minecraft:water", n), "cools"));
            case QUENCH -> { l.add(new Extra(Job.of("minecraft:water", n * (tempered ? 1 : 2)), "cools")); if (!tempered) l.add(new Extra(Job.of("pyrolysis_fuel_oil", 2000), "once")); }
            case FURNACE -> {
                boolean oil = Job.crude(j.like().getFirst()), warm = oil && !j.like().getFirst().is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.FLUID, net.minecraft.resources.ResourceLocation.parse("c:crude_oil")));
                if (!oil) l.add(new Extra(Job.of("minecraft:water", n / 4), "boils"));
                l.add(new Extra(Job.of("tail_gas", Math.max(1, n * Config.unitFurnaceFuel() / Config.unitFurnaceRate() / (oil ? Job.HEATS : 1) * (warm ? 2 : 3) / 3)), "fuel"));
            }
            case EXCHANGER -> l.add(Job.crude(j.like().getFirst()) ? new Extra(Job.of("steam", n / 2), "heats") : new Extra(Job.of("minecraft:water", n / 4), "boils"));
            case TRAIN -> { l.add(new Extra(Job.of("minecraft:water", n * 2), "cools")); l.add(new Extra(Job.of("tfmg:propylene", 4000), "once")); }
            default -> {}
        }
        return l;
    }

    List<Extra> returns(Job j) {
        int n = j.amount();
        if (dev.trey.tfmgpetro.unit.Gear.of(kind) instanceof dev.trey.tfmgpetro.unit.Gear g) return g.back() == null ? List.of() : List.of(new Extra(Job.of(g.back(), Math.max(1, (int) (n * g.ratio()))), "back"));
        return switch (kind) {
            case COLUMN -> List.of(new Extra(Job.of(j.cold() ? "tfmg:cooling_fluid" : "warm_water", n), "back"));
            case QUENCH, TRAIN -> List.of(new Extra(Job.of("warm_water", extras(j).getFirst().what.getAmount()), "back"));
            default -> List.of();
        };
    }

    @Override public boolean isHandled(Job j) {
        return !kind.walls() || !j.out().isEmpty() && j.out().size() <= 6;
    }
    @Override public RecipeType<Job> getRecipeType() { return type; }
    @Override public Component getTitle() { return Units.of(kind).block().get().getName(); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return W; }
    @Override public int getHeight() { return kind.walls() ? TowerPage.HEIGHT : 84; }

    void put(IRecipeLayoutBuilder b, RecipeIngredientRole role, int x, int y, List<FluidStack> what) {
        long most = Math.max(1, what.getFirst().getAmount());
        b.addSlot(role, x + 1, y + 1).setBackground(slot, -1, -1).setFluidRenderer(most, false, 16, 16).addIngredients(NeoForgeTypes.FLUID_STACK, what);
    }

    /** What it is put together from, one after the other in one slot. */
    private List<net.minecraft.world.item.ItemStack> parts() {
        var l = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        var n = new java.util.LinkedHashMap<net.minecraft.world.item.Item, Integer>();
        for (var p : dev.trey.tfmgpetro.unit.Site.kit(kind).parts()) n.merge(p.item(), 1, Integer::sum);
        if (dev.trey.tfmgpetro.unit.Site.kit(kind).walls() > 0) l.add(Units.SHELL.toStack());
        n.forEach((i, k) -> l.add(new net.minecraft.world.item.ItemStack(i, k)));
        return l;
    }

    private int right(Job j, int i, int all) { return 2 + i * 19; }

    @Override
    public void setRecipe(IRecipeLayoutBuilder b, Job j, IFocusGroup f) {
        if (kind.walls()) { TowerPage.slots(this, kind, b, j, slot, plan(j)); return; }
        put(b, RecipeIngredientRole.INPUT, 4, 2, j.like());
        int y = 24;
        for (Extra e : extras(j)) { put(b, RecipeIngredientRole.INPUT, 4, y, List.of(e.what)); y += 19; }
        int all = j.out().size();
        for (int i = 0; i < all; i++) put(b, RecipeIngredientRole.OUTPUT, 100, right(j, i, all), List.of(j.out().get(i)));
        y = 4 + all * 19;
        for (Extra e : returns(j)) put(b, RecipeIngredientRole.OUTPUT, 100, y, List.of(e.what));
        b.addSlot(RecipeIngredientRole.CATALYST, 65, 24).addItemStack(Units.of(kind).item().toStack());
        if (dev.trey.tfmgpetro.unit.Site.way(kind) != null) b.addSlot(RecipeIngredientRole.CATALYST, 65, 43).addItemStacks(parts());
    }

    @Override
    public void draw(Job j, IRecipeSlotsView s, GuiGraphics g, double mx, double my) {
        if (kind.walls()) { TowerPage.draw(this, kind, j, g, plan(j), footprint, TowerPage.button(mx, my)); return; }
        var font = Minecraft.getInstance().font;
        arrow.draw(g, 62, 4);
        g.drawString(font, j.amount() + "", 25, 7, 0xFF404040, false);
        int y = 24;
        for (Extra e : extras(j)) {
            g.drawString(font, e.what.getAmount() + "", 25, y + 1, 0xFF404040, false);
            g.drawString(font, e.note, 25, y + 10, 0xFF808080, false);
            y += 19;
        }
        int all = j.out().size();
        for (int i = 0; i < all; i++) g.drawString(font, j.out().get(i).getAmount() + " mB", 121, right(j, i, all) + 5, 0xFF404040, false);
        y = 4 + all * 19;
        for (Extra e : returns(j)) {
            g.drawString(font, e.what.getAmount() + "", 121, y + 1, 0xFF404040, false);
            g.drawString(font, e.note, 121, y + 10, 0xFF808080, false);
        }
        String foot = switch (kind) {
            case FURNACE -> Config.unitFurnaceRate() * (Job.crude(j.like().getFirst()) ? Job.HEATS : 1) + " mB per tick for each section";
            case COOLING -> Config.unitCoolingRate() + " mB per tick for each cell";
            case EXCHANGER -> Config.unitExchangerRate() + " mB per tick";
            case CHILLER, TRAIN -> "Train section " + Config.unitTrainRate() + ", skid " + Config.unitChillerRate() + " mB/t";
            default -> dev.trey.tfmgpetro.unit.Gear.of(kind).rate() + (dev.trey.tfmgpetro.unit.Gear.of(kind).stress() > 0 ? " mB/t" : " mB per tick") + (dev.trey.tfmgpetro.unit.Gear.of(kind).stress() > 0 ? ", " + String.format(java.util.Locale.ROOT, "%,d", (int) (256 * dev.trey.tfmgpetro.unit.Gear.of(kind).stress())) + " SU" : "");
        };
        g.drawString(font, foot, 4, getHeight() - 10, 0xFF606060, false);
    }
}
