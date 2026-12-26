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
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** What stands on the trays, only for towers one can look into; and where a block of the wall is missing, for whoever wears goggles. */
final class TowerRenderer {
    private static final double FAR = 48;

    static void draw(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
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
