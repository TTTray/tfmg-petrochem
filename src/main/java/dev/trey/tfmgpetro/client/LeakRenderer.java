package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.fluids.particle.FluidParticleData;
import dev.trey.tfmgpetro.ClientConfig;
import dev.trey.tfmgpetro.arm.Ports;
import dev.trey.tfmgpetro.leak.Cells;
import dev.trey.tfmgpetro.leak.Shown;
import dev.trey.tfmgpetro.leak.Spill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;

/** Holes, what pours out of them and out of open doors, the puddle below, and its fire. One mesh for each puddle, made anew only when it has grown a little. */
final class LeakRenderer {
    private static final double FAR = 128, NEAR = 40;
    private static final MultiBufferSource.BufferSource OWN = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));
    private static final ResourceLocation DARK = ResourceLocation.withDefaultNamespace("block/black_concrete");

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(LeakRenderer::render);
        bus.addListener((ClientTickEvent.Post e) -> { if (!Shown.ALL.isEmpty()) tick(Minecraft.getInstance()); });
        bus.addListener((LevelEvent.Unload e) -> { if (e.getLevel().isClientSide()) Shown.ALL.clear(); });
    }

    // ---- once a tick

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (var it = Shown.ALL.values().iterator(); it.hasNext(); ) {
            Shown s = it.next();
            s.size += Math.clamp((s.area - s.size) * 0.05F, -0.4F, 1.5F) + Math.signum(s.area - s.size) * 0.01F;
            if (Math.abs(s.area - s.size) < 0.02F) s.size = s.area;
            boolean over = s.size <= 0 && s.jets.isEmpty() && s.holes.isEmpty();
            if (over || s.level != mc.level || !s.level.hasChunkAt(s.core)) { if (over && s.area == 0 || s.level != mc.level || !s.level.hasChunkAt(s.core)) it.remove(); continue; }
            long now = s.level.getGameTime();
            int want = s.from == null || s.from.length == 0 ? 0 : (int) Math.ceil(s.size);
            if (s.cells == null || s.looked + 200 < now || s.cells.at.size() < want && s.looked + 10 < now) { // a little more than needed, so that it can grow into it
                s.cells = want == 0 ? Cells.of(s.level, new long[0], 0, false) : Cells.of(s.level, s.from, want + want / 6 + 2, s.wild);
                s.looked = now;
                s.meshFor = -1;
            }
            particles(mc, s, eye);
        }
    }

    private static void particles(Minecraft mc, Shown s, Vec3 eye) {
        double away = Ports.world(s.level, s.core.getCenter()).distanceTo(eye);
        if (away > NEAR * 2) return;
        double much = switch (mc.options.particles().get()) { case ALL -> 1; case DECREASED -> 0.5; case MINIMAL -> 0.12; } * (ClientConfig.lowDetail() ? 0.4 : 1) * (away > NEAR ? 0.3 : 1);
        var r = s.level.random;
        for (Spill.Jet j : s.jets) {
            if (r.nextDouble() > much) continue;
            boolean gas = j.of().is(dev.trey.tfmgpetro.leak.Leaks.GAS);
            double side = (r.nextDouble() - 0.5) * 2 * j.wide(), x = j.at().x + j.out().getStepZ() * side, z = j.at().z + j.out().getStepX() * side, ox = j.out().getStepX(), oz = j.out().getStepZ();
            if (gas) { add(s.level, ParticleTypes.CLOUD, x + ox * 0.2, j.at().y, z + oz * 0.2, ox * 0.25, 0.03, oz * 0.25); continue; }
            if (j.of().isEmpty()) continue;
            var drop = new FluidParticleData(com.simibubi.create.AllParticleTypes.FLUID_PARTICLE.get(), j.of());
            add(s.level, drop, x + ox * (0.1 + j.range()), j.at().y - j.fall() + 0.15, z + oz * (0.1 + j.range()), ox * 0.05 + side * 0.1, 0.12, oz * 0.05 + side * 0.1);
            if (j.burns() && r.nextInt(3) == 0) add(s.level, ParticleTypes.LAVA, x + ox * 0.4, j.at().y, z + oz * 0.4, 0, 0, 0);
        }
        if (!s.burns || s.cells == null || s.cells.at.isEmpty()) return;
        double n = Math.clamp(s.size / 8, 0.5, 8) * much;
        for (; n > 0; n--) {
            if (n < 1 && r.nextDouble() > n) break;
            BlockPos p = BlockPos.of(s.cells.at.getLong(r.nextInt(Math.max(1, Math.min(s.cells.at.size(), (int) s.size)))));
            double x = p.getX() + r.nextDouble(), z = p.getZ() + r.nextDouble();
            add(s.level, r.nextInt(5) == 0 ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.LARGE_SMOKE, x, p.getY() + 1.6, z, 0, 0.09, 0);
            add(s.level, ParticleTypes.FLAME, x, p.getY() + 0.1, z, 0, 0.05 + r.nextDouble() * 0.06, 0);
            if (r.nextInt(12) == 0) add(s.level, ParticleTypes.LAVA, x, p.getY() + 0.2, z, 0, 0, 0);
        }
    }
    private static void add(Level l, ParticleOptions o, double x, double y, double z, double vx, double vy, double vz) {
        Vec3 at = Ports.world(l, new Vec3(x, y, z));
        l.addParticle(o, at.x, at.y, at.z, vx, vy, vz);
    }

    // ---- every picture

    private static void render(RenderLevelStageEvent e) {
        if (Shown.ALL.isEmpty() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 eye = e.getCamera().getPosition();
        float time = mc.level.getGameTime() % 1_000_000 + e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack pose = e.getPoseStack();
        boolean any = false;
        for (Shown s : Shown.ALL.values()) {
            if (s.level != mc.level) continue;
            Vec3 o = Vec3.atLowerCornerOf(s.core), at = Ports.world(s.level, o);
            if (at.distanceToSqr(eye) > FAR * FAR) continue;
            any = true;
            pose.pushPose();
            pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            if (!at.equals(o)) pose.mulPose(turned(s.level, o, at));
            Vec3 seen = Ports.local(s.level, s.core, eye);
            draw(s, pose, OWN, seen, time);
            pose.popPose();
        }
        if (any) OWN.endBatch();
    }
    /** On a ship: how it lies in the world. */
    private static Matrix4f turned(Level l, Vec3 o, Vec3 at) {
        Vector3f x = Ports.world(l, o.add(1, 0, 0)).subtract(at).toVector3f(), y = Ports.world(l, o.add(0, 1, 0)).subtract(at).toVector3f(), z = Ports.world(l, o.add(0, 0, 1)).subtract(at).toVector3f();
        return new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1);
    }

    private static void draw(Shown s, PoseStack pose, MultiBufferSource buffers, Vec3 eye, float time) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        var p = pose.last();
        BlockPos o = s.core;
        TextureAtlasSprite dark = atlas.apply(DARK);
        if (o.getCenter().distanceToSqr(eye) < NEAR * NEAR * 2) for (Spill.Hole h : s.holes) hole(to, p, dark, h, o);
        for (Spill.Jet j : s.jets) if (!j.of().isEmpty() && !j.of().is(dev.trey.tfmgpetro.leak.Leaks.GAS)) {
            var look = IClientFluidTypeExtensions.of(j.of().getFluid());
            jet(to, p, atlas.apply(look.getFlowingTexture()), look.getTintColor(j.of()), j, o, light(s.level, BlockPos.containing(j.at().add(j.out().getStepX() * 0.4, 0, j.out().getStepZ() * 0.4)), j.burns()));
        }
        if (s.cells != null && s.size > 0 && !s.cells.at.isEmpty() && s.of != null && !s.of.isEmpty()) {
            int size = Math.round(s.size * 4);
            if (s.mesh == null || s.meshFor < 0 || Math.abs(size - s.meshFor) * 24 > s.meshFor || size == 0) { s.mesh = mesh(s, o); s.meshFor = size; }
            var look = IClientFluidTypeExtensions.of(s.of.getFluid());
            TextureAtlasSprite t = atlas.apply(look.getStillTexture());
            int c = look.getTintColor(s.of), light = light(s.level, BlockPos.of(s.cells.at.getLong(0)), s.burns);
            float u = t.getU0(), v = t.getV0(), uw = t.getU1() - u, vw = t.getV1() - v, up = 0.02F + (s.id() & 7) * 0.002F;
            int a = (int) (230 * Math.min(1, s.size));
            for (int n = 0; n < s.mesh.length; n += 4) {
                float x = s.mesh[n], y = s.mesh[n + 1] + up, z = s.mesh[n + 2], w = s.mesh[n + 3], fx = x - (float) Math.floor(x), fz = z - (float) Math.floor(z);
                float u0 = u + uw * fx, v0 = v + vw * fz, u1 = u0 + uw * w, v1 = v0 + vw * w;
                vertex(to, p, x, y, z, c, a, u0, v0, light);
                vertex(to, p, x, y, z + w, c, a, u0, v1, light);
                vertex(to, p, x + w, y, z + w, c, a, u1, v1, light);
                vertex(to, p, x + w, y, z, c, a, u1, v0, light);
            }
        }
        boolean low = ClientConfig.flames() == ClientConfig.FlareGraphics.LOW || ClientConfig.lowDetail();
        VertexConsumer fire = buffers.getBuffer(VoxelFire.Type.CUBES);
        Vec3 cam = eye.subtract(Vec3.atLowerCornerOf(o));
        int k = 0;
        for (Spill.Jet j : s.jets) if (j.burns()) {
            // a tongue out of the hole, half forward and half up; from a door a broad one
            Vec3 at = j.at().subtract(Vec3.atLowerCornerOf(o)).add(j.out().getStepX() * 0.05, 0, j.out().getStepZ() * 0.05);
            Quaternionf q = new Quaternionf().rotationTo(0, 1, 0, j.out().getStepX(), 0.45F, j.out().getStepZ());
            flame(pose, fire, cam, at, (j.wide() > 0.2F ? 3 : 2) + j.range() * 0.8F, time, 11 + 5 * k++, q);
        }
        if (!s.burns || s.cells == null || s.cells.at.isEmpty()) return;
        int most = Math.max(1, Math.min(s.cells.at.size(), (int) s.size)), n = (int) Math.clamp(Math.sqrt(most) * (low ? 0.6 : 1.5), 1, low ? 6 : 18);
        for (int i = 0; i < n; i++) {
            BlockPos c = BlockPos.of(s.cells.at.getLong((int) ((i + 0.3) * most / n))).subtract(o);
            float tall = (float) Math.min(7, 1.8 + Math.sqrt(most) * 0.35) * (1.15F - 0.5F * i / n); // highest in the middle
            flame(pose, fire, cam, new Vec3(c.getX() + 0.5, c.getY(), c.getZ() + 0.5), tall, time, i * 3 + 1, null);
        }
    }

    private static void flame(PoseStack pose, VertexConsumer out, Vec3 cam, Vec3 at, float tall, float time, float seed, @javax.annotation.Nullable Quaternionf q) {
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        Vector3f e = cam.subtract(at).toVector3f();
        if (q != null) { pose.mulPose(q); new Quaternionf(q).conjugate().transform(e); }
        VoxelFire.flame(pose.last(), out, true, 1, e.length(), tall, time, seed, e.x, e.y, e.z);
        pose.popPose();
    }

    private static int light(Level l, BlockPos p, boolean burns) { return burns ? 0xF000F0 : LevelRenderer.getLightColor(l, p); }

    /** Squares of a whole block inside, of a quarter block along the edge: x, y, z, width. */
    private static float[] mesh(Shown s, BlockPos o) {
        int most = Math.min(s.cells.at.size(), (int) Math.ceil(s.size));
        float[] l = new float[most * 16 * 4];
        int n = 0;
        double r = 0;
        for (int i = 0; i < most; i++) { long c = s.cells.at.getLong(i); r = Math.max(r, Cells.far(s.from, BlockPos.getX(c), BlockPos.getZ(c))); }
        r = Math.min(r + 0.35, Math.max(0.45, Math.sqrt(s.size / Math.PI) * 1.6 + 0.6));
        for (int i = 0; i < most; i++) {
            BlockPos c = BlockPos.of(s.cells.at.getLong(i));
            int x = c.getX() - o.getX(), y = c.getY() - o.getY(), z = c.getZ() - o.getZ();
            if (Cells.far(s.from, c.getX(), c.getZ()) + 1.1 < r) { l[n++] = x; l[n++] = y; l[n++] = z; l[n++] = 1; continue; }
            for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) {
                double qx = c.getX() + a / 4.0 - 0.375, qz = c.getZ() + b / 4.0 - 0.375, w = 0.16 * Math.sin(qx * 2.7 + qz * 1.3) + 0.12 * Math.sin(qz * 4.1 - qx * 1.9);
                if (Cells.far(s.from, qx, qz) > r * (1 + w * 0.6)) continue;
                l[n++] = x + a / 4F; l[n++] = y; l[n++] = z + b / 4F; l[n++] = 0.25F;
            }
        }
        return Arrays.copyOf(l, n);
    }

    /** A dark gash with a bent rim. */
    private static void hole(VertexConsumer to, PoseStack.Pose p, TextureAtlasSprite t, Spill.Hole h, BlockPos o) {
        Direction d = h.out();
        double sx = d.getStepZ(), sz = -d.getStepX();
        for (int k = 0; k < 2; k++) {
            double r = k == 0 ? 0.13 : 0.075, off = k == 0 ? 0.012 : 0.02;
            int c = k == 0 ? 0x8A8F94 : 0x101010;
            double x = h.at().x - o.getX() + d.getStepX() * off, y = h.at().y - o.getY(), z = h.at().z - o.getZ() + d.getStepZ() * off;
            double[][] q = {{-1, -0.8}, {0.9, -1}, {1, 0.85}, {-0.85, 1}};
            for (double[] a : q) to.addVertex(p, (float) (x + sx * a[0] * r), (float) (y + a[1] * r), (float) (z + sz * a[0] * r)).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, 255).setUv(t.getU(0.5F), t.getV(0.5F)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(k == 0 ? 0xA000A0 : 0).setNormal(p, 0, 1, 0);
        }
    }

    /** An arc from the hole to the ground, seen from both sides; what has no force runs down the wall. */
    private static void jet(VertexConsumer to, PoseStack.Pose p, TextureAtlasSprite t, int c, Spill.Jet j, BlockPos o, int light) {
        int n = (int) Math.clamp(Math.ceil(j.fall() * 2), 3, 16);
        double sx = j.out().getStepZ() * j.wide(), sz = j.out().getStepX() * j.wide(), x0 = j.at().x - o.getX(), y0 = j.at().y - o.getY(), z0 = j.at().z - o.getZ(), fall = j.fall() - 0.02;
        for (int cross = 0; cross < (j.wide() > 0.2F ? 1 : 2); cross++) for (int i = 0; i < n; i++) {
            float[][] q = new float[4][];
            for (int e = 0; e < 4; e++) {
                double k = (i + (e >> 1)) / (double) n, out = 0.03 + j.range() * k, y = y0 - fall * k * k, s = e == 0 || e == 3 ? -1 : 1;
                q[e] = cross == 0 ? new float[]{(float) (x0 + j.out().getStepX() * out + sx * s), (float) y, (float) (z0 + j.out().getStepZ() * out + sz * s)}
                        : new float[]{(float) (x0 + j.out().getStepX() * (out + s * j.wide() * 0.5)), (float) (y + s * j.wide() * 0.7), (float) (z0 + j.out().getStepZ() * (out + s * j.wide() * 0.5))};
            }
            float u0 = t.getU(0), u1 = t.getU(j.wide() > 0.2F ? 0.34F : 0.1F), v0 = t.getV(0), v1 = t.getV(0.25F);
            for (int e = 0; e < 4; e++) vertex(to, p, q[e][0], q[e][1], q[e][2], c, 235, e == 0 || e == 3 ? u0 : u1, e < 2 ? v0 : v1, light);
        }
    }
    private static void vertex(VertexConsumer to, PoseStack.Pose p, float x, float y, float z, int c, int a, float u, float v, int light) {
        to.addVertex(p, x, y, z).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    private LeakRenderer() {}
}
