package dev.trey.tfmgpetro.trade;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** The money box of a valve or a dock. */
final class Till {
    private static final int SLOTS = 54;
    private final List<ItemStack> in = new ArrayList<>();
    private final Runnable changed;

    Till(Runnable changed) { this.changed = changed; }

    int count() { return in.stream().mapToInt(ItemStack::getCount).sum(); }
    int count(ItemStack what) { return in.stream().filter(s -> ItemStack.isSameItemSameComponents(s, what)).mapToInt(ItemStack::getCount).sum(); }

    int room(ItemStack what) {
        int n = (SLOTS - in.size()) * what.getMaxStackSize();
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

    void load(CompoundTag t, HolderLookup.Provider r) {
        in.clear();
        for (Tag x : t.getList("Till", Tag.TAG_COMPOUND)) ItemStack.parse(r, x).ifPresent(in::add);
    }

    /** For hoppers and belts. @param pay takes what is put in, says how many of it fit; @param open whether they may take money out */
    record Door(Till till, Predicate<ItemStack> takes, Pay pay, BooleanSupplier open) implements IItemHandler {
        interface Pay { int in(ItemStack s, boolean simulate); }
        @Override public int getSlots() { return till.in.size() + 1; }
        @Override public ItemStack getStackInSlot(int i) { return i == 0 || i > till.in.size() || !open.getAsBoolean() ? ItemStack.EMPTY : till.in.get(i - 1); }
        @Override public ItemStack insertItem(int i, ItemStack s, boolean simulate) { return i != 0 || !takes.test(s) ? s : s.copyWithCount(s.getCount() - pay.in(s, simulate)); }
        @Override public int getSlotLimit(int i) { return 99; }
        @Override public boolean isItemValid(int i, ItemStack s) { return i == 0 && takes.test(s); }

        @Override
        public ItemStack extractItem(int i, int n, boolean simulate) {
            ItemStack s = getStackInSlot(i);
            if (s.isEmpty()) return ItemStack.EMPTY;
            ItemStack out = s.copyWithCount(Math.min(n, s.getCount()));
            if (!simulate) {
                s.shrink(out.getCount());
                till.in.removeIf(ItemStack::isEmpty);
                till.changed.run();
            }
            return out;
        }
    }
}
