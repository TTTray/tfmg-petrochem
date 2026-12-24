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
        if (at.kind() == InstrumentKind.LABEL) {
            if (wall) pose.translate(0, 0, -6.9F / 16); // right on the pipe
            net.minecraft.core.Direction right = at.getBlockState().getValue(InstrumentBlock.FACING).getCounterClockWise();
            label(at, right, pose, buffers, light);
            if (!wall) {
                pose.mulPose(Axis.YP.rotationDegrees(180));
                label(at, right.getOpposite(), pose, buffers, light);
            }
        } else if (at.kind() == InstrumentKind.PRESSURE) {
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

    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> BURNS = tag("burns"), EXPLODES = tag("explosive");
    private static net.minecraft.tags.TagKey<net.minecraft.world.level.material.Fluid> tag(String s) {
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.FLUID, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(dev.trey.tfmgpetro.TfmgPetro.MODID, s));
    }

    /** Coloured the way real plants do it: yellow for what explodes, brown for oils, green for water, blue for gases, grey for the rest. */
    private static void label(InstrumentBlockEntity at, net.minecraft.core.Direction right, PoseStack pose, MultiBufferSource buffers, int light) {
        var f = at.fluid();
        boolean gas = !f.isEmpty() && f.getFluid().getFluidType().isLighterThanAir();
        int band = f.isEmpty() ? 0xFF6E767C : f.is(EXPLODES) ? 0xFFF2C21A : f.is(BURNS) ? 0xFF8A5524 : f.is(net.minecraft.tags.FluidTags.WATER) ? 0xFF2E8B4A : gas ? 0xFF3C7CC0 : 0xFF8C949A, ink = f.is(EXPLODES) ? 0xFF14161A : 0xFFFFFFFF;
        pose.pushPose();
        pose.translate(0, 0, 0.72F / 16);
        pose.scale(1 / 16F, -1 / 16F, 1 / 16F);
        var out = buffers.getBuffer(net.minecraft.client.renderer.RenderType.textBackground());
        var m = pose.last().pose();
        quad(out, m, light, band, -7, -2.7F, -7, 2.7F, 7, 2.7F, 7, -2.7F, 0);
        var way = at.way();
        int turn = way == null || f.isEmpty() ? -1 : way == right ? 0 : way == right.getOpposite() ? 2 : way == net.minecraft.core.Direction.UP ? 3 : way == net.minecraft.core.Direction.DOWN ? 1 : -1;
        float mid = turn == 2 ? -5.2F : 5.2F;
        if (turn >= 0) {
            float c = turn == 0 ? 1 : turn == 2 ? -1 : 0, s = turn == 1 ? 1 : turn == 3 ? -1 : 0; // a triangle and its stem
            float[][] p = {{1.5F, 0}, {-0.1F, -1.7F}, {-0.1F, 1.7F}, {1.5F, 0}, {-1.4F, -0.6F}, {-1.4F, 0.6F}, {0, 0.6F}, {0, -0.6F}};
            float[] x = new float[8], y = new float[8];
            for (int i = 0; i < 8; i++) { x[i] = mid + p[i][0] * c - p[i][1] * s; y[i] = p[i][0] * s + p[i][1] * c; }
            quad(out, m, light, ink, x[0], y[0], x[1], y[1], x[2], y[2], x[3], y[3], 0.03F);
            quad(out, m, light, ink, x[4], y[4], x[5], y[5], x[6], y[6], x[7], y[7], 0.03F);
        }
        Font font = Minecraft.getInstance().font;
        String text = f.isEmpty() ? "--" : f.getHoverName().getString().toUpperCase(java.util.Locale.ROOT);
        float room = turn < 0 ? 13 : 9.8F, s = Math.min(0.48F, room / Math.max(1, font.width(text)));
        pose.translate(turn < 0 ? 0 : turn == 2 ? 1.6F : -1.6F, 0, 0.05F);
        pose.scale(s, s, s);
        font.drawInBatch(text, -font.width(text) / 2F + 0.5F, -3.5F, ink, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    private static void quad(com.mojang.blaze3d.vertex.VertexConsumer out, org.joml.Matrix4f m, int light, int color, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, float z) {
        // Both ways round, so it does not matter which side the corners were counted from.
        out.addVertex(m, x0, y0, z).setColor(color).setLight(light);
        out.addVertex(m, x1, y1, z).setColor(color).setLight(light);
        out.addVertex(m, x2, y2, z).setColor(color).setLight(light);
        out.addVertex(m, x3, y3, z).setColor(color).setLight(light);
        out.addVertex(m, x3, y3, z).setColor(color).setLight(light);
        out.addVertex(m, x2, y2, z).setColor(color).setLight(light);
        out.addVertex(m, x1, y1, z).setColor(color).setLight(light);
        out.addVertex(m, x0, y0, z).setColor(color).setLight(light);
    }

    /** Further off a number is a speck. */
    @Override public int getViewDistance() { return 32; }

    private static void line(String text, int y, int color, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        font.drawInBatch(text, -font.width(text) / 2F + 0.5F, y, color, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }
}
