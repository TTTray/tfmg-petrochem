package dev.trey.tfmgpetro.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Create expects a pump to be in line with its pipes. Ours that pump upwards are told about every pipe and decide for themselves. */
@Mixin(value = FluidPropagator.class, remap = false)
abstract class BentPumpMixin {
    @ModifyExpressionValue(method = "propagateChangedPipe", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Direction;getAxis()Lnet/minecraft/core/Direction$Axis;", ordinal = 0, remap = false), remap = false)
    private static Direction.Axis tfmgpetro$bent(Direction.Axis axis, @Local Direction towards, @Local(ordinal = 2) BlockState pump) {
        return pump.getBlock() instanceof BigPumpBlock p && p.kind.bent ? towards.getAxis() : axis;
    }
}
