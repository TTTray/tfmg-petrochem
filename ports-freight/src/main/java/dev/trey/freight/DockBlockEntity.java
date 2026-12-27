package dev.trey.freight;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.freight.Harbor.Cargo;
import dev.trey.freight.Harbor.Contract;
import dev.trey.freight.Harbor.Info;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A dock: what has been ordered goes in, pay and arrivals come out, and ships come for it. */
public class DockBlockEntity extends BlockEntity implements IFluidHandler, IHaveGoggleInformation {
    public enum Phase { NONE, COMING, MOORED, LEAVING }
    /** BUYER fetches what was ordered, CARRIER takes goods to another dock, ARRIVAL brings some. */
    enum Trip { BUYER, CARRIER, ARRIVAL }

    /** A tank and a chest for what came in. */
    static final int TANK = 64_000, CHEST = 27;

    @Nullable UUID owner;
    String ownerName = "", name = "";
    /** Whether hoppers may empty the till, whether others may send goods here, whether the ship comes from the other side. */
    boolean hoppers, open, flip;
    /** A port nobody built. It has orders and a shop of its own, and somebody can claim it. */
    boolean natural;
    /** Sending goods to another dock in place of filling orders. */
    boolean sends;
    @Nullable BlockPos to;
    final Till till = new Till(54, this::setChanged), purse = new Till(9, this::setChanged), chest = new Till(CHEST, this::setChanged);
    final FluidTank tank = new FluidTank(TANK) { @Override protected void onContentsChanged() { setChanged(); } };

    // the ship
    Phase phase = Phase.NONE;
    Trip trip = Trip.BUYER;
    /** null: no room or no wish for one, then everything goes on without. */
    @Nullable Lane lane;
    String blocked = "";
    long since, rest, called = -1000, busy;
    /** What it has taken, in mB and in items, and what it carries. */
    long took;
    private FluidStack load = FluidStack.EMPTY;
    private final Till hold = new Till(256, this::setChanged);
    @Nullable private Harbor.Transit bringing;

    private int moved, flow, allowed, openCount;
    private boolean known;

    // selling straight off a ship of a player
    @Nullable UUID seller;
    @Nullable private UUID sellersShip;

    // a claimed port
    int supplies;
    long day = Long.MIN_VALUE, shopDay = Long.MIN_VALUE;
    double earned;
    private int[] stockLeft = {};

    public DockBlockEntity(BlockPos p, BlockState s) { super(Freight.DOCK_ENTITY.get(), p, s); }

    boolean air() { return ((DockBlock) getBlockState().getBlock()).air; }
    private Direction front() { return getBlockState().getValue(DockBlock.FACING); }
    private ServerLevel server() { return (ServerLevel) level; }
    GlobalPos here() { return GlobalPos.of(level.dimension(), worldPosition); }
    private long now() { return level.getGameTime(); }
    private Harbor harbor() { return Harbor.of(level.getServer()); }
    boolean aboard() { return Fleet.aboard(level, worldPosition); }

    void placedBy(Player p) {
        owner = p.getUUID();
        ownerName = p.getGameProfile().getName();
        String first = ownerName + (air() ? "'s air dock" : "'s dock");
        name = first;
        for (int i = 2; named(name); i++) name = first + " " + i;
        known = false;
        if (!aboard()) meet();
        changed();
    }

    private boolean named(String n) { return harbor().docks().entrySet().stream().anyMatch(e -> !e.getKey().equals(here()) && e.getValue().name().equals(n)); }

    boolean owns(Player p) { return owner == null && !natural || p.getUUID().equals(owner) || p.hasPermissions(2); }

    void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private void sound(SoundEvent s, float pitch) { level.playSound(null, worldPosition, s, SoundSource.BLOCKS, 1.5F, pitch); }

    // ---- who it is

    private static final String[] A = {"Marl", "Ash", "Fair", "Grey", "Kings", "North", "Salt", "Gull", "Iron", "Copper", "Lantern", "Wester", "Oster", "Raven", "Silver", "Thorn", "Amber", "Hollow", "Bramble", "Tide"},
            SEA = {"mouth", "haven", "port", "wick", "ness", "quay", "sund", "ferry"}, SKY = {"crest", "hold", "mast", "reach", "loft", "spire", "drift", "watch"};

    private void meet() {
        known = true;
        if (natural && name.isEmpty()) {
            RandomSource r = RandomSource.create(worldPosition.asLong() ^ 0x5DEECE66DL);
            r.nextInt();
            String[] end = air() ? SKY : SEA;
            name = A[r.nextInt(A.length)] + end[r.nextInt(end.length)];
            changed();
        }
        harbor().register(here(), new Info(name, air(), natural, natural || open, owner, ownerName));
    }

    void gone() { harbor().remove(here()); }

    /** Whose orders these are: every port has its own, all docks of a player share theirs. */
    @Nullable
    private UUID bookOf() { return natural ? UUID.nameUUIDFromBytes((level.dimension().location() + " " + worldPosition.asLong()).getBytes()) : owner; }

    @Nullable
    Orders.Book book() {
        UUID who = level == null || level.getServer() == null ? null : bookOf();
        return who == null ? null : Orders.of(level.getServer()).book(level.getServer(), who);
    }

    // ---- every tick

