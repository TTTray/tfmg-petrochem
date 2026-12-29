package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.plant.ValuePanel;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.List;

/** Fills a small tank of its own from the line, once a second. What nobody fetches stays in the line. */
public class TapBlockEntity extends BlockEntity implements ValuePanel.Dial, IHaveGoggleInformation {
    public static final int MOST = 3072;

    final FluidTank tank = new FluidTank(MOST * PipelineData.PERIOD) {
        @Override protected void onContentsChanged() { setChanged(); }
        @Override public int fill(FluidStack f, FluidAction a) { return 0; } // only from the line
    };
    private int wanted = 128, redstone, taken;
    private boolean lined, stopped;
    /** No pump before it on the line. */
    private boolean slack;
    /** A pipeline goes on from its open end: 0 none, 1 not finished yet, 2 one that works. */
    private int branch;

    public TapBlockEntity(BlockPos pos, BlockState state) { super(Pipelines.TAP_ENTITY.get(), pos, state); }

    void redstone(int s) {
        if (s == redstone) return;
        redstone = s;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Set amount, turned down by redstone: 0 all of it, 15 shut. */
    public int asked() { return stopped ? 0 : wanted * (15 - redstone) / 15; }
    public boolean stopped() { return stopped; }
    /** From the control room; the set amount is kept. */
    public void stop(boolean on) {
        if (on == stopped) return;
        stopped = on;
        changed();
    }
    /** mB per tick over the last second. */
    public int taken() { return taken; }

    void step(ServerLevel level) {
        Direction out = getBlockState().getValue(TapBlock.FACING);
        PipelineData data = PipelineData.of(level);
        TapBlock.starts(level, worldPosition, getBlockState()); // for one from an older world
        PipelineData.Line on = data.line(worldPosition);
        int before = taken, hadBranch = branch;
        boolean was = lined, wasSlack = slack;
        BlockPos next = worldPosition.relative(out);
        branch = on != null && on.whole ? 2 : level.isLoaded(next) && Pipelines.isPipe(level.getBlockState(next).getBlock()) ? 1 : 0;
        give(level, out);
        BlockPos pipe = worldPosition.relative(out, -1);
        lined = data.read(level, pipe) != null;
        slack = lined && !data.pressed(pipe);
        // Oil of another kind waits until the last has gone.
        int want = Math.min(asked() * PipelineData.PERIOD, tank.getSpace());
        FluidStack got = want <= 0 ? FluidStack.EMPTY : data.take(level, pipe, want, tank.getFluid());
        if (!got.isEmpty()) tank.setFluid(got.copyWithAmount(got.getAmount() + tank.getFluidAmount()));
        taken = got.getAmount() / PipelineData.PERIOD;
        give(level, out);
        setChanged();
        if (before != taken || was != lined || wasSlack != slack || hadBranch != branch) changed();
    }

    /** Into a tank, a machine or the terminal of a branch line. Create pipes fetch it themselves. */
    private void give(ServerLevel level, Direction out) {
        BlockPos to = worldPosition.relative(out);
        if (branch == 2 && PipelineData.of(level).line(worldPosition) instanceof PipelineData.Line l) {
            tank.drain(l.fill(tank.getFluid().copy(), true), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            return;
        }
        if (tank.isEmpty() || !level.isLoaded(to) || FluidPropagator.getPipe(level, to) != null) return;
        var into = level.getCapability(Capabilities.FluidHandler.BLOCK, to, out.getOpposite());
        if (into != null) tank.drain(into.fill(tank.getFluid().copy(), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    }

    @Override public int value() { return wanted; }
    @Override public int most() { return MOST; }
    @Override public int step() { return 16; }
    @Override public Component title() { return getBlockState().getBlock().getName(); }
    @Override public String unit() { return "tfmgpetro.tap.unit"; }

    @Override
    public void dial(int value) {
        wanted = Math.clamp(value, 0, MOST);
        changed();
    }

    @Override
    public Component status() {
        if (!lined) return Component.translatable("tfmgpetro.tap.none").withStyle(ChatFormatting.YELLOW);
        if (stopped) return Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED);
        if (asked() == 0) return Component.translatable("tfmgpetro.tap.shut").withStyle(ChatFormatting.RED);
        if (slack && taken == 0) return Component.translatable("tfmgpetro.tap.slack").withStyle(ChatFormatting.YELLOW);
        if (branch == 1) return Component.translatable("tfmgpetro.tap.branch").withStyle(ChatFormatting.YELLOW);
        if (tank.getSpace() < asked() * PipelineData.PERIOD) return Component.translatable(branch == 2 ? "tfmgpetro.tap.branch_full" : "tfmgpetro.tap.full").withStyle(ChatFormatting.YELLOW);
        return Component.translatable("tfmgpetro.tap.takes", taken, tank.isEmpty() ? "" : tank.getFluid().getHoverName()).withStyle(taken > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(title()));
        tooltip.add(Component.literal("    ").append(status()));
        // The second half of what does not fit into one line.
        String more = !lined || stopped || asked() == 0 ? null : slack && taken == 0 ? "slack2" : branch == 1 ? "branch2" : null;
        if (more != null) tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.tap." + more).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.put("Tank", tank.writeToNBT(lookup, new CompoundTag()));
        tag.putInt("Wanted", wanted);
        tag.putInt("Redstone", redstone);
        tag.putInt("Taken", taken);
        tag.putBoolean("Lined", lined);
        tag.putBoolean("Stopped", stopped);
        tag.putBoolean("Slack", slack);
        tag.putInt("Branch", branch);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        tank.readFromNBT(lookup, tag.getCompound("Tank"));
        wanted = tag.getInt("Wanted");
        redstone = tag.getInt("Redstone");
        taken = tag.getInt("Taken");
        lined = tag.getBoolean("Lined");
        stopped = tag.getBoolean("Stopped");
        slack = tag.getBoolean("Slack");
        branch = tag.getInt("Branch");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
