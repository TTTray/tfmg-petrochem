package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

import java.io.DataInputStream;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/**
 * Plays the fire modelled and animated in Blender (art/flame.blend, made by tools/flame_blender.py): one mesh whose
 * vertices move from frame to frame. Frames are blended, so it runs smoothly at any frame rate.
 */
final class FlameModel {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "flame/flare_flame.bin.gz");
    private static int frames, vertices;
    private static float fps;
    private static byte[] colors = new byte[0];
    private static int[] faces = new int[0];
    private static float[][] points = new float[0][], normals = new float[0][];
    // Scratch space, render thread only.
    private static float[] at = new float[0];
    private static int[] argb = new int[0];

    static void load(ResourceManager resources) {
        FlareRenderer.countFrames(resources);
        try (InputStream raw = resources.open(FILE); DataInputStream in = new DataInputStream(new GZIPInputStream(raw))) {
            if (in.readInt() != 0x464C414D) throw new java.io.IOException("not a flame file");
            int f = in.readUnsignedShort(), rate = in.readUnsignedShort(), v = in.readUnsignedShort(), n = in.readUnsignedShort();
            byte[] c = in.readNBytes(v * 4);
            int[] q = new int[n * 4];
            for (int i = 0; i < q.length; i++) q[i] = in.readUnsignedShort();
            float[][] p = new float[f][v * 3], m = new float[f][v * 3];
            for (int k = 0; k < f; k++) for (int i = 0; i < v; i++) {
                for (int a = 0; a < 3; a++) p[k][i * 3 + a] = in.readShort() / 16000F;
                for (int a = 0; a < 3; a++) m[k][i * 3 + a] = in.readByte() / 127F;
            }
            frames = f; fps = rate; vertices = v; colors = c; faces = q; points = p; normals = m;
            at = new float[v * 3];
            argb = new int[v];
        } catch (Exception e) {
            TfmgPetro.LOG.error("Could not load the flame model", e);
            frames = 0;
        }
    }

    /**
     * Draws the fire standing on the current origin.
     * @param tall  height in blocks
     * @param fat   width compared to the model
     * @param ex    where the eye is, seen from the foot of the fire, in blocks
     */
    static void draw(PoseStack.Pose pose, VertexConsumer out, float tall, float fat, float seconds, float seed, float alpha, double ex, double ey, double ez) {
        if (frames == 0 || alpha <= 0) return;
        float t = (seconds + seed * 0.37F) * fps;
        int frame = Math.floorMod(Mth.floor(t), frames), next = (frame + 1) % frames;
        float k = t - Mth.floor(t), sin = Mth.sin(seed), cos = Mth.cos(seed), wide = tall * fat;
        float[] a = points[frame], b = points[next], na = normals[frame], nb = normals[next];
        for (int i = 0, j = 0; i < vertices; i++, j += 3) {
            float x = (a[j] + (b[j] - a[j]) * k) * wide, y = (a[j + 1] + (b[j + 1] - a[j + 1]) * k) * tall, z = (a[j + 2] + (b[j + 2] - a[j + 2]) * k) * wide;
            float nx = na[j] + (nb[j] - na[j]) * k, ny = na[j + 1] + (nb[j + 1] - na[j + 1]) * k, nz = na[j + 2] + (nb[j + 2] - na[j + 2]) * k;
            float rx = x * cos - z * sin, rz = x * sin + z * cos, mx = nx * cos - nz * sin, mz = nx * sin + nz * cos;
            at[j] = rx; at[j + 1] = y; at[j + 2] = rz;
            // Soft edges: a flame has no outline. Faces turned away vanish by the same rule.
            float vx = (float) ex - rx, vy = (float) ey - y, vz = (float) ez - rz;
            float facing = (mx * vx + ny * vy + mz * vz) * Mth.invSqrt((vx * vx + vy * vy + vz * vz) * (mx * mx + ny * ny + mz * mz) + 1e-6F);
            float soft = Mth.clamp(facing / 0.6F, 0, 1);
            soft = soft * soft * (3 - 2 * soft);
            int c = i * 4;
            argb[i] = (int) ((colors[c + 3] & 255) * soft * alpha) << 24 | (colors[c] & 255) << 16 | (colors[c + 1] & 255) << 8 | colors[c + 2] & 255;
        }
        for (int i = 0; i < faces.length; i += 4) {
            if ((argb[faces[i]] | argb[faces[i + 1]] | argb[faces[i + 2]] | argb[faces[i + 3]]) >>> 24 == 0) continue;
            for (int q = 0; q < 4; q++) {
                int v = faces[i + q], j = v * 3;
                out.addVertex(pose, at[j], at[j + 1], at[j + 2]).setColor(argb[v]);
            }
        }
    }

    /** Extends RenderType only to reach its protected building blocks. */
    static final class Type extends RenderType {
        static final RenderType FIRE = create("tfmgpetro_fire", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
                CompositeState.builder().setShaderState(new ShaderStateShard(GameRenderer::getPositionColorShader))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(LEQUAL_DEPTH_TEST).createCompositeState(false));

        private Type() { super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {}); }
    }

    private FlameModel() {}
}
