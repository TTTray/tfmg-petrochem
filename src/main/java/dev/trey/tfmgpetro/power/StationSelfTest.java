package dev.trey.tfmgpetro.power;

import com.mojang.authlib.GameProfile;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.duct.CabinetBlockEntity;
import dev.trey.tfmgpetro.duct.DuctEndBlockEntity;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.unit.ElectricBlockEntity;
import dev.trey.tfmgpetro.unit.UnitBlock;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Station 17 of the test world, set up click by click the way a player does it: plant power, poles round a corner, and pylons over land nobody has loaded. */
public final class StationSelfTest {
    private static final BlockPos O = new BlockPos(-1500, 90, 900);
    private static ServerLevel l;
    private static FakePlayer p;
    private static final Set<Long> CHUNKS = new LinkedHashSet<>();

    private static BlockPos at(int x, int y, int z) { return O.offset(x, y, z); }
    private static void ground(BlockPos a, BlockPos b) {
        for (int x = a.getX() >> 4; x <= b.getX() >> 4; x++) for (int z = a.getZ() >> 4; z <= b.getZ() >> 4; z++) { l.getChunk(x, z); CHUNKS.add(net.minecraft.world.level.ChunkPos.asLong(x, z)); }
        for (BlockPos q : BlockPos.betweenClosed(a.atY(O.getY() - 1), b.atY(O.getY() - 1))) l.setBlock(q, Blocks.STONE.defaultBlockState(), 2);
        for (BlockPos q : BlockPos.betweenClosed(a.atY(O.getY()), b.atY(O.getY() + 16))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
    }

    /** What is in the hand, on this side of that block, looking that way. */
    private static void click(ItemLike i, BlockPos on, Direction side, Direction looks) {
        p.moveTo(on.getX() + 0.5, on.getY() + 1, on.getZ() + 0.5, looks.toYRot(), 0);
        ItemStack s = i == null ? ItemStack.EMPTY : new ItemStack(i, 1);
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        p.gameMode.useItemOn(p, l, s, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).relative(side, 0.5), side, on, false));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }
    private static void click(ItemLike i, BlockPos on, Direction side) { click(i, on, side, Direction.NORTH); }
    private static void stand(ItemLike i, BlockPos at, Direction looks) { click(i, at.below(), Direction.UP, looks); }
    /** On from one block, piece by piece: one letter for every step. */
    private static BlockPos lay(ItemLike i, BlockPos from, String way) {
        for (char c : way.toCharArray()) {
            Direction d = switch (c) { case 'N' -> Direction.NORTH; case 'S' -> Direction.SOUTH; case 'E' -> Direction.EAST; case 'W' -> Direction.WEST; case 'U' -> Direction.UP; default -> Direction.DOWN; };
            click(i, from, d);
            from = from.relative(d);
        }
        return from;
    }
    /** With the cable of the player, which lies in slot 9 meanwhile. */
    private static void cable(BlockPos foot) {
        BlockPos on = foot.above(3);
        ItemStack s = p.getInventory().removeItemNoUpdate(9);
        p.setItemInHand(InteractionHand.MAIN_HAND, s);
        p.moveTo(on.getX() + 2, on.getY(), on.getZ() + 0.5, 90, 0);
        p.gameMode.useItemOn(p, l, s, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).add(0.1, 0, 0), Direction.EAST, on, false));
        s = p.getMainHandItem();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        if (p.getInventory().getItem(9).isEmpty()) p.getInventory().setItem(9, s); else p.getInventory().add(s);
    }
    private static ElectricBlockEntity unit(UnitKind k, BlockPos core, Direction front) {
        stand(Units.of(k).item(), core, front.getOpposite());
        ElectricBlockEntity u = (ElectricBlockEntity) l.getBlockEntity(core);
        if (u == null || l.getBlockState(core).getValue(UnitBlock.FACING) != front) throw new IllegalStateException(k + " does not stand at " + core);
        u.finish();
        return u;
    }
    private static MotorBlockEntity motor(BlockPos q) {
        Motors.testPlace(MotorKind.SMALL, l, q, Direction.SOUTH);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(q);
        m.set(256, true);
        return m;
    }

    /** A tray holds four ticks of what it carries, and a motor has a buffer: that would run them for a while. */
    private static void drain(MotorBlockEntity... all) {
        for (int i = 0; i < 12; i++) {
            ticks(1);
            for (BlockPos q : new BlockPos[]{at(8, 2, 12), at(8, 0, 11), at(4, 2, 7)}) if (DuctNet.at(l, q) instanceof DuctNet n) n.take(1e9);
        }
        for (MotorBlockEntity m : all) m.testEmpty();
    }

    @SuppressWarnings("unchecked")
    private static void ticks(int n) {
        for (int i = 0; i < n; i++) {
            ((net.minecraft.world.level.storage.ServerLevelData) l.getLevelData()).setGameTime(l.getGameTime() + 1);
            for (long c : CHUNKS) for (BlockEntity b : List.copyOf(l.getChunk(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c)).getBlockEntities().values())) {
                if (b.isRemoved()) continue;
                BlockEntityTicker<BlockEntity> t = (BlockEntityTicker<BlockEntity>) b.getBlockState().getTicker(l, (BlockEntityType<BlockEntity>) b.getType());
                if (t != null) t.tick(l, b.getBlockPos(), b.getBlockState(), b);
            }
            DuctNet.testTick(l);
            if (l.getGameTime() % 20 == 0) Grid.of(l).second();
        }
    }
    private static boolean runs(MotorBlockEntity m) { return m.running() && Math.abs(m.getSpeed()) == 256; }
    private static BatteryBlockEntity battery(BlockPos q) { return (BatteryBlockEntity) l.getBlockEntity(q); }
    private static String end(BlockPos q) { return l.getBlockEntity(q) instanceof DuctEndBlockEntity e ? e.testMisses() : "no end"; }

    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        l = level;
        CHUNKS.clear();
        ground(at(-8, 0, -6), at(56, 0, 90));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "electrician"));
        p.setGameMode(GameType.SURVIVAL);
        var duct = Ducts.DUCT.get();
        var tray = Ducts.TRAY.get();
        var pole = Ducts.HIGH_POLE.get();

        // ---- generator > duct > switchgear > transformer > tray > motor cabinet > motor
        ElectricBlockEntity gen = unit(UnitKind.SMALL_GENERATOR, O, Direction.NORTH);
        l.setBlock(at(0, 2, -1), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")).defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH), 3);
        if (((com.simibubi.create.foundation.blockEntity.SmartBlockEntity) l.getBlockEntity(at(0, 2, -1))).getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE) instanceof com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour v) v.setValue(192);
        boolean blind = gen.joints().isEmpty();
        lay(duct, at(0, 1, 5), "SSEEED"); // off its back, round a corner, down to the ground
        boolean flange = blind && gen.joints().size() == 1;
        stand(Ducts.SWITCHGEAR, at(4, 0, 7), Direction.NORTH);
        lay(duct, at(4, 1, 7), "UUSEEE");
        ElectricBlockEntity tr = unit(UnitKind.TRANSFORMER, at(8, 0, 9), Direction.SOUTH);
        lay(duct, at(7, 3, 8), "E");
        lay(tray, at(8, 1, 9), "SDS");
        stand(Ducts.MOTOR_CABINET, at(8, 0, 12), Direction.NORTH);
        stand(Ducts.MOTOR_CABINET, at(7, 0, 12), Direction.NORTH);
        lay(tray, at(8, 1, 12), "UEEDD");
        MotorBlockEntity far = motor(at(11, 0, 12)), near = motor(at(7, 2, 12));
        ticks(300);
        CabinetBlockEntity sg = (CabinetBlockEntity) l.getBlockEntity(at(4, 0, 7)), c = (CabinetBlockEntity) l.getBlockEntity(at(8, 0, 12));
        boolean all = runs(far) && runs(near);
        check.accept(String.format("station 17: generator, duct, switchgear, transformer, tray, cabinet: a motor on a tray %s, one right on its cabinet %s; %.0f V and %.0f V, one stub drawn: %s", runs(far), runs(near), sg.volts(), c.volts(), flange), all && flange && sg.volts() > 13_000 && c.volts() > 430);
        click(null, at(8, 1, 12), Direction.SOUTH);
        drain(far, near);
        ticks(200);
        boolean one = !runs(far) && runs(near);
        click(null, at(8, 1, 12), Direction.SOUTH);
        ticks(100);
        boolean again = runs(far) && runs(near);
        click(null, at(4, 1, 7), Direction.SOUTH);
        drain(far, near);
        ticks(200);
        boolean dark = !runs(far) && !runs(near);
        click(null, at(4, 1, 7), Direction.SOUTH);
        ticks(300);
        check.accept("station 17: a click on a cabinet stops its motor only, one on the switchgear both, and they come back: " + one + again + dark + runs(far) + runs(near), one && again && dark && runs(far) && runs(near));

        // ---- poles: by themselves, round a corner, a fourth, three wires on one
        BlockPos a = at(0, 0, 10), b = at(0, 0, 40), e = at(25, 0, 40), f = at(25, 0, 70), g = at(45, 0, 25);
        lay(duct, at(0, 1, 7), "SDS");
        stand(pole, a, Direction.NORTH);
        stand(pole, b, Direction.NORTH);
        boolean lacks = pole.wires(l, b).isEmpty() && Strung.why(l, pole, a, pole, b, Strung.has(p)).equals("cable");
        p.getInventory().setItem(9, new ItemStack(Power.CABLE.get(), 64));
        cable(a);
        cable(b);
        boolean hand = pole.wires(l, a).equals(List.of(b)) && p.getInventory().countItem(Power.CABLE.get()) == 62;
        stand(pole, e, Direction.WEST);
        stand(pole, f, Direction.NORTH);
        click(pole, e.above(2), Direction.EAST); // the next one from here
        stand(pole, g, Direction.NORTH);
        boolean corner = pole.wires(l, e).size() == 3 && pole.wires(l, e).containsAll(List.of(b, f, g));
        DuctNet n = DuctNet.at(l, a);
        boolean same = n != null && n == DuctNet.at(l, f) && n == DuctNet.at(l, g) && n == DuctNet.at(l, at(0, 1, 7));
        int had = p.getInventory().countItem(Power.CABLE.get());
        FAR: { // letting go first, then the same two again: off and on
            p.setShiftKeyDown(true);
            cable(e);
            p.setShiftKeyDown(false);
            cable(e);
            cable(f);
            if (!pole.wires(l, f).isEmpty() || DuctNet.at(l, f) == DuctNet.at(l, e) || p.getInventory().countItem(Power.CABLE.get()) != had + 2) { corner = false; break FAR; }
            cable(e);
            cable(f);
            corner &= pole.wires(l, f).equals(List.of(e)) && p.getInventory().countItem(Power.CABLE.get()) == had;
        }
        String far1 = Strung.why(l, pole, a, pole, f, 64), kinds = Strung.why(l, pole, a, Ducts.LOW_POLE.get(), b, 64);
        check.accept("station 17: poles are wired by themselves or with two clicks, round a corner, a fourth, three wires on one, off and on again; and say why not: " + lacks + hand + corner + same + " " + far1 + " " + kinds, lacks && hand && corner && same && far1.equals("far") && kinds.equals("kinds"));

        // power out at the last pole: down again, onto a tray, into a battery
        lay(duct, f, "SSSU");
        unit(UnitKind.TRANSFORMER, at(25, 0, 76), Direction.SOUTH);
        lay(tray, at(26, 0, 75), "E");
        click(Power.BATTERY, at(27, 0, 75), Direction.EAST);
        ticks(400);
        check.accept(String.format("station 17: at the last pole a transformer and a tray fill a battery: %,.0f FE", battery(at(28, 0, 75)).storedAll()), battery(at(28, 0, 75)).storedAll() > 100_000);

        // what does not join says so
        lay(tray, at(-3, -1, 10), "U");
        lay(duct, at(-3, 0, 9), "");
        click(duct, at(-3, -1, 9), Direction.UP);
        String mixed = end(at(-3, 0, 9)) + " " + end(at(-3, 0, 10));
        stand(duct, at(-3, 0, 20), Direction.NORTH);
        click(Power.BATTERY, at(-2, -1, 20), Direction.UP);
        String fe = end(at(-3, 0, 20)), open = end(at(-3, 0, 9).north());
        l.setBlock(at(-2, 0, 20), Blocks.AIR.defaultBlockState(), 3);
        check.accept("station 17: the end of a line says why it does not join: " + mixed + ", " + fe + ", " + end(at(-3, 0, 20)) + ".", mixed.equals("tray duct") && fe.equals("fe") && end(at(-3, 0, 20)).isEmpty() && open.equals("no end"));

        // ---- a duct right against a pylon, 400 blocks of wire over land that is not loaded, a duct at the other one
        BlockPos y = at(48, 0, 25), z = y.offset(400, 0, 0);
        ground(z.offset(-8, 0, -8), z.offset(8, 0, 16));
        lay(duct, g, "EE");
        stand(Power.PYLON, y, Direction.EAST);
        Grid grid = Grid.of(l);
        BlockPos was = y;
        for (int i = 1; i < 4; i++) { BlockPos q = y.offset(100 * i, 0, 7 * (i % 2)); grid.add(q, false); grid.join(l, was, q); was = q; }
        stand(Power.PYLON, z, Direction.EAST);
        PylonBlock pylon = Power.PYLON.get();
        boolean strung = pylon.wires(l, z).equals(List.of(was)) && !l.isLoaded(was);
        lay(duct, z, "SSU");
        unit(UnitKind.TRANSFORMER, z.offset(0, 0, 5), Direction.SOUTH);
        lay(tray, z.offset(1, 0, 4), "E");
        click(Power.BATTERY, z.offset(2, 0, 4), Direction.EAST);
        BatteryBlockEntity bat = battery(z.offset(3, 0, 4));
        ticks(900);
        double before = bat.storedAll();
        ticks(100);
        double plain = (bat.storedAll() - before) / 100;
        double[] v = grid.read(l, y);
        check.accept(String.format("station 17: duct, pylon, 400 blocks nobody has loaded, pylon, duct, transformer, battery: %,.0f FE per tick; in %,.0f out %,.0f, short %.0f", plain, v[1], v[2], v[4]), strung && plain > 1000 && v[1] > 1000 && v[4] == 0);

        // FE and a battery right at the pylon, once it is turned round
        click(Power.BATTERY, z.north().below(), Direction.UP);
        BatteryBlockEntity right = battery(z.north());
        ticks(40);
        double shut = right.storedAll();
        click(null, z.above(2), Direction.EAST);
        ticks(100);
        check.accept(String.format("station 17: a battery right at the last pylon gets %,.0f FE, and %,.0f after a click", shut, right.storedAll()), shut == 0 && right.storedAll() > 50_000);

        // Line Transformers at both ends; the one pylon stands a step beside the middle of its back
        for (BlockPos q : new BlockPos[]{at(46, 0, 25), at(47, 0, 25), z.south(), z.offset(0, 0, 2), z.offset(0, 1, 2)}) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        for (BlockPos q : new BlockPos[]{z.offset(0, 0, 5), z.north(), z.offset(1, 0, 4), z.offset(2, 0, 4), z.offset(3, 0, 4)}) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        lay(duct, g, "NNN");
        ElectricBlockEntity up = unit(UnitKind.LINE_TRANSFORMER, at(48, 0, 21), Direction.NORTH), down = unit(UnitKind.LINE_TRANSFORMER, z.offset(1, 0, 4), Direction.SOUTH);
        lay(duct, z.offset(1, 1, 4), "SS");
        ElectricBlockEntity low = unit(UnitKind.TRANSFORMER, z.offset(1, 0, 9), Direction.SOUTH);
        lay(tray, z.offset(2, 0, 8), "E");
        click(Power.BATTERY, z.offset(3, 0, 8), Direction.EAST);
        bat = battery(z.offset(4, 0, 8));
        ticks(1200);
        v = grid.read(l, z);
        String volts = DuctNet.show(down.volts(true), "V") + " > " + DuctNet.show(down.volts(false), "V");
        check.accept(String.format("station 17: with Line Transformers %s, a battery behind the second has %,.0f FE; line %.0f%% full, short %.0f; %s / %s / %s", volts, bat.storedAll(), v[3], v[4], up.status().getString(), down.status().getString(), low.status().getString()),
                DuctNet.show(69_000, "V").equals("69 kV") && volts.startsWith("69 kV > 1") && bat.storedAll() > 100_000 && v[4] == 0 && v[6] == 1);

        // switched off and on from the control room
        bat.testFill(0);
        grid.on(z, false);
        ticks(200);
        double held = bat.storedAll();
        ticks(100);
        boolean off = bat.storedAll() - held < 1;
        grid.on(z, true);
        ticks(200);
        check.accept("station 17: the last pylon switched off stops it, switched on it goes on", off && bat.storedAll() > held + 10_000);

        // nothing left behind
        for (BlockPos q : new BlockPos[]{y, z}) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        for (int i = 1; i < 4; i++) grid.remove(l, y.offset(100 * i, 0, 7 * (i % 2)));
        for (long k : CHUNKS) for (BlockPos q : List.copyOf(l.getChunk(net.minecraft.world.level.ChunkPos.getX(k), net.minecraft.world.level.ChunkPos.getZ(k)).getBlockEntities().keySet())) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        for (BlockPos q : new BlockPos[]{O.offset(24, 0, 40), z}) l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(q).inflate(90)).forEach(net.minecraft.world.entity.Entity::discard);
        ground(at(-8, 0, -6), at(56, 0, 90));
        CHUNKS.clear();
        Strung.LAST.remove(p.getUUID());
        Strung.FROM.remove(p.getUUID());
    }

    private StationSelfTest() {}
}
