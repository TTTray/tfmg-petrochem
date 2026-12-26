package dev.trey.tfmgpetro.well;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;

/** Where all wellheads of a dimension stand, loaded or not: close ones share what is there. */
final class Wellbook extends SavedData {
    private final Set<Long> all = new HashSet<>();
    /** What a well was like whose wellhead is gone, by its column: pressure, and below zero if it was cracked. */
    private final java.util.Map<Long, Double> left = new java.util.HashMap<>();
    /** Goes up when a well comes or goes, so that nobody has to count all the time. */
    int version;

    static Wellbook of(ServerLevel l) { return l.getDataStorage().computeIfAbsent(new Factory<>(Wellbook::new, Wellbook::load), "tfmgpetro_wells"); }

    void add(BlockPos p) { if (all.add(p.asLong())) { version++; setDirty(); } }
    private static long column(BlockPos p) { return net.minecraft.world.level.ChunkPos.asLong(p.getX(), p.getZ()); }
    void leave(BlockPos p, double pressure, boolean cracked) { left.put(column(p), cracked ? -pressure : pressure); setDirty(); }
    /** Self-test only: its world is used again and again. */
    void clear() { all.clear(); left.clear(); version++; setDirty(); }
    /** null if nobody has been here */
    @javax.annotation.Nullable Double was(BlockPos p) { return left.get(column(p)); }

    void remove(BlockPos p) { if (all.remove(p.asLong())) { version++; setDirty(); } }

    /** The nearest one, null if none is close enough. */
    @javax.annotation.Nullable
    BlockPos nearest(net.minecraft.world.phys.Vec3 at, double reach, java.util.function.Predicate<BlockPos> may) {
        BlockPos best = null;
        for (long q : all) { BlockPos p = BlockPos.of(q); double d = p.getCenter().distanceTo(at); if (d < reach && may.test(p)) { reach = d; best = p; } }
        return best;
    }

    /** Other wells within so many blocks, however deep. */
    int around(BlockPos p, int reach) {
        int n = 0;
        for (long q : all) if (q != p.asLong() && Math.hypot(BlockPos.getX(q) - p.getX(), BlockPos.getZ(q) - p.getZ()) < reach) n++;
        return n;
    }

    private static Wellbook load(CompoundTag t, HolderLookup.Provider r) {
        Wellbook b = new Wellbook();
        for (long q : t.getLongArray("Wells")) b.all.add(q);
        long[] at = t.getLongArray("LeftAt"), how = t.getLongArray("LeftHow");
        for (int i = 0; i < at.length && i < how.length; i++) b.left.put(at[i], Double.longBitsToDouble(how[i]));
        return b;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        long[] at = left.keySet().stream().mapToLong(Long::longValue).toArray();
        t.putLongArray("LeftAt", at);
        t.putLongArray("LeftHow", java.util.Arrays.stream(at).map(k -> Double.doubleToLongBits(left.get(k))).toArray());
        t.putLongArray("Wells", all.stream().mapToLong(Long::longValue).toArray());
        return t;
    }
}
