package dev.trey.tfmgpetro.tank;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A solid cuboid of tank blocks: lowest corner plus size. All tank forming is arithmetic on these. */
public record TankBox(int x, int y, int z, int w, int h, int d) {
    public static TankBox cell(BlockPos p) {
        return new TankBox(p.getX(), p.getY(), p.getZ(), 1, 1, 1);
    }

    public BlockPos corner() { return new BlockPos(x, y, z); }
    public int maxX() { return x + w - 1; }
    public int maxY() { return y + h - 1; }
    public int maxZ() { return z + d - 1; }
    public long volume() { return (long) w * h * d; }
    public AABB aabb() { return new AABB(x, y, z, x + w, y + h, z + d); }

    public boolean contains(int px, int py, int pz) {
        return px >= x && px < x + w && py >= y && py < y + h && pz >= z && pz < z + d;
    }

    public boolean contains(BlockPos p) { return contains(p.getX(), p.getY(), p.getZ()); }

    public TankBox bounds(TankBox o) {
        int nx = Math.min(x, o.x), ny = Math.min(y, o.y), nz = Math.min(z, o.z);
        return new TankBox(nx, ny, nz, Math.max(x + w, o.x + o.w) - nx, Math.max(y + h, o.y + o.h) - ny,
                Math.max(z + d, o.z + o.d) - nz);
    }

    /** True if the two share some face area. */
    public boolean touches(TankBox o) {
        int ox = Math.min(x + w, o.x + o.w) - Math.max(x, o.x);
        int oy = Math.min(y + h, o.y + o.h) - Math.max(y, o.y);
        int oz = Math.min(z + d, o.z + o.d) - Math.max(z, o.z);
        return (ox == 0 && oy > 0 && oz > 0) || (oy == 0 && ox > 0 && oz > 0) || (oz == 0 && ox > 0 && oy > 0);
    }

    /** The combined box if the two meet on a whole face, else null. */
    @Nullable
    public TankBox join(TankBox o) {
        if (!touches(o)) return null;
        TankBox b = bounds(o);
        return b.volume() == volume() + o.volume() ? b : null;
    }

    /** Adds the up to six boxes left over when one cell is taken out. */
    public void without(int px, int py, int pz, List<TankBox> out) {
        add(out, x, y, z, w, py - y, d);
        add(out, x, py + 1, z, w, y + h - py - 1, d);
        add(out, x, py, z, w, 1, pz - z);
        add(out, x, py, pz + 1, w, 1, z + d - pz - 1);
        add(out, x, py, pz, px - x, 1, 1);
        add(out, px + 1, py, pz, x + w - px - 1, 1, 1);
    }

    private static void add(List<TankBox> out, int x, int y, int z, int w, int h, int d) {
        if (w > 0 && h > 0 && d > 0) out.add(new TankBox(x, y, z, w, h, d));
    }

    /** The one-block-thick layer just outside this box on the given side. */
    public TankBox layerOutside(Direction side) {
        TankBox in = layerInside(side);
        return new TankBox(in.x + side.getStepX(), in.y + side.getStepY(), in.z + side.getStepZ(), in.w, in.h, in.d);
    }

    /** This box's own outermost layer on the given side. */
    public TankBox layerInside(Direction side) {
        return switch (side) {
            case DOWN -> new TankBox(x, y, z, w, 1, d);
            case UP -> new TankBox(x, maxY(), z, w, 1, d);
            case NORTH -> new TankBox(x, y, z, w, h, 1);
            case SOUTH -> new TankBox(x, y, maxZ(), w, h, 1);
            case WEST -> new TankBox(x, y, z, 1, h, d);
            case EAST -> new TankBox(maxX(), y, z, 1, h, d);
        };
    }

    public Iterable<BlockPos> cells() {
        return BlockPos.betweenClosed(x, y, z, maxX(), maxY(), maxZ());
    }

    /** Blocks between window columns on long sides. */
    private static final int WINDOW_EVERY = 6;
    public static final int NO_WINDOW = 0, WINDOW = 1, WINDOW_LOW = 2, WINDOW_HIGH = 3;

    /**
     * What a column of a side shows, counting along the x or z axis. The middle always has a window, long sides repeat
     * it. On even sides a window sits across two blocks: its low half and its high half.
     */
    public static int window(int size, int along) {
        int low = (size - 1) / 2, high = size / 2;
        int off = Math.floorMod(along - low, WINDOW_EVERY);
        int start = along - off; // low block of the nearest window at or before this one
        if (off > high - low) return NO_WINDOW;
        if (start != low && (start < 2 || start + high - low > size - 3)) return NO_WINDOW;
        return low == high ? WINDOW : off == 0 ? WINDOW_LOW : WINDOW_HIGH;
    }
}
