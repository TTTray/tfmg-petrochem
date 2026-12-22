package dev.trey.tfmgpetro;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** How tall a TFMG distillation tower must be for what is in it. */
public final class TowerRules {
    private static final ResourceLocation OUTPUT = ResourceLocation.fromNamespaceAndPath("tfmg", "steel_distillation_output");
    private static final TagKey<Block> PIPE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("tfmg", "industrial_pipe"));
    private static final int MOST_OUTPUTS = 6, TALLEST = 64;

    /** Output blocks above the controller. The first sits right on it, the rest have at least one pipe below them. */
    public static List<BlockPos> findOutputs(Level level, BlockPos controller) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos.MutableBlockPos p = controller.mutable();
        int pipes = 1;
        for (int i = 0; i < TALLEST && out.size() < MOST_OUTPUTS; i++) {
            BlockState s = level.getBlockState(p.move(0, 1, 0));
            if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).equals(OUTPUT)) {
                if (pipes == 0) break;
                out.add(p.immutable());
                pipes = 0;
            } else if (s.is(PIPE) && !out.isEmpty()) pipes++;
            else break;
        }
        return out;
    }

    /** @param pipes fewest pipes between two outputs  @param top height the tank must reach, counted from the controller */
    public record Result(boolean special, int outputs, int pipes, int needed, int top, int tank) {
        public boolean ok() { return pipes >= needed && tank >= top; }

        public void describe(List<Component> tooltip) {
            if (!special || outputs == 0) return;
            if (pipes < needed) {
                add(tooltip, Component.translatable("tfmgpetro.tower.short", pipes, needed), ChatFormatting.RED);
                add(tooltip, Component.translatable("tfmgpetro.tower.height", height(outputs, needed)), ChatFormatting.GRAY);
            } else if (tank < top) add(tooltip, Component.translatable("tfmgpetro.tower.tank", top, tank), ChatFormatting.RED);
            else add(tooltip, Component.translatable("tfmgpetro.tower.ok", top), ChatFormatting.GREEN);
        }

        private static void add(List<Component> tooltip, MutableComponent line, ChatFormatting color) {
            tooltip.add(Component.literal("     ").append(line.withStyle(color)));
        }
    }

    public static int height(int outputs, int pipes) { return 1 + outputs + pipes * Math.max(0, outputs - 1); }

    public static int spacing(FluidStack fluid) {
        return fluid.isEmpty() ? 1 : Config.towerSpacing(BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString());
    }

    public static Result check(BlockPos controller, List<BlockPos> outputs, FluidStack fluid, int tankTop) {
        int needed = spacing(fluid), fewest = 99;
        for (int i = 1; i < outputs.size(); i++) fewest = Math.min(fewest, outputs.get(i).getY() - outputs.get(i - 1).getY() - 1);
        int top = outputs.isEmpty() ? 1 : outputs.getLast().getY() - controller.getY() + 1;
        // Ordinary towers keep TFMG's own height rule and nothing more.
        return new Result(needed > 1, outputs.size(), fewest, needed, needed > 1 ? top : 0, tankTop - controller.getY() + 1);
    }

    private TowerRules() {}
}
