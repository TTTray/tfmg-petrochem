package dev.trey.tfmgpetro.pump;

import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Create turns a pump's speed into pipe pressure, so more pressure is all it takes to move more. */
public class BigPumpBlockEntity extends PumpBlockEntity {
    /** Set while this pump looks for pipe ends; read by a mixin in place of Create's pump range. */
    public static int reach;
    /** True once any big pump was loaded. Until then Create's own pipe updates stay exactly as they are. */
    public static boolean used;
    public final PumpKind kind;
    private boolean stopped;

    public BigPumpBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        kind = ((BigPumpBlock) state.getBlock()).kind;
        if (kind.range() > 0) used = true;
    }

    /** Everything that asks a pump for getSpeed() wants pressure. The shaft itself uses getTheoreticalSpeed(). */
    @Override public float getSpeed() { return stopped ? 0 : super.getSpeed() * kind.flow(); }

    /** Held by the control room: the shaft turns, but nothing is moved. */
    public boolean stopped() { return stopped; }

    public void stop(boolean on) {
        if (on == stopped) return;
        stopped = on;
        updatePressureChange();
        setChanged();
        sendData();
    }

    @Override
    protected void write(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider r, boolean client) {
        if (stopped) tag.putBoolean("Stopped", true);
        super.write(tag, r, client);
    }

    @Override
    protected void read(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider r, boolean client) {
        stopped = tag.getBoolean("Stopped");
        super.read(tag, r, client);
    }

    /** For drawing the rotor. */
    public float shaftSpeed() { return super.getSpeed(); }

    @Override
    protected void distributePressureTo(Direction side) {
        reach = kind.range();
        try {
            super.distributePressureTo(side == getFront() ? side : kind.suction(getBlockState())); // Create means the opposite of the front
        } finally {
            reach = 0;
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            dev.trey.tfmgpetro.GoggleText.line(tooltip, getBlockState().getBlock().getName());
            Component now = stopped ? Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED)
                    : getSpeed() != 0 ? Component.translatable("tfmgpetro.big_pump.flow", (int) (Math.abs(getSpeed()) / 2)).withStyle(ChatFormatting.AQUA)
                    : kind.bent ? Component.translatable("tfmgpetro.goggles.pump", dev.trey.tfmgpetro.valve.ManifoldBlockEntity.name(getBlockState().getValue(BigPumpBlock.FACING).getClockWise()))
                    : Component.translatable(kind.shaftUp > 0 ? "tfmgpetro.goggles.pump_high" : "tfmgpetro.goggles.pump_across");
            return dev.trey.tfmgpetro.GoggleText.brief(tooltip, now);
        }
        super.addToGoggleTooltip(tooltip, sneaking);
        if (stopped) tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED)));
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.big_pump.flow", (int) (Math.abs(getSpeed()) / 2)).withStyle(ChatFormatting.AQUA)));
        if (ours()) dev.trey.tfmgpetro.valve.Reach.tell(tooltip, level, worldPosition, kind.discharge(getBlockState()), kind.suction(getBlockState()), kind.range() > 0 ? kind.range() : com.simibubi.create.content.fluids.FluidPropagator.getPumpRange());
        return true;
    }

    private boolean ours() { return getBlockState().getBlock() instanceof BigPumpBlock; }
    @Override protected boolean isFront(Direction side) { return ours() && side == kind.discharge(getBlockState()); }
    @Override protected Direction getFront() { return ours() ? kind.discharge(getBlockState()) : Direction.UP; }
    @Override public boolean isSideAccessible(Direction side) { return ours() && (side == kind.discharge(getBlockState()) || side == kind.suction(getBlockState())); }

    @Override
    public void updatePressureChange() {
        if (kind.bent && level != null) {
            BlockPos in = worldPosition.relative(kind.suction(getBlockState()));
            com.simibubi.create.content.fluids.FluidPropagator.propagateChangedPipe(level, in, level.getBlockState(in));
        }
        super.updatePressureChange();
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(Math.max(kind.side, kind.front), kind.height - 1, Math.max(kind.side, kind.front)); }
}
