package dev.trey.freight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What there is besides the docks that are loaded: all docks by name, cargo on its way, contracts and accounts. Nothing here ticks. */
public final class Harbor extends SavedData {
    /** @param open whether others may send goods here */
    record Info(String name, boolean air, boolean natural, boolean open, @Nullable UUID owner, String ownerName) {}

    /** What fits into a ship. */
    record Cargo(FluidStack fluid, List<ItemStack> items) {
        boolean isEmpty() { return fluid.isEmpty() && items.isEmpty(); }
    }

    static final class Transit {
        GlobalPos from, to;
        String fromName, toName;
        Cargo cargo;
        long arrives;
        @Nullable UUID owner;
    }

    static final class Contract {
        int id, crates, delivered, paid;
        BlockPos from, to;
        ResourceKey<net.minecraft.world.level.Level> dim;
        String fromName, toName, goods, pay;
        /** Units of pay for all of it, and what is still owed. */
        double pays, owed;
        long until;
        /** Who has it, and the ship or train that was loaded. */
        @Nullable UUID who, ship;
        /** Where that was seen last. */
        @Nullable BlockPos seen;
    }

    private static final class Board {
        long day = Long.MIN_VALUE;
        final List<Contract> offers = new ArrayList<>();
    }

    private final Map<GlobalPos, Info> docks = new LinkedHashMap<>();
    private final List<Transit> transits = new ArrayList<>();
    private final Map<GlobalPos, Board> boards = new HashMap<>();
    private final List<Contract> active = new ArrayList<>();
    private final Map<UUID, Long> accounts = new HashMap<>();
    private final Map<UUID, List<ItemStack>> kept = new HashMap<>();
    private int next = 1;

