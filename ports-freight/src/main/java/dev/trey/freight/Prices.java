package dev.trey.freight;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** The lists of the config, without what does not exist here. */
public final class Prices {
    public record Price(String id, boolean fluid, double each) {}

    private static final Map<Object, List<Price>> READ = new IdentityHashMap<>();
    private static final Map<Object, List<? extends String>> FROM = new IdentityHashMap<>();

    static List<Price> prices() { return read(Config.PRICES, true); }
    static List<Price> rewards() { return read(Config.REWARDS, false); }
    static List<Price> stock() { return read(Config.STOCK, false); }

    private static synchronized List<Price> read(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<List<? extends String>> c, boolean fluids) {
        List<? extends String> now = c.get();
        if (FROM.get(c) == now) return READ.get(c);
        List<Price> l = new ArrayList<>();
        for (String line : now) if (parse(line) instanceof Price p && (fluids || !p.fluid)) l.add(p);
        FROM.put(c, now);
        READ.put(c, List.copyOf(l));
        return READ.get(c);
    }

    /** null if it makes no sense or is not there */
    static Price parse(String line) {
        String[] x = line.split("=");
        ResourceLocation id = x.length == 2 ? ResourceLocation.tryParse(x[0].strip()) : null;
        double each = 0;
        try { each = Double.parseDouble(x[x.length - 1].strip()); } catch (NumberFormatException ignored) {}
        if (id == null || !(each > 0) || each > 1e9) { Freight.LOG.warn("'{}' is not id=points", line); return null; }
        boolean fluid = BuiltInRegistries.FLUID.containsKey(id) && BuiltInRegistries.FLUID.get(id) != Fluids.EMPTY;
        return fluid || BuiltInRegistries.ITEM.containsKey(id) && BuiltInRegistries.ITEM.get(id) != Items.AIR ? new Price(id.toString(), fluid, each) : null;
    }

    /** @param amount mB or items of a middling order  @param pays what such an order can be paid with, one of these  @param buckets what a huge order for each of the rewards in huge asks for */
    public record Entry(FluidStack fluid, ItemStack item, int amount, List<ItemStack> pays, List<ItemStack> huge, List<Integer> buckets) {}

    /** For JEI. */
    public static List<Entry> all() {
        double points = (Config.LEAST.get() + Config.MOST.get()) / 2.0, most = Config.MOST.get() * 1.1;
        List<Entry> l = new ArrayList<>();
        for (Price p : prices()) {
            int step = p.fluid ? 1000 : 8, n = (int) Math.max(1, Math.round(points / p.each / (p.fluid ? 1 : 8))) * step;
            double worth = n * p.each / (p.fluid ? 1000 : 1) * (1 + Config.BONUS.get() / 100.0);
            List<ItemStack> pays = new ArrayList<>(), huge = new ArrayList<>();
            List<Integer> buckets = new ArrayList<>();
            if (Money.mode() == Money.Mode.ITEM) pays.add(Money.stack(Money.unit(), Money.cost(worth)));
            if (Money.mode() == Money.Mode.GOODS) for (Price r : rewards()) {
                if (r.each <= most) pays.add(Money.stack(r.id, (int) Math.clamp(Math.round(worth / r.each), 1, 64)));
                else if (p.fluid && Config.HUGE.get() > 0) { huge.add(Money.stack(r.id, 1)); buckets.add((int) Math.max(50, Math.round(r.each / p.each / 50) * 50)); }
            }
            l.add(new Entry(p.fluid ? new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(p.id)), n) : FluidStack.EMPTY, p.fluid ? ItemStack.EMPTY : Money.stack(p.id, 1), n, pays, huge, buckets));
        }
        return l;
    }

    private Prices() {}
}
