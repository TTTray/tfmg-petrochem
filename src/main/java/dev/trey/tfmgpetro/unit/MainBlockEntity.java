package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.Nullable;

/** Its share of what the whole main holds. Never ticks. */
public class MainBlockEntity extends BlockEntity {
    FluidStack own = FluidStack.EMPTY;
    @Nullable Mains.Net net;
    int index;

    public MainBlockEntity(BlockPos p, BlockState s) { super(Units.MAIN_ENTITY.get(), p, s); }

    @Override public void setRemoved() { if (level != null && !level.isClientSide) Mains.dissolve(net); super.setRemoved(); }
    @Override public void onChunkUnloaded() { if (level != null && !level.isClientSide) Mains.dissolve(net); super.onChunkUnloaded(); }
    @Override public void onLoad() { super.onLoad(); if (!level.isClientSide) Mains.loosen(level, worldPosition); }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.put("Own", (net == null ? own : net.share(index)).saveOptional(r));
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        own = FluidStack.parseOptional(r, t.getCompound("Own"));
    }
}
