package dev.trey.tfmgpetro.mixin;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.blockEntity.ComparatorUtil;
import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets TFMG's steel tank do the same with less work ({@code [tfmg] fasterSteelTanks}).
 * <ul>
 * <li>Fluid in or out made it visit every one of its blocks, each time. Now only if a comparator or its light would show something else, and
 * otherwise twice a second, for blocks that watch a tank more closely than a comparator.</li>
 * <li>Twice a second it looked at all six sides of every block for a distillation controller. One can only be on the outside.</li>
 * <li>Every frame each block was asked what it has to draw, see TankPartRenderMixin.</li>
 * </ul>
 */
@Mixin(targets = "com.drmangotea.tfmg.content.decoration.tanks.steel.SteelTankBlockEntity", remap = false)
abstract class SteelTankMixin extends FluidTankBlockEntity implements dev.trey.tfmgpetro.tank.TankPart {
    @Shadow public boolean isDistillationTower;
    @Shadow public abstract boolean isTank(BlockState state);

    @Unique private static Block tfmgpetro$towerController;
    /** What comparators and the light showed last; -1 for not known. */
    @Unique private long tfmgpetro$shown = -1;
    @Unique private boolean tfmgpetro$owed;

    private SteelTankMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public boolean tfmgpetro$justStands() { return !isController() && !isVirtual() && Config.fasterSteelTanks(); }

    @Override
    protected void onFluidStackChanged(FluidStack now) {
        if (level == null || level.isClientSide || isVirtual() || !isController() || !Config.fasterSteelTanks()) {
            super.onFluidStackChanged(now);
            return;
        }
        var type = now.getFluid().getFluidType();
        int light = (int) (type.getLightLevel(now) / 1.2F);
        // The height only matters for a fluid that glows.
        long show = ComparatorUtil.fractionToRedstoneLevel(getFillState()) | (long) light << 4 | (light == 0 ? 0L : (long) (getFillState() * height + 1) << 9) | (type.isLighterThanAir() ? 1L << 20 : 0)
                | (long) height << 24 | (long) width << 40;
        if (show != tfmgpetro$shown) {
            tfmgpetro$shown = show;
            tfmgpetro$owed = false;
            super.onFluidStackChanged(now);
            return;
        }
        tfmgpetro$owed = true;
        setChanged();
        sendData();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void tfmgpetro$catchUp(CallbackInfo ci) {
        if (!tfmgpetro$owed || (level.getGameTime() + worldPosition.hashCode()) % 10 != 0) return;
        tfmgpetro$owed = false;
        if (isController() && !level.isClientSide) super.onFluidStackChanged(tankInventory.getFluid());
    }

    /** The same search in the same order, without the sides where the next block is this tank again. */
    @Inject(method = "evaluate", at = @At("HEAD"), cancellable = true)
    private void tfmgpetro$search(CallbackInfoReturnable<Boolean> ci) {
        if (level == null || !Config.fasterSteelTanks() || !(getControllerBE() instanceof FluidTankBlockEntity main)) return;
        if (tfmgpetro$towerController == null) tfmgpetro$towerController = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("tfmg", "steel_distillation_controller"));
        if (tfmgpetro$towerController == net.minecraft.world.level.block.Blocks.AIR) return; // another version of TFMG: leave it alone
        BlockPos from = controller == null ? worldPosition : controller;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), next = new BlockPos.MutableBlockPos();
        int w = main.getWidth(), h = main.getHeight();
        boolean had = isDistillationTower, found = false;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) for (int z = 0; z < w; z++) {
            if (y > 0 && y < h - 1 && x > 0 && x < w - 1 && z > 0 && z < w - 1) continue;
            at.setWithOffset(from, x, y, z);
            if (!isTank(level.getBlockState(at))) continue;
            for (Direction d : Direction.values()) {
                int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
                if (nx >= 0 && nx < w && ny >= 0 && ny < h && nz >= 0 && nz < w) continue;
                next.setWithOffset(at, d);
                if (!level.getBlockState(next).is(tfmgpetro$towerController)) continue;
                if (!found) found = true;
                else level.destroyBlock(next.immutable(), true);
            }
        }
        isDistillationTower = found;
        ci.setReturnValue(had != found);
    }
}
