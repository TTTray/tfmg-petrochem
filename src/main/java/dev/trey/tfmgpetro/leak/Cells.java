package dev.trey.tfmgpetro.leak;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.PriorityQueue;

/** The blocks of ground a puddle covers, nearest first. Worked out alike by server and client, so only its size has to be sent. */
public final class Cells {
    private record Node(int x, int y, int z, double far) {}
    /** Covered blocks, and blocks at its edge that kept it from spreading: a wall, a campfire. */
    public final LongArrayList at = new LongArrayList(), edge = new LongArrayList();
    public final LongOpenHashSet set = new LongOpenHashSet();
    /** How far from where it runs in the last of them is. */
    public double reach;

    /** @param wild after an explosion there is so much of it that it also fills holes and gets over a step */
    public static Cells of(Level l, long[] from, int count, boolean wild) {
        Cells c = new Cells();
        PriorityQueue<Node> next = new PriorityQueue<>((a, b) -> Double.compare(a.far, b.far));
        LongOpenHashSet seen = new LongOpenHashSet();
        for (long s : from) if (seen.add(column(BlockPos.getX(s), BlockPos.getZ(s)))) next.add(new Node(BlockPos.getX(s), BlockPos.getY(s), BlockPos.getZ(s), 0));
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        while (!next.isEmpty() && c.at.size() < count) {
            Node n = next.poll();
            if (n.far == 0 && (!l.hasChunk(n.x >> 4, n.z >> 4) || !ground(l, p.set(n.x, n.y, n.z)))) continue;
            long here = BlockPos.asLong(n.x, n.y, n.z);
            c.at.add(here);
            c.set.add(here);
            c.reach = Math.max(c.reach, far(from, n.x, n.z));
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = n.x + d.getStepX(), z = n.z + d.getStepZ();
                if (seen.contains(column(x, z)) || !l.hasChunk(x >> 4, z >> 4)) continue;
                int y = n.y;
                if (!open(l, p.set(x, y, z))) {
                    if (!wild || !ground(l, p.set(x, y + 1, z))) { c.edge.add(BlockPos.asLong(x, y, z)); continue; }
                    y++;
                } else for (int k = 0; k < 4 && !ground(l, p.set(x, y, z)); k++) y--;
                if (!ground(l, p.set(x, y, z))) continue; // over an edge and gone
                seen.add(column(x, z));
                next.add(new Node(x, y, z, Math.max(0.01, far(from, x, z) + Math.abs(y - n.y) * 1.5)));
            }
        }
        return c;
    }

    private static long column(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }
    /** To the nearest place where it runs in. */
    public static double far(long[] from, double x, double z) {
        double d = Double.MAX_VALUE;
        for (long s : from) d = Math.min(d, Math.hypot(BlockPos.getX(s) - x, BlockPos.getZ(s) - z));
        return d;
    }
    static boolean open(Level l, BlockPos p) { return l.getBlockState(p).getCollisionShape(l, p).isEmpty(); }
    /** Something to lie on, or water to swim on, with room above. */
    static boolean ground(Level l, BlockPos p) {
        if (!open(l, p)) return false;
        BlockPos q = p.below();
        BlockState s = l.getBlockState(q);
        return s.isFaceSturdy(l, q, Direction.UP) || s.getFluidState().is(FluidTags.WATER) && l.getFluidState(p).isEmpty();
    }
    /** Straight down to the first ground, null if there is none within 24 blocks. */
    @javax.annotation.Nullable
    static BlockPos below(Level l, BlockPos p) {
        for (int i = 0; i < 24; i++, p = p.below()) { if (!l.isLoaded(p) || !open(l, p)) return null; if (ground(l, p)) return p; }
        return null;
    }
    private Cells() {}
}
