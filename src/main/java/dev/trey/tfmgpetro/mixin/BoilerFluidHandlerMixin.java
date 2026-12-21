package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.tank.BoilerData;
import dev.trey.tfmgpetro.SteamBoiler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A boiler normally takes only water. This adds steam. */
@Mixin(value = BoilerData.BoilerFluidHandler.class, remap = false)
abstract class BoilerFluidHandlerMixin {
    @Shadow @Final BoilerData this$0;

    @Inject(method = "isFluidValid", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$steamIsValid(int tank, FluidStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (SteamBoiler.isSteam(stack)) cir.setReturnValue(true);
    }

    @Inject(method = "fill", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$fillSteam(FluidStack stack, FluidAction action, CallbackInfoReturnable<Integer> cir) {
        if (SteamBoiler.isSteam(stack)) {
            cir.setReturnValue(((SteamBoiler) this$0).tfmgpetro$fillSteam(stack.getAmount(), action.execute()));
        }
    }
}
