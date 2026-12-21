package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.tank.BoilerData;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import dev.trey.tfmgpetro.SteamBoiler;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

/**
 * Turns steam into boiler levels. Water: half the steam's volume goes into Create's own water counter. Heat: the steam
 * rate is sampled the way Create samples water (best of ten 5-tick samples) and added to the burners' heat.
 */
@Mixin(value = BoilerData.class, remap = false)
abstract class BoilerDataMixin implements SteamBoiler {
    @Shadow int gatheredSupply;
    @Shadow public boolean needsHeatLevelUpdate;
    @Shadow public boolean passiveHeat;
    @Shadow public int activeHeat;
    @Shadow public abstract int getMaxHeatLevelForBoilerSize(int boilerSize);
    @Shadow public abstract boolean isActive();

    @Unique private static final int tfmgpetro$SAMPLE_TICKS = 5;
    @Unique private final int[] tfmgpetro$samples = new int[10];
    @Unique private int tfmgpetro$sampleIndex;
    @Unique private int tfmgpetro$sampleTicks;
    @Unique private int tfmgpetro$gathered;
    @Unique private int tfmgpetro$takenThisTick;
    @Unique private int tfmgpetro$maxPerTick;
    /** -1 until the first sample, so a boiler loaded from disk always recomputes the heat it was saved with. */
    @Unique private int tfmgpetro$steamLevels = -1;

    @Override
    public int tfmgpetro$fillSteam(int amount, boolean execute) {
        int taken = Math.max(0, Math.min(amount, tfmgpetro$maxPerTick - tfmgpetro$takenThisTick));
        if (execute && taken > 0) {
            // Condensate: 20 mB of steam is the 10 mB of water one level needs. Carry the odd mB.
            gatheredSupply += (tfmgpetro$gathered + taken) / 2 - tfmgpetro$gathered / 2;
            tfmgpetro$gathered += taken;
            tfmgpetro$takenThisTick += taken;
        }
        return taken;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void tfmgpetro$sampleSteam(FluidTankBlockEntity controller, CallbackInfo ci) {
        Level level = controller.getLevel();
        if (level == null || level.isClientSide || !isActive()) return;
        tfmgpetro$takenThisTick = 0;
        tfmgpetro$maxPerTick = MB_PER_LEVEL * getMaxHeatLevelForBoilerSize(controller.getTotalTankSize());
        if (++tfmgpetro$sampleTicks < tfmgpetro$SAMPLE_TICKS) return;
        tfmgpetro$sampleTicks = 0;
        tfmgpetro$samples[tfmgpetro$sampleIndex] = tfmgpetro$gathered;
        tfmgpetro$sampleIndex = (tfmgpetro$sampleIndex + 1) % tfmgpetro$samples.length;
        tfmgpetro$gathered = 0;
        int best = 0;
        for (int s : tfmgpetro$samples) best = Math.max(best, s);
        int levels = best / (tfmgpetro$SAMPLE_TICKS * MB_PER_LEVEL);
        if (levels != tfmgpetro$steamLevels) {
            tfmgpetro$steamLevels = levels;
            needsHeatLevelUpdate = true; // Create recomputes the heat later in this same tick
        }
    }

    @Inject(method = "updateTemperature", at = @At("RETURN"), cancellable = true)
    private void tfmgpetro$addSteamHeat(FluidTankBlockEntity controller, CallbackInfoReturnable<Boolean> cir) {
        if (tfmgpetro$steamLevels <= 0) return;
        activeHeat += tfmgpetro$steamLevels;
        passiveHeat = false;
        cir.setReturnValue(true);
    }

    @Inject(method = "clear", at = @At("TAIL"))
    private void tfmgpetro$clearSteam(CallbackInfo ci) {
        Arrays.fill(tfmgpetro$samples, 0);
        tfmgpetro$gathered = 0;
        tfmgpetro$steamLevels = -1;
    }
}
