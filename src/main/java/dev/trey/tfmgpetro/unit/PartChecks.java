package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Old parts carry no controller coordinates. Never infer a missing foundation from a missing chunk. */
final class PartChecks {
    private final Set<BlockPos> pending = new HashSet<>();
    private final Map<Long, Set<BlockPos>> waiting = new HashMap<>();
    // A row can extend much farther along one axis than the other.
    private static final int REACH = java.util.Arrays.stream(UnitKind.values()).filter(k -> !k.walls())
            .mapToInt(k -> Math.max(k.deep, k.wide * k.most)).max().orElseThrow() - 1;
    private static final int DEPTH = java.util.Arrays.stream(UnitKind.values()).mapToInt(k -> k.deep).max().orElseThrow() - 1;

    static void loaded(ChunkEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel l) UnitIndex.of(l).checks.scan(e.getChunk());
    }

    void scan(ChunkAccess chunk) {
        var retry = waiting.remove(chunk.getPos().toLong());
        if (retry != null) pending.addAll(retry);
        // Palette check skips sections without machine parts. Owners may not have had onLoad yet.
        chunk.findBlocks(s -> s.getBlock() instanceof UnitPartBlock, (p, s) -> pending.add(p.immutable()));
    }

    static void touched(net.minecraft.world.level.Level level, BlockPos p) {
        if (level instanceof ServerLevel l && l.getServer().isSameThread() && UnitIndex.of(l).get(p) == null)
            UnitIndex.of(l).checks.pending.add(p.immutable());
    }

    void tick(ServerLevel l) {
        if (pending.isEmpty()) return;
        var work = Set.copyOf(pending);
        pending.clear();
        for (BlockPos p : work) {
            if (!l.isLoaded(p) || !(l.getBlockState(p).getBlock() instanceof UnitPartBlock) || UnitIndex.of(l).get(p) != null) continue;
            // Wait for the first possible missing owner chunk, then recheck when it arrives.
            if (ready(l, p, REACH, DEPTH) && ready(l, p, DEPTH, REACH)) l.removeBlock(p, false);
        }
    }

    private boolean ready(ServerLevel l, BlockPos p, int dx, int dz) {
        for (int x = (p.getX() - dx) >> 4; x <= (p.getX() + dx) >> 4; x++)
            for (int z = (p.getZ() - dz) >> 4; z <= (p.getZ() + dz) >> 4; z++) {
                if (l.getChunkSource().getChunkNow(x, z) != null) continue;
                waiting.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> new HashSet<>()).add(p);
                return false;
            }
        return true;
    }

    static void unloaded(ChunkEvent.Unload e) {
        if (!(e.getLevel() instanceof ServerLevel l)) return;
        var checks = UnitIndex.of(l).checks;
        ChunkPos gone = e.getChunk().getPos();
        checks.waiting.values().removeIf(set -> {
            set.removeIf(p -> gone.equals(new ChunkPos(p)));
            return set.isEmpty();
        });
    }
}
