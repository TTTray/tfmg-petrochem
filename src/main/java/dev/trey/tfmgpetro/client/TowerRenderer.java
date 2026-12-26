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

    /** What pours out of an open door, and the puddle below it, in squares of a quarter block. */
    private static void spill(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        BlockPos o = t.getBlockPos(), door = t.door();
        if (t.puddle <= 0 || t.puddleOf.isEmpty() || t.getLevel() == null) return;
        BlockPos d = door != null ? door : t.puddleAt;
        if (d == null) return;
        t.puddleAt = d;
        int n = t.size(), x = d.getX() - o.getX(), z = d.getZ() - o.getZ();
        Direction out = z == 0 ? Direction.NORTH : z == n - 1 ? Direction.SOUTH : x == 0 ? Direction.WEST : Direction.EAST;
        boolean ns = out.getAxis() == Direction.Axis.Z;
        double m = n / 2.0, along = n == 4 ? m + ((ns ? x : z) < 2 ? -0.375 : 0.375) : m, wall = dev.trey.tfmgpetro.unit.Round.flat(n);
        var look = IClientFluidTypeExtensions.of(t.puddleOf.getFluid());
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        int c = look.getTintColor(t.puddleOf) & 0xFFFFFF, light = LevelRenderer.getLightColor(t.getLevel(), d.relative(out));
        VertexConsumer to = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        var p = pose.last();
        double sill = d.getY() - o.getY() + 0.12, ground = d.getY() - o.getY() + 1 - t.drop() + 0.02;
        // a point at so much along the wall and so far from the middle of the tower
        Spot at = (a, r, h) -> ns ? new float[]{(float) a, (float) h, (float) (m + out.getStepZ() * r)} : new float[]{(float) (m + out.getStepX() * r), (float) h, (float) a};
        if (t.pours()) {
            var s = atlas.apply(look.getFlowingTexture());
            double[][] way = new double[2 + (int) Math.max(1, Math.ceil(sill - ground))][];
            way[0] = new double[]{wall - 0.2, sill};
            way[1] = new double[]{wall + 0.3, sill - 0.04};
            for (int i = 2; i < way.length; i++) way[i] = new double[]{wall + 0.3 + 0.25 * Math.sqrt(i - 1), Math.max(ground, sill - (i - 1))};
            for (int i = 1; i < way.length; i++) {
                float v0 = s.getV(0), v1 = s.getV((float) Math.min(0.5, 0.5 * Math.hypot(way[i][0] - way[i - 1][0], way[i][1] - way[i - 1][1]))), u0 = s.getU(0), u1 = s.getU(0.34F);
                quad(to, p, c, 235, light, new float[][]{at.of(along - 0.33, way[i - 1][0], way[i - 1][1]), at.of(along + 0.33, way[i - 1][0], way[i - 1][1]), at.of(along + 0.33, way[i][0], way[i][1]), at.of(along - 0.33, way[i][0], way[i][1])}, new float[][]{{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}});
            }
        }
        if (t.drop() >= 24) return;
        var s = atlas.apply(look.getStillTexture());
        double r = 0.4 + 2.2 * Math.sqrt(t.puddle), mid = m + 0.35 + r * 0.6;
        int alpha = (int) (230 * Math.min(1, t.puddle * 5));
        for (int f = 0; f < 5; f++) for (int g = -3; g <= 3; g++) {
            int ax = (int) Math.floor(along) + g; // blocks along the wall
            BlockPos q = new BlockPos(ns ? o.getX() + ax : o.getX() + (out.getStepX() > 0 ? n + f : -1 - f), d.getY() + 1 - t.drop(), ns ? o.getZ() + (out.getStepZ() > 0 ? n + f : -1 - f) : o.getZ() + ax);
            if (!t.getLevel().getBlockState(q.below()).isFaceSturdy(t.getLevel(), q.below(), Direction.UP) || !t.getLevel().getBlockState(q).getCollisionShape(t.getLevel(), q).isEmpty()) continue;
            for (int i = 0; i < 4; i++) for (int k = 0; k < 4; k++) {
                double a = ax + i / 4.0, b = m + f + k / 4.0, w = 0.16 * Math.sin(a * 2.7 + b * 1.3) + 0.12 * Math.sin(b * 4.1 - a * 1.9);
                if (Math.hypot(a + 0.125 - along, b + 0.125 - mid) > r * (1 + w)) continue;
                float u0 = s.getU(i / 4F), u1 = s.getU((i + 1) / 4F), v0 = s.getV(k / 4F), v1 = s.getV((k + 1) / 4F);
                quad(to, p, c, alpha, light, new float[][]{at.of(a, b, ground), at.of(a + 0.25, b, ground), at.of(a + 0.25, b + 0.25, ground), at.of(a, b + 0.25, ground)}, new float[][]{{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}});
            }
        }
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

    static void gap(TowerBlockEntity t) {
        Minecraft mc = Minecraft.getInstance();
        if (t.gap() == null || t.getLevel() != mc.level || mc.player == null || !GogglesItem.isWearingGoggles(mc.player) || t.gap().distSqr(mc.player.blockPosition()) > 24 * 24) return;
        Outliner.getInstance().showAABB(t, new AABB(t.gap()).deflate(0.02)).colored(0xE8B23A).lineWidth(1 / 16F);
    }

    private TowerRenderer() {}
}
