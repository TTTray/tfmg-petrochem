package dev.trey.tfmgpetro.trade;

import dev.trey.tfmgpetro.Config;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** What an export dock takes and gives, for whoever wants to show it. */
public final class PriceList {
    /** @param amount mB or items of a middling order  @param pays what such an order can be paid with, one of these  @param buckets what a huge order for each of the rewards in huge asks for */
    public record Entry(FluidStack fluid, ItemStack item, int amount, List<ItemStack> pays, List<ItemStack> huge, List<Integer> buckets) {}

    private static ItemStack stack(Orders.Price p, int n) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(p.id())), n); }

    public static List<Entry> all() {
        double points = (Config.dockLeast() + Config.dockMost()) / 2.0, most = Config.dockMost() * 1.1;
        List<Entry> l = new ArrayList<>();
        for (Orders.Price p : Orders.prices()) {
            int step = p.fluid() ? 1000 : 8, n = (int) Math.max(1, Math.round(points / p.each() / (p.fluid() ? 1 : 8))) * step;
            double worth = n * p.each() / (p.fluid() ? 1000 : 1) * (1 + Config.dockBonus() / 100.0);
            List<ItemStack> pays = new ArrayList<>(), huge = new ArrayList<>();
            List<Integer> buckets = new ArrayList<>();
            for (Orders.Price r : Orders.rewards()) {
                if (r.each() <= most) pays.add(stack(r, (int) Math.clamp(Math.round(worth / r.each()), 1, 64)));
                else if (p.fluid() && Config.dockBig() > 0) { huge.add(stack(r, 1)); buckets.add((int) Math.max(50, Math.round(r.each() / p.each() / 50) * 50)); }
            }
            l.add(new Entry(p.fluid() ? new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(p.id())), n) : FluidStack.EMPTY, p.fluid() ? ItemStack.EMPTY : stack(p, 1), n, pays, huge, buckets));
        }
        return l;
    }

    private PriceList() {}
}
