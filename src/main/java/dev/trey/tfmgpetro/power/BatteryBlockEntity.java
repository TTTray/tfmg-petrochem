package dev.trey.tfmgpetro.power;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Keeps its own share; what goes in or out is spread over all cabinets that touch. Gives back exactly what it got. */
public class BatteryBlockEntity extends com.simibubi.create.foundation.blockEntity.SmartBlockEntity implements IHaveGoggleInformation, Fe.Store {
    static final int MOST_JOINED = 64;
    private int energy;
    /** Moved this tick, over the whole bank; kept by the cabinet that was asked. */
    private int movedIn, movedOut;
    private long movedAt;
    private int in, out, lastIn, lastOut;
    private List<BatteryBlockEntity> bank = List.of();
    private long bankUntil;
    // For goggles, on the client.
    private long bankStored;
    private int bankSize = 1, bankIn, bankOut;

    public BatteryBlockEntity(BlockPos p, BlockState s) { super(Power.BATTERY_ENTITY.get(), p, s); }

    @Override public void addBehaviours(List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> all) {}

    private static int room() { return Config.batteryCapacity(); }

    /** All that touch, looked up twice a second at most. */
    List<BatteryBlockEntity> bank() {
        long now = level.getGameTime();
        if (now < bankUntil && now >= bankUntil - 10 && bank.stream().noneMatch(BlockEntity::isRemoved)) return bank;
        List<BatteryBlockEntity> all = new ArrayList<>(List.of(this));
        Set<BlockPos> seen = new HashSet<>(Set.of(worldPosition));
        for (int i = 0; i < all.size() && all.size() < MOST_JOINED; i++) for (Direction d : Direction.values()) {
            BlockPos q = all.get(i).worldPosition.relative(d);
            if (all.size() < MOST_JOINED && seen.add(q) && level.isLoaded(q) && level.getBlockEntity(q) instanceof BatteryBlockEntity b) all.add(b);
        }
        for (BatteryBlockEntity b : all) {
            b.bank = all;
            b.bankUntil = now + 10;
        }
        return all;
    }

    long bankStored() { return bank().stream().mapToLong(b -> b.energy).sum(); }
    public int bankSize() { return bank().size(); }
    public double stored100() { return bankStored() * 100.0 / ((double) room() * bank().size()); }
    public double storedAll() { return bankStored(); }
    public int in() { return bank().stream().mapToInt(b -> b.lastIn).sum(); }
    public int out() { return bank().stream().mapToInt(b -> b.lastOut).sum(); }
    int signal() { double p = stored100(); return p <= 0 ? 0 : Math.clamp((int) Math.ceil(p * 15 / 100), 1, 15); }

    @Override public int capacity() { return (int) Math.min(Integer.MAX_VALUE, (long) room() * bank().size()); }
    @Override public int stored() { return (int) Math.min(Integer.MAX_VALUE, bankStored()); }

    /** What the bank may still move this tick. */
    private int limit(boolean in) {
        List<BatteryBlockEntity> all = bank();
        long now = level.getGameTime(), moved = 0;
        for (BatteryBlockEntity b : all) if (b.movedAt == now) moved += in ? b.movedIn : b.movedOut;
        return (int) Math.clamp((long) Config.batteryRate() * all.size() - moved, 0, Integer.MAX_VALUE);
    }

    private void count(int n, boolean in) {
        long now = level.getGameTime();
        if (movedAt != now) movedIn = movedOut = 0;
        movedAt = now;
        if (in) { movedIn += n; this.in += n; } else { movedOut += n; out += n; }
    }

    @Override
    public int put(int most, boolean simulate) {
        int left = Math.min(Math.max(0, most), limit(true)), n = 0;
        for (BatteryBlockEntity b : bank()) {
            int x = Math.clamp(room() - b.energy, 0, left - n);
            n += x;
            if (!simulate && x > 0) b.change(x);
            if (n == left) break;
        }
        if (!simulate && n > 0) count(n, true);
        return n;
    }

    @Override
    public int take(int most, boolean simulate) {
        int left = Math.min(Math.max(0, most), limit(false)), n = 0;
        for (BatteryBlockEntity b : bank()) {
            int x = Math.clamp(b.energy, 0, left - n);
            n += x;
            if (!simulate && x > 0) b.change(-x);
            if (n == left) break;
        }
        if (!simulate && n > 0) count(n, false);
        return n;
    }

    /** Screenshot test only. */
    public void testFill(double part) { for (BatteryBlockEntity b : bank()) b.change((int) (room() * part) - b.energy); }

    private void change(int by) {
        energy += by;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        for (Direction d : Direction.values()) {
            // A tray fetches what it needs and brings what is over.
            if (level.getBlockState(worldPosition.relative(d)).getBlock() instanceof dev.trey.tfmgpetro.duct.DuctBlock) { dev.trey.tfmgpetro.duct.DuctNet.at(level, worldPosition.relative(d)); continue; }
            var e = Fe.user(level, worldPosition, d);
            if (e == null) continue;
            int offer = take(Integer.MAX_VALUE, true);
            if (offer <= 0) break;
            int gone = e.receiveEnergy(offer, false);
            if (gone > 0) take(gone, false);
        }
        long t = level.getGameTime();
        if ((t + worldPosition.hashCode()) % 20 != 0) return;
        lastIn = in / 20;
        lastOut = out / 20;
        in = out = 0;
        BlockState s = getBlockState();
        int bars = stored100() <= 0 ? 0 : Math.clamp((int) Math.ceil(stored100() / 25), 1, 4);
        if (s.getValue(BatteryBlock.CHARGE) != bars) {
            level.setBlock(worldPosition, s.setValue(BatteryBlock.CHARGE, bars), Block.UPDATE_CLIENTS);
            level.updateNeighbourForOutputSignal(worldPosition, s.getBlock());
        }
        if (dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public Component status() {
        boolean here = level != null && !level.isClientSide;
        long now = here ? bankStored() : bankStored;
        int size = here ? bank().size() : bankSize;
        return Component.translatable("tfmgpetro.battery.status", String.format("%,d", now), String.format("%,d", (long) room() * size), size).withStyle(ChatFormatting.AQUA);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(tooltip, status());
        tooltip.add(Component.literal("    ").append(status()));
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.power.in", bankIn, bankOut).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        super.write(tag, r, client);
        tag.putInt("Energy", energy);
        if (!client) return;
        tag.putLong("Bank", bankStored());
        tag.putInt("Size", bank().size());
        tag.putInt("In", in());
        tag.putInt("Out", out());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        super.read(tag, r, client);
        energy = Math.max(0, tag.getInt("Energy"));
        if (!tag.contains("Bank")) return;
        bankStored = tag.getLong("Bank");
        bankSize = tag.getInt("Size");
        bankIn = tag.getInt("In");
        bankOut = tag.getInt("Out");
    }

}
