package dev.trey.tfmgpetro.motor;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.List;

/** Turns Forge Energy into rotation. It pays for the share of its power that is really used, and for a little when idling. */
public class MotorBlockEntity extends GeneratingKineticBlockEntity {
    /** What an idling motor takes of its full power. */
    private static final float IDLE = 0.05F;

    public final MotorKind kind;
    boolean lookAtRedstone = true;
    private int target = 64, redstone, energy, shown;
    private boolean on = true, running;
    private double owed, use;
    /** Share of its speed the control room leaves it while power is short; forgotten when nobody repeats it. */
    private float share = 1;
    private long shareUntil;

    public MotorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        kind = ((MotorBlock) state.getBlock()).kind;
        setLazyTickRate(20);
    }

    public int target() { return target; }
    public boolean on() { return on; }
    public boolean running() { return running; }
    public int energy() { return energy; }
    public int redstone() { return redstone; }
    /** FE per tick right now. */
    public double use() { return use; }
    /** What it is told to do: the set speed, turned down by redstone (0 all of it, 15 stop). */
    public float wanted() { return on ? target * (15 - redstone) / 15F * share : 0; }
    public float share() { return share; }

    public void slow(float s) {
        shareUntil = level.getGameTime() + 100;
        if (s == share) return;
        share = s;
        changed();
    }

    /** From the settings window, a wrench or the control room. */
    public void set(int speed, boolean on) {
        speed = Math.clamp(speed, -256, 256);
        if (speed == target && on == this.on) return;
        target = speed;
        this.on = on;
        changed();
    }

    /** Ponder scenes only: what the display says. */
    public void show(int rpm, boolean on) {
        target = rpm;
        this.on = on;
        running = on;
    }

    private void changed() {
        setChanged();
        if (level == null || level.isClientSide) return;
        running &= wanted() != 0;
        updateGeneratedRotation();
        sendData();
    }

    @Override public float getGeneratedSpeed() { return running && getBlockState().getBlock() instanceof MotorBlock ? convertToDirection(wanted(), getBlockState().getValue(MotorBlock.FACING)) : 0; }

    @Override
    public void initialize() {
        super.initialize();
        if (!hasSource() || getGeneratedSpeed() > getTheoreticalSpeed()) updateGeneratedRotation();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (lookAtRedstone) {
            lookAtRedstone = false;
            int s = level.getBestNeighborSignal(worldPosition);
            for (var spot : kind.spots) if (s < 15) s = Math.max(s, level.getBestNeighborSignal(spot.at(worldPosition, getBlockState().getValue(MotorBlock.FACING))));
            if (s != redstone) {
                redstone = s;
                changed();
            }
        }
        if (share != 1 && level.getGameTime() > shareUntil) {
            share = 1;
            changed();
        }
        float speed = wanted();
        // Starts on half a buffer, so a weak supply gives long runs and pauses instead of a flicker.
        if (!running && speed != 0 && energy >= kind.buffer() / 2) {
            running = true;
            changed();
        }
        use = running ? kind.use(speed) * Math.max(IDLE, load()) : 0;
        owed += use;
        int pay = (int) owed;
        if (pay == 0) return;
        owed -= pay;
        energy = Math.max(0, energy - pay);
        setChanged();
        if (energy == 0) {
            running = false;
            changed();
        }
    }

    /** Share of the network's capacity in use; several motors on one shaft split the work. */
    public float load() { return overStressed || capacity <= 0 ? 0 : Math.min(1, stress / capacity); }

    /** Goggles and display: every tenth of the buffer is close enough. */
    @Override
    public void lazyTick() {
        super.lazyTick();
        int now = energy * 10 / kind.buffer() + 100 * (int) use;
        if (level != null && !level.isClientSide && now != shown) {
            shown = now;
            sendData();
        }
    }

    /** Self-test only. */
    public void testEmpty() { energy = 0; }
    public int room() { return Math.max(0, kind.buffer() - energy); }

    public int receive(int most, boolean simulate) {
        int take = Math.clamp(most, 0, Math.max(0, kind.buffer() - energy));
        if (!simulate && take > 0) {
            energy += take;
            setChanged();
        }
        return take;
    }

    /** Looks the motor up every time, so mods may hold on to it for as long as they like. */
    record Input(Level level, BlockPos core) implements IEnergyStorage {
        private MotorBlockEntity motor() { return level.isLoaded(core) && level.getBlockEntity(core) instanceof MotorBlockEntity m ? m : null; }
        @Override public int receiveEnergy(int most, boolean simulate) { MotorBlockEntity m = motor(); return m == null ? 0 : m.receive(most, simulate); }
        @Override public int extractEnergy(int most, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { MotorBlockEntity m = motor(); return m == null ? 0 : m.energy; }
        @Override public int getMaxEnergyStored() { MotorBlockEntity m = motor(); return m == null ? 1 : m.kind.buffer(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        tag.putInt("Target", target);
        tag.putBoolean("On", on);
        tag.putBoolean("Running", running);
        tag.putInt("Redstone", redstone);
        tag.putInt("Energy", energy);
        tag.putFloat("Share", share);
        if (client) tag.putDouble("Use", use);
        super.write(tag, r, client);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        if (tag.contains("Target")) {
            target = tag.getInt("Target");
            on = tag.getBoolean("On");
        }
        running = tag.getBoolean("Running");
        redstone = tag.getInt("Redstone");
        energy = tag.getInt("Energy");
        share = tag.contains("Share") ? tag.getFloat("Share") : 1;
        if (client) use = tag.getDouble("Use");
        super.read(tag, r, client);
    }

    /** One line on how it is doing. */
    public Component status() {
        if (!on) return Component.translatable("tfmgpetro.motor.off").withStyle(ChatFormatting.RED);
        if (redstone == 15) return Component.translatable("tfmgpetro.motor.redstone").withStyle(ChatFormatting.RED);
        if (target == 0) return Component.translatable("tfmgpetro.motor.zero").withStyle(ChatFormatting.YELLOW);
        if (!running) return Component.translatable("tfmgpetro.motor.power", energy * 100 / Math.max(1, kind.buffer() / 2)).withStyle(ChatFormatting.YELLOW);
        if (overStressed) return Component.translatable("tfmgpetro.motor.over").withStyle(ChatFormatting.RED);
        if (share < 1) return Component.translatable("tfmgpetro.motor.slowed", Math.round(Math.abs(getSpeed())), Math.round(use), Math.round(share * 100)).withStyle(ChatFormatting.YELLOW);
        return Component.translatable("tfmgpetro.motor.runs", Math.round(Math.abs(getSpeed())), Math.round(use), Math.round(load() * 100)).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        super.addToGoggleTooltip(tooltip, sneaking);
        tooltip.add(Component.literal("    ").append(status()));
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.motor.stored", energy, kind.buffer()).withStyle(ChatFormatting.AQUA)));
        return true;
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(kind.length); }
}
