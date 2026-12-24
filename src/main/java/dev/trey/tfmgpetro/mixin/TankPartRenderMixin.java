package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.TankPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Only one block of a steel tank draws anything, but all of them were asked every frame. The game makes its list of what to ask when it builds
 * a chunk section, and Create has that done again when a tank changes shape.
 */
@Mixin(BlockEntityRenderDispatcher.class)
abstract class TankPartRenderMixin {
    @Inject(method = "getRenderer", at = @At("HEAD"), cancellable = true)
    private <E extends BlockEntity> void tfmgpetro$nothingToDraw(E at, CallbackInfoReturnable<BlockEntityRenderer<E>> ci) {
        if (at instanceof TankPart p && p.tfmgpetro$justStands()) ci.setReturnValue(null);
    }
}
