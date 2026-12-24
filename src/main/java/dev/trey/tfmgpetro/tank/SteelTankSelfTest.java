package dev.trey.tfmgpetro.tank;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** TFMG's steel tank goes through the same things as it is and with less work, and has to end up the same every time. */
final class SteelTankSelfTest {
    private static BlockState block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState(); }

    private static void tick(ServerLevel l, BlockPos o, int h, int times) {
        for (int i = 0; i < times; i++) for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, 0, -1), o.offset(4, h, 4)))
            if (l.getBlockEntity(p) instanceof SmartBlockEntity b) b.tick();
    }

    private static String look(ServerLevel l, BlockPos o, int h) {
        StringBuilder s = new StringBuilder();
        for (BlockPos p : new BlockPos[]{o, o.offset(1, 1, 1), o.offset(2, h - 1, 2)}) {
            var t = (FluidTankBlockEntity) l.getBlockEntity(p);
            var c = t == null ? null : t.getControllerBE();
            s.append(t == null ? "none" : t.getClass().getSimpleName().length() + ":" + (c == null ? "lost" : c.getTankInventory().getFluidAmount() + "/" + c.getTankInventory().getCapacity() + " " + c.getWidth() + "x" + c.getHeight()));
            BlockState b = l.getBlockState(p);
            s.append(" signal ").append(b.getAnalogOutputSignal(l, p)).append(" light ").append(b.getLightEmission(l, p)).append("; ");
        }
        return s.toString();
    }

    private static List<String> story(ServerLevel l, BlockPos o, long[] told) {
        List<String> out = new ArrayList<>();
        int h = 5;
        Block watch = Blocks.COMPARATOR;
        BlockState steel = block("tfmg:steel_fluid_tank");
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(2, h - 1, 2))) l.setBlock(p, steel, 3);
        tick(l, o, h, 30);
        out.add("built: " + look(l, o, h));
        l.setBlock(o.offset(3, -1, 1), Blocks.STONE.defaultBlockState(), 3);
        l.setBlock(o.offset(3, 0, 1), watch.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST), 3);
        IFluidHandler in = l.getCapability(Capabilities.FluidHandler.BLOCK, o.offset(2, 1, 1), null);
        int all = in.getTankCapacity(0), sum = 0;
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 400; i++) {
            int n = r.nextInt(3000);
            long q = System.nanoTime();
            sum += r.nextInt(5) < (i < 250 ? 4 : 1) ? in.fill(new FluidStack(Fluids.LAVA, n), FluidAction.EXECUTE) : -in.drain(n, FluidAction.EXECUTE).getAmount();
            told[0] += System.nanoTime() - q;
            if (i % 40 == 39) {
                // a comparator is asked to look by the tank; its own turn comes with a scheduled tick, so what it will read is checked here
                boolean asked = l.getBlockTicks().hasScheduledTick(o.offset(3, 0, 1), watch);
                tick(l, o, h, 2);
                out.add("step " + i + ": " + look(l, o, h) + " kept " + (sum == in.getFluidInTank(0).getAmount()) + " asked " + asked);
            }
        }
        tick(l, o, h, 30);
        out.add("rest: " + look(l, o, h));
        // a distillation controller on the side makes it a tower, and a tank again when it goes
        BlockPos side = o.offset(1, 1, -1);
        BlockState tower = block("tfmg:steel_distillation_controller");
        for (Direction d : Direction.Plane.HORIZONTAL) if (tower.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, d).canSurvive(l, side)) tower = tower.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, d);
        l.setBlock(side, tower, 3);
        tick(l, o, h, 30);
        out.add("tower: " + isTower(l, o));
        l.setBlock(side, Blocks.AIR.defaultBlockState(), 3);
        tick(l, o, h, 30);
        out.add("tank again: " + isTower(l, o) + " " + look(l, o, h));
        // taking out a block splits it, putting it back joins it
        l.setBlock(o.offset(1, 2, 1), Blocks.AIR.defaultBlockState(), 3);
        tick(l, o, h, 30);
        out.add("split: " + look(l, o, h));
        l.setBlock(o.offset(1, 2, 1), steel, 3);
        tick(l, o, h, 40);
        out.add("joined: " + look(l, o, h));
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-1, -1, -1), o.offset(4, h, 4))) l.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
        return out;
    }

    private static boolean isTower(ServerLevel l, BlockPos o) {
        try {
            var c = ((FluidTankBlockEntity) l.getBlockEntity(o)).getControllerBE();
            return c.getClass().getField("isDistillationTower").getBoolean(c);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(800, 80, 400);
        long[] was = new long[1], is = new long[1];
        Config.fasterSteelTanks(false);
        List<String> before = story(l, o, was);
        Config.fasterSteelTanks(true);
        List<String> after = story(l, o, is);
        boolean same = before.size() == after.size();
        for (int i = 0; same && i < before.size(); i++) if (!before.get(i).equals(after.get(i))) {
            same = false;
            dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] steel tank was '{}' is '{}'", before.get(i), after.get(i));
        }
        dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] steel tank story: {}", String.join(" | ", after));
        check.accept("steel tank: fluid, comparators, light, tower, split and join come out the same with less work, " + was[0] / 400_000 + " to " + is[0] / 400_000 + " microseconds a stroke",
                same && after.stream().noneMatch(s -> s.contains("kept false")) && after.contains("tower: true") && was[0] > is[0]);
    }

    private SteelTankSelfTest() {}
}
