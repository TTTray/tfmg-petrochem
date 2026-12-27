package dev.trey.freight;

import com.mojang.authlib.GameProfile;
import dev.trey.freight.DockBlockEntity.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Opt-in headless check (-Dportsfreight.selftest=true). Never runs in normal play. */
final class SelfTest {
    static final boolean ENABLED = Boolean.getBoolean("portsfreight.selftest");
    private static int failed;

    static void tick(ServerTickEvent.Post e) {}

    static void started(ServerStartedEvent e) {
        MinecraftServer s = e.getServer();
        try { run(s.overworld()); } catch (Throwable t) { Freight.LOG.error("[freight selftest] FAIL: stopped", t); failed++; }
        Freight.LOG.info("[freight selftest] {}", failed == 0 ? "ALL PASSED" : failed + " FAILED");
        Freight.LOG.info("[freight selftest] DONE");
        s.halt(false);
    }

    private static void check(String what, boolean ok) {
        if (!ok) failed++;
        Freight.LOG.info("[freight selftest] {}: {}", ok ? "pass" : "FAIL", what);
    }

    private static String ware(DockBlockEntity d, int i) { return d.shop().get(i).id() + " " + d.shop().get(i).price(); }
    private static int has(FakePlayer p, Item i) { return p.getInventory().items.stream().filter(s -> s.is(i)).mapToInt(ItemStack::getCount).sum(); }
    private static FakePlayer player(ServerLevel l, int n, String name) { return new FakePlayer(l, new GameProfile(new UUID(n, n), name)); }

    /** On to the next thing that happens there. */
    private static void on(DockBlockEntity d) {
        d.since -= 100_000;
        d.busy -= 100_000;
        d.rest = 0;
        d.tick();
        d.second(d.getLevel().getGameTime());
    }

    private static DockBlockEntity dock(ServerLevel l, BlockPos p, Block b, FakePlayer who) {
        l.setBlock(p, b.defaultBlockState(), 3);
        DockBlockEntity d = (DockBlockEntity) l.getBlockEntity(p);
        if (who != null) d.placedBy(who);
        d.second(1);
        return d;
    }

    private static void fill(ServerLevel l, BlockPos a, BlockPos b, Block x) { for (BlockPos p : BlockPos.betweenClosed(a, b)) { l.getChunk(p); l.setBlock(p, x.defaultBlockState(), 2); } }

    private static DockBlockEntity again(ServerLevel l, DockBlockEntity d) {
        var t = d.saveWithoutMetadata(l.registryAccess());
        BlockPos p = d.getBlockPos();
        BlockState s = l.getBlockState(p);
        l.removeBlockEntity(p);
        DockBlockEntity x = new DockBlockEntity(p, s);
        x.loadWithComponents(t, l.registryAccess());
        l.setBlockEntity(x);
        return x;
    }

    private static Orders.Order order(String id, boolean fluid, int n, double each, String pay) { return new Orders.Order(id, fluid, n, 0, each, Long.MAX_VALUE, pay); }

    private static void run(ServerLevel l) {
        MinecraftServer s = l.getServer();
        FakePlayer me = player(l, 11, "Owner"), you = player(l, 12, "Other"), third = player(l, 13, "Third");
        Config.MODE.set(Money.Mode.GOODS);
        Config.testHuge = 0;
        Harbor h = Harbor.of(s);
        for (var p : new ArrayList<>(h.docks().keySet())) h.remove(p);
        var made = s.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING).stream().map(r -> r.value().getResultItem(s.registryAccess()).getItem()).toList();
        check("both docks can be crafted", made.contains(Freight.BOAT_ITEM.get()) && made.contains(Freight.AIR_ITEM.get()));
        var sets = s.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        check("ports are known to the world: " + sets.keySet().stream().filter(k -> k.getNamespace().equals(Freight.MODID)).toList(), sets.containsKey(Freight.id("ports")) && sets.containsKey(Freight.id("airports")) && s.registryAccess().registryOrThrow(Registries.STRUCTURE).containsKey(Freight.id("port")));