    static Harbor of(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Harbor::new, Harbor::load), "portsfreight_harbor"); }

    // ---- docks

    Map<GlobalPos, Info> docks() { return docks; }
    @Nullable Info info(GlobalPos p) { return docks.get(p); }

    void register(GlobalPos p, Info i) { if (!i.equals(docks.put(p, i))) setDirty(); }

    void remove(GlobalPos p) {
        if (docks.remove(p) == null) return;
        boards.remove(p);
        setDirty();
    }

    long claimed(UUID who) { return docks.values().stream().filter(i -> i.natural && who.equals(i.owner)).count(); }

    // ---- money

    long balance(UUID who) { return accounts.getOrDefault(who, (long) Config.START.get()); }

    void bank(UUID who, long n) {
        accounts.put(who, Math.max(0, balance(who) + n));
        setDirty();
    }

    void keep(UUID who, ItemStack s) {
        kept.computeIfAbsent(who, w -> new ArrayList<>()).add(s);
        setDirty();
    }

    /** What came in while they were away. */
    void handOver(ServerPlayer p) {
        List<ItemStack> l = kept.remove(p.getUUID());
        if (l == null) return;
        l.forEach(s -> p.getInventory().placeItemBackInInventory(s));
        setDirty();
    }

    // ---- cargo on its way

    static double distance(BlockPos a, BlockPos b) { return Math.sqrt(a.distSqr(b)); }
    static int fee(BlockPos a, BlockPos b, boolean air) { return Money.cost((Config.FEE.get() + distance(a, b) / 1000 * Config.FEE_FAR.get()) * (air ? Config.AIR.get() : 1)); }
    /** Seconds under way. */
    static int seconds(BlockPos a, BlockPos b, boolean air) { return (int) Math.max(10, distance(a, b) / Config.SPEED.get() / (air ? 2 : 1)); }

    void send(MinecraftServer s, Transit t) {
        transits.add(t);
        setDirty();
    }

    /** Self-test only: everything arrives now. */
    void hurry() { transits.forEach(t -> t.arrives = 0); }

    long coming(GlobalPos to) { return transits.stream().filter(t -> t.to.equals(to)).count(); }

    /** Seconds until the next one is here, -1 if there is none. */
    int soonest(MinecraftServer s, GlobalPos to) { return (int) transits.stream().filter(t -> t.to.equals(to)).mapToLong(t -> Math.max(0, t.arrives - now(s)) / 20).min().orElse(-1); }

    static long now(MinecraftServer s) { return s.overworld().getGameTime(); }

    /** Cargo for a dock that is gone, which this one may take. */
    boolean stranded(MinecraftServer s, GlobalPos here) { return transits.stream().anyMatch(t -> t.arrives <= now(s) && !docks.containsKey(t.to) && fallback(t, here)); }

    private boolean fallback(Transit t, GlobalPos here) { return t.from.equals(here) || !docks.containsKey(t.from) && docks.get(here) instanceof Info d && t.owner != null && t.owner.equals(d.owner); }

    /** Cargo that is here now. What was meant for a dock that is gone goes back, and if that is gone too, to any dock of its owner. */
    @Nullable
    Transit land(MinecraftServer s, GlobalPos here) {
        if (transits.isEmpty()) return null;
        long now = now(s);
        for (int i = 0; i < transits.size(); i++) {
            Transit t = transits.get(i);
            if (t.arrives > now) continue;
            if (!t.to.equals(here) && (docks.containsKey(t.to) || !fallback(t, here))) continue;
            transits.remove(i);
            setDirty();
            return t;
        }
        return null;
    }

    // ---- contracts

    private static final String[] GOODS = {"machine parts", "coffee", "canned fish", "medicine", "spare propellers", "fine porcelain", "circus gear", "mail", "tea", "rum", "bolts of cloth", "clockwork toys", "seed potatoes", "printing paper", "lamp oil", "museum pieces", "ice", "fireworks", "typewriters", "cheese"};

    List<Contract> offers(ServerLevel l, GlobalPos here) {
        Board b = boards.computeIfAbsent(here, p -> new Board());
        long today = Orders.day(l.getServer());
        if (b.day != today) {
            b.day = today;
            b.offers.clear();
            fill(l, here, b, today);
            setDirty();
        }
        return b.offers;
    }

    /** Tests and docks that have learned of a new place. */
    void forget(GlobalPos here) { boards.remove(here); }

    private void fill(ServerLevel l, GlobalPos here, Board b, long today) {
        Info me = docks.get(here);
        if (me == null) return;
        RandomSource r = RandomSource.create(here.pos().asLong() * 31 + today);
        List<Map.Entry<GlobalPos, Info>> to = new ArrayList<>(docks.entrySet().stream().filter(e -> e.getKey().dimension().equals(here.dimension()) && (e.getValue().natural || e.getValue().open || me.owner != null && me.owner.equals(e.getValue().owner))
                && distance(e.getKey().pos(), here.pos()) >= Math.max(1, Config.NEAREST.get())).toList());
        for (int i = 0; i < Config.OFFERS.get() && !to.isEmpty(); i++) {
            Map.Entry<GlobalPos, Info> e = to.get(r.nextInt(to.size()));
            if (to.size() > 1) to.remove(e);
            Contract c = new Contract();
            c.id = next++;
            c.crates = 16 << r.nextInt(3);
            c.from = here.pos();
            c.to = e.getKey().pos();
            c.dim = here.dimension();
            c.fromName = me.name;
            c.toName = e.getValue().name;
            c.goods = GOODS[r.nextInt(GOODS.length)];
            double points = points(distance(c.from, c.to), c.crates) * (0.9 + r.nextDouble() * 0.3);
            Money.Pay pay = Money.pick(r, points, id -> b.offers.stream().anyMatch(o -> o.pay.equals(id)));
            c.pay = pay.what();
            c.pays = Math.max(1, Math.round(points / pay.each()));
            c.until = today + Config.LIMIT.get();
            b.offers.add(c);
        }
    }

    /** 64 crates over 1,000 blocks make about as much as a middling order. */
    static double points(double distance, int crates) { return Math.max(2, (8 + 32 * distance / 1000) * Math.sqrt(crates / 64.0) * Config.PAY.get() / 100); }

    List<Contract> of(UUID who) { return active.stream().filter(c -> who.equals(c.who)).toList(); }
    @Nullable Contract contract(int id) { return active.stream().filter(c -> c.id == id).findFirst().orElse(null); }
    boolean anyTo(GlobalPos p) { for (Contract c : active) if (c.ship != null && c.to.equals(p.pos()) && c.dim.equals(p.dimension())) return true; return false; }
    List<Contract> to(GlobalPos p) { return active.stream().filter(c -> c.ship != null && c.to.equals(p.pos()) && c.dim.equals(p.dimension())).toList(); }

    boolean accept(ServerLevel l, GlobalPos here, int id, UUID who) {
        List<Contract> o = offers(l, here);
        Contract c = o.stream().filter(x -> x.id == id).findFirst().orElse(null);
        if (c == null || of(who).size() >= Config.ACTIVE.get()) return false;
        o.remove(c);
        c.who = who;
        c.until = Orders.day(l.getServer()) + Config.LIMIT.get();
        active.add(c);
        setDirty();
        return true;
    }

    void end(Contract c) { if (active.remove(c)) setDirty(); }

    /** How far from where the ship was seen last its crates may turn up on another one. */
    static final int REBUILT = 64;

    /**
     * Once a second: keeps up with the ships that carry crates. Whoever takes a train or ship apart and puts it together
     * again has a new one as far as the game knows, so crates go on counting on whatever carries them close to where they
     * were seen last. Carrying them far away by hand still does not help.
     */
    void follow(MinecraftServer s, boolean look) {
        for (Contract c : active) {
            if (c.ship == null) continue;
            ServerLevel l = s.getLevel(c.dim);
            if (l == null) continue;
            BlockPos last = c.seen == null ? c.from : c.seen, now = Fleet.where(l, c.ship, last);
            if (now != null && !now.equals(c.seen)) {
                c.seen = now;
                setDirty();
                if (!now.closerThan(last, 2)) continue; // under way
            }
            if (!look || !l.isLoaded(last = now == null ? last : now)) continue;
            Fleet.Ship to = null;
            boolean still = false;
            for (Fleet.Ship x : Fleet.near(l, last, REBUILT)) if (carries(x, c.id)) {
                if (x.id().equals(c.ship)) { still = true; break; }
                if (to == null) to = x;
            }
            if (still || to == null) continue;
            c.ship = to.id();
            setDirty();
            if (c.who != null && s.getPlayerList().getPlayer(c.who) instanceof ServerPlayer p) p.displayClientMessage(net.minecraft.network.chat.Component.literal("The crates for " + c.toName + " now travel on " + to.name()), true);
        }
    }

    private static boolean carries(Fleet.Ship s, int id) {
        for (var h : s.items()) for (int i = 0; i < h.getSlots(); i++) if (Freight.contractOf(h.getStackInSlot(i)) == id) return true;
        return false;
    }

    /** Late ones are over. Looked at when somebody opens a window. */
    void tidy(MinecraftServer s) {
        long today = Orders.day(s);
        if (active.removeIf(c -> c.until < today)) setDirty();
    }

    // ---- saved

    private static Tag pos(GlobalPos p) { return GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, p).getOrThrow(); }
    private static GlobalPos pos(Tag t) { return GlobalPos.CODEC.parse(NbtOps.INSTANCE, t).getOrThrow(); }

    static CompoundTag save(Cargo c, HolderLookup.Provider r) {
        CompoundTag t = new CompoundTag();
        t.put("Fluid", c.fluid.saveOptional(r));
        ListTag l = new ListTag();
        for (ItemStack s : c.items) if (!s.isEmpty()) l.add(s.save(r));
        t.put("Items", l);
        return t;
    }

    static Cargo cargo(CompoundTag t, HolderLookup.Provider r) {
        List<ItemStack> l = new ArrayList<>();
        for (Tag x : t.getList("Items", Tag.TAG_COMPOUND)) ItemStack.parse(r, x).ifPresent(l::add);
        return new Cargo(FluidStack.parseOptional(r, t.getCompound("Fluid")), l);
    }

    static CompoundTag save(Contract c) {
        CompoundTag t = new CompoundTag();
        t.putInt("Id", c.id);
        t.putInt("Crates", c.crates);
        t.putInt("Delivered", c.delivered);
        t.putInt("Paid", c.paid);
        t.putLong("From", c.from.asLong());
        t.putLong("To", c.to.asLong());
        t.putString("Dim", c.dim.location().toString());
        t.putString("FromName", c.fromName);
        t.putString("ToName", c.toName);
        t.putString("Goods", c.goods);
        t.putString("Pay", c.pay);
        t.putDouble("Pays", c.pays);
        t.putDouble("Owed", c.owed);
        t.putLong("Until", c.until);
        if (c.who != null) t.putUUID("Who", c.who);
        if (c.ship != null) t.putUUID("Ship", c.ship);
        if (c.seen != null) t.putLong("Seen", c.seen.asLong());
        return t;
    }

    private static Contract contract(CompoundTag t) {
        Contract c = new Contract();
        c.id = t.getInt("Id");
        c.crates = t.getInt("Crates");
        c.delivered = t.getInt("Delivered");
        c.paid = t.getInt("Paid");
        c.from = BlockPos.of(t.getLong("From"));
        c.to = BlockPos.of(t.getLong("To"));
        c.dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("Dim")));
        c.fromName = t.getString("FromName");
        c.toName = t.getString("ToName");
        c.goods = t.getString("Goods");
        c.pay = t.getString("Pay");
        c.pays = t.getDouble("Pays");
        c.owed = t.getDouble("Owed");
        c.until = t.getLong("Until");
        c.who = t.hasUUID("Who") ? t.getUUID("Who") : null;
        c.ship = t.hasUUID("Ship") ? t.getUUID("Ship") : null;
        c.seen = t.contains("Seen") ? BlockPos.of(t.getLong("Seen")) : null;
        return c;
    }

    static Harbor load(CompoundTag t, HolderLookup.Provider r) {
        Harbor h = new Harbor();
        h.next = Math.max(1, t.getInt("Next"));
        for (Tag x : t.getList("Docks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            h.docks.put(pos(c.get("At")), new Info(c.getString("Name"), c.getBoolean("Air"), c.getBoolean("Natural"), c.getBoolean("Open"), c.hasUUID("Owner") ? c.getUUID("Owner") : null, c.getString("OwnerName")));
        }
        for (Tag x : t.getList("Transits", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Transit y = new Transit();
            y.from = pos(c.get("From"));
            y.to = pos(c.get("To"));
            y.fromName = c.getString("FromName");
            y.toName = c.getString("ToName");
            y.cargo = cargo(c.getCompound("Cargo"), r);
            y.arrives = c.getLong("Arrives");
            y.owner = c.hasUUID("Owner") ? c.getUUID("Owner") : null;
            h.transits.add(y);
        }
        for (Tag x : t.getList("Boards", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            Board b = new Board();
            b.day = c.getLong("Day");
            for (Tag o : c.getList("Offers", Tag.TAG_COMPOUND)) b.offers.add(contract((CompoundTag) o));
            b.offers.removeIf(o -> !Money.exists(o.pay));
            h.boards.put(pos(c.get("At")), b);
        }
        for (Tag x : t.getList("Active", Tag.TAG_COMPOUND)) h.active.add(contract((CompoundTag) x));
        h.active.removeIf(o -> !Money.exists(o.pay));
        for (Tag x : t.getList("Accounts", Tag.TAG_COMPOUND)) h.accounts.put(((CompoundTag) x).getUUID("Who"), ((CompoundTag) x).getLong("Has"));
        for (Tag x : t.getList("Kept", Tag.TAG_COMPOUND)) h.kept.put(((CompoundTag) x).getUUID("Who"), new ArrayList<>(cargo((CompoundTag) x, r).items));
        return h;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        t.putInt("Next", next);
        ListTag l = new ListTag();
        docks.forEach((p, i) -> {
            CompoundTag c = new CompoundTag();
            c.put("At", pos(p));
            c.putString("Name", i.name);
            c.putBoolean("Air", i.air);
            c.putBoolean("Natural", i.natural);
            c.putBoolean("Open", i.open);
            if (i.owner != null) c.putUUID("Owner", i.owner);
            c.putString("OwnerName", i.ownerName);
            l.add(c);
        });
        t.put("Docks", l);
        ListTag way = new ListTag();
        for (Transit y : transits) {
            CompoundTag c = new CompoundTag();
            c.put("From", pos(y.from));
            c.put("To", pos(y.to));
            c.putString("FromName", y.fromName);
            c.putString("ToName", y.toName);
            c.put("Cargo", save(y.cargo, r));
            c.putLong("Arrives", y.arrives);
            if (y.owner != null) c.putUUID("Owner", y.owner);
            way.add(c);
        }
        t.put("Transits", way);
        ListTag all = new ListTag();
        boards.forEach((p, b) -> {
            CompoundTag c = new CompoundTag();
            c.put("At", pos(p));
            c.putLong("Day", b.day);
            ListTag o = new ListTag();
            for (Contract x : b.offers) o.add(save(x));
            c.put("Offers", o);
            all.add(c);
        });
        t.put("Boards", all);
        ListTag a = new ListTag();
        for (Contract c : active) a.add(save(c));
        t.put("Active", a);
        ListTag m = new ListTag();
        accounts.forEach((who, n) -> {
            CompoundTag c = new CompoundTag();
            c.putUUID("Who", who);
            c.putLong("Has", n);
            m.add(c);
        });
        t.put("Accounts", m);
        ListTag k = new ListTag();
        kept.forEach((who, s) -> {
            CompoundTag c = save(new Cargo(FluidStack.EMPTY, s), r);
            c.putUUID("Who", who);
            k.add(c);
        });
        t.put("Kept", k);
        return t;
    }
}
