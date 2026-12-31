package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.fluid.SmartFluidTank;
import dev.trey.tfmgpetro.TowerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Lets a tower have any number of industrial pipes between outputs, and holds hard separations to a taller tower. */
@Mixin(targets = "com.drmangotea.tfmg.content.machinery.oil_processing.distillation_tower.controller.DistillationControllerBlockEntity", remap = false)
abstract class DistillationTowerMixin extends SmartBlockEntity {
    @Shadow @Final public SmartFluidTank tank;
    @Shadow public List<BlockPos> outputs;

    private DistillationTowerMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Inject(method = "refreshOutputs", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$anySpacing(CallbackInfo ci) {
        if (level == null) return;
        List<BlockPos> found = TowerRules.findOutputs(level, worldPosition);
        if (!found.equals(outputs)) {
            outputs = found;
            sendData();
            setChanged();
        }
        ci.cancel();
    }

    @Inject(method = "manageRecipe", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$tallEnough(CallbackInfo ci) {
        if (!TowerRules.check(worldPosition, outputs, tank.getFluid(), tfmgpetro$tankTop()).ok()) ci.cancel();
    }

    @Inject(method = "addToGoggleTooltip", at = @At("RETURN"))
    private void tfmgpetro$goggles(List<Component> tooltip, boolean sneaking, CallbackInfoReturnable<Boolean> cir) {
        if (level == null) return;
        var result = TowerRules.check(worldPosition, outputs, tank.getFluid(), tfmgpetro$tankTop());
        if (dev.trey.tfmgpetro.GoggleText.all(sneaking)) { result.describe(tooltip); return; }
        tooltip.clear();
        dev.trey.tfmgpetro.GoggleText.line(tooltip, getBlockState().getBlock().getName());
        if (result.special() && !result.ok() && result.outputs() > 0) result.describe(tooltip);
        else dev.trey.tfmgpetro.GoggleText.line(tooltip, tank.isEmpty() ? Component.translatable("tfmgpetro.unit.no_feed") : tank.getFluid().getHoverName());
        dev.trey.tfmgpetro.GoggleText.compact(tooltip);
    }

    /** Y of the highest tank block, or the controller's own if there is no tank. */
    private int tfmgpetro$tankTop() {
        BlockPos behind = worldPosition.relative(getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
        FluidTankBlockEntity base = level.getBlockEntity(behind) instanceof FluidTankBlockEntity t ? t.getControllerBE() : null;
        return base == null ? worldPosition.getY() : base.getBlockPos().getY() + base.getHeight() - 1;
    }
}
