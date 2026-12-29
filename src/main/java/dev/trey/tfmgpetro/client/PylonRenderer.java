package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.trey.tfmgpetro.power.PylonBlock;
import dev.trey.tfmgpetro.power.PylonBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Hangs the wires. Each pylon draws them up to the middle, so a line is there as far as its pylons are. */
final class PylonRenderer implements BlockEntityRenderer<PylonBlockEntity> {
    static final RenderType WIRE = RenderType.entitySolid(ResourceLocation.withDefaultNamespace("textures/block/black_concrete.png"));
    /** Where the insulators end, from the middle of the foot: sideways and up. The last one is the bare wire on top. */
    static final float[][] ENDS = {{3.25F, 9.12F}, {2.25F, 12.12F}, {0, 14.45F}};

    /** What a duct ends at, looking south: a short one for the box of a pylon, a long one for generators. */
    static final net.minecraft.client.resources.model.ModelResourceLocation STUB = BigPumpRenderer.model("duct_stub"), STUB_LONG = BigPumpRenderer.model("duct_stub_long");

    @Override public int getViewDistance() { return 256; }

    @Override
    public AABB getRenderBoundingBox(PylonBlockEntity at) {
        AABB box = new AABB(at.getBlockPos()).inflate(4, 0, 4).expandTowards(0, 15, 0);
        for (int i = 0; i < at.wireCount(); i++) box = box.minmax(new AABB(Vec3.atLowerCornerOf(at.getBlockPos().offset(at.wireTo(i).subtract(at.getBlockPos())).offset(0, 8, 0)), Vec3.atLowerCornerOf(at.getBlockPos().offset(0, 8, 0))));
        return box;
    }

    @Override
    public void render(PylonBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (at.getLevel() == null) return;
        if (at.getLevel() != net.minecraft.client.Minecraft.getInstance().level || net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(at.getBlockPos().getCenter()) < 48 * 48) for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL)
            if (dev.trey.tfmgpetro.duct.DuctNet.open(at.getLevel().getBlockState(at.getBlockPos().relative(d)), d.getOpposite(), true)) {
                pose.pushPose();
                pose.translate(0.5, 0, 0.5);
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-d.toYRot()));
                pose.translate(-0.5, 0, -0.5);
                BigPumpRenderer.draw(STUB, pose, buffers, light, overlay);
                pose.popPose();
            }
        if (at.wireCount() == 0) return;
        VertexConsumer out = buffers.getBuffer(WIRE);
        BlockPos p = at.getBlockPos();
        boolean x = PylonBlock.alongX(at.getBlockState());
        int l = net.minecraft.client.renderer.LevelRenderer.getLightColor(at.getLevel(), p.above(PylonBlock.TOP + 1));
        // In a Ponder scene the camera of the world says nothing.
        Vec3 eye = at.getLevel() != net.minecraft.client.Minecraft.getInstance().level ? Vec3.atCenterOf(p) : net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        // Never thinner than a pixel or so, or it falls into dots.
        float thick = (float) Math.max(1, Math.sqrt(eye.distanceToSqr(Vec3.atCenterOf(p))) / 45);
        boolean far = eye.distanceToSqr(Vec3.atCenterOf(p)) > 96 * 96;
        for (int i = 0; i < at.wireCount(); i++) {
            BlockPos d = at.wireTo(i).subtract(p);
            boolean ox = at.wireAlongX(i);
            // Wires do not cross: the side that is on the left here is on the left there.
            double way = x ? ox ? 1 : -Math.signum(d.getX()) * Math.signum(d.getZ()) : ox ? -Math.signum(d.getX()) * Math.signum(d.getZ()) : 1;
            if (way == 0) way = 1;
            for (float[] e : ENDS) for (int s = -1; s <= 1; s += 2) {
                if (e[0] == 0 && s > 0) continue;
                Vec3 a = new Vec3(0.5 + (x ? s * e[0] : 0), e[1], 0.5 + (x ? 0 : s * e[0]));
                Vec3 b = new Vec3(d.getX() + 0.5 + (ox ? s * way * e[0] : 0), d.getY() + e[1], d.getZ() + 0.5 + (ox ? 0 : s * way * e[0]));
                wire(out, pose, a, b, (e[0] == 0 ? 0.022F : 0.035F) * thick, far ? 4 : 10, l);
            }
        }
    }

    /** Half of a hanging wire. */
    static void wire(VertexConsumer out, PoseStack pose, Vec3 a, Vec3 b, float r, int steps, int light) {
        double span = a.distanceTo(b), sag = Math.min(span * 0.035, 5);
        Vec3 flat = new Vec3(b.x - a.x, 0, b.z - a.z), side = flat.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : new Vec3(-flat.z, 0, flat.x).normalize();
        Vec3 was = a;
        for (int i = 1; i <= steps; i++) {
            double t = 0.5 * i / steps;
            Vec3 now = a.lerp(b, t).subtract(0, 4 * sag * t * (1 - t), 0);
            Vec3 u = new Vec3(0, r, 0), v = side.scale(r);
            if (steps <= 2) { // a pixel wide from there: two flat bands, seen from both sides
                for (Vec3 w : new Vec3[]{u.add(v), u.subtract(v)}) { // crossed, or it would vanish seen from its edge
                    quad(out, pose, was, now, w.scale(-1), w, 0, 1, light);
                    quad(out, pose, was, now, w, w.scale(-1), 0, 1, light);
                }
                was = now;
                continue;
            }
            quad(out, pose, was, now, u.add(v), u.subtract(v), 0, 1, light);
            quad(out, pose, was, now, u.scale(-1).subtract(v), v.subtract(u), 0, -1, light);
            quad(out, pose, was, now, v.subtract(u), u.add(v), side.x, 0, light);
            quad(out, pose, was, now, u.subtract(v), u.scale(-1).subtract(v), -side.x, 0, light);
            was = now;
        }
    }

    private static void quad(VertexConsumer out, PoseStack pose, Vec3 a, Vec3 b, Vec3 one, Vec3 two, double nx, double ny, int light) {
        for (int i = 0; i < 4; i++) {
            Vec3 q = (i < 2 ? a : b).add(i == 0 || i == 3 ? one : two);
            out.addVertex(pose.last(), (float) q.x, (float) q.y, (float) q.z).setColor(0xFFB8BCC0).setUv(i < 2 ? 0.1F : 0.9F, i == 0 || i == 3 ? 0.1F : 0.9F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), (float) nx, (float) ny, 0);
        }
    }
}
