package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.LargeTanks;
import dev.trey.tfmgpetro.tank.TankBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.function.BiConsumer;

public final class PipelineSelfTest {
    /** Terminal, pipes and pumps in a straight line to the east, the way a player would leave them. Returns the far terminal. */
    public static BlockPos build(ServerLevel level, BlockPos start, int length, int pumpEvery) {
        level.setBlock(start, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        BlockPos p = start.east();
        for (int i = 1, sincePump = pumpEvery - 3; i <= length; i++, sincePump++) {
            if (sincePump >= pumpEvery && i + 3 < length) {
                BigPumps.testPlace(level, p.east(), Direction.EAST);
                p = p.east(3);
                i += 2;
                sincePump = 0;
                continue;
            }
            level.setBlock(p, Pipelines.PIPE.get().defaultBlockState(), Block.UPDATE_ALL);
            PipelineBlock.connect(level, p, Direction.WEST);
            p = p.east();
        }
        level.setBlock(p, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        return p;
    }

    private static void spin(ServerLevel level, PipelineData.Line line, float speed) {
        for (long p : line.pumps) if (level.getBlockEntity(BlockPos.of(p)) instanceof BigPumpBlockEntity b) b.setSpeed(speed);
    }

    private static LargeTankBlockEntity tank(ServerLevel level, BlockPos corner, String fluid, int percent) {
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(4, 4, 4))) level.setBlock(p, LargeTanks.TANK.get().defaultBlockState(), 18);
        TankBuilder.of(level).endOfTick();
        LargeTankBlockEntity t = TankBuilder.find(level, corner);
        if (percent > 0) t.fill(new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(fluid)), t.getTankCapacity(0) / 100 * percent), FluidAction.EXECUTE);
        return t;
    }

    private static long all(PipelineData.Line l, LargeTankBlockEntity a, LargeTankBlockEntity b) {
        return (long) a.fluid().getAmount() + b.fluid().getAmount() + l.atStart + l.atEnd + l.inPipe();
    }

    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        PipelineData.testing = true;
        PipelineData data = PipelineData.of(level);
        BlockPos start = new BlockPos(600, 70, 100);
        int length = 3000;
        long t0 = System.nanoTime();
        BlockPos end = build(level, start, length, 450);
        TfmgPetro.LOG.info("[tfmgpetro selftest] pipeline: laid {} blocks in {} ms", length, (System.nanoTime() - t0) / 1_000_000);
        LargeTankBlockEntity from = tank(level, start.offset(-5, 0, -2), "tfmg:crude_oil", 100), to = tank(level, end.offset(1, 0, -2), "", 0);
        long now = 0;
        data.step(level, now);
        PipelineData.Line line = data.line(start);
        check.accept("pipeline: found as one line of " + (line == null ? "nothing" : line.length + " blocks with " + line.pumps.size() + " pumps"),
                line != null && line.whole && line == data.line(end) && line.length == length && line.pumps.size() == 7);
        if (line == null) return;
        long total = all(line, from, to);
        for (int i = 0; i < 5; i++) data.step(level, now += 20);
        check.accept("pipeline: stands still without power", line.inPipe() == 0);
        spin(level, line, 128);
        for (int i = 0; i < 60; i++) data.step(level, now += 20);
        int early = to.fluid().getAmount(), rate = line.moved;
        for (int i = 0; i < 30; i++) data.step(level, now += 20);
        check.accept("pipeline: oil takes about " + length / 40 + " s, then arrives at " + rate / 20 + " mB per tick, none lost", early == 0
                && to.fluid().getAmount() > 0 && rate == 512 * 20 && all(line, from, to) == total);

        // a hole in the middle
        BlockPos hole = start.east(1500);
        while (!(level.getBlockState(hole).getBlock() instanceof PipelineBlock)) hole = hole.east();
        level.setBlock(hole, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        int inside = line.inPipe(), there = to.fluid().getAmount() + line.atEnd;
        for (int i = 0; i < 30; i++) data.step(level, now += 20);
        check.accept("pipeline: stops when broken and keeps the " + inside / 1000 + " buckets in it", !line.whole && line.inPipe() == inside && to.fluid().getAmount() + line.atEnd == there);
        level.setBlock(hole, Pipelines.PIPE.get().defaultBlockState(), Block.UPDATE_ALL);
        PipelineBlock.connect(level, hole, Direction.WEST);
        for (int i = 0; i < 30; i++) data.step(level, now += 20);
        check.accept("pipeline: runs on after the repair, none lost", line.whole && line == data.line(start) && to.fluid().getAmount() > there && all(line, from, to) == total);

        // one weak pump, then one missing
        if (level.getBlockEntity(BlockPos.of(line.pumps.get(3))) instanceof BigPumpBlockEntity b) b.setSpeed(32);
        data.step(level, now += 20);
        check.accept("pipeline: the slowest pump sets the flow", data.flow(level, line) == 128);
        spin(level, line, 128);
        int needed = line.pumpsNeeded();
        line.pumps = line.pumps.subList(0, needed - 1);
        check.accept("pipeline: " + length + " blocks need " + needed + " pumps, one less gives nothing", needed == 6 && data.flow(level, line) == 0);

        CompoundTag saved = data.save(new CompoundTag(), level.registryAccess());
        PipelineData copy = PipelineData.load(saved, level.registryAccess());
        copy.step(level, now += 20);
        PipelineData.Line again = copy.line(start);
        check.accept("pipeline: survives saving with its oil", again != null && again.whole && again.length == length && again.pumps.size() == 7
                && Math.abs(again.inPipe() - line.inPipe()) <= 2 * 512 * 20);

        spin(level, line, 128);
        long t = System.nanoTime();
        for (int i = 0; i < 2000; i++) copy.step(level, now += 20);
        TfmgPetro.LOG.info("[tfmgpetro selftest] pipeline: {} us per second of game time for this line", String.format("%.1f", (System.nanoTime() - t) / 2e6));

        // corners, dye and a wrong way round
        BlockPos c = new BlockPos(600, 75, 130);
        for (BlockPos p : new BlockPos[]{c, c.east(), c.east(2)}) { level.setBlock(p, Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, p, Direction.WEST); }
        level.setBlock(c.offset(2, 1, 0), Pipelines.PIPE.get().defaultBlockState(), 3);
        PipelineBlock.connect(level, c.offset(2, 1, 0), Direction.DOWN);
        var corner = level.getBlockState(c.east(2));
        check.accept("pipeline: bends upwards and has no branches", corner.getValue(PipeBlock.WEST) && corner.getValue(PipeBlock.UP) && !corner.getValue(PipeBlock.EAST)
                && !data.canJoin(c.east(2)) && data.canJoin(c.offset(2, 1, 0)));
        for (int i = 0; i <= length + 1; i++) level.setBlock(start.east(i), Blocks.AIR.defaultBlockState(), 18);
        for (BlockPos p : BlockPos.betweenClosed(c, c.offset(2, 1, 0))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        for (BlockPos p : BlockPos.betweenClosed(start.offset(-5, 0, -2), start.offset(-1, 4, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        for (BlockPos p : BlockPos.betweenClosed(end.offset(1, 0, -2), end.offset(5, 4, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        TankBuilder.of(level).endOfTick();
        data.step(level, now += 20);
        check.accept("pipeline: nothing left after tearing it down", data.line(start) == null && data.line(end) == null && !data.isPipe(start.east(5)));
    }

    /** Screenshot test only. */
    public static void command(ServerLevel level, String[] a) {
        if (a[0].equals("@line-state")) {
            BlockPos start = new BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4]));
            PipelineData.Line l = PipelineData.of(level).line(start);
            if (l == null) { TfmgPetro.LOG.info("[shots] pumps {}: no line", a[1]); return; }
            StringBuilder loaded = new StringBuilder();
            for (long p : l.pumps) loaded.append(level.isLoaded(BlockPos.of(p)) ? 'L' : '-');
            TfmgPetro.LOG.info("[shots] pumps {}: flow {}, at start {}, in pipe {}, arrived {}, start loaded {}, pumps loaded {}, end loaded {}, chunks {}", a[1],
                    PipelineData.of(level).flow(level, l), l.atStart, l.inPipe(), l.atEnd, level.isLoaded(start), loaded, level.isLoaded(BlockPos.of(l.end)), level.getChunkSource().getLoadedChunksCount());
            return;
        }
        BlockPos p = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
        if (a[0].equals("@bend")) {
            BlockPos[] way = {p, p.east(), p.east(2), p.east(3), p.offset(3, 1, 0), p.offset(3, 2, 0), p.offset(3, 2, 1), p.offset(3, 2, 2)};
            for (int i = 0; i < way.length; i++) {
                level.setBlock(way[i], Pipelines.PIPE.get().defaultBlockState().setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 5), 3);
                BlockPos back = i == 0 ? way[0].west() : way[i - 1];
                PipelineBlock.connect(level, way[i], Direction.fromDelta(back.getX() - way[i].getX(), back.getY() - way[i].getY(), back.getZ() - way[i].getZ()));
            }
            return;
        }
        build(level, p, Integer.parseInt(a[4]), Integer.parseInt(a[5]));
        PipelineData data = PipelineData.of(level);
        data.step(level, 0);
        TfmgPetro.LOG.info("[shots] pumps built: {} blocks, pumps at {}", data.line(p).length, data.line(p).pumps.stream().map(BlockPos::of).map(BlockPos::toShortString).toList());
        var motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")).defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.SOUTH);
        for (long pump : data.line(p).pumps) {
            BlockPos at = BlockPos.of(pump).north(2);
            level.setBlock(at, motor, 3);
            CompoundTag t = level.getBlockEntity(at).saveWithFullMetadata(level.registryAccess());
            t.putInt("ScrollValue", 128);
            level.getBlockEntity(at).loadWithComponents(t, level.registryAccess());
        }
    }

    private PipelineSelfTest() {}
}
