package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.Nullable;

/** Its share of what the whole main holds. */
public class MainBlockEntity extends BlockEntity {
    FluidStack own = FluidStack.EMPTY;
    @Nullable Mains.Net net;
    int index;
    /** 0 for bare metal, otherwise the dye and one. */
    int color;

    public int color() { return color; }

    void color(int c) {
        color = c;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { CompoundTag t = new CompoundTag(); t.putByte("Color", (byte) color); return t; }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override
    public void onDataPacket(Connection c, ClientboundBlockEntityDataPacket p, HolderLookup.Provider r) {
        super.onDataPacket(c, p, r);
        // Another dye is the same block state, so the picture has to be asked for.
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8);
    }

    public MainBlockEntity(BlockPos p, BlockState s) { super(Units.MAIN_ENTITY.get(), p, s); }

    @Override public void setRemoved() { if (level != null && !level.isClientSide) Mains.dissolve(net); super.setRemoved(); }
    @Override public void onChunkUnloaded() { if (level != null && !level.isClientSide) Mains.dissolve(net); super.onChunkUnloaded(); }
    @Override public void onLoad() { super.onLoad(); if (!level.isClientSide) { Mains.loosen(level, worldPosition); level.scheduleTick(worldPosition, getBlockState().getBlock(), 20); } }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putByte("Color", (byte) color);
        t.put("Own", (net == null ? own : net.share(index)).saveOptional(r));
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        color = t.getByte("Color");
        own = FluidStack.parseOptional(r, t.getCompound("Own"));
    }
}
