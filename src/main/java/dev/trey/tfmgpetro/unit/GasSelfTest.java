package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.function.BiConsumer;

/** The gas plant from raw gas to liquid and back, every machine on real blocks and through its flanges. */
public final class GasSelfTest {
    private static UnitBlockEntity put(ServerLevel l, UnitKind k, BlockPos p, int sections) { return UnitSelfTest.put(l, k, p, Direction.NORTH, sections); }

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
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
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
        check.accept("lng: a cold box wants chilled coolant, not water, and makes a tenth as much liquid: " + lng + ", back " + warm, waits && is(lng, "lng", 600) && is(warm, "tfmg:cooling_fluid", 6000) && box.charge.getFluidAmount() == 8000 && box.calculateStressApplied() == dev.trey.tfmgpetro.Config.lngStress());

        UnitBlockEntity vap = put(l, UnitKind.VAPORIZER, o.offset(38, 0, 0), 1);
        fill(vap, "lng", 600);
        fill(vap, "warm_water", 5000);
        vap.seconds(3);
        FluidStack gas = out(vap, UnitPort.Role.OUT, 0), water = out(vap, UnitPort.Role.BACK, 0);
        check.accept("lng: a vaporizer makes the gas again and cold water out of warm: " + gas + ", " + water, is(gas, "methane", 6000) && is(water, "minecraft:water", 3000));

        UnitBlockEntity wt = put(l, UnitKind.TREATMENT, o.offset(20, 0, -12), 1);
        fill(wt, "produced_water", 4000);
        wt.seconds(2);
        FluidStack clean = out(wt, UnitPort.Role.OUT, 0);
        check.accept("frack: dirty water can be used again: " + clean, is(clean, "minecraft:water", 3600));

        BlockPos lt = o.offset(26, 0, 20);
        for (BlockPos p : BlockPos.betweenClosed(lt, lt.offset(4, 4, 4))) l.setBlock(p, dev.trey.tfmgpetro.tank.LargeTanks.TANK.get().defaultBlockState(), 18);
        dev.trey.tfmgpetro.tank.TankBuilder.of(l).endOfTick();
        var big = dev.trey.tfmgpetro.tank.TankBuilder.find(l, lt);
        int took = big == null ? 0 : big.fill(new FluidStack(Job.fluid("lng"), 1_000_000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        check.accept("lng: goes into a normal large tank and all of it comes out again: " + took, took > 0 && big.drain(took, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).getAmount() == took);
        for (BlockPos p : BlockPos.betweenClosed(lt, lt.offset(4, 4, 4))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        dev.trey.tfmgpetro.tank.TankBuilder.of(l).endOfTick();
        for (BlockPos p : new BlockPos[]{o, o.offset(12, 0, 0), o.offset(22, 0, 0), o.offset(30, 0, 0), o.offset(0, 0, 20), o.offset(12, 0, 20), o.offset(26, 0, 20), o.offset(38, 0, 0), o.offset(20, 0, -12)}) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        for (BlockPos p : new BlockPos[]{o.offset(0, 0, 20), o.offset(12, 0, 0), o.offset(22, 0, 0)}) TowerSelfTest.wipe(l, p);
        int bits = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-6, 0, -20), o.offset(46, 50, 30))) if (!l.getBlockState(p).isAir()) bits++;
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        check.accept("gas: taken down, nothing stays behind", bits == 0);
        UnitBlockEntity.testing = UnitBlockEntity.pushing = false;
    }

    private GasSelfTest() {}
}
