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
    static double dome(int n) { return n == 3 ? 0.8 : n == 4 ? 0.9 : 0.95; }

    private static final Map<String, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    /** What is between two distances from the middle, in steps of a pixel. */
    private static VoxelShape band(int n, int x, int z, double from, double to, double y0, double y1) {
        VoxelShape s = Shapes.empty();
        for (int i = 0; i < 16; i++) {
            int start = -1;
            for (int k = 0; k <= 16; k++) {
                double d = Math.hypot(x + (i + 0.5) / 16 - n / 2.0, z + (k + 0.5) / 16 - n / 2.0);
                boolean in = k < 16 && d >= from && d <= to;
                if (in && start < 0) start = k;
                if (!in && start >= 0) { s = Shapes.joinUnoptimized(s, Block.box(i, y0, start, i + 1, y1, k), BooleanOp.OR); start = -1; }
            }
        }
        return s.optimize();
    }

    static VoxelShape wall(int n, int x, int z, boolean tray) {
        return SHAPES.computeIfAbsent("w" + n + x + z + tray, k -> {
            VoxelShape w = band(n, x, z, n / 2.0 - WALL, n / 2.0 + 0.05, 0, 16);
            return tray && !ladder(n, x, z) ? Shapes.or(w, band(n, x, z, 0, n / 2.0 - WALL, 0, 3)) : w;
        });
    }
    static VoxelShape rim(int n, int x, int z, boolean tray) { return !tray || ladder(n, x, z) ? Shapes.empty() : SHAPES.computeIfAbsent("r" + n + x + z, k -> band(n, x, z, 0, n / 2.0 - WALL, 0, 3)); }
    static VoxelShape base(int n, int x, int z) { return ring(n, x, z) ? SHAPES.computeIfAbsent("b" + n + x + z, k -> band(n, x, z, 0, n / 2.0 + 0.05, 0, 16)) : Shapes.block(); }
    static VoxelShape head(int n, int x, int z) {
        return SHAPES.computeIfAbsent("h" + n + x + z, k -> {
            VoxelShape s = Shapes.empty();
            double r = n / 2.0, low = 0.22;
            for (int i = 1; i <= 4; i++) { // four steps up
                double at = r * Math.sqrt(1 - Math.pow((i - 1) / 4.0, 2)), top = low + (dome(n) - low) * i / 4;
                s = Shapes.or(s, band(n, x, z, 0, at, 0, top * 16));
            }
            return x == n / 2 && z == n / 2 ? Shapes.or(s, Block.box(2, 13, 2, 14, 16, 14)) : s;
        });
    }

    private Round() {}
}
