package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** A small tank behind every outlet. A full outlet stops the line rather than let its fluid out somewhere else. */
public class SorterBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    static final int ROOM = 64_000;

    private final class Outlet extends FluidTank {
        Outlet() { super(ROOM); }
        @Override protected void onContentsChanged() { setChanged(); }
    }

    final FluidTank[] tanks = {new Outlet(), new Outlet(), new Outlet(), new Outlet()};
    private final FluidStack[] filters = {FluidStack.EMPTY, FluidStack.EMPTY, FluidStack.EMPTY};

    public SorterBlockEntity(BlockPos p, BlockState s) { super(Pipelines.SORTER_ENTITY.get(), p, s); }

    public FluidStack filter(int i) { return filters[i]; }

    void filter(int i, FluidStack f) {
        filters[i] = f.isEmpty() ? FluidStack.EMPTY : f.copyWithAmount(1);
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    int way(FluidStack f) {
        for (int i = 0; i < 3; i++) if (!filters[i].isEmpty() && FluidStack.isSameFluidSameComponents(filters[i], f)) return i;
        return 3;
    }

    /** Into the inlet, out of the outlets. */
    @Nullable
    IFluidHandler at(@Nullable Direction side) {
        if (side == null) return null;
        int o = SorterBlock.outlet(getBlockState(), side);
        if (o < 0 && side == Direction.DOWN) return null;
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int i) { return o < 0 ? FluidStack.EMPTY : tanks[o].getFluid(); }
            @Override public int getTankCapacity(int i) { return ROOM; }
            @Override public boolean isFluidValid(int i, FluidStack f) { return o < 0; }
            @Override public int fill(FluidStack f, FluidAction a) { return o >= 0 || f.isEmpty() ? 0 : tanks[way(f)].fill(f, a); }
            @Override public FluidStack drain(FluidStack f, FluidAction a) { return o < 0 ? FluidStack.EMPTY : tanks[o].drain(f, a); }
            @Override public FluidStack drain(int n, FluidAction a) { return o < 0 ? FluidStack.EMPTY : tanks[o].drain(n, a); }
        };
    }

    void tick() {
        if ((level.getGameTime() + worldPosition.hashCode()) % 5 != 0) return;
        for (int i = 0; i < 4; i++) {
            if (tanks[i].isEmpty()) continue;
            Direction d = SorterBlock.side(getBlockState(), i);
            BlockPos to = worldPosition.relative(d);
            if (!level.isLoaded(to) || FluidPropagator.getPipe(level, to) != null) continue; // Create pipes fetch it themselves
            IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, to, d.getOpposite());
            if (h != null) tanks[i].drain(h.fill(tanks[i].getFluid().copy(), IFluidHandler.FluidAction.EXECUTE), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    Component line(int i) {
        Component what = i == 3 ? Component.translatable("tfmgpetro.sorter.rest") : filters[i].isEmpty() ? Component.translatable("tfmgpetro.sorter.none") : filters[i].getHoverName();
        return Component.translatable("tfmgpetro.sorter.out" + i, what).withStyle(i == 3 ? ChatFormatting.YELLOW : filters[i].isEmpty() ? ChatFormatting.GRAY : ChatFormatting.AQUA);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        for (int i = 0; i < 4; i++) tooltip.add(Component.literal("    ").append(line(i)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        for (int i = 0; i < 4; i++) tag.put("Tank" + i, tanks[i].writeToNBT(r, new CompoundTag()));
        for (int i = 0; i < 3; i++) tag.put("Filter" + i, filters[i].saveOptional(r));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        for (int i = 0; i < 4; i++) tanks[i].readFromNBT(r, tag.getCompound("Tank" + i));
        for (int i = 0; i < 3; i++) filters[i] = FluidStack.parseOptional(r, tag.getCompound("Filter" + i));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
