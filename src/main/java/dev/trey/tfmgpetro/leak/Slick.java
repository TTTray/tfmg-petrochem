package dev.trey.tfmgpetro.leak;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;

/** Cached quads for the liquid surface. Only the rim needs smaller faces. */
public final class Slick {
    public static final int STRIDE = 7; // relative xyz, sprite uv, shade and opacity
    private static final int[] X = {0, 0, 1, 1}, Z = {0, 1, 1, 0};

    public static float[] mesh(Cells cells, int count, BlockPos origin) {
        LongOpenHashSet wet = new LongOpenHashSet(count);
        for (int i = 0; i < count; i++) wet.add(cells.at.getLong(i));
        FloatArrayList vertices = new FloatArrayList(count * 4 * STRIDE);
        for (int i = 0; i < count; i++) {
            BlockPos p = BlockPos.of(cells.at.getLong(i));
            int dry = 0;
            for (int k = 0; k < 9; k++) if (!wet.contains(p.offset(k % 3 - 1, 0, k / 3 - 1).asLong())) dry |= 1 << k;
            int steps = dry == 0 ? 1 : 3;
            for (int a = 0; a < steps; a++) for (int b = 0; b < steps; b++) for (int v = 0; v < 4; v++) {
                float u = (a + X[v]) / (float) steps, w = (b + Z[v]) / (float) steps;
                float x = p.getX() - origin.getX() + u, z = p.getZ() - origin.getZ() + w;
                // Distance to the closest uncovered square, including inside corners and steps.
                double edge = 1;
                for (int k = 0; k < 9; k++) if ((dry & 1 << k) != 0) {
                    double dx = Math.max(0, Math.abs(u + 0.5 - k % 3) - 0.5);
                    double dz = Math.max(0, Math.abs(w + 0.5 - k / 3) - 0.5);
                    edge = Math.min(edge, Math.sqrt(dx * dx + dz * dz));
                }
                double ripple = Math.sin(3.2 * x + z) * Math.sin(2.4 * z - x);
                float depth = (float) Math.clamp(edge * (1.65 + ripple * 0.85) - 0.12, 0, 1);
                float sheen = (float) Math.pow(Math.max(0, Math.sin(0.8 * x + 1.7 * z + ripple * 0.5)), 6);
                vertices.add(x);
                vertices.add(p.getY() - origin.getY());
                vertices.add(z);
                // Continuous coordinates across the whole puddle, inset from the atlas seams.
                vertices.add(0.5F + 0.46F * (float) Math.sin(0.51 * x + 0.13 * z));
                vertices.add(0.5F + 0.46F * (float) Math.sin(0.43 * z - 0.16 * x));
                vertices.add(0.98F - 0.14F * depth + 0.16F * sheen);
                vertices.add(depth * (0.96F - 0.07F * sheen));
            }
        }
        return vertices.toFloatArray();
    }

    private Slick() {}
}
