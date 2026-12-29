package dev.trey.tfmgpetro.valve;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.arm.ArmBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Wide open unless a signal says otherwise: redstone closes it bit by bit, 15 all the way, and a control system can open it by percent
 * or limit it to an amount. Nothing is set by hand. Open it is a piece of pipe: a pump before it or behind it moves the fluid, without one nothing does.
 */
public class ControlValveBlockEntity extends BlockEntity implements IHaveGoggleInformation, Push.Counter {
    public static final int MOST = 3072;

    final FluidTank tank = new FluidTank(16_000) { @Override protected void onContentsChanged() { setChanged(); } };
    private int wanted = MOST, open = 100, brings, redstone, allowed, moved, flow;
    private boolean stopped;
    /** What a flow meter still lets through, mB; -1 if there is none that wants to stop it. */
    private long quota = -1;
    private long passed;
    private final Push.Side outlet = new Push.Side(), inlet = new Push.Side();
    private final Push.Draw draw = new Push.Draw();
    private List<IFluidHandler> before() { return beside(level, worldPosition, getBlockState().getValue(ControlValveBlock.FACING).getOpposite()) instanceof IFluidHandler h ? List.of(h) : List.of(); }

    @Override public long passed() { return passed; }
    public boolean cut() { return quota == 0; }
    public long quota() { return quota; }
    public void quota(long mb) {
        if (quota == mb) return;
        quota = mb;
        changed();
    }
    private int may() { return quota < 0 ? allowed : (int) Math.min(allowed, quota); }
    private void went(int n) {
        if (n <= 0) return;
        allowed -= n;
        moved += n;
        passed += n;
        if (quota <= 0) return;
        quota -= n;
        if (quota == 0) changed();
    }

    public ControlValveBlockEntity(BlockPos p, BlockState s) { super(Valves.VALVE_ENTITY.get(), p, s); }

    /** mB per tick at the signals it gets: a share of what the pump in front can do, so half a signal is half the flow. */
    private int asked() { return stopped || quota == 0 ? 0 : (int) Math.min(wanted, Math.ceil((double) (brings > 0 ? Math.min(brings, MOST) : MOST) * open * (15 - redstone) / 1500)); }
    /** How far it is open, in percent. */
    public int percent() { return stopped || quota == 0 ? 0 : open * (15 - redstone) / 15; }
    /** From the control room. */
    public int opening() { return open; }
    public void open(int percent) {
        int p = Math.clamp(percent, 0, 100);
        if (p == open) return;
        open = p;
        changed();
    }
    /** What the pump in front of it can do, 0 if that cannot be told. */
    private int brings(Direction in) {
        BlockPos q = worldPosition.relative(in);
        if (!level.isLoaded(q)) return 0;
        if (level.getBlockEntity(q) instanceof com.simibubi.create.content.fluids.pump.PumpBlockEntity p) return (int) (Math.abs(p.getSpeed()) / 2);
        if (level.getBlockEntity(q) instanceof ControlValveBlockEntity v) return v.asked();
        var pipe = FluidPropagator.getPipe(level, q);
        return pipe != null && pipe.getConnection(in.getOpposite()) instanceof com.simibubi.create.content.fluids.PipeConnection c ? (int) (c.getPressure().getSecond() / 2) : 0;
    }
    public boolean stopped() { return stopped; }
    /** mB per tick over the last second. */
    public int flow() { return flow; }
    int signal() { return flow == 0 ? 0 : Math.clamp(1 + 14L * flow / Math.max(1, brings > 0 ? Math.min(brings, wanted) : wanted), 1, 15); }

    /** The set amount is kept. */
    public void stop(boolean on) {
        if (stopped == on) return;
        stopped = on;
        changed();
    }

