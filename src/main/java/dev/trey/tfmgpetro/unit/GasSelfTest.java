package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.function.BiConsumer;

/** The gas plant from raw gas to liquid and back, every machine on real blocks and through its flanges. */
public final class GasSelfTest {
    private static UnitBlockEntity put(ServerLevel l, UnitKind k, BlockPos p, int sections) {
        for (int x = -16; x <= 16; x += 16) for (int z = -16; z <= 16; z += 16) l.getChunk(p.offset(x, 0, z));
        l.setBlock(p, Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.SOUTH), 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(p);
        if (sections > u.sections()) u.grow(sections);
        return u;
    }

    private static int fill(UnitBlockEntity u, String fluid, int n) {
        int sum = 0;
        for (UnitPort p : u.ports()) {
            var h = u.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, u.at(p), u.side(p.face()));
            if (h != null) sum += h.fill(Job.of(fluid, n - sum), FluidAction.EXECUTE);
        }
        return sum;
    }

    private static FluidStack out(UnitBlockEntity u, UnitPort.Role role, int product) {
        for (UnitPort p : u.ports()) if (p.role() == role && p.out() == product) return u.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, u.at(p), u.side(p.face())).drain(1_000_000, FluidAction.EXECUTE);
        return FluidStack.EMPTY;
    }

    private static boolean is(FluidStack f, String id, int n) { return f.is(Job.fluid(id)) && f.getAmount() == n; }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = true;
        BlockPos o = new BlockPos(900, 80, 900);
        UnitBlockEntity sep = put(l, UnitKind.SEPARATOR, o, 1);
        fill(sep, "raw_gas", 10_000);
        sep.seconds(3);
        FluidStack sour = out(sep, UnitPort.Role.OUT, 0), light = out(sep, UnitPort.Role.OUT, 1), dirt = out(sep, UnitPort.Role.OUT, 2);
        check.accept("gas: a separator splits raw gas: " + sour + ", " + light + ", " + dirt, is(sour, "sour_gas", 8800) && is(light, "condensate", 600) && is(dirt, "produced_water", 600));

        UnitBlockEntity am = put(l, UnitKind.AMINE, o.offset(12, 0, 0), 1);
        fill(am, "sour_gas", 10_000);
        am.seconds(1);
        String bare = am.status().getString();
        int filled = fill(am, "amine_solution", 9000);
        am.seconds(1);
        String cold = am.status().getString();
        fill(am, "steam", 1000);
        am.seconds(6);
        FluidStack sweet = out(am, UnitPort.Role.OUT, 0), acid = out(am, UnitPort.Role.OUT, 1), co2 = out(am, UnitPort.Role.OUT, 2);
        check.accept("gas: an amine tower wants its filling and steam, then sweetens and keeps the filling: '" + bare + "' '" + cold + "' " + sweet + ", " + acid + ", " + co2, filled == 4000 && !bare.equals(cold) && is(sweet, "sweet_gas", 9200) && is(acid, "hydrogen_sulfide", 500) && is(co2, "tfmg:carbon_dioxide", 300) && am.charge.getFluidAmount() == 4000);

        UnitBlockEntity gl = put(l, UnitKind.GLYCOL, o.offset(22, 0, 0), 1);
        fill(gl, "sweet_gas", 10_000);
        fill(gl, "ethylene_glycol", 4000);
        fill(gl, "steam", 1000);
        gl.seconds(6);
        FluidStack dry = out(gl, UnitPort.Role.OUT, 0);
        UnitBlockEntity ex = put(l, UnitKind.EXPANDER, o.offset(30, 0, 0), 1);
        fill(ex, "natural_gas", 9800);
        boolean still = ex.getGeneratedSpeed() == 0;
        ex.seconds(1);
        float gives = Math.abs(ex.getGeneratedSpeed()) * ex.calculateAddedStressCapacity();
        ex.seconds(6);
        FluidStack chilled = out(ex, UnitPort.Role.OUT, 0);
        check.accept("gas: dried by glycol, then cooled by a turboexpander that gives " + gives + " SU while it runs: " + dry + ", " + chilled, is(dry, "natural_gas", 9800) && is(chilled, "cold_gas", 9800) && still && gives == (float) Config.expanderPower() && ex.getGeneratedSpeed() == 0);

        int tall = Job.all(l, UnitKind.COLUMN).stream().filter(j -> j.feed().test(Job.of("cold_gas", 1))).mapToInt(Job::blocks).max().orElse(0);
        UnitBlockEntity col = put(l, UnitKind.COLUMN, o.offset(0, 0, 20), tall / 3);
        fill(col, "cold_gas", 8000);
        fill(col, "chilled_coolant", 8000);
        col.seconds(12);
        FluidStack c4 = out(col, UnitPort.Role.OUT, 0), c3 = out(col, UnitPort.Role.OUT, 1), c2 = out(col, UnitPort.Role.OUT, 2), c1 = out(col, UnitPort.Role.OUT, 3);
        check.accept("gas: a cold column of " + tall + " blocks takes it apart: " + c1 + ", " + c2 + ", " + c3 + ", " + c4, tall >= 24 && tall <= 48 && is(c1, "methane", 6080) && is(c2, "ethane", 1040) && is(c3, "tfmg:propane", 560) && is(c4, "tfmg:butane", 320));

        UnitBlockEntity box = put(l, UnitKind.COLDBOX, o.offset(12, 0, 20), 1);
        fill(box, "methane", 6000);
        fill(box, "mixed_refrigerant", 8000);
        fill(box, "minecraft:water", 1000);
        box.seconds(1);
        boolean waits = box.feed.getFluidAmount() == 6000;
        fill(box, "chilled_coolant", 6000);
        box.seconds(4);
        FluidStack lng = out(box, UnitPort.Role.OUT, 0), warm = out(box, UnitPort.Role.BACK, 0);
        check.accept("lng: a cold box wants chilled coolant, not water, and makes a tenth as much liquid: " + lng + ", back " + warm, waits && is(lng, "lng", 600) && is(warm, "tfmg:cooling_fluid", 6000) && box.charge.getFluidAmount() == 8000 && box.calculateStressApplied() * 256 == 49152);

        UnitBlockEntity tank = put(l, UnitKind.LNGTANK, o.offset(26, 0, 20), 2);
        tank.seconds(1);
        int room = 0;
        for (int i = 0; i < 10; i++) room += fill(tank, "lng", 1_000_000);
        for (int i = 0; i < 120; i++) tank.seconds(1);
        FluidStack boil = out(tank, UnitPort.Role.OUT, 1);
        FluidStack kept = out(tank, UnitPort.Role.OUT, 0);
        TfmgPetro.LOG.info("[tfmgpetro selftest] lng tank: took {}, boiled off {}, kept {}", room, boil, tank.feed.getFluidAmount());
        check.accept("lng: a tank of two sections holds 8,000 buckets, a little boils off and is not lost: " + room + ", " + boil, room == 8_000_000 && boil.is(Job.fluid("methane")) && boil.getAmount() > 10_000 && boil.getAmount() <= 40_000 && kept.getAmount() == 1_000_000 && Math.abs(8_000_000 - 1_000_000 - tank.feed.getFluidAmount() - boil.getAmount() / 10) <= UnitBlockEntity.ROOM / 10);

        UnitBlockEntity vap = put(l, UnitKind.VAPORIZER, o.offset(38, 0, 0), 1);
        fill(vap, "lng", 600);
        fill(vap, "warm_water", 5000);
        vap.seconds(3);
        FluidStack gas = out(vap, UnitPort.Role.OUT, 0), water = out(vap, UnitPort.Role.BACK, 0);
        check.accept("lng: a vaporizer makes the gas again and cold water out of warm: " + gas + ", " + water, is(gas, "methane", 6000) && is(water, "minecraft:water", 3000));

        UnitBlockEntity bl = put(l, UnitKind.BLENDER, o.offset(0, 0, -12), 1);
        fill(bl, "minecraft:water", 10_000);
        fill(bl, "ethylene_glycol", 200);
        bl.seconds(1);
        boolean dryer = bl.feed.getFluidAmount() == 10_000;
        var hatch = l.getCapability(Capabilities.ItemHandler.BLOCK, o.offset(0, 0, -12), Direction.UP);
        boolean onlySand = hatch.insertItem(0, new ItemStack(Items.DIRT, 5), false).getCount() == 5 && hatch.insertItem(0, new ItemStack(Items.SAND, 8), false).isEmpty();
        bl.seconds(6);
        FluidStack frac = out(bl, UnitPort.Role.OUT, 0);
        UnitBlockEntity fp = put(l, UnitKind.FRACPUMP, o.offset(10, 0, -12), 1);
        fill(fp, "frac_fluid", 8000);
        fp.seconds(4);
        FluidStack hard = out(fp, UnitPort.Role.OUT, 0);
        check.accept("frack: a blender takes a block of sand for a bucket, a pump puts it under pressure, 50 mB per tick: " + frac + " " + bl.sand + " sand left, " + hard, dryer && onlySand && frac.is(Job.fluid("frac_fluid")) && frac.getAmount() == 8000 && bl.sand == 0 && is(hard, "pressurized_frac_fluid", 4000));
        UnitBlockEntity wt = put(l, UnitKind.TREATMENT, o.offset(20, 0, -12), 1);
        fill(wt, "produced_water", 4000);
        wt.seconds(2);
        FluidStack clean = out(wt, UnitPort.Role.OUT, 0);
        check.accept("frack: dirty water can be used again: " + clean, is(clean, "minecraft:water", 3600));

        var tag = tank.saveWithoutMetadata(l.registryAccess());
        UnitBlockEntity again = new UnitBlockEntity(tank.getBlockPos(), tank.getBlockState());
        again.loadWithComponents(tag, l.registryAccess());
        check.accept("lng: a full tank is saved whole: " + again.feed.getFluidAmount(), again.feed.getFluidAmount() == tank.feed.getFluidAmount() && again.feed.getFluidAmount() > 6_000_000);
        for (BlockPos p : new BlockPos[]{o, o.offset(12, 0, 0), o.offset(22, 0, 0), o.offset(30, 0, 0), o.offset(0, 0, 20), o.offset(12, 0, 20), o.offset(26, 0, 20), o.offset(38, 0, 0), o.offset(0, 0, -12), o.offset(10, 0, -12), o.offset(20, 0, -12)}) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        int bits = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, 0, -20), o.offset(46, 50, 30))) if (!l.getBlockState(p).isAir()) bits++;
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        check.accept("gas: taken down, nothing stays behind", bits == 0);
        UnitBlockEntity.testing = false;
    }

    private GasSelfTest() {}
}
