package dev.trey.tfmgpetro.tank;

import dev.trey.tfmgpetro.Config;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * One whole tank. Sits in the lowest corner block; the rest of the tank has no block entities at all.
 * Moving fluid only changes a number here. Clients hear about it at most twice a second, and comparators only when
 * their signal really changes, so the cost of pumping does not depend on the size of the tank.
 */
public class LargeTankBlockEntity extends BlockEntity implements IFluidHandler, IHaveGoggleInformation, dev.trey.tfmgpetro.fire.Fires.Burning {
    @Override public net.minecraft.world.phys.AABB hot() { return box == null ? new net.minecraft.world.phys.AABB(worldPosition) : box.aabb(); }
    /** Ponder scenes only. */
    public void showFire(boolean on) { extras = extras.withFire(on ? 1000 : 0, 0); }
    @Override public boolean burning() { return extras.fire() > 0 && box != null && !isRemoved(); }
    @Override public void putOut() { TankFire.extinguish(this); }

    private static final int SYNC_TICKS = 10;
    /** Set by the client: re-mesh this area. */
    public static Consumer<TankBox> clientRedraw = b -> {};

    /** Null until formed, or after being moved somewhere its old shape does not fit. */
    @Nullable TankBox box;
    @Nullable private TankBox indexed;
    FluidStack fluid = FluidStack.EMPTY;
    int body = -1, accent = -1; // DyeColor ids
    boolean windows = true;
    TankExtras extras = TankExtras.NONE;
    private int capacity;
    /** Tank blocks a comparator has read. Only these get told about signal changes. */
    final LongOpenHashSet comparators = new LongOpenHashSet();
    private int lastSignal = -1;
    private boolean changed;
    /** TFMG flarestacks standing on the lid. Looked up again after the tank changed or a neighbour did. */
    private final LongOpenHashSet flares = new LongOpenHashSet();
    private int flareScan = 1;
    private boolean venting;
    private int syncCooldown;
    /** Client only: the smoothly moving level the windows draw. */
    public float shownFill = -1, shownFire;
    /** What a Steam Export Pipe on it gets. */
    public final TankSteam.State steam = new TankSteam.State();

    public LargeTankBlockEntity(BlockPos pos, BlockState state) {
        super(LargeTanks.BLOCK_ENTITY.get(), pos, state);
    }

    @Nullable public TankBox box() { return box; }
    public FluidStack fluid() { return fluid; }
    public int bodyColor() { return body; }
    public int accentColor() { return accent; }
    public boolean hasWindows() { return windows; }
    public TankExtras extras() { return extras; }
    public float fillFraction() { return capacity == 0 ? 0 : (float) ((double) fluid.getAmount() / capacity); }

    static int capacityOf(long blocks) {
        return (int) Math.min(Integer.MAX_VALUE, blocks * FluidTankBlockEntity.getCapacityMultiplier());
    }

    // -- shape ---------------------------------------------------------------------------------------------------------
    void form(TankBox newBox, FluidStack newFluid, int newBody, int newAccent, boolean newWindows, TankExtras newExtras) {
        unindex();
        extras = newExtras;
        flareScan = 1;
        box = newBox;
        capacity = capacityOf(newBox.volume());
        fluid = newFluid.isEmpty() ? FluidStack.EMPTY : newFluid.copyWithAmount(Math.min(newFluid.getAmount(), capacity));
        body = newBody;
        accent = newAccent;
        windows = newWindows;
        comparators.removeIf(p -> !newBox.contains(BlockPos.of(p)));
        index();
        contentsChanged();
        sync();
    }

    void index() {
        if (level == null || box == null || indexed != null) return;
        indexed = box;
        if (capacity == 0) capacity = capacityOf(box.volume());
        TankIndex.of(level).add(this, box);
    }

    void unindex() {
        if (level == null || indexed == null) return;
        TankIndex.of(level).remove(this, indexed);
        indexed = null;
    }

    boolean isIndexed() { return indexed != null; }

    void setLook(int newBody, int newAccent, boolean newWindows) {
        body = newBody;
        accent = newAccent;
        windows = newWindows;
        setChanged();
        sync();
    }

    void setExtras(TankExtras e) {
        extras = e;
        setChanged();
        sync();
    }

    /** What to call this tank: its label, or what is (or may be) inside. */
    public Component displayName() {
        if (!extras.label().isEmpty()) return Component.literal(extras.label());
        FluidStack f = fluid.isEmpty() ? extras.lock() : fluid;
        return f.isEmpty() ? Component.translatable("tfmgpetro.large_tank.empty") : f.getHoverName();
    }

