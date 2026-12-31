package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Where the round parts of a tower lie in their blocks. Blocks are counted from the north west corner; tools/tower_models.py draws from the same numbers. */
public final class Round {
    /** Loose blocks are cubes and belong to no tower. */
    public enum Size implements StringRepresentable {
        LOOSE(0), THREE(3), FOUR(4), FIVE(5);
        public final int n;
        Size(int n) { this.n = n; }
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
        static Size of(int n) { return n < 3 ? LOOSE : values()[n - 2]; }
    }

    public static final EnumProperty<Size> SIZE = EnumProperty.create("size", Size.class);
    public static final IntegerProperty X = IntegerProperty.create("x", 0, 4), Z = IntegerProperty.create("z", 0, 4);
    static final double WALL = 3 / 16.0;

    static boolean ring(int n, int x, int z) { return x == 0 || z == 0 || x == n - 1 || z == n - 1; }
    static boolean corner(int n, int x, int z) { return (x == 0 || x == n - 1) && (z == 0 || z == n - 1); }
    /** The slice of the wall with the rungs. No tray closes it, so one can climb past them all. */
    static boolean ladder(int n, int x, int z) { return x == 0 && z == (n - 1) / 2; }
    /** Where a door fits: a flat side, and not behind the rungs. tools/tower_models.py says the same. */
    static boolean door(int n, int x, int z) {
        Direction d = out(n, x, z);
        if (d == null || ladder(n, x, z)) return false;
        int i = d.getAxis() == Direction.Axis.X ? z : x;
        return n == 4 || i == n / 2;
    }
    /** The tray block next to the rungs leaves a bit more room. */
    static boolean notch(int n, int x, int z) { return x == 1 && z == (n - 1) / 2; }
    /** Which way a pipe on this slice points, null at the corners. */
    static Direction out(int n, int x, int z) { return corner(n, x, z) || !ring(n, x, z) ? null : x == 0 ? Direction.WEST : x == n - 1 ? Direction.EAST : z == 0 ? Direction.NORTH : Direction.SOUTH; }
    /** Places in the ring, from the corner on round. */
    static List<int[]> ring(int n) {
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < n - 1; i++) l.add(new int[]{i, 0});
        for (int i = 0; i < n - 1; i++) l.add(new int[]{n - 1, i});
        for (int i = n - 1; i > 0; i--) l.add(new int[]{i, n - 1});
        for (int i = n - 1; i > 0; i--) l.add(new int[]{0, i});
        return l;
    }
    /** From the middle of a tower to its flat sides. It has eight. */
    public static double flat(int n) { return n / 2.0 - 5 / 32.0; }
    /** How far out a point is, measured to the flat sides. */
    static double out(double x, double z) { x = Math.abs(x); z = Math.abs(z); return Math.max(Math.max(x, z), (x + z) / Math.sqrt(2)); }

    private static final Map<String, VoxelShape> SHAPES = new ConcurrentHashMap<>();
    /** Not computeIfAbsent: one shape asks for another, and the map refuses that now and then ("Recursive update"), which ended the game while loading. */
    private static VoxelShape kept(String key, java.util.function.Function<String, VoxelShape> make) {
        VoxelShape s = SHAPES.get(key);
        if (s == null) { s = make.apply(key); VoxelShape first = SHAPES.putIfAbsent(key, s); if (first != null) s = first; }
        return s;
    }

    /** What is between two distances from the middle, in steps of a pixel. A ring block may reach out of its place, as far as over in pixels. */
    private static VoxelShape band(int n, int x, int z, double from, double to, double y0, double y1, int over) {
        VoxelShape s = Shapes.empty();
        int x0 = x == 0 ? -over : 0, x1 = x == n - 1 ? 16 + over : 16, z0 = z == 0 ? -over : 0, z1 = z == n - 1 ? 16 + over : 16;
        for (int i = x0; i < x1; i++) {
            int start = Integer.MIN_VALUE;
            for (int k = z0; k <= z1; k++) {
                double d = out(x + (i + 0.5) / 16 - n / 2.0, z + (k + 0.5) / 16 - n / 2.0);
                boolean in = k < z1 && d >= from && d <= to;
                if (in && start == Integer.MIN_VALUE) start = k;
                if (!in && start != Integer.MIN_VALUE) { s = Shapes.joinUnoptimized(s, Shapes.box(i / 16.0, y0 / 16, start / 16.0, (i + 1) / 16.0, y1 / 16, k / 16.0), BooleanOp.OR); start = Integer.MIN_VALUE; }
            }
        }
        return s.optimize();
    }
    private static VoxelShape band(int n, int x, int z, double from, double to, double y0, double y1) { return band(n, x, z, from, to, y0, y1, 0); }

    /** @param walk 1 a walkway around it, 2 one that goes out a block and a block to each side, round a pipe or a pump */
    static VoxelShape wall(int n, int x, int z, boolean tray, int walk) {
        return kept("w" + n + x + z + tray + walk, k -> {
            VoxelShape w = band(n, x, z, flat(n) - WALL, flat(n) + 0.01, 0, 16);
            if (tray && !ladder(n, x, z)) w = Shapes.or(w, band(n, x, z, 0, flat(n) - WALL, 0, 3));
            if (walk == 0 || ladder(n, x, z)) return w; // at the rungs see TowerBlock.Shell
            w = Shapes.or(w, band(n, x, z, flat(n), flat(n) + 9 / 16.0, 4, 5.5, 8)); // not ledge(): the map does not stand being asked from inside itself
            Direction out = walk == 2 ? out(n, x, z) : null;
            if (out == null) return w;
            double deep = out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 32 : -16, face = out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 13.5 : 2.5;
            return Shapes.or(w, out.getAxis() == Direction.Axis.X ? Block.box(Math.min(deep, face), 4, -16, Math.max(deep, face), 5.5, 32) : Block.box(-16, 4, Math.min(deep, face), 32, 5.5, Math.max(deep, face)));
        });
    }
    /** The floor of the walkway in this block. */
    static VoxelShape ledge(int n, int x, int z) { return kept("l" + n + x + z, k -> band(n, x, z, flat(n), flat(n) + 9 / 16.0, 4, 5.5, 8)); }
    static VoxelShape rim(int n, int x, int z, boolean tray) { return !tray || ladder(n, x, z) ? Shapes.empty() : kept("r" + n + x + z, k -> band(n, x, z, 0, flat(n) - WALL, 0, 3)); }
    static VoxelShape base(int n, int x, int z) { return ring(n, x, z) ? kept("b" + n + x + z, k -> Shapes.or(Block.box(ladder(n, x, z) ? 2 : 0, 0, 0, 16, 4, 16), band(n, x, z, 0, flat(n) + 0.02, 4, 16))) : Shapes.block(); }
    static VoxelShape head(int n, int x, int z) {
        return kept("h" + n + x + z, k -> {
            double r = flat(n);
            VoxelShape s = Shapes.or(band(n, x, z, 0, r, 0, 4), band(n, x, z, 0, r * 0.9, 4, 8), band(n, x, z, 0, r * 0.7, 8, 10), band(n, x, z, 0, r * 0.45, 10, 13));
            return x == n / 2 && z == n / 2 ? Shapes.or(s, Block.box(2, 10, 2, 14, 16, 14)) : s;
        });
    }

    private Round() {}
}
