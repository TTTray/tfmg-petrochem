package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.arm.Ports;
import dev.trey.tfmgpetro.well.HoseBlock;
import dev.trey.tfmgpetro.well.HoseBlockEntity;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The hose from the reel to the wellhead. On a ship the well moves, seen from the reel, so its place is worked out every frame. */
final class HoseRenderer implements BlockEntityRenderer<HoseBlockEntity> {
    @Override public int getViewDistance() { return 96; }
    @Override public boolean shouldRenderOffScreen(HoseBlockEntity h) { return true; }
    @Override public AABB getRenderBoundingBox(HoseBlockEntity h) { return new AABB(h.getBlockPos()).inflate(h.well() == null && h.shown == null ? 0 : 20); }

    @Override
    public void render(HoseBlockEntity h, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (h.getLevel() == null || h.well() == null && h.shown == null) return;
        Vec3 to = h.shown != null ? h.shown : Ports.local(h.getLevel(), h.getBlockPos(), h.well().getCenter().add(0, 0.35, 0)).subtract(Vec3.atLowerCornerOf(h.getBlockPos()));
        Vec3 out = Vec3.atLowerCornerOf(h.getBlockState().getValue(HoseBlock.FACING).getNormal()), from = new Vec3(0.5, 0.45, 0.5).add(out.scale(0.4)), last = from;
        double far = to.distanceTo(from);
        if (far > 40) return;
        Vec3 a = from.add(out.scale(Math.min(3, far * 0.4))), b = to.add(0, Math.min(2.5, far * 0.35), 0);
        // It throbs while it pumps.
        double throb = h.pumping() ? 0.03 * Math.sin((h.getLevel().getGameTime() + partial) * 0.9) : 0;
        var cube = CachedBuffers.block(Blocks.BLACK_CONCRETE.defaultBlockState());
        for (int i = 1; i <= 16; i++) {
            double t = i / 16.0, u = 1 - t;
            Vec3 q = from.scale(u * u * u).add(a.scale(3 * u * u * t)).add(b.scale(3 * u * t * t)).add(to.scale(t * t * t)), way = q.subtract(last);
            pose.pushPose();
            pose.translate(last.x, last.y, last.z);
            pose.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
            pose.mulPose(Axis.XP.rotation((float) -Math.atan2(way.y, Math.hypot(way.x, way.z))));
            float w = (float) (0.24 + (i % 4 == (h.getLevel().getGameTime() / 3) % 4 ? throb * 2 : throb));
            pose.scale(w, w, (float) way.length() + 0.05F);
            pose.translate(-0.5, -0.5, 0);
            cube.light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
            pose.popPose();
            last = q;
        }
    }
}
