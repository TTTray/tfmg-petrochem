package dev.trey.tfmgpetro.duct;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.power.BatteryBlockEntity;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.unit.ElectricBlockEntity;
import dev.trey.tfmgpetro.unit.ShaftBlockEntity;
import dev.trey.tfmgpetro.unit.UnitBlock;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** Duct, tray, transformer and generator on a real server level. */
public final class DuctSelfTest {
    private static final BlockPos O = new BlockPos(700, 61, 700);
    private static final List<SmartBlockEntity> ALL = new ArrayList<>();

    private static void lay(ServerLevel l, BlockPos a, BlockPos b, Block k) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            l.setBlock(p, k.defaultBlockState(), 3);
            for (Direction d : Direction.values()) if (l.getBlockState(p.relative(d)).is(k)) l.setBlock(p, DuctBlock.fix(l.getBlockState(p).setValue(DuctBlock.ARM.get(d), true)), 3); else DuctBlock.greet(l, p.immutable(), d);
        }
    }
    private static <T extends SmartBlockEntity> T add(ServerLevel l, BlockPos p, BlockState s) {
        l.setBlock(p, s, 3);
        @SuppressWarnings("unchecked") T t = (T) l.getBlockEntity(p);
        ALL.add(t);
        return t;
    }
    private static ElectricBlockEntity unit(ServerLevel l, UnitKind k, BlockPos p, Direction front) {
        ElectricBlockEntity u = add(l, p, Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, front));
        u.finish();
        return u;
    }
    private static void ticks(ServerLevel l, int n, Runnable each) {
        for (int i = 0; i < n; i++) {
            ((net.minecraft.world.level.storage.ServerLevelData) l.getLevelData()).setGameTime(l.getGameTime() + 1);
            for (SmartBlockEntity b : ALL) if (!b.isRemoved()) b.tick();
            each.run();
            DuctNet.testTick(l);
        }
    }

    public static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        for (BlockPos p : BlockPos.betweenClosed(O.offset(-6, -1, -6), O.offset(20, 8, 34))) l.setBlock(p, p.getY() < O.getY() ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);

        // one line, cut in two, joined again
        Block duct = Ducts.DUCT.get();
        lay(l, O, O.offset(9, 0, 0), duct);
        DuctNet n = DuctNet.at(l, O);
        double put = n.put(100_000);
        boolean one = n.size() == 10 && n == DuctNet.at(l, O.offset(9, 0, 0)) && !l.getBlockState(O.offset(4, 0, 0)).getValue(DuctBlock.NODE) && put == 100_000;
        l.setBlock(O.offset(4, 0, 0), Blocks.AIR.defaultBlockState(), 3);
        DuctNet a = DuctNet.at(l, O), b = DuctNet.at(l, O.offset(9, 0, 0));
        boolean cut = a != b && a.size() == 4 && b.size() == 5 && Math.abs(a.energy() - 40_000) < 1 && Math.abs(b.energy() - 50_000) < 1;
        lay(l, O.offset(4, 0, 0), O.offset(4, 0, 0), duct);
        boolean again = DuctNet.at(l, O).size() == 10 && Math.abs(DuctNet.at(l, O).energy() - 90_000) < 1;
        lay(l, O.offset(0, 0, 1), O.offset(9, 0, 1), Ducts.TRAY.get());
        boolean apart = DuctNet.at(l, O).size() == 10 && DuctNet.at(l, O.offset(0, 0, 1)).size() == 10;
        check.accept("power duct: a line is one thing, cut and joined without making power, and keeps away from trays: " + one + cut + again + apart, one && cut && again && apart);
        for (BlockPos p : BlockPos.betweenClosed(O, O.offset(9, 0, 1))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);

        // small generator, duct, unit transformer, tray, battery
        ElectricBlockEntity gen = unit(l, UnitKind.SMALL_GENERATOR, O, Direction.NORTH), tr = unit(l, UnitKind.TRANSFORMER, O.offset(0, 0, 14), Direction.SOUTH);
        lay(l, O.offset(0, 1, 6), O.offset(0, 1, 11), duct);
        lay(l, O.offset(0, 1, 15), O.offset(0, 1, 18), Ducts.TRAY.get());
        BatteryBlockEntity bat = add(l, O.offset(0, 1, 19), Power.BATTERY.get().defaultBlockState());
        DuctBlock.greet(l, O.offset(0, 1, 18), Direction.SOUTH);
        ShaftBlockEntity shaft = (ShaftBlockEntity) l.getBlockEntity(O.above(2));
        ALL.add(shaft);
        BlockState motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")).defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH);
        SmartBlockEntity m = add(l, O.above(2).north(), motor);
        if (m.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE) instanceof com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour v) v.setValue(192);
        ticks(l, 100, () -> {});
        DuctNet high = DuctNet.at(l, O.offset(0, 1, 6)), low = DuctNet.at(l, O.offset(0, 1, 15));
        double before = high.energy() + low.energy() + bat.storedAll();
        double[] su = {0};
        int[] still = {0};
        ticks(l, 400, () -> { su[0] += shaft.calculateStressApplied() * Math.abs(shaft.getSpeed()); if (shaft.getSpeed() == 0) still[0]++; });
        double made = high.energy() + low.energy() + bat.storedAll() - before, back = made * Config.motorSuPerFe() / su[0];
        check.accept(String.format("generator: fills a battery through a transformer with %,.0f FE per tick, %.1f%% of the rotation could come back, stood still %d ticks", made / 400, back * 100, still[0]), made / 400 > 3000 && back > 0.74 && back < 0.805 && still[0] == 0);
        gen.hold(true);
        ticks(l, 40, () -> {});
        double off = high.energy() + low.energy() + bat.storedAll();
        ticks(l, 100, () -> {});
        boolean stops = high.energy() + low.energy() + bat.storedAll() <= off + 1;
        gen.hold(false);
        l.setBlock(m.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        // nothing is left in duct and tray: the battery brings them up by itself, and the transformer passes it on
        high.take(1e9);
        ticks(l, 8, () -> { high.take(1e9); low.take(1e9); });
        double all = bat.storedAll() + high.energy() + low.energy();
        ticks(l, 100, () -> {});
        boolean black = high.energy() > 1000 && low.energy() > 10_000 && bat.storedAll() + high.energy() + low.energy() <= all + 1;
        check.accept("generator: held from the control room, and a battery wakes the lines without making power: " + stops + black, stops && black);
        cabinets(l, check);
        l.setBlock(O, Blocks.AIR.defaultBlockState(), 3);
        check.accept("generator: comes down whole, its shaft too", l.getBlockState(O.above(2)).isAir() && l.getBlockEntity(O.above(2)) == null);
        ALL.clear();
        for (BlockPos p : BlockPos.betweenClosed(O.offset(-6, 0, -6), O.offset(20, 8, 34))) if (!l.getBlockState(p).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        for (var e : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(O).inflate(40))) e.discard();
    }

    /** A row of switchgear on one bus, then two poles with a lamp; all of it from the control room. */
    private static void cabinets(ServerLevel l, BiConsumer<String, Boolean> check) {
        BlockPos c = O.offset(12, 0, 0), p = O.offset(12, 0, 8), q = p.offset(8, 0, 0);
        Block sg = Ducts.SWITCHGEAR.get();
        CabinetBlockEntity[] b = new CabinetBlockEntity[2];
        for (int i = 0; i < 2; i++) {
            BlockState s = sg.defaultBlockState().setValue(CabinetBlock.FACING, Direction.SOUTH);
            b[i] = add(l, c.east(i), s);
            sg.setPlacedBy(l, c.east(i), s, null, net.minecraft.world.item.ItemStack.EMPTY);
            for (int y = 2; y < 4; y++) l.setBlock(c.east(i).above(y), Ducts.DUCT.get().laid(l, c.east(i).above(y), Direction.DOWN), 3); // side by side, and still two
        }
        lay(l, c.west(3), c.west(), Ducts.DUCT.get());
        DuctNet bus = DuctNet.at(l, c.west(3)), one = DuctNet.at(l, c.above(2)), two = DuctNet.at(l, c.east().above(2));
        boolean apart = bus != one && one != two && bus != null && one != null && two != null;
        java.util.Map<String, Double> r = new java.util.HashMap<>();
        double[] got = {0};
        double before = bus.energy() + one.energy() + two.energy(), put = bus.put(150_000);
        ticks(l, 40, () -> {});
        boolean fed = one.energy() > 1000 && two.energy() > 1000 && Math.abs(before + put - bus.energy() - one.energy() - two.energy()) < 1;
        var at = dev.trey.tfmgpetro.dcs.Kind.at(l, c.above());
        boolean known = at != null && at.pos().equals(c) && at.prefix().equals("SG");
        if (known) at.kind().write(l, c, "on", 0);
        one.take(1e9);
        ticks(l, 20, () -> bus.put(1e9));
        if (known) at.kind().testRead(l, c, r);
        boolean open = one.energy() < 1 && two.energy() > 1000 && r.getOrDefault("on", 1.0) == 0 && r.getOrDefault("volts", 0.0) > 13_000;
        b[1].limit(1);
        ticks(l, 60, () -> { bus.put(1e9); two.take(1e9); });
        boolean trips = b[1].tripped();
        b[1].limit(300);
        b[1].set(true);
        ticks(l, 40, () -> bus.put(1e9));
        boolean back = !b[1].tripped() && two.energy() > 1000;
        check.accept("switchgear: one bus through the row, a feeder each, opens from the control room, trips and resets, makes no power: " + apart + fed + known + open + trips + back, apart && fed && known && open && trips && back);

        Block pole = Ducts.HIGH_POLE.get();
        for (BlockPos x : new BlockPos[]{p, q}) { add(l, x, pole.defaultBlockState()); pole.setPlacedBy(l, x, pole.defaultBlockState(), null, net.minecraft.world.item.ItemStack.EMPTY); }
        boolean alone = DuctNet.at(l, p) != DuctNet.at(l, q);
        dev.trey.tfmgpetro.power.PoleBlock.testLink(l, p, q);
        boolean joined = DuctNet.at(l, p) == DuctNet.at(l, q) && l.getBlockState(p.above(5)).getValue(dev.trey.tfmgpetro.power.PostBlock.FACING).getAxis() == Direction.Axis.X;
        joined &= DuctNet.beside(l, p.north(), Direction.SOUTH, true) == DuctNet.at(l, p) && DuctNet.beside(l, p.north(), Direction.SOUTH, false) == null; // machines may stand right at it
        boolean dark = dev.trey.tfmgpetro.dcs.Kind.at(l, p) == null;
        dev.trey.tfmgpetro.power.PoleBlock.testLamp(l, p);
        ticks(l, 100, () -> DuctNet.at(l, q).put(1e9));
        boolean lit = l.getBlockState(p.above(5)).getLightEmission() == 15 && dev.trey.tfmgpetro.dcs.Kind.at(l, p.above(3)) instanceof dev.trey.tfmgpetro.dcs.Kind.At k && k.kind() == dev.trey.tfmgpetro.dcs.Kind.LIGHT;
        l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        boolean falls = l.getBlockState(q.above(5)).isAir() && DuctNet.at(l, p) != null && DuctNet.at(l, p).size() == 1;
        l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        check.accept("poles: strung they are one line, the arm turns across it, a lamp lives off it and is on the control system: " + alone + joined + dark + lit + falls, alone && joined && dark && lit && falls);
        for (BlockPos x : BlockPos.betweenClosed(c.offset(-3, 0, 0), c.offset(3, 3, 0))) l.setBlock(x, Blocks.AIR.defaultBlockState(), 3);
    }

    private DuctSelfTest() {}
}
