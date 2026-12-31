package dev.trey.tfmgpetro.power;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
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

import java.util.Arrays;
import java.util.List;

/** Hands power on. When there is too little the last outputs are shed first and tried again after a while. */
public class BreakerBlockEntity extends BlockEntity implements IHaveGoggleInformation, Fe.Store {
    /** Seconds of too little power before one is shed, and before it is tried again. */
    private static final int PATIENCE = 5, AGAIN = 30;
    private int energy;
    private boolean main = true;
    private final boolean[] closed = {true, true, true, true};
    private final int[] shed = new int[4], sum = new int[4], load = new int[4];
    private int shortFor;
    private boolean lacking;

    public BreakerBlockEntity(BlockPos p, BlockState s) { super(Power.BREAKER_ENTITY.get(), p, s); }

    /** Two ticks' worth: a panel, not a battery. */
    @Override public int capacity() { return Config.breakerRate() * 2; }
    @Override public int stored() { return energy; }
    @Override public int take(int most, boolean simulate) { return 0; }

    @Override
    public int put(int most, boolean simulate) {
        int n = !main ? 0 : Math.clamp(most, 0, Math.max(0, capacity() - energy));
        if (!simulate && n > 0) {
            energy += n;
            setChanged();
        }
        return n;
    }

    public boolean main() { return main; }
    public boolean closed(int i) { return closed[i]; }
    public boolean shed(int i) { return shed[i] > 0; }
    /** FE per tick. */
    public int load(int i) { return load[i]; }
    public int load() { return Arrays.stream(load).sum(); }

    public void setMain(boolean on) {
        if (main == on) return;
        main = on;
        show();
    }

    public void set(int i, boolean on) {
        if (closed[i] == on) return;
        closed[i] = on;
        shed[i] = 0;
        show();
    }

    private void show() {
        setChanged();
        if (level == null || level.isClientSide) return;
        BlockState s = getBlockState();
        for (int i = 0; i < 4; i++) s = s.setValue(BreakerBlock.ON[i], main && closed[i] && shed[i] == 0);
        if (s != getBlockState()) level.setBlock(worldPosition, s, Block.UPDATE_CLIENTS);
        if (dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    void tick() {
        if (main) for (int i = 0; i < 4; i++) {
            if (!closed[i] || shed[i] > 0) continue;
            var e = Fe.user(level, worldPosition, BreakerBlock.side(getBlockState(), i));
            if (e == null) continue;
            int wants = e.receiveEnergy(Config.breakerRate(), true), gets = Math.min(wants, energy);
            if (gets < wants) lacking = true;
            if (gets <= 0) continue;
            int n = e.receiveEnergy(gets, false);
            energy -= n;
            sum[i] += n;
        }
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) second();
    }

    void second() {
        for (int i = 0; i < 4; i++) {
            load[i] = sum[i] / 20;
            sum[i] = 0;
        }
        for (int i = 0; i < 4; i++) if (shed[i] > 0) shed[i]--;
        shortFor = lacking ? shortFor + 1 : 0;
        lacking = false;
        if (shortFor >= PATIENCE) {
            shortFor = 0;
            int last = -1, users = 0;
            for (int i = 0; i < 4; i++) if (closed[i] && shed[i] == 0 && Fe.user(level, worldPosition, BreakerBlock.side(getBlockState(), i)) != null) {
                last = i;
                users++;
            }
            if (users > 1) {
                shed[last] = AGAIN;
                level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.5F);
            }
        }
        show();
    }

    Component status(int i) {
        String k = !main ? "main_off" : !closed[i] ? "off" : shed[i] > 0 ? "shed" : "on";
        return Component.translatable("tfmgpetro.breaker." + k, i + 1, k.equals("shed") ? shed[i] : load[i]).withStyle(k.equals("on") ? ChatFormatting.GREEN : k.equals("shed") ? ChatFormatting.YELLOW : ChatFormatting.RED);
    }

    Component status() { return main ? Component.translatable("tfmgpetro.breaker.all", load()).withStyle(ChatFormatting.AQUA) : Component.translatable("tfmgpetro.breaker.main_off", 0, 0).withStyle(ChatFormatting.RED); }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(tooltip, status());
        tooltip.add(Component.literal("    ").append(status()));
        if (main) for (int i = 0; i < 4; i++) tooltip.add(Component.literal("    ").append(status(i)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putInt("Energy", energy);
        tag.putBoolean("Main", main);
        tag.putIntArray("Closed", new int[]{closed[0] ? 1 : 0, closed[1] ? 1 : 0, closed[2] ? 1 : 0, closed[3] ? 1 : 0});
        tag.putIntArray("Shed", shed);
        tag.putIntArray("Load", load);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        energy = Math.max(0, tag.getInt("Energy"));
        main = !tag.contains("Main") || tag.getBoolean("Main");
        int[] c = tag.getIntArray("Closed"), s = tag.getIntArray("Shed"), l = tag.getIntArray("Load");
        for (int i = 0; i < 4; i++) {
            closed[i] = c.length != 4 || c[i] != 0;
            shed[i] = s.length == 4 ? s[i] : 0;
            load[i] = l.length == 4 ? l[i] : 0;
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
