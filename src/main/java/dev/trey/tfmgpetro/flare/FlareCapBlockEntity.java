package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;

/**
 * Burns whatever arrives the moment it arrives. Nothing is stored, so any number of different fluids can come in through
 * different pipes at once. The more it gets, the bigger the flame.
 */
public class FlareCapBlockEntity extends BlockEntity implements IFluidHandler, com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation {
    private Component readout;
    @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneak) {
        dev.trey.tfmgpetro.GoggleText.line(t, getBlockState().getBlock().getName());
        Component now = level != null && level.isClientSide && readout != null ? readout : status();
        if (!dev.trey.tfmgpetro.GoggleText.all(sneak)) return dev.trey.tfmgpetro.GoggleText.brief(t, now);
        dev.trey.tfmgpetro.GoggleText.line(t, now);
        dev.trey.tfmgpetro.GoggleText.line(t, Component.translatable("tfmgpetro.goggles.flare", setLimit()));
        return true;
    }
    @Override public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider r) {
        var t = saveWithoutMetadata(r);
        t.putString("Readout", Component.Serializer.toJson(status(), r));
        return t;
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    private static final int WINDOW = 10, STAY_LIT = 100;
    static final int MAX_STACK = 256;
    private static final List<TagKey<Fluid>> FUEL = List.of(tag("tfmg", "flammable"), tag("c", "fuel"), tag(TfmgPetro.MODID, "burns"),
            tag(TfmgPetro.MODID, "explosive"));
    private long window;
    private int burnt;
    /** Burnt since the last look. Kept apart from the limit's half seconds: fuel that comes in just before the look must count. */
    private int fed;
    private int rate;
    // Settings. -1 = the default for this size of cap.
    private int start = -1, limit = -1, size = 100, redstone;
    private boolean allowed = true;
    /** Redstone at the base: 0 full blast, 15 shut. */
    private int turnedDown;
    private boolean venting;
    private int tankPercent;
    private long tankSeen = Long.MIN_VALUE / 2, refusedAt = Long.MIN_VALUE / 2;
    private FluidStack refused = FluidStack.EMPTY;
    private int sinceFed = STAY_LIT;
    private int intensity;

    public FlareCapBlockEntity(BlockPos pos, BlockState state) { super(Flares.CAP_ENTITY.get(), pos, state); }

    private static TagKey<Fluid> tag(String ns, String path) { return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(ns, path)); }

    static boolean burns(FluidStack f) { return !f.isEmpty() && FUEL.stream().anyMatch(f::is); }

    public int intensity() { return intensity; }
    private boolean wide() { return getBlockState().getValue(FlareCapBlock.WIDE); }
    private int most() { return wide() ? Config.flareMaxPerTick() : Math.min(Config.smallFlareMaxPerTick(), Config.flareMaxPerTick()); }
    private int setLimit() { return limit < 0 ? most() : Math.min(limit, most()); }
    /** What it burns at most right now, with redstone at the base taken into account. */
    public int limit() { return turnedDown == 0 ? setLimit() : setLimit() * (15 - turnedDown) / 15; }
    /** Big flares stop at the height in the config, small ones may be doubled. */
    private int largest() { return wide() ? 100 : 200; }
    private int size() { return Math.min(size, largest()); }
    /** How full a tank under it has to be; over 100 is never. */
    int startPercent() {
        if (start >= 0) return start;
        int normal = Config.flareOverflowPercent();
        return normal == 0 ? 101 : wide() ? normal : Math.min(normal, Config.smallFlareOverflowPercent());
    }

    /** The tank it stands on asks twice a second. @return whether to burn something off */
    public boolean wantsFrom(double percent) {
        tankPercent = (int) percent;
        if (level != null) tankSeen = level.getGameTime();
        int from = startPercent();
        return venting = percent >= from || venting && percent > from - 5;
    }

    void apply(FlarePanel.Settings s) {
        start = Math.clamp(s.start(), 5, 100);
        limit = Math.clamp(s.limit(), 1, most());
        size = Math.clamp(s.size(), 25, largest());
        redstone = Math.clamp(s.redstone(), 0, 2);
        venting = false;
        setChanged();
        if (level instanceof ServerLevel server) {
            check(server);
            FlareLights.of(server).set(worldPosition, intensity, wide(), size());
        }
    }

    FlarePanel.View view(boolean open) {
        return new FlarePanel.View(worldPosition, open, most(), largest(), new FlarePanel.Settings(Math.min(100, startPercent()), setLimit(), size(), redstone), status());
    }

    boolean on() { return allowed; }
    int burning() { return rate; }

    /** What it is doing, or why it is not burning. */
    Component status() {
        long now = level == null ? 0 : level.getGameTime();
        boolean onTank = now - tankSeen < 40;
        if (!allowed) return say(turnedDown == 15 ? "shut" : "off", ChatFormatting.YELLOW);
        if (rate > 0 && turnedDown > 0) return say("burning_less", ChatFormatting.GREEN, rate, turnedDown, (15 - turnedDown) * 100 / 15);
        if (rate > 0) return onTank ? say("burning_tank", ChatFormatting.GREEN, rate, tankPercent) : say("burning", ChatFormatting.GREEN, rate);
        if (onTank) return say("waiting", ChatFormatting.YELLOW, tankPercent, Math.min(100, startPercent()));
        if (now - refusedAt < 40) return say("refused", ChatFormatting.RED, refused.getHoverName());
        return say("no_fuel", ChatFormatting.YELLOW);
    }

    private static Component say(String key, ChatFormatting colour, Object... args) { return Component.translatable("tfmgpetro.flare." + key, args).withStyle(colour); }

    /** Redstone: a level at the base turns the flare down, a signal on any other piece switches it if it is set to. */
    private void check(ServerLevel server) {
        boolean on = redstone != 0 && server.hasNeighborSignal(worldPosition);
        turnedDown = 0;
        BlockPos.MutableBlockPos p = worldPosition.mutable();
        for (int i = 0; i < MAX_STACK; i++) {
            BlockState s = server.getBlockState(p.move(0, -1, 0));
            if (!(s.getBlock() instanceof FlareStackBlock)) break;
            if (s.getBlock() instanceof FlareBaseBlock) {
                BlockPos base = p.immutable();
                if (s.getValue(FlareCapBlock.WIDE)) FlareInletBlock.arrange(server, base, true); // for bases from 0.7.1
                turnedDown = Math.max(turnedDown, FlareBaseBlock.signal(server, base, s));
                if (s.getValue(FlareBaseBlock.POWERED) != turnedDown > 0) server.setBlock(base, s.setValue(FlareBaseBlock.POWERED, turnedDown > 0), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                continue;
            }
            if (redstone != 0 && !on) on = server.hasNeighborSignal(p);
        }
        allowed = turnedDown < 15 && (redstone == 0 || on == (redstone == 1));
        if (!allowed) sinceFed = STAY_LIT; // out at once, no dying down
    }

    /** Ponder scenes only. */
    public void show(int burn) { intensity = burn; }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int i) { return FluidStack.EMPTY; }
    @Override public int getTankCapacity(int i) { return limit() * WINDOW; }
    @Override public boolean isFluidValid(int i, FluidStack f) { return burns(f); }
    @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }

    /** The limit counts over half a second, so sources that deliver in gulps get the full rate too. */
    @Override
    public int fill(FluidStack f, FluidAction action) {
        if (level == null || !allowed) return 0;
        if (!burns(f)) {
            if (!f.isEmpty()) {
                refused = f.copyWithAmount(1);
                refusedAt = level.getGameTime();
            }
            return 0;
        }
        long now = level.getGameTime() / WINDOW;
        int used = now == window ? burnt : 0;
        int taken = Math.min(f.getAmount(), Math.max(0, getTankCapacity(0) - used));
        if (action.execute() && taken > 0) {
            window = now;
            burnt = used + taken;
            fed += taken;
        }
        return taken;
    }

    /** 1 for a pilot light, 15 at full burn. */
    static int intensityOf(int perWindow, int most) {
        return perWindow <= 0 ? 0 : (int) Math.clamp(Math.round(1 + 14 * Math.sqrt((double) perWindow / WINDOW / most)), 1, 15);
    }

    void serverTick() {
        long time = level.getGameTime();
        if (time % WINDOW != 0 || !(level instanceof ServerLevel server)) return;
        look(server);
    }

    void look(ServerLevel server) {
        check(server);
        int now = fed;
        fed = 0;
        rate = now / WINDOW;
        update(server, now);
        if (server.getGameTime() % 20 == 0 && server.hasNearbyAlivePlayer(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), 64)) {
            Component text = status();
            if (!text.equals(readout)) {
                readout = text;
                server.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    void update(ServerLevel server, int fed) {
        int next = intensityOf(fed, most());
        sinceFed = fed > 0 ? 0 : Math.min(STAY_LIT, sinceFed + WINDOW);
        // Die down slowly: pumps deliver unevenly, and relighting a tall stack is the only costly thing here.
        if (next < intensity) next = sinceFed >= STAY_LIT ? 0 : Math.max(1, Math.max(next, intensity - 1));
        if (next != intensity) {
            intensity = next;
            setChanged();
            FlareLights.of(server).set(worldPosition, intensity, wide(), size());
            int glow = FlareStackBlock.glowOf(next);
            if (getBlockState().getValue(FlareStackBlock.GLOW) != glow) {
                level.setBlock(worldPosition, getBlockState().setValue(FlareStackBlock.GLOW, glow), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                lightColumn(server, worldPosition, glow);
            }
        }
        if (intensity == 0) return;
        if (Config.flareHurts()) {
            double tall = FlareLights.height(intensity / 15F, wide(), size()), r = 0.4 + tall / 9;
            AABB flame = new AABB(worldPosition.above()).inflate(r, 0, r).expandTowards(0, tall * 0.7, 0);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, flame)) e.igniteForSeconds(5);
        }
    }

    static void lightColumn(ServerLevel level, BlockPos cap, int glow) {
        BlockPos.MutableBlockPos p = cap.mutable();
        for (int i = 0; i < MAX_STACK; i++) {
            BlockState s = level.getBlockState(p.move(0, -1, 0));
            if (!(s.getBlock() instanceof FlareStackBlock)) return;
            if (s.getValue(FlareStackBlock.GLOW) != glow) level.setBlock(p, FlareStackBlock.sectioned(s.setValue(FlareStackBlock.GLOW, glow), p), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putInt("Intensity", intensity);
        tag.putIntArray("Settings", new int[]{start, limit, size, redstone});
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        if (tag.contains("Readout")) readout = Component.Serializer.fromJson(tag.getString("Readout"), r);
        intensity = Math.clamp(tag.getInt("Intensity"), 0, 15);
        sinceFed = 0;
        int[] s = tag.getIntArray("Settings");
        if (s.length != 4) return;
        start = s[0];
        limit = s[1];
        size = Math.clamp(s[2], 25, 200);
        redstone = s[3];
    }
}
