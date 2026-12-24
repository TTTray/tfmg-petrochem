package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import javax.annotation.Nullable;
import java.util.function.BiConsumer;

/** The units on real blocks: from hot gas to ethylene, and the water round and round. */
public final class UnitSelfTest {
    private static UnitBlockEntity put(ServerLevel l, UnitKind k, BlockPos p, Direction front, int sections) {
        BlockState s = Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, front);
        l.setBlock(p, s, 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(p);
        if (sections > u.sections()) u.grow(sections);
        return u;
    }

    private static int fill(ServerLevel l, BlockPos p, @Nullable Direction side, String fluid, int n) {
        IFluidHandler h = l.getCapability(Capabilities.FluidHandler.BLOCK, p, side);
        return h == null ? -1 : h.fill(Job.of(fluid, n), FluidAction.EXECUTE);
    }

    private static FluidStack at(ServerLevel l, BlockPos p, @Nullable Direction side) { return l.getCapability(Capabilities.FluidHandler.BLOCK, p, side).getFluidInTank(0); }
    private static int parts(ServerLevel l, BlockPos a, BlockPos b) { int n = 0; for (BlockPos p : BlockPos.betweenClosed(a, b)) if (l.getBlockState(p).is(Units.PART.get())) n++; return n; }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = true;
        BlockPos o = new BlockPos(900, 80, 400);
        for (int x = o.getX() - 32; x <= o.getX() + 48; x += 16) for (int z = o.getZ() - 48; z <= o.getZ() + 48; z += 16) l.getChunk(new BlockPos(x, 80, z));

        // the ethylene splitter: too low first, then right
        UnitBlockEntity c2 = put(l, UnitKind.COLUMN, o, Direction.SOUTH, 10);
        fill(l, o.above(5), null, "c2_cut", 8000);
        fill(l, o.above(5), null, "chilled_coolant", 8000);
        c2.seconds(1);
        String low = c2.look();
        boolean waits = c2.feed.getFluidAmount() == 8000;
        c2.grow(20);
        c2.seconds(1);
        int first = 8000 - c2.feed.getFluidAmount();
        c2.seconds(12);
        FluidStack top = at(l, o.above(59), null), foot = at(l, o, null), ret = at(l, o.north(2).above(3), Direction.NORTH);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: column low '{}', then '{}', top {}, foot {}, back {}", low, c2.look(), top, foot, ret);
        check.accept("units: the ethylene splitter wants 60 blocks, then splits 800 mB a second, ethylene at the top, ethane below, coolant back", waits && first == 800 && c2.feed.isEmpty() && top.is(Job.fluid("tfmg:ethylene")) && top.getAmount() == 6000
                && foot.is(Job.fluid("ethane")) && foot.getAmount() == 2000 && ret.is(Job.fluid("tfmg:cooling_fluid")) && ret.getAmount() == 8000);
        int stands = parts(l, o.offset(-1, 0, -2), o.offset(1, 71, 0));
        l.destroyBlock(o.offset(1, 30, -1), false);
        int left = parts(l, o.offset(-1, 0, -2), o.offset(1, 71, 0));
        int items = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(4)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        check.accept("units: breaking one piece takes all of it down and gives everything back: " + stands + " to " + left + " blocks, " + items + " items", stands == 539 && left == 0 && items == 21 && l.getBlockState(o).isAir());

        // cracking: naphtha to hot gas, quenched
        BlockPos f = o.offset(0, 0, 20);
        UnitBlockEntity fur = put(l, UnitKind.FURNACE, f, Direction.SOUTH, 3);
        fill(l, f.above(2), null, "tfmg:naphtha", 10_000);
        fill(l, f.above(2), null, "minecraft:water", 10_000);
        int fuel = fill(l, f.north(2).above(2), Direction.NORTH, "tail_gas", 16_000);
        fur.seconds(30);
        boolean cold = fur.feed.getFluidAmount() == 10_000;
        for (int i = 0; i < 40; i++) { fill(l, f.north(2).above(2), Direction.NORTH, "tail_gas", 16_000); fur.seconds(1); }
        int took = 10_000 - fur.feed.getFluidAmount();
        FluidStack hot = fur.out[0].getFluid();
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: furnace '{}', out {} {}", fur.look(), hot, fur.out[1].getFluid());
        check.accept("units: the furnace warms up for a minute, then makes hot gas out of naphtha: " + took + " to " + hot.getAmount(), fuel == 16_000 && cold && took > 4000 && hot.is(Job.fluid("hot_heavy_charge_gas")) && Math.abs(hot.getAmount() - took * 1.2) < 3 && Math.abs(fur.out[1].getFluidAmount() - took * 0.1) < 3);
        BlockPos q = f.offset(20, 0, 0);
        UnitBlockEntity qu = put(l, UnitKind.QUENCH, q, Direction.EAST, 8);
        fill(l, q.above(3), null, "hot_heavy_charge_gas", 2500);
        fill(l, q.above(3), null, "pyrolysis_fuel_oil", 3000);
        fill(l, q.above(3), null, "minecraft:water", 16_000);
        qu.seconds(3);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: quench '{}', {} {}", qu.look(), qu.out[0].getFluid(), qu.out[1].getFluid());
        check.accept("units: the quench tower gives charge gas, some fuel oil and warm water", qu.out[0].getFluid().is(Job.fluid("heavy_charge_gas")) && qu.out[0].getFluidAmount() == 2500 && qu.out[1].getFluidAmount() == 150 && qu.back.getFluidAmount() == 5000 && qu.back.getFluid().is(Job.fluid("warm_water")));

