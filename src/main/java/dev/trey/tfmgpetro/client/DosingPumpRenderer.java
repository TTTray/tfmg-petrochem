package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.trey.tfmgpetro.valve.DosingPumpBlock;
import dev.trey.tfmgpetro.valve.DosingPumpBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;

/** Only the two ends of the shaft turn. */
final class DosingPumpRenderer implements BlockEntityRenderer<DosingPumpBlockEntity> {
    @Override
    public void render(DosingPumpBlockEntity f, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction side = f.getBlockState().getValue(DosingPumpBlock.HORIZONTAL_FACING).getClockWise();
        RigRenderer.shaft(f, side, pose, buffers, light);
        RigRenderer.shaft(f, side.getOpposite(), pose, buffers, light);
    }
}
