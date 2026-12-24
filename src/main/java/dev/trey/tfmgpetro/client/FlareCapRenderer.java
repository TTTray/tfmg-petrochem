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
        float tall = dev.trey.tfmgpetro.flare.FlareLights.height(cap.intensity() / 15F, wide, 100) * 0.45F;
        pose.pushPose();
        pose.translate(0.5, FlareRenderer.origin(wide), 0.5);
        // Scenes are looked at from the north-west and above.
        var out = buffers.getBuffer(VoxelFire.Type.CUBES);
        float time = AnimationTickHolder.getRenderTime(cap.getLevel()), burn = cap.intensity() / 15F;
        VoxelFire.flame(pose.last(), out, wide, burn, 0, tall, time, 4, -60, 55, -60);
        VoxelFire.sparks(pose.last(), out, wide, tall, burn, time, 4, -60, 55, -60);
        VoxelFire.steam(pose.last(), out, wide, tall, burn, 1, time, 4, -60, 55, -60);
        pose.popPose();
    }

    @Override public boolean shouldRenderOffScreen(FlareCapBlockEntity cap) { return cap.getLevel() != Minecraft.getInstance().level; }
}
