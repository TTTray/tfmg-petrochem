package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.motor.MotorBlock;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;

import java.util.EnumMap;
import java.util.Map;

/** The turning shaft end and what the little display says. */
final class MotorRenderer implements BlockEntityRenderer<MotorBlockEntity> {
    static final Map<MotorKind, ModelResourceLocation> SHAFTS = new EnumMap<>(MotorKind.class);
    static { for (MotorKind k : MotorKind.values()) SHAFTS.put(k, BigPumpRenderer.model(k.id.replace("_core", "") + "_shaft")); }
    static final ModelResourceLocation KIT = BigPumpRenderer.model("large_motor_kit");
    private static final int GREEN = 0xFF56D678, AMBER = 0xFFFFB240, RED = 0xFFEE4E3E, DIM = 0xFF78909A;

    @Override
    public void render(MotorBlockEntity motor, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = motor.getBlockState().getValue(MotorBlock.FACING);
        float angle = AnimationTickHolder.getRenderTime(motor.getLevel()) * motor.getSpeed() * 0.3F % 360;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-90 - facing.toYRot())); // the model's shaft points east
        pose.pushPose();
        pose.mulPose(Axis.XP.rotationDegrees(facing.getAxisDirection() == Direction.AxisDirection.POSITIVE ? angle : -angle));
        pose.translate(-0.5, -0.5, -0.5);
        BigPumpRenderer.draw(SHAFTS.get(motor.kind), pose, buffers, light, overlay);
        pose.popPose();
        if (motor.kit()) {
            pose.pushPose();
            pose.translate(-0.5, -0.5, -0.5);
            BigPumpRenderer.draw(KIT, pose, buffers, light, overlay);
            pose.popPose();
        }
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (motor.getLevel() != Minecraft.getInstance().level || camera.distanceToSqr(motor.getBlockPos().getCenter()) < 32 * 32) for (int side = 0; side < 2; side++) {
            MotorKind k = motor.kind;
            pose.pushPose();
            pose.translate(0.5 - k.lcdBack / 16, (k.lcdUp - 8) / 16 - k.up, (side == 0 ? k.lcdOut : -k.lcdOut) / 16);
            if (side == 1) pose.mulPose(Axis.YP.rotationDegrees(180));
            float s = k.lcdScale / 16;
            pose.scale(s, -s, s);
            boolean stopped = motor.wanted() == 0, bad = motor.fault() != MotorBlockEntity.Fault.NONE;
            int rpm = Math.round(Math.abs(motor.getSpeed()));
            line(bad ? motor.tripped() ? "TRIP" : "LOW" : motor.running() ? Integer.toString(rpm) : stopped ? "OFF" : "---", -9, bad ? RED : motor.running() ? motor.isOverStressed() ? RED : GREEN : stopped ? RED : AMBER, pose, buffers);
            line(bad && motor.fault() != MotorBlockEntity.Fault.JAM ? "VOLTS" : "RPM", 1, DIM, pose, buffers);
            pose.popPose();
            if (side == 1) continue;
            // the name plate looks the way the shaft does
            pose.pushPose();
            pose.translate(0.5 - k.plateBack / 16, (k.lcdUp - 8) / 16 - k.up, 0);
            pose.mulPose(Axis.YP.rotationDegrees(90));
            float t = k.plateScale / 16;
            pose.scale(t, -t, t);
            line(MotorBlockEntity.show(motor.rated()), -4, AMBER, pose, buffers);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void line(String text, int y, int color, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        font.drawInBatch(text, -font.width(text) / 2F + 0.5F, y, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }
}
