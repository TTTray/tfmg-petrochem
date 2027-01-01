package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.plant.ValuePanel;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.steel.Dyeable;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.TankBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/** What stands at the ends of a line and along it: booster pumps, taps with branches, girder posts, open ends. Built from real blocks of Create, by clicks. */
final class FeedSelfTest {
    private static Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }
    private static ItemStack item(String id, int n) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), n); }

    static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        ServerPlayer player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        config(check);
        booster(level, player, check);
        optional(level, player, check);
        taps(level, player, check);
        input(level, player, check);
        ends(level, player, check);
        posts(level, player, check);
        old(level, check);
        player.getInventory().clearContent();
    }

    private static void config(BiConsumer<String, Boolean> check) {
        String was = "[pipeline]\n\t#Blocks of pipeline one Between-Bearings Pump can push through.\n\t# Default: 500\n\tpipesPerClick = 3\n\tblocksPerPump = 600\n\tblocksPerSecond = 40\n";
        check.accept("losses: off for a config file from 0.7.6, on for a new one and one without pipelines, and what somebody chose stays",
                !Config.lossesByDefault(was) && Config.lossesByDefault(null) && Config.lossesByDefault("forceCrackingRoute = true\n") && Config.lossesByDefault(was + "\tflowFallsWithLength = true\n") && !Config.lossesByDefault(was + "\tflowFallsWithLength = false\n"));
        double[] at = {PipelineData.share(50, 500), PipelineData.share(125, 500), PipelineData.share(250, 500), PipelineData.share(450, 500), PipelineData.share(1000, 500), PipelineData.share(500, 2000)};
        long[] percent = java.util.Arrays.stream(at).mapToLong(x -> Math.round(x * 100)).toArray();
        check.accept("losses: one pump at 50, 125, 250, 450 and 1000 blocks, four at 500: " + java.util.Arrays.toString(percent) + " percent", java.util.Arrays.equals(percent, new long[]{100, 63, 45, 33, 22, 63}));
        check.accept("slider: a handle in the middle of 3072 is 1536, a little past it the next step, and it never leaves its range", ValuePanel.snap(0.5, 3072, 16) == 1536 && ValuePanel.snap(0.5031, 3072, 16) == 1552 && ValuePanel.snap(1, 100, 1) == 100 && ValuePanel.snap(0, 100, 1) == 0 && ValuePanel.snap(1, 100, 16) == 96);
    }

    private static void clear(ServerLevel level, BlockPos a, BlockPos b, int floor) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, p.getY() == floor ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
    }

    /** Chunks here do not tick by themselves. The big pump is left out: its speed is only set, and Create breaks a shaft that turns without a reason. */
    private static void tick(ServerLevel level, BlockPos a, BlockPos b, int times) {
        List<com.simibubi.create.foundation.blockEntity.SmartBlockEntity> all = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(a, b)) if (level.getBlockEntity(p) instanceof com.simibubi.create.foundation.blockEntity.SmartBlockEntity be && !(level.getBlockState(p).getBlock() instanceof dev.trey.tfmgpetro.pump.BigPumpPartBlock) && !(be instanceof BigPumpBlockEntity)) all.add(be);
        for (int i = 0; i < times; i++) all.forEach(com.simibubi.create.foundation.blockEntity.SmartBlockEntity::tick);
    }

    private static void turn(ServerLevel level, BlockPos pump, float speed) {
        if (!(level.getBlockEntity(pump) instanceof PumpBlockEntity b)) return;
        b.setSpeed(speed);
        b.updatePressureChange();
    }

    private static IFluidHandler tank(ServerLevel level, BlockPos p, int mb) {
        level.setBlock(p, block("create:fluid_tank").defaultBlockState(), 3);
        IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, p, null);
        if (h != null && mb > 0) h.fill(new FluidStack(Fluids.WATER, mb), FluidAction.EXECUTE);
        return h;
    }

    private static void pipes(ServerPlayer player, ServerLevel level, BlockPos from, Direction d, int n) {
        for (int i = 0; i < n; i++) PipelineSelfTest.click(player, level, from.relative(d, i), d, item("create:fluid_pipe", 1), false);
    }

    /** Tank, pipe, booster, pipes, terminal, a short line, terminal, pipes, tank. */
    private static void booster(ServerLevel level, ServerPlayer player, BiConsumer<String, Boolean> check) {
        PipelineData data = PipelineData.of(level);
        BlockPos o = new BlockPos(2500, 80, 900), a = o.offset(-14, -2, -4), b = o.offset(30, 5, 4);
        clear(level, a, b, 78);
        player.setPos(o.getX() + 0.5, 81, o.getZ() + 3.5);
        player.setYRot(-90);
        BlockPos start = o.east(4);
        level.setBlock(start, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 3);
        level.setBlock(start.east(), Pipelines.PIPE.get().defaultBlockState(), 3);
        PipelineBlock.connect(level, start.east(), Direction.WEST);
        BigPumps.testPlace(level, start.east(3), Direction.EAST);
        for (int x = 5; x <= 8; x++) { level.setBlock(start.east(x), Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, start.east(x), Direction.WEST); }
        BlockPos end = start.east(9);
        level.setBlock(end, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.WEST), 3);
        data.settle(level);
        PipelineData.Line l = data.line(start);
        check.accept("booster: a new line is found", l != null && l.whole && !data.isOld(start));
        if (l == null) return;
        PipelineSelfTest.spin(level, l, 128);
        long now = 50_000_000;

        // Trey's case: nothing supplies it, then a tank right at its face and no pump
        data.lookForBooster(level, start);
        check.accept("input: with neither it says one line: " + text(data, level, start), data.booster(start).state() == Booster.State.NONE && text(data, level, start).equals("no_supply "));
        IFluidHandler near = tank(level, start.west(), 8000);
        data.lookForBooster(level, start);
        for (int i = 0; i < 6; i++) data.step(level, now += 20);
        check.accept("input: a pump out on the line draws from a tank at the terminal, with none beside the tank: " + data.booster(start), data.booster(start).state() == Booster.State.TANK && near.getFluidInTank(0).getAmount() < 8000 && !text(data, level, start).contains("no_supply"));
        level.setBlock(start.west(), Blocks.AIR.defaultBlockState(), 3);

        // tank at -1, pipe at 0, pump at 1, pipes at 2 and 3
        BlockState pump = block("create:mechanical_pump").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
        level.setBlock(o.east(), pump, 3);
        pipes(player, level, o.east(), Direction.EAST, 2);
        data.lookForBooster(level, start);
        check.accept("booster: a mechanical pump that does not turn, and no tank, is named: " + data.booster(start), data.booster(start).state() == Booster.State.STILL && text(data, level, start).contains("booster_still"));
        IFluidHandler from = tank(level, o.west(), 8000);
        pipes(player, level, o.west(), Direction.EAST, 1);
        data.lookForBooster(level, start);
        check.accept("input: a tank behind a still pump is shut off, and that is said: " + data.booster(start), data.booster(start).state() == Booster.State.STILL && text(data, level, start).contains("booster_still"));
        // a cogwheel beside it, and a motor on that
        level.setBlock(o.offset(1, 0, 1), block("create:cogwheel").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
        BlockPos m = o.offset(0, 0, 1);
        level.setBlock(m, block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
        CompoundTag speed = level.getBlockEntity(m).saveWithFullMetadata(level.registryAccess());
        speed.putInt("ScrollValue", 128);
        level.getBlockEntity(m).loadWithComponents(speed, level.registryAccess());
        tick(level, a, b, 10);
        data.lookForBooster(level, start);
        // the far end: pipes to a tank three blocks on, no pump there
        IFluidHandler to = tank(level, end.east(4), 0);
        pipes(player, level, end, Direction.EAST, 3);
        for (int i = 0; i < 12; i++) { tick(level, a, b, 20); data.step(level, now += 20); }
        int gone = 8000 - from.getFluidInTank(0).getAmount(), came = to.getFluidInTank(0).getAmount();
        if (gone == 0) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] booster line: {}", dev.trey.tfmgpetro.unit.PipeHelp.line(level, o.west(), o.east(3)));
        check.accept("booster: it feeds the line, " + data.booster(start).rate() + " mB per tick, " + gone + " mB left the tank, and the line pushes " + came + " mB through the pipes at the far end without a pump there",
                data.booster(start).equals(new Booster(Booster.State.OK, 64)) && gone > 0 && came > 0);
        check.accept("booster: what holds the line back is named: " + text(data, level, start), text(data, level, start).contains("booster_holds"));

        // a tap before the first pump gets only what is left over
        int before = data.take(level, start.east(), 5000, FluidStack.EMPTY).getAmount();
        turn(level, start.east(3), 32); // 128 mB per tick for the line
        turn(level, o.east(), 256); // no more than 128 either
        data.lookForBooster(level, start);
        l.fill(new FluidStack(Fluids.WATER, 60_000), true);
        l.move(data.clock = now += 20, 64);
        int spare = data.take(level, start.east(), 5000, FluidStack.EMPTY).getAmount(), again = data.take(level, start.east(), 5000, FluidStack.EMPTY).getAmount();
        check.accept("tap: before the pump there is only what the booster has to spare: " + before + ", " + spare + ", " + again, before <= 64 * 20 && spare == (data.booster(start).rate() - 64) * 20 && again == 0);

        // remembered while nobody is there
        PipelineData copy = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        check.accept("booster: its state and that the terminal is a new one are saved", copy.booster(start).equals(data.booster(start)) && !copy.isOld(start));

        // sixteen blocks of pipe: 13 pipes, the pump and two more; one more is out of range
        clear(level, a, o.offset(0, 5, 4), 78);
        turn(level, o.east(), 64);
        tank(level, o.west(13), 8000);
        pipes(player, level, o.west(13), Direction.EAST, 13);
        data.lookForBooster(level, start);
        check.accept("input: a tank 16 blocks of pipe away is in range: " + data.booster(start), Booster.look(level, start).tanks().size() == 1 && data.booster(start).equals(new Booster(Booster.State.OK, 32)));
        clear(level, a, o.offset(0, 5, 4), 78);
        tank(level, o.west(14), 8000);
        pipes(player, level, o.west(14), Direction.EAST, 14);
        data.lookForBooster(level, start);
        check.accept("input: 17 blocks away it is not: " + data.booster(start), Booster.look(level, start).tanks().isEmpty() && data.booster(start).equals(new Booster(Booster.State.OK, 32)));
        turn(level, o.east(), 128);
        data.lookForBooster(level, start);
        check.accept("input: a turning pump that pushes in still does: " + data.booster(start), data.booster(start).equals(new Booster(Booster.State.OK, 64)) && !PipelineTerminalBlock.remoteBoosterDry(level, start));

        // a Between-Bearings Pump does it as well, right at the terminal
        clear(level, a, o.offset(3, 5, 4), 78);
        BigPumps.testPlace(level, start.west(2), Direction.EAST);
        tank(level, start.west(4), 8000);
        turn(level, start.west(2), 128);
        data.lookForBooster(level, start);
        check.accept("booster: a Between-Bearings Pump between tank and terminal: " + data.booster(start), data.booster(start).equals(new Booster(Booster.State.OK, 512)));
        level.destroyBlock(start.west(2), false);

        // a pumpjack needs none
        clear(level, a, o.offset(3, 5, 4), 78);
        level.setBlock(start.west(), block("tfmg:pumpjack_base").defaultBlockState(), 3);
        data.lookForBooster(level, start);
        check.accept("booster: a pumpjack right at the terminal needs none: " + data.booster(start), block("tfmg:pumpjack_base") != Blocks.AIR && data.booster(start).state() == Booster.State.FED);

        // the longer, the less: for lines from before 0.8.61, with their terminals right at the tanks
        data.makeOld(start);
        Config.pipelineLosses(true);
        PipelineSelfTest.spin(level, l, 128);
        l.length = 250;
        int half = data.flow(level, l), more = data.flowWithOneMore(level, l);
        l.length = 2000;
        int far = data.flow(level, l);
        l.length = 9;
        check.accept("losses: 512 mB per tick become " + half + " over 250 blocks, " + more + " with one more pump, and " + far + " still arrive over 2000", half == 229 && more > 310 && more < 330 && far > 70 && far < 90 && data.flow(level, l) == 512);
        Config.pipelineLosses(false);
        clear(level, a, b, -1);
        TankBuilder.of(level).endOfTick();
        data.settle(level);
    }

    /** Terminals placed by hand, supply through mixed ordinary pipes, which end sends, and the wrench. */
    private static void input(ServerLevel level, ServerPlayer player, BiConsumer<String, Boolean> check) {
        PipelineData data = PipelineData.of(level);
        BlockPos o = new BlockPos(2500, 80, 1060), a = o.offset(-12, -2, -4), b = o.offset(40, 4, 4);
        clear(level, a, b, 79);
        BlockPos end = bare(level, o, 20);
        data.settle(level);
        long now = 95_000_000;
        // Create's pipe, TFMG's steel pipe and the Big Steel Pipe between tank and terminal
        IFluidHandler from = tank(level, o.west(7), 8000), to = tank(level, end.east(), 0);
        level.setBlock(o.west(6), block("create:fluid_pipe").defaultBlockState(), 3);
        level.setBlock(o.west(5), block("tfmg:steel_pipe").defaultBlockState(), 3);
        player.setPos(o.getX() - 4.5, 81, o.getZ() + 3.5);
        PipelineSelfTest.click(player, level, o.west(5), Direction.EAST, new ItemStack(dev.trey.tfmgpetro.unit.Units.STEEL_PIPE_ITEM.get()), false);
        PipelineSelfTest.click(player, level, o.west(4), Direction.EAST, new ItemStack(dev.trey.tfmgpetro.unit.Units.STEEL_PIPE_ITEM.get()), false);
        level.setBlock(o.west(2), block("create:fluid_pipe").defaultBlockState(), 3);
        level.setBlock(o.west(1), block("create:fluid_pipe").defaultBlockState(), 3);
        for (int x = 6; x > 0; x--) net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(o.west(x)), level, o.west(x));
        for (int i = 0; i < 6; i++) data.step(level, now += 20);
        // Trey: "It won't work without a pump [...] I wanted it to be wherever in the line."
        check.accept("input: a tank in range and no pump anywhere: nothing moves, and that is said: " + data.booster(o) + " " + text(data, level, o), data.booster(o).state() == Booster.State.TANK && from.getFluidInTank(0).getAmount() == 8000 && text(data, level, o).contains("no_pump") && PipelineTerminalBlock.remoteBoosterDry(level, o));
        level.setBlock(o.west(2), block("create:mechanical_pump").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
        turn(level, o.west(2), 256);
        data.lookForBooster(level, o);
        PipelineData.Line l = data.line(o);
        for (int i = 0; i < 80; i++) data.step(level, now += 20);
        check.accept("input: through Create, TFMG and Big Steel Pipe with one pump on the way: " + data.booster(o) + ", " + from.getFluidInTank(0).getAmount() + " left, " + to.getFluidInTank(0).getAmount() + " arrived",
                data.line(o) != null && data.line(o).start == o.asLong() && from.getFluidInTank(0).isEmpty() && to.getFluidInTank(0).getAmount() == 8000);
        // put beside a pipe from all sides, whatever way the player looks: the line goes away from the pipe
        BlockPos spot = o.offset(0, 0, 8);
        boolean away = true;
        for (Direction side : Direction.Plane.HORIZONTAL) for (int turn = 0; turn < 4; turn++) {
            level.setBlock(spot.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(spot.relative(side), block("create:fluid_pipe").defaultBlockState(), 3);
            player.setYRot(turn * 90);
            PipelineSelfTest.click(player, level, spot.below(), Direction.UP, new ItemStack(Pipelines.TERMINAL.get()), false);
            BlockState put = level.getBlockState(spot);
            away &= put.is(Pipelines.TERMINAL.get()) && put.getValue(PipelineTerminalBlock.FACING) == side.getOpposite();
            level.setBlock(spot, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(spot.relative(side), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
        level.setBlock(spot.below(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        check.accept("terminal: beside a pipe the line starts away from it, wherever one stands", away);
        // a pump that is clutched off between tank and terminal is how a line gets stopped
        level.setBlock(spot, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 3);
        level.setBlock(spot.west(1), block("create:mechanical_pump").defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.EAST), 3);
        tank(level, spot.west(2), 8000);
        Booster still = Booster.look(level, spot).booster();
        turn(level, spot.west(1), 64);
        Booster turning = Booster.look(level, spot).booster();
        check.accept("input: a pump that stands still shuts the way to the tank, one that turns opens it: " + still + ", " + turning, still.equals(new Booster(Booster.State.STILL, 0)) && turning.state() == Booster.State.OK && turning.rate() == 32);
        for (int x = 0; x < 3; x++) level.setBlock(spot.west(x), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        // the source is empty and the far tank full: it must not come back
        for (int i = 0; i < 20; i++) data.step(level, now += 20);
        check.accept("input: the source runs empty and nothing is pumped back", data.line(o).start == o.asLong() && from.getFluidInTank(0).isEmpty() && to.getFluidInTank(0).getAmount() == 8000);
        PipelineData copy = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        check.accept("input: the direction is saved", copy.lines.stream().anyMatch(x -> x.start == o.asLong() && !x.free));
        // a wrench turns it round, the pump is gone
        level.setBlock(o.west(2), block("create:fluid_pipe").defaultBlockState(), 3);
        data.lookForBooster(level, o);
        PipelineSelfTest.click(player, level, o, Direction.UP, item("create:wrench", 1), false);
        data.settle(level);
        for (int i = 0; i < 80; i++) data.step(level, now += 20);
        PipelineData.Line back = data.line(o);
        check.accept("input: a wrench on a terminal turns it round, " + to.getFluidInTank(0).getAmount() + " left, " + (back == null ? -1 : back.atEnd) + " come back",
                back != null && back.start == end.asLong() && to.getFluidInTank(0).getAmount() == 8000);
        clear(level, a, b, 79);
        data.settle(level);
        data.step(level, now += 20);
        // both ends full: the terminal placed first sends
        end = bare(level, o, 6);
        IFluidHandler two = tank(level, end.east(), 8000), one = tank(level, o.west(), 8000);
        data.settle(level);
        check.accept("input: both ends full, the terminal placed first sends", data.line(o) != null && data.line(o).start == o.asLong());
        clear(level, a, b, 79);
        data.settle(level);
        data.step(level, now += 20);
        // only the far end full, put there after the line was finished
        end = bare(level, o, 6);
        data.settle(level);
        tank(level, end.east(), 8000);
        for (int i = 0; i < 6; i++) data.step(level, now += 20);
        check.accept("input: the end that gets the full tank sends", data.line(o) != null && data.line(o).start == end.asLong());
        clear(level, a, b, 79);
        data.settle(level);
        data.step(level, now += 20);
        // a shut valve of Create holds it back
        end = bare(level, o, 6);
        IFluidHandler behind = tank(level, o.west(3), 8000);
        level.setBlock(o.west(2), block("create:fluid_pipe").defaultBlockState(), 3);
        level.setBlock(o.west(1), block("create:fluid_valve").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
        for (int x = 2; x > 0; x--) net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(o.west(x)), level, o.west(x));
        data.settle(level);
        for (int i = 0; i < 6; i++) data.step(level, now += 20);
        check.accept("input: a shut Create valve lets nothing by: " + level.getBlockState(o.west()), behind.getFluidInTank(0).getAmount() == 8000);
        clear(level, a, b, -100);
        data.settle(level);
        data.step(level, now += 20);
    }

    /** The keys of what goggles show there, and a check that none of it is too long. */
    private static String text(PipelineData data, ServerLevel level, BlockPos p) {
        StringBuilder s = new StringBuilder();
        for (Component c : PipelineTerminalBlock.brief(level, p)) {
            String key = c.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t ? t.getKey() : "";
            s.append(key.replace("tfmgpetro.pipeline.", "")).append(c.getString().length() > 46 ? " TOO LONG " : " ");
        }
        return s.toString();
    }

    /** A mechanical pump at x with a cogwheel and a creative motor beside it. @return where the motor is */
    private static BlockPos pumped(ServerLevel level, BlockPos at, Direction way, int rpm) {
        level.setBlock(at, block("create:mechanical_pump").defaultBlockState().setValue(BlockStateProperties.FACING, way), 3);
        level.setBlock(at.south(), block("create:cogwheel").defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), 3);
        BlockPos m = at.south().west();
        level.setBlock(m, block("create:creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST), 3);
        CompoundTag speed = level.getBlockEntity(m).saveWithFullMetadata(level.registryAccess());
        speed.putInt("ScrollValue", rpm);
        level.getBlockEntity(m).loadWithComponents(speed, level.registryAccess());
        return m;
    }

    /** Two terminals and nothing but pipe between them. */
    private static BlockPos bare(ServerLevel level, BlockPos start, int length) {
        level.setBlock(start, Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.EAST), 3);
        for (int i = 1; i <= length; i++) { level.setBlock(start.east(i), Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, start.east(i), Direction.WEST); }
        level.setBlock(start.east(length + 1), Pipelines.TERMINAL.get().defaultBlockState().setValue(PipelineTerminalBlock.FACING, Direction.WEST), 3);
        return start.east(length + 1);
    }

    /** Point 144: station 11 without a pump on the line. Tank, pipe, a mechanical pump, terminal, 150 blocks, terminal, pipes, tank. */
    private static void optional(ServerLevel level, ServerPlayer player, BiConsumer<String, Boolean> check) {
        PipelineData data = PipelineData.of(level);
        for (int length : new int[]{150, 900}) {
            BlockPos start = new BlockPos(2500, 80, 1000), end = bare(level, start, length);
            BlockPos a = start.offset(-6, -1, -2), b = start.offset(1, 2, 2), c = end.offset(-1, -1, -2), d = end.offset(6, 2, 2);
            for (BlockPos p : BlockPos.betweenClosed(a, start.offset(-1, 2, 2))) level.setBlock(p, p.getY() == 79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
            for (BlockPos p : BlockPos.betweenClosed(end.offset(1, -1, -2), d)) level.setBlock(p, p.getY() == 79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
            player.setPos(start.getX() - 2.5, 80, start.getZ() + 2.5);
            player.setYRot(-90);
            long now = 80_000_000 + length * 1000L;
            data.settle(level);
            check.accept("optional: with no pump anywhere two terminals make a line, and nothing flows: " + text(data, level, start),
                    data.line(start) != null && data.flow(level, data.line(start)) == 0 && text(data, level, start).equals("no_supply "));
            IFluidHandler from = tank(level, start.west(4), 8000), to = tank(level, end.east(4), 0);
            pipes(player, level, start.west(4), Direction.EAST, 1);
            pipes(player, level, end, Direction.EAST, 3);
            BlockPos pump = start.west(2), motor = pumped(level, pump, Direction.EAST, 128);
            pipes(player, level, pump, Direction.EAST, 1);
            tick(level, a, b, 10);
            data.step(level, now += 20);
            data.lookForBooster(level, start);
            data.step(level, now += 20);
            for (int i = 0; i < 20 + length / 20; i++) { tick(level, a, b, 20); tick(level, c, d, 20); data.step(level, now += 20); }
            PipelineData.Line l = data.line(start);
            int flow = l == null ? -1 : data.flow(level, l), came = to.getFluidInTank(0).getAmount();
            check.accept("optional: " + length + " blocks on a mechanical pump alone: " + flow + " mB per tick, " + came + " mB arrive " + text(data, level, start),
                    l != null && l.pumps.isEmpty() && l.start == start.asLong() && came > 0 && flow == (length > 750 ? 64 * 750 / length : 64) && text(data, level, start).contains("slower") == length > 750);
            // the pump stops, and with it the line
            turn(level, pump, 0);
            data.lookForBooster(level, start);
            int left = from.getFluidInTank(0).getAmount();
            from.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            data.step(level, now += 20);
            check.accept("input: the pump stands still and nothing more leaves the tank: " + data.booster(start), data.booster(start).state() == Booster.State.STILL && from.getFluidInTank(0).getAmount() == Math.min(8000, left + 1000));
            level.setBlock(start.west(4), Blocks.AIR.defaultBlockState(), 3);
            data.lookForBooster(level, start);
            check.accept("input: the tank gone and the pump still, the line stands", data.flow(level, data.line(start)) == 0);
            if (length > 750) { // a pump on the line brings it up
                turn(level, pump, 128);
                data.lookForBooster(level, start);
                int alone = data.flow(level, data.line(start));
                BlockPos mid = start.east(400);
                for (int i = 0; i < 3; i++) level.setBlock(mid.east(i), Blocks.AIR.defaultBlockState(), 3);
                BigPumps.testPlace(level, mid.east(), Direction.EAST);
                data.settle(level);
                PipelineData.Line with = data.line(start);
                if (with != null) PipelineSelfTest.spin(level, with, 128);
                int more = with == null ? -1 : data.flow(level, with);
                check.accept("optional: a pump on the line raises " + alone + " to " + more, with != null && with.whole && with.pumps.size() == 1 && more > alone);
            }
            for (int i = 0; i <= length + 1; i++) for (int y = 0; y < 2; y++) for (int z = -1; z < 2; z++) if (!level.getBlockState(start.offset(i, y, z)).isAir()) level.setBlock(start.offset(i, y, z), Blocks.AIR.defaultBlockState(), 18);
            for (BlockPos p : BlockPos.betweenClosed(a, start.offset(-1, 2, 2))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            for (BlockPos p : BlockPos.betweenClosed(end.offset(1, -1, -2), d)) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            data.step(level, now += 20);
        }
        // the pump at the other end: the line turns that way by itself
        BlockPos o = new BlockPos(2500, 80, 1020), end = bare(level, o, 20);
        BlockPos a = end.offset(1, -1, -2), b = end.offset(6, 2, 2);
        for (BlockPos p : BlockPos.betweenClosed(a, b)) level.setBlock(p, p.getY() == 79 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 18);
        player.setPos(end.getX() + 2.5, 80, end.getZ() + 2.5);
        data.settle(level);
        tank(level, end.east(4), 8000);
        PipelineSelfTest.click(player, level, end.east(4), Direction.WEST, item("create:fluid_pipe", 1), false);
        pumped(level, end.east(2), Direction.WEST, 128);
        PipelineSelfTest.click(player, level, end.east(2), Direction.WEST, item("create:fluid_pipe", 1), false);
        tick(level, a, b, 10);
        long now = 90_000_000;
        for (int i = 0; i < 12; i++) { tick(level, a, b, 20); data.step(level, now += 20); }
        PipelineData.Line l = data.line(o);
        check.accept("optional: the pump put at the far terminal turns the line round: " + (l != null && l.start == end.asLong()) + ", " + (l == null ? 0 : l.inPipe() + l.atStart + l.atEnd), l != null && l.start == end.asLong() && l.inPipe() + l.atStart + l.atEnd > 0);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(0, 0, -1), b)) if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        data.step(level, now += 20);
    }

    private static void taps(ServerLevel level, ServerPlayer player, BiConsumer<String, Boolean> check) {
        PipelineData data = PipelineData.of(level);
        BlockPos o = new BlockPos(2560, 80, 900), a = o.offset(-3, -1, -14), b = o.offset(24, 6, 6);
        clear(level, a, b, 79);
        BlockPos end = PipelineSelfTest.build(level, o, 16, 100);
        data.settle(level);
        PipelineData.Line l = data.line(o);
        PipelineSelfTest.spin(level, l, 128);
        long now = 60_000_000;
        l.fill(new FluidStack(Fluids.WATER, 100_000), true);
        for (int i = 0; i < 5; i++) l.move(data.clock = now += 20, 512);
        player.setPos(o.getX() + 12.5, 80, o.getZ() - 3.5);
        player.setYRot(0);
        BlockPos pipe = o.east(12), at = pipe.north();
        // into the line: where a pipe was taken out
        level.setBlock(pipe, Blocks.AIR.defaultBlockState(), 3);
        var tap = item("tfmgpetro:pipeline_tap", 3);
        PipelineSelfTest.click(player, level, pipe.west(), Direction.EAST, tap, false);
        boolean refused = level.getBlockState(pipe).isAir() && tap.getCount() == 3;
        PipelineSelfTest.click(player, level, pipe.west(), Direction.EAST, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        data.settle(level);
        check.accept("tap: does not go into the line in place of a pipe, and the line is whole again after", refused && data.line(o) == l && l.whole);
        PipelineSelfTest.click(player, level, pipe, Direction.NORTH, tap, false);
        BlockState s = level.getBlockState(at);
        check.accept("tap: goes on the side: " + s, s.getBlock() instanceof TapBlock && s.getValue(TapBlock.FACING) == Direction.NORTH && !s.getValue(TapBlock.UPRIGHT) && tap.getCount() == 2);
        if (!(level.getBlockEntity(at) instanceof TapBlockEntity t)) return;
        // dyed with the line
        PipelineSelfTest.click(player, level, pipe.east(), Direction.UP, item("minecraft:red_dye", 1), false);
        check.accept("tap: takes the color of the line", level.getBlockState(at).getValue(Dyeable.COLOR) == 15 && level.getBlockState(pipe).getValue(Dyeable.COLOR) == 15);
        // a branch laid straight on from it, all by clicks: four pipes, a pump, a pipe, a terminal
        PipelineSelfTest.click(player, level, at, Direction.NORTH, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        t.step(level);
        String early = t.status().getContents().toString();
        PipelineSelfTest.click(player, level, at.north(), Direction.NORTH, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        BigPumps.testPlace(level, at.north(4), Direction.NORTH);
        PipelineSelfTest.click(player, level, at.north(5), Direction.NORTH, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        PipelineSelfTest.click(player, level, at.north(6), Direction.UP, new ItemStack(Pipelines.TERMINAL_ITEM.get()), false);
        data.settle(level);
        PipelineData.Line branch = data.line(at.north(7));
        check.accept("tap: a pipeline laid from it is a branch without a terminal there: " + (branch == null ? "none " : branch.length + " blocks ") + level.getBlockState(at.north(7)) + " " + early,
                branch != null && branch.whole && branch.start == at.asLong() && branch.pumps.size() == 1 && early.contains("tap.branch"));
        if (branch != null) {
            PipelineSelfTest.spin(level, branch, 128);
            t.dial(100);
            int arrived = 0;
            for (int i = 0; i < 20; i++) {
                data.clock = now += 20;
                l.fill(new FluidStack(Fluids.WATER, 100_000), true);
                l.move(now, 512);
                l.drain(1_000_000, true);
                t.step(level);
                branch.move(now, data.flow(level, branch));
                arrived += branch.drain(1_000_000, true).getAmount();
            }
            check.accept("tap: 100 mB per tick go into the branch and arrive, " + arrived, t.taken() == 100 && arrived >= 30_000);
            // a wrench on the far terminal would push it back into the tap
            PipelineSelfTest.click(player, level, at.north(7), Direction.UP, item("create:wrench", 1), false);
            data.settle(level);
            check.accept("tap: a branch cannot be turned around", data.line(at.north(7)) == branch && branch.whole);
        }
        // before the pump of an old line there is no pressure at all
        BlockPos low = o.east(1).north();
        PipelineSelfTest.click(player, level, o.east(1), Direction.NORTH, tap, false);
        if (level.getBlockEntity(low) instanceof TapBlockEntity dry) {
            l.move(data.clock = now += 20, 512);
            dry.step(level);
            check.accept("tap: on the wrong side of the pump it gives nothing and says so: " + dry.status().getContents(), dry.taken() == 0 && dry.status().getContents().toString().contains("tap.slack"));
        } else check.accept("tap: on the wrong side of the pump: not placed " + level.getBlockState(low), false);
        // on a pipe that goes up
        BlockPos u = o.offset(4, 0, 4);
        for (int i = 0; i < 3; i++) PipelineSelfTest.click(player, level, u.above(i - 1), Direction.UP, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        PipelineSelfTest.click(player, level, u.above(1), Direction.SOUTH, tap, false);
        check.accept("tap: on an upright pipe its saddle is upright too: " + level.getBlockState(u.offset(0, 1, 1)), level.getBlockState(u.offset(0, 1, 1)).getBlock() instanceof TapBlock && level.getBlockState(u.offset(0, 1, 1)).getValue(TapBlock.UPRIGHT));
        clear(level, a, b, -1);
        data.settle(level);
        check.accept("tap: nothing left after tearing it down", data.line(at) == null && data.line(end) == null && !data.isTap(at.asLong()));
    }

    /** Every open side leads somewhere or is free, and whatever is clicked onto an open end is joined to it. */
    private static void ends(ServerLevel level, ServerPlayer player, BiConsumer<String, Boolean> check) {
        PipelineData data = PipelineData.of(level);
        BlockPos o = new BlockPos(2600, 90, 900), a = o.offset(-8, -8, -8), b = o.offset(8, 8, 8);
        var random = net.minecraft.util.RandomSource.create(7);
        int clicks = 0, bends = 0;
        StringBuilder wrong = new StringBuilder();
        for (int round = 0; round < 60; round++) {
            clear(level, a, b, -100);
            BlockPos at = o;
            player.setYRot(90 * random.nextInt(4));
            player.setPos(o.getX() + 0.5, o.getY() + 12, o.getZ() + 0.5);
            level.setBlock(o.below(), Blocks.STONE.defaultBlockState(), 3);
            PipelineSelfTest.click(player, level, o.below(), Direction.UP, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
            Set<BlockPos> all = new java.util.HashSet<>(Set.of(o));
            for (int i = 0; i < 7; i++) {
                List<BlockPos> known = new ArrayList<>(all);
                BlockPos on = random.nextInt(4) == 0 ? known.get(random.nextInt(known.size())) : at;
                Direction d = Direction.values()[random.nextInt(6)];
                BlockPos to = on.relative(d);
                if (!level.getBlockState(to).isAir()) continue;
                boolean open = data.canJoin(on);
                PipelineSelfTest.click(player, level, on, d, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
                clicks++;
                if (!(level.getBlockState(to).getBlock() instanceof PipelineBlock)) { wrong.append("not placed "); continue; }
                all.add(to);
                if (open && !data.joined(on, to)) wrong.append("not joined ").append(on.subtract(o).toShortString()).append(' ').append(d).append("; ");
                at = to;
                for (BlockPos p : all) {
                    BlockState s = level.getBlockState(p);
                    int n = 0;
                    for (Direction x : Direction.values()) {
                        boolean side = s.getValue(PipelineBlock.side(x)), joined = data.joined(p, p.relative(x));
                        if (side) n++;
                        if (joined && !side || side && !joined && !level.getBlockState(p.relative(x)).isAir() && !level.getBlockState(p.relative(x)).is(Blocks.STONE)) wrong.append("drawn wrong ").append(s).append("; ");
                    }
                    if (n > 2) wrong.append("three ways; ");
                    if (n == 2 && PipelineBlock.straight(s) == null) bends++;
                }
            }
        }
        // the case of the picture: a pipe that lies alone beside a full one, and another on top of it
        clear(level, a, b, -100);
        for (int i = -1; i < 2; i++) { level.setBlock(o.east(i), Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, o.east(i), Direction.WEST); }
        PipelineSelfTest.click(player, level, o, Direction.SOUTH, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        PipelineSelfTest.click(player, level, o.south(), Direction.UP, new ItemStack(Pipelines.PIPE_ITEM.get()), false);
        boolean onTop = data.joined(o.south(), o.south().above());
        check.accept("ends: " + clicks + " clicks on open ends, bends and dead ends, " + bends + " bends seen, all joined and drawn right " + wrong.substring(0, Math.min(300, wrong.length())), wrong.isEmpty() && bends > 50 && onTop);
        clear(level, a, b, -100);
        data.settle(level);
    }

    /** Girders clicked on the underside of a pipe. */
    private static void posts(ServerLevel level, ServerPlayer player, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(2640, 90, 900), a = o.offset(-3, -8, -3), b = o.offset(8, 3, 3);
        clear(level, a, b, 82);
        player.setPos(o.getX() + 0.5, 85, o.getZ() + 2.5);
        for (int i = 0; i < 4; i++) { level.setBlock(o.east(i), Pipelines.PIPE.get().defaultBlockState(), 3); PipelineBlock.connect(level, o.east(i), Direction.WEST); }
        var girders = item("create:metal_girder", 20);
        PipelineSelfTest.click(player, level, o.east(1), Direction.DOWN, girders, false);
        int n = 0;
        for (int y = 83; y < 90; y++) if (level.getBlockState(new BlockPos(o.getX() + 1, y, o.getZ())).is(block("create:metal_girder"))) n++;
        check.accept("girders: one click makes a post of " + n + " down to the ground, left " + girders.getCount() + ", the pipe holds on to it: " + level.getBlockState(o.east(1)).getValue(PipelineBlock.SUPPORT),
                n == 7 && girders.getCount() == 13 && level.getBlockState(o.east(1)).getValue(PipelineBlock.SUPPORT) == PipelineBlock.Support.GIRDER);
        PipelineSelfTest.click(player, level, o.east(3), Direction.DOWN, girders, true);
        check.accept("girders: sneaking places one", level.getBlockState(o.offset(3, -1, 0)).is(block("create:metal_girder")) && level.getBlockState(o.offset(3, -2, 0)).isAir() && girders.getCount() == 12);
        var few = item("create:metal_girder", 3);
        PipelineSelfTest.click(player, level, o, Direction.DOWN, few, false);
        boolean post = few.isEmpty() && level.getBlockState(o.below(4)).isAir();
        for (int y = 1; y <= 3; y++) post &= level.getBlockState(o.below(y)).is(block("create:metal_girder"));
        check.accept("girders: three in hand place three even with the ground seven blocks below", post);
        BlockPos big = o.offset(6, 0, 0);
        level.setBlock(big.above(), Blocks.STONE.defaultBlockState(), 3);
        PipelineSelfTest.click(player, level, big.above(), Direction.DOWN, new ItemStack(dev.trey.tfmgpetro.unit.Units.STEEL_PIPE_ITEM.get()), false);
        var truss = item("tfmg:steel_truss", 10);
        PipelineSelfTest.click(player, level, big, Direction.DOWN, truss, false);
        BlockState t = level.getBlockState(big.below(7));
        check.accept("girders: a steel truss under a big pipe too, upright: " + t, t.is(block("tfmg:steel_truss")) && t.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y && truss.getCount() == 3);
        clear(level, a, b, -100);
    }

    /** Trey's server: over 1,000 blocks from version 0.7.6, two pumps, blocksPerPump raised, terminals right at the tanks. The file has only what 0.7.6 wrote. */
    private static void old(ServerLevel level, BiConsumer<String, Boolean> check) {
        int had = Config.pipelineBlocksPerPump(), length = 1100;
        Config.pipelineBlocksPerPump(600);
        Config.pipelineLosses(Config.lossesByDefault("\tblocksPerPump = 600\n"));
        PipelineData now = PipelineData.of(level);
        BlockPos start = new BlockPos(2600, 70, 960), end = PipelineSelfTest.lay(level, start, length, 550);
        LargeTankBlockEntity from = PipelineSelfTest.tank(level, start.offset(-5, 0, -2), "tfmg:crude_oil", 100), to = PipelineSelfTest.tank(level, end.offset(1, 0, -2), "", 0);
        long t = 70_000_000;
        now.step(level, t);
        PipelineData.Line laid = now.line(start);
        for (long p : laid.pumps) if (level.getBlockEntity(BlockPos.of(p)) instanceof BigPumpBlockEntity b) b.setSpeed(128);
        laid.fill(new FluidStack(from.fluid().getFluid(), 40_000), true);
        now.step(level, t += 20);
        CompoundTag file = now.save(new CompoundTag(), level.registryAccess());
        Set<String> top = Set.of("Runs", "Lines", "Pumps", "Terminals", "Asleep"), line = Set.of("Start", "End", "Fluid", "AtStart", "AtEnd", "Due", "Amounts", "Kept");
        for (String k : List.copyOf(file.getAllKeys())) if (!top.contains(k)) file.remove(k);
        for (Tag x : file.getList("Lines", Tag.TAG_COMPOUND)) for (String k : List.copyOf(((CompoundTag) x).getAllKeys())) if (!line.contains(k)) ((CompoundTag) x).remove(k);
        PipelineData data = PipelineData.load(file, level.registryAccess());
        level.getDataStorage().set("tfmgpetro_pipelines", data); // as after the update
        data.step(level, t += 20);
        PipelineData.Line l = data.line(start);
        check.accept("old line: " + (l == null ? "not there" : l.length + " blocks with " + l.pumps.size() + " pumps") + " from a file of 0.7.6", l != null && l.whole && l.length == length && l.pumps.size() == 2 && data.isOld(start) && data.isOld(end));
        if (l != null) {
            long total = PipelineSelfTest.all(l, from, to);
            for (int i = 0; i < 60; i++) data.step(level, t += 20);
            int was = to.fluid().getAmount();
            for (int i = 0; i < 20; i++) data.step(level, t += 20);
            int rate = (to.fluid().getAmount() - was) / 400;
            check.accept("old line: runs on without a booster pump at its full " + rate + " mB per tick, none lost", rate == 512 && data.flow(level, l) == 512 && PipelineSelfTest.all(l, from, to) == total);
            String says = text(data, level, start);
            check.accept("old line: nobody asks for a booster: " + says, says.contains("brief_sends") && !says.contains("no_supply") && !says.contains("booster") && !PipelineTerminalBlock.remoteBoosterDry(level, start));
            PipelineData copy = PipelineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            check.accept("old line: still an old one after the next save", copy.isOld(start) && copy.isOld(end));
            // turned around it needs none either
            PipelineTerminalBlock.reverseFromPump(level, BlockPos.of(l.pumps.getFirst()), null);
            for (long p : l.pumps) if (level.getBlockEntity(BlockPos.of(p)) instanceof BigPumpBlockEntity b) b.setSpeed(128);
            data.step(level, t += 20);
            PipelineData.Line back = data.line(start);
            int there = to.fluid().getAmount();
            for (int i = 0; i < 5; i++) data.step(level, t += 20);
            check.accept("old line: turned around it still takes from the tank at its other end", back != null && back.whole && back.start == end.asLong() && to.fluid().getAmount() < there);
        }
        for (int i = 0; i <= length + 1; i++) for (int y = 0; y < 2; y++) for (int z = -1; z < 2; z++) if (!level.getBlockState(start.offset(i, y, z)).isAir()) level.setBlock(start.offset(i, y, z), Blocks.AIR.defaultBlockState(), 18);
        for (BlockPos c : new BlockPos[]{start.offset(-5, 0, -2), end.offset(1, 0, -2)}) for (BlockPos p : BlockPos.betweenClosed(c, c.offset(4, 4, 4))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        TankBuilder.of(level).endOfTick();
        data.step(level, t += 20);
        Config.pipelineBlocksPerPump(had);
        Config.pipelineLosses(false);
    }

    private FeedSelfTest() {}
}
