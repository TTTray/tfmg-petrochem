package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The colour of a painted piece. Does not tick. */
public class BigPipeBlockEntity extends BlockEntity {
    /** The dye and one. */
    private int color = 1;

    public BigPipeBlockEntity(BlockPos p, BlockState s) { super(Units.PIPE_ENTITY.get(), p, s); }

    private int cuts;
    int cuts() { return cuts; }
    void cuts(int c) { cuts = c; setChanged(); }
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
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 8); // another dye is the same block state
    }
    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) { super.saveAdditional(t, r); t.putByte("Color", (byte) color); t.putByte("Cuts", (byte) cuts); }
    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) { super.loadAdditional(t, r); color = t.getByte("Color"); cuts = t.getByte("Cuts"); }
}
