package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.FlowSource;
import com.simibubi.create.foundation.ICapabilityProvider;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The other half: once connected, a pipe looks its target up through the block entity too. */
@Mixin(value = FlowSource.FluidHandler.class, remap = false)
abstract class FlowSourceMixin extends FlowSource {
    @Shadow ICapabilityProvider<IFluidHandler> fluidHandlerCache;

    private FlowSourceMixin(BlockFace location) { super(location); }

    @Inject(method = "manageSource", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$largeTank(Level world, BlockEntity networkBE, CallbackInfo ci) {
        if (fluidHandlerCache != null || world.isClientSide) return;
        BlockFace face = ((FlowSourceAccessor) this).tfmgpetro$location();
        BlockPos pos = face.getConnectedPos();
        if (!LargeTanks.takesPipes(world.getBlockState(pos))) return;
        Direction side = face.getOppositeFace();
        fluidHandlerCache = ICapabilityProvider.of(() -> world.getCapability(Capabilities.FluidHandler.BLOCK, pos, side));
        ci.cancel();
    }
}
