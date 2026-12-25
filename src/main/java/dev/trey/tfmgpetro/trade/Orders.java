package dev.trey.tfmgpetro.trade;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who wants what. The orders belong to a player, so a second dock is another place to deliver, not a second set of orders. */
final class Orders extends SavedData {
    static final class Order {
        final String id;
        final boolean fluid;
        /** mB or items. */
        final int amount;
        int done;
        /** Coins for a bucket or an item, and the day it is taken back. */
        final double each;
        final long until;

        Order(String id, boolean fluid, int amount, int done, double each, long until) {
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
        Item item() { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)); }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Id", id);
            t.putBoolean("Fluid", fluid);
            t.putInt("Amount", amount);
            t.putInt("Done", done);
            t.putDouble("Each", each);
            t.putLong("Until", until);
            return t;
        }

        static Order load(CompoundTag t) { return new Order(t.getString("Id"), t.getBoolean("Fluid"), t.getInt("Amount"), t.getInt("Done"), t.getDouble("Each"), t.getLong("Until")); }
    }

    static final class Book {
        final List<Order> open = new ArrayList<>();
        long day = Long.MIN_VALUE, swapped = Long.MIN_VALUE;
        long earned;
    }

    private final Map<UUID, Book> books = new HashMap<>();

    static Orders of(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Orders::new, Orders::load), "tfmgpetro_orders"); }

    /** Tests only. */
    void forget(UUID who) { books.remove(who); }

    static long day(MinecraftServer s) { return s.overworld().getDayTime() / 24000; }

    /** New ones come in every morning. */
    Book book(MinecraftServer s, UUID who) {
        Book b = books.computeIfAbsent(who, w -> new Book());
        long today = day(s);
        if (b.day == today) return b;
        b.day = today;
        b.open.removeIf(o -> o.until < today);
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

    private static void fill(MinecraftServer s, Book b, long today) { while (b.open.size() < Config.dockOrders()) if (!add(s, b, today, "")) return; }

    private static boolean add(MinecraftServer s, Book b, long today, String not) {
        RandomSource r = s.overworld().getRandom();
        List<Price> all = prices().stream().filter(p -> !p.id.equals(not) && b.open.stream().noneMatch(o -> o.id.equals(p.id))).toList();
        if (all.isEmpty()) return false;
        Price p = all.get(r.nextInt(all.size()));
        // Worth so many coins, whatever it is; the last tenth or so is haggling.
        double coins = Config.dockLeast() + r.nextDouble() * Math.max(0, Config.dockMost() - Config.dockLeast()), each = p.each * (0.9 + r.nextDouble() * 0.3);
        int step = p.fluid ? 1000 : 8;
        int amount = (int) Math.clamp(Math.round(coins / each * (p.fluid ? 1000 : 1) / step) * step, step, p.fluid ? 4_000_000 : 4096);
        b.open.add(new Order(p.id, p.fluid, amount, 0, each, today + Config.dockDays()));
        return true;
    }

    record Price(String id, boolean fluid, double each) {}

    private static List<? extends String> known;
    private static List<Price> prices = List.of();

    /** What is written in the config and exists here. */
    static List<Price> prices() {
        List<? extends String> now = Config.dockPrices();
        if (now == known) return prices;
        List<Price> l = new ArrayList<>();
        for (String line : now) {
            String[] x = line.split("=");
            ResourceLocation id = x.length == 2 ? ResourceLocation.tryParse(x[0].strip()) : null;
            double each = 0;
            try { each = Double.parseDouble(x[x.length - 1].strip()); } catch (NumberFormatException ignored) {}
            if (id == null || !(each > 0)) { TfmgPetro.LOG.warn("Export dock: '{}' is not id=coins", line); continue; }
            boolean fluid = BuiltInRegistries.FLUID.containsKey(id) && BuiltInRegistries.FLUID.get(id) != Fluids.EMPTY;
            if (fluid || BuiltInRegistries.ITEM.containsKey(id) && BuiltInRegistries.ITEM.get(id) != Items.AIR) l.add(new Price(id.toString(), fluid, each));
        }
        known = now;
        return prices = List.copyOf(l);
    }

    @Nullable static Item coin() {
        for (String s : new String[]{Config.dockCoin(), "minecraft:emerald"}) {
            ResourceLocation id = ResourceLocation.tryParse(s.strip());
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) return BuiltInRegistries.ITEM.get(id);
        }
        return Items.EMERALD;
    }

    private static Orders load(CompoundTag t, HolderLookup.Provider r) {
        Orders all = new Orders();
        for (Tag x : t.getList("Books", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Book b = new Book();
            b.day = c.getLong("Day");
            b.swapped = c.getLong("Swapped");
            b.earned = c.getLong("Earned");
            for (Tag o : c.getList("Open", Tag.TAG_COMPOUND)) b.open.add(Order.load((CompoundTag) o));
            // Something of a mod that is gone now.
            b.open.removeIf(o -> o.fluid ? o.what() == Fluids.EMPTY : o.item() == Items.AIR);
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
            c.putLong("Earned", b.earned);
            ListTag o = new ListTag();
            for (Order x : b.open) o.add(x.save());
            c.put("Open", o);
            l.add(c);
        });
        t.put("Books", l);
        return t;
    }
}
