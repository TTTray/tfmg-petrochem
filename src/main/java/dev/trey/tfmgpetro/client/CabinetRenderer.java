package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.duct.CabinetBlock;
import dev.trey.tfmgpetro.duct.CabinetBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

/** Volts, amps and watts on the screen of a cabinet. */
final class CabinetRenderer implements BlockEntityRenderer<CabinetBlockEntity> {
    @Override public int getViewDistance() { return 24; }

    @Override
    public void render(CabinetBlockEntity b, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Font f = Minecraft.getInstance().font;
        pose.pushPose();
        pose.translate(0.5, 1, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-b.getBlockState().getValue(CabinetBlock.FACING).toYRot()));
        pose.translate(0, 13.6 / 16, 8.75 / 16);
        float s = 0.0115F;
        pose.scale(s, -s, s);
        String[] l = b.lines();
        for (int i = 0; i < l.length; i++) f.drawInBatch(l[i], -f.width(l[i]) / 2F, i * 10, i == 1 && b.alarm() ? 0xFFFFB240 : 0xFF56D678, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
        pose.popPose();
    }
}
