package dev.trey.freight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.freight.DockBlock;
import dev.trey.freight.DockBlockEntity;
import dev.trey.freight.DockBlockEntity.Phase;
import dev.trey.freight.Lane;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.outliner.Outliner;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The ship at a dock. It is worked out from when it set off, so nothing about it is sent while it moves. */
final class DockRenderer implements BlockEntityRenderer<DockBlockEntity> {
    @Override public int getViewDistance() { return 192; }
    @Override public boolean shouldRenderOffScreen(DockBlockEntity d) { return true; }

    @Override
    public AABB getRenderBoundingBox(DockBlockEntity d) {
        if (d.lane() == null || d.phase() == Phase.NONE) return new AABB(d.getBlockPos());
        Vec3 v = ship(d, 1).at();
        return new AABB(v, v).inflate(15, 16, 15).minmax(new AABB(d.getBlockPos()));
    }

    static double time(Level l, float partial) { return l instanceof net.createmod.ponder.api.level.PonderLevel ? AnimationTickHolder.getTicks(l) + partial : l.getGameTime() + partial; }
    private static Lane.Pose ship(DockBlockEntity d, float partial) { return d.ship(time(d.getLevel(), partial)); }

    @Override
    public void render(DockBlockEntity d, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (d.getLevel() == null || !(ship(d, partial) instanceof Lane.Pose p) || p.alpha() <= 0.01) return;
        Lane lane = d.lane();
        Vec3 v = p.at().subtract(Vec3.atLowerCornerOf(d.getBlockPos()));
        double t = time(d.getLevel(), partial);
        BlockPos sky = BlockPos.containing(p.at()).above(lane.air() ? 4 : 3);
        int lit = LevelRenderer.getLightColor(d.getLevel(), sky);
        SuperByteBuffer model = ShipModel.of(lane.air(), lane.big());
        // Afloat, deeper with cargo on board; in the air it sways.
        float rock = (float) Math.sin(t * 0.05), heave = (float) Math.sin(t * 0.037 + 1);
        boolean moored = d.phase() == Phase.MOORED;
        double deep = lane.air() ? 0 : d.fetches() == (d.phase() != Phase.COMING) ? -0.3 : 0;
        if (moored && !lane.air()) { double k = Math.min(1, (t - d.since()) / 200); deep = d.fetches() ? -0.3 * k : -0.3 * (1 - k); }
        pose.pushPose();
        pose.translate(v.x, v.y + deep + heave * (lane.air() ? 0.12 : 0.05), v.z);
        pose.mulPose(Axis.YP.rotationDegrees(-p.yaw()));
        pose.mulPose(Axis.ZP.rotationDegrees(rock * (lane.air() ? 0.7F : 1.1F)));
        if (lane.air() && !moored) pose.mulPose(Axis.XP.rotationDegrees((float) (4 * Math.signum(-p.s()) * Math.min(1, Math.abs(p.s()) / 10))));
        RenderType type = p.alpha() < 0.99 ? RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS) : RenderType.cutoutMipped();
        model.light(lit).color(255, 255, 255, (int) (p.alpha() * 255)).renderInto(pose, buffers.getBuffer(type));
        pose.popPose();
        if (moored) hose(d, lane, v, pose, buffers, light);
    }

    /** From the flange of the dock to the deck, or up to the gondola. */
    private static void hose(DockBlockEntity d, Lane lane, Vec3 ship, PoseStack pose, MultiBufferSource buffers, int light) {
        var f = d.getBlockState().getValue(DockBlock.FACING);
        Vec3 n = Vec3.atLowerCornerOf(f.getNormal()), a = new Vec3(0.5, 0.42, 0.5).add(n.scale(0.5)), b = ship.add(n.scale(-(lane.air() ? lane.big() ? 1.6 : 0.8 : lane.big() ? 2.4 : 1.4))).add(0, lane.air() ? 0.1 : lane.big() ? 2 : 1, 0);
        double sag = lane.air() ? 0.6 : Math.max(0.2, a.y - b.y) * 0.4;
        Vec3 up = new Vec3(0, lane.air() ? -sag : lane.big() ? 1.2 : 0.8, 0), m = a.add(b).scale(0.5).add(up), last = a;
        SuperByteBuffer cube = CachedBuffers.block(Blocks.BLACK_CONCRETE.defaultBlockState());
        for (int i = 1; i <= 10; i++) {
            double t = i / 10.0;
            Vec3 q = a.scale((1 - t) * (1 - t)).add(m.scale(2 * t * (1 - t))).add(b.scale(t * t)), way = q.subtract(last);
            pose.pushPose();
            pose.translate(last.x, last.y, last.z);
            pose.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
            pose.mulPose(Axis.XP.rotation((float) -Math.atan2(way.y, Math.hypot(way.x, way.z))));
            pose.scale(0.25F, 0.25F, (float) way.length() + 0.04F);
            pose.translate(-0.5, -0.5, 0);
            cube.light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
            pose.popPose();
            last = q;
        }
    }

    // ---- smoke, wake, and the way it takes for whoever asks

    static BlockPos shown;
    static long until;

    static void tick(DockBlockEntity d) {
        Level l = d.getLevel();
        if (l == null) return;
        Lane lane = d.lane();
        if (lane != null && d.getBlockPos().equals(shown) && l.getGameTime() < until) {
            int half = Lane.side(lane.air(), lane.big());
            Vec3 a = lane.pose(d.getBlockPos(), -lane.in(), 1).at(), b = lane.pose(d.getBlockPos(), lane.out() > 0 ? lane.out() : Lane.half(lane.air(), lane.big()), 1).at(), side = Vec3.atLowerCornerOf(lane.front().getNormal()).scale(half + 0.5);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 from = a, m = lane.pose(d.getBlockPos(), 0, 1).at();
                Outliner.getInstance().showLine("freight" + s + "a", from.add(side.scale(s)), m.add(side.scale(s))).colored(0x56D678).lineWidth(0.12F);
                Outliner.getInstance().showLine("freight" + s + "b", m.add(side.scale(s)), b.add(side.scale(s))).colored(0xF2C21A).lineWidth(0.12F);
            }
        }
        if (lane == null || d.phase() == Phase.NONE || l.getGameTime() % 3 != 0) return;
        Lane.Pose p = ship(d, 0);
        if (p == null || p.alpha() < 0.9 || Minecraft.getInstance().player == null || Minecraft.getInstance().player.distanceToSqr(p.at()) > 96 * 96) return;
        Vec3 ahead = Vec3.atLowerCornerOf(lane.along().getNormal());
        var r = l.random;
        if (!lane.air()) {
            Vec3 top = p.at().add(ahead.scale(lane.big() ? -9 : -3.5)).add(0, lane.big() ? 12.2 : 6.1, 0);
            l.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, top.x + r.nextDouble() - 0.5, top.y, top.z + r.nextDouble() - 0.5, 0, 0.05, 0);
            if (d.phase() != Phase.MOORED && Math.abs(p.s()) > 1) for (int s = -1; s <= 1; s += 2) {
                Vec3 w = p.at().add(ahead.scale(Lane.half(false, lane.big()) - 1.5)).add(Vec3.atLowerCornerOf(lane.front().getNormal()).scale(s * 2));
                l.addParticle(ParticleTypes.SPLASH, w.x, w.y + 0.2, w.z, 0, 0.1, 0);
                l.addParticle(ParticleTypes.CLOUD, w.x, w.y + 0.1, w.z, 0, 0.01, 0);
            }
        }
    }
}
