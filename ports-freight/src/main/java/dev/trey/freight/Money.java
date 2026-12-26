package dev.trey.freight;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.UUID;

/** One place that knows what money is. A payment is the id of an item, or "bank", and how many. */
public final class Money {
    public enum Mode { GOODS, ITEM, BANK }

    static final String BANK = "bank";

    static Mode mode() { return Config.MODE.get(); }
    static double worth() { return Config.WORTH.get(); }

    /** What things cost: an item id or "bank". */
    static String unit() {
        String id = switch (mode()) { case GOODS -> Config.FEE_ITEM.get(); case ITEM -> Config.CURRENCY.get(); case BANK -> BANK; };
        return id.equals(BANK) || !stack(id, 1).isEmpty() ? id : "minecraft:emerald";
    }

    static int cost(double points) { return points <= 0 ? 0 : (int) Math.clamp(Math.ceil(points / worth() - 1e-6), 1, 1_000_000_000); }

    static ItemStack stack(String pay, int n) {
        ResourceLocation id = pay.equals(BANK) ? null : ResourceLocation.tryParse(pay);
        return id == null || !BuiltInRegistries.ITEM.containsKey(id) ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id), n);
    }

    static boolean exists(String pay) { return pay.equals(BANK) || !stack(pay, 1).isEmpty(); }
    static String name(String pay) { return pay.equals(BANK) ? Config.CREDITS.get() : stack(pay, 1).getHoverName().getString(); }

    static int has(ServerPlayer p, String pay) {
        if (pay.equals(BANK)) return (int) Math.min(Integer.MAX_VALUE, Harbor.of(p.server).balance(p.getUUID()));
        return p.getInventory().items.stream().filter(s -> plain(s, pay)).mapToInt(ItemStack::getCount).sum();
    }

    private static boolean plain(ItemStack s, String pay) { return !s.isEmpty() && ItemStack.isSameItemSameComponents(s, stack(pay, 1)); }

    /** @return whether all of it was there; otherwise nothing is taken */
    static boolean take(ServerPlayer p, String pay, int n) {
        if (n <= 0) return true;
        if (has(p, pay) < n) return false;
        if (pay.equals(BANK)) { Harbor.of(p.server).bank(p.getUUID(), -n); return true; }
        for (ItemStack s : p.getInventory().items) if (n > 0 && plain(s, pay)) {
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        p.getInventory().setChanged();
        return true;
    }

    /** Into the account, the pockets, or kept until they come to a dock again. */
    static void give(MinecraftServer s, UUID who, String pay, int n) {
        if (n <= 0) return;
        if (pay.equals(BANK)) { Harbor.of(s).bank(who, n); return; }
        ServerPlayer p = s.getPlayerList().getPlayer(who);
        ItemStack one = stack(pay, 1);
        for (int left = n; left > 0; left -= one.getMaxStackSize()) {
            ItemStack x = one.copyWithCount(Math.min(left, one.getMaxStackSize()));
            if (p != null) p.getInventory().placeItemBackInInventory(x); else Harbor.of(s).keep(who, x);
        }
    }

    /** Something to pay so many points with, and how many of it. */
    record Pay(String what, double each) { int n(double points) { return (int) Math.clamp(Math.round(points / each), 1, 1_000_000_000); } }

    static Pay pick(net.minecraft.util.RandomSource r, double points, java.util.function.Predicate<String> not) {
        if (mode() != Mode.GOODS) return new Pay(unit(), worth());
        // Worth no more than what is to be paid, and nothing else pays already as long as there is a choice.
        List<Prices.Price> pays = Prices.rewards().stream().filter(x -> x.each() <= points * 1.1).toList(), other = pays.stream().filter(x -> !not.test(x.id())).toList();
        if (!other.isEmpty()) pays = other;
        if (pays.isEmpty()) return new Pay(unit(), worth());
        Prices.Price p = pays.get(r.nextInt(pays.size()));
        return new Pay(p.id(), p.each());
    }

    private Money() {}
}
