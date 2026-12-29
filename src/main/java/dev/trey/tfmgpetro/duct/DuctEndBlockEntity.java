package dev.trey.tfmgpetro.duct;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Near;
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

import java.util.List;

/** Only for goggles: what is on the line, what an end does not join and why, and what it could go on with. Looks once a second while somebody is near. */
public class DuctEndBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    private double volts, flow, rate;
    private boolean lacks;
    private String misses = "";
    private int told;

    public DuctEndBlockEntity(BlockPos p, BlockState s) { super(Ducts.END_ENTITY.get(), p, s); }

    void second() {
        if (!Near.anybody(level, worldPosition)) return;
        look();
        int sum = java.util.Objects.hash(Math.round(volts / 50), Math.round(flow / Math.max(1, rate / 1000)), lacks, misses);
        if (sum == told) return;
        told = sum;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private void look() {
        DuctNet n = DuctNet.at(level, worldPosition);
        volts = n == null ? 0 : n.volts();
        flow = n == null ? 0 : n.flow();
        rate = n == null ? 0 : n.rate();
        lacks = n != null && n.lacks();
        misses = getBlockState().getBlock() instanceof DuctBlock b && DuctBlock.arms(getBlockState()) <= 1 ? b.misses(level, worldPosition, getBlockState()) : "";
    }
    /** Self-test only: what it would say now. */
    public String testMisses() { look(); return misses; }

    private static void line(List<Component> t, ChatFormatting k, String key, Object... args) { t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.duct." + key, args).withStyle(k))); }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        if (!(getBlockState().getBlock() instanceof DuctBlock b)) return false;
        t.add(Component.literal("    ").append(b.getName()));
        t.add(Component.literal("    ").append(Component.literal(DuctNet.show(volts, "V") + "   " + DuctNet.show(DuctNet.watts(flow), "W")).withStyle(volts > 0 ? ChatFormatting.AQUA : ChatFormatting.DARK_GRAY)));
        if (rate > 0) line(t, ChatFormatting.GRAY, "of", String.format("%,d", Math.round(flow)), String.format("%,d", Math.round(rate)));
        if (lacks) line(t, ChatFormatting.YELLOW, "short");
        if (DuctBlock.arms(getBlockState()) > 1) return true;
        if (!misses.isEmpty()) for (int i = 1; i < 3; i++) line(t, ChatFormatting.YELLOW, "miss_" + misses + i);
        else for (int i = 1; i < 5; i++) line(t, ChatFormatting.GRAY, (b.high ? "high" : "low") + i);
        return true;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = super.getUpdateTag(r);
        t.putDouble("Volts", volts);
        t.putDouble("Flow", flow);
        t.putDouble("Rate", rate);
        t.putBoolean("Lacks", lacks);
        t.putString("Misses", misses);
        return t;
    }
    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        volts = t.getDouble("Volts");
        flow = t.getDouble("Flow");
        rate = t.getDouble("Rate");
        lacks = t.getBoolean("Lacks");
        misses = t.getString("Misses");
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