    void tick() {
        long t = now();
        allowed = Math.min(allowed + Config.RATE.get(), Config.RATE.get() * 5);
        if (phase != Phase.NONE) sail(t);
        if (seller != null && (t + worldPosition.hashCode()) % 5 == 0) sell();
        if ((t + worldPosition.hashCode()) % 20 == 0) second(t);
    }

    void second(long t) {
        if (!known) {
            if (aboard()) return;
            meet();
        }
        if (phase == Phase.NONE && t >= rest) call(t);
        if ((t / 20) % 2 == 0 && harbor().anyTo(here())) unloadCrates();
        int was = flow;
        flow = Math.round(moved / 20F);
        moved = 0;
        Orders.Book b = book();
        int n = b == null ? 0 : b.open.size();
        if (was == flow && n == openCount) return;
        openCount = n;
        if (level.hasNearbyAlivePlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 16)) changed();
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    /** What the control system of Petrochemical Works reads, by name: flow, orders open, mB still wanted, orders filled. */
    public double[] readings() {
        Orders.Book b = book();
        return new double[]{flow, b == null ? 0 : b.open.size(), b == null ? 0 : b.open.stream().filter(o -> o.fluid).mapToLong(Orders.Order::left).sum(), b == null ? 0 : b.filled};
    }

    int signal() { return flow > 0 ? 15 : 0; }

    // ---- ships

    /** Seconds in ticks; without a ship nobody has to wait for one. */
    private int trip() { return lane == null ? 0 : Config.TRIP.get() * 20; }

    private void call(long t) {
        Trip next;
        if (harbor().soonest(level.getServer(), here()) == 0 || harbor().stranded(level.getServer(), here())) next = Trip.ARRIVAL;
        else if (t - called > 40) return;
        else if (sends) {
            if (!canSend().isEmpty()) return;
            next = Trip.CARRIER;
        } else next = Trip.BUYER;
        look();
        if (lane == null && Config.VISITS.get() && !Config.BLOCKED.get()) { rest = t + 100; return; }
        if (next == Trip.ARRIVAL && (bringing = harbor().land(level.getServer(), here())) == null) return;
        trip = next;
        phase = Phase.COMING;
        since = busy = t;
        took = 0;
        if (next == Trip.ARRIVAL) {
            load = bringing.cargo.fluid().copy();
            hold.all().clear();
            bringing.cargo.items().forEach(s -> hold.put(s, s.getCount()));
        }
        changed();
    }

    /** Finds the way, or says what is in it. */
    void look() {
        blocked = "";
        lane = aboard() ? null : Lane.find(level, worldPosition, front(), air(), flip, s -> blocked = s);
        if (!Config.VISITS.get()) lane = null;
    }

    private void sail(long t) {
        switch (phase) {
            case COMING -> {
                if (t - since < trip()) return;
                enter(Phase.MOORED, t);
                if (lane != null) sound(SoundEvents.BELL_BLOCK, air() ? 1.3F : 0.8F);
            }
            case MOORED -> {
                if (trip == Trip.ARRIVAL) {
                    unload();
                    if (!load.isEmpty() || !hold.isEmpty()) return;
                    bringing = null;
                } else {
                    boolean full = took >= Config.HOLD.get() * 1000L || hold.all().size() >= Config.STACKS.get();
                    if (!full && t - busy < Config.WAIT.get() * 20L) return;
                    if (trip == Trip.CARRIER && !castOff()) return;
                }
                enter(Phase.LEAVING, t);
                if (lane != null) sound(SoundEvents.BELL_BLOCK, air() ? 1.5F : 1);
            }
            case LEAVING -> {
                if (t - since < trip()) return;
                rest = t + (lane == null ? 0 : 60);
                enter(Phase.NONE, t);
            }
            default -> {}
        }
    }

    private void enter(Phase p, long t) {
        phase = p;
        since = busy = t;
        changed();
    }

    /** Whether goods can go in now. If a ship is missing, it is called. */
    private boolean ready() {
        if (phase == Phase.MOORED && trip == (sends ? Trip.CARRIER : Trip.BUYER)) return true;
        if (level != null) called = now();
        return false;
    }

    // ---- to another dock

    int fee() { return to == null ? 0 : Harbor.fee(worldPosition, to, air()); }
    private int funds() { return Money.unit().equals(Money.BANK) ? owner == null ? 0 : (int) Math.min(Integer.MAX_VALUE, harbor().balance(owner)) : purse.count(Money.stack(Money.unit(), 1)); }

    /** Empty if a ship can go. */
    String canSend() {
        if (to == null) return "Choose where it should go";
        Info i = harbor().info(GlobalPos.of(level.dimension(), to));
        if (i == null) return "That dock is gone";
        if (!maySend(i)) return "That dock does not take goods from you";
        return funds() < fee() ? "Not enough to pay the ship" : "";
    }

    private boolean maySend(Info i) { return i.air() == air() && (i.natural() ? owner != null && owner.equals(i.owner()) : i.open() || owner != null && owner.equals(i.owner())); }

    /** Loaded, paid and off. False if it has to stay. */
    private boolean castOff() {
        if (load.isEmpty() && hold.isEmpty()) return true;
        Info i = to == null ? null : harbor().info(GlobalPos.of(level.dimension(), to));
        int fee = fee();
        if (i == null || funds() < fee) return false;
        if (Money.unit().equals(Money.BANK)) harbor().bank(owner, -fee); else purse.take(Money.stack(Money.unit(), 1), fee);
        Harbor.Transit t = new Harbor.Transit();
        t.from = here();
        t.to = GlobalPos.of(level.dimension(), to);
        t.fromName = name;
        t.toName = i.name();
        t.owner = owner;
        t.cargo = new Cargo(load.copy(), hold.all().stream().map(ItemStack::copy).toList());
        t.arrives = Harbor.now(level.getServer()) + Harbor.seconds(worldPosition, to, air()) * 20L;
        harbor().send(level.getServer(), t);
        load = FluidStack.EMPTY;
        hold.all().clear();
        setChanged();
        return true;
    }

