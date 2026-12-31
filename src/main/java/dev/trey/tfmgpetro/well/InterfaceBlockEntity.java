package dev.trey.tfmgpetro.well;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.arm.Ports;
import dev.trey.tfmgpetro.unit.Job;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Runs a frack, once a second: looks for a wellhead, lets every pump head and mixer that hangs together with it work, and takes the dirty water back. On the ground or on a ship. */
public class InterfaceBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    private static final int MOST = 64;
    @Nullable private BlockPos well;
    @Nullable private Vec3 stood;
    /** Client: where the arm went last, so that it comes back from there. */
    @Nullable public Vec3 last;
    private int still, pumps, rate, flow;
    private boolean on = true;
    private String why = "no_well";
    /** Ponder only: the way to the well, seen from the middle of this block. */
    @Nullable public Vec3 shown;

    /** Screenshot test only. */
    static final Set<InterfaceBlockEntity> ALL = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public InterfaceBlockEntity(BlockPos p, BlockState s) {
        super(Wells.INTERFACE_ENTITY.get(), p, s);
        if (Boolean.getBoolean("tfmgpetro.shots")) ALL.add(this);
    }

    @Nullable public BlockPos well() { return well; }
    public boolean pumping() { return flow > 0; }

    void toggle(Player p) {
        on = !on;
        changed();
        p.displayClientMessage(status(), true);
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Client: how far it has come out, 0 to 1. */
    public float out, before;

    /** From the middle of this block to that of the well, the way this block sees it. */
    public Vec3 way(BlockPos w) { return Ports.local(level, worldPosition, w.getCenter()).subtract(worldPosition.getCenter()); }

    /** In front of it, within reach and not too far to the side: the arm leans a little. */
    private boolean fits(BlockPos w, double reach) {
        Vec3 v = way(w), f = Vec3.atLowerCornerOf(getBlockState().getValue(InterfaceBlock.FACING).getNormal());
        double along = v.dot(f);
        return along > 0.9 && along < reach && v.subtract(f.scale(along)).length() < Math.max(1.5, along * 0.6);
    }

    void tick() {
        if (level.isClientSide) {
            before = out;
            out = Math.clamp(out + (well != null || shown != null ? 0.05F : -0.08F), 0, 1);
            return;
        }
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) second();
    }

    void second() {
        String was = why;
        int before = flow;
        BlockPos had = well;
        flow = 0;
        run();
        if (!was.equals(why) || before != flow || !java.util.Objects.equals(had, well)) changed();
    }

    private void run() {
        ServerLevel l = (ServerLevel) level;
        Vec3 ship = Ports.where(l, worldPosition), me = ship == null ? worldPosition.getCenter() : ship;
        still = stood != null && me.distanceTo(stood) < 0.6 ? still + 1 : 0;
        stood = me;
        final int reach = Config.interfaceReach();
        if (well != null && (still == 0 || !fits(well, reach + 1) || !(l.isLoaded(well) && l.getBlockEntity(well) instanceof WellheadBlockEntity))) {
            well = null;
            l.playSound(null, BlockPos.containing(me), SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.6F, 0.7F);
        }
        if (well == null) {
            why = still < 2 ? "moves" : "no_well";
            if (still < 2) return;
            BlockPos found = Wellbook.of(l).nearest(me, reach * 1.5, w -> fits(w, reach));
            if (found == null || !l.isLoaded(found) || !(l.getBlockEntity(found) instanceof WellheadBlockEntity)) return;
            well = found;
            why = "hooked";
            l.playSound(null, found, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.8F, 0.7F);
            return;
        }
        WellheadBlockEntity w = (WellheadBlockEntity) l.getBlockEntity(well);
        boolean back = takeBack(w);
        List<FracBlockEntity> all = skid(l);
        pumps = (int) all.stream().filter(f -> !f.mixer).count();
        rate = (int) Math.round(all.stream().filter(f -> !f.mixer).mapToDouble(FracBlockEntity::rate).sum());
        if (!on || l.hasNeighborSignal(worldPosition)) { why = "held"; return; }
        if (!w.wants()) { why = back ? "takes_back" : w.field != null && w.field.tight() ? "fresh" : "not_shale"; return; }
        if (pumps == 0) { why = "no_pumps"; return; }
        if (rate == 0) { why = "no_rotation"; return; }
        int need = rate * 20, got = 0;
        for (FracBlockEntity f : all) f.help();
        for (int pass = 0; pass < 2; pass++) for (FracBlockEntity f : all) if (f.mixer == (pass == 1) && got < need) got += f.give(need - got);
        if (got == 0) { why = "no_fluid"; return; }
        w.inject(got);
        flow = got / 20;
        why = flow >= Config.fracRate() ? "pumps" : "slow";
    }

    /** Everything that hangs together with this block. */
    private List<FracBlockEntity> skid(ServerLevel l) {
        List<FracBlockEntity> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(worldPosition));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(worldPosition));
        while (!next.isEmpty() && found.size() < MOST) {
            BlockPos p = next.poll();
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (seen.add(q) && l.isLoaded(q) && l.getBlockEntity(q) instanceof FracBlockEntity f) { found.add(f); next.add(q); }
            }
        }
        return found;
    }

    /** The dirty water goes into tanks that touch it and have room for it. */
    private boolean takeBack(WellheadBlockEntity w) {
        int left = Math.min(10_000, w.dirty.getFluidAmount()), all = left;
        for (Direction d : Direction.values()) {
            BlockPos q = worldPosition.relative(d);
            if (left <= 0) break;
            if (!level.isLoaded(q) || level.getBlockEntity(q) instanceof FracBlockEntity) continue;
            IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
            if (h != null) left -= h.fill(Job.of("produced_water", left), FluidAction.EXECUTE);
        }
        w.dirty.drain(all - left, FluidAction.EXECUTE);
        return left < all;
    }

    // ---- what it says

    public Component status() {
        ChatFormatting c = switch (why) { case "pumps", "takes_back", "hooked" -> ChatFormatting.GREEN; case "fresh" -> ChatFormatting.AQUA; case "slow", "held" -> ChatFormatting.RED; default -> ChatFormatting.YELLOW; };
        if (!on) return Component.translatable("tfmgpetro.interface.held").withStyle(ChatFormatting.RED);
        return Component.translatable("tfmgpetro.interface." + why, why.equals("no_well") ? Config.interfaceReach() : flow, Config.fracRate()).withStyle(c);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(t, status());
        t.add(Component.literal("     ").append(status()));
        t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.interface.skid", pumps, rate, Config.fracRate()).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    String why() { return why; }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        t.putBoolean("On", on);
        t.putString("Why", why);
        t.putInt("Flow", flow);
        t.putInt("Pumps", pumps);
        t.putInt("Rate", rate);
        if (well != null) t.putLong("Well", well.asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        on = !t.contains("On") || t.getBoolean("On");
        why = t.contains("Why") ? t.getString("Why") : "no_well";
        flow = t.getInt("Flow");
        pumps = t.getInt("Pumps");
        rate = t.getInt("Rate");
        well = t.contains("Well") ? BlockPos.of(t.getLong("Well")) : null;
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
