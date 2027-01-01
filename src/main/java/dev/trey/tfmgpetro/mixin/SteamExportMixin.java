package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.LargeTankBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Steam Export Pipe of Create: Massive Turbines also holds on to a large tank. */
@Pseudo
@Mixin(targets = "com.kompot.massiveturbines.steam.SteamExportPipeBlock", remap = false)
abstract class SteamExportMixin {
    @Inject(method = "canSurvive", at = @At("RETURN"), cancellable = true, require = 0)
    private void tfmgpetro$largeTank(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && level.getBlockState(pos.relative(state.getValue(DirectionalBlock.FACING).getOpposite())).getBlock() instanceof LargeTankBlock) cir.setReturnValue(true);
    }
}
