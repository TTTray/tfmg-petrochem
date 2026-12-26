package dev.trey.tfmgpetro.well;

import dev.trey.tfmgpetro.Config;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * What lies under a place, worked out from the seed of the world. Nothing of it is a block, so old land has it too.
 * @param oil how rich, 0 to 100  @param gas the same  @param tight shale: gives nothing until it is fracked
 */
public record Field(int oil, int gas, boolean tight) {
    static final Field NONE = new Field(0, 0, false);

    static Field at(ServerLevel l, int x, int z) { return l.dimension() == Level.OVERWORLD ? at(l.getSeed(), x, z) : NONE; }

    static Field at(long seed, int x, int z) {
        double s = Config.fieldSize();
        double oil = noise(seed, 1, x / s, z / s), gas = noise(seed, 2, x / s, z / s), shale = noise(seed, 3, x / s / 2.5, z / s / 2.5);
        int o = rich(oil, 0.60), g = rich(gas, 0.58);
        if (o > 0 || g > 0) return new Field(o, g, false);
        if (shale < 0.50) return NONE;
        // Shale is wide and has something nearly everywhere, mostly gas.
        double how = noise(seed, 4, x / s, z / s);
        return new Field(oil > 0.5 ? (int) (30 + 50 * how) : 0, (int) (35 + 65 * how), true);
    }

    private static int rich(double n, double from) { return n <= from ? 0 : (int) Math.clamp(25 + 75 * (n - from) / 0.2, 25, 100); }

    /** 0 to 1, smooth, two octaves. */
    private static double noise(long seed, int kind, double x, double z) { return Math.clamp((wave(seed, kind, x, z) * 0.75 + wave(seed, kind + 16, x * 2.7, z * 2.7) * 0.25 - 0.5) * 1.35 + 0.5, 0, 1); }

    private static double wave(long seed, int kind, double x, double z) {
        long x0 = (long) Math.floor(x), z0 = (long) Math.floor(z);
        double u = ease(x - x0), v = ease(z - z0);
        double a = dot(seed, kind, x0, z0), b = dot(seed, kind, x0 + 1, z0), c = dot(seed, kind, x0, z0 + 1), d = dot(seed, kind, x0 + 1, z0 + 1);
        return (a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v;
    }

    private static double ease(double t) { return t * t * (3 - 2 * t); }

    private static double dot(long seed, int kind, long x, long z) {
        long h = seed ^ kind * 0x9E3779B97F4A7C15L ^ x * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 27) * 0x94D049BB133111EBL;
        return ((h ^ h >>> 31) >>> 11) / (double) (1L << 53);
    }

    boolean empty() { return oil == 0 && gas == 0; }
    int pack() { return oil | gas << 8 | (tight ? 1 << 16 : 0); }
    static Field unpack(int n) { return new Field(n & 255, n >> 8 & 255, (n >> 16 & 1) != 0); }
}
