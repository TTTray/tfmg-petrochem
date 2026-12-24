package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.trey.tfmgpetro.arm.ArmBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The cog and column, the two booms and the pipe that hangs down, bent so that the end is where it has to be. */
final class ArmRenderer implements BlockEntityRenderer<ArmBlockEntity>, Moving.Machine<ArmBlockEntity> {
    static final ArmRenderer IT = new ArmRenderer();
    private static final int COG = 0, STEEL = 1, PLAIN = 2, PAINT = 3, BOOM = 4, REACH = 5, DROP = 6, WHITE = 0xFFFFFF;
    /** Create's own cogwheel for its Mechanical Arm; our column, bare or painted (what takes dye is a part of its own); the rest. */
    static final java.util.List<PartialModel> PARTS = java.util.List.of(PartialModel.of(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "block/mechanical_arm/cog")),
            Moving.part("loading_arm_steel"), Moving.part("loading_arm_plain"), Moving.part("loading_arm_paint"), Moving.part("loading_arm_boom"), Moving.part("loading_arm_reach"), Moving.part("loading_arm_drop"));

    static final java.util.List<PartialModel> FAR = java.util.List.of(PARTS.get(COG), Moving.part("loading_arm_steel_far"), Moving.part("loading_arm_plain_far"), Moving.part("loading_arm_paint_far"), Moving.part("loading_arm_boom_far"),
            Moving.part("loading_arm_reach_far"), Moving.part("loading_arm_drop_far"));

    @Override
    public void render(ArmBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) { Moving.draw(at, partial, pose, buffers, this, PARTS, FAR); }

    /** It is out in the open: take the light from over the foot, not from inside the column. */
    @Override public int light(ArmBlockEntity at) { return at.getLevel() == null ? 0xF000F0 : LevelRenderer.getLightColor(at.getLevel(), at.getBlockPos().above(3)); }

    @Override
    public void place(ArmBlockEntity at, float partial, PoseStack pose, Moving.Out to) {
        Vec3 shown = at.shown, before = at.before, w = shown == null || before == null ? at.rest() : before.lerp(shown, partial);
        double d = Math.hypot(w.x, w.z), h = w.y, l1 = ArmBlockEntity.L1, l2 = ArmBlockEntity.L2;
        double far = Math.clamp(Math.hypot(d, h), l2 - l1 + 0.05, l1 + l2 - 0.001);
        double up = Math.atan2(h, d), a1 = up + Math.acos(Math.clamp((l1 * l1 + far * far - l2 * l2) / (2 * l1 * far), -1, 1));
        double ex = l1 * Math.cos(a1), ey = l1 * Math.sin(a1), wx = far * Math.cos(up), wy = far * Math.sin(up), a2 = Math.atan2(wy - ey, wx - ex);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation(com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer.getAngleForBe(at, at.getBlockPos(), net.minecraft.core.Direction.Axis.Y)));
        pose.translate(-0.5, 0, -0.5);
        to.put(COG, WHITE, pose);
        pose.popPose();
        pose.mulPose(Axis.YP.rotation((float) -Math.atan2(w.z, w.x))); // the models point east
        pose.pushPose();
        pose.translate(-0.5, 0, -0.5);
        int color = at.getBlockState().getValue(dev.trey.tfmgpetro.steel.Dyeable.COLOR);
        if (color == 0) to.put(STEEL, WHITE, pose);
        else {
            to.put(PLAIN, WHITE, pose);
            to.put(PAINT, net.minecraft.world.item.DyeColor.byId(color - 1).getTextureDiffuseColor() & WHITE, pose);
        }
        pose.popPose();
        pose.translate(0, ArmBlockEntity.SHOULDER, 0);
        part(BOOM, 0, 0, a1, pose, to);
        part(REACH, ex, ey, a2, pose, to);
        // The nozzle: straight down on a wagon, the way the port looks on a ship.
        Vec3 out = at.aimed.lerp(at.aim, partial);
        float yaw = (float) Math.atan2(w.z, w.x);
        pose.translate(wx, wy, 0);
        pose.mulPose(Axis.YP.rotation(yaw));
        pose.mulPose(new org.joml.Quaternionf().rotationTo(0, 1, 0, (float) out.x, (float) out.y, (float) out.z));
        pose.mulPose(Axis.YP.rotation(-yaw));
        part(DROP, 0, 0, 0, pose, to);
        pose.popPose();
    }

    private static void part(int m, double x, double y, double turn, PoseStack pose, Moving.Out to) {
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.mulPose(Axis.ZP.rotation((float) turn));
        pose.translate(-0.5, -0.5, -0.5);
        to.put(m, WHITE, pose);
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(ArmBlockEntity at) { return new AABB(BlockPos.containing(at.shoulder())).inflate(6); }
}
