package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.SteamFeeds;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

/** Every Steam Export Pipe of Create: Massive Turbines says that it is there. */
@Pseudo
@Mixin(targets = "com.kompot.massiveturbines.steam.SteamExportPipeBlockEntity", remap = false)
abstract class SteamSourceMixin extends BlockEntity {
    private SteamSourceMixin(BlockEntityType<?> t, BlockPos p, BlockState s) { super(t, p, s); }
    @Override public void onLoad() { super.onLoad(); SteamFeeds.export(level, worldPosition, true); }
    @Override public void setRemoved() { super.setRemoved(); SteamFeeds.export(level, worldPosition, false); }
}
