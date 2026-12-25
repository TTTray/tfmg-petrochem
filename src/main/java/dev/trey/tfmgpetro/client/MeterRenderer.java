package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.trade.MeterBlock;
import dev.trey.tfmgpetro.trade.MeterBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;

/** The batch or the price, on both sides; while it delivers, what is still to come. */
final class MeterRenderer implements BlockEntityRenderer<MeterBlockEntity> {
    @Override public int getViewDistance() { return 24; }

    @Override
    public void render(MeterBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            pose.translate(0.5, 12.5 / 16, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-at.getBlockState().getValue(MeterBlock.FACING).toYRot() + 90 + 180 * side));
            pose.translate(0, 0, 3.98 / 16);
            boolean busy = at.open() > 0;
            line(busy ? amount(at.open()) : amount(at.lot()), 0, -3.9F, busy ? 0xFF56D678 : 0xFFE8EDF0, pose, buffers);
            if (busy) line("to go", 0, 0.4F, 0xFF7A8A92, pose, buffers);
            else if (!at.selling()) line(at.stopped() ? "closed" : "ready", 0, 0.4F, at.stopped() ? 0xFFD9604A : 0xFFF2C21A, pose, buffers);
            else {
                line("for " + at.price().getCount(), -1.4F, 0.4F, 0xFFF2C21A, pose, buffers);
                pose.translate(2.7 / 16, -1.3 / 16, 0.02);
                pose.scale(0.19F, 0.19F, 0.01F);
                Minecraft.getInstance().getItemRenderer().renderStatic(at.price(), ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, at.getLevel(), 0);
            }
            pose.popPose();
        }
    }

    static String amount(long mb) { return mb % 1000 == 0 || mb >= 100_000 ? mb / 1000 + " B" : mb >= 1000 ? mb / 100 / 10.0 + " B" : mb + " mB"; }

    /** Middle and top in pixels of the block. */
    private static void line(String s, float x, float y, int color, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        float k = Math.min(0.36F, 9.4F / Math.max(1, font.width(s)));
        pose.pushPose();
        pose.scale(1 / 16F, -1 / 16F, 1 / 16F);
        pose.translate(x, y, 0);
        pose.scale(k, k, k);
        font.drawInBatch(s, -font.width(s) / 2F, 0, color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
