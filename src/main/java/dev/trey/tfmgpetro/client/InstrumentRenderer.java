package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.plant.InstrumentBlock;
import dev.trey.tfmgpetro.plant.InstrumentBlockEntity;
import dev.trey.tfmgpetro.plant.InstrumentKind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;

/** The number on a flow meter, the needle of a pressure gauge. */
final class InstrumentRenderer implements BlockEntityRenderer<InstrumentBlockEntity> {
    static final ModelResourceLocation NEEDLE = BigPumpRenderer.model("pressure_gauge_needle");
    private static final int AMBER = 0xFFFFB240, DIM = 0xFF78909A;

    @Override
    public void render(InstrumentBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-at.getBlockState().getValue(InstrumentBlock.FACING).toYRot())); // the models look south
        // The head sits lower on top of a pipe and further back at its side, see tools/plant_models.py.
        boolean wall = at.getBlockState().getValue(InstrumentBlock.WALL);
        pose.translate(0, (wall ? 0 : -2.5F) / 16, (wall ? -2 : 0) / 16F);
        if (at.kind() == InstrumentKind.PRESSURE) {
            pose.mulPose(Axis.ZP.rotationDegrees(135 - 270 * at.pressure()));
            pose.translate(-0.5, -0.5, -0.5);
            BigPumpRenderer.draw(NEEDLE, pose, buffers, light, overlay);
        } else {
            pose.translate(0, 0, 3.72F / 16);
            float s = 0.33F / 16;
            pose.scale(s, -s, s);
            line(at.piped() ? Integer.toString(at.flow()) : "--", -9, at.flow() > 0 ? 0xFF56D678 : AMBER, pose, buffers);
            line("mB/t", 1, DIM, pose, buffers);
        }
        pose.popPose();
    }

    /** Further off a number is a speck. */
    @Override public int getViewDistance() { return 32; }

    private static void line(String text, int y, int color, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        font.drawInBatch(text, -font.width(text) / 2F + 0.5F, y, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }
}
