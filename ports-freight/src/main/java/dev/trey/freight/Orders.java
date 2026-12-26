package dev.trey.freight;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who wants what. The orders belong to a player, so a second dock is another place to deliver, not a second set of orders. Every port has a set of its own. */
final class Orders extends SavedData {
    static final class Order {
        final String id;
        final boolean fluid;
        /** mB or items. */
        final int amount;
        int done;
        /** How much of the reward a bucket or an item is worth, and the day it is taken back. */
        final double each;
        final long until;
        /** What it pays with, and the part of one that is still owed. */
        final String pay;
        double owed;
        int paid;
        /** One reward for a huge amount, paid at the end. Once begun it is never taken back. */
        boolean big;

        Order(String id, boolean fluid, int amount, int done, double each, long until, String pay) {
            this.pay = pay;
            this.id = id;
            this.fluid = fluid;
            this.amount = amount;
            this.done = done;
            this.each = each;
            this.until = until;
        }

        int left() { return amount - done; }
        double worth(int n) { return n * each / (fluid ? 1000 : 1); }
        Fluid what() { return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)); }
        boolean late(long today) { return until < today && !(big && done > 0); }
        ItemStack reward(int n) { return Money.stack(pay, n); }
        Item item() { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Id", id);
            t.putBoolean("Fluid", fluid);
            t.putInt("Amount", amount);
            t.putInt("Done", done);
            t.putDouble("Each", each);
            t.putLong("Until", until);
            t.putString("Pay", pay);
            t.putDouble("Owed", owed);
            t.putInt("Paid", paid);
            t.putBoolean("Big", big);
            return t;
        }

        static Order load(CompoundTag t) {
            Order o = new Order(t.getString("Id"), t.getBoolean("Fluid"), t.getInt("Amount"), t.getInt("Done"), t.getDouble("Each"), t.getLong("Until"), t.contains("Pay") ? t.getString("Pay") : "minecraft:air");
            o.owed = t.getDouble("Owed");
            o.paid = t.getInt("Paid");
            o.big = t.getBoolean("Big");
            return o;
        }
    }

    static final class Book {
        final List<Order> open = new ArrayList<>();
        long day = Long.MIN_VALUE, swapped = Long.MIN_VALUE;
        /** Orders filled so far. */
        long filled;
    }

    private final Map<UUID, Book> books = new HashMap<>();

    static Orders of(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Orders::new, Orders::load), "portsfreight_orders"); }

    /** Tests only. */
    void forget(UUID who) { books.remove(who); }

    static long day(MinecraftServer s) { return s.overworld().getDayTime() / 24000; }

    /** New ones come in every morning. */
    Book book(MinecraftServer s, UUID who) {
        Book b = books.computeIfAbsent(who, w -> new Book());
        long today = day(s);
        if (b.day == today) return b;
        b.day = today;
        b.open.removeIf(o -> o.late(today));
        fill(s, b, today);
        setDirty();
        return b;
    }

    /** One a day can be sent back for another. */
    boolean swap(MinecraftServer s, Book b, int i) {
        long today = day(s);
        if (b.swapped == today || i < 0 || i >= b.open.size() || b.open.get(i).done > 0) return false;
        String was = b.open.remove(i).id;
        b.swapped = today;
        add(s, b, today, was);
        setDirty();
        return true;
    }

    private static void fill(MinecraftServer s, Book b, long today) { while (b.open.size() < Config.ORDERS.get()) if (!add(s, b, today, "")) return; }

    private static boolean add(MinecraftServer s, Book b, long today, String not) {
        RandomSource r = s.overworld().getRandom();
        List<Prices.Price> all = Prices.prices().stream().filter(p -> !p.id().equals(not) && b.open.stream().noneMatch(o -> o.id.equals(p.id()))).toList();
        if (all.isEmpty()) return false;
        if (Money.mode() == Money.Mode.GOODS && r.nextInt(100) < Config.huge() && b.open.stream().noneMatch(o -> o.big) && big(b, today, all, r)) return true;
        Prices.Price p = all.get(r.nextInt(all.size()));
        // Worth so many points, whatever it is; the last tenth or so is haggling.
        double points = Config.LEAST.get() + r.nextDouble() * Math.max(0, Config.MOST.get() - Config.LEAST.get()), each = p.each() * (0.9 + r.nextDouble() * 0.3);
        int step = p.fluid() ? 1000 : 8;
        int amount = (int) Math.clamp(Math.round(points / each * (p.fluid() ? 1000 : 1) / step) * step, step, p.fluid() ? 4_000_000 : 4096);
        Money.Pay pay = Money.pick(r, points, id -> b.open.stream().anyMatch(o -> o.pay.equals(id)));
        b.open.add(new Order(p.id(), p.fluid(), amount, 0, each / pay.each(), today + Config.DAYS.get(), pay.what()));
        return true;
    }

    /** Worth more than any other order pays, so it takes a whole tank farm of something. Fluids only: nobody wants to belt in 40,000 plates. */
    private static boolean big(Book b, long today, List<Prices.Price> all, RandomSource r) {
        List<Prices.Price> pays = Prices.rewards().stream().filter(x -> x.each() > Config.MOST.get() * 1.1).toList(), what = all.stream().filter(p -> p.fluid()).toList();
        if (pays.isEmpty() || what.isEmpty()) return false;
        Prices.Price pay = pays.get(r.nextInt(pays.size())), p = what.get(r.nextInt(what.size()));
        int buckets = (int) Math.clamp(Math.round(pay.each() / p.each() * (0.9 + r.nextDouble() * 0.2) / 50) * 50, 50, 1_000_000);
        Order o = new Order(p.id(), true, buckets * 1000, 0, 1.0 / buckets, today + Config.DAYS.get(), pay.id());
        o.big = true;
        b.open.add(o);
        return true;
    }

    private static Orders load(CompoundTag t, HolderLookup.Provider r) {
        Orders all = new Orders();
        for (Tag x : t.getList("Books", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Book b = new Book();
            b.day = c.getLong("Day");
            b.swapped = c.getLong("Swapped");
            b.filled = c.getLong("Filled");
            for (Tag o : c.getList("Open", Tag.TAG_COMPOUND)) b.open.add(Order.load((CompoundTag) o));
            // Something of a mod that is gone now.
            b.open.removeIf(o -> !Money.exists(o.pay) || (o.fluid ? o.what() == Fluids.EMPTY : o.item() == Items.AIR));
            all.books.put(c.getUUID("Who"), b);
        }
        return all;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag l = new ListTag();
        books.forEach((who, b) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Who", who);
            c.putLong("Day", b.day);
            c.putLong("Swapped", b.swapped);
            c.putLong("Filled", b.filled);
            ListTag o = new ListTag();
            for (Order x : b.open) o.add(x.save());
            c.put("Open", o);
            l.add(c);
        });
        t.put("Books", l);
        return t;
    }
}
