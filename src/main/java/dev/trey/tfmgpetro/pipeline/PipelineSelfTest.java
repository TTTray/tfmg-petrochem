package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.Config;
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
    /** Terminal, pipes and pumps in a straight line to the east, the way a player would leave them, and the terminals right at their tanks as before 0.8.61. Returns the far terminal. */
    public static BlockPos build(ServerLevel level, BlockPos start, int length, int pumpEvery) {
        BlockPos end = lay(level, start, length, pumpEvery);
        PipelineData.of(level).makeOld(start);
        PipelineData.of(level).makeOld(end);
        return end;
    }

    static BlockPos lay(ServerLevel level, BlockPos start, int length, int pumpEvery) {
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

    static void spin(ServerLevel level, PipelineData.Line line, float speed) {
        for (long p : line.pumps) if (level.getBlockEntity(BlockPos.of(p)) instanceof BigPumpBlockEntity b) b.setSpeed(speed);
    }

    /** For scenes of other parts: a sorting valve with its fluids. */
    public static void sorter(ServerLevel level, BlockPos p, Direction d, String... fluids) {
        level.setBlock(p, Pipelines.SORTER.get().defaultBlockState().setValue(SorterBlock.FACING, d), 3);
        for (int i = 0; i < fluids.length; i++) if (!fluids[i].isEmpty()) ((SorterBlockEntity) level.getBlockEntity(p)).filter(i, new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(fluids[i])), 1));
    }

    public static LargeTankBlockEntity testTank(ServerLevel level, BlockPos corner) { return tank(level, corner, "minecraft:water", 0); }
    public static void sceneTank(ServerLevel level, BlockPos corner, String fluid, int percent) { tank(level, corner, fluid, percent); }

    static LargeTankBlockEntity tank(ServerLevel level, BlockPos corner, String fluid, int percent) {
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(4, 4, 4))) level.setBlock(p, LargeTanks.TANK.get().defaultBlockState(), 18);
        TankBuilder.of(level).endOfTick();
        LargeTankBlockEntity t = TankBuilder.find(level, corner);
        if (percent > 0) t.fill(new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(fluid)), t.getTankCapacity(0) / 100 * percent), FluidAction.EXECUTE);
        return t;
    }

    static long all(PipelineData.Line l, LargeTankBlockEntity a, LargeTankBlockEntity b) {
        return (long) a.fluid().getAmount() + b.fluid().getAmount() + l.atStart + l.atEnd + l.inPipe();
    }

    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        PipelineData.testing = true;
        Config.pipelineLosses(false);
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
        check.accept("pipeline: " + length + " blocks need " + needed + " pumps, one less is slower, not nothing: " + data.flow(level, line), needed == 6 && data.flow(level, line) == 512 * 5 * 500 / 3000 && data.slower(level, line) == 500);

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

        large(level, check);
        likeCreate(level, data, check);
        clicks(level, data, check);
        taken(level, data, check);
        supports(level, check);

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
        FeedSelfTest.run(level, check);
        Config.pipelineLosses(null);
    }

    /** Single pipes behave like Create's: one where you click, open at both ends, joined to whatever free end is there. */
    private static void likeCreate(ServerLevel level, PipelineData data, BiConsumer<String, Boolean> check) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos o = new BlockPos(400, 80, 200);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-4, -1, -4), o.offset(10, 6, 10))) level.setBlock(p, p.getY() == 79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
        player.setPos(o.getX() - 2.5, 80, o.getZ() + 0.5);
        player.setYRot(-90);
        player.setXRot(30);
        java.util.function.Function<BlockPos, String> sides = p -> {
            var s = level.getBlockState(p);
            StringBuilder b = new StringBuilder();
            if (s.getBlock() instanceof PipelineBlock) for (Direction d : Direction.values()) if (s.getValue(PipelineBlock.side(d))) b.append(d.getName().charAt(0));
            return b.toString();
        };
        var pipe = new net.minecraft.world.item.ItemStack(Pipelines.PIPE_ITEM.get(), 64);
        click(player, level, o.below(), Direction.UP, pipe, false);
        check.accept("like create: the first pipe lies the way you look, open at both ends: " + sides.apply(o), sides.apply(o).equals("we") && pipe.getCount() == 63);
        click(player, level, o, Direction.EAST, pipe, false);
        click(player, level, o.east(), Direction.EAST, pipe, false);
        check.accept("like create: a click adds one pipe, right there", data.joined(o, o.east()) && data.joined(o.east(), o.east(2)) && !data.isPipe(o.east(3)) && pipe.getCount() == 61 && sides.apply(o.east(2)).equals("we"));
        click(player, level, o.offset(2, -1, 1), Direction.UP, pipe, false); // on the ground beside the end
        check.accept("like create: placed on the ground next to an end it makes the bend by itself: " + sides.apply(o.east(2)) + " " + sides.apply(o.offset(2, 0, 1)), sides.apply(o.east(2)).equals("sw") && sides.apply(o.offset(2, 0, 1)).equals("ns"));
        // two loose ends and the piece between them
        click(player, level, o.offset(2, -1, 3), Direction.UP, pipe, false);
        click(player, level, o.offset(2, -1, 2), Direction.UP, pipe, false);
        check.accept("like create: the missing piece joins both sides", data.joined(o.offset(2, 0, 1), o.offset(2, 0, 2)) && data.joined(o.offset(2, 0, 2), o.offset(2, 0, 3)));
        // dye: all of it with one, whatever colour it was; sneaking does one pipe
        level.setBlock(o.east(), level.getBlockState(o.east()).setValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR, 5), 3);
        var dye = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.RED_DYE, 3);
        click(player, level, o, Direction.UP, dye, false);
        java.util.function.IntPredicate all = c -> java.util.stream.Stream.of(o, o.east(), o.east(2), o.offset(2, 0, 1), o.offset(2, 0, 2), o.offset(2, 0, 3)).allMatch(p -> level.getBlockState(p).getValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR) == c);
        check.accept("like create: one dye does the whole section, also what had another colour", all.test(15) && dye.getCount() == 2);
        // out of sight: painted when it loads
        BlockPos far = new BlockPos(9000, 80, 9000);
        data.add(far);
        data.paint(level, far, 4);
        PipelineData copy = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        level.getChunk(far);
        level.setBlock(far, Pipelines.PIPE.get().defaultBlockState(), 18);
        copy.step(level, 4_000_000);
        check.accept("like create: a pipe in an unloaded chunk is dyed once it loads", level.getBlockState(far).getValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR) == 4);
        data.remove(far);
        level.setBlock(far, Blocks.AIR.defaultBlockState(), 18);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-4, -1, -4), o.offset(10, 6, 10))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        player.getInventory().clearContent();
    }

    /** One large pump does the work of three. */
    private static void large(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(100, 80, 330);
        level.setBlock(o, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 3);
        for (int x = 1; x <= 1400; x++) {
            if (x == 10) { BigPumps.testPlace(dev.trey.tfmgpetro.pump.PumpKind.LARGE, level, o.east(12), Direction.EAST); x = 14; continue; }
            level.setBlock(o.east(x), Pipelines.PIPE.get().defaultBlockState(), 18);
            PipelineBlock.connect(level, o.east(x), Direction.WEST);
        }
        level.setBlock(o.east(1401), Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.WEST), 3);
        PipelineData data = PipelineData.of(level);
        data.settle(level);
        PipelineData.Line l = data.line(o);
        if (level.getBlockEntity(o.east(12)) instanceof BigPumpBlockEntity b) b.setSpeed(256);
        int flow = l == null ? -1 : data.flow(level, l);
        check.accept("pipeline: one large pump pushes 1400 blocks, " + flow + " mB per tick", l != null && l.whole && l.length == 1400 && l.pumps.size() == 1 && flow == 3072);
        if (l != null) {
            long now = 1_000_000;
            int arrived = 0;
            for (int i = 0; i < 120; i++) {
                l.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 200_000), true);
                l.move(now += 20, flow);
                int n = l.drain(200_000, true).getAmount();
                if (i >= 100) arrived += n;
            }
            check.accept("pipeline: the pipe lets all of it through, " + arrived / 400 + " mB per tick arrive", arrived / 400 == 3072);
            // instruments along the line, on top and at the side
            BlockPos[] on = {o.east(5), o.east(20), o.east(700), o.east(1395)};
            int[] bar = new int[4], signal = new int[4];
            String flowText = "";
            for (int i = 0; i < 4; i++) {
                BlockPos p = i % 2 == 0 ? on[i].above() : on[i].north();
                for (int k = 0; k < 2; k++) { // both kinds in the same place
                    var b = k == 0 ? dev.trey.tfmgpetro.plant.Instruments.PRESSURE.get().defaultBlockState() : dev.trey.tfmgpetro.plant.Instruments.FLOW.get().defaultBlockState();
                    level.setBlock(p, i % 2 == 0 ? b : b.setValue(dev.trey.tfmgpetro.plant.InstrumentBlock.WALL, true), 18);
                    if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.plant.InstrumentBlockEntity at)) continue;
                    dev.trey.tfmgpetro.plant.InstrumentTest.look(level, at);
                    if (k == 0) { bar[i] = Math.round(at.pressure() * 80); signal[i] = level.getBlockState(p).getAnalogOutputSignal(level, p); }
                    else flowText += at.flow() + " ";
                }
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
            }
            check.accept("instruments: flow " + flowText + "mB per tick everywhere, pressure falls behind the pump: " + java.util.Arrays.toString(bar) + " bar, comparator " + java.util.Arrays.toString(signal),
                    flowText.equals("3072 3072 3072 3072 ") && bar[0] < 10 && bar[1] > 75 && bar[1] > bar[2] && bar[2] > bar[3] && bar[3] > 5 && signal[1] == 15 && signal[3] < 6);
            // a tap in the middle: takes its share, everything is accounted for
            BlockPos at = o.east(700).north();
            level.setBlock(at, Pipelines.TAP.get().defaultBlockState().setValue(TapBlock.FACING, Direction.NORTH), 3);
            if (level.getBlockEntity(at) instanceof TapBlockEntity tap) {
                tap.dial(500);
                long in = 0, end = 0, off = 0, was = l.atStart + (long) l.inPipe() + l.atEnd;
                int flowEnd = 0;
                for (int i = 0; i < 160; i++) {
                    in += l.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 200_000), true);
                    now += 20;
                    if (data.clock < now) data.clock = now;
                    l.move(data.clock, flow);
                    tap.step(level);
                    int out = tap.tank.drain(1_000_000, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).getAmount();
                    off += out;
                    int n = l.drain(200_000, true).getAmount();
                    end += n;
                    if (i >= 140) flowEnd += n;
                }
                long is = l.atStart + (long) l.inPipe() + l.atEnd;
                check.accept("tap: takes " + tap.taken() + " mB per tick, " + flowEnd / 400 + " go on, nothing lost", tap.taken() == 500 && flowEnd / 400 == 2572 && was + in == is + end + off);
                level.setBlock(at.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                l.move(data.clock = now += 20, flow);
                tap.step(level);
                check.accept("tap: a full redstone signal shuts it", tap.taken() == 0 && tap.asked() == 0);
                level.setBlock(at.above(), Blocks.AIR.defaultBlockState(), 3);
                // the terminal of a branch line fills from it
                BlockPos b = at.north();
                level.setBlock(b, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.NORTH), 3);
                for (int z = 1; z <= 7; z++) {
                    if (z == 3) { BigPumps.testPlace(level, b.north(4), Direction.NORTH); z = 6; }
                    level.setBlock(b.north(z), Pipelines.PIPE.get().defaultBlockState(), 18);
                    PipelineBlock.connect(level, b.north(z), Direction.SOUTH);
                }
                level.setBlock(b.north(8), Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.SOUTH), 3);
                data.settle(level);
                PipelineData.Line branch = data.line(b);
                l.move(data.clock = now += 20, flow);
                tap.step(level);
                check.accept("tap: a terminal on it starts a branch line, " + (branch == null ? "none" : branch.atStart + " mB in"), branch != null && branch.whole && branch.start == b.asLong() && branch.atStart == 10_000 && tap.tank.isEmpty());
                for (BlockPos p : BlockPos.betweenClosed(b.north(9).west(2), b.offset(2, 2, 0))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
                // the same on lines so short that the oil is through in no time, at every place along them
                boolean everywhere = true;
                BlockPos so = o.offset(0, 0, 40);
                level.setBlock(so, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 3);
                for (int x = 1; x <= 8; x++) {
                    if (x == 2) { BigPumps.testPlace(level, so.east(3), Direction.EAST); x = 5; }
                    level.setBlock(so.east(x), Pipelines.PIPE.get().defaultBlockState(), 18);
                    PipelineBlock.connect(level, so.east(x), Direction.WEST);
                }
                level.setBlock(so.east(9), Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.WEST), 3);
                data.settle(level);
                PipelineData.Line small = data.line(so);
                if (level.getBlockEntity(so.east(3)) instanceof BigPumpBlockEntity pump) pump.setSpeed(256);
                int smallFlow = small == null ? 0 : data.flow(level, small);
                for (int x : new int[]{5, 6, 8}) for (int i = 0; small != null && i < 5; i++) {
                    small.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 100_000), true);
                    small.move(data.clock = now += 20, smallFlow);
                    everywhere &= data.take(level, so.east(x), 300, net.neoforged.neoforge.fluids.FluidStack.EMPTY).getAmount() == 300;
                    small.drain(200_000, true);
                }
                check.accept("tap: works anywhere behind the pump on a line of 8 blocks, before it there is nothing", small != null && smallFlow == 1024 && everywhere
                        && data.take(level, so.east(1), 300, net.neoforged.neoforge.fluids.FluidStack.EMPTY).isEmpty() && !data.pressed(so.east(1)) && data.pressed(so.east(5)));
                for (BlockPos p : BlockPos.betweenClosed(so.offset(0, 0, -1), so.offset(9, 1, 1))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
                data.settle(level);
                l.move(data.clock = now += 20, flow);
                // two fluids one after the other through a sorting valve
                PipelineData.Line x = new PipelineData.Line(1, 2);
                var water = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 20_000);
                var lava = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA, 20_000);
                x.length = 400;
                x.whole = true;
                x.fill(water, true);
                x.move(0, 1024);
                boolean strict = x.fill(lava, true) == 0;
                x.mixed = true;
                level.setBlock(so, Pipelines.SORTER.get().defaultBlockState().setValue(SorterBlock.FACING, Direction.EAST), 3);
                SorterBlockEntity v = (SorterBlockEntity) level.getBlockEntity(so);
                v.filter(1, lava);
                var into = v.at(Direction.WEST);
                long inW = 20_000, inL = 0;
                for (int i = 1; i < 60; i++) {
                    if (i < 20) if (i % 2 == 0) inW += x.fill(water, true); else inL += x.fill(lava, true);
                    x.move(i * 20L, 1024);
                    if (i == 9) { // through a save as well
                        data.lines.add(x);
                        var again = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
                        data.lines.remove(x);
                        x = again.lines.stream().filter(q -> q.start == 1).findFirst().orElseThrow();
                        x.length = 400;
                        x.whole = true;
                    }
                    x.drain(into.fill(x.endFluid.copyWithAmount(x.atEnd), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE), true);
                    for (int q = 0; q < 4; q++) if (!v.tanks[q].isEmpty()) {
                        var got = v.tanks[q].drain(1_000_000, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
                        if (q == 1 && got.is(net.minecraft.world.level.material.Fluids.LAVA)) inL -= got.getAmount();
                        else if (q == 3 && got.is(net.minecraft.world.level.material.Fluids.WATER)) inW -= got.getAmount();
                        else strict = false;
                    }
                }
                check.accept("mixed: two fluids in turn come out sorted, left over " + inW + " and " + inL, strict && inW == 0 && inL == 0 && x.empty());
                level.setBlock(so, Blocks.AIR.defaultBlockState(), 18);
            } else check.accept("tap: exists", false);
            level.setBlock(at, Blocks.AIR.defaultBlockState(), 18);
            data.settle(level);
            data.hold(o.east(1401), true);
            boolean stops = data.flow(level, l) == 0;
            data.hold(o.east(1401), false);
            check.accept("pipeline: redstone at a terminal stops the line", stops && data.flow(level, l) == 3072);
            PipelineData copy = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            copy.settle(level);
            check.accept("pipeline: a large pump is still a large one after saving", copy.line(o) != null && copy.line(o).length == 1400 && copy.reach(copy.line(o)) == Config.pipelineBlocksPerLargePump());
        }
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 0, -2), o.offset(1401, 2, 2))) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        data.settle(level);
    }

    /** What holds the pipes up, on real Create girders. */
    private static void supports(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(700, 80, 260);
        Block girder = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:metal_girder"));
        var beam = girder.defaultBlockState();
        for (var p : beam.getProperties()) if (p instanceof net.minecraft.world.level.block.state.properties.BooleanProperty b && p.getName().equals("z")) beam = beam.setValue(b, true);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, -2, -2), o.offset(20, 3, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(o.offset(2, -1, 0), beam, 3);       // a crossing beam where no fourth pipe is
        level.setBlock(o.offset(5, -1, 0), girder.defaultBlockState(), 3); // a post
        for (int i = 0; i < 16; i++) { level.setBlock(o.east(i), Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, o.east(i), Direction.WEST); }
        java.util.function.IntFunction<PipelineBlock.Support> at = i -> level.getBlockState(o.east(i)).getValue(PipelineBlock.SUPPORT);
        check.accept("supports: a girder and a post under a pipe always get a clamp, next to them nothing", at.apply(2) == PipelineBlock.Support.GIRDER && at.apply(5) == PipelineBlock.Support.GIRDER
                && at.apply(1) == PipelineBlock.Support.NONE && at.apply(3) == PipelineBlock.Support.NONE && at.apply(4) == PipelineBlock.Support.NONE);
        level.setBlock(o.offset(9, -1, 0), beam, 3);
        level.setBlock(o.offset(11, 1, 0), beam, 3);
        check.accept("supports: a girder added later is found, one above makes a hanger", at.apply(9) == PipelineBlock.Support.GIRDER && at.apply(11) == PipelineBlock.Support.HANGER);
        level.setBlock(o.offset(9, -1, 0), Blocks.AIR.defaultBlockState(), 3);
        check.accept("supports: gone when the girder is taken away", at.apply(9) == PipelineBlock.Support.NONE);
        for (int i = 0; i < 16; i++) level.setBlock(o.offset(i, -1, 0), Blocks.STONE.defaultBlockState(), 3);
        int saddles = 0;
        for (int i = 1; i < 15; i++) if (at.apply(i) == PipelineBlock.Support.GROUND) saddles++;
        check.accept("supports: on the ground every fourth pipe has a saddle, " + saddles + " in 14", saddles >= 3 && saddles <= 4);
        PipelineData dat = PipelineData.of(level);
        int runs = dat.openEnds(o.east(3)).size();
        boolean cov = true;
        for (int i = 3; i < 8; i++) cov &= BuriedPipeBlock.bury(level, o.east(i), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GRASS_BLOCK), null);
        for (int i = 0; i < 15; i++) cov &= dat.joined(o.east(i), o.east(i + 1));
        check.accept("buried: covering pipes leaves the line as it is", cov && runs == dat.openEnds(o.east(5)).size() && level.getBlockState(o.east(5)).getValue(BuriedPipeBlock.COVER) == BuriedPipeBlock.Cover.GRASS_BLOCK);
        level.setBlock(o.east(5), Blocks.AIR.defaultBlockState(), 3);
        boolean cut = !dat.isPipe(o.east(5));
        level.setBlock(o.east(5), Pipelines.BURIED.get().defaultBlockState(), 3);
        check.accept("buried: digging one out cuts the line, putting it back mends it", cut && dat.joined(o.east(4), o.east(5)) && dat.joined(o.east(5), o.east(6)));
        for (int i = 3; i < 8; i++) { level.setBlock(o.east(i), Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.refresh(level, o.east(i)); }
        check.accept("buried: dug out it is a straight pipe again", PipelineBlock.straight(level.getBlockState(o.east(5))) == Direction.Axis.X && dat.joined(o.east(5), o.east(6)));
        for (int i = 9; i < 12; i++) level.setBlock(o.offset(i, -1, 0), Blocks.AIR.defaultBlockState(), 3);
        for (int i = 6; i < 15; i++) level.setBlock(o.offset(i, -1, 0), Pipelines.BRIDGE.get().defaultBlockState().setValue(TrestleBlock.AXIS, Direction.Axis.X), 3);
        int clamps = 0;
        for (int i = 7; i < 14; i++) if (at.apply(i) == PipelineBlock.Support.GIRDER) clamps++;
        check.accept("supports: on a bridge every fourth pipe is clamped, " + clamps + " in 7", clamps >= 1 && clamps <= 2);
        for (int i = 6; i < 15; i++) level.setBlock(o.offset(i, -1, 0), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(o.offset(2, -1, 0), Blocks.OAK_LEAVES.defaultBlockState(), 3);
        check.accept("supports: an old world's yes and no still load", PipelineBlock.SUPPORT.getValue("true").orElseThrow() == PipelineBlock.Support.GROUND && PipelineBlock.SUPPORT.getValue("false").orElseThrow() == PipelineBlock.Support.NONE);
        level.setBlock(o.offset(16, -1, 0), Blocks.STONE.defaultBlockState(), 3);
        for (BlockPos p : new BlockPos[]{o.offset(16, 0, 0), o.offset(16, 0, 1)}) { level.setBlock(p, Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, p, p.getZ() == o.getZ() ? Direction.WEST : Direction.NORTH); }
        check.accept("supports: a bend on the ground stands on a foot", at.apply(16) == PipelineBlock.Support.GROUND && PipelineBlock.straight(level.getBlockState(o.east(16))) == null);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, -2, -2), o.offset(20, 3, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
    }

    /** A whole line the way a player builds it: nothing but right clicks. */
    private static void clicks(ServerLevel level, PipelineData data, BiConsumer<String, Boolean> check) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        BlockPos o = new BlockPos(700, 80, 200);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-3, -1, -6), o.offset(120, 40, 6))) level.setBlock(p, p.getY() == 79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
        player.setPos(o.getX() - 2.5, 80, o.getZ() + 0.5);
        player.setYRot(-90); // east
        player.setXRot(30);
        var terminal = new net.minecraft.world.item.ItemStack(Pipelines.TERMINAL_ITEM.get());
        var pipe = new net.minecraft.world.item.ItemStack(Pipelines.PIPE_ITEM.get(), 64);
        var pump = new net.minecraft.world.item.ItemStack(BigPumps.ITEM.get());
        click(player, level, o.below(), Direction.UP, terminal.copy(), false);
        check.accept("clicks: terminal on the ground looks away from you", level.getBlockState(o).getBlock() instanceof PipelineTerminalBlock
                && level.getBlockState(o).getValue(PipelineTerminalBlock.FACING) == Direction.EAST);
        var few = pipe.copyWithCount(10);
        click(player, level, o, Direction.UP, few, true);
        check.accept("clicks: one click adds " + Config.pipesPerClick() + " pipes, not more", data.isPipe(o.east(3)) && !data.isPipe(o.east(4)) && few.getCount() == 7);
        while (!few.isEmpty()) click(player, level, o.east(1), Direction.UP, few, true);
        check.accept("clicks: clicking on lays the 10 you hold, all joined", data.joined(o.east(1), o.east(2)) && data.joined(o.east(9), o.east(10)) && few.isEmpty()
                && level.getBlockState(o.east(5)).getValue(PipeBlock.EAST) && !data.isPipe(o.east(11)));
        click(player, level, o.east(4), Direction.UP, pump.copy(), false);
        check.accept("clicks: pump on top of a pipe goes on the end, pointing on", level.getBlockState(o.east(12)).is(BigPumps.CORE.get())
                && level.getBlockState(o.east(12)).getValue(dev.trey.tfmgpetro.pump.BigPumpBlock.FACING) == Direction.EAST);
        var many = pipe.copy();
        while (!many.isEmpty()) click(player, level, many.getCount() == 64 ? o.east(12) : o.east(14), Direction.UP, many, true);
        boolean sky = false;
        for (int y = 1; y < 35; y++) for (int x = 0; x < 110; x++) sky |= level.getBlockState(o.offset(x, y, 0)).getBlock() instanceof PipelineBlock;
        check.accept("clicks: holding on lays 64, none of it into the sky", data.isPipe(o.east(14)) && data.isPipe(o.east(77)) && !data.isPipe(o.east(78)) && !sky);
        // a bend by a plain click, then on in the new direction
        click(player, level, o.east(77), Direction.SOUTH, pipe.copyWithCount(1), false);
        click(player, level, o.east(77).south(), Direction.UP, pipe.copyWithCount(3), true);
        click(player, level, o.east(77).south(4), Direction.UP, terminal.copy(), false);
        data.settle(level);
        PipelineData.Line l = data.line(o);
        check.accept("clicks: bend and second terminal make a finished line of " + (l == null ? "nothing" : l.length), l != null && l.whole && l.pumps.size() == 1 && l == data.line(o.offset(77, 0, 5)));

        // the wrench turns it around, with the oil in it
        var tool = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")));
        BlockPos far = o.offset(77, 0, 5);
        if (l != null) {
            l.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 50_000), true);
            l.move(level.getGameTime(), 500);
            int oil = l.atStart + l.inPipe() + l.atEnd;
            PipelineBlock.refresh(level, o.east(5));
            click(player, level, o.east(5), Direction.UP, tool.copy(), false); // the middle of a straight pipe
            boolean glass = level.getBlockState(o.east(5)).getValue(PipelineBlock.WINDOW) && level.getBlockEntity(o.east(5)) instanceof PipelineWindow w && w.fluid.is(net.minecraft.world.level.material.Fluids.WATER);
            boolean whole = data.line(o) == l && l.whole;
            click(player, level, o.east(5), Direction.UP, tool.copy(), false);
            check.accept("clicks: wrench in the middle of a pipe makes a window with the oil behind it, again takes it out", glass && whole && !level.getBlockState(o.east(5)).getValue(PipelineBlock.WINDOW) && level.getBlockEntity(o.east(5)) == null);
            click(player, level, o.offset(12, 1, 0), Direction.UP, tool.copy(), false); // on top of the pump
            var opened = level.getBlockState(o.east(12));
            check.accept("clicks: wrench on the casing opens the pump and leaves the flow alone", opened.getValue(dev.trey.tfmgpetro.pump.BigPumpBlock.OPEN) && opened.getValue(dev.trey.tfmgpetro.pump.BigPumpBlock.FACING) == Direction.EAST && data.line(o) == l);
            click(player, level, o.offset(11, 0, 0), Direction.UP, tool.copy(), false); // a pipe end
            PipelineData.Line back = data.line(o);
            check.accept("clicks: wrench on a pump's pipe end reverses the line and keeps the oil", back != null && back.whole && back.start == far.asLong() && back.end == o.asLong()
                    && oil == 50_000 && back.atStart + back.inPipe() + back.atEnd == oil && back.atEnd == 40_000 && l.kept.isEmpty());
            click(player, level, far, Direction.UP, tool.copy(), false);
            PipelineData.Line again = data.line(o);
            check.accept("clicks: wrench on a terminal reverses it back", again != null && again.whole && again.start == o.asLong() && again.atStart + again.inPipe() + again.atEnd == oil);
            l = again;
            boolean parts = true;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(11, 0, -1), o.offset(13, 1, 1))) {
                var s = level.getBlockState(p);
                parts &= p.equals(o.east(12)) || s.getBlock() instanceof dev.trey.tfmgpetro.pump.BigPumpPartBlock && dev.trey.tfmgpetro.pump.BigPumpPartBlock.core(s, p).equals(o.east(12));
            }
            check.accept("clicks: the pump is still in one piece after reversing", parts);
        }

        PipelineData.Line loaded = data.line(o);
        if (loaded != null) {
            data.step(level, level.getGameTime());
            int before = loaded.kept.size();
            PipelineTerminalBlock.remoteKeep(level, o);
            data.step(level, level.getGameTime());
            int off = loaded.kept.size();
            boolean saved = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess()).toggleKeep(level, loaded);
            PipelineTerminalBlock.remoteKeep(level, o);
            data.step(level, level.getGameTime());
            check.accept("clicks: the link window of a terminal switches chunk loading, chunks: " + before + ", " + off + ", " + loaded.kept.size(), before == 9 && off == 0 && saved && loaded.kept.size() == 9);
        }

        // what 0.7.0 left behind: pipes in a row that were never joined
        for (int i = 20; i < 40; i++) data.separate(o.east(i), o.east(i + 1));
        data.settle(level);
        boolean broken = l != null && !l.whole;
        click(player, level, o, Direction.UP, net.minecraft.world.item.ItemStack.EMPTY, false);
        check.accept("clicks: reading a terminal repairs loose pipes", broken && data.line(o) != null && data.line(o).whole);

        var wrench = new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")));
        for (int y = 5; y < 25; y++) level.setBlock(o.offset(5, y, 3), Pipelines.PIPE.get().defaultBlockState(), 3);
        for (int y = 5; y < 24; y++) data.separate(o.offset(5, y, 3), o.offset(5, y + 1, 3));
        player.getInventory().clearContent();
        click(player, level, o.offset(5, 5, 3), Direction.WEST, wrench, true);
        check.accept("clicks: sneak + wrench clears a loose pillar and gives it back", !data.isPipe(o.offset(5, 24, 3)) && player.getInventory().countItem(Pipelines.PIPE_ITEM.get()) == 20);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-3, -1, -6), o.offset(120, 40, 6))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        player.getInventory().clearContent();
    }

    /** Point 143: no end is called taken while it is free, and where nothing can go on it says why. */
    private static void taken(ServerLevel level, PipelineData data, BiConsumer<String, Boolean> check) {
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        BlockPos o = new BlockPos(700, 80, 260);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-3, -1, -3), o.offset(60, 4, 12))) level.setBlock(p, p.getY() == 79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
        player.setPos(o.getX() - 2.5, 80, o.getZ() + 0.5);
        player.setYRot(-90);
        player.setXRot(30);
        var terminal = new net.minecraft.world.item.ItemStack(Pipelines.TERMINAL_ITEM.get());
        var pipe = new net.minecraft.world.item.ItemStack(Pipelines.PIPE_ITEM.get(), 64);
        var pump = new net.minecraft.world.item.ItemStack(BigPumps.ITEM.get());
        java.util.function.BiFunction<BlockPos, net.minecraft.world.item.ItemStack, String> why = (p, held) -> {
            var hit = new net.minecraft.world.phys.BlockHitResult(p.getCenter().relative(Direction.UP, 0.5), Direction.UP, p, false);
            var c = new net.minecraft.world.item.context.BlockPlaceContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, held.copy(), hit);
            var text = (net.minecraft.network.chat.contents.TranslatableContents) LineEnd.why(level, c).getContents();
            return text.getKey().substring("tfmgpetro.pipeline.".length()) + java.util.Arrays.toString(text.getArgs());
        };
        // terminal, pipes, a pump, pipes: the far end is free, whichever part is clicked
        click(player, level, o.below(), Direction.UP, terminal.copy(), false);
        for (int i = 0; i < 2; i++) click(player, level, o, Direction.UP, pipe.copy(), true);
        click(player, level, o.east(), Direction.UP, pump.copy(), false);
        int at = 0;
        for (int x = 1; x < 30; x++) if (level.getBlockState(o.east(x)).is(BigPumps.CORE.get())) at = x;
        BlockPos after = o.east(at + 2);
        click(player, level, o, Direction.UP, pipe.copy(), true);
        boolean first = data.isPipe(after);
        int before = 0, more = 0;
        while (data.isPipe(after.east(before))) before++;
        click(player, level, o, Direction.UP, pipe.copy(), true);
        click(player, level, o.east(1), Direction.UP, pipe.copy(), true);
        while (data.isPipe(after.east(more))) more++;
        check.accept("taken: with a pump on the line, clicking the terminal still lays on at the far end, " + before + " then " + more, at > 0 && first && more > before);
        // the second terminal from the first one, then the line is finished and says who is joined
        click(player, level, o, Direction.UP, terminal.copy(), false);
        BlockPos end = after.east(more);
        data.settle(level);
        PipelineData.Line l = data.line(o);
        String said = why.apply(o, pipe);
        check.accept("taken: a second terminal held on the first one finishes the line: " + (l != null) + ", then: " + said, level.getBlockState(end).getBlock() instanceof PipelineTerminalBlock && l != null && l.whole
                && said.startsWith("joined[") && said.contains(String.valueOf(end.getX())) && said.contains(String.valueOf(o.getX())));
        // broken in the middle: both terminals reach the gap
        BlockPos hole = after.east(2);
        for (BlockPos from : new BlockPos[]{o, end}) {
            level.removeBlock(hole, false);
            click(player, level, from, Direction.UP, pipe.copy(), true);
            data.settle(level);
            check.accept("taken: a pipe broken out is laid again from the terminal at " + from.getX() + ": " + data.isPipe(hole), data.isPipe(hole) && data.line(o) != null && data.line(o).whole);
        }
        // the far terminal goes without a word to the pipe beside it
        level.setBlock(end, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        click(player, level, o, Direction.UP, pipe.copy(), true);
        check.accept("taken: a removed terminal leaves its end free", data.isPipe(end));
        // a pipe the line remembers but that is not there any more
        BlockPos last = end;
        while (data.isPipe(last.east())) last = last.east();
        data.add(last.east());
        data.join(last, last.east());
        click(player, level, o, Direction.UP, pipe.copy(), true);
        check.accept("taken: a remembered pipe that is gone does not hold the end", level.getBlockState(last.east()).getBlock() instanceof PipelineBlock);
        // nothing can go on: it says where and what
        while (data.isPipe(last.east())) last = last.east();
        level.setBlock(last.east(), Blocks.STONE.defaultBlockState(), 3);
        said = why.apply(o, pipe);
        check.accept("taken: an end against a block says so: " + said, said.startsWith("end_blocked[" + last.getX() + ", "));
        BlockPos lone = o.offset(0, 0, 8);
        level.setBlock(lone, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 3);
        level.setBlock(lone.east(), Blocks.STONE.defaultBlockState(), 3);
        said = why.apply(lone, pipe);
        check.accept("taken: a terminal facing a block says so: " + said, said.startsWith("side_blocked["));
        // A saved continuation beyond the last loaded chunk must stay asleep even for the failure message.
        BlockPos edge = new BlockPos(9215, 80, 9200);
        level.getChunk(edge);
        if (!level.isLoaded(edge.east())) {
            level.setBlock(edge.west(), Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 18);
            level.setBlock(edge, Pipelines.PIPE.get().defaultBlockState(), 18);
            for (int i = 1; i <= 3; i++) { data.add(edge.east(i)); data.join(edge.east(i - 1), edge.east(i)); }
            PipelineData.repairLine(level, edge.west(), Direction.EAST);
            boolean asleep = !level.isLoaded(edge.east()); // in a big pack something else may have woken it by now
            click(player, level, edge.west(), Direction.UP, pipe.copy(), true);
            why.apply(edge.west(), pipe);
            check.accept("taken: clicking a terminal leaves the distant end unloaded, it slept before: " + asleep, (!asleep || !level.isLoaded(edge.east())) && data.joined(edge.east(2), edge.east(3)));
            for (int i = 3; i >= 1; i--) data.remove(edge.east(i));
            level.setBlock(edge, Blocks.AIR.defaultBlockState(), 18);
            level.setBlock(edge.west(), Blocks.AIR.defaultBlockState(), 18);
        }
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-2, 0, -2), o.offset(59, 3, 11))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
    }

    private static void clickSneaking(net.minecraft.server.level.ServerPlayer player, ServerLevel level, BlockPos pos) { click(player, level, pos, Direction.UP, net.minecraft.world.item.ItemStack.EMPTY, true); }

    static void click(net.minecraft.server.level.ServerPlayer player, ServerLevel level, BlockPos pos, Direction side, net.minecraft.world.item.ItemStack stack, boolean sneak) {
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setShiftKeyDown(sneak);
        player.setItemInHand(hand, stack);
        player.gameMode.useItemOn(player, level, stack, hand, new net.minecraft.world.phys.BlockHitResult(pos.getCenter().relative(side, 0.5), side, pos, false));
        player.setShiftKeyDown(false);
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
        if (a[0].equals("@build")) return;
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
