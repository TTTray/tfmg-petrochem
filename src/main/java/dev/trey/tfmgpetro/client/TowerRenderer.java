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
    private static final double FAR = 48, GHOSTS = 48;

    static void draw(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        signs(t, pose, buffers);
        if (t.misfit()) lamps(t, pose, buffers);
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

    /** On the brass plate of every output what it gives; and for whoever holds one, green boxes where the next ones belong. */
    private static void signs(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        if (t.getLevel() == null) return;
        boolean here = t.getLevel() == mc.level;
        var eye = here ? dev.trey.tfmgpetro.arm.Ports.local(t.getLevel(), t.getBlockPos(), mc.gameRenderer.getMainCamera().getPosition()) : null;
        for (var s : t.signs) if (s.out() != Direction.UP && (eye == null || s.at().getCenter().distanceToSqr(eye) < 20 * 20)) plate(t, s.at().subtract(t.getBlockPos()), s.out(), t.text(s), 0xFF20160A, pose, buffers);
        // the one on the head has its name too, on the side one stands at
        if (eye != null) for (var s : t.signs) if (s.out() == Direction.UP && s.at().getCenter().distanceToSqr(eye) < 20 * 20) {
            int n = t.size(), mid = n / 2;
            Direction d = Direction.getNearest(eye.x - t.getBlockPos().getX() - n / 2.0, 0, eye.z - t.getBlockPos().getZ() - n / 2.0);
            plate(t, new BlockPos(d.getAxis() == Direction.Axis.X ? d.getStepX() > 0 ? n - 1 : 0 : mid, s.at().getY() - t.getBlockPos().getY(), d.getAxis() == Direction.Axis.Z ? d.getStepZ() > 0 ? n - 1 : 0 : mid), d, t.text(s), 0xFFFFE9B0, pose, buffers);
        }
        if (!here || mc.player == null || !mc.player.isHolding(x -> x.is(dev.trey.tfmgpetro.unit.Units.OUTLET.get().asItem()))) return;
        int n = t.size(), mid = n / 2;
        double x = eye.x - t.getBlockPos().getX() - n / 2.0, z = eye.z - t.getBlockPos().getZ() - n / 2.0;
        if (x * x + z * z > GHOSTS * GHOSTS) return; // how far out, not how high up: a tower is taller than that
        Direction d = Direction.getNearest(x, 0, z); // the side one stands at
        BlockPos cell = switch (d) { case EAST -> new BlockPos(n - 1, 0, mid); case NORTH -> new BlockPos(mid, 0, 0); case SOUTH -> new BlockPos(mid, 0, n - 1); default -> new BlockPos(0, 0, mid == (n - 1) / 2 ? mid + (n > 3 ? 1 : 0) : mid); };
        if (n == 3 && d == Direction.WEST) return; // only the ladder there
        for (var g : t.ghosts()) {
            boolean head = g.getKey() > t.rings();
            BlockPos r = head ? new BlockPos(mid, g.getKey(), mid) : cell.above(g.getKey());
            Outliner.getInstance().showAABB(net.createmod.catnip.data.Pair.of(t, g.getKey()), new AABB(t.getBlockPos().offset(r)).deflate(0.05)).colored(0x4FBF5B).lineWidth(1 / 16F);
            plate(t, head ? cell.above(g.getKey()) : r, d, g.getValue(), 0xFF9BE8A4, pose, buffers); // the head's name hangs at the side one stands at
        }
    }
    /** Red lamps on the four posts of the foundation: the outputs do not fit. */
    private static void lamps(TowerBlockEntity t, PoseStack pose, MultiBufferSource buffers) {
        if (t.getLevel() == null || (t.getLevel().getGameTime() / 10 & 1) != 0) return; // it blinks
        var draw = Minecraft.getInstance().getBlockRenderer();
        float n = t.size(), in = 2.6F / 16;
        for (float x : new float[]{in, n - in}) for (float z : new float[]{in, n - in}) {
            pose.pushPose();
            pose.translate(x - 3 / 16F, 23 / 16F, z - 3 / 16F);
            pose.scale(6 / 16F, 6 / 16F, 6 / 16F);
            draw.renderSingleBlock(net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK.defaultBlockState(), pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }
    /** @param r the block, from the corner of the tower */
    private static void plate(TowerBlockEntity t, BlockPos r, Direction d, net.minecraft.network.chat.Component what, int color, PoseStack pose, MultiBufferSource buffers) {
        var font = Minecraft.getInstance().font;
        var text = what.getVisualOrderText();
        int n = t.size(), w = font.width(text);
        boolean ns = d.getAxis() == Direction.Axis.Z;
        double m = n / 2.0, R = dev.trey.tfmgpetro.unit.Round.flat(n), i = Math.min(Math.abs((ns ? r.getX() : r.getZ()) + 0.5 - m) + 0.25, R);
        double off = m - Math.max(0.2, m - (i <= R * Math.tan(Math.PI / 8) ? R : R * Math.sqrt(2) - i) + 0.05) + 0.07; // tools/tower_models.py puts the plate there
        pose.pushPose();
        pose.translate(ns ? r.getX() + 0.5 : m + d.getStepX() * off, r.getY() + 0.966, ns ? m + d.getStepZ() * off : r.getZ() + 0.5);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-d.toYRot()));
        float k = Math.min(0.0115F, 0.78F / Math.max(1, w));
        pose.scale(k, -k, k);
        font.drawInBatch(text, -w / 2F, 0, color, false, pose.last().pose(), buffers, net.minecraft.client.gui.Font.DisplayMode.NORMAL, 0, 0xF000F0);
        pose.popPose();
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
