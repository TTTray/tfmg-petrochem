package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer;
import dev.trey.tfmgpetro.wire.FeederBlock;
import dev.trey.tfmgpetro.wire.FeederBlockEntity;
import dev.trey.tfmgpetro.wire.WireContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Only touched when Power Grid is there. */
final class WireClient {
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(WireContent.FEEDER_ENTITY.get(), Feeder::new);
    }

    /** With a wire in the hand the screws of the motor or transformer one looks at light up, plus red and minus blue. */
    static void hints() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !holds() || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h) || h.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        var boxes = dev.trey.tfmgpetro.wire.Wiring.screws(mc.level, h.getBlockPos());
        for (int i = 0; i < boxes.size(); i++)
            net.createmod.catnip.outliner.Outliner.getInstance().showAABB("tfmgpetro_screw" + i, boxes.get(i).inflate(1 / 32.0)).colored(i % 2 == 0 ? 0xD8503C : 0x4F9BD8).lineWidth(1 / 24F);
    }

    private static boolean holds() {
        var me = Minecraft.getInstance().player;
        return me != null && me.isHolding(s -> s.getItem() instanceof org.patryk3211.powergrid.electricity.wire.IWire);
    }
    static { dev.trey.tfmgpetro.motor.MotorBlockEntity.holdsWire = WireClient::holds; }

    private static final class Feeder extends SmartBlockEntityRenderer<FeederBlockEntity> {
        Feeder(BlockEntityRendererProvider.Context c) { super(c); }

        @Override
        protected void renderSafe(FeederBlockEntity f, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            super.renderSafe(f, partial, pose, buffers, light, overlay);
            boolean on = f.on() && !f.open();
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-f.getBlockState().getValue(FeederBlock.FACING).toYRot())); // the models look south
            pose.translate(-1.6 / 16, 7.6 / 16, 8.23 / 16);
            pose.scale(1 / 16F, -1 / 16F, 1 / 16F);
            String w = Math.abs(f.watts()) >= 9999.5 ? String.format("%.1f kW", Math.abs(f.watts()) / 1000) : Math.round(Math.abs(f.watts())) + " W";
            line(f.tripped() ? "TRIPPED" : on ? w : "OPEN", -2.75F, 0.29F, f.tripped() ? Lcd.AMBER : on ? Lcd.GREEN : Lcd.RED, pose, buffers);
            line(Math.round(Math.abs(f.volts())) + " V", -0.15F, 0.2F, Lcd.TEXT, pose, buffers);
            line(String.format("%.1f A", f.amps()), 1.5F, 0.2F, Lcd.TEXT, pose, buffers);
            pose.popPose();
        }

        private static void line(String s, float y, float size, int color, PoseStack pose, MultiBufferSource buffers) {
            Font font = Minecraft.getInstance().font;
            float k = Math.min(size, 10.2F / Math.max(1, font.width(s)));
            pose.pushPose();
            pose.translate(0, y, 0);
            pose.scale(k, k, k);
            font.drawInBatch(s, -font.width(s) / 2F, 0, color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
            pose.popPose();
        }
    }

    private WireClient() {}
}