    void flaresChanged() { flareScan = 1; }

    /** Ponder scenes only. */
    public void show(FluidStack what, float fraction, int newBody, int newAccent) {
        fluid = what.isEmpty() ? FluidStack.EMPTY : what.copyWithAmount((int) (capacity * (double) fraction));
        body = newBody;
        accent = newAccent;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) TankBuilder.of(server).loaded(this);
        else if (box != null) {
            index();
            clientRedraw.accept(box);
        }
    }

    @Override
    public void setRemoved() {
        unindex();
        super.setRemoved();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        if (level != null && level.isClientSide) index();
    }

    // -- fluid ---------------------------------------------------------------------------------------------------------
    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int tank) { return fluid; }
    @Override public int getTankCapacity(int tank) { return capacity; }
    @Override public boolean isFluidValid(int tank, FluidStack stack) { return extras.allows(stack); }

    @Override
    public int fill(FluidStack in, FluidAction action) {
        if (in.isEmpty() || !extras.allows(in) || !fluid.isEmpty() && !FluidStack.isSameFluidSameComponents(fluid, in)) return 0;
        int moved = Math.min(in.getAmount(), capacity - fluid.getAmount());
        if (moved <= 0) return 0;
        if (action.execute()) {
            if (fluid.isEmpty()) fluid = in.copyWithAmount(moved);
            else fluid.grow(moved);
            contentsChanged();
        }
        return moved;
    }

    @Override
    public FluidStack drain(FluidStack wanted, FluidAction action) {
        return FluidStack.isSameFluidSameComponents(fluid, wanted) ? drain(wanted.getAmount(), action) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int max, FluidAction action) {
        int moved = Math.min(max, fluid.getAmount());
        if (moved <= 0) return FluidStack.EMPTY;
        FluidStack out = fluid.copyWithAmount(moved);
        if (action.execute()) {
            fluid.shrink(moved);
            if (fluid.isEmpty()) fluid = FluidStack.EMPTY;
            contentsChanged();
        }
        return out;
    }

    private void contentsChanged() {
        changed = true;
        if (level != null) level.blockEntityChanged(worldPosition); // "save me", without poking neighbours
    }

    void serverTick() {
        if (level instanceof ServerLevel server && box != null) {
            if (extras.fire() > 0) { TankFire.tick(this, server); if (isRemoved()) return; }
            long now = server.getGameTime();
            if (now % 10 == 0) vent(server);
        }
        if (syncCooldown > 0) syncCooldown--;
        if (!changed) return;
        int signal = signal();
        if (signal != lastSignal) {
            lastSignal = signal;
            for (long p : comparators.toLongArray()) {
                BlockPos pos = BlockPos.of(p);
                if (level.isLoaded(pos)) level.updateNeighbourForOutputSignal(pos, level.getBlockState(pos).getBlock());
            }
        }
        if (syncCooldown == 0) sync();
    }

    /** Feeds flarestacks on the lid with whatever is over the limit. */
    void vent(ServerLevel server) {
        int limit = Config.flareOverflowPercent();
        if (flareScan > 0 && --flareScan == 0) {
            flares.clear();
            for (BlockPos p : box.layerOutside(Direction.UP).cells()) {
                if (!server.isLoaded(p)) flareScan = 20; // try again when that part is loaded
                else if (LargeTanks.isFlare(server.getBlockState(p))) flares.add(p.asLong());
            }
        }
        if (flares.isEmpty()) return;
        double percent = fillFraction() * 100.0;
        venting = limit > 0 && (percent >= limit || venting && percent > limit - 5);
        for (long p : flares) {
            // Our own flares have their own settings, TFMG's go by the config.
            var cap = dev.trey.tfmgpetro.flare.Flares.capAbove(server, BlockPos.of(p));
            if (!(cap == null ? venting : cap.wantsFrom(percent))) continue;
            int most = 10 * (cap == null ? Config.flareMaxPerTick() : cap.limit());
            IFluidHandler flare = server.getCapability(Capabilities.FluidHandler.BLOCK, BlockPos.of(p), Direction.DOWN);
            if (flare != null) drain(flare.fill(fluid.copyWithAmount(Math.min(most, fluid.getAmount())), FluidAction.EXECUTE), FluidAction.EXECUTE);
        }
    }

    int signal() {
        return fluid.isEmpty() ? 0 : 1 + (int) (fillFraction() * 14);
    }

    int readByComparator(BlockPos pos) {
        if (comparators.add(pos.asLong())) setChanged();
        return signal();
    }

    // -- save and sync -------------------------------------------------------------------------------------------------
    void sync() {
        changed = false;
        syncCooldown = SYNC_TICKS;
        if (!(level instanceof ServerLevel server)) return;
        Packet<ClientGamePacketListener> packet = null;
        for (ServerPlayer p : server.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false)) {
            if (packet == null) packet = getUpdatePacket();
            p.connection.send(packet);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        write(tag, registries);
        return tag;
    }

    private void write(CompoundTag tag, HolderLookup.Provider registries) {
        if (box != null) tag.putIntArray("Size", new int[]{box.w(), box.h(), box.d()});
        tag.put("Fluid", fluid.saveOptional(registries));
        tag.putInt("Body", body);
        tag.putInt("Accent", accent);
        tag.putBoolean("Windows", windows);
        extras.write(tag, registries);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if (steam.levels > 0) tag.putFloat("SteamLevels", steam.levels);
        super.saveAdditional(tag, registries);
        write(tag, registries);
        // Relative, so they survive the tank being moved.
        tag.putLongArray("Comparators", comparators.longStream()
                .map(p -> BlockPos.of(p).subtract(worldPosition).asLong()).toArray());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("SteamLevels")) steam.load(tag.getFloat("SteamLevels")); // the same as before, or the turbine changes speed while Create still puts its shafts together, and counts them twice
        super.loadAdditional(tag, registries);
        TankBox oldBox = box;
        int oldBody = body, oldAccent = accent;
        boolean oldWindows = windows;
        boolean wasIndexed = indexed != null;
        unindex();
        int[] size = tag.getIntArray("Size");
        box = size.length == 3 && size[0] > 0 && size[1] > 0 && size[2] > 0
                ? new TankBox(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), size[0], size[1], size[2]) : null;
        capacity = box == null ? 0 : capacityOf(box.volume());
        flareScan = 1;
        extras = TankExtras.read(tag, registries);
        fluid = FluidStack.parseOptional(registries, tag.getCompound("Fluid"));
        body = tag.contains("Body") ? tag.getInt("Body") : -1;
        accent = tag.contains("Accent") ? tag.getInt("Accent") : -1;
        windows = !tag.contains("Windows") || tag.getBoolean("Windows");
        comparators.clear();
        for (long p : tag.getLongArray("Comparators")) comparators.add(BlockPos.of(p).offset(worldPosition).asLong());
        if (level == null) return;
        if (level.isClientSide || wasIndexed) index();
        if (level.isClientSide && (!Objects.equals(oldBox, box) || oldBody != body || oldAccent != accent || oldWindows != windows)) {
            if (oldBox != null) clientRedraw.accept(oldBox);
            if (box != null) clientRedraw.accept(box);
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        if (box == null) return false;
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            dev.trey.tfmgpetro.GoggleText.line(tooltip, extras.label().isEmpty() ? getBlockState().getBlock().getName() : displayName());
            if (burning()) return dev.trey.tfmgpetro.GoggleText.brief(tooltip, Component.translatable("tfmgpetro.goggles.fire"));
            dev.trey.tfmgpetro.leak.Shown.tell(tooltip, hot());
            if (tooltip.size() == 1) {
                dev.trey.tfmgpetro.GoggleText.line(tooltip, fluid.isEmpty() ? Component.translatable("tfmgpetro.large_tank.empty") : fluid.getHoverName());
                dev.trey.tfmgpetro.GoggleText.line(tooltip, Component.literal(fluid.getAmount() + " / " + capacity + " mB"));
            }
            dev.trey.tfmgpetro.GoggleText.compact(tooltip);
            return true;
        }
        containedFluidTooltip(tooltip, true, this);
        if (level != null && dev.trey.tfmgpetro.SteamBoiler.isSteam(fluid) && net.neoforged.fml.ModList.get().isLoaded("create_massive_turbines"))
            tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.large_tank.steam", String.format("%.1f", TankSteam.levels(level, this)))).withStyle(ChatFormatting.AQUA));
        if (!extras.lock().isEmpty()) tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.large_tank.locked", extras.lock().getHoverName()))
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.large_tank.size", box.w(), box.d(), box.h()))
                .withStyle(ChatFormatting.DARK_GRAY));
        dev.trey.tfmgpetro.leak.Shown.tell(tooltip, hot());
        return true;
    }
}
