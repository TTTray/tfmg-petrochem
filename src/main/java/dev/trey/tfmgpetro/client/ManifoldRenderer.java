package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.trey.tfmgpetro.valve.ManifoldBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;

/** The colored dots of a Manifold: four at the rim of every flange, a little wider than it, so one still sees them with a tank or a pipe on it. */
final class ManifoldRenderer implements BlockEntityRenderer<ManifoldBlockEntity> {
    /** In pixels from the middle of the block; two neighboring sides do not touch. */
    private static final float IN = 4.4F, OUT = 6.35F, HALF = 1.25F, NEAR = 6.42F, FAR = 7.9F;

    @Override public int getViewDistance() { return 32; }

    @Override
    public void render(ManifoldBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        VertexConsumer out = buffers.getBuffer(RenderType.textBackground());
        boolean here = at.getBlockPos().equals(ManifoldScreen.litAt);
        for (Direction d : Direction.values()) {
            boolean lit = here && ManifoldScreen.litSide == d.get3DDataValue();
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(d.getRotation()); // up becomes d
            pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
            float grow = lit ? 0.6F + 0.3F * (float) Math.sin(System.currentTimeMillis() / 120.0) : 0;
            for (int i = 0; i < 4; i++) {
                boolean x = i < 2;
                float s = i % 2 == 0 ? 1 : -1, a = Math.min(s * IN, s * (OUT + grow)), b = Math.max(s * IN, s * (OUT + grow)), h = HALF + grow;
                box(out, pose.last().pose(), at.dot(d), lit ? LightTexture.FULL_BRIGHT : light, x ? a : -h, NEAR, x ? -h : a, x ? b : h, FAR, x ? h : b);
            }
            pose.popPose();
        }
    }

    private static void box(VertexConsumer out, org.joml.Matrix4f m, int color, int light, float x0, float y0, float z0, float x1, float y1, float z1) {
        int top = shade(color, 1), side = shade(color, 0.8F), under = shade(color, 0.6F);
        quad(out, m, top, light, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(out, m, under, light, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        quad(out, m, side, light, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        quad(out, m, side, light, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        quad(out, m, side, light, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
        quad(out, m, side, light, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
    }

    private static int shade(int c, float f) { return 0xFF000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f); }

    private static void quad(VertexConsumer out, org.joml.Matrix4f m, int color, int light, float... p) {
        for (int i = 0; i < 12; i += 3) out.addVertex(m, p[i], p[i + 1], p[i + 2]).setColor(color).setLight(light);
    }
}
