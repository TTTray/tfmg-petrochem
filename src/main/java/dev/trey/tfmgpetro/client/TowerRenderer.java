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
        int n = t.size(), corners = n * 8;
        double r = n / 2.0 - 0.2, m = n / 2.0, hole = (n - 1) / 2 - m - 0.01;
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
            for (int i = 0; i < corners; i += 2) for (int k : new int[]{-1, i + 2, i + 1, i}) {
                double a = Math.PI * 2 * k / corners, x = k < 0 ? 0 : Math.cos(a) * r, z = k < 0 ? 0 : Math.sin(a) * r;
                if (x < 1.25 - m && z >= hole && z <= hole + 1) { z *= (1.25 - m) / x; x = 1.25 - m; } // not over the hole with the rungs
                to.addVertex(p, (float) (m + x), h, (float) (m + z)).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, 225).setUv(s.getU((float) (0.5 + x / n)), s.getV((float) (0.5 + z / n))).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
            }
        }
    }

    static void gap(TowerBlockEntity t) {
        Minecraft mc = Minecraft.getInstance();
        if (t.gap() == null || t.getLevel() != mc.level || mc.player == null || !GogglesItem.isWearingGoggles(mc.player) || t.gap().distSqr(mc.player.blockPosition()) > 24 * 24) return;
        Outliner.getInstance().showAABB(t, new AABB(t.gap()).deflate(0.02)).colored(0xE8B23A).lineWidth(1 / 16F);
    }

    private TowerRenderer() {}
}
