package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A pump only sends pressure down pipes that lead somewhere, and asks for a block entity at the far end. */
@Mixin(value = PumpBlockEntity.class, remap = false)
abstract class PumpBlockEntityMixin {
    @Inject(method = "hasReachedValidEndpoint", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$noBlockEntity(LevelAccessor world, BlockFace face, boolean pull, CallbackInfoReturnable<Boolean> cir) {
        if (LargeTanks.takesPipes(world, face.getConnectedPos(), face.getOppositeFace())) cir.setReturnValue(true);
    }
}
