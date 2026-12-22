package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.trey.tfmgpetro.flare.FlareCapBlock;
import dev.trey.tfmgpetro.flare.FlareCapBlockEntity;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;

/** The flame in ponder scenes. In the world {@link FlareRenderer} draws it, loaded or not. */
final class FlareCapRenderer implements BlockEntityRenderer<FlareCapBlockEntity> {
    @Override
    public void render(FlareCapBlockEntity cap, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (cap.getLevel() == Minecraft.getInstance().level || cap.intensity() == 0) return;
        boolean wide = cap.getBlockState().getValue(FlareCapBlock.WIDE);
        float tall = dev.trey.tfmgpetro.flare.FlareLights.height(cap.intensity() / 15F, wide, 100) * 0.65F;
        pose.pushPose();
        pose.translate(0.5, 0.8, 0.5);
        // Scenes are looked at from the north-west and above.
        FlameModel.draw(pose.last(), buffers.getBuffer(FlameModel.Type.FIRE), tall, wide ? 1.45F : 1.1F,
                AnimationTickHolder.getRenderTime(cap.getLevel()) / 20, 3, 1, -60, 55, -60);
        pose.popPose();
    }

    @Override public boolean shouldRenderOffScreen(FlareCapBlockEntity cap) { return cap.getLevel() != Minecraft.getInstance().level; }
}
