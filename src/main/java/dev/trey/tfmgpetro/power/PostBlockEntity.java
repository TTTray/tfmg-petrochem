package dev.trey.tfmgpetro.power;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** Lights, mobs and the chunk, in that order when power runs short. Works once a second. */
public class PostBlockEntity extends com.simibubi.create.foundation.blockEntity.SmartBlockEntity implements IHaveGoggleInformation, Fe.Store {
    private final boolean solar;
    private boolean on = true, loads = true;
    private int energy, in, lastIn;
    /** 3 all, 2 no light, 1 only the chunk, 0 nothing */
    private int stage;
    private boolean loading, refused;
    private final List<BlockPos> lights = new ArrayList<>();

    public PostBlockEntity(BlockPos p, BlockState s) { this(Power.POST.get(), p, s); }

    protected PostBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos p, BlockState s) {
        super(type, p, s);
        solar = ((PostBlock) s.getBlock()).solar;
    }

    @Override public void addBehaviours(List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> all) {}

    public boolean on() { return on; }
    /** FE per tick with everything on. */
    public int uses() { return use(); }
    public boolean loads() { return loads; }
    public int stage() { return on ? stage : 0; }
    /** FE per tick, averaged over the last second. */
    public int in() { return lastIn; }
    public double charge() { return energy * 100.0 / capacity(); }
    int radius() { return solar ? Config.solarRadius() : Config.postRadius(); }
    private int use() { return solar ? Config.solarUse() : Config.postUse(); }
    /** The wired one lasts five minutes, the solar one a night and a rainy day. */
    @Override public int capacity() { return use() * (solar ? 26_000 : 6_000); }
    @Override public int stored() { return energy; }
    @Override public int take(int most, boolean simulate) { return 0; }

    @Override
    public int put(int most, boolean simulate) {
        int n = Math.clamp(most, 0, Math.min(Math.max(0, capacity() - energy), use() * 25));
        if (!simulate && n > 0) {
            energy += n;
            in += n;
            setChanged();
        }
        return n;
    }

    public void set(boolean on, boolean loads) {
        if (on == this.on && loads == this.loads) return;
        this.on = on;
        this.loads = loads;
        if (level instanceof ServerLevel s) work(s);
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) return;
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 == 0) second((ServerLevel) level);
    }

    /** 0 to 1 by the height of the sun; rain takes most of it. */
    static double sun(ServerLevel level, BlockPos top) {
        if (!level.dimensionType().hasSkyLight() || !level.canSeeSky(top.above())) return 0;
        double high = Math.cos(level.getSunAngle(1));
        return Math.max(0, high) * (level.isThundering() ? 0.15 : level.isRaining() ? 0.3 : 1);
    }

    void second(ServerLevel level) {
        if (solar) {
            int got = Math.min(capacity() - energy, (int) (sun(level, worldPosition.above(4)) * use() * 5 * 20));
            energy += got;
            in += got;
        }
        lastIn = in / 20;
        in = 0;
        if (on) energy = Math.max(0, energy - use() * 20 * (stage == 3 ? 4 : stage == 2 ? 2 : 1) / 4);
        work(level);
        setChanged();
    }

    private void work(ServerLevel level) {
        double c = charge();
        // Comes back a little later than it goes, so it does not flicker.
        int want = c <= 0 ? 0 : c < (stage >= 2 ? 10 : 15) ? 1 : c < (stage >= 3 ? 25 : 30) ? 2 : 3;
        boolean change = want != stage;
        stage = want;
        boolean lit = stage() == 3, block = stage() >= 2, load = loads && stage() >= 1 && Config.postChunks() >= 0;
        Posts.of(level).guard(level, worldPosition, block ? radius() : 0);
        BlockState s = getBlockState();
        if (s.getValue(PostBlock.LIT) != lit) {
            BlockPos lamp = worldPosition.above(((PostBlock) s.getBlock()).top());
            level.setBlock(worldPosition, s.setValue(PostBlock.LIT, lit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (level.getBlockState(lamp).is(s.getBlock())) level.setBlock(lamp, level.getBlockState(lamp).setValue(PostBlock.LIT, lit), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            change = true;
        }
        if (lit && lights.isEmpty()) light(level);
        else if (!lit) dark(level);
        if (load != loading) {
            loading = Posts.of(level).load(level, worldPosition, load, solar ? 0 : Config.postChunks());
            refused = load && !loading;
            change = true;
        }
        if (change || level.getGameTime() % 100 < 20) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Unseen light blocks in two rings, a bit over the ground. Only in the air, and all of them are taken away again. */
    private void light(ServerLevel level) {
        int[][] rings = {{radius() * 4 / 10, 6}, {radius() * 8 / 10, 12}};
        for (int[] r : rings) for (int i = 0; i < r[1]; i++) {
            double a = Math.PI * 2 * (i + 0.5 * (r[1] / 12)) / r[1];
            int x = worldPosition.getX() + (int) Math.round(Math.cos(a) * r[0]), z = worldPosition.getZ() + (int) Math.round(Math.sin(a) * r[0]);
            if (!level.isLoaded(new BlockPos(x, worldPosition.getY(), z))) continue;
            int y = Math.clamp(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 3, worldPosition.getY() - 12, worldPosition.getY() + 16);
            BlockPos p = new BlockPos(x, y, z);
            if (!level.getBlockState(p).isAir()) continue;
            level.setBlock(p, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 15), Block.UPDATE_CLIENTS);
            lights.add(p);
        }
        setChanged();
    }

    private void dark(ServerLevel level) {
        if (lights.isEmpty()) return;
        // Two posts may share a spot by chance; then the other one simply is a light short.
        for (BlockPos p : lights) if (level.getBlockState(p).is(Blocks.LIGHT)) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        lights.clear();
        setChanged();
    }

    /** The post is taken down. */
    void end() {
        if (!(level instanceof ServerLevel s)) return;
        dark(s);
        Posts.of(s).guard(s, worldPosition, 0);
        if (loading) Posts.of(s).load(s, worldPosition, false, solar ? 0 : Config.postChunks());
        loading = false;
    }

    @Override
    public void invalidate() {
        if (level instanceof ServerLevel s) Posts.of(s).guard(s, worldPosition, 0);
        super.invalidate();
    }

    public Component status() {
        if (!on) return Component.translatable("tfmgpetro.post.off").withStyle(ChatFormatting.RED);
        return Component.translatable("tfmgpetro.post.stage" + stage, (int) charge()).withStyle(stage == 3 ? ChatFormatting.GREEN : stage == 0 ? ChatFormatting.RED : ChatFormatting.YELLOW);
    }

    Component loadStatus() { return Component.translatable(refused ? "tfmgpetro.post.too_many" : loads ? loading ? "tfmgpetro.post.loads" : "tfmgpetro.post.would_load" : "tfmgpetro.post.no_load", Config.postsMost()).withStyle(loading ? ChatFormatting.AQUA : ChatFormatting.GRAY); }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(tooltip, status());
        tooltip.add(Component.literal("    ").append(status()));
        tooltip.add(Component.literal("    ").append(loadStatus()));
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.power.in", lastIn, on ? use() * (stage == 3 ? 4 : stage == 2 ? 2 : 1) / 4 : 0).withStyle(ChatFormatting.GRAY)));
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        super.write(tag, r, client);
        tag.putBoolean("On", on);
        tag.putBoolean("Loads", loads);
        tag.putBoolean("Loading", loading);
        tag.putBoolean("Refused", refused);
        tag.putInt("Energy", energy);
        tag.putInt("In", lastIn);
        tag.putInt("Stage", stage);
        tag.put("Lights", new LongArrayTag(lights.stream().mapToLong(p -> p.subtract(worldPosition).asLong()).toArray()));
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        super.read(tag, r, client);
        on = tag.getBoolean("On");
        loads = tag.getBoolean("Loads");
        loading = tag.getBoolean("Loading");
        refused = tag.getBoolean("Refused");
        energy = tag.getInt("Energy");
        lastIn = tag.getInt("In");
        stage = tag.getInt("Stage");
        lights.clear();
        for (long l : tag.getLongArray("Lights")) lights.add(worldPosition.offset(BlockPos.of(l)));
    }

}
