package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.LargeTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The steam pipes of Create: Massive Turbines reach out to a large tank. */
@Pseudo
@Mixin(targets = "com.kompot.massiveturbines.steam.SteamPipeBlock", remap = false)
abstract class SteamPipeMixin {
    @Inject(method = "canConnect", at = @At("RETURN"), cancellable = true, require = 0)
    private static void tfmgpetro$largeTank(BlockGetter level, BlockPos pos, Direction way, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && level.getBlockState(pos.relative(way)).getBlock() instanceof LargeTankBlock) cir.setReturnValue(true);
    }
}
