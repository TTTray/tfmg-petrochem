package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.pipeline.SorterBlock;
import dev.trey.tfmgpetro.pipeline.SorterBlockEntity;
import net.createmod.catnip.platform.NeoForgeCatnipServices;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

/** A piece of the chosen fluid over each outlet of a sorting valve. */
final class SorterRenderer implements BlockEntityRenderer<SorterBlockEntity> {
    @Override
    public void render(SorterBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (int i = 0; i < 3; i++) {
            if (at.filter(i).isEmpty()) continue;
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            // front, left, right; seen from above
            pose.mulPose(Axis.YP.rotationDegrees(-at.getBlockState().getValue(SorterBlock.FACING).toYRot() + (i == 1 ? 90 : i == 2 ? -90 : 0)));
            NeoForgeCatnipServices.FLUID_RENDERER.renderFluidBox(at.filter(i), -1.6F / 16, 5.6F / 16, 4.2F / 16, 1.6F / 16, 6.6F / 16, 7.4F / 16, buffers, pose, light, false, false);
            pose.popPose();
        }
    }
}
