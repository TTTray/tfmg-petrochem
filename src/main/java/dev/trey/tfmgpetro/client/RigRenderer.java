package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.trey.tfmgpetro.well.RigBlockEntity;
import dev.trey.tfmgpetro.well.RigBlock;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;

/** The turning table and the string of pipes down to the ground, and the shaft ends of rig and wellhead. */
final class RigRenderer implements BlockEntityRenderer<RigBlockEntity> {
    static final ModelResourceLocation TABLE = BigPumpRenderer.model("drilling_table"), STRING = BigPumpRenderer.model("drill_string"), TIP = BigPumpRenderer.model("drill_tip");

    static void shaft(KineticBlockEntity be, Direction d, PoseStack pose, MultiBufferSource buffers, int light) {
        var s = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, be.getBlockState(), d);
        KineticBlockEntityRenderer.standardKineticRotationTransform(s, be, light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
    }

    @Override public int getViewDistance() { return 128; }
    @Override public boolean shouldRenderOffScreen(RigBlockEntity r) { return true; }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(RigBlockEntity r) { return r.getRenderBoundingBox(); }

    @Override
    public void render(RigBlockEntity r, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction side = r.getBlockState().getValue(RigBlock.HORIZONTAL_FACING).getClockWise();
        shaft(r, side, pose, buffers, light);
        shaft(r, side.getOpposite(), pose, buffers, light);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(r.drills() ? AnimationTickHolder.getRenderTime(r.getLevel()) * r.getSpeed() * 0.15F % 360 : 0));
        pose.translate(-0.5, 0, -0.5);
        BigPumpRenderer.draw(TABLE, pose, buffers, light, overlay);
        if (r.drills() || r.depth > 0) {
            // The kelly stands above the table and sinks with every block, then the next pipe goes on.
            pose.pushPose();
            pose.translate(0, 1.1 + (8 - r.depth % 8) / 8.0, 0);
            BigPumpRenderer.draw(STRING, pose, buffers, light, overlay);
            pose.translate(0, -1, 0);
            BigPumpRenderer.draw(STRING, pose, buffers, light, overlay);
            pose.popPose();
            int below = (int) Math.ceil(r.gap) + 1;
            for (int i = 0; i <= below; i++) {
                pose.pushPose();
                pose.translate(0, -i, 0);
                BigPumpRenderer.draw(STRING, pose, buffers, i == 0 || r.getLevel() == null ? light : LevelRenderer.getLightColor(r.getLevel(), r.getBlockPos().below(i)), overlay);
                pose.popPose();
            }
        } else {
            pose.translate(0.5, -0.25, 0.5);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.translate(-0.5, -0.5, -0.5);
            BigPumpRenderer.draw(TIP, pose, buffers, light, overlay);
        }
        pose.popPose();
    }
}
