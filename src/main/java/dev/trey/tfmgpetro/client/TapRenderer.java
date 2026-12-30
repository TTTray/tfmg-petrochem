package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.pipeline.TapBlock;
import dev.trey.tfmgpetro.pipeline.TapBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;

/** The hand wheel of a Pipeline Tap, turned as far as it is open, and what it takes on all four sides of its box. Places as in tools/plant_models.py. */
final class TapRenderer implements BlockEntityRenderer<TapBlockEntity> {
    static final ModelResourceLocation WHEEL = BigPumpRenderer.model("pipeline_tap_wheel");
    /** Turns from shut to wide open. */
    private static final int TURNS = 3;
    private static final double READABLE = 16 * 16;

    @Override
    public void render(TapBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-at.getBlockState().getValue(TapBlock.FACING).toYRot())); // the models look south
        pose.pushPose();
        pose.translate(0, 11 / 16F, 1.5F / 16);
        // Small amounts are what most taps are set to, so the first ones turn it the most.
        pose.mulPose(Axis.YP.rotationDegrees(-360F * TURNS * (float) Math.sqrt(at.asked() / (double) TapBlockEntity.MOST)));
        pose.translate(-0.5, -0.5, -0.5);
        BigPumpRenderer.draw(WHEEL, pose, buffers, light, overlay);
        pose.popPose();
        if (at.getBlockPos().getCenter().distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < READABLE || at.getLevel() != Minecraft.getInstance().level) {
            pose.translate(0, 10.3F / 16, -5.1F / 16);
            String n = Integer.toString(at.taken());
            int color = at.taken() > 0 ? Lcd.GREEN : at.asked() > 0 ? Lcd.AMBER : Lcd.DIM;
            for (int i = 0; i < 4; i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(90 * i));
                pose.translate(0, 0, 3.74F / 16);
                float s = 0.23F / 16;
                pose.scale(s, -s, s);
                line(n, -8, color, pose, buffers);
                line("mB/t", 1, Lcd.DIM, pose, buffers);
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static void line(String text, int y, int color, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        font.drawInBatch(text, -font.width(text) / 2F + 0.5F, y, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }
}