    /** A ship that came in hands over its cargo as fast as there is room. */
    private void unload() {
        if (!load.isEmpty()) {
            int n = tank.fill(load.copyWithAmount(Math.min(load.getAmount(), Config.RATE.get())), FluidAction.EXECUTE);
            load.shrink(n);
            moved += n;
            if (n > 0) setChanged();
        }
        if (!hold.isEmpty() && now() % 4 == 0) {
            ItemStack s = hold.all().getFirst();
            int n = Math.min(s.getCount(), chest.room(s));
            if (n <= 0) return;
            chest.put(s, n);
            s.shrink(n);
            hold.clean();
        }
    }

    // ---- orders

    /** Far from the middle of the world everything is dearer: a reason to have ships. */
    double farPay() {
        double d = Math.sqrt(worldPosition.distSqr(level.getSharedSpawnPos()));
        return 1 + Math.min(Config.FAR_MOST.get(), d / 1000 * Config.FAR.get()) / 100;
    }

    /** @param who gets the pay in person; null: it goes into the till  @return how much of it is taken */
    private int deliver(Orders.Book b, Orders.Order o, int n, boolean really, @Nullable UUID who) {
        n = Math.min(n, o.left());
        boolean bank = o.pay.equals(Money.BANK);
        if (bank && who == null) who = owner;
        if (n <= 0 || bank && who == null || who == null && till.room(o.reward(1)) < (o.big ? 1 : Math.ceil(o.owed + o.worth(n) * 1.5 * farPay()) + 1)) return 0;
        if (!really) return n;
        o.done += n;
        moved += o.fluid ? n : 0;
        took += o.fluid ? n : n * 1000L / o.item().getDefaultMaxStackSize() * Config.HOLD.get() / Config.STACKS.get();
        busy = now();
        double pay = o.big ? 0 : o.worth(n) * farPay();
        if (o.left() == 0) {
            pay += o.big ? 1 : o.worth(o.amount) * farPay() * Config.BONUS.get() / 100;
            b.open.remove(o);
            b.filled++;
            sound(SoundEvents.PLAYER_LEVELUP, 1);
            changed();
        }
        o.owed += pay;
        // At the end the last bit is rounded, but nobody goes away with nothing.
        int whole = o.left() > 0 ? (int) o.owed : Math.max(o.paid == 0 ? 1 : 0, (int) Math.round(o.owed));
        if (whole > 0) {
            o.owed -= whole;
            o.paid += whole;
            if (who != null) Money.give(level.getServer(), who, o.pay, whole); else till.put(o.reward(1), whole);
        }
        Orders.of(level.getServer()).setDirty();
        setChanged();
        return n;
    }

    @Nullable
    private Orders.Order wanted(Orders.Book b, FluidStack f) {
        if (b != null && !f.isEmpty() && f.isComponentsPatchEmpty()) for (Orders.Order o : b.open) if (o.fluid && f.is(o.what())) return o;
        return null;
    }

    @Nullable
    private Orders.Order wanted(Orders.Book b, ItemStack s) {
        if (b != null && !s.isEmpty() && s.isComponentsPatchEmpty()) for (Orders.Order o : b.open) if (!o.fluid && s.is(o.item())) return o;
        return null;
    }