        // the loop: quench - warm main - cooling tower - cold main - quench
        BlockPos w = q.offset(1, 0, 8); // warm main runs east of the quench tower's foot
        UnitBlockEntity cool = put(l, UnitKind.COOLING, q.offset(6, 0, 0), Direction.SOUTH, 2);
        fill(l, cool.getBlockPos(), null, "warm_water", 5000);
        cool.seconds(2);
        check.accept("units: two cooling cells turn 5,000 warm into 4,900 cold", cool.out[0].getFluidAmount() == 4900 && cool.out[0].getFluid().is(Job.WATER));
        // mains
        BlockPos m = o.offset(0, 30, -20);
        for (int i = 0; i < 9; i++) MainItem.lay(l, m.east(i * 2));
        MainItem.lay(l, m.offset(8, 2, 0));
        IFluidHandler end = l.getCapability(Capabilities.FluidHandler.BLOCK, m.offset(17, 1, 1), null);
        int in = end.fill(Job.of("minecraft:water", 100_001), FluidAction.EXECUTE), room = end.getTankCapacity(0);
        boolean same = at(l, m, null).getAmount() == 100_001;
        l.destroyBlock(m.offset(9, 0, 1), false); // takes out the piece in the middle, with its tenth
        int one = at(l, m, null).getAmount(), two = at(l, m.offset(16, 0, 0), null).getAmount(), three = at(l, m.offset(8, 2, 0), null).getAmount();
        MainItem.lay(l, m.offset(8, 0, 0));
        int again = at(l, m, null).getAmount();
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: main {} of {}, parted {} {} {}, joined {}", in, room, one, two, three, again);
        check.accept("units: a water main is one tank from end to end, falls into fair shares and joins again", in == 100_001 && room == 640_000 && same && Math.abs(one - 40_000) < 5 && Math.abs(two - 40_000) < 5 && three > 9_990 && again == one + two + three);

        // everything touching one main takes from it
        BlockPos a = o.offset(-20, 0, 20);
        UnitBlockEntity ch = put(l, UnitKind.CHILLER, a, Direction.SOUTH, 1);
        for (int i = 0; i < 3; i++) MainItem.lay(l, a.offset(2, 0, -i * 2));
        fill(l, a.offset(2, 0, 0), null, "minecraft:water", 50_000);
        fill(l, a, null, "tfmg:propane", 4000);
        fill(l, a, null, "tfmg:cooling_fluid", 2000);
        ch.seconds(4);
        TfmgPetro.LOG.info("[tfmgpetro selftest] units: chiller '{}'", ch.look());
        check.accept("units: a chiller takes water from the main at its foot and chills with propane", ch.out[0].getFluid().is(Job.fluid("chilled_coolant")) && ch.out[0].getFluidAmount() > 1900 && ch.charge.getFluidAmount() == 4000 && at(l, a.offset(2, 0, 0), null).getAmount() < 50_000);
        for (UnitBlockEntity u : java.util.List.copyOf(UnitIndex.of(l).all)) u.fallApart();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-24, 0, -24), o.offset(40, 34, 30))) if (l.getBlockState(p).is(Units.MAIN.get())) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        UnitBlockEntity.testing = false;
    }

    /** Screenshot test: name, sections, place, side. */
    public static void scene(ServerLevel l, String[] a) {
        if (a[1].equals("all")) {
            for (UnitBlockEntity u : UnitIndex.of(l).all) TfmgPetro.LOG.info("[shots] pumps unit {} {} at {}, in the world {}: {}", u.kind.id, u.sections(), u.getBlockPos().toShortString(), dev.trey.tfmgpetro.arm.Ports.where(l, u.getBlockPos()), u.look());
            return;
        }
        BlockPos p = new BlockPos(Integer.parseInt(a[3]), Integer.parseInt(a[4]), Integer.parseInt(a[5]));
        switch (a[1]) {
            case "main" -> MainItem.lay(l, p);
            case "fill" -> TfmgPetro.LOG.info("[shots] pumps fill {}: {}", a[6], fill(l, p, a.length > 8 ? Direction.byName(a[8]) : null, a[6], Integer.parseInt(a[7])));
            case "add" -> { if (l.getCapability(Capabilities.ItemHandler.BLOCK, p, null) instanceof net.neoforged.neoforge.items.IItemHandler h && l.getBlockEntity(p) instanceof UnitBlockEntity u) h.insertItem(0, new net.minecraft.world.item.ItemStack(Units.of(u.kind).section().get(), Integer.parseInt(a[2])), false); }
            case "look" -> { if (l.getBlockEntity(p) instanceof UnitBlockEntity u) TfmgPetro.LOG.info("[shots] pumps unit {} {}: {}", u.kind.id, u.sections(), u.look()); else TfmgPetro.LOG.info("[shots] pumps unit none at {}", p); }
            default -> put(l, UnitKind.valueOf(a[1]), p, Direction.byName(a[6]), Integer.parseInt(a[2]));
        }
    }

    private UnitSelfTest() {}
}
