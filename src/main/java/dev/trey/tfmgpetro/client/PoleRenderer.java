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
        Vec3 mine = side(b.getBlockState());
        for (BlockPos q : b.wires()) {
            BlockPos d = q.subtract(p);
            BlockState o = b.getLevel().getBlockState(q);
            Vec3 other = o.getBlock() instanceof PoleBlock ? side(o) : mine, flat = new Vec3(-d.getZ(), 0, d.getX()).normalize();
            double a = Math.signum(mine.dot(flat)), c = Math.signum(other.dot(flat)); // left stays left
            for (double[] e : ENDS) PylonRenderer.wire(out, pose, new Vec3(0.5, e[1], 0.5).add(mine.scale(e[0] * (a == 0 ? 1 : a))), new Vec3(d.getX() + 0.5, d.getY() + e[1], d.getZ() + 0.5).add(other.scale(e[0] * (c == 0 ? 1 : c))), r, steps, l);
        }
    }

    private static Vec3 side(BlockState s) { Direction f = s.getValue(PoleBlock.FACING).getClockWise(); return new Vec3(Math.abs(f.getStepX()), 0, Math.abs(f.getStepZ())); }
}
