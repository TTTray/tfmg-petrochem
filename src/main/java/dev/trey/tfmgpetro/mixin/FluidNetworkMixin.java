package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.FluidNetwork;
import com.simibubi.create.foundation.ICapabilityProvider;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A pump that draws keeps the handler of what it draws from. Once that says its handler is a new one, which a machine does when its chunk has
 * loaded after the chunk of the pump, the old one gives nothing for good, and Create only asks for another when the pipes change. So pumps
 * stood dead after a restart until somebody broke them and put them down again. Found by tools/playtest/whole.py.
 */
@Mixin(value = FluidNetwork.class, remap = false)
public abstract class FluidNetworkMixin {
    @Shadow ICapabilityProvider<IFluidHandler> source;

    @Inject(method = "tick", at = @At("HEAD"))
    private void tfmgpetro$askAgain(CallbackInfo c) { if (source != null && source.getCapability() == null) source = null; }
}
