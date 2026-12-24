package dev.trey.tfmgpetro.pipeline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

/** Only pipes with a window have one: it knows what to show behind the glass. Looks once a second, tells players only when that changes. */
public class PipelineWindow extends BlockEntity {
    /** One bucket of what is in the line, or empty. */
    public FluidStack fluid = FluidStack.EMPTY;

    public PipelineWindow(BlockPos pos, BlockState state) { super(Pipelines.WINDOW_ENTITY.get(), pos, state); }

    void look(ServerLevel level) {
        FluidStack now = PipelineData.of(level).fluidAt(worldPosition);
        if (FluidStack.isSameFluidSameComponents(now, fluid) || now.isEmpty() && fluid.isEmpty()) return;
        fluid = now.isEmpty() ? FluidStack.EMPTY : now.copyWithAmount(1000);
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.put("Fluid", fluid.saveOptional(lookup));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        fluid = FluidStack.parseOptional(lookup, tag.getCompound("Fluid"));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
