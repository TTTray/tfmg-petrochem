package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import dev.trey.tfmgpetro.well.InterfaceBlock;
import dev.trey.tfmgpetro.well.InterfaceBlockEntity;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Create's interface head on a copper pipe that slides out to the wellhead, and leans a little if it has to. */
final class InterfaceRenderer implements BlockEntityRenderer<InterfaceBlockEntity> {
    static final ModelResourceLocation WIDE = BigPumpRenderer.model("frac_arm_wide"), THIN = BigPumpRenderer.model("frac_arm");

    @Override public int getViewDistance() { return 128; }
    @Override public boolean shouldRenderOffScreen(InterfaceBlockEntity h) { return true; }
    @Override public AABB getRenderBoundingBox(InterfaceBlockEntity h) { return new AABB(h.getBlockPos()).inflate(h.out == 0 ? 1 : 12); }

    @Override
    public void render(InterfaceBlockEntity h, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (h.getLevel() == null) return;
        float out = net.minecraft.util.Mth.lerp(partial, h.before, h.out);
        out = out * out * (3 - 2 * out);
        Vec3 front = Vec3.atLowerCornerOf(h.getBlockState().getValue(InterfaceBlock.FACING).getNormal()), to = h.shown != null ? h.shown : h.well() != null ? h.way(h.well()) : h.last;
        if (h.shown != null || h.well() != null) h.last = to;
        if (to == null || out == 0) to = front;
        double far = Math.max(0, to.length() - 1) * out; // both ends are half a block thick
        Vector3f way = front.lerp(to.normalize(), Math.min(1, out * 3)).normalize().toVector3f();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way));
        pose.translate(-0.5, -0.5, -0.5);
        // From the head backwards into the socket: the thin pipe slides in the wide one.
        for (int i = 0; i < Math.ceil(far) + 0.5; i++) {
            pose.pushPose();
            double y = far - 0.5 - i;
            pose.translate(0, y, 0);
            if (y > -0.6) BigPumpRenderer.draw(i < Math.ceil(far / 2) ? THIN : WIDE, pose, buffers, light, overlay);
            pose.popPose();
        }
        CachedBuffers.partial(AllPartialModels.PORTABLE_FLUID_INTERFACE_TOP, h.getBlockState()).translate(0, far, 0).light(light).renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
        pose.popPose();
    }
}
