package dev.trey.tfmgpetro.power;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.List;

/** The foot of a pylon. What it knows is kept in the Grid; this is the plug, and what players see of the wires. */
public class PylonBlockEntity extends com.simibubi.create.foundation.blockEntity.SmartBlockEntity implements IHaveGoggleInformation, Fe.Store {
    /** For the client: where the wires go, and whether the arms there go along x. */
    private long[] to = {};
    private byte[] alongX = {};
    // For goggles.
    private boolean out;
    private double[] shown = {};
    private int told;

    public PylonBlockEntity(BlockPos p, BlockState s) { super(Power.PYLON_ENTITY.get(), p, s); }

    @Override public void addBehaviours(List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> all) {}

    private Grid grid() { return Grid.of((ServerLevel) level); }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!(level instanceof ServerLevel)) return;
        // Pasted in or older than the line: it has to know of it.
        grid().add(worldPosition, PylonBlock.alongX(getBlockState()));
        read();
    }

    private void read() {
        to = grid().wires(worldPosition);
        alongX = new byte[to.length];
        for (int i = 0; i < to.length; i++) alongX[i] = (byte) (grid().alongX(to[i]) ? 1 : 0);
        Grid.Node n = grid().node(worldPosition);
        out = n != null && n.out;
        double[] v = grid().read((ServerLevel) level, worldPosition);
        shown = v == null ? new double[0] : v;
    }

    void wires() {
        read();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public int wireCount() { return to.length; }
    public BlockPos wireTo(int i) { return BlockPos.of(to[i]); }
    public boolean wireAlongX(int i) { return alongX.length > i && alongX[i] != 0; }

    /** Ponder and screenshots only. */
    public void show(long[] to, boolean alongX) {
        this.to = to;
        this.alongX = new byte[to.length];
        java.util.Arrays.fill(this.alongX, (byte) (alongX ? 1 : 0));
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        Grid.Node n = grid().node(worldPosition);
        if (n == null) return;
        long now = level.getGameTime();
        if (n.out && n.on) for (Direction d : Direction.values()) {
            BlockPos q = worldPosition.relative(d);
            if (d == Direction.UP || !level.isLoaded(q) || level.getBlockState(q).isAir()) continue;
            var e = level.getCapability(Capabilities.EnergyStorage.BLOCK, q, d.getOpposite());
            if (e == null || !e.canReceive()) continue;
            int offer = take(Integer.MAX_VALUE, true), wants = e.receiveEnergy(dev.trey.tfmgpetro.Config.lineRate(), true);
            // A battery always wants more; that is no shortage.
            if (wants > offer && !e.canExtract()) grid().lacks(now, worldPosition);
            int gone = offer <= 0 || wants <= 0 ? 0 : e.receiveEnergy(Math.min(offer, wants), false);
            if (gone > 0) take(gone, false);
        }
        if ((now + worldPosition.hashCode()) % 20 != 0 || !dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) return;
        read();
        int sum = java.util.Arrays.hashCode(shown);
        if (sum == told) return;
        told = sum;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public int capacity() { return (int) Math.min(Integer.MAX_VALUE, dev.trey.tfmgpetro.Config.lineRate() * 20L); }
    @Override public int stored() { Grid.Node n = level instanceof ServerLevel ? grid().node(worldPosition) : null; return n == null ? 0 : (int) n.net.energy; }
    @Override public int put(int most, boolean simulate) { return level instanceof ServerLevel ? grid().put(level.getGameTime(), worldPosition, most, simulate) : 0; }
    @Override public int take(int most, boolean simulate) { return level instanceof ServerLevel ? grid().take(level.getGameTime(), worldPosition, most, simulate) : 0; }
    /** Somebody at this end wants more than there is. */
    public void lacks() { grid().lacks(level.getGameTime(), worldPosition); }
    public boolean on() { return grid().node(worldPosition) instanceof Grid.Node n && n.on; }
    public boolean out() { return level instanceof ServerLevel ? grid().node(worldPosition) instanceof Grid.Node n && n.out : out; }

    Component status() {
        if (level instanceof ServerLevel) read();
        return Component.translatable(out ? "tfmgpetro.pylon.out" : "tfmgpetro.pylon.in").withStyle(out ? ChatFormatting.GREEN : ChatFormatting.AQUA);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        t.add(Component.literal("    ").append(status()));
        if (shown.length < 6) return true;
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.pylon.line", String.format("%,d", (int) shown[1]), String.format("%,d", (int) shown[2]), (int) shown[3]).withStyle(ChatFormatting.GRAY)));
        if (shown.length > 6 && shown[6] > 0) t.add(Component.literal("    ").append(Component.translatable(shown[6] == 1 ? "tfmgpetro.pylon.high" : "tfmgpetro.pylon.high_only").withStyle(shown[6] == 1 ? ChatFormatting.AQUA : ChatFormatting.YELLOW)));
        if (shown[5] == 0) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED)));
        else if (shown[4] != 0) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.pylon.short").withStyle(ChatFormatting.YELLOW)));
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        if (!client) return;
        t.putLongArray("To", to);
        t.putByteArray("X", alongX);
        t.putBoolean("Out", out);
        for (int i = 0; i < shown.length; i++) t.putDouble("S" + i, shown[i]);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        if (!t.contains("To")) return;
        to = t.getLongArray("To");
        alongX = t.getByteArray("X");
        out = t.getBoolean("Out");
        shown = new double[7];
        for (int i = 0; i < 7; i++) shown[i] = t.getDouble("S" + i);
    }

}
