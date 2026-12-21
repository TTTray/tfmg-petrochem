package dev.trey.tfmgpetro;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Lets steam piped into a Create boiler run it. Each {@link #MB_PER_LEVEL} mB/t counts as one level of heat and one
 * level of water, still capped by the boiler's size. Whatever reads the boiler gets it: Create's steam engines, and
 * Create: Massive Turbines' steam pipes through a Steam Export Pipe. Implemented on BoilerData by a mixin.
 */
public interface SteamBoiler {
    int MB_PER_LEVEL = 20;
    TagKey<Fluid> STEAM = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", "steam"));

    static boolean isSteam(FluidStack stack) {
        return !stack.isEmpty() && stack.is(STEAM);
    }

    /** Takes up to {@code amount} mB, limited per tick to what the boiler's size can use. Returns the mB taken. */
    int tfmgpetro$fillSteam(int amount, boolean execute);
}
