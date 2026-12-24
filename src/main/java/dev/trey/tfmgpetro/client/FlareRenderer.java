package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.trey.tfmgpetro.ClientConfig;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.flare.FlareLights;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws every burning flare the server told us about, loaded or not. Flares past the far plane are pulled in and shrunk
 * to match, so they look as big as they should. No fog, so they stay visible like a real flare at night.
 */
final class FlareRenderer {
    /** Further out only the glow is drawn; the fire itself would be a pixel or two. */
    private static final int MODEL_VIEW = 1500;
    private static final Map<BlockPos, Flame> FLAMES = new HashMap<>();

    /** Grows and shrinks smoothly between updates. */
    private static final class Flame implements java.util.function.Supplier<Float> {
        float target, shown;
        boolean wide;
        int size = 100;
        /** How loud: a small flare at full burn is still a small flare. */
        @Override public Float get() { return wide ? shown : shown * 0.35F; }
    }

    static void update(List<FlareLights.Light> lights) {
        var before = new HashMap<BlockPos, Float>();
        FLAMES.forEach((p, f) -> { before.put(p, f.target); f.target = 0; });
        for (FlareLights.Light l : lights) {
            Flame f = FLAMES.computeIfAbsent(l.pos(), p -> new Flame());
            if (before.getOrDefault(l.pos(), 0F) == 0 && f.shown < 0.02F) FlareSounds.ignite(l.pos(), l.intensity() / 15F, l.wide());
            f.target = l.intensity() / 15F;
            f.wide = l.wide();
            f.size = l.size() * 5;
        }
    }

