package dev.trey.tfmgpetro.trade;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import dev.trey.tfmgpetro.arm.ArmBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** A valve that lets a set amount through for every redstone pulse, or, when it sells, for money. */
public class MeterBlockEntity extends TradeBlockEntity implements IHaveGoggleInformation, dev.trey.tfmgpetro.valve.Push.Counter, Batch {
    static final int MOST_LOT = 1_000_000;
    final FluidTank tank = new FluidTank(16_000) { @Override protected void onContentsChanged() { setChanged(); } };
    /** What one lot costs, and how much that is. */
    ItemStack price = new ItemStack(Items.EMERALD);
    int lot = 1000;
    /** Whether it wants money. Otherwise a redstone pulse starts a batch. */
    boolean selling;
    /** Of this batch, or paid for, and not delivered yet, mB. */
    long open, sold;
    @Nullable private UUID buyer;
    private String buyerName = "";
    /** Coins from a belt that do not make a lot yet. */
    private int loose, allowed, moved, flow, told = -1;
    private boolean stopped, powered;
    private final dev.trey.tfmgpetro.valve.Way way = new dev.trey.tfmgpetro.valve.Way();
    private final dev.trey.tfmgpetro.valve.Push.Draw draw = new dev.trey.tfmgpetro.valve.Push.Draw();

    @Override public long passed() { return sold; }

    public MeterBlockEntity(BlockPos p, BlockState s) { super(Trade.METER_ENTITY.get(), p, s); }

    /** Ponder only. */
    public void show(ItemStack price, int lot, long open) {
        selling = !price.isEmpty();
        if (selling) this.price = price;
        this.lot = lot;
        this.open = open;
    }

    private int asked() { return stopped || selling && powered || open <= 0 ? 0 : Config.meterRate(); }
    public int flow() { return flow; }
    public long open() { return open; }
    public long sold() { return sold; }
    public boolean stopped() { return stopped; }
    public ItemStack price() { return price; }
    public int lot() { return lot; }
    public FluidStack fluid() { return tank.getFluid(); }
    public void stop(boolean on) { if (stopped != on) { stopped = on; changed(); } }
    public boolean selling() { return selling; }

    /** Without money nobody needs to be kept away from it. */
    @Override boolean owns(Player p) { return !selling || super.owns(p); }

    @Override
    void placedBy(Player p) {
        powered = level.hasNeighborSignal(worldPosition); // no batch just because it was put next to a torch
        super.placedBy(p);
    }

    void powered(boolean on) {
        if (powered == on) return;
        powered = on;
        if (on && !selling) batch();
        changed();
    }

    /** Lets the set amount through once. While one is running or the valve is closed, nothing happens. */
    public void batch() {
        if (selling || stopped || open > 0) return;
        open = lot;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        changed();
    }

    /** Ends a batch early. */
    public void cancel() {
        if (selling || open == 0) return;
        open = allowed = 0;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        changed();
    }

    /** The control room; what is running keeps its amount. */
    public void lot(int mb) {
        if (selling) return;
        lot = Math.clamp(mb, 1, MOST_LOT);
        changed();
    }

    /** Self-test. */
    public void testTick() { tick(); }

