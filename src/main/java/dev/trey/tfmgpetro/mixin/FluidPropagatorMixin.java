package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create's pipes only connect to blocks that have a block entity. Large tank blocks have none, on purpose. */
@Mixin(value = FluidPropagator.class, remap = false)
abstract class FluidPropagatorMixin {
    @Inject(method = "hasFluidCapability", at = @At("HEAD"), cancellable = true)
    private static void tfmgpetro$largeTank(BlockGetter world, BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (LargeTanks.takesPipes(world.getBlockState(pos))) cir.setReturnValue(true);
    }
}
