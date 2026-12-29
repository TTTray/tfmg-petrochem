package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import dev.trey.tfmgpetro.unit.TowerBlockEntity;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** What stands on the trays, only for towers one can look into; and where a block of the wall is missing, for whoever wears goggles. */
final class TowerRenderer {
    private static final double FAR = 48;

    static void draw(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        spill(t, pose, buffers);
        signs(t, pose, buffers);
        if (t.windows() == 0 || t.trays() == 0 || t.getLevel() == null) return;
        var eye = mc.gameRenderer.getMainCamera().getPosition();
        boolean here = t.getLevel() == mc.level;
        int n = t.size();
        double m = n / 2.0, r = dev.trey.tfmgpetro.unit.Round.flat(n) - 3 / 16.0, w = r * Math.tan(Math.PI / 8), hole = (n - 1) / 2 - m;
        java.util.List<double[]> eight = java.util.List.of(new double[]{-r, -w}, new double[]{-w, -r}, new double[]{w, -r}, new double[]{r, -w}, new double[]{r, w}, new double[]{w, r}, new double[]{-w, r}, new double[]{-r, w});
        // three pieces that leave the hole with the rungs open
        double edge = 1.25 - m;
        java.util.List<java.util.List<double[]>> pieces = java.util.List.of(cut(eight, 1, 0, edge), cut(cut(eight, -1, 0, -edge), 0, 1, hole + 1), cut(cut(eight, -1, 0, -edge), 0, -1, -hole));
        VertexConsumer to = null;
        for (int y = 1; y <= t.rings(); y++) if (t.tray(y)) {
            if (here && t.getBlockPos().offset(n / 2, y, n / 2).getCenter().distanceToSqr(eye) > FAR * FAR) continue;
            FluidStack f = t.on(y);
            if (f.isEmpty()) continue;
            var look = IClientFluidTypeExtensions.of(f.getFluid());
            var s = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture());
            int c = look.getTintColor(f), light = LevelRenderer.getLightColor(t.getLevel(), t.getBlockPos().offset(n / 2, y, n / 2));
            if (to == null) to = buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            float h = y + 0.27F;
            var p = pose.last();
            for (var piece : pieces) for (int i = 1; i + 1 < piece.size(); i++)
                for (double[] q : new double[][]{piece.getFirst(), piece.getFirst(), piece.get(i + 1), piece.get(i)})
                    to.addVertex(p, (float) (m + q[0]), h, (float) (m + q[1])).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, 225).setUv(s.getU((float) (0.5 + q[0] / n)), s.getV((float) (0.5 + q[1] / n))).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        }
    }

    /** Over every flange what comes out there. */
    private static void signs(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        if (t.signs.isEmpty() || t.getLevel() == null) return;
        boolean here = t.getLevel() == mc.level;
        var eye = here ? dev.trey.tfmgpetro.arm.Ports.local(t.getLevel(), t.getBlockPos(), mc.gameRenderer.getMainCamera().getPosition()) : null;
        var font = mc.font;
        double off = dev.trey.tfmgpetro.unit.Round.flat(t.size()), m = t.size() / 2.0;
        for (var s : t.signs) {
            if (eye != null && s.at().getCenter().distanceToSqr(eye) > 28 * 28) continue;
            boolean top = s.out() == Direction.UP; // that one is told at the edge of the roof, over the others
            Direction d = top ? Direction.EAST : s.out();
            var text = t.text(s).getVisualOrderText();
            int w = font.width(text);
            boolean ns = d.getAxis() == Direction.Axis.Z;
            pose.pushPose();
            BlockPos r = s.at().subtract(t.getBlockPos());
            pose.translate(ns ? r.getX() + 0.5 : m + d.getStepX() * (off + 0.24), r.getY() + (top ? 0.3 : s.gives() == 0 && r.getY() == 1 ? -0.06 : 1.17), ns ? m + d.getStepZ() * (off + 0.24) : (top ? (t.size() - 1) / 2 : r.getZ()) + 0.5);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-d.toYRot()));
            float k = Math.min(0.026F, 1.7F / Math.max(1, w));
            pose.scale(k, -k, k);
            font.drawInBatch(text, -w / 2F, -4, 0x05FFFFFF, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0xF0101418, 0xF000F0); // the plate
            pose.translate(0, 0, 0.6);
            font.drawInBatch(text, -w / 2F, -4, s.gives() == 0 ? 0xFFFFD36B : 0xFFFFFFFF, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, 0xF000F0);
            pose.popPose();
        }
    }

    /** Over the flanges of a machine what goes in or comes out, as long as no pipe is there or whoever looks wears goggles. It turns to the eye. */
    static void labels(dev.trey.tfmgpetro.unit.UnitBlockEntity u, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        if (u.sections() == 0 || mc.player == null || u.getLevel() != mc.level) return;
        var camera = mc.gameRenderer.getMainCamera();
        var eye = dev.trey.tfmgpetro.arm.Ports.local(u.getLevel(), u.getBlockPos(), camera.getPosition());
        if (u.getBlockPos().getCenter().distanceToSqr(eye) > 40 * 40) return;
        boolean goggles = GogglesItem.isWearingGoggles(mc.player);
        for (var p : u.ports()) {
            BlockPos at = u.at(p);
            if (at.getCenter().distanceToSqr(eye) > 14 * 14) continue;
            Direction d = u.side(p.face());
            if (!goggles && !u.getLevel().getBlockState(at.relative(d)).isAir()) continue;
            var text = u.label(p).getVisualOrderText();
            int w = mc.font.width(text);
            BlockPos r = at.subtract(u.getBlockPos());
            pose.pushPose();
            pose.translate(r.getX() + 0.5 + d.getStepX() * 0.95, r.getY() + (d == Direction.UP ? 1.35 : 1.02), r.getZ() + 0.5 + d.getStepZ() * 0.95);
            pose.mulPose(camera.rotation());
            pose.scale(0.016F, -0.016F, 0.016F);
            mc.font.drawInBatch(text, -w / 2F, -4, 0x05FFFFFF, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0xF0101418, 0xF000F0);
            pose.translate(0, 0, 0.6);
            mc.font.drawInBatch(text, -w / 2F, -4, 0xFF000000 | (p.role() == dev.trey.tfmgpetro.unit.UnitPort.Role.COOL ? 0x7FC0FF : u.gives(p) ? 0x9BE8A4 : 0xFFD36B), false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, 0xF000F0);
            pose.popPose();
        }
    }

    /** What pours out of an open door, and the puddle below it, in squares of a quarter block. */
    static void spill(dev.trey.tfmgpetro.unit.UnitBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        var e = t.puddleAt;
        if (t.puddle <= 0 || t.puddleOf.isEmpty() || t.getLevel() == null || e == null) return;
        BlockPos o = t.getBlockPos();
        Direction out = e.out();
        boolean ns = out.getAxis() == Direction.Axis.Z;
        int way = ns ? out.getStepZ() : out.getStepX();
        double along = ns ? e.edge().x : e.edge().z, wall = ns ? e.edge().z : e.edge().x; // in the world, like everything below
        int face = ns ? e.at().getZ() + Math.max(0, way) : e.at().getX() + Math.max(0, way);
        var look = IClientFluidTypeExtensions.of(t.puddleOf.getFluid());
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        int c = look.getTintColor(t.puddleOf) & 0xFFFFFF, light = LevelRenderer.getLightColor(t.getLevel(), e.at().relative(out));
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        var p = pose.last();
        double sill = e.at().getY() + 0.12, ground = e.at().getY() + 1 - t.drop() + 0.02;
        // a point at so much along the wall and so far out from it
        Spot at = (a, r, h) -> ns ? new float[]{(float) (a - o.getX()), (float) (h - o.getY()), (float) (r - o.getZ())} : new float[]{(float) (r - o.getX()), (float) (h - o.getY()), (float) (a - o.getZ())};
        if (t.pours()) {
            var s = atlas.apply(look.getFlowingTexture());
            double[][] path = new double[2 + (int) Math.max(1, Math.ceil(sill - ground))][];
            path[0] = new double[]{wall - way * 0.2, sill};
            path[1] = new double[]{wall + way * 0.3, sill - 0.04};
            for (int i = 2; i < path.length; i++) path[i] = new double[]{wall + way * (0.3 + 0.25 * Math.sqrt(i - 1)), Math.max(ground, sill - (i - 1))};
            for (int i = 1; i < path.length; i++) {
                float v0 = s.getV(0), v1 = s.getV((float) Math.min(0.5, 0.5 * Math.hypot(path[i][0] - path[i - 1][0], path[i][1] - path[i - 1][1]))), u0 = s.getU(0), u1 = s.getU(0.34F);
                quad(to, p, c, 235, light, new float[][]{at.of(along - 0.33, path[i - 1][0], path[i - 1][1]), at.of(along + 0.33, path[i - 1][0], path[i - 1][1]), at.of(along + 0.33, path[i][0], path[i][1]), at.of(along - 0.33, path[i][0], path[i][1])}, new float[][]{{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}});
            }
        }
        if (t.drop() >= 24) return;
        var s = atlas.apply(look.getStillTexture());
        double r = 0.4 + 2.2 * Math.sqrt(t.puddle), mid = 0.35 + r * 0.6;
        int alpha = (int) (230 * Math.min(1, t.puddle * 5));
        // which squares are wet is worked out anew only when it has grown a little, not for every picture
        int size = Math.round(t.puddle * 25);
        if (t.wet == null || t.wetFor != size) { t.wet = wet(t, o, out, ns, way, face, along, mid, r); t.wetFor = size; }
        float u = s.getU0(), v = s.getV0(), uw = (s.getU1() - u) / 4, vw = (s.getV1() - v) / 4, y = (float) (ground - o.getY());
        int red = c >> 16 & 255, green = c >> 8 & 255, blue = c & 255;
        for (int n = 0; n < t.wet.length; n += 6) {
            float x0 = t.wet[n], z0 = t.wet[n + 1], x1 = t.wet[n + 2], z1 = t.wet[n + 3], u0 = u + uw * t.wet[n + 4], v0 = v + vw * t.wet[n + 5];
            to.addVertex(p, x0, y, z0).setColor(red, green, blue, alpha).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
            to.addVertex(p, x0, y, z1).setColor(red, green, blue, alpha).setUv(u0, v0 + vw).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
            to.addVertex(p, x1, y, z1).setColor(red, green, blue, alpha).setUv(u0 + uw, v0 + vw).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
            to.addVertex(p, x1, y, z0).setColor(red, green, blue, alpha).setUv(u0 + uw, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        }
    }
    /** The wet squares, six numbers each: corner, opposite corner, and which sixteenth of the texture. */
    private static float[] wet(dev.trey.tfmgpetro.unit.UnitBlockEntity t, BlockPos o, Direction out, boolean ns, int way, int face, double along, double mid, double r) {
        float[] l = new float[35 * 16 * 6];
        int n = 0;
        for (int f = 0; f < 5; f++) for (int g = -3; g <= 3; g++) {
            int ax = (int) Math.floor(along) + g, row = way > 0 ? face + f : face - 1 - f;
            BlockPos q = new BlockPos(ns ? ax : row, t.puddleAt.at().getY() + 1 - t.drop(), ns ? row : ax);
            if (!t.getLevel().getBlockState(q.below()).isFaceSturdy(t.getLevel(), q.below(), Direction.UP) || !t.getLevel().getBlockState(q).getCollisionShape(t.getLevel(), q).isEmpty()) continue;
            for (int i = 0; i < 4; i++) for (int k = 0; k < 4; k++) {
                double a = ax + i / 4.0, b = f + k / 4.0, x = ns ? a - o.getX() : a - o.getZ(), w = 0.16 * Math.sin(x * 2.7 + b * 1.3) + 0.12 * Math.sin(b * 4.1 - x * 1.9);
                if (Math.hypot(a + 0.125 - along, b + 0.125 - mid) > r * (1 + w)) continue;
                double b0 = face + way * b, b1 = face + way * (b + 0.25), lo = Math.min(b0, b1), hi = Math.max(b0, b1);
                l[n++] = (float) ((ns ? a : lo) - o.getX()); l[n++] = (float) ((ns ? lo : a) - o.getZ());
                l[n++] = (float) ((ns ? a + 0.25 : hi) - o.getX()); l[n++] = (float) ((ns ? hi : a + 0.25) - o.getZ());
                l[n++] = i; l[n++] = k;
            }
        }
        return java.util.Arrays.copyOf(l, n);
    }
    private interface Spot { float[] of(double along, double from, double high); }
    private static void quad(VertexConsumer to, PoseStack.Pose p, int c, int alpha, int light, float[][] at, float[][] uv) {
        for (int i = 0; i < 4; i++) to.addVertex(p, at[i][0], at[i][1], at[i][2]).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, alpha).setUv(uv[i][0], uv[i][1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** The part of a surface where x * nx + z * nz is at least d. */
    private static java.util.List<double[]> cut(java.util.List<double[]> all, double nx, double nz, double d) {
        java.util.List<double[]> l = new java.util.ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            double[] a = all.get((i + all.size() - 1) % all.size()), b = all.get(i);
            double da = a[0] * nx + a[1] * nz - d, db = b[0] * nx + b[1] * nz - d;
            if (da >= 0 != db >= 0) { double k = da / (da - db); l.add(new double[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k}); }
            if (db >= 0) l.add(b);
        }
        return l;
    }

    /** Whether its inside and its bolts have to be drawn. It is built into the chunk, so the chunk is made anew when that changes. */
    private static void look(TowerBlockEntity t, Minecraft mc) {
        if (t.getLevel() != mc.level) return;
        var room = t.room();
        var eye = dev.trey.tfmgpetro.arm.Ports.local(t.getLevel(), t.getBlockPos(), mc.gameRenderer.getMainCamera().getPosition());
        boolean closed = dev.trey.tfmgpetro.ClientConfig.hideInsides() && t.tight() && !room.inflate(0.3).contains(eye);
        int from = dev.trey.tfmgpetro.ClientConfig.simplerFrom() - (t.distant ? 8 : 0); // not to and fro at the border
        boolean distant = !dev.trey.tfmgpetro.ClientConfig.lowDetail() && from > 0 && room.distanceToSqr(eye) > (double) from * from;
        if (closed == t.closed && distant == t.distant) return;
        t.closed = closed;
        t.distant = distant;
        mc.levelRenderer.setBlocksDirty((int) room.minX, (int) room.minY, (int) room.minZ, (int) room.maxX, (int) room.maxY, (int) room.maxZ);
    }

    static void gap(TowerBlockEntity t) {
        Minecraft mc = Minecraft.getInstance();
        look(t, mc);
        if (t.gap() == null || t.getLevel() != mc.level || mc.player == null || !GogglesItem.isWearingGoggles(mc.player) || t.gap().distSqr(mc.player.blockPosition()) > 24 * 24) return;
        Outliner.getInstance().showAABB(t, new AABB(t.gap()).deflate(0.02)).colored(0xE8B23A).lineWidth(1 / 16F);
    }

    private TowerRenderer() {}
}