    void tick() {
        allowed = (int) Math.min(Math.min(allowed + asked(), asked() * 5L), open);
        Direction facing = getBlockState().getValue(MeterBlock.FACING);
        // A pump before it or behind it does the work.
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 == 0) way.look(level, worldPosition, facing, this::asked);
        if (allowed > 0 && beside(way.out(facing)) instanceof IFluidHandler to) went(ArmBlockEntity.move(tank, to, allowed));
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        flow = Math.round(moved / 20F);
        moved = 0;
        if (flow != told && Near.anybody(level, worldPosition)) { told = flow; changed(); }
    }

    private void went(int n) {
        if (n <= 0) return;
        allowed -= n;
        moved += n;
        open -= n;
        sold += n;
        if (open > 0) return;
        open = 0;
        buyer = null;
        buyerName = "";
        level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.6F, 1.4F);
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        changed();
    }

    @Nullable
    private IFluidHandler beside(Direction d) {
        BlockPos q = worldPosition.relative(d);
        if (!level.isLoaded(q) || level.getBlockState(q).isAir() || FluidPropagator.getPipe(level, q) != null) return null;
        return level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
    }

    @Nullable
    IFluidHandler pipes(@Nullable Direction side) {
        Direction facing = getBlockState().getValue(MeterBlock.FACING);
        if (side == null || side.getAxis() != facing.getAxis()) return null;
        return new IFluidHandler() {
            private boolean in() { return way.in(level, facing, side); }
            /** What comes from there comes in at the other side. */
            private FluidStack take(@Nullable FluidStack like, int n, FluidAction a, boolean asks) {
                if (allowed <= 0 || !way.out(level, facing, side)) return FluidStack.EMPTY;
                if (asks) way.took(level, worldPosition, facing, side, false);
                FluidStack got = draw.through(level, () -> beside(side.getOpposite()) instanceof IFluidHandler h ? List.of(h) : List.of(), tank, like, Math.min(n, allowed), a);
                if (a.execute() && !got.isEmpty()) { way.took(level, worldPosition, facing, side, true); went(got.getAmount()); }
                return got;
            }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int i) { return !tank.isEmpty() || side != way.out(facing) ? tank.getFluid() : take(null, 1000, FluidAction.SIMULATE, false); }
            @Override public int getTankCapacity(int i) { return tank.getCapacity(); }
            @Override public boolean isFluidValid(int i, FluidStack f) { return in(); }
            @Override public int fill(FluidStack f, FluidAction a) {
                if (f.isEmpty() || !in()) return 0;
                int n = tank.fill(f, a);
                way.gave(level, worldPosition, facing, side, n > 0 && a.execute()); // also while it is full: somebody still wants to
                return n;
            }
            @Override public FluidStack drain(FluidStack f, FluidAction a) { return f.isEmpty() ? FluidStack.EMPTY : take(f, f.getAmount(), a, true); }
            @Override public FluidStack drain(int n, FluidAction a) { return take(null, n, a, true); }
        };
    }

    // ---- paying

    private void sell(int lots, @Nullable ServerPlayer p) {
        till.put(price, lots * price.getCount());
        open += (long) lots * lot;
        buyer = p == null ? null : p.getUUID();
        buyerName = p == null ? "" : p.getGameProfile().getName();
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 1.2F);
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        changed();
    }

    /** What is offered, as one number: nobody pays a price that was changed while they pressed the button. */
    int deal() { return (ItemStack.hashItemAndComponents(price) * 31 + price.getCount()) * 31 + lot; }

    /** @return what is wrong, empty if it went through */
    String buy(ServerPlayer p, int lots) {
        if (!selling) return "";
        if (open > 0 && buyer != null && !buyer.equals(p.getUUID())) return "busy";
        int each = price.getCount(), has = p.getInventory().items.stream().filter(s -> ItemStack.isSameItemSameComponents(s, price)).mapToInt(ItemStack::getCount).sum();
        lots = (int) Math.min(lots, Math.min(1000, (1_000_000_000L - open) / lot));
        lots = Math.min(lots, Math.min(has / each, till.room(price) / each));
        if (lots <= 0) return has < each ? "poor" : "till_full";
        int n = lots * each;
        for (ItemStack s : p.getInventory().items) if (n > 0 && ItemStack.isSameItemSameComponents(s, price)) {
            int k = Math.min(n, s.getCount());
            s.shrink(k);
            n -= k;
        }
        sell(lots, p);
        return "";
    }

    /** Whole lots that have not been touched are paid back. */
    String refund(ServerPlayer p) {
        if (!selling || open <= 0 || !(p.getUUID().equals(buyer) || owns(p))) return "";
        int lots = (int) Math.min(open / lot, till.count(price) / price.getCount());
        if (lots <= 0) return "used_up";
        int n = lots * price.getCount();
        till.take(price, n);
        ServerPlayer to = buyer == null ? p : p.server.getPlayerList().getPlayer(buyer);
        if (to == null) { till.put(price, n); return "buyer_away"; }
        for (int k; n > 0; n -= k) to.getInventory().placeItemBackInInventory(price.copyWithCount(k = Math.min(n, price.getMaxStackSize())));
        open -= (long) lots * lot;
        if (open == 0) { buyer = null; buyerName = ""; }
        changed();
        return "";
    }

    /** By belt: whoever brings the coins gets the fluid. */
    private int paid(ItemStack s, boolean simulate) {
        if (!selling || open > 0 && buyer != null) return 0;
        int n = Math.min(s.getCount(), till.room(price) - loose);
        if (n <= 0) return 0;
        if (!simulate) {
            loose += n;
            int lots = loose / price.getCount();
            loose %= price.getCount();
            if (lots > 0) sell(lots, null); else setChanged();
        }
        return n;
    }

    IItemHandler hatch() { return new Till.Door(till, s -> ItemStack.isSameItemSameComponents(s, price), this::paid, () -> hoppers); }

    @Override
    public CompoundTag view(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("Mine", owns(p));
        t.putBoolean("Selling", selling);
        t.putBoolean("Stopped", stopped);
        t.putLong("Sold", sold);
        t.putString("Owner", ownerName);
        t.put("Price", price.save(p.registryAccess()));
        t.putInt("Lot", lot);
        t.putInt("Deal", deal());
        t.putLong("Open", open);
        t.putString("Buyer", buyerName);
        t.putBoolean("Yours", buyer != null && buyer.equals(p.getUUID()));
        t.putBoolean("Held", stopped || selling && powered);
        t.putInt("Flow", flow);
        t.putInt("Has", p.getInventory().items.stream().filter(s -> ItemStack.isSameItemSameComponents(s, price)).mapToInt(ItemStack::getCount).sum());
        if (!tank.isEmpty()) t.putString("Fluid", BuiltInRegistries.FLUID.getKey(tank.getFluid().getFluid()).toString());
        if (owns(p)) {
            t.putInt("Till", till.count());
            t.putBoolean("Hoppers", hoppers);
        }
        return t;
    }

    @Override
    public void act(ServerPlayer p, String verb, int n, int deal) {
        String no = "";
        switch (verb) {
            case "buy" -> no = selling && deal != deal() ? "changed" : buy(p, Math.max(1, n));
            case "refund" -> no = refund(p);
            case "run" -> batch();
            case "cancel" -> cancel();
            default -> {
                if (!owns(p)) return;
                switch (verb) {
                    case "price" -> {
                        ItemStack s = p.getMainHandItem();
                        if (s.isEmpty()) no = "hold";
                        else if (open > 0 || loose > 0) no = "busy";
                        else price = s.copyWithCount(Math.min(s.getCount(), s.getMaxStackSize()));
                    }
                    case "count" -> { if (open > 0) no = "busy"; else price = price.copyWithCount(Math.clamp(n, 1, price.getMaxStackSize())); }
                    case "selling" -> {
                        if (open > 0) no = "busy";
                        else if (selling) { till.empty(p); loose = 0; selling = false; }
                        else { if (!super.owns(p)) { owner = p.getUUID(); ownerName = p.getGameProfile().getName(); } selling = true; }
                    }
                    case "lot" -> { if (selling && open > 0) no = "busy"; else lot = Math.clamp(n, 1, MOST_LOT); }
                    case "till" -> till.empty(p);
                    case "hoppers" -> hoppers = !hoppers;
                    case "stop" -> stopped = !stopped;
                    default -> {}
                }
                changed();
            }
        }
        if (!no.isEmpty()) p.displayClientMessage(Component.translatable("tfmgpetro.trade." + no).withStyle(ChatFormatting.YELLOW), true);
    }

    Component status() {
        if (stopped || selling && powered) return Component.translatable("tfmgpetro.trade.held").withStyle(ChatFormatting.RED);
        if (tank.isEmpty() && flow == 0 && (open > 0 || selling)) return Component.translatable("tfmgpetro.valve.empty").withStyle(ChatFormatting.YELLOW);
        if (open > 0) return Component.translatable("tfmgpetro.trade.open", open, flow).withStyle(ChatFormatting.GREEN);
        return Component.translatable(selling ? "tfmgpetro.trade.shut" : "tfmgpetro.trade.ready").withStyle(ChatFormatting.GRAY);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(t, status());
        if (!selling) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.trade.batch", lot / 1000.0).withStyle(ChatFormatting.GOLD)));
        else t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.trade.price", lot, tank.isEmpty() ? Component.literal("...") : tank.getFluid().getHoverName(), price.getCount(), price.getHoverName()).withStyle(ChatFormatting.GOLD)));
        t.add(Component.literal("    ").append(status()));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.put("Tank", tank.writeToNBT(r, new CompoundTag()));
        t.put("Price", price.save(r));
        t.putBoolean("Selling", selling);
        t.putInt("Lot", lot);
        t.putBoolean("Back", way.back());
        t.putLong("Open", open);
        t.putLong("Sold", sold);
        t.putInt("Loose", loose);
        t.putInt("Flow", flow);
        t.putBoolean("Stopped", stopped);
        t.putBoolean("Powered", powered);
        if (buyer != null) t.putUUID("Buyer", buyer);
        t.putString("BuyerName", buyerName);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        tank.readFromNBT(r, t.getCompound("Tank"));
        ItemStack.parse(r, t.getCompound("Price")).ifPresent(s -> price = s);
        selling = t.contains("Selling") ? t.getBoolean("Selling") : t.contains("Lot"); // 0.10.0 could only sell
        if (t.contains("Lot")) lot = Math.max(1, t.getInt("Lot"));
        way.back(t.getBoolean("Back"));
        open = t.getLong("Open");
        sold = t.getLong("Sold");
        loose = t.getInt("Loose");
        flow = t.getInt("Flow");
        stopped = t.getBoolean("Stopped");
        powered = t.getBoolean("Powered");
        buyer = t.hasUUID("Buyer") ? t.getUUID("Buyer") : null;
        buyerName = t.getString("BuyerName");
    }
}
