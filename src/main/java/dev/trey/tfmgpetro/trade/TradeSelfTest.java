package dev.trey.tfmgpetro.trade;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.site.FertilizerItem;
import dev.trey.tfmgpetro.site.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.UUID;
import java.util.function.BiConsumer;

/** Money in, fluid out, and the other way round. */
public final class TradeSelfTest {
    private static int has(FakePlayer p, net.minecraft.world.item.Item i) { return p.getInventory().items.stream().filter(s -> s.is(i)).mapToInt(ItemStack::getCount).sum(); }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(1200, 80, 400);
        l.getChunk(o);
        FakePlayer owner = new FakePlayer(l, new com.mojang.authlib.GameProfile(new UUID(1, 1), "Seller")), buyer = new FakePlayer(l, new com.mojang.authlib.GameProfile(new UUID(2, 2), "Buyer")), other = new FakePlayer(l, new com.mojang.authlib.GameProfile(new UUID(3, 3), "Other"));

        // tank - valve - tank
        l.setBlock(o, Trade.METER.get().defaultBlockState().setValue(MeterBlock.FACING, Direction.EAST), 3);
        MeterBlockEntity m = (MeterBlockEntity) l.getBlockEntity(o);
        m.placedBy(owner);
        BlockState tank = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:fluid_tank")).defaultBlockState();
        l.setBlock(o.west(), tank, 3);
        l.setBlock(o.east(), tank, 3);
        var from = l.getCapability(Capabilities.FluidHandler.BLOCK, o.west(), Direction.EAST);
        from.fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
        owner.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 2));
        owner.getInventory().selected = 0;
        var into = l.getCapability(Capabilities.FluidHandler.BLOCK, o.east(), Direction.WEST);
        // a lever on top: every time it goes on, one batch
        m.act(buyer, "lot", 700, m.deal());
        Runnable wait = () -> { MeterBlockEntity v = (MeterBlockEntity) l.getBlockEntity(o); for (int i = 0; i < 40; i++) { dev.trey.tfmgpetro.arm.ArmBlockEntity.move(from, v.pipes(Direction.WEST), 1000); v.tick(); } };
        wait.run();
        boolean none = into.getFluidInTank(0).isEmpty();
        java.util.function.IntConsumer lever = on -> l.setBlock(o.above(), (on > 0 ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState(), 3);
        lever.accept(1);
        boolean says = m.getBlockState().getAnalogOutputSignal(l, o) == 15;
        wait.run();
        int one = into.getFluidInTank(0).getAmount();
        boolean held = m.open == 0 && m.getBlockState().getAnalogOutputSignal(l, o) == 0;
        lever.accept(0);
        wait.run();
        int still = into.getFluidInTank(0).getAmount();
        lever.accept(1); lever.accept(0); lever.accept(1); lever.accept(0); // the second comes while it runs
        wait.run();
        int two = into.getFluidInTank(0).getAmount();
        m.stop(true);
        lever.accept(1);
        m.stop(false);
        lever.accept(0);
        wait.run();
        boolean closedOff = into.getFluidInTank(0).getAmount() == two;
        lever.accept(1);
        m = again(l, o, m); // half way
        lever.accept(0);
        wait.run();
        int three = into.getFluidInTank(0).getAmount();
        check.accept("meter: every redstone pulse lets one batch through, and no more: " + one + " " + still + " " + two + " " + three, none && says && held && one == 700 && still == 700 && two == 1400 && closedOff && three == 2100 && m.hatch().insertItem(0, new ItemStack(Items.EMERALD), true).getCount() == 1);
        // the control room, more than the valve holds, and an empty line
        dev.trey.tfmgpetro.dcs.Kind.METER.write(l, o, "batch", 6);
        dev.trey.tfmgpetro.dcs.Kind.METER.write(l, o, "run", 1);
        wait.run();
        boolean dry = m.open == 100 && into.getFluidInTank(0).getAmount() == 8000 && m.lot == 6000; // the tank there is full
        into.drain(100_000, FluidAction.EXECUTE);
        from.fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
        wait.run();
        check.accept("meter: the control room sets the batch and starts it, it waits while there is no room and then ends it: " + m.open, dry && m.open == 0 && into.getFluidInTank(0).getAmount() == 100);
        into.drain(100_000, FluidAction.EXECUTE);
        from.fill(new FluidStack(Fluids.WATER, 8000), FluidAction.EXECUTE);
        m.sold = 0;
        m.act(owner, "selling", 0, m.deal());
        m.act(owner, "price", 0, m.deal());
        m.act(owner, "lot", 1500, m.deal());
        m.act(buyer, "lot", 1, m.deal());
        for (int i = 0; i < 40; i++) { dev.trey.tfmgpetro.arm.ArmBlockEntity.move(from, m.pipes(Direction.WEST), 1000); m.tick(); }
        var to = l.getCapability(Capabilities.FluidHandler.BLOCK, o.east(), Direction.WEST);
        boolean shut = to.getFluidInTank(0).isEmpty() && m.lot == 1500 && m.price.getCount() == 2;
        buyer.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 7));
        String no = m.buy(buyer, 1000);
        boolean paid = no.isEmpty() && m.open == 4500 && has(buyer, Items.GOLD_INGOT) == 1 && m.till.count() == 6;
        other.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 7));
        boolean waits = m.buy(other, 1).equals("busy");
        for (int i = 0; i < 40; i++) { dev.trey.tfmgpetro.arm.ArmBlockEntity.move(from, m.pipes(Direction.WEST), 1000); m.tick(); }
        boolean exact = to.getFluidInTank(0).getAmount() == 4500 && m.open == 0 && m.sold == 4500;
        TfmgPetro.LOG.info("[tfmgpetro selftest] meter: '{}' open {}, delivered {}, till {}", no, m.open, to.getFluidInTank(0), m.till.count());
        check.accept("meter: stays shut until it is paid, takes whole lots only and lets exactly that much through", shut && paid && waits && exact);
        // the owner turns the price up while a customer has the window open
        int seen = m.deal();
        m.act(owner, "count", 5, 0);
        m.act(other, "buy", 1, seen);
        boolean asked = m.open == 0 && has(other, Items.GOLD_INGOT) == 7;
        m.act(owner, "count", 2, 0);
        m.act(other, "buy", 1, seen);
        check.accept("meter: nobody pays a price they have not seen", asked && m.open == 1500 && has(other, Items.GOLD_INGOT) == 5);
        m.refund(other);
        m.buy(other, 3);
        String back = m.refund(buyer);
        boolean kept = m.open == 4500;
        m.open -= 100; // the first lot is touched
        var hatch = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.DOWN);
        boolean closed = hatch.extractItem(1, 64, true).isEmpty();
        m.act(owner, "hoppers", 0, m.deal());
        boolean opened = hatch.extractItem(1, 64, true).getCount() == 12;
        m.stop(true);
        for (int i = 0; i < 20; i++) { dev.trey.tfmgpetro.arm.ArmBlockEntity.move(from, m.pipes(Direction.WEST), 1000); m.tick(); }
        boolean stopped = m.open == 4400;
        m.stop(false);
        m.open = 0;
        m.act(owner, "till", 0, m.deal());
        check.accept("meter: only the buyer gets money back, hoppers only take it when the owner lets them, the control room can shut it" + back, kept && closed && opened && stopped && has(owner, Items.GOLD_INGOT) == 14);
        for (int i = 0; i < 40; i++) { dev.trey.tfmgpetro.arm.ArmBlockEntity.move(from, m.pipes(Direction.WEST), 1000); m.tick(); }
        m = again(l, o, m);
        hatch = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
        ItemStack rest = hatch.insertItem(0, new ItemStack(Items.GOLD_INGOT, 3), false);
        check.accept("meter: keeps its price when it is loaded, a belt can pay: " + m.open, rest.isEmpty() && m.open == 1500 && m.price.is(Items.GOLD_INGOT) && m.lot == 1500 && m.owns(owner) && !m.owns(buyer)
                && l.getBlockState(o).getDestroyProgress(buyer, l, o) == 0 && l.getBlockState(o).getDestroyProgress(owner, l, o) > 0);

        // a field
        BlockPos f = o.offset(20, 0, 0);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            l.setBlock(f.offset(x, -1, z), Blocks.FARMLAND.defaultBlockState(), 2);
            l.setBlock(f.offset(x, 0, z), Blocks.WHEAT.defaultBlockState(), 2);
        }
        int n = FertilizerItem.spread(l, f), grown = 0;
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (l.getBlockState(f.offset(x, 0, z)).getValue(CropBlock.AGE) > 0) grown++;
        check.accept("fertilizer: makes five by five plants grow: " + n + " " + grown, n == 25 && grown == 25);
        // frames join
        for (int i = 0; i < 3; i++) l.setBlock(f.offset(i, 5, 0), Site.RACK.get().defaultBlockState(), 3);
        BlockState mid = l.getBlockState(f.offset(1, 5, 0)), end = l.getBlockState(f.offset(2, 5, 0));
        check.accept("rack: only the ends of a wide one have posts", !mid.getValue(dev.trey.tfmgpetro.site.PipeRackBlock.LOW) && !mid.getValue(dev.trey.tfmgpetro.site.PipeRackBlock.HIGH) && end.getValue(dev.trey.tfmgpetro.site.PipeRackBlock.HIGH) && !end.getValue(dev.trey.tfmgpetro.site.PipeRackBlock.LOW));
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, -1, -4), o.offset(26, 6, 10))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** Saved and loaded. */
    private static MeterBlockEntity again(ServerLevel l, BlockPos p, MeterBlockEntity m) {
        var t = m.saveWithoutMetadata(l.registryAccess());
        BlockState s = l.getBlockState(p);
        l.removeBlockEntity(p);
        MeterBlockEntity x = new MeterBlockEntity(p, s);
        x.loadWithComponents(t, l.registryAccess());
        l.setBlockEntity(x);
        return x;
    }

    /** Screenshot test: the window as its owner sees it. */
    public static void scene(net.minecraft.server.level.ServerPlayer p, BlockPos at) {
        if (!(p.level().getBlockEntity(at) instanceof TradeBlockEntity t)) return;
        t.placedBy(p);
        if (t instanceof MeterBlockEntity m) { m.price = new ItemStack(Items.GOLD_INGOT, 2); m.lot = 4000; m.selling = sells; m.tank.setFluid(new FluidStack(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(net.minecraft.resources.ResourceLocation.parse("tfmgpetro:jet_fuel")), 8000)); m.changed(); }
        TradePanel.open(p, at);
    }

    /** Screenshot test: which of its two windows. */
    public static boolean sells = true;

    private TradeSelfTest() {}
}
