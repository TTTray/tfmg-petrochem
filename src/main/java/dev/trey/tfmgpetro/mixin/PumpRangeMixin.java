package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.valve.CreativePump;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The big pump reaches further. Small pumps keep Create's range. */
@Mixin(value = FluidPropagator.class, remap = false)
abstract class PumpRangeMixin {
    @Inject(method = "getPumpRange", at = @At("HEAD"), cancellable = true)
    private static void tfmgpetro$bigPump(CallbackInfoReturnable<Integer> cir) {
        int reach = BigPumpBlockEntity.reach; // negative while passing on news, see below
        if (reach != 0) cir.setReturnValue(reach > 0 ? reach : -1 - reach);
    }

    /** News of a changed pipe must travel as far as the pumps reach, or a long line would never notice being finished. */
    @Inject(method = "propagateChangedPipe", at = @At("HEAD"))
    private static void tfmgpetro$tellFarPumps(LevelAccessor world, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (BigPumpBlockEntity.reach == 0 && (BigPumpBlockEntity.used || CreativePump.used)) BigPumpBlockEntity.reach = -1 - Math.max(BigPumpBlockEntity.used ? Config.bigPumpRange() : 0, CreativePump.used ? CreativePump.REACH : 0);
    }

    @Inject(method = "propagateChangedPipe", at = @At("RETURN"))
    private static void tfmgpetro$done(LevelAccessor world, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (BigPumpBlockEntity.reach < 0) BigPumpBlockEntity.reach = 0;
    }
}
