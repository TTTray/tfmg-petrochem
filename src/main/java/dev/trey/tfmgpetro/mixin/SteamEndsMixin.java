package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.LargeTankBlock;
import dev.trey.tfmgpetro.tank.TankSteam;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayDeque;

/** Massive Turbines walks along its steam pipes here. A large tank beside one is an end of the line. */
@Pseudo
@Mixin(targets = "com.kompot.massiveturbines.steam.SteamNetworks", remap = false)
abstract class SteamEndsMixin {
    @Inject(method = "visit", at = @At("HEAD"), require = 0)
    private static void tfmgpetro$end(Level level, @Coerce Object network, ArrayDeque<BlockPos> todo, BlockPos from, Direction way, CallbackInfo ci) {
        BlockPos p = from.relative(way);
        if (network instanceof TankSteam.Net n && level.getBlockState(p).getBlock() instanceof LargeTankBlock) n.tfmgpetro$ends(p);
    }
}
