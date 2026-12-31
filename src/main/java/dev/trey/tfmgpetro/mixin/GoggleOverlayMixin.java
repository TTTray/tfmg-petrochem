package dev.trey.tfmgpetro.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.GoggleText;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** At this point even optional wire and motor subclasses have had a chance to add their lines. */
@Mixin(targets = "com.simibubi.create.content.equipment.goggles.GoggleOverlayRenderer", remap = false)
abstract class GoggleOverlayMixin {
    @WrapOperation(method = "renderOverlay", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/api/equipment/goggles/IHaveGoggleInformation;addToGoggleTooltip(Ljava/util/List;Z)Z"))
    private static boolean tfmgpetro$display(IHaveGoggleInformation source, List<Component> lines, boolean sneak, Operation<Boolean> original) {
        boolean shown = original.call(source, lines, sneak);
        if (shown) GoggleText.display(source, lines, sneak);
        return shown;
    }
}
