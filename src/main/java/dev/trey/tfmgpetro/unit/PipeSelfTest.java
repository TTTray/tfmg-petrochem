package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.trey.tfmgpetro.valve.CreativePump;
import dev.trey.tfmgpetro.valve.Reach;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Big pipes, small pipes, valves and pumps together, clicked together like a player does and run with real ticks of the blocks. */
final class PipeSelfTest {
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST, U = Direction.UP, D = Direction.DOWN;
    private static final BlockPos O = new BlockPos(1400, 90, 1600);
    private static ServerLevel l;
    private static FakePlayer p;

    private static Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }
    private static BlockPos at(int x, int y, int z) { return O.offset(x, y, z); }
    private static final String TANK = "create:fluid_tank", PIPE = "create:fluid_pipe", STEEL = "tfmg:steel_pipe", BIG = "tfmgpetro:steel_main", VALVE = "tfmgpetro:control_valve", METER = "tfmgpetro:metering_valve", CREATIVE = "tfmgpetro:creative_pump";

    private static void click(String item, BlockPos on, Direction face) { click(item, on, face, Vec3.atCenterOf(on).relative(face, 0.5)); }
    private static void click(String item, BlockPos on, Direction face, Vec3 where) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(item)), 8));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(where, face, on, false));
    }
    /** One after the other, each clicked onto the last. */
    private static BlockPos lay(String item, BlockPos from, Direction... way) {
        for (Direction d : way) { click(item, from, d); from = from.relative(d); }
        return from;
    }
    private static void set(BlockPos q, BlockState s) { l.setBlock(q, s, 3); }
    private static void tank(BlockPos q, int water) {
        set(q, block(TANK).defaultBlockState());
        if (water > 0) level(q).fill(Job.of("minecraft:water", water), IFluidHandler.FluidAction.EXECUTE);
    }
    private static IFluidHandler level(BlockPos q) { return l.getCapability(Capabilities.FluidHandler.BLOCK, q, U); }
    private static int in(BlockPos q) { return level(q) == null ? -1 : level(q).getFluidInTank(0).getAmount(); }

    /** A mechanical pump, turned by a creative motor over a cogwheel beside it. */
    private static void pump(BlockPos q, Direction way, Direction side) {
        set(q, block("create:mechanical_pump").defaultBlockState().setValue(PumpBlock.FACING, way));
        Direction shaft = way.getAxisDirection() == Direction.AxisDirection.POSITIVE ? way : way.getOpposite();
        set(q.relative(side), block("create:cogwheel").defaultBlockState().setValue(BlockStateProperties.AXIS, way.getAxis()));
        set(q.relative(side).relative(shaft, -1), block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, shaft));
        motor(q.relative(side).relative(shaft, -1), 256);
    }
    private static void motor(BlockPos q, int rpm) { ((SmartBlockEntity) l.getBlockEntity(q)).getBehaviour(ScrollValueBehaviour.TYPE).setValue(rpm); }

    /** What the server does with the blocks there in so many ticks. */
    @SuppressWarnings("unchecked")
    /** What stands in a line, and how it is pushed: only for the log. */
    public static String pressures(ServerLevel l, BlockPos a, BlockPos b) {
        StringBuilder t = new StringBuilder();
        int n = 0;
        for (BlockPos q : BlockPos.betweenClosed(a, b)) if (n++ < 6 || n > a.distManhattan(b) - 3) {
            var f = com.simibubi.create.content.fluids.FluidPropagator.getPipe(l, q);
            t.append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(q).getBlock()).getPath());
            if (f != null) for (Direction d : new Direction[] {a.getX() == b.getX() ? Direction.NORTH : Direction.WEST, a.getX() == b.getX() ? Direction.SOUTH : Direction.EAST}) { var c = f.getConnection(d); t.append(d == Direction.WEST || d == Direction.NORTH ? " <" : " >").append(c == null ? "none" : c.getPressure().getFirst() + "/" + c.getPressure().getSecond() + (c.hasFlow() ? "f" : "") + (c.hasNetwork() ? "n" : "") + c.getProvidedFluid().getAmount()); }
            t.append(" | ");
        }
        return t.toString();
    }

    private static void run(int ticks, int x, int y, int z) {
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos q : BlockPos.betweenClosed(O.offset(-2, -1, -4), O.offset(x, y, z))) all.add(q.immutable());
        BoundingBox box = BoundingBox.fromCorners(O.offset(-2, -1, -4), O.offset(x, y, z));
        for (int i = 0; i < ticks; i++) {
            ((ServerLevelData) l.getLevelData()).setGameTime(l.getGameTime() + 1);
            List<BlockPos> due = all.stream().filter(q -> l.getBlockTicks().hasScheduledTick(q, l.getBlockState(q).getBlock())).toList();
            l.getBlockTicks().clearArea(box);
            for (BlockPos q : due) l.getBlockState(q).tick(l, q, l.random);
            for (BlockPos q : all) if (l.getBlockEntity(q) instanceof BlockEntity b && l.getBlockState(q).getTicker(l, (BlockEntityType<BlockEntity>) b.getType()) instanceof BlockEntityTicker<BlockEntity> t) t.tick(l, q, b.getBlockState(), b);
            BigPipes.tick(l);
        }
    }
    private static void run(int ticks) { run(ticks, 14, 5, 6); }
    private static void clear(int x) {
        for (BlockPos q : BlockPos.betweenClosed(O.offset(-2, -1, -4), O.offset(x, 6, 8))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 18);
        run(2);
    }
    private static void wrench(BlockPos q, Direction face, double x, double y, double z) { click("create:wrench", q, face, Vec3.atCenterOf(q).relative(face, 0.5).add(x, y, z)); }

    static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        l = level;
        for (int x = -16; x <= 80; x += 16) for (int z = -16; z <= 16; z += 16) l.getChunk(O.offset(x, 0, z));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "pipe layer"));
        p.setGameMode(GameType.CREATIVE);
        p.moveTo(O.getX() + 4.5, 91, O.getZ() + 3, 180, 0);
        long time = l.getGameTime();
        like(check);
        mixed(check);
        p.setYRot(180); p.setXRot(0); p.setYHeadRot(180); // the rest was written for this look
        valves(check);
        through(check);
        corners(check);
        far(check);
        again(check);
        open(check);
        side(check);
        others(check);
        ((ServerLevelData) l.getLevelData()).setGameTime(time);
    }

    /** Point 76: tank, bent pipes, a pump and a valve right at it, before or behind it, lying either way. */
    private static void valves(BiConsumer<String, Boolean> check) {
        for (String what : new String[]{VALVE, METER}) for (boolean suction : new boolean[]{true, false}) for (boolean turned : new boolean[]{false, true}) {
            tank(at(0, 0, 0), 8000);
            tank(at(8, 0, 0), 0);
            pump(at(4, 1, 0), E, S);
            click(what, at(4, 1, 0), suction ? W : E);
            BlockPos v = at(suction ? 3 : 5, 1, 0);
            if (turned) for (int i = 0; i < 2; i++) wrench(v, U, 0, 0, 0);
            lay(PIPE, at(0, 0, 0), E, U);
            lay(PIPE, at(8, 0, 0), W, U);
            if (suction) { lay(PIPE, at(4, 1, 0), E, E); lay(PIPE, v, W); } else { lay(PIPE, at(4, 1, 0), W, W); lay(PIPE, v, E); }
            if (l.getBlockEntity(v) instanceof dev.trey.tfmgpetro.trade.Batch b) { b.lot(100_000); b.batch(); }
            BlockState s = l.getBlockState(v);
            run(50);
            motor(at(3, 1, 1), 0);
            run(30);
            int still = in(at(8, 0, 0));
            run(60);
            boolean rests = still > 1000 && still < 7000 && still == in(at(8, 0, 0));
            motor(at(3, 1, 1), 256);
            run(100);
            int there = in(at(8, 0, 0)), left = in(at(0, 0, 0));
            // the pump turned round brings it back through the same valve
            set(at(4, 1, 0), l.getBlockState(at(4, 1, 0)).setValue(PumpBlock.FACING, W));
            motor(at(3, 1, 1), 256);
            run(150);
            int back = in(at(0, 0, 0));
            check.accept("pipes: " + what + (suction ? " before" : " behind") + " a pump, " + (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? s.getValue(BlockStateProperties.HORIZONTAL_FACING) : "?") + ": " + there + " there, " + left + " left, stops with the pump " + rests + ", " + back + " back after turning the pump",
                    there > 3000 && left < 5000 && rests && back > left + 2000);
            clear(10);
        }
    }

    /** Point 102 and everything like it: pressure goes on from pipe to pipe, whatever its size. */
    private static void through(BiConsumer<String, Boolean> check) {
        for (int k = 0; k < 10; k++) {
            // from left to right: tank, middle, tank; the pump before it, behind it, or in it
            String how = new String[]{"station 14: pump, big line, two steel pipes up, big pipe, tank", "pump behind the same line", "pump, pipes, big line, tank", "pump behind big line and pipes", "big pipe between small pipes, pump before",
                    "the same, pump behind", "valve between two big pipes", "valve between, pump behind", "creative pump, two lines with pipes between", "pump up in the pipe between"}[k];
            tank(at(0, 0, 0), 8000);
            BlockPos end = at(12, 1, 0);
            tank(end, 0);
            boolean behind = k == 1 || k == 3 || k == 5 || k == 7;
            if (k == 9) pump(at(7, 1, 0), E, S); else if (k == 8) { click(CREATIVE, at(0, 0, 0), E); set(at(1, 0, 0), block(CREATIVE).defaultBlockState().setValue(PumpBlock.FACING, E)); } else pump(behind ? end.west() : at(1, 0, 0), E, S);
            BlockPos a = behind || k == 9 ? at(0, 0, 0) : at(1, 0, 0), b = behind ? end.west() : end;
            Direction[] east = {E, E, E, E};
            switch (k) {
                case 0, 1 -> { a = lay(BIG, a, east); a = lay(STEEL, a, E, U); lay(BIG, a, E); lay(BIG, b, W); while (l.getBlockState(b.west(2)).isAir()) { lay(BIG, b.west(), W); b = b.west(); } }
                case 2 -> { a = lay(PIPE, a, E, E, U); lay(BIG, b, W); for (b = b.west(); !b.west().equals(a); b = b.west()) lay(BIG, b, W); }
                case 3 -> { a = lay(BIG, a, E, E, E, U); lay(PIPE, b, W); for (b = b.west(); !b.west().equals(a); b = b.west()) lay(PIPE, b, W); }
                case 4, 5 -> { a = lay(PIPE, a, E, E, U); a = lay(BIG, a, E, E, E); lay(PIPE, b, W); for (b = b.west(); !b.west().equals(a); b = b.west()) lay(PIPE, b, W); }
                case 6, 7 -> { a = lay(BIG, a, E, E, U, E); a = lay(VALVE, a, E); lay(BIG, b, W); for (b = b.west(); !b.west().equals(a); b = b.west()) lay(BIG, b, W); }
                case 8 -> { a = lay(BIG, a, E, E, U); a = lay(PIPE, a, E, E); a = lay(BIG, a, E, E); a = lay(STEEL, a, E, E); lay(BIG, b, W); for (b = b.west(); !b.west().equals(a); b = b.west()) lay(BIG, b, W); }
                case 9 -> { a = lay(BIG, a, E, E, E, U, E); lay(PIPE, a, E); lay(PIPE, a.east(), E); lay(PIPE, at(7, 1, 0), E); lay(BIG, b, W); for (b = b.west(); !b.west().equals(at(8, 1, 0)); b = b.west()) lay(BIG, b, W); }
                default -> {}
            }
            run(60);
            int early = in(end);
            run(120);
            int there = in(end), left = in(at(0, 0, 0));
            check.accept("pipes: " + how + ": " + early + ", then " + there + " there, " + left + " left", there >= 7000 && there + left <= 8000 && there + left >= (k == 6 || k == 7 ? 6000 : 8000));
            // without a pump nothing moves, though everything is still joined and had pressure
            level(end).drain(8000, IFluidHandler.FluidAction.EXECUTE);
            level(at(0, 0, 0)).fill(Job.of("minecraft:water", 8000), IFluidHandler.FluidAction.EXECUTE);
            // the small pipes remember their pressure when the world is saved, the line does not
            java.util.Map<BlockPos, net.minecraft.nbt.CompoundTag> kept = new java.util.HashMap<>();
            for (BlockPos q : BlockPos.betweenClosed(O, end)) if (com.simibubi.create.content.fluids.FluidPropagator.getPipe(l, q) != null && !(l.getBlockState(q).getBlock() instanceof PumpBlock)) kept.put(q.immutable(), l.getBlockEntity(q).saveWithoutMetadata(l.registryAccess()));
            if (k == 8) { ((CreativePump.Entity) l.getBlockEntity(at(1, 0, 0))).flow(0); } else motor((k == 9 ? at(7, 1, 0) : behind ? end.west() : at(1, 0, 0)).south().west(), 0);
            run(40);
            int still = in(end), full = in(at(0, 0, 0));
            run(80);
            kept.forEach((q, t) -> l.getBlockEntity(q).loadWithComponents(t, l.registryAccess()));
            for (BlockPos q : BlockPos.betweenClosed(O, end)) if (BigPipeBlock.is(l.getBlockState(q))) BigPipes.touch(l, q);
            run(80);
            check.accept("pipes: " + how + " rests with the pump: " + still + " and " + in(end) + ", " + full + " and " + in(at(0, 0, 0)), in(end) == still && in(at(0, 0, 0)) == full);
            clear(14);
        }
        // one pump, a big line with a tank on it and a small pipe that goes on to another: both fill evenly, and what is full does not hold up the other
        tank(at(0, 0, 0), 8000);
        pump(at(1, 0, 0), E, S);
        tank(at(5, 1, 0), 0);
        lay(BIG, at(1, 0, 0), E, E, E, E);
        lay(PIPE, lay(BIG, at(5, 0, 0), E), E, E);
        tank(at(9, 0, 0), 0);
        run(45);
        int one = in(at(5, 1, 0)), two = in(at(9, 0, 0));
        run(80);
        check.accept("pipes: a tank on the big line and one behind small pipes share a pump: " + one + " and " + two + ", in the end " + in(at(5, 1, 0)) + " and " + in(at(9, 0, 0)) + " of 8000", one > 500 && two > 500 && in(at(5, 1, 0)) + in(at(9, 0, 0)) == 8000);
        clear(14);
    }

    private static boolean joined(BlockPos a, BlockPos b) { return BigPipes.at(l, a) instanceof BigPipes.Net n && n == BigPipes.at(l, b); }

    /** Aims at the face and clicks it, so that what goes by the way the player looks comes out as in the game. */
    private static void aim(String item, BlockPos on, Direction face, float pitch) {
        Direction look = face.getOpposite();
        p.setYRot(look.getAxis() == Direction.Axis.Y ? -90 : look.toYRot());
        p.setXRot(look == D ? pitch : look == U ? -pitch : 10);
        p.setYHeadRot(p.getYRot());
        click(item, on, face);
    }
    private static String arms(BlockPos a) {
        StringBuilder t = new StringBuilder();
        for (BlockPos q : BlockPos.betweenClosed(a.offset(-1, 0, -3), a.offset(7, 4, 3))) {
            BlockState s = l.getBlockState(q);
            if (!BigPipeBlock.is(s) && !(s.getBlock() instanceof com.simibubi.create.content.fluids.pipes.FluidPipeBlock)) continue;
            t.append(q.getX() - a.getX()).append(',').append(q.getY() - a.getY()).append(',').append(q.getZ() - a.getZ()).append('=');
            for (Direction d : Direction.values()) if (s.getValue(BigPipeBlock.ARM.get(d))) t.append(d.getName().charAt(0));
            t.append(' ');
        }
        return t.toString();
    }
    /** Point 135: what a player does with a pipe of Create comes out the same with a big one. */
    private static void like(BiConsumer<String, Boolean> check) {
        BlockPos o = at(2, 0, 0);
        java.util.Map<String, java.util.function.Consumer<String>> builds = new java.util.LinkedHashMap<>();
        java.util.function.Consumer<String> floor = i -> { for (BlockPos q : BlockPos.betweenClosed(o.offset(-1, 0, -3), o.offset(7, 0, 3))) set(q.immutable(), Blocks.STONE.defaultBlockState()); };
        java.util.function.Consumer<String> run = i -> { floor.accept(i); aim(i, o, U, 30); for (int x = 0; x < 3; x++) aim(i, o.offset(x, 1, 0), E, 0); };
        builds.put("one on the floor, looking ahead", i -> { floor.accept(i); aim(i, o, U, 30); });
        builds.put("one on the floor, looking down", i -> { floor.accept(i); aim(i, o, U, 80); });
        builds.put("straight run by its end", run::accept);
        builds.put("corner at the end", i -> { run.accept(i); aim(i, o.offset(3, 1, 0), S, 0); });
        builds.put("branch on the side of a middle piece", i -> { run.accept(i); aim(i, o.offset(1, 1, 0), S, 0); });
        builds.put("branch upward", i -> { run.accept(i); aim(i, o.offset(1, 1, 0), U, 60); });
        builds.put("corner, then on round", i -> { run.accept(i); aim(i, o.offset(3, 1, 0), S, 0); aim(i, o.offset(3, 1, 1), S, 0); aim(i, o.offset(3, 1, 2), W, 0); });
        builds.put("up off a tank, then over", i -> { tank(o.above(), 0); aim(i, o.above(), U, 60); aim(i, o.above(2), U, 60); aim(i, o.above(3), N, 0); aim(i, o.offset(0, 3, -1), N, 0); });
        builds.put("up off a tank, onto the open end, then its side", i -> { tank(o.above(), 0); aim(i, o.above(), U, 60); aim(i, o.above(2), E, 0); aim(i, o.offset(1, 2, 0), E, 0); });
        builds.put("up off a block with no port, looking down, then over", i -> { set(o.above(), Blocks.STONE.defaultBlockState()); aim(i, o.above(), U, 70); aim(i, o.above(2), U, 70); aim(i, o.above(3), N, 0); aim(i, o.offset(0, 3, -1), N, 0); });
        builds.put("off the side of a block with no port", i -> { set(o.above(), Blocks.STONE.defaultBlockState()); aim(i, o.above(), E, 0); aim(i, o.offset(1, 1, 0), E, 0); });
        builds.put("off the side of a tank", i -> { tank(o.above(), 0); aim(i, o.above(), E, 0); aim(i, o.offset(1, 1, 0), E, 0); });
        builds.put("into a tank", i -> { floor.accept(i); tank(o.offset(4, 1, 0), 0); aim(i, o, U, 30); for (int x = 0; x < 3; x++) aim(i, o.offset(x, 1, 0), E, 0); });
        builds.put("from both ends, the last one in the middle", i -> { floor.accept(i); tank(o.offset(-1, 1, 0), 0); tank(o.offset(5, 1, 0), 0); aim(i, o.offset(-1, 1, 0), E, 0); aim(i, o.offset(0, 1, 0), E, 0); aim(i, o.offset(5, 1, 0), W, 0); aim(i, o.offset(4, 1, 0), W, 0); aim(i, o.offset(1, 1, 0), E, 0); aim(i, o.offset(2, 1, 0), E, 0); });
        builds.put("from the other side", i -> { floor.accept(i); aim(i, o.offset(3, 0, 0), U, 30); for (int x = 3; x > 0; x--) aim(i, o.offset(x, 1, 0), W, 0); });
        builds.put("broken in the middle", i -> { run.accept(i); l.destroyBlock(o.offset(1, 1, 0), false); });
        builds.put("broken at the corner", i -> { run.accept(i); aim(i, o.offset(3, 1, 0), S, 0); l.destroyBlock(o.offset(3, 1, 0), false); });
        builds.put("branch broken off again", i -> { run.accept(i); aim(i, o.offset(1, 1, 0), S, 0); l.destroyBlock(o.offset(1, 1, 1), false); });
        builds.put("broken and put back", i -> { run.accept(i); l.destroyBlock(o.offset(1, 1, 0), false); aim(i, o.offset(0, 1, 0), E, 0); });
        builds.put("floor beside an end", i -> { run.accept(i); aim(i, o.offset(3, 0, 1), U, 30); });
        builds.put("floor in a gap, looking across", i -> { floor.accept(i); aim(i, o, U, 30); aim(i, o.offset(2, 0, 0), U, 30); p.setYRot(0); aim(i, o.offset(1, 0, 0), U, 30); });
        for (var b : builds.entrySet()) {
            String[] got = new String[2];
            for (int k = 0; k < 2; k++) {
                b.getValue().accept(k == 0 ? PIPE : BIG);
                got[k] = arms(o);
                clear(12);
            }
            check.accept("pipes like Create's: " + b.getKey() + ": Create " + got[0] + "/ big " + got[1], got[0].equals(got[1]));
        }
    }

    /** Whether the pipe there goes on this way; no, if none could be put there. */
    private static boolean arm(BlockPos p, Direction d) { BlockState s = l.getBlockState(p); return s.hasProperty(BigPipeBlock.ARM.get(d)) && s.getValue(BigPipeBlock.ARM.get(d)); }

    /** A registered pipe may be disabled by its mod. Try it between Create tanks without any big pipe first. */
    private static boolean carries(String kind, Direction way) {
        BlockPos from = way == E ? O : O.east(4), to = from.relative(way, 4);
        tank(from, 4000);
        tank(to, 0);
        pump(from.relative(way), way, S);
        lay(kind, to, way.getOpposite(), way.getOpposite());
        boolean placed = l.getBlockState(from.relative(way, 2)).is(block(kind)) && l.getBlockState(from.relative(way, 3)).is(block(kind));
        if (placed) run(120, 5, 2, 2);
        boolean flows = placed && in(to) > 0;
        clear(6);
        return flows;
    }

    /** Point 146: every small pipe joins a big one in one line, whichever was there first, and the liquid gets through. */
    private static void mixed(BiConsumer<String, Boolean> check) {
        boolean control = carries(PIPE, E) && carries(PIPE, W);
        check.accept("pipes: Create's own pipe carries water between the two tanks both ways", control);
        List<String> small = BuiltInRegistries.BLOCK.entrySet().stream().filter(x -> x.getValue() instanceof com.simibubi.create.content.fluids.pipes.FluidPipeBlock).map(x -> x.getKey().location().toString()).sorted().toList();
        String[] orders = {"big laid first, small clicked on its end", "small first, big clicked on its end", "both on the floor, big last", "both on the floor, small last"};
        for (String kind : small) {
            if (control && !kind.equals(PIPE) && !kind.equals(STEEL) && !carries(kind, E) && !carries(kind, W)) {
                dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] SKIP pipes: {} could not be placed or passed no water between Create tanks in either direction", kind);
                continue;
            }
            StringBuilder no = new StringBuilder();
            for (int k = 0; k < 4; k++) {
                for (int x = 0; x <= 7; x++) set(at(x, 0, 0), Blocks.STONE.defaultBlockState());
                // tank, small x2, big x3, then the tank: 1 to 3 are one kind, 4 to 6 the other
                if (k == 0) { tank(at(7, 1, 0), 0); lay(BIG, at(7, 1, 0), W, W, W); lay(kind, at(4, 1, 0), W, W); tank(at(1, 1, 0), 0); }
                else if (k == 1) { tank(at(1, 1, 0), 0); lay(kind, at(1, 1, 0), E, E); lay(BIG, at(3, 1, 0), E, E, E); tank(at(7, 1, 0), 0); }
                else {
                    tank(at(1, 1, 0), 0);
                    tank(at(7, 1, 0), 0);
                    for (int i = 0; i < 2; i++) if (i == 0 == (k == 2)) { aim(kind, at(2, 0, 0), U, 30); aim(kind, at(3, 0, 0), U, 30); } else for (int x = 6; x >= 4; x--) aim(BIG, at(x, 0, 0), U, 30);
                }
                boolean joined = arm(at(3, 1, 0), E) && arm(at(4, 1, 0), W);
                StringBuilder got = new StringBuilder();
                for (boolean back : new boolean[]{false, true}) { // the pump on the small side, then on the big side; each way
                    BlockPos from = back ? at(7, 1, 0) : at(1, 1, 0), to = back ? at(1, 1, 0) : at(7, 1, 0);
                    for (boolean near : new boolean[]{true, false}) {
                        BlockPos q = near == back ? at(6, 1, 0) : at(2, 1, 0);
                        BlockState was = l.getBlockState(q);
                        level(from).drain(8000, IFluidHandler.FluidAction.EXECUTE);
                        level(to).drain(8000, IFluidHandler.FluidAction.EXECUTE);
                        level(from).fill(Job.of("minecraft:water", 4000), IFluidHandler.FluidAction.EXECUTE);
                        pump(q, back ? W : E, S);
                        run(120);
                        got.append(in(to)).append(' ');
                        if (in(to) < 3000) joined = false;
                        set(q.south().relative(back ? W : E, back ? 1 : -1), Blocks.AIR.defaultBlockState());
                        set(q.south(), Blocks.AIR.defaultBlockState());
                        set(q.south().east(), Blocks.AIR.defaultBlockState());
                        set(q.south().west(), Blocks.AIR.defaultBlockState());
                        l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
                        click(was.getBlock() instanceof BigPipeBlock ? BIG : kind, q.below(), U);
                        run(10);
                    }
                }
                if (!joined) no.append(orders[k]).append(' ').append(arms(at(1, 0, 0))).append(got).append("; ");
                clear(12);
            }
            check.accept("pipes: " + kind + " and a big pipe in one line " + no, no.isEmpty());
            // a small pipe clicked into the side of a big one, and a big one against the side of a small one
            tank(at(0, 0, 0), 0);
            lay(BIG, at(0, 0, 0), E, E, E);
            lay(kind, at(2, 0, 0), S, S);
            tank(at(2, 0, 3), 0);
            boolean t1 = arm(at(2, 0, 0), S) && arm(at(2, 0, 1), N);
            tank(at(8, 0, 0), 0);
            lay(kind, at(8, 0, 0), E, E, E);
            lay(BIG, at(10, 0, 0), S, S);
            boolean t2 = arm(at(10, 0, 0), S) && arm(at(10, 0, 1), N);
            check.accept("pipes: " + kind + " into the side of a big pipe " + t1 + ", a big one into its side " + t2, t1 && t2);
            clear(14);
        }
    }

    /** Point 100: the end of one line lies on the end of another and neither was clicked with the other. */
    private static void corners(BiConsumer<String, Boolean> check) {
        // as it was: from the pump along to the corner, and from the tank to the same corner one higher; then the other way round
        for (boolean tankFirst : new boolean[]{false, true}) {
            tank(at(6, 0, 4), 8000);
            tank(at(2, 1, 0), 0);
            pump(at(6, 0, 3), N, E);
            for (int i = 0; i < 2; i++) if (i == 0 == tankFirst) lay(BIG, at(2, 1, 0), E, E, E, E); else lay(BIG, at(6, 0, 3), N, N, N);
            boolean one = joined(at(6, 0, 0), at(6, 1, 0));
            run(150);
            check.accept("pipes: two lines whose ends lie on each other are one, laid " + (tankFirst ? "from the tank" : "from the pump") + " first: " + one + ", " + in(at(2, 1, 0)), one && in(at(2, 1, 0)) == 8000);
            clear(10);
        }
        StringBuilder no = new StringBuilder();
        for (Direction side : Direction.values()) for (Direction a : Direction.values()) for (Direction b : Direction.values()) {
            if (a.getAxis() == side.getAxis() || b.getAxis() == side.getAxis() || a == b) continue;
            BlockPos m = at(6, 3, 3), o = m.relative(side);
            // two lines that come from a and from b
            set(m.relative(a, 3), Blocks.STONE.defaultBlockState());
            set(o.relative(b, 3), Blocks.STONE.defaultBlockState());
            lay(BIG, m.relative(a, 3), a.getOpposite(), a.getOpposite(), a.getOpposite());
            lay(BIG, o.relative(b, 3), b.getOpposite(), b.getOpposite(), b.getOpposite());
            if (!joined(m, o) || BigPipes.at(l, m).size() != 6) no.append(side).append(' ').append(a).append(' ').append(b).append("  ");
            clear(12);
        }
        check.accept("pipes: ends of big lines that touch join in every direction " + no, no.isEmpty());
        // two finished lines side by side stay two, the wrench on the seam makes them one and takes them apart again
        set(at(0, 0, 0), Blocks.STONE.defaultBlockState());
        set(at(0, 0, 1), Blocks.STONE.defaultBlockState());
        for (int z = 0; z < 2; z++) lay(BIG, at(0, 0, z), E, E, E, E);
        boolean two = !joined(at(4, 0, 0), at(4, 0, 1));
        wrench(at(2, 0, 0), U, 0, 0, 0.42);
        boolean one = joined(at(4, 0, 0), at(4, 0, 1)) && !l.getBlockState(at(2, 0, 0)).getValue(BigPipeBlock.GLASS);
        wrench(at(2, 0, 0), U, 0, 0, 0.42);
        check.accept("pipes: lines side by side stay two until the wrench clicks the seam: " + two + one, two && one);
        clear(10);
        // a side that was cut takes no small pipe, put on again it does
        lay(BIG, at(0, 0, 0), E, E, E);
        set(at(2, 1, 0), block(PIPE).defaultBlockState());
        boolean on = arm(at(2, 0, 0), U);
        wrench(at(2, 0, 0), N, 0, 0.42, 0);
        boolean off = !arm(at(2, 0, 0), U) && l.getCapability(Capabilities.FluidHandler.BLOCK, at(2, 0, 0), U) == null;
        check.accept("pipes: a side cut off by wrench is shut for small pipes too: " + on + off, on && off);
        clear(10);
    }

    /** The machine a pump draws from says its handler is a new one, as after a restart when its chunk comes later than that of the pump. */
    private static void again(BiConsumer<String, Boolean> check) {
        for (int x = 0; x <= 8; x++) set(at(x, 0, 0), Blocks.STONE.defaultBlockState());
        tank(at(0, 1, 0), 8000);
        pump(at(1, 1, 0), E, S);
        lay(BIG, at(1, 1, 0), E, E, E);
        tank(at(5, 1, 0), 0);
        run(20);
        int before = in(at(5, 1, 0));
        l.invalidateCapabilities(at(0, 1, 0));
        run(3);
        level(at(0, 1, 0)).fill(Job.of("minecraft:water", 8000), IFluidHandler.FluidAction.EXECUTE);
        l.invalidateCapabilities(at(0, 1, 0));
        int then = in(at(5, 1, 0));
        run(40);
        check.accept("pipes: a pump goes on when the machine it draws from has loaded anew: " + before + ", " + then + ", " + in(at(5, 1, 0)), before > 0 && in(at(5, 1, 0)) > then);
        clear(10);
    }

    /** A big pipe is a pipe of Create at its ends: no word about them, what is pumped there runs out, and a pump draws there. */
    private static void open(BiConsumer<String, Boolean> check) {
        dev.trey.tfmgpetro.leak.Leaks.testClear(l);
        for (int x = 0; x <= 8; x++) set(at(x, 0, 0), Blocks.STONE.defaultBlockState());
        tank(at(0, 1, 0), 4000);
        pump(at(1, 1, 0), E, S);
        lay(BIG, at(1, 1, 0), E, E, E);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var said = p.gameMode.useItemOn(p, l, ItemStack.EMPTY, InteractionHand.MAIN_HAND, new BlockHitResult(at(4, 1, 0).getCenter().relative(U, 0.5), U, at(4, 1, 0), false));
        check.accept("pipes: an empty hand on a big pipe does nothing: " + said, said == net.minecraft.world.InteractionResult.PASS);
        run(100);
        int left = in(at(0, 1, 0)), spills = dev.trey.tfmgpetro.leak.Leaks.testCount(l);
        double lies = dev.trey.tfmgpetro.leak.Leaks.testAll(l).stream().mapToDouble(x -> x.amount()).sum();
        check.accept("pipes: an open end runs out what is pumped to it: " + left + " left, " + spills + " leak, " + (int) lies + " mB on the ground", left < 1000 && spills == 1 && lies > 1000 && l.getBlockState(at(5, 1, 0)).isAir());
        dev.trey.tfmgpetro.leak.Leaks.testClear(l);
        // with something against it, nothing runs out
        level(at(0, 1, 0)).fill(Job.of("minecraft:water", 4000), IFluidHandler.FluidAction.EXECUTE);
        set(at(5, 1, 0), Blocks.STONE.defaultBlockState());
        run(60);
        check.accept("pipes: a block against the end shuts it: " + in(at(0, 1, 0)), in(at(0, 1, 0)) == 4000 && dev.trey.tfmgpetro.leak.Leaks.testCount(l) == 0);
        clear(10);
        // drawing: the open end stands in water
        for (int x = 0; x <= 8; x++) set(at(x, 0, 0), Blocks.STONE.defaultBlockState());
        tank(at(0, 1, 0), 0);
        pump(at(1, 1, 0), W, S);
        lay(BIG, at(1, 1, 0), E, E, E);
        for (Direction d : new Direction[]{N, S, E}) set(at(5, 1, 0).relative(d), Blocks.STONE.defaultBlockState());
        set(at(5, 1, 0), Blocks.WATER.defaultBlockState());
        run(100);
        check.accept("pipes: a pump draws up water that stands before an open end: " + in(at(0, 1, 0)), in(at(0, 1, 0)) >= 1000);
        clear(10);
        dev.trey.tfmgpetro.leak.Leaks.testClear(l);
    }

    /** Side by side: what joins and what does not, and the wrench. */
    private static void side(BiConsumer<String, Boolean> check) {
        for (int z = 0; z < 3; z++) set(at(0, 0, z), Blocks.STONE.defaultBlockState());
        for (int z : new int[]{0, 2}) lay(BIG, at(0, 0, z), E, E, E, E);
        lay(BIG, at(0, 0, 1), E, E, E, E); // the middle one, between the two
        check.accept("pipes: a line laid between two others joins neither", arm(at(3, 0, 1), E) && !joined(at(3, 0, 0), at(3, 0, 1)) && !joined(at(3, 0, 1), at(3, 0, 2)));
        clear(10);
        // a line that runs into the side of another
        set(at(0, 0, 3), Blocks.STONE.defaultBlockState());
        lay(BIG, at(0, 0, 3), E, E, E, E, E);
        set(at(3, 0, 0), Blocks.STONE.defaultBlockState());
        lay(BIG, at(3, 0, 0), S);
        boolean apart = !joined(at(3, 0, 1), at(3, 0, 3));
        lay(BIG, at(3, 0, 1), S);
        boolean into = arm(at(3, 0, 3), N) && joined(at(3, 0, 2), at(3, 0, 3));
        check.accept("pipes: an end one short of a line stays apart, run into its side it joins: " + apart + into, apart && into);
        wrench(at(3, 0, 2), U, 0, 0, 0.42);
        boolean parted = !joined(at(3, 0, 2), at(3, 0, 3)) && !l.getBlockState(at(3, 0, 2)).getValue(BigPipeBlock.GLASS);
        wrench(at(3, 0, 2), U, 0, 0, 0.42);
        check.accept("pipes: the wrench on that seam parts them and joins them again: " + parted, parted && joined(at(3, 0, 2), at(3, 0, 3)));
        clear(10);
        dev.trey.tfmgpetro.leak.Leaks.testClear(l);
    }

    /** The small pipes that are no plain pipe: a window, a casing, the smart pipe and the valve, between two big pipes, both ways. */
    private static void others(BiConsumer<String, Boolean> check) {
        for (String kind : new String[]{"create:glass_fluid_pipe", "create:encased_fluid_pipe", "create:smart_fluid_pipe", "create:fluid_valve"}) {
            StringBuilder got = new StringBuilder();
            boolean all = true;
            for (boolean back : new boolean[]{false, true}) {
                tank(at(0, 0, 0), back ? 0 : 8000);
                tank(at(8, 0, 0), back ? 8000 : 0);
                pump(at(1, 0, 0), E, S);
                if (back) set(at(1, 0, 0), l.getBlockState(at(1, 0, 0)).setValue(PumpBlock.FACING, W));
                lay(BIG, at(1, 0, 0), E, E);
                BlockState mid = block(kind).defaultBlockState();
                if (mid.hasProperty(com.simibubi.create.content.fluids.pipes.GlassFluidPipeBlock.AXIS)) mid = mid.setValue(com.simibubi.create.content.fluids.pipes.GlassFluidPipeBlock.AXIS, Direction.Axis.X);
                if (kind.endsWith("encased_fluid_pipe")) mid = mid.setValue(PipeBlock.WEST, true).setValue(PipeBlock.EAST, true).setValue(PipeBlock.NORTH, false).setValue(PipeBlock.SOUTH, false).setValue(PipeBlock.UP, false).setValue(PipeBlock.DOWN, false);
                if (kind.endsWith("smart_fluid_pipe")) mid = mid.setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(BlockStateProperties.HORIZONTAL_FACING, E);
                set(at(4, 0, 0), kind.endsWith("fluid_valve") ? block(kind).defaultBlockState().setValue(BlockStateProperties.FACING, U).setValue(com.simibubi.create.content.fluids.pipes.valve.FluidValveBlock.ENABLED, true).setValue(com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, false) : mid);
                lay(BIG, at(8, 0, 0), W, W, W);
                if (kind.endsWith("fluid_valve")) { // a shaft turns it open
                    set(at(4, 0, 1), block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, N));
                    motor(at(4, 0, 1), 256);
                    run(60);
                    if (!l.getBlockState(at(4, 0, 0)).getValue(com.simibubi.create.content.fluids.pipes.valve.FluidValveBlock.ENABLED)) motor(at(4, 0, 1), -256);
                }
                run(150);
                int there = in(at(back ? 0 : 8, 0, 0));
                got.append(there).append(' ');
                all &= there > 3000;
                clear(12);
            }
            check.accept("pipes: " + kind + " between big pipes carries both ways: " + got + arms(at(1, 0, 0)), all);
        }
    }

    /** Point 108: the creative pump reaches through any line and its flow can be set. */
    private static void far(BiConsumer<String, Boolean> check) {
        tank(at(0, 0, 0), 8000);
        set(at(1, 0, 0), block(CREATIVE).defaultBlockState().setValue(PumpBlock.FACING, E));
        CreativePump.Entity c = (CreativePump.Entity) l.getBlockEntity(at(1, 0, 0));
        for (int x = 2; x < 60; x++) click(PIPE, at(x - 1, 0, 0), E);
        tank(at(60, 0, 0), 0);
        run(130, 62, 1, 1);
        int long_ = Reach.length(l, at(1, 0, 0), E), there = in(at(60, 0, 0));
        level(at(60, 0, 0)).drain(8000, IFluidHandler.FluidAction.EXECUTE);
        level(at(0, 0, 0)).fill(Job.of("minecraft:water", 8000), IFluidHandler.FluidAction.EXECUTE);
        c.flow(10);
        run(900, 62, 1, 1); // slow fluid takes its time through empty pipes, as in Create
        int before = in(at(60, 0, 0));
        run(100, 62, 1, 1);
        int slow = in(at(60, 0, 0)) - before;
        if (there != 8000 || slow != 100) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] far: speed {} {}", c.getSpeed(), pressures(l, at(0, 0, 0), at(60, 0, 0)));
        check.accept("pipes: the creative pump reaches through " + long_ + " pipes, " + there + " there, set to 10 it brings " + slow + " in 100 ticks", long_ == 58 && there == 8000 && slow == 1000);
        var tag = c.saveWithoutMetadata(l.registryAccess());
        boolean kept = tag.getInt("ScrollValue") == 10;
        tag.remove("ScrollValue");
        c.loadWithComponents(tag, l.registryAccess());
        check.accept("pipes: its setting is kept, an old one still gives 512: " + kept + " " + c.flow(), kept && c.flow() == 512);
        clear(62);
    }

    private PipeSelfTest() {}
}
