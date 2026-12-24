package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

import java.io.DataInputStream;
import java.util.zip.GZIPInputStream;

/**
 * Fire made of glowing cubes. The motion is a Blender gas simulation (tools/fire_sim.py) cut into cubes (tools/fire_voxels.py),
 * one list per frame with only the faces that can be seen. Steam and sparks are worked out on the spot.
 */
final class VoxelFire {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "flame/voxel_fire.bin.gz");
    private static final int FPS = 15;
    static final float CALM = 0.5F;
    /** Brightness of the faces: +x -x up down +z -z. */
    private static final float[] SHADE = {0.93F, 0.93F, 1, 0.74F, 0.85F, 0.85F};

    /** x, y, z, colour, faces for every cube. */
    private record Clip(int side, int high, byte[][] frames) {}

    /** Screenshot test only: steam. */
    static boolean clouds = true;
    /** Big, small and calm, each for near, middle and far. */
    private static Clip[] clips = new Clip[0];
    private static int[] palette = new int[0];

    static void load(ResourceManager resources) {
        FlareRenderer.countFrames(resources);
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(resources.open(FILE)))) {
            if (in.readInt() != 0x564F5846) throw new java.io.IOException("not a voxel fire");
            Clip[] c = new Clip[in.readUnsignedByte()];
            int[] p = new int[in.readUnsignedByte()];
            for (int i = 0; i < p.length; i++) p[i] = in.readUnsignedByte() << 16 | in.readUnsignedByte() << 8 | in.readUnsignedByte();
            for (int i = 0; i < c.length; i++) {
                byte[][] frames = new byte[in.readUnsignedByte()][];
                int side = in.readUnsignedByte(), high = in.readUnsignedByte();
                for (int f = 0; f < frames.length; f++) frames[f] = in.readNBytes(in.readUnsignedShort() * 5);
                c[i] = new Clip(side, high, frames);
            }
            palette = p;
            clips = c;
        } catch (Exception e) {
            TfmgPetro.LOG.error("Could not load the fire", e);
            clips = new Clip[0];
        }
    }

    /**
     * The flame, standing with the middle of its foot on the current origin.
     * @param burn 0 to 1; a low flame is a lazy one, not a small raging one
     * @param away how far off it is in blocks, for the detail
     * @param tall height in blocks  @param ex where the eye is, seen from the origin
     */
    static void flame(PoseStack.Pose pose, VertexConsumer out, boolean big, float burn, double away, float tall, float ticks, float seed, double ex, double ey, double ez) {
        if (clips.length < 9) return;
        // Detail follows how big it looks, not only how far it is.
        double looks = away / Math.max(1, tall) / (burn < CALM ? 5 : 1); // a calm flame has few cubes to begin with
        Clip clip = clips[(burn < CALM ? 6 : big ? 0 : 3) + (looks < 2.6 ? 0 : looks < 9 ? 1 : 2)];
        byte[] cubes = clip.frames[Math.floorMod((int) (ticks * (burn < CALM ? FPS - 3 : FPS) / 20 + seed * 7), clip.frames.length)];
        float s = tall / clip.high, half = clip.side / 2F;
        int turn = Math.floorMod((int) seed, 4); // no two flares the same way round
        for (int i = 0; i < cubes.length; i += 5) {
            float a = cubes[i] - half, b = cubes[i + 2] - half;
            int faces = cubes[i + 4];
            float x = turn == 0 ? a : turn == 1 ? -b - 1 : turn == 2 ? -a - 1 : b, z = turn == 0 ? b : turn == 1 ? a : turn == 2 ? -b - 1 : -a - 1;
            for (int t = 0; t < turn; t++) faces = faces & 12 | (faces & 1) << 4 | (faces & 2) << 4 | (faces & 16) >> 3 | (faces & 32) >> 5;
            cube(pose, out, x * s, cubes[i + 1] * s, z * s, s, s, palette[cubes[i + 3]], faces, ex, ey, ez);
        }
    }

    /** Thin white jets from the ring of tubes around the burner, aimed into the foot of the flame and carried up along it. */
    static void steam(PoseStack.Pose pose, VertexConsumer out, boolean big, float tall, float burn, float bright, float ticks, float seed, double ex, double ey, double ez) {
        if (!clouds) return;
        int tubes = big ? 8 : 4, bits = 6;
        float ring = big ? 0.92F : 0.32F, foot = big ? -0.1F : -0.04F, rise = Math.min((big ? 2.2F : 0.6F) + tall * 0.16F, tall * 0.5F), size = big ? 0.13F : 0.045F;
        for (int n = 0; n < tubes; n++) for (int j = 0; j < bits; j++) {
            float r1 = random(n * 31 + j * 7 + (int) seed), r2 = random(n * 17 + j * 53 + 5);
            float u = Mth.frac(ticks / 11F + (j + r1 * 0.5F) / bits + n * 0.37F);
            float angle = Mth.TWO_PI * n / tubes + (r2 - 0.5F) * 0.35F * u, away = ring * (1 - 0.18F * u + 0.35F * u * u);
            float w = size * (1.1F + 0.8F * u) * (1 - u * u * u) * Math.min(1, 0.4F + burn), h = w * (3.2F - 1.8F * u);
            float white = (0.98F - 0.12F * u) * bright;
            // The fire colours the steam that passes it.
            int color = rgb(white, white * (0.99F - 0.12F * (1 - bright)), white * (0.99F - 0.3F * (1 - bright)));
            cube(pose, out, Mth.cos(angle) * away - w / 2, foot + rise * u, Mth.sin(angle) * away - w / 2, w, h, color, 63, ex, ey, ez);
        }
    }

    /** Glowing bits thrown off the top. */
    static void sparks(PoseStack.Pose pose, VertexConsumer out, boolean big, float tall, float burn, float ticks, float seed, double ex, double ey, double ez) {
        int n = Math.round((big ? 24 : 9) * burn * burn);
        for (int j = 0; j < n; j++) {
            float life = 26 + 22 * random(j * 13 + 1), time = ticks / life + random(j * 29 + 3);
            int round = Mth.floor(time);
            float u = time - round, r1 = random(j * 71 + round * 37 + (int) seed), r2 = random(j * 41 + round * 59 + 9), r3 = random(j * 23 + round * 83 + 17);
            float angle = Mth.TWO_PI * r1, out0 = tall * (0.03F + 0.09F * r2), drift = tall * (0.05F + 0.2F * r3) * u;
            float up = tall * (0.45F + 0.3F * r2 + (0.4F + 0.35F * r3) * u * (1.35F - 0.35F * u)), c = tall * 0.02F * (0.7F + 0.8F * r1) * (1 - u * u);
            float wobble = 0.02F * tall * Mth.sin(ticks * 0.3F + j);
            int color = palette.length < 9 ? 0xFFB040 : palette[u < 0.25F ? 2 : u < 0.5F ? 4 : u < 0.75F ? 5 : 7];
            cube(pose, out, Mth.cos(angle) * (out0 + drift) + wobble, up, Mth.sin(angle) * (out0 + drift), c, c, color, 63, ex, ey, ez);
        }
    }

    private static float random(int n) {
        n = (n << 13) ^ n;
        return ((n * (n * n * 15731 + 789221) + 1376312589) & 0x7FFFFFFF) / 2147483648F;
    }

    private static int rgb(float r, float g, float b) { return Mth.clamp((int) (r * 255), 0, 255) << 16 | Mth.clamp((int) (g * 255), 0, 255) << 8 | Mth.clamp((int) (b * 255), 0, 255); }

    private static int shade(int c, float by) { return 0xFF000000 | (int) ((c >> 16 & 255) * by) << 16 | (int) ((c >> 8 & 255) * by) << 8 | (int) ((c & 255) * by); }

    /** Leaves out the faces that look away from you. */
    private static void cube(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float w, float h, int color, int faces, double ex, double ey, double ez) {
        float X = x + w, Y = y + h, Z = z + w;
        if ((faces & 1) != 0 && ex > X) quad(pose, out, shade(color, SHADE[0]), X, y, z, X, Y, z, X, Y, Z, X, y, Z);
        if ((faces & 2) != 0 && ex < x) quad(pose, out, shade(color, SHADE[1]), x, y, z, x, y, Z, x, Y, Z, x, Y, z);
        if ((faces & 4) != 0 && ey > Y) quad(pose, out, shade(color, SHADE[2]), x, Y, z, x, Y, Z, X, Y, Z, X, Y, z);
        if ((faces & 8) != 0 && ey < y) quad(pose, out, shade(color, SHADE[3]), x, y, z, X, y, z, X, y, Z, x, y, Z);
        if ((faces & 16) != 0 && ez > Z) quad(pose, out, shade(color, SHADE[4]), x, y, Z, X, y, Z, X, Y, Z, x, Y, Z);
        if ((faces & 32) != 0 && ez < z) quad(pose, out, shade(color, SHADE[5]), x, y, z, x, Y, z, X, Y, z, X, y, z);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, int color, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
        out.addVertex(pose, ax, ay, az).setColor(color);
        out.addVertex(pose, bx, by, bz).setColor(color);
        out.addVertex(pose, cx, cy, cz).setColor(color);
        out.addVertex(pose, dx, dy, dz).setColor(color);
    }

    /** Solid, so cubes hide each other and nothing has to be blended. Extends RenderType only to reach its building blocks. */
    static final class Type extends RenderType {
        static final RenderType CUBES = create("tfmgpetro_voxel_fire", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
                CompositeState.builder().setShaderState(new ShaderStateShard(GameRenderer::getPositionColorShader))
                        .setTransparencyState(NO_TRANSPARENCY).setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST).createCompositeState(false));

        private Type() { super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {}); }
    }

    private VoxelFire() {}
}
