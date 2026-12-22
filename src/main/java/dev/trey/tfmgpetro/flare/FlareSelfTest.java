package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.function.BiConsumer;

public final class FlareSelfTest {
    public static void run(ServerLevel level, LargeTankBlockEntity tank, BiConsumer<String, Boolean> check) {
        BlockPos base = new BlockPos(440, 1, 105);
        for (int i = 0; i < 40; i++) level.setBlock(base.above(i), Flares.HULL.get().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos top = base.above(40);
        level.setBlock(top, Flares.CAP.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(top, Block.updateFromNeighbourShapes(level.getBlockState(top), level, top), Block.UPDATE_ALL);
        IFluidHandler foot = level.getCapability(Capabilities.FluidHandler.BLOCK, base, Direction.WEST);
        IFluidHandler middle = level.getCapability(Capabilities.FluidHandler.BLOCK, base.above(20), Direction.EAST);
        int max = Config.flareMaxPerTick() * 10;
        int gas = foot.fill(stack("tfmgpetro:tail_gas", 5000), FluidAction.EXECUTE), oil = middle.fill(stack("tfmg:crude_oil", 7000), FluidAction.EXECUTE);
        check.accept("flare burns two fluids at once through different pieces, refuses water", gas == 5000 && oil == 7000
                && foot.fill(stack("minecraft:water", 1000), FluidAction.EXECUTE) == 0);
        check.accept("flare stops at its limit of " + max + " mB per half second", foot.fill(stack("tfmgpetro:methane", 10 * max), FluidAction.EXECUTE) == max - 12000);
        FlareCapBlockEntity cap = (FlareCapBlockEntity) level.getBlockEntity(top);
        int before = FlareLights.of(level).count();
        cap.update(level, max);
        check.accept("full burn: intensity 15, wide cap, whole stack glows, on the long distance list", cap.intensity() == 15 && level.getBlockState(top).getValue(FlareCapBlock.WIDE)
                && level.getBlockState(base).getValue(FlareStackBlock.GLOW) == 3 && FlareLights.of(level).count() == before + 1);
        check.accept("intensity follows the flow: 40, 600, 4000 mB/t give " + FlareCapBlockEntity.intensityOf(400) + ", " + FlareCapBlockEntity.intensityOf(6000) + ", "
                + FlareCapBlockEntity.intensityOf(40000), FlareCapBlockEntity.intensityOf(400) < FlareCapBlockEntity.intensityOf(6000) && FlareCapBlockEntity.intensityOf(40000) == 15);
        for (int i = 0; i < 11; i++) cap.update(level, 0);
        check.accept("goes out after five seconds without fuel", cap.intensity() == 0 && level.getBlockState(base).getValue(FlareStackBlock.GLOW) == 0 && FlareLights.of(level).count() == before);
        cap.update(level, 100);
        level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check.accept("breaking a lit cap clears it", FlareLights.of(level).count() == before && level.getBlockState(base).getValue(FlareStackBlock.GLOW) == 0);
        for (int i = 0; i < 41; i++) level.setBlock(base.above(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static FluidStack stack(String id, int amount) { return new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)), amount); }
    private FlareSelfTest() {}
}
