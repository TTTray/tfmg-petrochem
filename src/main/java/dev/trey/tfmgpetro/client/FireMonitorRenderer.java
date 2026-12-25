package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.fire.FireMonitorBlock;
import dev.trey.tfmgpetro.fire.FireMonitorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The barrel, and the jet as a string of cubes. */
final class FireMonitorRenderer implements BlockEntityRenderer<FireMonitorBlockEntity> {
    static final ModelResourceLocation GUN = BigPumpRenderer.model("fire_monitor_gun");
    private static final RenderType WATER = RenderType.entitySolid(ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png"));

    @Override public int getViewDistance() { return 128; }
    @Override public boolean shouldRenderOffScreen(FireMonitorBlockEntity at) { return at.aim() != null; }

    @Override
    public AABB getRenderBoundingBox(FireMonitorBlockEntity at) {
        AABB a = new AABB(at.getBlockPos()).inflate(1);
        return at.aim() == null ? a : a.minmax(new AABB(at.aim(), at.aim()).inflate(2)).expandTowards(0, 8, 0);
    }

    @Override
    public void render(FireMonitorBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Vec3 aim = at.aim(), from = at.muzzle();
        float yaw = -at.getBlockState().getValue(FireMonitorBlock.FACING).toYRot(), pitch = 12;
        double arc = 0;
        if (aim != null) {
            arc = FireMonitorBlockEntity.arc(from, aim);
            Vec3 d = aim.subtract(from);
            yaw = (float) Math.toDegrees(Math.atan2(d.x, d.z));
            pitch = (float) Math.toDegrees(Math.atan2(d.y + 4 * arc, Math.hypot(d.x, d.z)));
        }
        float step = Math.min(1, 0.25F * Minecraft.getInstance().getTimer().getRealtimeDeltaTicks());
        at.yaw = Float.isNaN(at.yaw) ? yaw : Mth.rotLerp(step, at.yaw, yaw);
        at.pitch = Mth.lerp(step, at.pitch, pitch);
        pose.pushPose();
        pose.translate(0.5, 0.78, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(at.yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-at.pitch));
        pose.translate(-0.5, -0.5, -0.5);
        BigPumpRenderer.draw(GUN, pose, buffers, light, overlay);
        pose.popPose();
        if (aim == null || at.getLevel() == null) return;

        VertexConsumer out = buffers.getBuffer(WATER);
        Vec3 d = aim.subtract(from);
        double len = d.length() + arc;
        int n = (int) Math.clamp(len * 6, 16, 200);
        double time = (at.getLevel().getGameTime() % 100_000 + partial) * 1.1 / len;
        for (int i = 0; i < n; i++) {
            double t = (i + 0.37 * Mth.sin(i * 12.9F)) / n + time;
            t -= Math.floor(t);
            if (t * len < 0.9) continue; // still inside the barrel
            double wide = 0.05 + t * 0.55;
            float size = (float) (0.1 + t * (at.foam() ? 0.3 : 0.2)) * (0.8F + 0.35F * Mth.sin(i * 7.3F));
            Vec3 p = new Vec3(0.5, 0.78, 0.5).add(d.scale(t)).add(Mth.sin(i * 5.7F) * wide * 0.5, 4 * arc * t * (1 - t) + Mth.cos(i * 3.1F) * wide * 0.4, Mth.cos(i * 8.3F) * wide * 0.5);
            int c = at.foam() ? i % 3 == 0 ? 0xFFE2E8EA : 0xFFF8FAFB : i % 3 == 0 ? 0xFFB9DCF6 : i % 3 == 1 ? 0xFF6FA8E0 : 0xFF4F8AD0;
            cube(out, pose, p, size, c, light);
        }
    }

    private static void cube(VertexConsumer out, PoseStack pose, Vec3 p, float s, int color, int light) {
        float x = (float) p.x, y = (float) p.y, z = (float) p.z;
        for (int f = 0; f < 6; f++) {
            int axis = f >> 1, sign = (f & 1) == 0 ? -1 : 1;
            for (int k = 0; k < 4; k++) {
                int a = k == 0 || k == 3 ? -1 : 1, b = k < 2 ? -1 : 1;
                if (sign < 0) a = -a;
                float u = a * s, v = b * s, w = sign * s;
                float dx = axis == 0 ? w : axis == 1 ? v : u, dy = axis == 0 ? u : axis == 1 ? w : v, dz = axis == 0 ? v : axis == 1 ? u : w;
                out.addVertex(pose.last(), x + dx, y + dy, z + dz).setColor(color).setUv(a > 0 ? 0.9F : 0.1F, b > 0 ? 0.9F : 0.1F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                        .setNormal(pose.last(), axis == 0 ? sign : 0, axis == 1 ? sign : 0, axis == 2 ? sign : 0);
            }
        }
    }
}
