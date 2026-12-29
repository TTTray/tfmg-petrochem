package dev.trey.tfmgpetro.dcs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One click instead of a code for every machine: links all there is around a computer and belongs to no plant yet. */
public final class Nearby {
    public static final int FAR = 32;
    private static final Set<String> FROM = Set.of("tfmgpetro", "portsfreight", "powergrid");

    private static boolean may(BlockState s) { return FROM.contains(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace()); }

    /** Everything that can be linked, the nearest first. Only looks into chunks that are loaded, and only where there is something of ours. */
    static List<Kind.At> find(ServerLevel l, BlockPos c) {
        Set<BlockPos> seen = new HashSet<>();
        List<Kind.At> all = new ArrayList<>();
        for (int cx = c.getX() - FAR >> 4; cx <= c.getX() + FAR >> 4; cx++) for (int cz = c.getZ() - FAR >> 4; cz <= c.getZ() + FAR >> 4; cz++) {
            LevelChunk chunk = l.getChunkSource().getChunkNow(cx, cz);
            if (chunk == null) continue;
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                LevelChunkSection s = chunk.getSection(i);
                int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                if (s.hasOnlyAir() || y0 > c.getY() + FAR || y0 + 15 < c.getY() - FAR || !s.maybeHas(Nearby::may)) continue;
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    if (!may(s.getBlockState(x, y, z))) continue;
                    BlockPos p = new BlockPos((cx << 4) + x, y0 + y, (cz << 4) + z);
                    if (!p.closerThan(c, FAR)) continue;
                    Kind.At at = Kind.at(l, p);
                    if (at != null && seen.add(at.pos())) all.add(at);
                }
            }
        }
        all.sort(Comparator.comparingDouble(a -> a.pos().distSqr(c)));
        return all;
    }

    /** @return how many are new */
    static int link(ServerPlayer p, Plant plant, BlockPos c) {
        ServerLevel l = p.serverLevel();
        int n = 0;
        for (Kind.At a : find(l, c)) {
            if (Dcs.of(p.server).plants.values().stream().anyMatch(x -> x.deviceAt(l.dimension(), a.pos()) != null) || !l.mayInteract(p, a.pos())) continue;
            if (plant.link(plant.freeTag(a.prefix()), a.kind(), l.dimension(), a.pos(), p.getGameProfile().getName()) == null) n++;
        }
        return n;
    }

    private Nearby() {}
}