    void redstone(int s) {
        if (s == redstone) return;
        redstone = s;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Only goggles show the flow. */
    private void tell() {
        if (flow == told || !dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) return;
        told = flow;
        changed();
    }
    private int told = -1;
    /** What went through last, for the goggles. */
    private FluidStack last = FluidStack.EMPTY;

    void tick() {
        // What nobody took is not saved up for long, or a later rush would break the limit.
        allowed = Math.min(allowed + asked(), asked() * 5);
        Direction out = getBlockState().getValue(ControlValveBlock.FACING);
        IFluidHandler to = beside(level, worldPosition, out);
        if ((level.getGameTime() + worldPosition.hashCode()) % 10 == 0) {
            int pushed = brings(out.getOpposite()) - Math.max(0, inlet.last()), drawn = draw.by(level, worldPosition, out, outlet);
            brings = Math.max(Math.max(0, pushed), drawn);
            // Whoever stands on one side does for the other side too. Only one of the two is ours to press.
            outlet.want(level, worldPosition, out, false, drawn > 0 && pushed <= 0 ? 0 : asked());
            inlet.want(level, worldPosition, out.getOpposite(), true, pushed > 0 ? 0 : drawn > 0 ? Math.min(drawn, asked()) : draw.lately(level) ? Math.min(Push.Draw.SOME, asked()) : 0);
        }
        if (to != null && may() > 0) went(ArmBlockEntity.move(tank, to, may()));
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        int now = Math.round(moved / 20F);
        moved = 0;
        if (now == flow) {
            tell();
            return;
        }
        flow = now;
        tell();
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    /** A tank or machine there; Create pipes have pumps of their own. */
    @Nullable
    static IFluidHandler beside(Level level, BlockPos pos, Direction d) {
        BlockPos q = pos.relative(d);
        if (!level.isLoaded(q) || level.getBlockState(q).isAir() || FluidPropagator.getPipe(level, q) != null) return null;
        return level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
    }

    @Nullable
    IFluidHandler pipes(@Nullable Direction side) {
        Direction out = getBlockState().getValue(ControlValveBlock.FACING);
        if (side == null || side.getAxis() != out.getAxis()) return null;
        boolean in = side != out;
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int i) { return in || !tank.isEmpty() || may() <= 0 ? tank.getFluid() : draw.through(level, () -> before(), tank, null, 1000, FluidAction.SIMULATE); }
            @Override public int getTankCapacity(int i) { return tank.getCapacity(); }
            @Override public boolean isFluidValid(int i, FluidStack f) { return in; }
            @Override public int fill(FluidStack f, FluidAction a) { return in ? tank.fill(f, a) : 0; }
            @Override public FluidStack drain(FluidStack f, FluidAction a) { return in ? FluidStack.EMPTY : take(f, f.getAmount(), a); }

            @Override
            public FluidStack drain(int n, FluidAction a) { return in ? FluidStack.EMPTY : take(null, n, a); }
            private FluidStack take(@Nullable FluidStack like, int n, FluidAction a) {
                if (may() <= 0) return FluidStack.EMPTY;
                FluidStack got = draw.through(level, () -> before(), tank, like, Math.min(n, may()), a);
                if (a.execute() && !got.isEmpty()) { if (!FluidStack.isSameFluidSameComponents(last, got)) last = got.copyWithAmount(1); went(got.getAmount()); }
                return got;
            }
        };
    }

    /** The most it lets through, mB per tick; MOST for no limit. */
    public int value() { return wanted; }

    public void dial(int value) {
        int v = Math.clamp(value, 0, MOST);
        if (v == wanted) return;
        wanted = v;
        changed();
    }

    public Component status() {
        if (stopped) return Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED);
        if (cut()) return Component.translatable("tfmgpetro.valve.cut").withStyle(ChatFormatting.GOLD);
        if (asked() == 0) return Component.translatable("tfmgpetro.tap.shut").withStyle(ChatFormatting.RED);
        if (tank.isEmpty() && flow == 0) return Component.translatable("tfmgpetro.valve.empty").withStyle(ChatFormatting.YELLOW);
        return Component.translatable("tfmgpetro.valve.flows", flow, (tank.isEmpty() ? last : tank.getFluid()).getHoverName()).withStyle(flow > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.valve.open", percent()).withStyle(ChatFormatting.GRAY)));
        if (wanted < MOST) tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.valve.unit", wanted).withStyle(ChatFormatting.GRAY)));
        tooltip.add(Component.literal("    ").append(status()));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.put("Tank", tank.writeToNBT(r, new CompoundTag()));
        if (!last.isEmpty()) tag.put("Last", last.save(r));
        tag.putInt("Limit", wanted);
        tag.putInt("Open", open);
        tag.putInt("Redstone", redstone);
        tag.putInt("Flow", flow);
        tag.putBoolean("Stopped", stopped);
        tag.putLong("Quota", quota);
        tag.putLong("Passed", passed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        tank.readFromNBT(r, tag.getCompound("Tank"));
        last = FluidStack.parseOptional(r, tag.getCompound("Last"));
        if (tag.contains("Limit")) wanted = tag.getInt("Limit");
        if (tag.contains("Open")) open = tag.getInt("Open");
        redstone = tag.getInt("Redstone");
        flow = tag.getInt("Flow");
        stopped = tag.getBoolean("Stopped");
        quota = tag.contains("Quota") ? tag.getLong("Quota") : -1;
        passed = tag.getLong("Passed");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
