package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.trey.tfmgpetro.unit.UnitFire;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The flare's fire on a burning unit: around the foot and on top of a tower, along the roof of a furnace. */
final class UnitFlames {
    private static final MultiBufferSource.BufferSource OWN = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || UnitFire.SHOWN.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        UnitFire.SHOWN.removeIf(f -> !f.burning() || f.level() != mc.level);
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        float time = mc.level.getGameTime() % 1_000_000 + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = event.getPoseStack();
        VertexConsumer out = OWN.getBuffer(VoxelFire.Type.CUBES);
        for (UnitFire f : UnitFire.SHOWN) {
            AABB a = f.hot();
            Vec3 c = a.getCenter();
            if (a.distanceToSqr(cam) > 192 * 192) continue;
            if (a.getYsize() > 10) {
                flame(pose, out, cam, new Vec3(c.x, a.maxY - 1, c.z), 6, time, 1);
                double r = a.getXsize() / 2 + 0.2;
                for (int i = 0; i < 4; i++) flame(pose, out, cam, new Vec3(c.x + (i == 0 ? r : i == 1 ? -r : 0), a.minY + 0.5 + i * 0.8, c.z + (i == 2 ? r : i == 3 ? -r : 0)), 5.5F, time, i * 3 + 2);
            } else {
                boolean x = a.getXsize() > a.getZsize();
                double l = Math.max(a.getXsize(), a.getZsize());
                int n = (int) Math.clamp(l / 3, 1, 6);
                for (int i = 0; i < n; i++) {
                    double s = ((i + 0.5) / n - 0.5) * l;
                    flame(pose, out, cam, new Vec3(c.x + (x ? s : 0), a.minY + a.getYsize() * 0.55, c.z + (x ? 0 : s)), (float) a.getYsize() + 1, time, i * 3 + 1);
                }
            }
        }
        OWN.endBatch(VoxelFire.Type.CUBES);
    }

    private static void flame(PoseStack pose, VertexConsumer out, Vec3 cam, Vec3 at, float tall, float time, float seed) {
        Vec3 d = at.subtract(cam);
        pose.pushPose();
        pose.translate(d.x, d.y, d.z);
        VoxelFire.flame(pose.last(), out, true, 1, d.length(), tall, time, seed, -d.x, -d.y, -d.z);
        pose.popPose();
    }

    private UnitFlames() {}
}
