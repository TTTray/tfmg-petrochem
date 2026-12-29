package dev.trey.tfmgpetro.valve;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.arm.ArmBlockEntity;
import dev.trey.tfmgpetro.plant.ValuePanel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** A small tank behind every outlet. What comes in is dealt out by share; what a full outlet cannot take goes to the others. */
public class ManifoldBlockEntity extends BlockEntity implements ValuePanel.Parts, IHaveGoggleInformation {
    static final int ROOM = 8_000;

    private final class Outlet extends FluidTank {
        Outlet() { super(ROOM); }
        @Override protected void onContentsChanged() { setChanged(); }
    }

    final FluidTank[] tanks = new FluidTank[6];
    private final int[] share = {50, 50, 50, 50, 50, 50};
    /** What each outlet is still owed from rounding, in mB. */
    private final double[] owed = new double[6];
    private final boolean[] used = new boolean[6];
    private int moved, flow;
    private long looked = Long.MIN_VALUE;

    public ManifoldBlockEntity(BlockPos p, BlockState s) {
        super(Valves.MANIFOLD_ENTITY.get(), p, s);
        for (int i = 0; i < 6; i++) tanks[i] = new Outlet();
    }

    public static Component name(Direction d) { return Component.translatable("tfmgpetro.side." + d.getName()); }
    public int share(int i) { return share[i]; }
    /** mB per tick that came in over the last second. */
    public int flow() { return flow; }

