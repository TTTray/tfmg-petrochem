package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TowerRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/**
 * One thing a unit can do: a feed, something that cools or helps, and what comes out, heaviest first.
 * @param blocks height a column needs for it  @param like the feeds to show  @param cold wants the chiller's cold instead of water
 */
public record Job(Predicate<FluidStack> feed, int amount, List<FluidStack> out, int blocks, boolean cold, List<FluidStack> like) {
    static final TagKey<Fluid> FUEL = tag("tfmg", "firebox_fuel"), GAS = tag("tfmg", "gas"), WATER = net.minecraft.tags.FluidTags.WATER;
    /** What a tower with too few trays makes of it: fewer cuts, and four tenths of what it cannot tell apart are lost. */
    Job fewer(int cuts) {
        int n = out.size();
        if (cuts >= n) return this;
        List<FluidStack> l = new java.util.ArrayList<>();
        for (int i = 0; i < cuts; i++) {
            FluidStack best = FluidStack.EMPTY;
            int all = 0;
            for (int k = i * n / cuts; k < (i + 1) * n / cuts; k++) { all += out.get(k).getAmount(); if (out.get(k).getAmount() > best.getAmount()) best = out.get(k); }
            l.add(best.copyWithAmount(Math.max(1, (int) Math.round(best.getAmount() + 0.6 * (all - best.getAmount())))));
        }
        return new Job(feed, amount, List.copyOf(l), blocks, cold, like);
    }

    /** How much faster than an ordinary split. Letting the gas out of crude is an easy one: a 3 x 3 tower keeps up with a 5 x 5 crude tower. */
    public int ease() { return out.size() == 2 && out.getFirst().is(fluid("stabilized_crude")) ? 4 : 1; }

    private static TagKey<Fluid> tag(String ns, String path) { return TagKey.create(net.minecraft.core.registries.Registries.FLUID, ResourceLocation.fromNamespaceAndPath(ns, path)); }

    private static List<FluidStack> seen(FluidIngredient what, int n) { return java.util.Arrays.stream(what.getStacks()).filter(s -> s.getFluid().isSource(s.getFluid().defaultFluidState())).map(s -> s.copyWithAmount(n)).toList(); }

    /** How much more crude than cracking feed a furnace takes: it only has to get hot. Two sections keep a 4 x 4 tower going at twice its rate. */
    public static final int HEATS = 4;
    /** By tag, so that the crude of other mods goes the same way. */
    static final TagKey<Fluid> RAW = tag("c", "crude_oil"), STABLE = tag("c", "stabilized_crude");
    private static boolean raw(FluidStack f) { return f.is(RAW) || f.is(fluid("tfmg:crude_oil")); }
    private static boolean stable(FluidStack f) { return f.is(STABLE) || f.is(fluid("stabilized_crude")); }
    /** Warmed up by a heat exchanger. */
    public static boolean preheated(FluidStack f) { return f.is(fluid("preheated_crude_oil")) || f.is(fluid("preheated_stabilized_crude")); }
    /** Straight out of a furnace. */
    public static boolean hot(FluidStack f) { return f.is(fluid("hot_crude_oil")) || f.is(fluid("hot_stabilized_crude")); }
    /** What a furnace makes hot for a tower. */
    public static boolean crude(FluidStack f) { return raw(f) || stable(f) || preheated(f); }
    /** Every fluid of a tag, ours or TFMG's first. */
    private static List<FluidStack> shown(TagKey<Fluid> tag, String first, int n) {
        List<FluidStack> l = new ArrayList<>(List.of(of(first, n)));
        for (var h : BuiltInRegistries.FLUID.getTagOrEmpty(tag)) if (h.value() != l.getFirst().getFluid() && h.value().isSource(h.value().defaultFluidState())) l.add(new FluidStack(h.value(), n));
        return List.copyOf(l);
    }

