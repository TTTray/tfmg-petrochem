package dev.trey.tfmgpetro.arm;

import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.function.BiConsumer;

/** Swinging to a real contraption is checked in the screenshot test, where the world ticks. */
public final class ArmSelfTest {
    public static void run(net.minecraft.server.level.ServerLevel level, BiConsumer<String, Boolean> check) {
        FluidTank a = new FluidTank(10_000), b = new FluidTank(3_500);
        a.fill(new FluidStack(Fluids.WATER, 5_000), FluidAction.EXECUTE);
        int n = 0;
        for (int i = 0; i < 6; i++) n += ArmBlockEntity.move(a, b, 1000);
        FluidTank lava = new FluidTank(1000);
        lava.fill(new FluidStack(Fluids.LAVA, 500), FluidAction.EXECUTE);
        check.accept("arm: moves what fits and nothing more", n == 3_500 && a.getFluidAmount() == 1_500 && b.getFluidAmount() == 3_500 && ArmBlockEntity.move(a, lava, 1000) == 0 && a.getFluidAmount() == 1_500);
        check.accept("arm: knows how far it reaches", ArmBlockEntity.reaches(new Vec3(3, 1, 0)) && !ArmBlockEntity.reaches(new Vec3(6, 0, 0)) && !ArmBlockEntity.reaches(new Vec3(0, 2, 0)));
        var foot = new net.minecraft.core.BlockPos(760, 80, 330);
        level.setBlock(foot, Arms.ARM.get().defaultBlockState(), 3);
        check.accept("arm: a cogwheel that takes " + com.simibubi.create.api.stress.BlockStressValues.getImpact(Arms.ARM.get()) + " SU per RPM and does nothing without rotation",
                com.simibubi.create.content.kinetics.simpleRelays.ICogWheel.isSmallCog(level.getBlockState(foot)) && com.simibubi.create.api.stress.BlockStressValues.getImpact(Arms.ARM.get()) == dev.trey.tfmgpetro.Config.armStress()
                        && level.getBlockEntity(foot) instanceof ArmBlockEntity arm && arm.pace() == 0);
        level.setBlock(foot, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
        // port, two pipes round a corner, tank; and a tank that only stands near, in front of the port
        net.minecraft.core.BlockPos o = new net.minecraft.core.BlockPos(760, 80, 340);
        var pipe = block("create:fluid_pipe");
        for (var d : net.minecraft.core.Direction.values()) pipe = pipe.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d), false);
        var w = net.minecraft.world.level.block.PipeBlock.WEST;
        var e = net.minecraft.world.level.block.PipeBlock.EAST;
        level.setBlock(o, block("create:portable_fluid_interface").setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, net.minecraft.core.Direction.WEST), 18);
        level.setBlock(o.west(), block("create:fluid_tank"), 18);
        check.accept("arm: a port without a tank feeds nothing", level.getBlockState(o).is(Ports.PORTS) && Ports.tanks(level, o, FluidStack.EMPTY).isEmpty());
        level.setBlock(o.east(), pipe.setValue(w, true).setValue(net.minecraft.world.level.block.PipeBlock.SOUTH, true), 18);
        level.setBlock(o.east().south(), pipe.setValue(net.minecraft.world.level.block.PipeBlock.NORTH, true).setValue(e, true), 18);
        level.setBlock(o.east(2).south(), block("create:fluid_tank"), 18);
        var feeds = Ports.tanks(level, o, FluidStack.EMPTY);
        a.fill(new FluidStack(Fluids.WATER, 5_000), FluidAction.EXECUTE);
        check.accept("arm: a port feeds the tank at the end of its pipes", feeds.size() == 1 && ArmBlockEntity.move(a, feeds.getFirst(), 1000) == 1000);
        for (var p : new net.minecraft.core.BlockPos[]{o, o.west(), o.east(), o.east().south(), o.east(2).south()}) level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 18);
    }

    private static net.minecraft.world.level.block.state.BlockState block(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id)).defaultBlockState();
    }

    private ArmSelfTest() {}
}
