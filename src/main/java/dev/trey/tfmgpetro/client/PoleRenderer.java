package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.trey.tfmgpetro.power.PoleBlock;
import dev.trey.tfmgpetro.power.PoleBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The wires between two poles; each draws its half. */
final class PoleRenderer implements BlockEntityRenderer<PoleBlockEntity> {
    /** Tips of the insulators: sideways and up from the foot. */
    private static final double[][] ENDS = {{-0.42, 5.97}, {0, 6.15}, {0.42, 5.97}};

    @Override public int getViewDistance() { return 160; }
    @Override public AABB getRenderBoundingBox(PoleBlockEntity b) {
        AABB box = new AABB(b.getBlockPos()).expandTowards(0, 7, 0);
        for (BlockPos q : b.wires()) box = box.minmax(new AABB(q.above(5)));
        return box;
    }

    @Override
    public void render(PoleBlockEntity b, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (b.wires().isEmpty() || b.getLevel() == null) return;
        var out = buffers.getBuffer(PylonRenderer.WIRE);
        BlockPos p = b.getBlockPos();
        int l = LevelRenderer.getLightColor(b.getLevel(), p.above(6));
        Vec3 eye = b.getLevel() != Minecraft.getInstance().level ? Vec3.atCenterOf(p) : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double far = eye.distanceToSqr(Vec3.atCenterOf(p));
        int steps = far < 24 * 24 ? 8 : far < 64 * 64 ? 4 : 2;
        float r = 0.02F * (float) Math.max(1, Math.sqrt(eye.distanceToSqr(Vec3.atCenterOf(p))) / 45);
        BlockState mine = b.getBlockState();
        boolean cross = false;
        for (BlockPos q : b.wires()) {
            BlockPos d = q.subtract(p);
            BlockState o = b.getLevel().getBlockState(q);
            Vec3 flat = new Vec3(-d.getZ(), 0, d.getX()).normalize();
            Vec3 x = arm(mine, flat), y = arm(o.getBlock() instanceof PoleBlock ? o : mine, flat); // left stays left
            cross |= x.dot(side(mine)) == 0;
            for (double[] e : ENDS) PylonRenderer.wire(out, pose, new Vec3(0.5, e[1], 0.5).add(x.scale(e[0])), new Vec3(d.getX() + 0.5, d.getY() + e[1], d.getZ() + 0.5).add(y.scale(e[0])), r, steps, l);
        }
        if (!cross) return;
        // A line that goes round a corner gets a second arm across the first.
        pose.pushPose();
        pose.translate(0.5, 5, 0.5);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90 - mine.getValue(PoleBlock.FACING).toYRot()));
        pose.translate(-0.5, 0, -0.5);
        BigPumpRenderer.draw(((PoleBlock) mine.getBlock()).high ? HIGH : LOW, pose, buffers, l, overlay);
        pose.popPose();
    }

    static final net.minecraft.client.resources.model.ModelResourceLocation HIGH = BigPumpRenderer.model("high_pole_cross"), LOW = BigPumpRenderer.model("service_pole_cross");

    /** The arm of the two that lies more across the wire, pointing to its left. */
    private static Vec3 arm(BlockState s, Vec3 flat) {
        Vec3 own = side(s), other = new Vec3(own.z, 0, own.x), v = Math.abs(other.dot(flat)) > Math.abs(own.dot(flat)) * 1.05 ? other : own;
        return v.dot(flat) < 0 ? v.scale(-1) : v;
    }
    private static Vec3 side(BlockState s) { Direction f = s.getValue(PoleBlock.FACING).getClockWise(); return new Vec3(Math.abs(f.getStepX()), 0, Math.abs(f.getStepZ())); }
}