    /** Not the game's: Iris holds that one back and draws see-through things last, which puts the glow over the fire. */
    private static final MultiBufferSource.BufferSource OWN = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 18));

    static void clear() { FLAMES.clear(); }
    static void tickSounds() { FlareSounds.tick(FLAMES); }
    /** Screenshot test only. */
    static float shown(BlockPos p) { return FLAMES.containsKey(p) ? FLAMES.get(p).shown : 0; }

    /** The tip of the burner tube, above the foot of the cap's block. */
    static float origin(boolean wide) { return wide ? 1.3F : 1.08F; }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || FLAMES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float step = Math.min(1, 0.06F * mc.getTimer().getRealtimeDeltaTicks());
        float time = (mc.level.getGameTime() % 1_000_000) + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double reach = mc.gameRenderer.getDepthFar() * 0.6;
        float day = mc.level.getSkyDarken(1F); // 1 at noon, 0.2 at midnight
        day = Mth.clamp((day - 0.25F) / 0.7F, 0, 1);
        double range = Config.flareVisibleDistance();
        MultiBufferSource.BufferSource buffers = OWN;
        PoseStack pose = event.getPoseStack();

        FLAMES.values().removeIf(f -> f.target == 0 && f.shown < 0.01F);
        boolean low = ClientConfig.flames() == ClientConfig.FlareGraphics.LOW;
        RenderType fire = low ? Types.PLAIN : VoxelFire.Type.CUBES;
        // The glow goes first: solid fire on top of it keeps its colours.
        for (int pass = 1; pass >= 0; pass--) {
            VertexConsumer out = buffers.getBuffer(pass == 0 ? fire : Types.GLOW);
            for (var e : FLAMES.entrySet()) {
                Flame f = e.getValue();
                if (pass == 1) f.shown = Mth.lerp(step, f.shown, f.target);
                BlockPos p = e.getKey();
                Vec3 at = new Vec3(p.getX() + 0.5 - cam.x, p.getY() + origin(f.wide) - cam.y, p.getZ() + 0.5 - cam.z);
                double distance = at.length();
                if (distance > range || distance < 0.01) continue;
                float shrink = distance > reach ? (float) (reach / distance) : 1;
                float tall = FlareLights.height(f.shown, f.wide, f.size) * Math.min(1, f.shown * 20);
                pose.pushPose();
                pose.translate(at.x * shrink, at.y * shrink, at.z * shrink);
                pose.scale(shrink, shrink, shrink);
                float seed = Math.floorMod(p.hashCode(), 97);
                if (pass == 0 && low) {
                    if (distance < MODEL_VIEW) plain(pose.last(), out, at, tall, f.wide, time, seed);
                } else if (pass == 0) {
                    if (distance < MODEL_VIEW) {
                        boolean far = distance > (f.wide ? 160 : 60);
                        VoxelFire.flame(pose.last(), out, f.wide, f.shown, distance, tall, time, seed, -at.x, -at.y, -at.z);
                        if (!far) {
                            VoxelFire.sparks(pose.last(), out, f.wide, tall, f.shown, time, seed, -at.x, -at.y, -at.z);
                            VoxelFire.steam(pose.last(), out, f.wide, tall, f.shown, 0.86F + 0.14F * day, time, seed, -at.x, -at.y, -at.z);
                        }
                    }
                }
                else {
                    // Low graphics: a glow close by fills the screen, far away it is a dot and what makes a flare a landmark.
                    float strength = low ? Mth.clamp((float) (distance - 200) / 200, 0, 1) : 1;
                    if (strength > 0 && Config.flareGlow() > 0) glow(pose.last(), out, at, camera.rotation(), tall, f.shown, (float) distance * (f.wide ? 1 : 0.35F), day, time, seed, strength);
                }
                pose.popPose();
            }
            buffers.endBatch(pass == 0 ? fire : Types.GLOW);
        }
    }

    private static final ResourceLocation FIRE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/block/fire_0.png");
    private static int fireFrames = 32;

    /** Resource packs may have a longer or shorter fire. */
    static void countFrames(net.minecraft.server.packs.resources.ResourceManager resources) {
        try (var in = resources.open(FIRE_TEXTURE); var image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
            fireFrames = Math.max(1, image.getHeight() / image.getWidth());
        } catch (java.io.IOException e) {
            fireFrames = 1;
        }
    }

    /** Minecraft's own fire as a cone standing on its tip: narrow at the nozzle, wide at the top. Five flat pieces, next to nothing to draw. */
    private static void plain(PoseStack.Pose pose, VertexConsumer out, Vec3 at, float tall, boolean wide, float time, float seed) {
        double flat = Math.max(0.01, Math.sqrt(at.x * at.x + at.z * at.z));
        float rx = (float) (-at.z / flat), rz = (float) (at.x / flat), bx = (float) (at.x / flat), bz = (float) (at.z / flat); // right, and away from the eye
        float nozzle = Math.min(wide ? 0.55F : 0.17F, tall * 0.2F), top = Math.max(nozzle, tall * 0.27F);
        int pieces = 5;
        for (int i = 0; i < pieces; i++) {
            // The pieces overlap, the lower one in front, so its ragged top hides the straight foot of the next.
            float a = i * 0.165F, b = a + 0.34F;
            int frame = Math.floorMod((int) (time + seed) + i * 7, fireFrames);
            float v0 = (float) frame / fireFrames, v1 = (frame + 1F) / fireFrames, u0 = i % 2, u1 = 1 - u0;
            float lowHalf = nozzle + (top - nozzle) * a, highHalf = nozzle + (top - nozzle) * b;
            float lowSway = sway(a, time, seed) * tall, highSway = sway(b, time, seed) * tall, back = 0.06F * i;
            float y0 = a * tall - 0.1F, y1 = b * tall;
            corner(pose, out, rx, rz, bx * back, bz * back, lowSway - lowHalf, y0, u0, v1);
            corner(pose, out, rx, rz, bx * back, bz * back, lowSway + lowHalf, y0, u1, v1);
            corner(pose, out, rx, rz, bx * back, bz * back, highSway + highHalf, y1, u1, v0);
            corner(pose, out, rx, rz, bx * back, bz * back, highSway - highHalf, y1, u0, v0);
        }
    }

    private static float sway(float up, float time, float seed) { return 0.05F * up * up * Mth.sin(time * 0.13F + seed - up * 3); }

    private static void corner(PoseStack.Pose pose, VertexConsumer out, float rx, float rz, float x, float z, float side, float y, float u, float v) {
        out.addVertex(pose, x + rx * side, y, z + rz * side).setUv(u, v).setColor(-1);
    }

    /** A hot core and a wide halo. Both keep a smallest size on screen, which is what makes it a landmark from miles off. */
    private static void glow(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Quaternionf facing, float tall, float burn, float distance, float day, float time, float seed, float fade) {
        float flicker = 1 + 0.05F * Mth.sin(time * 0.7F + seed) + 0.04F * Mth.sin(time * 1.9F + seed * 3);
        // The glow gets brighter as well as bigger with the flow.
        float strength = (0.18F + 0.92F * burn) * Config.flareGlow() * fade * 0.5F, dim = strength * (1 - 0.72F * day);
        disc(pose, out, at, facing, tall * 0.4F, Math.max(tall * 0.8F, distance * 0.008F) * flicker, 1F, 0.82F, 0.5F, 0.95F * dim);
        disc(pose, out, at, facing, tall * 0.45F, Math.max(tall * 2.4F, distance * 0.03F) * flicker, 1F, 0.5F, 0.14F, 0.6F * dim);
        if (day < 0.9F) disc(pose, out, at, facing, tall * 0.5F, Math.max(tall * 7F, distance * 0.05F), 1F, 0.4F, 0.1F, 0.3F * dim * (1 - day));
    }

    /** Brightness is in the colour, not the alpha: shaders throw away faint alpha, which would leave a hard rim. */
    private static void disc(PoseStack.Pose pose, VertexConsumer out, Vec3 at, Quaternionf facing, float up, float r, float red, float green, float blue, float strength) {
        // Pulled towards the eye and shrunk to match, so the ground does not slice through it.
        double d = Math.sqrt(at.x * at.x + (at.y + up) * (at.y + up) + at.z * at.z);
        float near = (float) Math.max(0.12, 1 - r / Math.max(d, 0.01));
        Vector3f middle = new Vector3f((float) at.x, (float) at.y + up, (float) at.z).mul(near).sub((float) at.x, (float) at.y, (float) at.z);
        float size = r * near;
        for (int i = 0; i < 4; i++) {
            float x = i == 0 || i == 3 ? -1 : 1, y = i < 2 ? -1 : 1;
            Vector3f v = new Vector3f(x * size, y * size, 0).rotate(facing).add(middle);
            out.addVertex(pose, v.x, v.y, v.z).setUv((x + 1) / 2, (1 - y) / 2).setColor(red * strength, green * strength, blue * strength, 1F);
        }
    }

    /** Extends RenderType only to reach its protected building blocks. */
    private abstract static class Types extends RenderType {
        static final RenderType PLAIN = create("tfmgpetro_flare_plain", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
                CompositeState.builder().setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader)).setTextureState(new TextureStateShard(FIRE_TEXTURE, false, false))
                        .setTransparencyState(NO_TRANSPARENCY).setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST).createCompositeState(false));
        static final RenderType GLOW = make("glow", RenderStateShard.LIGHTNING_TRANSPARENCY);

        private static RenderType make(String name, TransparencyStateShard blend) {
            ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "textures/effect/flare_" + name + ".png");
            return create("tfmgpetro_flare_" + name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                    CompositeState.builder().setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                            .setTextureState(new TextureStateShard(texture, true, false)).setTransparencyState(blend)
                            .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).setDepthTestState(LEQUAL_DEPTH_TEST).createCompositeState(false));
        }

        private Types() { super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {}); }
    }

    private FlareRenderer() {}
}