        // ---- the way
        BlockPos o = new BlockPos(2000, 80, 2000);
        fill(l, o.offset(-45, -3, -20), o.offset(45, 20, 6), Blocks.AIR);
        fill(l, o.offset(-45, -4, -20), o.offset(45, -4, 6), Blocks.STONE);
        fill(l, o.offset(-45, -3, 0), o.offset(45, -1, 6), Blocks.STONE);
        String[] why = {""};
        Lane none = Lane.find(l, o, Direction.NORTH, false, false, x -> why[0] = x);
        check("lane: none without water: " + why[0], none == null && why[0].contains("water"));
        fill(l, o.offset(-45, -3, -20), o.offset(45, -1, -1), Blocks.WATER);
        Lane big = Lane.find(l, o, Direction.NORTH, false, false, x -> {}), turned = Lane.find(l, o, Direction.NORTH, false, true, x -> {});
        check("lane: a big ship, in on one side and out on the other, and the other way round: " + big, big != null && big.big() && big.in() == Lane.FAR && big.out() == Lane.FAR && big.off() == 4 && Math.abs(big.y() - 79.89) < 0.01 && turned.along() == big.along().getOpposite());
        fill(l, o.offset(14, -1, -20), o.offset(14, 3, -1), Blocks.STONE);
        Lane back = Lane.find(l, o, Direction.NORTH, false, false, x -> {});
        check("lane: with a wall on one side it backs out again: " + back, back != null && back.big() && back.out() == 0 && back.in() == Lane.FAR && back.along() == Direction.EAST);
        fill(l, o.offset(-45, -1, -20), o.offset(45, -1, -6), Blocks.STONE);
        fill(l, o.offset(14, -1, -5), o.offset(14, 3, -1), Blocks.WATER);
        fill(l, o.offset(14, 0, -20), o.offset(14, 3, -1), Blocks.AIR);
        Lane small = Lane.find(l, o, Direction.NORTH, false, false, x -> {});
        check("lane: a small ship for a narrow river: " + small, small != null && !small.big());
        l.setBlock(o.offset(3, 2, -2), Blocks.STONE.defaultBlockState(), 2);
        Lane blocked = Lane.find(l, o, Direction.NORTH, false, false, x -> why[0] = x);
        check("lane: says what is in the way: " + why[0], blocked == null && why[0].contains("2003 82 1998"));
        l.setBlock(o.offset(3, 2, -2), Blocks.AIR.defaultBlockState(), 2);
        fill(l, o.offset(-45, -1, -20), o.offset(45, -1, -1), Blocks.WATER);
        Lane sky = Lane.find(l, o, Direction.NORTH, true, false, x -> {});
        fill(l, o.offset(-6, 15, -12), o.offset(6, 15, -1), Blocks.STONE);
        Lane roof = Lane.find(l, o, Direction.NORTH, true, false, x -> why[0] = x);
        check("lane: airships need open sky: " + why[0], sky != null && sky.air() && sky.big() && roof == null && why[0].contains("sky"));
        fill(l, o.offset(-6, 15, -12), o.offset(6, 15, -1), Blocks.AIR);
        Lane.Pose far = big.coming(o, 0), near = big.coming(o, 1), away = big.leaving(o, 1), sink = sky.coming(o, 0), down = sky.coming(o, 1);
        check("lane: comes in out of nothing, stops in front of the dock and goes on: " + far.at() + " " + near.at() + " " + away.at(), far.alpha() == 0 && near.alpha() == 1 && Math.abs(near.at().x - 2000.5) < 0.01 && Math.abs(near.at().z - 1996.5) < 0.01 && far.at().distanceTo(near.at()) == 40 && away.alpha() == 0 && away.at().distanceTo(far.at()) == 80 && sink.at().y > down.at().y + 20);

