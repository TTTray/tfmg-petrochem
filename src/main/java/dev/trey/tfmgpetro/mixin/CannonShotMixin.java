package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.leak.Shots;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Create Big Cannons tells nobody what its shells and rounds hit. Does nothing without that mod. */
@Pseudo
@Mixin(targets = "rbasamoyai.createbigcannons.munitions.AbstractCannonProjectile", remap = false)
abstract class CannonShotMixin {
    @Inject(method = "onImpact", at = @At("HEAD"), require = 0)
    private void tfmgpetro$hit(HitResult hit, @Coerce Object result, @Coerce Object context, CallbackInfoReturnable<Boolean> cir) { Shots.cannon((Projectile) (Object) this, hit); }
}
