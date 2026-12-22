package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The turning part of the big pump. The casing is an ordinary block model. */
final class BigPumpRenderer implements BlockEntityRenderer<BigPumpBlockEntity> {
    static final ModelResourceLocation ROTOR = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "block/big_pump_rotor"));

    @Override
    public void render(BigPumpBlockEntity pump, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var facing = pump.getBlockState().getValue(BigPumpBlock.FACING);
        float angle = AnimationTickHolder.getRenderTime(pump.getLevel()) * pump.shaftSpeed() * 0.3F % 360;
        // The model's shaft runs along x; Create counts the turn about the positive axis of the world.
        boolean flipped = facing.getClockWise().getAxisDirection() == net.minecraft.core.Direction.AxisDirection.NEGATIVE;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(flipped ? angle : -angle));
        pose.translate(-0.5, -0.5, -0.5);
        var model = Minecraft.getInstance().getModelManager().getModel(ROTOR);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), null, model,
                1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }
}
