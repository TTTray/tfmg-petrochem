package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.dcs.Kind;
import dev.trey.tfmgpetro.fire.FireGear;
import dev.trey.tfmgpetro.fire.FireMonitorBlock;
import dev.trey.tfmgpetro.fire.FireMonitorBlockEntity;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.tank.LargeTanks;
import dev.trey.tfmgpetro.tank.TankRemote;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.function.BiConsumer;

/** Fires on units, what fights them, and the hot water of CROWNS where that mod is there. */
public final class FireSelfTest {
    private static UnitBlockEntity unit(ServerLevel l, UnitKind k, BlockPos p, int sections) {
        if (k == UnitKind.COLUMN) { TowerBlockEntity t = TowerBlockEntity.raise(l, p, 4, sections * 2 + 2, 2, false); t.flanges(4); return t; }
        l.setBlock(p, Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(p);
        if (sections > u.sections()) u.grow(sections);
        return u;
    }

    private static FireMonitorBlockEntity monitor(ServerLevel l, BlockPos p, FluidStack f) {
        l.setBlock(p, FireGear.MONITOR.get().defaultBlockState().setValue(FireMonitorBlock.FACING, Direction.EAST), 3);
        l.getCapability(Capabilities.FluidHandler.BLOCK, p, Direction.DOWN).fill(f, FluidAction.EXECUTE);
        return (FireMonitorBlockEntity) l.getBlockEntity(p);
    }

    private static FluidStack foam(int n) { return new FluidStack(PetroRegistry.FLUID_MAP.get("fire_foam").source.get(), n); }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(1400, 80, 400);
        for (int x = -48; x <= 48; x += 16) for (int z = -48; z <= 48; z += 16) l.getChunk(o.offset(x, 0, z));
        var was = Config.tankFires();
        UnitBlockEntity c = unit(l, UnitKind.COLUMN, o, 4);
        c.feed.setFluid(Job.of("ethylene_oxide", 4000));
        FluidStack fuel = new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("tfmg:diesel")), 4000);
        c.feed.setFluid(fuel.copy());
        BlockPos at = o.offset(0, 0, -8);
        FireMonitorBlockEntity m = monitor(l, at, new FluidStack(Fluids.WATER, 16_000));

        Config.setTankFires(Config.TankFires.OFF);
        boolean cold = !c.fire.light() && FireGear.testStrike(l, c.box()) == 0;
        m.testStep(l);
        check.accept("fire: switched off nothing burns, not even from lightning, and a monitor stands still", cold && m.aim() == null && !m.sees() && !Fires.any(l));

        Config.setTankFires(Config.TankFires.SAFE);
        UnitBlockEntity tower = unit(l, UnitKind.COOLING, o.offset(20, 0, 0), 1);
        tower.feed.setFluid(Job.of("warm_water", 4000));
        boolean struck = FireGear.testStrike(l, c.box()) == 1, wet = !tower.fire.light();
        int had = c.feed.getFluidAmount();
        c.testSecond();
        boolean stands = c.burns() && !c.runs() && c.feed.getFluidAmount() < had;
        java.util.Map<String, Double> r = new java.util.HashMap<>();
        Kind.UNIT.testRead(l, o, r);
        check.accept("fire: lightning lights a column with diesel in it, it stands still and burns off, a cooling tower does not burn", struck && wet && stands && r.get("fire") == 1);

        int before = m.water(), n = 0;
        while (c.burns() && n < 40) { m.testStep(l); n++; }
        r.clear();
        Kind.MONITOR.testRead(l, at, r);
        check.accept("monitor: puts it out by itself with water: " + (before - m.water()) + " mB in " + n * 10 + " ticks", !c.burns() && n > 1 && before - m.water() >= 4000 && r.containsKey("fire") && r.get("on") == 1);
        m.testStep(l);
        boolean quiet = m.aim() == null && !m.sees();
        FireMonitorBlockEntity f = monitor(l, at.west(2), foam(16_000));
        m.set(false);
        c.fire.light();
        int k = 0, foamHad = f.water();
        while (c.burns() && k < 40) { m.testStep(l); f.testStep(l); k++; }
        check.accept("monitor: foam does four times as much, one that is switched off does nothing: " + (foamHad - f.water()) + " mB", quiet && !c.burns() && k < n && m.aim() == null && (foamHad - f.water()) * 3 <= before - m.water());
        m.set(true);

        // gas goes off, unless somebody is there
        c.feed.setFluid(new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("tfmg:gasoline")), 8000));
        c.fire.light();
        int fuse = c.fire.fuse;
        Fires.hose(l, c.fire, 1, false);
        for (int i = 0; i < fuse + 2; i++) c.fire.second(l);
        boolean held = c.fire.fuse == fuse;
        c.fire.putOut();
        c.fire.light();
        for (int i = 0; i < fuse; i++) c.fire.second(l);
        check.accept("fire: gasoline in a column goes off after " + fuse + " s, but not under water, and the column still stands", fuse > 0 && held && c.fire.fuse == 0 && l.getBlockEntity(o) == c && ((TowerBlockEntity) c).complete() && ((TowerBlockEntity) c).trays() == 4);
        c.fire.putOut();

        // it goes over to a neighbour
        UnitBlockEntity d = unit(l, UnitKind.COLUMN, o.offset(6, 0, 0), 4);
        d.feed.setFluid(fuel.copy());
        c.feed.setFluid(fuel.copyWithAmount(8000));
        c.fire.light();
        for (int i = 0; i < 9; i++) c.fire.second(l);
        boolean notYet = !d.burns();
        for (int i = 0; i < 6; i++) c.fire.second(l);
        boolean over = d.burns();
        d.fire.putOut();
        Fires.hose(l, c.fire, 1, false);
        for (int i = 0; i < 6; i++) c.fire.second(l);
        check.accept("fire: goes over to the next column after ten seconds, not while it is being fought", notYet && over && !d.burns());
        for (int i = 0; i < Config.burnSeconds() + 1 && c.burns(); i++) { c.feed.setFluid(fuel.copy()); c.fire.second(l); }
        check.accept("fire: ends by itself", !c.burns());
        d.fire.putOut();

        // what a monitor costs while nothing burns
        for (int i = 0; i < 20_000; i++) m.testStep(l);
        long t = System.nanoTime();
        for (int i = 0; i < 100_000; i++) m.testStep(l);
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] monitor: {} ns twice a second while nothing burns", (System.nanoTime() - t) / 100_000);

        // redstone, and the bottle
        l.setBlock(at.offset(14, -4, 0), Blocks.NETHERRACK.defaultBlockState(), 3);
        l.setBlock(at.offset(14, -3, 0), Blocks.FIRE.defaultBlockState(), 3);
        l.setBlock(at.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        monitor(l, at, new FluidStack(Fluids.WATER, 16_000));
        m.testStep(l);
        check.accept("monitor: a redstone signal makes it spray where it points and put out burning blocks: " + m.aim(), m.aim() != null && l.getBlockState(at.offset(14, -3, 0)).isAir());
        l.removeBlock(at.above(), false);
        ItemStack bottle = FireGear.EXTINGUISHER.get().getDefaultInstance();
        IFluidHandler h = bottle.getCapability(Capabilities.FluidHandler.ITEM);
        boolean fills = h.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 0 && h.fill(foam(9000), FluidAction.EXECUTE) == 4000;
        net.neoforged.neoforge.common.util.FakePlayer p = new net.neoforged.neoforge.common.util.FakePlayer(l, new com.mojang.authlib.GameProfile(new java.util.UUID(7, 7), "Fireman"));
        p.setPos(o.getX() + 0.5, o.getY(), o.getZ() - 4);
        p.setYRot(0);
        p.setXRot(0);
        c.feed.setFluid(fuel.copy());
        c.fire.light();
        int used = 0;
        for (; used < 80 && c.burns(); used++) FireGear.EXTINGUISHER.get().onUseTick(l, p, bottle, 100);
        check.accept("extinguisher: takes foam only and puts out a small column: " + used * 50 + " mB", fills && !c.burns() && used > 5 && h.getFluidInTank(0).getAmount() == 4000 - used * 50);

        crowns(l, tower, o.offset(20, 0, 20), check);
        Config.setTankFires(was);
        for (UnitBlockEntity u : new UnitBlockEntity[]{c, d, tower}) l.setBlock(u.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-4, -5, -10), o.offset(24, 3, 24))) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    /** Water right out of one of its heat exchangers, through a cooling tower and back. */
    private static void crowns(ServerLevel l, UnitBlockEntity tower, BlockPos p, BiConsumer<String, Boolean> check) {
        FluidStack noted = new FluidStack(Fluids.WATER, 1000);
        noted.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Holy"));
        UnitPort in = tower.ports().stream().filter(x -> x.role() == UnitPort.Role.FEED).findFirst().orElseThrow();
        IFluidHandler feed = l.getCapability(Capabilities.FluidHandler.BLOCK, tower.at(in), tower.side(in.face()));
        tower.feed.setFluid(FluidStack.EMPTY);
        Config.testCrowns = true;
        boolean others = feed.fill(noted, FluidAction.EXECUTE) == 0;
        if (!ModList.get().isLoaded("crowns")) { Config.testCrowns = false; check.accept("crowns: water with somebody else's note on it is left alone (CROWNS itself is not here)", others); return; }
        l.setBlock(p, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("crowns:heat_exchanger")).defaultBlockState(), 3);
        IFluidHandler hot = null;
        for (Direction d : Direction.values()) if (hot == null) hot = l.getCapability(Capabilities.FluidHandler.BLOCK, p, d);
        int put = hot == null ? -1 : hot.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        // Cold water has no note on it. Heat it the way a reactor next to it would.
        if (l.getBlockEntity(p) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity e) try {
            var warmer = e.getClass().getMethod("addTemperature", float.class);
            for (int i = 0; i < 200; i++) { if (((Number) e.getClass().getMethod("getTemperature").invoke(e)).floatValue() < 450) warmer.invoke(e, 20F); e.tick(); }
        } catch (ReflectiveOperationException x) { dev.trey.tfmgpetro.TfmgPetro.LOG.error("[tfmgpetro selftest] crowns", x); }
        FluidStack water = hot == null ? FluidStack.EMPTY : hot.drain(1000, FluidAction.EXECUTE);
        boolean note = !water.isComponentsPatchEmpty();
        Config.testCrowns = false;
        boolean no = feed.fill(water.copy(), FluidAction.EXECUTE) == 0;
        Config.testCrowns = true;
        int took = feed.fill(water.copy(), FluidAction.EXECUTE);
        boolean warm = tower.feed.getFluid().is(Job.of("warm_water", 1).getFluid());
        int back = hot == null ? -1 : hot.fill(new FluidStack(Fluids.WATER, 500), FluidAction.EXECUTE);
        Config.testCrowns = false;
        check.accept("crowns: its water is refused while the setting is off, cooled while it is on, and goes back in: put " + put + ", note " + water.getComponentsPatch() + ", took " + took + ", back " + back, others && put > 0 && note && no && took == water.getAmount() && warm && back > 0);
    }

    /** Pictures. */
    public static void scene(ServerLevel l, String what) {
        Config.setTankFires(Config.TankFires.SAFE);
        BlockPos o = new BlockPos(0, -60, 0);
        switch (what) {
            case "light" -> Fires.igniteIn(l, new AABB(o).inflate(40), null);
            case "fill" -> { for (BlockPos q : BlockPos.betweenClosed(o.offset(-30, 0, -30), o.offset(30, 0, 30))) if (l.getBlockEntity(q) instanceof FireMonitorBlockEntity m) l.getCapability(Capabilities.FluidHandler.BLOCK, q, Direction.DOWN).fill(q.getX() > 0 ? foam(16_000) : new FluidStack(Fluids.WATER, 16_000), FluidAction.EXECUTE);
                for (UnitBlockEntity u : UnitIndex.of(l).all) u.feed.setFluid(new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("tfmg:diesel")), 8000)); }
            default -> {}
        }
    }

    private FireSelfTest() {}
}
