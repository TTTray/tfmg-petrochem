package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.TankGaugeBlock;
import dev.trey.tfmgpetro.tank.TankGaugeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.util.Mth;

/** The glowing percentage, a ten step bar and the switching point. */
final class TankGaugeRenderer implements BlockEntityRenderer<TankGaugeBlockEntity> {
    @Override
    public void render(TankGaugeBlockEntity gauge, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        LargeTankBlockEntity tank = gauge.tank();
        if (gauge.getLevel() != null && gauge.getLevel() != Minecraft.getInstance().level) { // ponder scene
            var behind = gauge.getBlockPos().relative(gauge.getBlockState().getValue(TankGaugeBlock.FACING).getOpposite());
            if (gauge.getLevel().getBlockEntity(LargeTankModel.scan(gauge.getLevel(), behind).corner()) instanceof LargeTankBlockEntity t) tank = t;
        }
        double in = tank != null ? tank.fillFraction() : gauge.filled();
        int percent = Mth.floor(Math.max(0, in) * 100 + 0.5F);
        int color = in < 0 ? 0xFF777777 : percent >= 90 ? 0xFFFF5548 : percent >= 70 ? 0xFFFFC23C : 0xFF5CE27A;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-gauge.getBlockState().getValue(TankGaugeBlock.FACING).toYRot()));
        pose.translate(0, 0, -0.5 + 3 / 16.0 + 0.004);
        text(in < 0 ? "--" : percent + "%", 0.17F, 0.036F, color, pose, buffers);
        int full = Mth.clamp((percent + 5) / 10, 0, 10);
        text("|".repeat(full), -0.14F, 0.022F, color, pose, buffers);
        text((gauge.below() ? "< " : "\u2265 ") + gauge.threshold(), -0.3F, 0.02F, 0xFFB9C4C8, pose, buffers);
        pose.popPose();
    }

    private static void text(String s, float y, float scale, int color, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(0, y, 0);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(s, -font.width(s) / 2F + 0.5F, -4, color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    @Override public int getViewDistance() { return 96; }
}
