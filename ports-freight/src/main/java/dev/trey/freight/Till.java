package dev.trey.freight;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** A box of stacks: the till of a dock, its fees, what came in, the hold of a ship. */
final class Till {
    final int slots;
    private final List<ItemStack> in = new ArrayList<>();
    private final Runnable changed;

    Till(int slots, Runnable changed) { this.slots = slots; this.changed = changed; }

    int count() { return in.stream().mapToInt(ItemStack::getCount).sum(); }
    int count(ItemStack what) { return in.stream().filter(s -> ItemStack.isSameItemSameComponents(s, what)).mapToInt(ItemStack::getCount).sum(); }

    int room(ItemStack what) {
        int n = (slots - in.size()) * what.getMaxStackSize();
        for (ItemStack s : in) if (ItemStack.isSameItemSameComponents(s, what)) n += s.getMaxStackSize() - s.getCount();
        return Math.max(0, n);
    }

    void put(ItemStack what, int n) {
        for (ItemStack s : in) if (n > 0 && ItemStack.isSameItemSameComponents(s, what)) {
            int k = Math.min(n, s.getMaxStackSize() - s.getCount());
            s.grow(k);
            n -= k;
        }
        for (; n > 0; n -= what.getMaxStackSize()) in.add(what.copyWithCount(Math.min(n, what.getMaxStackSize())));
        changed.run();
    }

    /** @return whether all of it was there; otherwise nothing is taken */
    boolean take(ItemStack what, int n) {
        if (count(what) < n) return false;
        for (ItemStack s : in) if (n > 0 && ItemStack.isSameItemSameComponents(s, what)) {
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        in.removeIf(ItemStack::isEmpty);
        changed.run();
        return true;
    }

    void empty(Player p) {
        for (ItemStack s : List.copyOf(in)) p.getInventory().placeItemBackInInventory(s);
        in.clear();
        changed.run();
    }

    List<ItemStack> all() { return in; }

    ListTag save(HolderLookup.Provider r) {
        ListTag l = new ListTag();
        for (ItemStack s : in) if (!s.isEmpty()) l.add(s.save(r));
        return l;
    }

    void load(CompoundTag t, String key, HolderLookup.Provider r) {
        in.clear();
        for (Tag x : t.getList(key, Tag.TAG_COMPOUND)) ItemStack.parse(r, x).ifPresent(in::add);
    }

    void clean() { in.removeIf(ItemStack::isEmpty); changed.run(); }
    boolean isEmpty() { return in.isEmpty(); }
}
