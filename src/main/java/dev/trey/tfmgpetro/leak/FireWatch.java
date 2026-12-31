package dev.trey.tfmgpetro.leak;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.tank.LargeTanks;
import dev.trey.tfmgpetro.unit.TowerBlock;
import dev.trey.tfmgpetro.unit.UnitBlock;
import dev.trey.tfmgpetro.unit.UnitPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.event.level.ChunkEvent;

import java.util.HashSet;
import java.util.Set;

/** Rebuild watches from saved fires, including either load order at a chunk boundary. */
final class FireWatch {
    private final Set<BlockPos> check = new HashSet<>();

    private static boolean machine(BlockState s) {
        return s.getBlock() instanceof UnitBlock || s.getBlock() instanceof UnitPartBlock
                || s.getBlock() instanceof TowerBlock || LargeTanks.isTank(s);
    }

    static void load(ChunkEvent.Load e) {
        if (e.getLevel() instanceof ServerLevel l && Config.firesOn()) scan(l, e.getChunk());
    }

    static void scan(ServerLevel l, ChunkAccess chunk) {
        // Don't fetch neighbors during ChunkEvent.Load. When the machine loads last,
        // also check the one-block strip outside this chunk.
        chunk.findBlocks(s -> machine(s) || s.getBlock() instanceof BaseFireBlock, (p, s) -> {
            if (s.getBlock() instanceof BaseFireBlock) Leaks.watch(l).check.add(p.immutable());
            else for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos q = p.relative(d);
                if ((q.getX() >> 4) != chunk.getPos().x || (q.getZ() >> 4) != chunk.getPos().z) Leaks.watch(l).check.add(q);
            }
        });
    }

    boolean empty() { return check.isEmpty(); }

    void restore(ServerLevel l) {
        // Looking at a block can finish loading a chunk, and that adds to the list: work on a copy, or the server ends with a ConcurrentModificationException.
        var work = java.util.List.copyOf(check);
        check.clear();
        if (Config.firesOn()) for (BlockPos p : work) {
            if (l.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null || !(l.getBlockState(p).getBlock() instanceof BaseFireBlock)) continue;
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (l.isLoaded(q) && machine(l.getBlockState(q))) Leaks.beside(l, q, p);
            }
        }
    }

    static boolean present(ServerLevel l, BlockPos p) { return l.isLoaded(p) && machine(l.getBlockState(p)); }
}
