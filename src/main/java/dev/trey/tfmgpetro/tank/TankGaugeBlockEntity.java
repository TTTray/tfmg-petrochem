package dev.trey.tfmgpetro.tank;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Looks at its tank twice a second. Clients read the tank they already know, so the number costs no extra packets. */
public class TankGaugeBlockEntity extends BlockEntity {
    /** Once on, stays on until the level is this far back, so a pump does not flicker. */
    private static final int SLACK = 3;
    private int threshold = 90;
    private boolean below;
    private int lastSignal = -1;

    public TankGaugeBlockEntity(BlockPos pos, BlockState state) { super(LargeTanks.GAUGE_ENTITY.get(), pos, state); }

    @Nullable
    public LargeTankBlockEntity tank() {
        return level == null ? null : TankIndex.of(level).get(worldPosition.relative(getBlockState().getValue(TankGaugeBlock.FACING).getOpposite()));
    }

    public int threshold() { return threshold; }
    public boolean below() { return below; }
    void raise() { threshold = threshold >= 100 ? 10 : threshold + 10; update(); }
    void flip() { below = !below; update(); }
    Component describe() { return Component.translatable(below ? "tfmgpetro.gauge.below" : "tfmgpetro.gauge.above", threshold); }

    private void update() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        check();
    }

    void serverTick() {
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 == 0) check();
    }

    void check() {
        LargeTankBlockEntity t = tank();
        BlockState s = getBlockState();
        boolean was = s.getValue(TankGaugeBlock.POWERED);
        double percent = t == null ? 0 : t.fillFraction() * 100.0;
        // 100% of a large tank can be a few mB short of exact.
        double at = Math.min(threshold, 99.99);
        boolean now = t != null && (below ? percent < (was ? at + SLACK : at) : percent >= (was ? at - SLACK : at));
        if (was != now) level.setBlock(worldPosition, s.setValue(TankGaugeBlock.POWERED, now), Block.UPDATE_ALL);
        int signal = t == null ? 0 : t.signal();
        if (signal != lastSignal) {
            lastSignal = signal;
            level.updateNeighbourForOutputSignal(worldPosition, s.getBlock());
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putInt("Threshold", threshold);
        tag.putBoolean("Below", below);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        threshold = tag.contains("Threshold") ? Math.clamp(tag.getInt("Threshold"), 1, 100) : 90;
        below = tag.getBoolean("Below");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveCustomOnly(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
