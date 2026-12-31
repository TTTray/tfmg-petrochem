package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import dev.trey.tfmgpetro.well.FracBlock;
import dev.trey.tfmgpetro.well.FracBlockEntity;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;

/** Pump head: three plungers, a third of a turn apart. Mixer: Create's whisk. */
final class FracRenderer implements BlockEntityRenderer<FracBlockEntity> {
    static final ModelResourceLocation PLUNGER = BigPumpRenderer.model("frac_plunger");

    @Override
    public void render(FracBlockEntity f, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction front = f.getBlockState().getValue(FracBlock.HORIZONTAL_FACING), side = front.getClockWise();
        RigRenderer.shaft(f, side, pose, buffers, light);
        RigRenderer.shaft(f, side.getOpposite(), pose, buffers, light);
        float turn = AnimationTickHolder.getRenderTime(f.getLevel()) * f.getSpeed() * 0.3F % 360;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        pose.translate(-0.5, 0, -0.5);
        if (((FracBlock) f.getBlockState().getBlock()).mixer) CachedBuffers.partial(AllPartialModels.MECHANICAL_MIXER_HEAD, f.getBlockState()).translate(0, 1.05, 0).translate(0.5, 0, 0.5).rotateYDegrees(turn).translate(-0.5, 0, -0.5).light(light).renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
        else for (int i = 0; i < 3; i++) {
            pose.pushPose();
            pose.translate((2 + 4 * i) / 16.0, 0, Math.sin(Math.toRadians(turn + 120 * i)) * 1.1 / 16); // in and out of the fluid end
            BigPumpRenderer.draw(PLUNGER, pose, buffers, light, overlay);
            pose.popPose();
        }
        pose.popPose();
    }
}
