package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.PetroContent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create: Flight Control keeps its thruster fuels in a fixed table. Adds ours. Does nothing without that mod. */
@Pseudo
@Mixin(targets = "ace.flight.fuel.SmartVectorThrusterFuels", remap = false)
abstract class FlightControlFuelsMixin {
    @Inject(method = "isValidFuel(Ljava/lang/String;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tfmgpetro$isValidFuel(String fluid, CallbackInfoReturnable<Boolean> cir) {
        if (fluid != null && PetroContent.FLIGHT_CONTROL_FUELS.containsKey(fluid)) cir.setReturnValue(true);
    }

    @Inject(method = "getMbPerMinuteAtFullThrust(Ljava/lang/String;)F", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tfmgpetro$rate(String fluid, CallbackInfoReturnable<Float> cir) {
        Float rate = fluid == null ? null : PetroContent.FLIGHT_CONTROL_FUELS.get(fluid);
        if (rate != null) cir.setReturnValue(rate);
    }
}