    static Fluid fluid(String id) { return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id.contains(":") ? id : "tfmgpetro:" + id)); }
    public static FluidStack of(String id, int n) { return new FluidStack(fluid(id), n); }
    private static Job fixed(String in, int n, FluidStack... out) { Fluid f = fluid(in); return new Job(s -> s.is(f), n, List.of(out), 0, false, List.of(new FluidStack(f, n))); }

    /** The recipes a manager had when its jobs were worked out: how many, and the first of them. After a /reload or a new sync both are others. */
    private static final class Known {
        final int many;
        final Object first;
        final Map<UnitKind, List<Job>> jobs = new java.util.EnumMap<>(UnitKind.class);
        long looked;
        Known(int many, Object first, long now) { this.many = many; this.first = first; looked = now; }
    }
    private static final Map<net.minecraft.world.item.crafting.RecipeManager, Known> KNOWN = new WeakHashMap<>();

    /** Worked out from the recipes once. Asked for all the time, and in a big pack every call for the recipes may hand out a new copy of them: so that is looked at once a second. */
    public static synchronized List<Job> all(Level level, UnitKind kind) {
        var manager = level.getRecipeManager();
        long now = level.getGameTime();
        Known k = KNOWN.get(manager);
        if (k == null || now < k.looked || now >= k.looked + 20) {
            var recipes = manager.getRecipes();
            Object first = recipes.isEmpty() ? null : recipes.iterator().next();
            if (k == null || k.many != recipes.size() || k.first != first) KNOWN.put(manager, k = new Known(recipes.size(), first, now));
            k.looked = now;
        }
        List<Job> l = k.jobs.get(kind);
        if (l == null) { made++; k.jobs.put(kind, l = make(level, kind)); }
        return l;
    }
    /** For tests: how often the recipes were gone through. */
    static int made;

    private static List<Job> make(Level level, UnitKind kind) {
        List<Job> jobs = new ArrayList<>();
        switch (kind) {
            case QUENCH -> {
                jobs.add(fixed("hot_light_charge_gas", 250, of("light_charge_gas", 250), of("pyrolysis_fuel_oil", 5)));
                jobs.add(fixed("hot_heavy_charge_gas", 250, of("heavy_charge_gas", 250), of("pyrolysis_fuel_oil", 15)));
                jobs.add(fixed("tempered_light_charge_gas", 250, of("light_charge_gas", 250), of("pyrolysis_fuel_oil", 5)));
                jobs.add(fixed("tempered_heavy_charge_gas", 250, of("heavy_charge_gas", 250), of("pyrolysis_fuel_oil", 15)));
            }
            case EXCHANGER -> {
                jobs.add(fixed("hot_light_charge_gas", 200, of("tempered_light_charge_gas", 200), of("steam", 100)));
                jobs.add(fixed("hot_heavy_charge_gas", 200, of("tempered_heavy_charge_gas", 200), of("steam", 100)));
                jobs.add(new Job(Job::raw, 200, List.of(of("preheated_crude_oil", 200), new FluidStack(Fluids.WATER, 50)), 0, false, shown(RAW, "tfmg:crude_oil", 200)));
                jobs.add(new Job(Job::stable, 200, List.of(of("preheated_stabilized_crude", 200), new FluidStack(Fluids.WATER, 50)), 0, false, shown(STABLE, "stabilized_crude", 200)));
            }
            case COOLING -> jobs.add(fixed("warm_water", 100, new FluidStack(Fluids.WATER, 98)));
            case SEPARATOR -> jobs.add(fixed("raw_gas", 1000, of("sour_gas", 880), of("condensate", 60), of("produced_water", 60)));
            case AMINE -> jobs.add(fixed("sour_gas", 1000, of("sweet_gas", 920), of("hydrogen_sulfide", 50), of("tfmg:carbon_dioxide", 30)));
            case GLYCOL -> jobs.add(fixed("sweet_gas", 1000, of("natural_gas", 980), new FluidStack(Fluids.WATER, 5)));
            case EXPANDER -> jobs.add(fixed("natural_gas", 1000, of("cold_gas", 1000)));
            case COLDBOX -> { Job j = fixed("methane", 1000, of("lng", 100)); jobs.add(new Job(j.feed, j.amount, j.out, 0, true, j.like)); }
            case VAPORIZER -> jobs.add(fixed("lng", 100, of("methane", 1000)));
            case TREATMENT -> jobs.add(fixed("produced_water", 1000, new FluidStack(Fluids.WATER, 900)));
            case ELECTROLYZER -> jobs.add(fixed("minecraft:water", 1000, of("tfmg:hydrogen", 1000), of("oxygen", 500)));
            case CHILLER, TRAIN -> jobs.add(fixed("tfmg:cooling_fluid", 100, of("chilled_coolant", 100)));
            default -> {
                for (var h : level.getRecipeManager().getRecipes()) {
                    String type = String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(h.value().getType()));
                    if (!(h.value() instanceof ProcessingRecipe<?, ?> r) || r.getFluidIngredients().isEmpty()) continue;
                    if (kind == UnitKind.COLUMN && type.equals("tfmg:distillation")) {
                        var in = r.getFluidIngredients().getFirst();
                        FluidIngredient what = in.ingredient();
                        FluidStack like = what.getStacks().length == 0 ? FluidStack.EMPTY : what.getStacks()[0];
                        int space = TowerRules.spacing(like), outs = r.getFluidResults().size();
                        int high = (int) Math.round((3 * TowerRules.height(outs, space) - 24) * Config.columnTallness() / 3.0) * 3;
                        boolean crude = what.test(of("tfmg:crude_oil", 1)), calm = what.test(of("stabilized_crude", 1));
                        Fluid hot = fluid(calm ? "hot_stabilized_crude" : "hot_crude_oil"), warm = fluid(calm ? "preheated_stabilized_crude" : "preheated_crude_oil");
                        List<FluidStack> feeds = new ArrayList<>(seen(what, in.amount()));
                        if (crude || calm) { feeds.add(new FluidStack(warm, in.amount())); feeds.add(new FluidStack(hot, in.amount())); }
                        jobs.add(new Job(f -> what.test(f) || calm && stable(f) || (crude || calm) && (f.is(hot) || f.is(warm)), in.amount(), r.getFluidResults().stream().map(FluidStack::copy).toList(), Math.clamp(high, 12, 72), space >= 4, List.copyOf(feeds)));
                    } else if (kind.furnace() && h.id().getPath().contains("cracking/") && h.id().getNamespace().equals("tfmgpetro")) {
                        // The vat's own recipe. Its steam the furnace makes itself, and the gas is still hot.
                        Fluid steam = fluid("steam");
                        var feed = r.getFluidIngredients().stream().filter(i -> !i.ingredient().test(new FluidStack(steam, 1))).findFirst().orElse(null);
                        if (feed == null) continue;
                        FluidIngredient what = feed.ingredient();
                        jobs.add(new Job(what::test, feed.amount(), r.getFluidResults().stream().map(s -> {
                            String id = BuiltInRegistries.FLUID.getKey(s.getFluid()).getPath();
                            return id.endsWith("charge_gas") ? of("hot_" + id, s.getAmount()) : s.copy();
                        }).toList(), 0, false, seen(what, feed.amount())));
                    }
                }
                if (kind.furnace()) {
                    jobs.add(new Job(Job::raw, 100, List.of(of("hot_crude_oil", 100)), 0, false, shown(RAW, "tfmg:crude_oil", 100)));
                    jobs.add(fixed("preheated_crude_oil", 100, of("hot_crude_oil", 100)));
                    jobs.add(new Job(Job::stable, 100, List.of(of("hot_stabilized_crude", 100)), 0, false, shown(STABLE, "stabilized_crude", 100)));
                    jobs.add(fixed("preheated_stabilized_crude", 100, of("hot_stabilized_crude", 100)));
                }
                // Crude with two outputs: the gas that is dissolved in it leaves at the top, as in the stabilizing vat. Any other number splits the crude itself.
                if (kind == UnitKind.COLUMN) {
                    jobs.add(new Job(f -> raw(f) || f.is(fluid("preheated_crude_oil")), 1000, List.of(of("stabilized_crude", 900), of("associated_gas", 300)), 12, false, shown(RAW, "tfmg:crude_oil", 1000)));
                }
                // The tower with more products comes first where two split the same feed.
                jobs.sort(java.util.Comparator.comparingInt((Job j) -> -j.out.size()));
            }
        }
        return List.copyOf(jobs);
    }
}
