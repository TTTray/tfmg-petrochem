package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.UUID;
import java.util.function.BiConsumer;

/** Power through pylons nobody is near. */
public final class GridSelfTest {
    public static PylonBlockEntity place(ServerLevel l, BlockPos p, Direction d, @javax.annotation.Nullable FakePlayer by) {
        BlockState s = Power.PYLON.get().defaultBlockState().setValue(PylonBlock.FACING, d);
        l.setBlock(p, s, 3);
        Power.PYLON.get().setPlacedBy(l, p, s, by, ItemStack.EMPTY);
        return (PylonBlockEntity) l.getBlockEntity(p);
    }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        BlockPos a = new BlockPos(1400, 90, 600), z = a.offset(1200, 0, 0);
        l.getChunk(a);
        l.getChunk(z);
        Grid g = Grid.of(l);
        FakePlayer p = new FakePlayer(l, new com.mojang.authlib.GameProfile(new UUID(7, 7), "Lineman"));
        p.getInventory().setItem(0, new ItemStack(Power.CABLE.get(), 64));
        p.getInventory().selected = 0;
        PylonBlockEntity first = place(l, a, Direction.EAST, p);
        boolean stands = l.getBlockState(a.above(PylonBlock.TOP)).is(Power.PYLON.get()) && l.getBlockEntity(a.above(3)) == null;
        // the ones in between exist only on paper, their chunks are not loaded
        BlockPos was = a;
        String no = "";
        for (int i = 1; i < 12; i++) {
            BlockPos q = a.offset(100 * i, 0, i % 2 * 5);
            g.add(q, false);
            no += g.join(l, was, q);
            was = q;
        }
        PylonBlockEntity last = place(l, z, Direction.EAST, null);
        no += g.join(l, was, z);
        boolean far = !l.isLoaded(a.offset(600, 0, 0)), refuses = g.join(l, a, z).equals("far") && g.join(l, a, a).equals("same") && g.join(l, was, z).equals("joined");
        g.out(z, true);
        l.invalidateCapabilities(z);
        var in = l.getCapability(Capabilities.EnergyStorage.BLOCK, a, Direction.WEST);
        var out = l.getCapability(Capabilities.EnergyStorage.BLOCK, z, Direction.DOWN);
        int put = in.receiveEnergy(10_000, false);
        double loss = g.node(a).net.loss();
        int wrong = in.extractEnergy(100, false) + out.receiveEnergy(100, false), got = out.extractEnergy(100_000, false);
        check.accept("power line: 10,000 FE go 1,200 blocks through chunks nobody has loaded, " + got + " come out", stands && no.isEmpty() && far && refuses && put == 10_000 && wrong == 0 && Math.abs(got - 10_000 * (1 - loss)) <= 1 && loss > 0.02 && loss < 0.03 && first.wireCount() == 1 && last.wireCount() == 1);
        // a battery at the far end is fed, and an empty line says that it is short
        l.setBlock(z.north(), Power.BATTERY.get().defaultBlockState(), 3);
        BatteryBlockEntity b = (BatteryBlockEntity) l.getBlockEntity(z.north());
        for (int i = 0; i < 5; i++) last.tick();
        boolean patient = g.read(l, z)[4] == 0; // a battery always wants more
        l.setBlock(z.south(), Power.LIGHT_POST.get().defaultBlockState(), 2);
        last.tick();
        boolean hungry = patient && g.read(l, z)[4] == 1;
        l.setBlock(z.south(), Blocks.AIR.defaultBlockState(), 2);
        g.node(a).net.energy = 3000; // less than a cabinet takes in a tick
        last.tick();
        boolean fed = b.stored() == 3000 && g.node(a).net.energy < 1;
        g.node(a).net.energy = g.node(a).net.room();
        int full = in.receiveEnergy(1000, false), limit = g.take(l.getGameTime() + 50, z, Integer.MAX_VALUE, true);
        g.on(z, false);
        boolean off = g.take(l.getGameTime() + 50, z, 100, true) == 0;
        g.on(z, true);
        check.accept("power line: feeds what stands at its end, tells when it is short, keeps to its limit and can be switched off", hungry && fed && full == 0 && limit == Config.lineRate() && off);
        long t0 = System.nanoTime();
        for (int i = 0; i < 20_000; i++) { first.tick(); last.tick(); }
        long t1 = System.nanoTime();
        for (int i = 0; i < 20_000; i++) g.second();
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] power line: {} ns a tick for both ends, {} ns a second for 13 pylons", (t1 - t0) / 20_000, (System.nanoTime() - t1) / 20_000);
        g.node(a).net.energy = g.node(a).net.room();
        // saving keeps the wires and what is in them; cutting in the middle shares it out
        double before = g.node(a).net.energy;
        Grid c = Grid.copy(g, l.registryAccess());
        boolean same = c.node(z) != null && c.node(z).net == c.node(a).net && c.node(z).net.nodes.size() == 12 + 1 && Math.abs(c.node(z).net.energy - before) < 1 && c.node(z).out;
        BlockPos mid = a.offset(600, 0, 0);
        int back = g.remove(l, mid);
        boolean parted = g.node(a).net != g.node(z).net && back == 14 && g.node(a).net.energy > 0 && g.node(a).net.energy + g.node(z).net.energy <= before;
        check.accept("power line: is saved, and falls into two when a pylon goes: " + back + " cables back", same && parted);
        // by hand: two clicks join, the cable is used up; breaking gives it back
        BlockPos y = a.offset(0, 0, 40);
        PylonBlockEntity next = place(l, y, Direction.SOUTH, null);
        ItemStack cable = p.getInventory().getItem(0);
        CableItem.click(l, a, p, cable, false);
        CableItem.click(l, a, p, cable, false); // the first click ended what placing it had begun
        CableItem.click(l, y, p, cable, false);
        boolean joined = next.wireCount() == 1 && g.node(a).net == g.node(y).net && cable.getCount() == 61;
        boolean keeps = g.keep(l, y, true) && l.getForcedChunks() != null;
        g.keep(l, y, false);
        l.setBlock(y.above(5), Blocks.AIR.defaultBlockState(), 3);
        for (int i = 0; i < 14; i++) l.getBlockState(y.above(i)).updateNeighbourShapes(l, y.above(i), 3);
        boolean gone = g.node(y) == null && first.wireCount() == 1;
        check.accept("power line: is strung by hand from pylon to pylon, one cable for 16 blocks, and all of a pylon goes when a part goes", joined && keeps && gone && l.getBlockState(y).isAir());
        for (BlockPos q : new BlockPos[]{a, z}) { l.setBlock(q, Blocks.AIR.defaultBlockState(), 3); }
        l.setBlock(z.north(), Blocks.AIR.defaultBlockState(), 3);
        for (int i = 1; i < 12; i++) g.remove(l, a.offset(100 * i, 0, i % 2 * 5));
        for (BlockPos q : new BlockPos[]{a, z}) l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(q).inflate(50)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** Screenshot test: a line of pylons, power in at the first and out at the last. */
    public static void string(ServerLevel l, BlockPos... at) {
        for (int i = 0; i < at.length; i++) {
            BlockPos d = at[Math.min(i + 1, at.length - 1)].subtract(at[Math.max(0, i - 1)]);
            place(l, at[i], Math.abs(d.getX()) > Math.abs(d.getZ()) ? Direction.EAST : Direction.SOUTH, null);
            if (i > 0) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[shots] pumps wire '{}'", Grid.of(l).join(l, at[i - 1], at[i]));
        }
        Grid.of(l).out(at[at.length - 1], true);
        l.invalidateCapabilities(at[at.length - 1]);
    }

    private GridSelfTest() {}
}