    // ---- pipes: orders and cargo in, arrivals out, any side

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int i) { return tank.getFluid(); }
    @Override public int getTankCapacity(int i) { return TANK; }
    @Override public boolean isFluidValid(int i, FluidStack f) { return sends || wanted(book(), f) != null; }
    @Override public FluidStack drain(FluidStack f, FluidAction a) { return tank.drain(f, a); }
    @Override public FluidStack drain(int n, FluidAction a) { return tank.drain(n, a); }

    @Override
    public int fill(FluidStack f, FluidAction a) {
        if (isRemoved() || level == null || level.isClientSide || f.isEmpty()) return 0;
        int n = Math.min(f.getAmount(), allowed);
        if (sends) {
            if (!load.isEmpty() && !FluidStack.isSameFluidSameComponents(load, f) || !ready()) return 0;
            n = Math.min(n, Config.HOLD.get() * 1000 - load.getAmount());
            if (n <= 0 || !a.execute()) return Math.max(0, n);
            if (load.isEmpty()) load = f.copyWithAmount(n); else load.grow(n);
            took = Math.max(took, load.getAmount());
            moved += n;
            busy = now();
            setChanged();
        } else {
            Orders.Book b = book();
            Orders.Order o = wanted(b, f);
            if (o == null || !ready()) return 0;
            n = deliver(b, o, n, a.execute(), null);
        }
        if (a.execute()) allowed -= n;
        return n;
    }

    // ---- hoppers and belts: slot 0 takes, then come what arrived and, if allowed, the till

    private int brought(ItemStack s, boolean simulate) {
        if (sends) {
            if (!ready()) return 0;
            int n = Math.min(s.getCount(), (Config.STACKS.get() - hold.all().size()) * s.getMaxStackSize());
            if (n <= 0 || simulate) return Math.max(0, n);
            hold.put(s, n);
            busy = now();
            return n;
        }
        Orders.Book b = book();
        Orders.Order o = wanted(b, s);
        return o == null || !ready() ? 0 : deliver(b, o, s.getCount(), !simulate, null);
    }

    final IItemHandler hatch = new IItemHandler() {
        private Till from(int i) { return i <= chest.all().size() ? chest : till; }
        private int slot(int i) { return i <= chest.all().size() ? i - 1 : i - 1 - chest.all().size(); }
        @Override public int getSlots() { return 1 + chest.all().size() + (hoppers ? till.all().size() : 0); }
        @Override public ItemStack getStackInSlot(int i) { return i <= 0 || i >= getSlots() ? ItemStack.EMPTY : from(i).all().get(slot(i)); }
        @Override public int getSlotLimit(int i) { return 99; }
        @Override public boolean isItemValid(int i, ItemStack s) { return i == 0 && (sends || wanted(book(), s) != null); }

        @Override
        public ItemStack insertItem(int i, ItemStack s, boolean simulate) {
            if (i != 0 || s.isEmpty() || level == null || level.isClientSide) return s;
            int n = brought(s, simulate);
            return n == 0 ? s : s.copyWithCount(s.getCount() - n);
        }

        @Override
        public ItemStack extractItem(int i, int n, boolean simulate) {
            ItemStack s = getStackInSlot(i);
            if (s.isEmpty()) return ItemStack.EMPTY;
            ItemStack out = s.copyWithCount(Math.min(n, s.getCount()));
            if (!simulate) {
                Till t = from(i);
                s.shrink(out.getCount());
                t.clean();
            }
            return out;
        }
    };

    // ---- ships of the players

    /** Starts selling what is ordered out of the vaults and tanks of a ship that lies here. Pay goes to whoever asked. */
    void startSelling(ServerPlayer p) {
        Orders.Book b = book();
        int n = 0;
        if (b != null) for (ItemStack s : p.getInventory().items) for (Orders.Order o; (o = wanted(b, s)) != null; ) {
            int k = deliver(b, o, s.getCount(), true, p.getUUID());
            if (k == 0) break;
            s.shrink(k);
            n += k;
        }
        if (seller != null && !seller.equals(p.getUUID())) { // or the pay for one ship would go to somebody else
            if (n == 0) tell(p, "Somebody else is selling here just now");
            return;
        }
        for (Fleet.Ship s : Fleet.near(server(), worldPosition)) if (offers(s)) {
            seller = p.getUUID();
            sellersShip = s.id();
            tell(p, "Taking it off " + s.name());
            changed();
            return;
        }
        tell(p, n > 0 ? "Sold what you had with you" : "Nothing that is ordered here, neither with you nor on a ship that lies still within " + Config.REACH.get() + " blocks");
    }

    private boolean offers(Fleet.Ship s) {
        Orders.Book b = book();
        if (b == null) return false;
        for (Orders.Order o : b.open) {
            if (o.fluid) { for (IFluidHandler h : s.fluids()) if (!h.drain(new FluidStack(o.what(), 1), FluidAction.SIMULATE).isEmpty()) return true; }
            else for (IItemHandler h : s.items()) for (int i = 0; i < h.getSlots(); i++) if (wanted(b, h.getStackInSlot(i)) == o) return true;
        }
        return false;
    }

    void sell() {
        Orders.Book b = book();
        Fleet.Ship s = b == null ? null : Fleet.near(server(), worldPosition).stream().filter(x -> x.id().equals(sellersShip)).findFirst().orElse(null);
        int left = Config.RATE.get() * 5, before = left;
        if (s != null) for (Orders.Order o : List.copyOf(b.open)) {
            if (left <= 0) break;
            if (o.fluid) for (IFluidHandler h : s.fluids()) {
                int may = deliver(b, o, Math.min(left, h.drain(new FluidStack(o.what(), Math.min(left, Math.max(1, o.left()))), FluidAction.SIMULATE).getAmount()), false, seller);
                if (may <= 0) continue;
                int n = h.drain(new FluidStack(o.what(), may), FluidAction.EXECUTE).getAmount();
                left -= deliver(b, o, n, true, seller);
            } else for (IItemHandler h : s.items()) for (int i = 0; i < h.getSlots() && left > 0 && o.left() > 0; i++) {
                if (wanted(b, h.getStackInSlot(i)) != o) continue;
                int n = h.extractItem(i, deliver(b, o, h.getStackInSlot(i).getCount(), false, seller), false).getCount();
                deliver(b, o, n, true, seller);
                left -= n * 1000 / 64 + 1;
            }
        }
        if (left < before) return;
        if (level.getServer().getPlayerList().getPlayer(seller) instanceof ServerPlayer p) tell(p, s == null ? "The ship has left" : "That is all that was ordered of it");
        seller = sellersShip = null;
        changed();
    }

    // ---- contracts

    private void loadCrates(ServerPlayer p, int id) {
        Contract c = harbor().contract(id);
        if (c == null || !p.getUUID().equals(c.who) || c.ship != null || !c.from.equals(worldPosition) || !c.dim.equals(level.dimension())) return;
        List<Fleet.Ship> all = Fleet.near(server(), worldPosition);
        for (Fleet.Ship s : all) {
            ItemStack crates = Freight.crate(c, c.crates);
            if (put(s, crates, true) > 0) continue;
            put(s, crates, false);
            c.ship = s.id();
            c.seen = worldPosition;
            harbor().setDirty();
            sound(SoundEvents.BARREL_CLOSE, 0.8F);
            tell(p, c.crates + " crates are in the vaults of " + s.name() + ". Take them to " + c.toName + " at " + c.to.getX() + " " + c.to.getZ());
            return;
        }
        tell(p, all.isEmpty() ? "No ship or train with a vault lies still within " + Config.REACH.get() + " blocks of the dock" : "Not enough room for " + c.crates + " crates. They need " + (c.crates + 15) / 16 + " free slots in a vault or container");
    }

    /** @return how many are left over */
    private static int put(Fleet.Ship s, ItemStack what, boolean simulate) {
        int left = what.getCount(), max = what.getMaxStackSize();
        for (IItemHandler h : s.items()) for (int i = 0; i < h.getSlots() && left > 0; i++) {
            // Empty slots only: then a trial tells the truth.
            if (!h.getStackInSlot(i).isEmpty()) continue;
            int n = Math.min(left, max);
            left -= n - h.insertItem(i, what.copyWithCount(n), simulate).getCount();
        }
        return left;
    }

    void unloadCrates() {
        List<Contract> due = harbor().to(here());
        if (due.isEmpty()) return;
        List<Fleet.Ship> all = Fleet.near(server(), worldPosition);
        for (Contract c : due) for (Fleet.Ship s : all) {
            if (!s.id().equals(c.ship)) continue;
            int n = 0;
            for (IItemHandler h : s.items()) for (int i = 0; i < h.getSlots() && c.delivered + n < c.crates; i++)
                if (Freight.contractOf(h.getStackInSlot(i)) == c.id) n += h.extractItem(i, c.crates - c.delivered - n, false).getCount();
            if (n > 0) delivered(c, n);
        }
    }

    void delivered(Contract c, int n) {
        c.delivered += n;
        c.owed += c.pays * n / c.crates;
        boolean all = c.delivered >= c.crates;
        int whole = all ? Math.max(c.paid == 0 ? 1 : 0, (int) Math.round(c.owed)) : (int) c.owed;
        c.owed -= whole;
        c.paid += whole;
        Money.give(level.getServer(), c.who, c.pay, whole);
        cut(whole * worthOf(c.pay), c.who);
        harbor().setDirty();
        sound(SoundEvents.PLAYER_LEVELUP, all ? 1 : 1.4F);
        if (level.getServer().getPlayerList().getPlayer(c.who) instanceof ServerPlayer p) tell(p, n + " crates of " + c.goods + " delivered to " + name + ", " + whole + " " + Money.name(c.pay) + (all ? "" : ". " + (c.crates - c.delivered) + " are still missing"));
        if (all) harbor().end(c);
    }

    private static double worthOf(String pay) { return pay.equals(Money.unit()) ? Money.worth() : Prices.rewards().stream().filter(r -> r.id().equals(pay)).mapToDouble(Prices.Price::each).findFirst().orElse(0); }

    // ---- ports

    /** The owner's share of what somebody else earned or spent here. */
    private void cut(double points, UUID by) {
        if (!natural || owner == null || owner.equals(by)) return;
        days();
        if (supplies > 0 || Config.SUPPLIES.get() == 0) earned += points * Config.CUT.get() / 100;
        setChanged();
    }

    /** Catches up on the days that have gone by, wherever everybody was. */
    void days() {
        long today = Orders.day(level.getServer());
        if (!natural || owner == null || day == Long.MIN_VALUE || day >= today) { if (day != today) { day = today; setChanged(); } return; }
        int use = Config.SUPPLIES.get(), n = (int) Math.min(today - day, 1000);
        if (use > 0) n = Math.min(n, supplies / use);
        supplies -= n * use;
        earned += n * (double) Config.INCOME.get();
        day = today;
        setChanged();
    }

    private int most() { return Math.max(64, Config.SUPPLIES.get() * 7); }

    void claim(ServerPlayer p) {
        int cost = Money.cost(Config.CLAIM.get());
        if (!natural || owner != null || !Config.CLAIMS.get()) return;
        if (harbor().claimed(p.getUUID()) >= Config.CLAIM_MOST.get()) { tell(p, "You have " + Config.CLAIM_MOST.get() + " ports already"); return; }
        if (!Money.take(p, Money.unit(), cost)) { tell(p, "That costs " + cost + " " + Money.name(Money.unit())); return; }
        owner = p.getUUID();
        ownerName = p.getGameProfile().getName();
        day = Orders.day(level.getServer());
        supplies = 0;
        earned = 0;
        meet();
        sound(SoundEvents.BELL_BLOCK, 1);
        tell(p, name + " is yours. It earns you something as long as it has supplies");
    }

    private void supply(ServerPlayer p) {
        days();
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(Freight.SUPPLIES)) {
            int k = Math.min(s.getCount(), most() - supplies);
            s.shrink(k);
            supplies += k;
            n += k;
        }
        tell(p, n > 0 ? n + " supplies stored" : supplies >= most() ? "The storeroom is full" : "You have nothing with you that a port can use: bread, baked potatoes, dried kelp, coal, charcoal, torches or planks");
        setChanged();
    }

    /** Paid like a contract, once there is enough for one of something. */
    private void collect(ServerPlayer p) {
        days();
        Money.Pay pay = Money.pick(level.random, earned, x -> false);
        int n = (int) (earned / pay.each());
        if (n <= 0) { tell(p, "Not enough yet"); return; }
        earned -= n * pay.each();
        Money.give(level.getServer(), p.getUUID(), pay.what(), n);
        setChanged();
    }

    /** What the shop has today. */
    record Ware(String id, int lot, int price) {}

    List<Ware> shop() {
        List<Ware> l = new ArrayList<>();
        List<Prices.Price> all = new ArrayList<>(Prices.stock());
        long today = Orders.day(level.getServer());
        RandomSource r = RandomSource.create(worldPosition.asLong() * 17 + today);
        for (int i = 0; i < 4 && !all.isEmpty(); i++) {
            Prices.Price p = all.remove(r.nextInt(all.size()));
            int lot = (int) Math.clamp(Math.round(8 / p.each()), 1, Money.stack(p.id(), 1).getMaxStackSize());
            l.add(new Ware(p.id(), lot, Money.cost(lot * p.each())));
        }
        if (shopDay != today || stockLeft.length != l.size()) {
            shopDay = today;
            stockLeft = new int[l.size()];
            java.util.Arrays.fill(stockLeft, 4);
            setChanged();
        }
        return l;
    }

    /** @param seen what the window said, because the shop changes every morning */
    private void buy(ServerPlayer p, int i, String seen) {
        List<Ware> l = shop();
        if (!natural || i < 0 || i >= l.size() || stockLeft[i] <= 0) return;
        Ware w = l.get(i);
        if (!seen.equals(w.id + " " + w.price)) { tell(p, "The shop has changed just now, look again"); return; }
        if (!Money.take(p, Money.unit(), w.price)) { tell(p, "That costs " + w.price + " " + Money.name(Money.unit())); return; }
        stockLeft[i]--;
        p.getInventory().placeItemBackInInventory(Money.stack(w.id, w.lot));
        cut(w.price * Money.worth(), p.getUUID());
        setChanged();
    }

    // ---- the window

    private static void tell(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }

    CompoundTag view(ServerPlayer p, String tab) {
        harbor().handOver(p);
        harbor().tidy(p.server);
        if (!known && !aboard()) meet();
        CompoundTag t = new CompoundTag();
        t.putString("Tab", tab);
        t.putBoolean("Mine", owns(p));
        t.putBoolean("Natural", natural);
        t.putString("Owner", ownerName);
        t.putString("Name", name);
        t.putString("Unit", Money.unit());
        t.putString("Credits", Config.CREDITS.get());
        t.putInt("Has", Money.has(p, Money.unit()));
        t.putInt("Contracts", harbor().of(p.getUUID()).size());
        t.putString("State", state());
        t.putBoolean("Aboard", aboard());
        long today = Orders.day(p.server);
        switch (tab) {
            case "SHIP" -> {
                t.putBoolean("Sends", sends);
                t.putBoolean("Open", open);
                t.putBoolean("Flip", flip);
                t.putInt("Purse", purse.count());
                t.putString("Can", sends ? canSend() : "");
                t.put("Tank", tank.getFluid().saveOptional(p.registryAccess()));
                t.putInt("Chest", chest.count());
                t.putLong("Coming", harbor().coming(here()));
                t.putInt("Soonest", harbor().soonest(p.server, here()));
                ListTag l = new ListTag();
                harbor().docks().forEach((q, i) -> {
                    if (!q.dimension().equals(level.dimension()) || q.pos().equals(worldPosition) || !maySend(i)) return;
                    CompoundTag c = new CompoundTag();
                    c.putString("Name", i.name());
                    c.putLong("At", q.pos().asLong());
                    c.putInt("Far", (int) Harbor.distance(q.pos(), worldPosition));
                    c.putInt("Fee", Harbor.fee(worldPosition, q.pos(), air()));
                    c.putInt("Seconds", Harbor.seconds(worldPosition, q.pos(), air()));
                    c.putBoolean("On", q.pos().equals(to));
                    l.add(c);
                });
                l.sort(java.util.Comparator.comparingInt(x -> ((CompoundTag) x).getInt("Far")));
                t.put("Docks", l);
            }
            case "WORK" -> {
                ListTag mine = new ListTag(), offers = new ListTag();
                for (Contract c : harbor().of(p.getUUID())) mine.add(show(c, today));
                if (!aboard()) for (Contract c : harbor().offers(server(), here())) offers.add(show(c, today));
                t.put("Mine_", mine);
                t.put("Offers", offers);
                t.putInt("Active", Config.ACTIVE.get());
                t.putInt("Nearest", Config.NEAREST.get());
            }
            case "PORT" -> {
                days();
                ListTag l = new ListTag();
                List<Ware> w = shop();
                for (int i = 0; i < w.size(); i++) {
                    CompoundTag c = new CompoundTag();
                    c.putString("Id", w.get(i).id);
                    c.putInt("Lot", w.get(i).lot);
                    c.putInt("Price", w.get(i).price);
                    c.putInt("Left", stockLeft[i]);
                    l.add(c);
                }
                t.put("Shop", l);
                t.putBoolean("Claimed", owner != null);
                t.putBoolean("Claims", Config.CLAIMS.get());
                t.putInt("Cost", Money.cost(Config.CLAIM.get()));
                t.putInt("Supplies", supplies);
                t.putInt("Most", most());
                t.putInt("PerDay", Config.SUPPLIES.get());
                t.putInt("Income", Config.INCOME.get());
                t.putInt("Cut", Config.CUT.get());
                t.putDouble("Earned", earned);
            }
            default -> {
                Orders.Book b = aboard() ? null : book();
                ListTag l = new ListTag();
                if (b != null) for (Orders.Order o : b.open) {
                    CompoundTag c = o.save();
                    c.putInt("Pays", o.big ? 1 : Math.max(1, (int) Math.round(o.worth(o.amount) * farPay() * (1 + Config.BONUS.get() / 100.0))));
                    c.putInt("Days", (int) (o.until - today));
                    l.add(c);
                }
                t.put("Orders", l);
                t.putBoolean("Sends", sends);
                t.putInt("Till", till.count());
                t.putLong("Filled", b == null ? 0 : b.filled);
                t.putBoolean("Hoppers", hoppers);
                t.putBoolean("Swap", b != null && b.swapped != today);
                t.putInt("Far", (int) Math.round((farPay() - 1) * 100));
                t.putInt("Bonus", Config.BONUS.get());
                t.putInt("Flow", flow);
                t.putBoolean("Selling", seller != null);
            }
        }
        return t;
    }

    private CompoundTag show(Contract c, long today) {
        CompoundTag t = Harbor.save(c);
        t.putInt("Days", (int) (c.until - today));
        t.putInt("Far", (int) Harbor.distance(c.from, c.to));
        t.putBoolean("Loaded", c.ship != null);
        t.putBoolean("Here", c.from.equals(worldPosition) && c.dim.equals(level.dimension()));
        return t;
    }

    private String state() {
        if (aboard()) return "A dock has to stand on land, not on a ship";
        if (lane == null && phase == Phase.NONE && blocked.isEmpty() && Config.VISITS.get()) { look(); setChanged(); }
        String who = trip == Trip.BUYER ? "The buyer's ship" : trip == Trip.CARRIER ? "The freighter" : "A ship with goods for you", way = air() ? " is coming down" : " is coming in";
        if (lane == null && !Config.VISITS.get()) return "Ships are switched off, goods go in at once";
        String no = lane != null ? "" : Config.BLOCKED.get() ? "No ship can come: " + blocked + ". It works without one" : "No ship can come: " + blocked;
        return !no.isEmpty() ? no : switch (phase) {
            case COMING -> who + way;
            case MOORED -> who + (trip == Trip.ARRIVAL ? " is unloading" + (chest.all().size() >= CHEST || tank.getSpace() == 0 ? ", but there is no room" : "") : " is loading");
            case LEAVING -> who + " is leaving";
            default -> sends ? canSend().isEmpty() ? "A ship comes as soon as there are goods" : canSend() : "A ship comes as soon as there is something to fetch";
        };
    }

    void act(ServerPlayer p, String verb, int n, String s) {
        if (aboard()) return;
        // what everybody may do
        switch (verb) {
            case "accept" -> { if (!harbor().accept(server(), here(), n, p.getUUID())) tell(p, "You can have " + Config.ACTIVE.get() + " contracts at a time"); return; }
            case "load" -> { loadCrates(p, n); return; }
            case "giveup" -> { if (harbor().contract(n) instanceof Contract c && p.getUUID().equals(c.who)) harbor().end(c); return; }
            case "sell" -> { if (natural || owns(p)) startSelling(p); return; }
            case "buy" -> { buy(p, n, s); return; }
            case "claim" -> { claim(p); return; }
            case "till" -> { if (natural && owner == null || owns(p)) till.empty(p); return; }
            default -> {}
        }
        if (!owns(p) || natural && owner == null && !p.hasPermissions(2)) return;
        switch (verb) {
            case "hoppers" -> hoppers = !hoppers;
            case "swap" -> { if (book() instanceof Orders.Book b && n >= 0 && n < b.open.size() && b.open.get(n).id.equals(s)) Orders.of(p.server).swap(p.server, b, n); }
            case "name" -> { name = s.strip().isEmpty() ? name : s.strip().substring(0, Math.min(28, s.strip().length())); meet(); }
            case "open" -> { open = !open; meet(); }
            case "flip" -> { if (phase == Phase.NONE) { flip = !flip; look(); } }
            case "look" -> { if (phase == Phase.NONE) look(); }
            case "sends" -> { if (idle()) sends = !sends; else tell(p, "Wait until the ship has left"); }
            case "to" -> { if (idle()) try { to = BlockPos.of(Long.parseLong(s)); } catch (NumberFormatException ignored) {} else tell(p, "Wait until the ship has left"); }
            case "sail" -> { if (phase == Phase.MOORED && trip != Trip.ARRIVAL) busy = now() - 1_000_000; }
            case "payin" -> payIn(p, n);
            case "payout" -> { if (idle()) purse.empty(p); }
            case "take" -> chest.empty(p);
            case "drainaway" -> tank.setFluid(FluidStack.EMPTY);
            case "supply" -> { if (natural) supply(p); }
            case "collect" -> { if (natural && owner != null) collect(p); }
            case "release" -> { if (natural && owner != null) { till.empty(p); purse.empty(p); chest.empty(p); owner = null; ownerName = ""; sends = false; to = null; meet(); } }
            default -> {}
        }
        changed();
    }

    /** No cargo of ours on board. */
    private boolean idle() { return phase == Phase.NONE || trip == Trip.ARRIVAL || load.isEmpty() && hold.isEmpty(); }

    private void payIn(ServerPlayer p, int n) {
        String unit = Money.unit();
        if (unit.equals(Money.BANK)) return;
        ItemStack one = Money.stack(unit, 1);
        n = Math.min(n, Math.min(Money.has(p, unit), purse.room(one)));
        if (n > 0 && Money.take(p, unit, n)) purse.put(one, n);
    }

    void drop() {
        for (Till x : new Till[]{till, purse, chest}) for (ItemStack s : x.all()) Block.popResource(level, worldPosition, s.copy());
        // What a ship here still has on board goes on to where it belongs, or back to its owner.
        if (trip == Trip.CARRIER || bringing != null) for (ItemStack s : hold.all()) Block.popResource(level, worldPosition, s.copy());
    }

    /** Self-test and Ponder. */
    public void show(Phase p, long at, @Nullable Lane l) {
        phase = p;
        since = at;
        lane = l;
    }

    public Phase phase() { return phase; }
    @Nullable public Lane lane() { return lane; }
    public long since() { return since; }
    public boolean fetches() { return trip != Trip.ARRIVAL; }

    /** Where the ship is, null if there is none. @param time the game's, with the part of the tick */
    @Nullable
    public Lane.Pose ship(double time) {
        if (lane == null || phase == Phase.NONE) return null;
        double t = Math.clamp((time - since) / Math.max(1, Config.TRIP.get() * 20.0), 0, 1);
        return switch (phase) { case COMING -> lane.coming(worldPosition, t); case LEAVING -> lane.leaving(worldPosition, t); default -> lane.pose(worldPosition, 0, 1); };
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(name.isEmpty() ? getBlockState().getBlock().getName() : Component.literal(name)));
        t.add(Component.literal("    ").append(Component.translatable("portsfreight.dock.open", openCount).withStyle(ChatFormatting.GRAY)));
        if (flow > 0) t.add(Component.literal("    ").append(Component.translatable("portsfreight.dock.flow", flow).withStyle(ChatFormatting.GREEN)));
        return true;
    }

    // ---- saved

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (owner != null) t.putUUID("Owner", owner);
        t.putString("OwnerName", ownerName);
        t.putString("Name", name);
        t.putBoolean("Hoppers", hoppers);
        t.putBoolean("Open", open);
        t.putBoolean("Flip", flip);
        t.putBoolean("Natural", natural);
        t.putBoolean("Sends", sends);
        if (to != null) t.putLong("To", to.asLong());
        t.put("Till", till.save(r));
        t.put("Purse", purse.save(r));
        t.put("Chest", chest.save(r));
        t.put("Tank", tank.writeToNBT(r, new CompoundTag()));
        t.putInt("Phase", phase.ordinal());
        t.putInt("Trip", trip.ordinal());
        if (lane != null) t.put("Lane", lane.save());
        t.putLong("Since", since);
        t.putLong("Rest", rest);
        t.putLong("Busy", busy);
        t.putLong("Took", took);
        t.put("Load", Harbor.save(new Cargo(load, hold.all()), r));
        if (bringing != null) t.putBoolean("Bringing", true);
        t.putInt("Flow", flow);
        t.putInt("Count", openCount);
        t.putInt("Supplies", supplies);
        t.putLong("Day", day);
        t.putLong("ShopDay", shopDay);
        t.putDouble("Earned", earned);
        t.putIntArray("StockLeft", stockLeft);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
        ownerName = t.getString("OwnerName");
        name = t.getString("Name");
        hoppers = t.getBoolean("Hoppers");
        open = t.getBoolean("Open");
        flip = t.getBoolean("Flip");
        natural = t.getBoolean("Natural");
        sends = t.getBoolean("Sends");
        to = t.contains("To") ? BlockPos.of(t.getLong("To")) : null;
        phase = Phase.values()[Math.clamp(t.getInt("Phase"), 0, 3)];
        trip = Trip.values()[Math.clamp(t.getInt("Trip"), 0, 2)];
        lane = t.contains("Lane") ? Lane.load(t.getCompound("Lane")) : null;
        since = t.getLong("Since");
        flow = t.getInt("Flow");
        openCount = t.getInt("Count");
        if (!t.contains("Load")) return; // what only the server knows
        till.load(t, "Till", r);
        purse.load(t, "Purse", r);
        chest.load(t, "Chest", r);
        tank.readFromNBT(r, t.getCompound("Tank"));
        rest = t.getLong("Rest");
        busy = t.getLong("Busy");
        took = t.getLong("Took");
        Cargo c = Harbor.cargo(t.getCompound("Load"), r);
        load = c.fluid();
        hold.all().clear();
        hold.all().addAll(c.items());
        if (t.getBoolean("Bringing")) {
            bringing = new Harbor.Transit();
            bringing.cargo = c;
        }
        supplies = t.getInt("Supplies");
        day = t.contains("Day") ? t.getLong("Day") : Long.MIN_VALUE;
        shopDay = t.contains("ShopDay") ? t.getLong("ShopDay") : Long.MIN_VALUE;
        earned = t.getDouble("Earned");
        stockLeft = t.getIntArray("StockLeft");
    }

    /** The money is nobody's business. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = saveWithoutMetadata(r);
        for (String k : new String[]{"Till", "Purse", "Chest", "Tank", "Load", "StockLeft", "Earned", "Supplies"}) t.remove(k);
        return t;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
