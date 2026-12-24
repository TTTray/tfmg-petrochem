package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.pipeline.PipelineBlock;
import dev.trey.tfmgpetro.pipeline.PipelineWindow;
import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.PipeBlock;

/** The oil behind the glass of a pipeline window. */
final class PipelineWindowRenderer implements BlockEntityRenderer<PipelineWindow> {
    @Override
    public void render(PipelineWindow window, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var s = window.getBlockState();
        if (window.fluid.isEmpty() || !s.getValue(PipelineBlock.WINDOW)) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        if (s.getValue(PipeBlock.EAST)) pose.mulPose(Axis.YP.rotationDegrees(90));
        boolean upright = s.getValue(PipeBlock.UP);
        if (upright) pose.mulPose(Axis.XP.rotationDegrees(90));
        // filled to just above the middle; a riser is full
        box(window, 4.1F, -3.5F, upright ? 3.5F : 1.6F, buffers, pose, light);
        box(window, 2.6F, -4.9F, upright ? 4.9F : -3.4F, buffers, pose, light);
        pose.popPose();
    }

    private static void box(PipelineWindow w, float half, float low, float high, MultiBufferSource buffers, PoseStack pose, int light) {
        NeoForgeCatnipServices.FLUID_RENDERER.renderFluidBox(w.fluid, -half / 16, low / 16, -0.5F, half / 16, high / 16, 0.5F, buffers, pose, light, false, false);
    }

    @Override public int getViewDistance() { return 48; }
}
