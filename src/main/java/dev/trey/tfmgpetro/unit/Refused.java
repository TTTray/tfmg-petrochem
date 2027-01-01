package dev.trey.tfmgpetro.unit;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** The last fluid a machine turned away, for some seconds, so the goggles can name it. A pipe offers it again and again; only news is sent. */
public final class Refused {
    private static final int SHOWN = 200, AGAIN = 60;
    private FluidStack what = FluidStack.EMPTY;
    private long at, sent;
    private int how;

    /** @return whether the players have to be told */
    public boolean note(Level l, FluidStack f, int how) {
        long now = l.getGameTime();
        boolean news = !FluidStack.isSameFluid(what, f) || this.how != how || now - at >= SHOWN || now - sent >= AGAIN;
        what = f.copyWithAmount(1);
        this.how = how;
        at = now;
        if (news) sent = now;
        return news;
    }

    public boolean on(Level l) { return l != null && !what.isEmpty() && l.getGameTime() - at < SHOWN; }
    public FluidStack what() { return what; }
    public int how() { return how; }

    public void write(CompoundTag t, HolderLookup.Provider r) {
        if (what.isEmpty()) return;
        t.put("Refused", what.save(r));
        t.putLong("RefusedAt", at);
        t.putInt("RefusedHow", how);
    }
    public void read(CompoundTag t, HolderLookup.Provider r) {
        what = t.contains("Refused") ? FluidStack.parseOptional(r, t.getCompound("Refused")) : FluidStack.EMPTY;
        at = t.getLong("RefusedAt");
        how = t.getInt("RefusedHow");
    }

    /** "Takes a, b, c", six names at most. */
    public static Component takes(List<FluidStack> l) {
        var names = new ArrayList<String>();
        var all = Component.empty();
        boolean more = false;
        for (FluidStack f : l) {
            String n = f.getHoverName().getString();
            if (names.contains(n)) continue;
            if (names.size() == 6) { more = true; break; }
            if (!names.isEmpty()) all.append(", ");
            all.append(f.getHoverName());
            names.add(n);
        }
        return Component.translatable(more ? "tfmgpetro.refused.takes_more" : "tfmgpetro.refused.takes", all);
    }
}
