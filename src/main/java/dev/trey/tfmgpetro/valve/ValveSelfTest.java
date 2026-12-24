package dev.trey.tfmgpetro.valve;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.function.BiConsumer;

public final class ValveSelfTest {
    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(760, 80, 300);
        // valve on its own: a pipe that pulls as hard as it can still gets the set amount
        level.setBlock(o, Valves.VALVE.get().defaultBlockState().setValue(ControlValveBlock.FACING, Direction.EAST), 3);
        ControlValveBlockEntity v = (ControlValveBlockEntity) level.getBlockEntity(o);
        v.dial(137);
        var in = v.pipes(Direction.WEST);
        var out = v.pipes(Direction.EAST);
        long got = 0, put = 0;
        for (int i = 0; i < 200; i++) {
            put += in.fill(new FluidStack(Fluids.WATER, 5000), FluidAction.EXECUTE);
            v.tick();
            for (int k = 0; k < 3; k++) got += out.drain(1000, FluidAction.EXECUTE).getAmount();
        }
        check.accept("valve: lets exactly 137 mB per tick through, " + got + " in 200", got == 137 * 200);
        check.accept("valve: loses nothing", put == got + v.tank.getFluidAmount());
        v.stop(true);
        for (int i = 0; i < 10; i++) v.tick();
        check.accept("valve: shut is shut", out.drain(1000, FluidAction.EXECUTE).isEmpty() && v.pipes(Direction.UP) == null && out.fill(new FluidStack(Fluids.WATER, 10), FluidAction.EXECUTE) == 0);
        level.setBlock(o, Blocks.AIR.defaultBlockState(), 18);

        // manifold with Create pipes on three outlets, shares 50, 30, 20
        var pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:fluid_pipe")).defaultBlockState();
        level.setBlock(o, Valves.MANIFOLD.get().defaultBlockState().setValue(PipeBlock.WEST, true), 3);
        Direction[] to = {Direction.EAST, Direction.NORTH, Direction.UP};
        for (Direction d : to) level.setBlock(o.relative(d), pipe, 3);
        ManifoldBlockEntity m = (ManifoldBlockEntity) level.getBlockEntity(o);
        int[] shares = {50, 30, 20};
        for (int i = 0; i < 3; i++) m.share(to[i].get3DDataValue(), shares[i]);
        var into = m.pipes(Direction.WEST);
        long[] sum = new long[3];
        long all = 0;
        for (int i = 0; i < 1000; i++) {
            int n = 1 + i * 7 % 23, sim = into.fill(new FluidStack(Fluids.WATER, n), FluidAction.SIMULATE), real = into.fill(new FluidStack(Fluids.WATER, n), FluidAction.EXECUTE);
            if (sim != real) all = Long.MIN_VALUE / 2;
            all += real;
            for (int k = 0; k < 3; k++) sum[k] += m.pipes(to[k]).drain(1000, FluidAction.EXECUTE).getAmount();
        }
        boolean fair = sum[0] + sum[1] + sum[2] == all;
        for (int k = 0; k < 3; k++) fair &= Math.abs(sum[k] - all * shares[k] / 100.0) < 8;
        check.accept("manifold: shares of 50, 30 and 20 come out, " + sum[0] + ", " + sum[1] + ", " + sum[2] + " of " + all, fair);
        // first outlet blocked: the others get everything until they are full too
        long filled = 0;
        for (int i = 0; i < 40; i++) {
            filled += into.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            for (int k = 1; k < 3; k++) m.pipes(to[k]).drain(10_000, FluidAction.EXECUTE);
        }
        check.accept("manifold: a full outlet does not hold up the others, " + filled + " of 40000", filled == 40_000 && m.tanks[to[0].get3DDataValue()].getSpace() == 0);
        check.accept("manifold: nothing goes to sides that lead nowhere", m.tanks[Direction.SOUTH.get3DDataValue()].isEmpty() && m.tanks[Direction.DOWN.get3DDataValue()].isEmpty());
        for (Direction d : to) level.setBlock(o.relative(d), Blocks.AIR.defaultBlockState(), 18);
        level.setBlock(o, Blocks.AIR.defaultBlockState(), 18);
    }

    private ValveSelfTest() {}
}
