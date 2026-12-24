package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

import java.util.HashSet;
import java.util.Set;

/** The posts of one dimension: which keep a chunk loaded, and where no monsters may appear. */
final class Posts extends SavedData {
    static final TicketController TICKETS = new TicketController(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "posts"));
    private final Set<Long> loading = new HashSet<>();
    /** Posts that are loaded and have power, with their radius. Not saved, they tell every second. */
    private final Long2IntOpenHashMap guards = new Long2IntOpenHashMap();

    static Posts of(ServerLevel level) { return level.getDataStorage().computeIfAbsent(new Factory<>(Posts::new, Posts::load), "tfmgpetro_posts"); }

    void guard(ServerLevel level, BlockPos p, int radius) { if (radius > 0) guards.put(p.asLong(), radius); else guards.remove(p.asLong()); }

    /** @return whether it keeps them loaded now */
    boolean load(ServerLevel level, BlockPos p, boolean on, int radius) {
        if (on && !loading.contains(p.asLong()) && loading.size() >= Config.postsMost()) return false;
        if (on) loading.add(p.asLong()); else loading.remove(p.asLong());
        setDirty();
        ChunkPos c = new ChunkPos(p);
        // Take down everything a larger setting may have left.
        int r = on ? Math.max(0, radius) : 1;
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) TICKETS.forceChunk(level, p, c.x + x, c.z + z, on, true);
        return on;
    }

    boolean guarded(double x, double y, double z) {
        for (var e : guards.long2IntEntrySet()) {
            int r = e.getIntValue();
            if (Math.abs(BlockPos.getX(e.getLongKey()) + 0.5 - x) <= r && Math.abs(BlockPos.getZ(e.getLongKey()) + 0.5 - z) <= r && Math.abs(BlockPos.getY(e.getLongKey()) - y) <= r) return true;
        }
        return false;
    }

    /** Only what the world makes by itself: spawners, eggs and farms with a switched-off post go on. */
    static void spawn(MobSpawnEvent.PositionCheck e) {
        if (e.getSpawnType() != MobSpawnType.NATURAL || e.getEntity().getType().getCategory() != MobCategory.MONSTER) return;
        ServerLevel level = e.getLevel().getLevel();
        if (of(level).guarded(e.getX(), e.getY(), e.getZ())) e.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
    }

    private static Posts load(CompoundTag t, HolderLookup.Provider r) {
        Posts p = new Posts();
        for (long l : t.getLongArray("Loading")) p.loading.add(l);
        return p;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        t.put("Loading", new LongArrayTag(loading.stream().mapToLong(Long::longValue).toArray()));
        return t;
    }
}
