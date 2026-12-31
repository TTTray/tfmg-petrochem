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
        BlockPos neck = base.above(20);
        var pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:fluid_pipe")).defaultBlockState();
        boolean bare = FlareStackBlock.pipeSides(level, neck) == 0;
        level.setBlock(neck.east(), pipe, 3);
        int joined = FlareStackBlock.pipeSides(level, neck);
        level.setBlock(neck.east(), Blocks.AIR.defaultBlockState(), 3);
        check.accept("a slim stack has a neck only on the side a pipe comes in: " + bare + " " + joined, bare && joined == 1 << Direction.EAST.get2DDataValue() && FlareStackBlock.pipeSides(level, neck) == 0);
        check.accept("flare burns two fluids at once through different pieces, refuses water", gas == 5000 && oil == 7000
                && foot.fill(stack("minecraft:water", 1000), FluidAction.EXECUTE) == 0);
        check.accept("flare stops at its limit of " + max + " mB per half second", foot.fill(stack("tfmgpetro:methane", 10 * max), FluidAction.EXECUTE) == max - 12000);
        FlareCapBlockEntity cap = (FlareCapBlockEntity) level.getBlockEntity(top);
        int before = FlareLights.of(level).count();
        cap.update(level, max);
        check.accept("full burn: intensity 15, wide cap, whole stack glows, on the long distance list", cap.intensity() == 15 && level.getBlockState(top).getValue(FlareCapBlock.WIDE)
                && level.getBlockState(base).getValue(FlareStackBlock.GLOW) == 3 && FlareLights.of(level).count() == before + 1);
        check.accept("intensity follows the flow: 40, 600, 4000 mB/t give " + FlareCapBlockEntity.intensityOf(400, Config.flareMaxPerTick()) + ", " + FlareCapBlockEntity.intensityOf(6000, Config.flareMaxPerTick()) + ", "
                + FlareCapBlockEntity.intensityOf(40000, Config.flareMaxPerTick()), FlareCapBlockEntity.intensityOf(400, Config.flareMaxPerTick()) < FlareCapBlockEntity.intensityOf(6000, Config.flareMaxPerTick()) && FlareCapBlockEntity.intensityOf(40000, Config.flareMaxPerTick()) == 15);
        for (int i = 0; i < 11; i++) cap.update(level, 0);
        boolean thirds = true;
        for (int i = 0; i < 40; i++) thirds &= level.getBlockState(base.above(i)).getValue(FlareStackBlock.SECTION) == Math.floorMod(base.getY() + i, 3);
        check.accept("a stack from before gets its flanges every third block once lit", thirds);
        check.accept("goes out after five seconds without fuel", cap.intensity() == 0 && level.getBlockState(base).getValue(FlareStackBlock.GLOW) == 0 && FlareLights.of(level).count() == before);
        cap.update(level, 100);
        level.setBlock(top, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check.accept("breaking a lit cap clears it", FlareLights.of(level).count() == before && level.getBlockState(base).getValue(FlareStackBlock.GLOW) == 0);
        // a pump that feeds it every tick, right before it looks: never lit in 0.7.0
        level.setBlock(top, Flares.CAP.get().defaultBlockState().setValue(FlareCapBlock.WIDE, true), Block.UPDATE_ALL);
        cap = (FlareCapBlockEntity) level.getBlockEntity(top);
        for (int i = 0; i < 3; i++) {
            foot.fill(stack("tfmgpetro:jet_fuel", 1024), FluidAction.EXECUTE);
            cap.look(level);
        }
        check.accept("lights when fuel comes in right before it looks: " + cap.status().getString(), cap.intensity() > 0);
        cap.apply(new FlarePanel.Settings(50, 200, 50, 1));
        check.accept("settings: redstone only, no signal, takes nothing", foot.fill(stack("tfmgpetro:jet_fuel", 100), FluidAction.EXECUTE) == 0);
        level.setBlock(base.west(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(base.west(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        cap.look(level);
        check.accept("settings: signal at the foot turns it on", cap.getTankCapacity(0) == 2000 && cap.on());
        check.accept("settings: lights at 50% and stops at 45%", !cap.wantsFrom(49) && cap.wantsFrom(50) && cap.wantsFrom(46) && !cap.wantsFrom(45));
        var copy = (FlareCapBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(top, level.getBlockState(top), cap.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        check.accept("settings are saved", copy != null && copy.limit() == 200 && copy.startPercent() == 50);
        level.setBlock(base.west(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(base.west(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(top, Flares.CAP.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(top, Flares.CAP.get().defaultBlockState().setValue(FlareCapBlock.WIDE, true), Block.UPDATE_ALL);
        level.setBlock(base, Flares.BASE.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(base, Block.updateFromNeighbourShapes(level.getBlockState(base), level, base), Block.UPDATE_ALL);
        cap = (FlareCapBlockEntity) level.getBlockEntity(top);
        cap.apply(new FlarePanel.Settings(95, 4000, 100, 0));
        cap.look(level);
        boolean in = cap.on();
        for (Direction d : Direction.Plane.HORIZONTAL) in &= level.getCapability(Capabilities.FluidHandler.BLOCK, base, d) != null;
        check.accept("base: wide under a hull, fuel from four sides", in && level.getBlockState(base).getValue(FlareCapBlock.WIDE) && cap.limit() == 4000);
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
        boolean four = true;
        for (Direction d : Direction.Plane.HORIZONTAL) four &= level.getBlockState(base.relative(d)).getBlock() instanceof FlareInletBlock && level.getCapability(Capabilities.FluidHandler.BLOCK, base.relative(d), d) != null
                && dev.trey.tfmgpetro.tank.LargeTanks.takesPipes(level.getBlockState(base.relative(d)));
        check.accept("base: a wide one has inlets under its flanges", four);
        cap.update(level, 20000);
        boolean lit = cap.intensity() > 0;
        BlockPos lever = base.north(2);
        level.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                .setValue(net.minecraft.world.level.block.LeverBlock.FACING, Direction.NORTH).setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        boolean stays = level.getBlockState(lever).canSurvive(level, lever);
        cap.look(level);
        check.accept("base: a lever on the control box shuts it at once: " + cap.status().getString(), stays && lit && cap.intensity() == 0 && !cap.on() && level.getBlockState(base).getValue(FlareBaseBlock.POWERED));
        // dust of a given strength
        level.setBlock(lever.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        StringBuilder levels = new StringBuilder();
        boolean right = true;
        for (int power : new int[]{0, 1, 5, 10, 14}) {
            level.setBlock(lever, Blocks.REDSTONE_WIRE.defaultBlockState().setValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER, power)
                    .setValue(net.minecraft.world.level.block.RedStoneWireBlock.SOUTH, net.minecraft.world.level.block.state.properties.RedstoneSide.SIDE)
                    .setValue(net.minecraft.world.level.block.RedStoneWireBlock.NORTH, net.minecraft.world.level.block.state.properties.RedstoneSide.SIDE), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            cap.look(level);
            levels.append(' ').append(power).append("=").append(cap.limit());
            right &= cap.on() && cap.limit() == 4000 * (15 - power) / 15;
        }
        check.accept("base: dust sets the level, mB/t:" + levels, right && level.getBlockState(base.north()).canRedstoneConnectTo(level, base.north(), Direction.SOUTH));
        level.setBlock(lever, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(lever.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        cap.look(level);
        IFluidHandler flange = level.getCapability(Capabilities.FluidHandler.BLOCK, base.west(), Direction.WEST);
        check.accept("base: full blast again without a signal, fuel goes in at the flange", cap.on() && cap.limit() == 4000 && flange.isFluidValid(0, stack("tfmgpetro:jet_fuel", 50)));
        level.destroyBlock(base.north(), false);
        boolean gone = !(level.getBlockState(base).getBlock() instanceof FlareBaseBlock);
        for (Direction d : Direction.Plane.HORIZONTAL) gone &= level.getBlockState(base.relative(d)).isAir();
        check.accept("base: breaking a flange takes the base and all inlets", gone);
        var mechanism = level.getRecipeManager().byKey(ResourceLocation.parse("tfmg:sequenced_assembly/steel_mechanism")).orElseThrow().value();
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[selftest] steel mechanism is made by {} out of {}", mechanism.getClass().getSimpleName(), mechanism.getIngredients().stream().map(g -> g.getItems()[0].getItem().toString()).toList());
        var small = new FlareCapBlockEntity(top, Flares.CAP.get().defaultBlockState());
        check.accept("small cap: 500 mB/t, from 80% full, flame " + FlareLights.height(1, false, 100) + " against " + FlareLights.height(1, true, 100) + " blocks",
                small.limit() == Config.smallFlareMaxPerTick() && small.startPercent() == 80 && FlareLights.height(1, false, 100) < 5 && FlareLights.height(1, true, 100) <= 20);
        for (int i = 0; i < 41; i++) level.setBlock(base.above(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static FluidStack stack(String id, int amount) { return new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(id)), amount); }
    private FlareSelfTest() {}
}
