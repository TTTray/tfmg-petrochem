package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.fluids.particle.FluidParticleData;
import dev.trey.tfmgpetro.ClientConfig;
import dev.trey.tfmgpetro.arm.Ports;
import dev.trey.tfmgpetro.leak.Cells;
import dev.trey.tfmgpetro.leak.Flames;
import dev.trey.tfmgpetro.leak.Shown;
import dev.trey.tfmgpetro.leak.Slick;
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
            s.size += Math.clamp((s.area - s.size) * (s.wild ? 0.12F : 0.05F), -0.4F, s.wild ? 12F : 1.5F) + Math.signum(s.area - s.size) * 0.01F;
            if (Math.abs(s.area - s.size) < 0.02F) s.size = s.area;
            boolean over = s.area == 0 && s.size <= 0 && s.jets.isEmpty() && s.holes.isEmpty() && s.flames.all.isEmpty();
            if (over || s.level != mc.level || !s.level.hasChunkAt(s.core)) { it.remove(); continue; }
            if (s.area == 0 && s.size <= 0 && s.jets.isEmpty() && s.flames.all.isEmpty()) continue;
            if (Ports.world(s.level, s.core.getCenter()).distanceToSqr(eye) > FAR * FAR) {
                if (s.area == 0 && s.jets.isEmpty()) s.flames.all.clear();
                continue;
            }
            long now = s.level.getGameTime();
            int want = (int) Math.ceil(s.size);
            if (s.cells == null || s.looked + 200 < now || s.cells.at.size() < want && s.looked + 20 <= now) {
                Cells next = Cells.of(s.level, s.from, Math.max(want, s.area), s.wild);
                if (s.cells == null || !next.at.equals(s.cells.at)) { s.cells = next; s.meshFor = -1; }
                s.looked = now;
            }
            int count = Math.min(want, s.cells.at.size());
            boolean low = ClientConfig.flames() == ClientConfig.FlareGraphics.LOW || ClientConfig.lowDetail();
            if (s.meshFor != count && (s.meshFor < 0 || Math.abs(count - s.meshFor) * 24 > s.meshFor || s.size == s.area)) {
                s.mesh = Slick.mesh(s.cells, count, s.core);
                s.meshFor = count;
                s.refreshFire = true;
            }
            if (s.refreshFire || s.low != low) {
                s.flames.update(s.cells, s.meshFor, s.burns, low, s.jets);
                s.refreshFire = false;
                s.low = low;
            }
            s.flames.tick();
            particles(mc, s, eye);
        }
    }

    private static void particles(Minecraft mc, Shown s, Vec3 eye) {
        double away = Ports.world(s.level, s.core.getCenter()).distanceTo(eye);
        if (away > NEAR * 2) return;
        double much = switch (mc.options.particles().get()) { case ALL -> 1; case DECREASED -> 0.5; case MINIMAL -> 0.12; } * (ClientConfig.lowDetail() ? 0.4 : 1) * (away > NEAR ? 0.3 : 1);
        var r = s.level.random;
        double spray = much * Math.min(1, 8.0 / Math.max(1, s.jets.size()));
        Vec3 local = Ports.local(s.level, s.core, eye);
        for (Spill.Jet j : s.jets) {
            if (r.nextDouble() > spray || j.at().distanceToSqr(local) > NEAR * NEAR) continue;
            boolean gas = j.of().is(dev.trey.tfmgpetro.leak.Leaks.GAS);
            double side = (r.nextDouble() - 0.5) * 2 * j.wide(), x = j.at().x + j.out().getStepZ() * side, z = j.at().z + j.out().getStepX() * side, ox = j.out().getStepX(), oz = j.out().getStepZ();
            if (gas) { add(s.level, ParticleTypes.CLOUD, x + ox * 0.2, j.at().y + j.out().getStepY() * 0.2, z + oz * 0.2, ox * 0.25, 0.03 + j.out().getStepY() * 0.25, oz * 0.25); continue; }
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
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = mc.level.getGameTime() % 1_000_000 + partial;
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
            draw(s, pose, OWN, seen, time, partial);
            pose.popPose();
        }
        if (any) OWN.endBatch();
    }
    /** On a ship: how it lies in the world. */
    private static Matrix4f turned(Level l, Vec3 o, Vec3 at) {
        Vector3f x = Ports.world(l, o.add(1, 0, 0)).subtract(at).toVector3f(), y = Ports.world(l, o.add(0, 1, 0)).subtract(at).toVector3f(), z = Ports.world(l, o.add(0, 0, 1)).subtract(at).toVector3f();
        return new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1);
    }

    private static void draw(Shown s, PoseStack pose, MultiBufferSource buffers, Vec3 eye, float time, float partial) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        var p = pose.last();
        BlockPos o = s.core;
        TextureAtlasSprite dark = atlas.apply(DARK);
        for (Spill.Hole h : s.holes) if (h.at().distanceToSqr(eye) <= NEAR * NEAR) hole(to, p, dark, h, o);
        for (Spill.Jet j : s.jets) if (j.at().distanceToSqr(eye) <= NEAR * NEAR && !j.of().isEmpty() && !j.of().is(dev.trey.tfmgpetro.leak.Leaks.GAS)) {
            var look = IClientFluidTypeExtensions.of(j.of().getFluid());
            jet(to, p, atlas.apply(look.getFlowingTexture(j.of())), look.getTintColor(j.of()), j, o, light(s.level, BlockPos.containing(j.at().relative(j.out(), 0.4)), j.burns()));
        }
        if (s.meshFor > 0 && s.cells != null && !s.of.isEmpty()) {
            var look = IClientFluidTypeExtensions.of(s.of.getFluid());
            TextureAtlasSprite t = atlas.apply(look.getStillTexture(s.of));
            int c = look.getTintColor(s.of), light = light(s.level, BlockPos.of(s.cells.at.getLong(0)), s.burns);
            float up = 0.022F + (s.id() & 7) * 0.002F, alpha = 255 * Math.min(1, s.size);
            float[] m = s.mesh;
            for (int n = 0; n < m.length; n += Slick.STRIDE) {
                float shade = Math.min(1, m[n + 5]);
                int rgb = (int) ((c >> 16 & 255) * shade) << 16 | (int) ((c >> 8 & 255) * shade) << 8 | (int) ((c & 255) * shade);
                vertex(to, p, m[n], m[n + 1] + up, m[n + 2], rgb, (int) (alpha * m[n + 6]), t.getU(m[n + 3]), t.getV(m[n + 4]), light);
            }
        }
        if (s.flames.all.isEmpty()) return;
        VertexConsumer fire = buffers.getBuffer(VoxelFire.Type.CUBES);
        Vec3 cam = eye.subtract(Vec3.atLowerCornerOf(o));
        for (Flames.Flame f : s.flames.all) {
            float tall = f.height(partial);
            if (tall <= 0) continue;
            Vec3 at = f.at.subtract(Vec3.atLowerCornerOf(o));
            Quaternionf q = null;
            if (f.out != null) {
                if (f.at.distanceToSqr(eye) > NEAR * NEAR) continue;
                at = at.relative(f.out, 0.05);
                q = new Quaternionf().rotationTo(0, 1, 0, f.out.getStepX(), f.out.getStepY() + 0.45F, f.out.getStepZ());
            }
            flame(pose, fire, cam, at, tall, time, f.seed, q);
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

    /** A dark gash with a bent rim. The second axis runs along Z on the roof and floor. */
    private static final double[][] RIM = {{-1, -0.8}, {0.9, -1}, {1, 0.85}, {-0.85, 1}};
    private static void hole(VertexConsumer to, PoseStack.Pose p, TextureAtlasSprite t, Spill.Hole h, BlockPos o) {
        Direction d = h.out();
        boolean flat = d.getAxis().isVertical();
        double sx = flat ? 1 : d.getStepZ(), sz = -d.getStepX();
        for (int k = 0; k < 2; k++) {
            double r = h.radius() * (k == 0 ? 1 : 0.58), off = k == 0 ? 0.012 : 0.02;
            int c = k == 0 ? 0x8A8F94 : 0x101010;
            double x = h.at().x - o.getX() + d.getStepX() * off, y = h.at().y - o.getY() + d.getStepY() * off, z = h.at().z - o.getZ() + d.getStepZ() * off;
            for (double[] a : RIM) vertex(to, p, (float) (x + sx * a[0] * r), (float) (y + (flat ? 0 : a[1] * r)),
                    (float) (z + (sz * a[0] - d.getStepY() * a[1]) * r), c, 255, t.getU(0.5F), t.getV(0.5F), k == 0 ? 0xA000A0 : 0);
        }
    }

    /** Emit the arc directly. A busy tank can draw thousands of these quads per frame. */
    private static void jet(VertexConsumer to, PoseStack.Pose p, TextureAtlasSprite t, int c, Spill.Jet j, BlockPos o, int light) {
        boolean vertical = j.out().getAxis().isVertical();
        int n = vertical ? 1 : (int) Math.clamp(Math.ceil(j.fall() * 2), 3, 16);
        double x0 = j.at().x - o.getX(), y0 = j.at().y - o.getY(), z0 = j.at().z - o.getZ(), fall = j.fall() - 0.02;
        int dx = j.out().getStepX(), dz = j.out().getStepZ();
        float u0 = t.getU(0), u1 = t.getU(j.wide() > 0.2F ? 0.34F : 0.1F), v0 = t.getV(0), v1 = t.getV(0.25F);
        for (int cross = 0; cross < (j.wide() > 0.2F ? 1 : 2); cross++) {
            double sx = vertical ? 1 - cross : cross == 0 ? dz : dx * 0.5;
            double sy = vertical || cross == 0 ? 0 : 0.7;
            double sz = vertical ? cross : cross == 0 ? dx : dz * 0.5;
            for (int i = 0; i < n; i++) for (int e = 0; e < 4; e++) {
                double k = (i + (e >> 1)) / (double) n, out = 0.03 + j.range() * k;
                float side = e == 0 || e == 3 ? -j.wide() : j.wide();
                vertex(to, p, (float) (x0 + dx * out + sx * side), (float) (y0 - fall * k * k + sy * side),
                        (float) (z0 + dz * out + sz * side), c, 235, side < 0 ? u0 : u1, e < 2 ? v0 : v1, light);
            }
        }
    }
    private static void vertex(VertexConsumer to, PoseStack.Pose p, float x, float y, float z, int c, int a, float u, float v, int light) {
        to.addVertex(p, x, y, z).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    private LeakRenderer() {}
}