        // ---- orders
        DockBlockEntity d = dock(l, o, Freight.BOAT.get(), me);
        Orders all = Orders.of(s);
        for (FakePlayer p : new FakePlayer[]{me, you, third}) all.forget(p.getUUID());
        Orders.Book b = d.book();
        StringBuilder seen = new StringBuilder();
        for (Orders.Order x : b.open) seen.append(x.amount).append(' ').append(x.id).append(" = ").append(Math.round(x.worth(x.amount) * 10) / 10.0).append(' ').append(x.pay).append(", ");
        String was = b.open.getFirst().id;
        boolean four = b.open.size() == 4 && b.open.stream().map(x -> x.id).distinct().count() == 4 && b.open.stream().map(x -> x.pay).distinct().count() == 4;
        check("orders: four, each for something else and paid with something else, one a day can be swapped: " + seen, four && all.swap(s, b, 0) && b.open.stream().noneMatch(x -> x.id.equals(was)) && !all.swap(s, b, 0));
        b.open.clear();
        b.open.add(order("minecraft:water", true, 10_000, 2, "minecraft:ancient_debris"));
        b.open.add(order("minecraft:wheat", false, 64, 0.01, "minecraft:budding_amethyst"));
        var pipe = l.getCapability(Capabilities.FluidHandler.BLOCK, o, Direction.SOUTH);
        var belt = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
        FluidStack water = new FluidStack(Fluids.WATER, 4000);
        d.rest = 0;
        d.tick();
        boolean waits = pipe.fill(water, FluidAction.EXECUTE) == 0 && belt.insertItem(0, new ItemStack(Items.WHEAT, 8), false).getCount() == 8 && d.phase == Phase.NONE;
        d.second(l.getGameTime());
        boolean comes = d.phase == Phase.COMING && d.lane != null && pipe.fill(water, FluidAction.EXECUTE) == 0;
        d = again(l, d);
        pipe = l.getCapability(Capabilities.FluidHandler.BLOCK, o, Direction.SOUTH);
        belt = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
        boolean kept = d.phase == Phase.COMING && d.lane.equals(big);
        d.since -= 1000;
        d.tick();
        check("ships: goods wait in the pipe, a ship is called, it is saved half way and moors: " + d.phase, waits && comes && kept && d.phase == Phase.MOORED);
        int took = 0;
        boolean lava = pipe.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.SIMULATE) == 0;
        for (int i = 0; i < 60 && b.open.size() == 2; i++) { d.tick(); took += pipe.fill(water, FluidAction.EXECUTE); }
        double pay = 10 * 2 * d.farPay() * (1 + Config.BONUS.get() / 100.0);
        boolean paid = took == 10_000 && Math.abs(d.till.count() - pay) <= 1.001 && b.open.size() == 1;
        int debris = d.till.count();
        ItemStack left = belt.insertItem(0, new ItemStack(Items.WHEAT, 40), false), more = belt.insertItem(0, new ItemStack(Items.WHEAT, 40), false);
        check("orders: takes only what was ordered, pays as it comes in and more at the end, by pipe and belt: " + took + " " + d.till.all(), lava && paid && left.isEmpty() && more.getCount() == 16 && b.open.isEmpty() && b.filled == 2 && d.till.count(new ItemStack(Items.BUDDING_AMETHYST)) == 1 && d.till.count(new ItemStack(Items.ANCIENT_DEBRIS)) == debris);
        d.tick();
        boolean stays = d.phase == Phase.MOORED;
        d.busy -= 100_000;
        d.tick();
        boolean goes = d.phase == Phase.LEAVING;
        d.since -= 100_000;
        d.tick();
        check("ships: it waits a while, sets off and is gone, and a new one takes its time", stays && goes && d.phase == Phase.NONE && d.rest > l.getGameTime());
        boolean shut = belt.extractItem(1, 64, true).isEmpty();
        d.act(you, "hoppers", 0, "");
        d.act(you, "till", 0, "");
        boolean mine = !d.hoppers && d.till.count() == debris + 1;
        d.act(me, "hoppers", 0, "");
        check("till: hoppers only if the owner lets them, nobody else gets at it", shut && mine && !belt.extractItem(1, 64, true).isEmpty() && l.getBlockState(o).getDestroyProgress(you, l, o) == 0 && l.getBlockState(o).getDestroyProgress(me, l, o) > 0);
        d.act(me, "till", 0, "");
        check("till: goes into the owner's pockets", d.till.isEmpty() && has(me, Items.ANCIENT_DEBRIS) == debris);
        Config.VISITS.set(false);
        b.open.add(order("minecraft:water", true, 1000, 1, "minecraft:diamond_ore"));
        pipe.fill(water, FluidAction.SIMULATE);
        d.rest = 0;
        d.second(l.getGameTime());
        d.tick();
        boolean noShip = d.lane == null && d.phase == Phase.MOORED && pipe.fill(water, FluidAction.EXECUTE) == 1000;
        d.called = -1000;
        on(d); on(d);
        Config.VISITS.set(true);
        check("ships: switched off, everything goes on without them", noShip && d.phase == Phase.NONE);
        d.till.empty(me);
        // a huge one
        Config.testHuge = 100;
        var kinds = new HashSet<String>();
        boolean lots = true;
        for (int i = 0; i < 40; i++) {
            all.forget(me.getUUID());
            b = d.book();
            var bigs = b.open.stream().filter(x -> x.big).toList();
            lots &= bigs.size() == 1 && bigs.getFirst().fluid && bigs.getFirst().amount >= (bigs.getFirst().pay.endsWith("sponge") ? 400_000 : 2_000_000);
            if (!bigs.isEmpty()) kinds.add(bigs.getFirst().pay);
        }
        // Only what Create adds can be ordered here, so honey and chocolate are the fluids.
        check("orders: huge ones ask for a lot, one at a time: " + kinds, lots && kinds.size() == 2);
        Config.testHuge = 0;

        // ---- dock to dock
        BlockPos q = o.offset(1500, 0, 0);
        fill(l, q.offset(-40, -1, -12), q.offset(40, -1, -1), Blocks.WATER);
        fill(l, q.offset(-40, 0, -12), q.offset(40, 14, 2), Blocks.AIR);
        DockBlockEntity to = dock(l, q, Freight.BOAT.get(), you);
        DockBlockEntity air = dock(l, q.offset(0, 0, 40), Freight.AIR.get(), me), twin = dock(l, q.offset(3, 0, 40), Freight.AIR.get(), me);
        check("docks: no two have the same name: " + air.name + ", " + twin.name, !air.name.equals(twin.name));
        l.setBlock(twin.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        d.act(me, "sends", 0, "");
        d.act(me, "to", 0, Long.toString(q.asLong()));
        boolean closed = d.canSend().contains("does not take");
        to.act(me, "open", 0, "");
        boolean notHis = !to.open;
        to.act(you, "open", 0, "");
        int fee = d.fee();
        boolean poor = d.canSend().contains("pay");
        me.getInventory().add(new ItemStack(Items.EMERALD, 20));
        d.act(me, "payin", 16, "");
        check("shipping: only to docks that are open to you, and only once it is paid: fee " + fee + ", " + d.purse.count() + " paid in", closed && notHis && poor && fee == 7 && d.purse.count() == 16 && d.canSend().isEmpty() && has(me, Items.EMERALD) == 4);
        var docks = d.view(me, "SHIP").getList("Docks", 10);
        check("shipping: boats go to boat docks, and the window lists them: " + docks.size(), docks.size() == 1 && docks.getCompound(0).getInt("Far") == 1500 && air.canSend().contains("Choose"));
        pipe = l.getCapability(Capabilities.FluidHandler.BLOCK, o, Direction.SOUTH);
        belt = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
        pipe.fill(water, FluidAction.SIMULATE);
        d.rest = 0;
        d.second(l.getGameTime());
        d.since -= 1000;
        d.tick();
        int in = 0;
        for (int i = 0; i < 12; i++) { d.tick(); in += pipe.fill(water, FluidAction.EXECUTE); }
        boolean oneKind = pipe.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 0;
        ItemStack over = belt.insertItem(0, new ItemStack(Items.COAL, 64), false);
        d.act(me, "sends", 0, "");
        boolean locked = d.sends;
        d = again(l, d);
        d.act(me, "sail", 0, "");
        d.tick();
        check("shipping: loads one fluid and items, is saved with them, is paid when it sails: " + in + " mB, purse " + d.purse.count(), in == 12_000 + 4_000 && oneKind && over.isEmpty() && locked && d.phase == Phase.LEAVING && d.purse.count() == 9 && h.coming(to.here()) == 1);
        int secs = h.soonest(s, to.here());
        Harbor h2 = Harbor.load(h.save(new net.minecraft.nbt.CompoundTag(), l.registryAccess()), l.registryAccess());
        boolean same = h2.coming(to.here()) == 1 && h2.docks().equals(h.docks()) && h2.soonest(s, to.here()) == secs;
        to.second(l.getGameTime());
        boolean notYet = to.phase == Phase.NONE;
        h.hurry();
        to.second(l.getGameTime());
        boolean arrives = to.phase == Phase.COMING && !to.fetches() && h.coming(to.here()) == 0;
        to = again(l, to);
        to.since -= 1000;
        to.tick();
        for (int i = 0; i < 40; i++) to.tick();
        // four ticks a stack, and the clock stands still here
        boolean clock = l.getGameTime() % 4 == 0;
        check("shipping: is under way for " + secs + " s, saved, then a ship brings it: " + to.tank.getFluid() + " " + to.chest.all(), secs >= 92 && secs <= 94 && same && notYet && arrives && to.tank.getFluidAmount() == 16_000 && (!clock || to.chest.count() == 64));
        if (!clock) { to.chest.put(new ItemStack(Items.COAL), 64); }
        var out = l.getCapability(Capabilities.ItemHandler.BLOCK, q, Direction.UP);
        var tap = l.getCapability(Capabilities.FluidHandler.BLOCK, q, Direction.UP);
        check("shipping: pipes and hoppers get it out", tap.drain(1000, FluidAction.EXECUTE).getAmount() == 1000 && out.extractItem(1, 64, false).getCount() == 64);
        Harbor.Transit lost = new Harbor.Transit();
        lost.from = d.here(); lost.to = net.minecraft.core.GlobalPos.of(l.dimension(), new BlockPos(9, 9, 9)); lost.fromName = lost.toName = ""; lost.owner = me.getUUID();
        lost.cargo = new Harbor.Cargo(FluidStack.EMPTY, List.of(new ItemStack(Items.APPLE, 5)));
        h.send(s, lost);
        on(d); on(d);
        check("shipping: what cannot be delivered comes back: " + d.phase, d.phase != Phase.NONE && !d.fetches());
        for (int i = 0; i < 6 && d.phase != Phase.NONE; i++) { d.since -= 1000; d.tick(); if (d.phase == Phase.MOORED && d.busy != -7) { d.busy = -7; } if (l.getGameTime() % 4 != 0) break; }

        // ---- contracts with a ship of one's own
        Config.NEAREST.set(200);
        h.forget(d.here());
        d.phase = Phase.NONE;
        var offers = h.offers(l, d.here());
        check("contracts: to docks that are open or one's own, far enough away: " + offers.stream().map(c -> c.crates + " " + c.goods + " to " + c.toName + " for " + c.pays + " " + c.pay).toList(), offers.size() == 3 && offers.stream().allMatch(c -> !c.to.equals(o) && Harbor.distance(c.from, c.to) >= 200) && offers.stream().anyMatch(c -> c.to.equals(q)));
        Harbor.Contract c = offers.stream().filter(x -> x.to.equals(q)).findFirst().orElseThrow();
        c.pay = "minecraft:echo_shard";
        c.pays = 5;
        d.act(third, "accept", c.id, "");
        ItemStackHandler vault = new ItemStackHandler(20), full = new ItemStackHandler(1);
        full.setStackInSlot(0, new ItemStack(Items.DIRT));
        UUID ship = new UUID(5, 5), other = new UUID(6, 6);
        Fleet.test = List.of(new Fleet.Ship(other, "full", List.of(full), List.of()));
        d.act(third, "load", c.id, "");
        boolean noRoom = c.ship == null && h.of(third.getUUID()).size() == 1;
        Fleet.test = List.of(new Fleet.Ship(other, "full", List.of(full), List.of()), new Fleet.Ship(ship, "vault", List.of(vault), List.of()));
        d.act(you, "load", c.id, "");
        boolean notYours = c.ship == null;
        d.act(third, "load", c.id, "");
        int crates = 0;
        for (int i = 0; i < 20; i++) if (Freight.contractOf(vault.getStackInSlot(i)) == c.id) crates += vault.getStackInSlot(i).getCount();
        check("contracts: crates go into a vault with room, and only for whoever took it: " + crates, noRoom && notYours && crates == c.crates && ship.equals(c.ship) && h.anyTo(to.here()));
        Fleet.test = List.of(new Fleet.Ship(other, "another ship", List.of(vault), List.of()));
        to.unloadCrates();
        boolean cheat = c.delivered == 0;
        UUID rebuilt = new UUID(7, 7);
        Fleet.test = List.of(new Fleet.Ship(other, "full", List.of(full), List.of()));
        h.follow(s, true);
        boolean stayed = ship.equals(c.ship);
        Fleet.test = List.of(new Fleet.Ship(rebuilt, "rebuilt", List.of(vault), List.of()));
        h.follow(s, true);
        boolean moved = rebuilt.equals(c.ship);
        var onDisk = Harbor.save(c);
        check("contracts: go on with a ship that was taken apart and built again: " + stayed + " " + moved, stayed && moved && onDisk.contains("Seen") && onDisk.getUUID("Ship").equals(rebuilt));
        c.ship = ship;
        ItemStack aside = vault.extractItem(0, 16, false);
        Fleet.test = List.of(new Fleet.Ship(ship, "vault", List.of(vault), List.of()));
        to.unloadCrates();
        int part = c.delivered, half = c.paid;
        vault.setStackInSlot(3, aside);
        to.unloadCrates();
        int shards = 0;
        h.handOver(third);
        shards = has(third, Items.ECHO_SHARD);
        check("contracts: counts only what comes on the ship it was loaded on, pays for what is there and the rest later: " + part + " for " + half + ", " + c.delivered + " for " + c.paid, cheat && part == c.crates - 16 && c.delivered == c.crates && c.paid == 5 && shards == 5 && h.of(third.getUUID()).isEmpty());
        // selling off a ship
        d.sends = false;
        b = d.book();
        b.open.clear();
        b.open.add(order("minecraft:water", true, 9_000, 1, "minecraft:diamond_ore"));
        b.open.add(order("minecraft:wheat", false, 70, 0.1, "minecraft:emerald_ore"));
        FluidTank hold = new FluidTank(20_000);
        hold.fill(new FluidStack(Fluids.WATER, 20_000), FluidAction.EXECUTE);
        for (int i = 0; i < 20; i++) vault.setStackInSlot(i, ItemStack.EMPTY);
        vault.setStackInSlot(4, new ItemStack(Items.WHEAT, 64));
        vault.setStackInSlot(5, new ItemStack(Items.WHEAT, 64));
        Fleet.test = List.of(new Fleet.Ship(ship, "vault", List.of(vault), List.of(hold)));
        d.act(me, "sell", 0, "");
        boolean sells = d.seller != null;
        d.startSelling(you);
        sells &= me.getUUID().equals(d.seller); // somebody else presses it too
        for (int i = 0; i < 10; i++) if (d.seller != null) d.sell();
        h.handOver(me);
        check("own ships: a dock takes what is ordered out of vaults and tanks and no more: " + hold.getFluidAmount() + " mB and " + vault.getStackInSlot(5).getCount() + " wheat left", sells && d.seller == null && hold.getFluidAmount() == 11_000 && vault.getStackInSlot(4).isEmpty() && vault.getStackInSlot(5).getCount() == 58 && has(me, Items.DIAMOND_ORE) > 0 && has(me, Items.EMERALD_ORE) > 0 && b.open.isEmpty());
        Fleet.test = null;

        // ---- real vaults, and containers if their mods are here
        for (String id : new String[]{"create:item_vault", "createdeco:red_shipping_container", "dndecor:red_container"}) {
            Block v = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id));
            if (v == Blocks.AIR) { Freight.LOG.info("[freight selftest] {} is not here", id); continue; }
            BlockPos p = o.offset(0, 0, 4);
            l.setBlock(p, v.defaultBlockState(), 3);
            var items = l.getCapability(Capabilities.ItemHandler.BLOCK, p, null);
            boolean isVault = l.getBlockEntity(p) instanceof com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity x && x.isController();
            boolean fits = items != null && items.getSlots() == 20 && items.insertItem(0, Freight.crate(c, 16), false).isEmpty() && Freight.contractOf(items.getStackInSlot(0)) == c.id;
            check(id + " holds crates", isVault && fits);
            l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }

        // ---- money
        Config.MODE.set(Money.Mode.BANK);
        all.forget(me.getUUID());
        b = d.book();
        boolean allBank = b.open.size() == 4 && b.open.stream().allMatch(x -> x.pay.equals("bank") && x.worth(x.amount) > 10);
        b.open.clear();
        b.open.add(order("minecraft:bread", false, 10, 2, "bank"));
        long before = h.balance(me.getUUID());
        d.phase = Phase.MOORED;
        d.lane = null;
        d.show(Phase.MOORED, l.getGameTime(), null);
        d.trip = DockBlockEntity.Trip.BUYER;
        belt = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
        belt.insertItem(0, new ItemStack(Items.BREAD, 10), false);
        long after = h.balance(me.getUUID());
        check("bank: orders pay into the account: " + after, allBank && after - before == Math.round(20 * d.farPay() * 1.25) && d.till.isEmpty());
        check("bank: nobody spends what they do not have", !Money.take(me, "bank", (int) after + 1) && Money.take(me, "bank", (int) after) && h.balance(me.getUUID()) == 0);
        Config.MODE.set(Money.Mode.ITEM);
        all.forget(me.getUUID());
        check("coin: orders pay in the item of the config", d.book().open.stream().allMatch(x -> x.pay.equals("minecraft:gold_ingot")) && Money.unit().equals("minecraft:gold_ingot") && Money.cost(6.2) == 7);
        String e1 = Admin.change("set", "currency=minecraft:nothing_like_it"), e2 = Admin.change("set", "worth=2.5"), e3 = Admin.change("set", "orders=99"), e4 = Admin.change("put", "PRICES:minecraft:apple=0.5"), e5 = Admin.change("put", "REWARDS:minecraft:water=3"), e6 = Admin.change("set", "mode=GOODS");
        boolean changed = Money.worth() == 2.5 && Prices.prices().stream().anyMatch(x -> x.id().equals("minecraft:apple") && x.each() == 0.5) && Money.mode() == Money.Mode.GOODS;
        Admin.change("del", "PRICES:minecraft:apple");
        Admin.change("set", "worth=1");
        check("admin: changes rules and lists, and refuses nonsense: " + e1 + " / " + e3 + " / " + e5, !e1.isEmpty() && e2.isEmpty() && !e3.isEmpty() && e4.isEmpty() && !e5.isEmpty() && e6.isEmpty() && changed && Prices.prices().stream().noneMatch(x -> x.id().equals("minecraft:apple")));

        // ---- a port
        BlockPos sea = o.offset(0, 0, 600);
        fill(l, sea.offset(-60, -8, -60), sea.offset(60, -1, 60), Blocks.WATER);
        boolean built = Commands.place(l, sea, false, net.minecraft.world.level.block.Rotation.CLOCKWISE_90);
        DockBlockEntity port = null;
        for (BlockPos p : BlockPos.betweenClosed(sea.offset(-9, 0, -9), sea.offset(9, 3, 9))) if (l.getBlockEntity(p) instanceof DockBlockEntity x) port = x;
        check("port: stands in the sea, its deck just above it", built && port != null && port.getBlockPos().getY() == sea.getY() + 1);
        port.second(1);
        port.look();
        check("port: has a name and room for a big ship: " + port.name + " " + port.lane + " " + port.blocked, port.natural && !port.name.isEmpty() && port.lane != null && port.lane.big() && h.info(port.here()).natural());
        check("port: nobody takes it away, and it has orders of its own", l.getBlockState(port.getBlockPos()).getDestroyProgress(you, l, port.getBlockPos()) == 0 && port.book() != d.book() && port.book().open.size() == 4);
        var wares = port.shop();
        you.getInventory().clearContent();
        port.act(you, "buy", 0, ware(port, 0));
        port.act(you, "buy", 0, "minecraft:dirt 1");
        boolean noMoney = has(you, Money.stack(wares.getFirst().id(), 1).getItem()) == 0;
        you.getInventory().add(new ItemStack(Items.EMERALD, 64)); you.getInventory().add(new ItemStack(Items.EMERALD, 64)); you.getInventory().add(new ItemStack(Items.EMERALD, 64));
        port.act(you, "buy", 0, ware(port, 0));
        check("port: sells for money: " + wares, noMoney && has(you, Money.stack(wares.getFirst().id(), 1).getItem()) >= wares.getFirst().lot() && has(you, Items.EMERALD) == 192 - wares.getFirst().price());
        int cash = has(you, Items.EMERALD);
        port.act(third, "claim", 0, "");
        boolean cannot = port.owner == null;
        if (cash < 64) you.getInventory().add(new ItemStack(Items.EMERALD, 64));
        cash = has(you, Items.EMERALD);
        port.act(you, "claim", 0, "");
        boolean his = you.getUUID().equals(port.owner) && has(you, Items.EMERALD) == cash - 64 && h.claimed(you.getUUID()) == 1;
        port.day -= 3;
        port.days();
        boolean hungry = port.earned == 0;
        you.getInventory().add(new ItemStack(Items.BREAD, 40));
        port.act(third, "supply", 0, "");
        port.act(you, "supply", 0, "");
        boolean stored = port.supplies == 40 && has(you, Items.BREAD) == 0;
        port.day -= 5;
        port.days();
        double two = port.earned;
        third.getInventory().add(new ItemStack(Items.EMERALD, 64)); third.getInventory().add(new ItemStack(Items.EMERALD, 64));
        int before3 = has(third, Items.EMERALD);
        for (int i = 0; i < 4 && has(third, Items.EMERALD) == before3; i++) port.act(third, "buy", i, ware(port, i));
        int spent = before3 - has(third, Items.EMERALD);
        check("port: whoever claims it earns by the day while it has supplies, and a cut: " + two + " then " + port.earned, cannot && his && hungry && stored && two == 16 && port.supplies == 8 && spent > 0 && Math.abs(port.earned - 16 - spent * 0.1) < 1e-6);
        port = again(l, port);
        port.act(you, "collect", 0, "");
        h.handOver(you);
        check("port: earnings are saved and paid out: " + port.earned, port.earned < 16 && port.supplies == 8);
        BlockPos up = o.offset(0, 60, 600);
        boolean flies = Commands.place(l, up, true, net.minecraft.world.level.block.Rotation.NONE);
        DockBlockEntity high = null;
        for (BlockPos p : BlockPos.betweenClosed(up.offset(-9, 0, -9), up.offset(9, 3, 9))) if (l.getBlockEntity(p) instanceof DockBlockEntity x) high = x;
        if (high != null) { high.second(1); high.look(); }
        check("airport: hangs in the sky with room for a big airship: " + (high == null ? "" : high.name + " " + high.lane + " " + high.blocked), flies && high != null && high.air() && high.lane != null && high.lane.big() && high.getBlockPos().getY() == up.getY() + 1);

        // the control room of Petrochemical Works
        try {
            Class<?> kind = Class.forName("dev.trey.tfmgpetro.dcs.Kind");
            Object at = kind.getMethod("at", net.minecraft.world.level.Level.class, BlockPos.class).invoke(null, l, port.getBlockPos());
            Map<String, Double> read = new java.util.HashMap<>();
            Object k = at == null ? null : at.getClass().getMethod("kind").invoke(at);
            if (k != null) kind.getMethod("testRead", ServerLevel.class, BlockPos.class, Map.class).invoke(k, l, port.getBlockPos(), read);
            check("control room: reads a dock: " + k + " " + read, "DOCK".equals(String.valueOf(k)) && read.getOrDefault("orders", 0.0) == 4 && read.containsKey("filled"));
        } catch (ClassNotFoundException x) {
            Freight.LOG.info("[freight selftest] Petrochemical Works is not here");
        } catch (ReflectiveOperationException x) {
            check("control room: " + x, false);
        }

        // what it costs
        long t0 = System.nanoTime();
        for (int i = 0; i < 200; i++) port.look();
        long t1 = System.nanoTime();
        DockBlockEntity idle = to;
        idle.phase = Phase.NONE;
        for (int i = 0; i < 100_000; i++) idle.second(1);
        long t2 = System.nanoTime();
        Freight.LOG.info("[freight selftest] looking for the way takes {} us, an idle dock {} ns once a second", (t1 - t0) / 200_000, (t2 - t1) / 100_000);
        for (var p : new ArrayList<>(h.docks().keySet())) if (l.isLoaded(p.pos())) l.setBlock(p.pos(), Blocks.AIR.defaultBlockState(), 3);
        check("docks that are taken down are forgotten: " + h.docks().size(), h.docks().isEmpty());
        Config.testHuge = -1;
    }
}
