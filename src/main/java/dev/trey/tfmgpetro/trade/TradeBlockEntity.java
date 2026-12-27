package dev.trey.tfmgpetro.trade;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.UUID;

/** Something that belongs to somebody and takes in money. */
abstract class TradeBlockEntity extends BlockEntity implements TradePanel.Window {
    @Nullable UUID owner;
    String ownerName = "";
    /** Whether hoppers may empty the till. */
    boolean hoppers;
    final Till till = new Till(this::setChanged);

    TradeBlockEntity(BlockEntityType<?> t, BlockPos p, BlockState s) { super(t, p, s); }

    void placedBy(Player p) {
        owner = p.getUUID();
        ownerName = p.getGameProfile().getName();
        changed();
    }

    boolean owns(Player p) { return owner == null || p.getUUID().equals(owner) || p.hasPermissions(2); }

    void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** What the window shows this player. */
    @Override public abstract CompoundTag view(ServerPlayer p);
    @Override public abstract void act(ServerPlayer p, String verb, int n, int deal);

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (owner != null) t.putUUID("Owner", owner);
        t.putString("OwnerName", ownerName);
        t.putBoolean("Hoppers", hoppers);
        t.put("Till", till.save(r));
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        owner = t.hasUUID("Owner") ? t.getUUID("Owner") : null;
        ownerName = t.getString("OwnerName");
        hoppers = t.getBoolean("Hoppers");
        if (t.contains("Till")) till.load(t, r);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = saveWithoutMetadata(r);
        t.remove("Till"); // nobody's business
        return t;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
