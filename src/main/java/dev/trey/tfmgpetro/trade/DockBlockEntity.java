package dev.trey.tfmgpetro.trade;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.List;

/** Takes what somebody has ordered and pays for it as it comes in. */
public class DockBlockEntity extends TradeBlockEntity implements IFluidHandler, IHaveGoggleInformation {
    private int moved, flow, allowed;
    private int openCount;

    public DockBlockEntity(BlockPos p, BlockState s) { super(Trade.DOCK_ENTITY.get(), p, s); }

    @Nullable private Orders.Book book() { return owner == null || level == null || level.getServer() == null ? null : Orders.of(level.getServer()).book(level.getServer(), owner); }

    void tick() {
        allowed = Math.min(allowed + Config.dockRate(), Config.dockRate() * 5);
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        int was = flow;
        flow = Math.round(moved / 20F);
        moved = 0;
        Orders.Book b = book();
        int n = b == null ? 0 : b.open.size();
        if (was == flow && n == openCount) return;
        openCount = n;
        if (dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) changed();
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    public int flow() { return flow; }
    public int orders() { Orders.Book b = book(); return b == null ? 0 : b.open.size(); }
    public long filled() { Orders.Book b = book(); return b == null ? 0 : b.filled; }
    /** mB of all fluids still wanted. */
    public long left() { Orders.Book b = book(); return b == null ? 0 : b.open.stream().filter(o -> o.fluid).mapToLong(Orders.Order::left).sum(); }
    int signal() { return flow > 0 ? 15 : 0; }

    /** Far from the middle of the world everything is dearer: a reason to have ships. */
    double farPay() {
        double d = Math.sqrt(worldPosition.distSqr(level.getSharedSpawnPos()));
        return 1 + Math.min(Config.dockFarMost(), d / 1000 * Config.dockFar()) / 100;
    }

    /** @return how much of it is taken */
    private int deliver(Orders.Book b, Orders.Order o, int n, boolean really) {
        n = Math.min(n, o.left());
        if (n <= 0 || till.room(o.reward(1)) < (o.big ? 1 : Math.ceil(o.owed + o.worth(n) * 1.5 * farPay()) + 1)) return 0;
        if (!really) return n;
        o.done += n;
        moved += o.fluid ? n : 0;
        double pay = o.big ? 0 : o.worth(n) * farPay();
        if (o.left() == 0) {
            pay += o.big ? 1 : o.worth(o.amount) * farPay() * Config.dockBonus() / 100;
            b.open.remove(o);
            b.filled++;
            level.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8F, 1);
            changed();
        }
        o.owed += pay;
        // At the end the last bit is rounded, but nobody goes away with nothing.
        int whole = o.left() > 0 ? (int) o.owed : Math.max(o.paid == 0 ? 1 : 0, (int) Math.round(o.owed));
        if (whole > 0) {
            o.owed -= whole;
            o.paid += whole;
            till.put(o.reward(1), whole);
        }
        Orders.of(level.getServer()).setDirty();
        setChanged();
        return n;
    }

    // ---- fluids: any side

    @Nullable
    private Orders.Order wanted(FluidStack f) {
        Orders.Book b = f.isEmpty() || !f.isComponentsPatchEmpty() ? null : book();
        if (b != null) for (Orders.Order o : b.open) if (o.fluid && f.is(o.what())) return o;
        return null;
    }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int i) { return FluidStack.EMPTY; }
    @Override public int getTankCapacity(int i) { return 16_000; }
    @Override public boolean isFluidValid(int i, FluidStack f) { return wanted(f) != null; }
    @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }

    @Override
    public int fill(FluidStack f, FluidAction a) {
        Orders.Order o = isRemoved() ? null : wanted(f);
        if (o == null) return 0;
        int n = deliver(book(), o, Math.min(f.getAmount(), allowed), a.execute());
        if (a.execute()) allowed -= n;
        return n;
    }

    // ---- items, and what it pays

    private int brought(ItemStack s, boolean simulate) {
        Orders.Book b = book();
        if (b != null && s.isComponentsPatchEmpty()) for (Orders.Order o : b.open) if (!o.fluid && s.is(o.item())) return deliver(b, o, s.getCount(), !simulate);
        return 0;
    }

    IItemHandler hatch() { return new Till.Door(till, s -> { Orders.Book b = book(); return b != null && b.open.stream().anyMatch(o -> !o.fluid && s.is(o.item())); }, this::brought, () -> hoppers); }

    @Override
    CompoundTag view(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("Mine", owns(p));
        t.putString("Owner", ownerName);
        Orders.Book b = book();
        ListTag l = new ListTag();
        long today = Orders.day(p.server);
        if (b != null) for (Orders.Order o : b.open) {
            CompoundTag c = o.save();
            c.putInt("Pays", o.big ? 1 : Math.max(1, (int) Math.round(o.worth(o.amount) * farPay() * (1 + Config.dockBonus() / 100.0))));
            c.put("Reward", o.reward(1).save(p.registryAccess()));
            c.putInt("Days", (int) (o.until - today));
            l.add(c);
        }
        t.put("Orders", l);
        t.putInt("Till", till.count());
        t.putLong("Filled", b == null ? 0 : b.filled);
        t.putBoolean("Hoppers", hoppers);
        t.putBoolean("Swap", b != null && b.swapped != today);
        t.putInt("Far", (int) Math.round((farPay() - 1) * 100));
        t.putInt("Bonus", Config.dockBonus());
        t.putInt("Flow", flow);
        return t;
    }

    @Override
    void act(ServerPlayer p, String verb, int n) {
        if (!owns(p)) return;
        switch (verb) {
            case "till" -> till.empty(p);
            case "hoppers" -> hoppers = !hoppers;
            case "swap" -> { Orders.Book b = book(); if (b != null) Orders.of(p.server).swap(p.server, b, n); }
            default -> {}
        }
        changed();
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.dock.open", openCount).withStyle(ChatFormatting.GRAY)));
        if (flow > 0) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.dock.flow", flow).withStyle(ChatFormatting.GREEN)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putInt("Flow", flow);
        t.putInt("Count", openCount);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        flow = t.getInt("Flow");
        openCount = t.getInt("Count");
    }
}
