package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.TankSteam;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The dial on the Steam Export Pipe, when it sits on a large tank. */
@Pseudo
@Mixin(targets = "com.kompot.massiveturbines.steam.SteamExportPipeBlockEntity", remap = false)
abstract class SteamDialMixin {
    @Inject(method = "boilerLevel", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tfmgpetro$largeTank(Level level, BlockPos pos, BlockState state, CallbackInfoReturnable<Float> cir) {
        LargeTankBlockEntity tank = TankSteam.at(level, pos.relative(state.getValue(DirectionalBlock.FACING).getOpposite()));
        if (tank != null) cir.setReturnValue(Math.min(18, TankSteam.levels(level, tank)));
    }
}