    public void share(int i, int v) {
        v = Math.clamp(v, 0, 100);
        if (share[i] == v) return;
        share[i] = v;
        owed[i] = 0;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Which outlets have something to go to. The others get nothing. */
    private void look() {
        if (level == null || looked != Long.MIN_VALUE && level.getGameTime() - looked < 10) return;
        looked = level.getGameTime();
        for (Direction d : Direction.values()) {
            BlockPos q = worldPosition.relative(d);
            used[d.get3DDataValue()] = level.isLoaded(q) && (FluidPropagator.getPipe(level, q) != null || ControlValveBlockEntity.beside(level, worldPosition, d) != null);
        }
    }

    int deal(FluidStack in, FluidAction a) {
        if (in.isEmpty()) return 0;
        look();
        int left = in.getAmount();
        int[] got = new int[6];
        double[] debt = owed.clone();
        while (left > 0) {
            int sum = 0;
            boolean[] on = new boolean[6];
            for (int i = 0; i < 6; i++) {
                on[i] = used[i] && share[i] > 0 && !ManifoldBlock.inlet(getBlockState(), Direction.from3DDataValue(i)) && tanks[i].getSpace() > got[i]
                        && (tanks[i].isEmpty() || FluidStack.isSameFluidSameComponents(tanks[i].getFluid(), in));
                if (on[i]) sum += share[i];
            }
            if (sum == 0) break;
            int all = left;
            for (int i = 0; i < 6; i++) if (on[i]) {
                debt[i] += (double) all * share[i] / sum;
                int n = Math.clamp((int) debt[i], 0, Math.min(left, tanks[i].getSpace() - got[i]));
                got[i] += n;
                left -= n;
                debt[i] = tanks[i].getSpace() == got[i] ? 0 : debt[i] - n; // full: the others get it
            }
            // The last few drops go to whoever is owed most.
            for (int drops = Math.min(left, 6); drops > 0; drops--) {
                int most = -1;
                for (int i = 0; i < 6; i++) if (on[i] && tanks[i].getSpace() > got[i] && (most < 0 || debt[i] > debt[most])) most = i;
                if (most < 0) break;
                got[most]++;
                left--;
                debt[most]--;
            }
        }
        int n = in.getAmount() - left;
        if (a.execute() && n > 0) {
            for (int i = 0; i < 6; i++) if (got[i] > 0) tanks[i].fill(in.copyWithAmount(got[i]), FluidAction.EXECUTE);
            for (int i = 0; i < 6; i++) owed[i] = Math.clamp(debt[i], -1000, 1000);
            moved += n;
        }
        return n;
    }

    @Nullable
    IFluidHandler pipes(@Nullable Direction side) {
        if (side == null) return null;
        int i = side.get3DDataValue();
        boolean in = ManifoldBlock.inlet(getBlockState(), side);
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int t) { return in ? FluidStack.EMPTY : !tanks[i].isEmpty() || share[i] == 0 ? tanks[i].getFluid() : draws[i].through(level, () -> before(), tanks[i], null, 1000, FluidAction.SIMULATE); }
            @Override public int getTankCapacity(int t) { return ROOM; }
            @Override public boolean isFluidValid(int t, FluidStack f) { return in; }
            @Override public int fill(FluidStack f, FluidAction a) { return in ? deal(f, a) : 0; }
            @Override public FluidStack drain(FluidStack f, FluidAction a) { return in ? FluidStack.EMPTY : take(f, f.getAmount(), a); }
            @Override public FluidStack drain(int n, FluidAction a) { return in ? FluidStack.EMPTY : take(null, n, a); }
            private FluidStack take(@Nullable FluidStack like, int n, FluidAction a) {
                if (share[i] == 0) return like == null ? tanks[i].drain(n, a) : tanks[i].drain(like.copyWithAmount(n), a);
                int had = tanks[i].getFluidAmount();
                FluidStack got = draws[i].through(level, () -> before(), tanks[i], like, n, a);
                if (a.execute()) moved += Math.max(0, got.getAmount() - had); // the rest was counted when it came in
                return got;
            }
        };
    }

    private final Push.Draw[] draws = java.util.stream.Stream.generate(Push.Draw::new).limit(6).toArray(Push.Draw[]::new);
    /** What stands right at the inlets. */
    private List<IFluidHandler> before() {
        List<IFluidHandler> l = new java.util.ArrayList<>();
        for (Direction d : Direction.values()) if (ManifoldBlock.inlet(getBlockState(), d) && ControlValveBlockEntity.beside(level, worldPosition, d) instanceof IFluidHandler h) l.add(h);
        return l;
    }
    private int told = -1;

    /** mB per tick it pushes on through pipes, more than any pump of Create brings. */
    private static final int PRESS = 512;
    private final Push.Side[] outlets = java.util.stream.Stream.generate(Push.Side::new).limit(6).toArray(Push.Side[]::new);

    void tick() {
        boolean press = (level.getGameTime() + worldPosition.hashCode()) % 10 == 0;
        int drawn = 0;
        if (press) {
            for (Direction d : Direction.values()) if (!ManifoldBlock.inlet(getBlockState(), d) && share[d.get3DDataValue()] > 0) { int by = draws[d.get3DDataValue()].by(level, worldPosition, d, outlets[d.get3DDataValue()]); drawn += by > 0 ? by : draws[d.get3DDataValue()].lately(level) ? Push.Draw.SOME : 0; }
        }
        for (Direction d : Direction.values()) {
            int i = d.get3DDataValue();
            if (ManifoldBlock.inlet(getBlockState(), d)) { if (press) outlets[i].want(level, worldPosition, d, true, drawn); continue; } // pumps behind the outlets draw it in, or one before it pushes
            if (press) outlets[i].want(level, worldPosition, d, false, share[i] > 0 ? PRESS : 0);
            if (!tanks[i].isEmpty() && ControlValveBlockEntity.beside(level, worldPosition, d) instanceof IFluidHandler h) ArmBlockEntity.move(tanks[i], h, ROOM);
        }
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        int now = Math.round(moved / 20F);
        moved = 0;
        flow = now;
        if (flow == told || !dev.trey.tfmgpetro.Near.anybody(level, worldPosition)) return; // only goggles show it
        told = flow;
        changed();
    }

    @Override
    public ValuePanel.Dial part(int i) {
        if (i < 0 || i > 5) return null;
        return new ValuePanel.Dial() {
            @Override public int value() { return share[i]; }
            @Override public void dial(int v) { share(i, v); }
            @Override public int most() { return 100; }
            @Override public int step() { return 1; }
            @Override public Component title() { return Component.translatable("tfmgpetro.manifold.title", name(Direction.from3DDataValue(i))); }
            @Override public String unit() { return "tfmgpetro.manifold.unit"; }
            @Override public Component status() { return ManifoldBlockEntity.this.status(i); }
        };
    }

    /** The share in percent of all outlets that lead somewhere. */
    private Component status(int i) {
        if (level != null && !level.isClientSide) look();
        if (level != null && !level.isClientSide && !used[i]) return Component.translatable("tfmgpetro.manifold.nothing").withStyle(ChatFormatting.GRAY);
        int sum = 0;
        for (int k = 0; k < 6; k++) if (used[k] && !ManifoldBlock.inlet(getBlockState(), Direction.from3DDataValue(k))) sum += share[k];
        return Component.translatable("tfmgpetro.manifold.gets", sum == 0 ? 0 : Math.round(share[i] * 100F / sum)).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        for (Direction d : Direction.values()) {
            boolean in = ManifoldBlock.inlet(getBlockState(), d);
            tooltip.add(Component.literal("    ").append(in ? Component.translatable("tfmgpetro.manifold.in", name(d)).withStyle(ChatFormatting.AQUA)
                    : Component.translatable("tfmgpetro.manifold.line", name(d), share[d.get3DDataValue()]).withStyle(ChatFormatting.GRAY)));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        ListTag l = new ListTag();
        for (FluidTank t : tanks) l.add(t.writeToNBT(r, new CompoundTag()));
        tag.put("Tanks", l);
        tag.putIntArray("Share", share);
        tag.putInt("Flow", flow);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        ListTag l = tag.getList("Tanks", Tag.TAG_COMPOUND);
        for (int i = 0; i < 6; i++) tanks[i].readFromNBT(r, l.getCompound(i));
        int[] s = tag.getIntArray("Share");
        if (s.length == 6) System.arraycopy(s, 0, share, 0, 6);
        flow = tag.getInt("Flow");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { return saveWithoutMetadata(r); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
