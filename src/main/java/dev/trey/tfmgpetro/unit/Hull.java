package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The real shape of every machine, block by block in steps of four pixels, so one can walk on it, in it and around its parts. Made by tools/shapes.py. */
final class Hull {
    private static final Map<UnitKind, Map<String, long[]>> ALL = new EnumMap<>(UnitKind.class);
    /** Shapes that were asked for, by what is in the block and which way the machine looks. */
    private static final Map<Long, VoxelShape>[] MADE = maps();
    @SuppressWarnings("unchecked") private static Map<Long, VoxelShape>[] maps() { Map<Long, VoxelShape>[] m = new Map[4]; for (int i = 0; i < 4; i++) m[i] = new ConcurrentHashMap<>(); return m; }
    static {
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(Hull.class.getResourceAsStream("/tfmgpetro_shapes.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            for (var e : com.google.gson.JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                Map<String, long[]> m = new java.util.HashMap<>();
                for (var x : e.getValue().getAsJsonObject().entrySet()) {
                    var a = x.getValue().getAsJsonArray();
                    long[] l = new long[a.size()];
                    for (int i = 0; i < l.length; i++) l[i] = Long.parseUnsignedLong(a.get(i).getAsString(), 16);
                    m.put(x.getKey(), l);
                }
                ALL.put(UnitKind.valueOf(e.getKey()), m);
            }
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    /** A flange, a socket or a shaft: something to click on at that side, seen from the front. */
    private static long pad(UnitPort.Face f) {
        long l = 0;
        for (int a = 0; a < 4; a++) for (int b = 0; b < 4; b++) l |= switch (f) {
            case LEFT -> bit(0, a, b);
            case RIGHT -> bit(3, a, b);
            case FRONT -> bit(a, b, 3);
            case BEHIND -> bit(a, b, 0);
            case TOP -> bit(a, 3, b);
        };
        return l;
    }
    private static long bit(int x, int y, int z) { return 1L << (x + y * 4 + z * 16); }

    /** @param p a block of a finished machine */
    static VoxelShape of(UnitBlockEntity u, BlockPos p) {
        int[] at = u.inside(p); // right, up, back
        UnitKind k = u.kind;
        Map<String, long[]> m = ALL.get(k);
        if (m == null) return Shapes.block();
        int n = u.sections(), r = at[0], w = k.section == null ? 1 : n;
        if (r < 0 || at[1] < 0 || at[2] < 0 || r >= k.wide * w || at[1] >= k.high || at[2] >= k.deep) return Shapes.block(); // still being built
        int i = (at[1] * k.deep + at[2]) * k.wide + r % k.wide;
        long l = m.get("all")[i];
        if (k.section != null) {
            if (r < k.wide) l |= m.get("left")[i];
            if (r >= k.wide * (n - 1)) l |= m.get("right")[i];
        }
        if (u.door() == 3) { // open: through the wall, and what lies behind it
            Site.Way d = Site.way(k);
            boolean back = d.face() == UnitPort.Face.BEHIND;
            if (r == d.r() && at[1] >= d.u() && at[1] < d.u() + d.tall() && at[2] == (back ? k.deep - 1 : 0)) l = at[1] == d.u() ? l & 0x000F_000F_000F_000FL : 0;
            else if (k == UnitKind.COOLING && r == d.r() && at[1] == d.tall() && at[2] == k.deep - 1) l &= ~0x000F_000F_000F_000FL; // one goes in on a sill, so there has to be some room over the head
        } else if (u.isDoor(p)) l |= pad(Site.way(k).face());
        for (UnitPort x : u.ports()) if (x.r() == r && x.u() == at[1] && x.b() == at[2]) l |= pad(x.face());
        if (p.equals(u.getBlockPos())) l = k == UnitKind.ELECTROLYZER ? l & 0x000F_FFFF_FFFF_FFFFL : l | pad(UnitPort.Face.FRONT); // that one has no shaft but terminals, with small boxes of their own: Wiring.unit
        if (u instanceof ElectricBlockEntity e) l |= e.pads(p) != null ? pad(e.pads(p)) : 0;
        return shape(l, u.facing());
    }

    /** To click on: an open door can be shut again anywhere in its frame, though one walks through it. */
    static VoxelShape touch(UnitBlockEntity u, BlockPos p) {
        VoxelShape s = of(u, p);
        return u.door() == 3 && u.isDoor(p) ? Shapes.or(s, shape(pad(Site.way(u.kind).face()), u.facing())) : s;
    }

    private static VoxelShape shape(long l, Direction front) {
        if (l == -1L) return Shapes.block();
        if (l == 0) return Shapes.empty();
        return MADE[front.get2DDataValue()].computeIfAbsent(l, q -> {
            VoxelShape v = Shapes.empty();
            long left = q;
            while (left != 0) { // the largest box from the first corner on, again and again
                int s = Long.numberOfTrailingZeros(left), x = s & 3, y = s >> 2 & 3, z = s >> 4;
                int x1 = x + 1, y1 = y + 1, z1 = z + 1;
                while (x1 < 4 && all(left, x1, x1 + 1, y, y1, z, z1)) x1++;
                while (y1 < 4 && all(left, x, x1, y1, y1 + 1, z, z1)) y1++;
                while (z1 < 4 && all(left, x, x1, y, y1, z1, z1 + 1)) z1++;
                for (int a = x; a < x1; a++) for (int b = y; b < y1; b++) for (int c = z; c < z1; c++) left &= ~bit(a, b, c);
                v = Shapes.or(v, turned(x * 4, y * 4, z * 4, x1 * 4, y1 * 4, z1 * 4, front));
            }
            return v.optimize();
        });
    }
    private static boolean all(long l, int x0, int x1, int y0, int y1, int z0, int z1) {
        for (int a = x0; a < x1; a++) for (int b = y0; b < y1; b++) for (int c = z0; c < z1; c++) if ((l & bit(a, b, c)) == 0) return false;
        return true;
    }
    /** x to the right and z to the front, as if it looked south. */
    private static VoxelShape turned(int x0, int y0, int z0, int x1, int y1, int z1, Direction front) {
        return switch (front) {
            case NORTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case WEST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case EAST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default -> Block.box(x0, y0, z0, x1, y1, z1);
        };
    }

    private Hull() {}
}
