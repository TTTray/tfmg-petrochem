package dev.trey.tfmgpetro.leak;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Client animation for one leak. A sync can change the targets, never the current heights or phases. */
public final class Flames {
    public static final class Flame {
        public final Vec3 at;
        @Nullable public final Direction out;
        public final int seed;
        private float before, height, target;

        private Flame(Vec3 at, @Nullable Direction out) {
            this.at = at;
            this.out = out;
            seed = Math.floorMod(at.hashCode() ^ (at.hashCode() >>> 16), 997);
        }
        public float height(float partial) { return before + partial * (height - before); }
    }

    public final List<Flame> all = new ArrayList<>();

    /** Cheap easing between changes, including the last few ticks after the leak is gone. */
    public void tick() {
        all.removeIf(f -> {
            f.before = f.height;
            f.height += Math.clamp(f.target - f.height, -0.35F, 0.35F);
            return f.before == 0 && f.height == 0;
        });
    }

    private record Anchor(Vec3 at, @Nullable Direction out) {}
    private Flame anchor(Map<Anchor, Flame> anchors, Vec3 at, @Nullable Direction out) {
        return anchors.computeIfAbsent(new Anchor(at, out), key -> {
            Flame f = new Flame(at, out);
            all.add(f);
            return f;
        });
    }

    /** Keep the old feet wherever there is still fuel. Fill gaps only when the footprint changes. */
    public void update(Cells cells, int count, boolean burns, boolean low, List<Spill.Jet> jets) {
        if (all.isEmpty() && !burns && jets.stream().noneMatch(Spill.Jet::burns)) return;
        Map<Anchor, Flame> anchors = new HashMap<>();
        for (Flame f : all) {
            f.target = 0;
            anchors.put(new Anchor(f.at, f.out), f);
        }
        for (Spill.Jet j : jets) if (j.burns()) anchor(anchors, j.at(), j.out()).target = (j.wide() > 0.2F ? 3 : 2) + j.range() * 0.8F;
        if (!burns || count == 0) return;
        int want = (int) Math.clamp(Math.sqrt(count) * (low ? 0.6 : 1.5), 1, low ? 6 : 18);
        float tall = (float) Math.min(7, 1.8 + Math.sqrt(count) * 0.35);
        int kept = 0;
        for (Flame f : all) if (f.out == null && kept < want) {
            int i = cells.at.indexOf(BlockPos.containing(f.at).asLong());
            if (i < 0 || i >= count) continue;
            f.target = tall * scale(f);
            kept++;
        }
        if (kept == want) return;
        // Farthest uncovered cell. Keep one distance per cell, even on the first frame after a blast.
        double[] gap = new double[count];
        java.util.Arrays.fill(gap, Double.MAX_VALUE);
        for (Flame f : all) if (f.out == null && f.target > 0) cover(cells, gap, f.at);
        for (; kept < want; kept++) {
            int best = 0;
            for (int i = 1; i < count; i++) if (gap[i] > gap[best]) best = i;
            Flame f = anchor(anchors, BlockPos.of(cells.at.getLong(best)).getBottomCenter(), null);
            f.target = tall * scale(f);
            cover(cells, gap, f.at);
        }
    }

    private static float scale(Flame f) { return 0.8F + (f.seed % 36) * 0.01F; }
    private static void cover(Cells cells, double[] gap, Vec3 at) {
        for (int i = 0; i < gap.length; i++) {
            long p = cells.at.getLong(i);
            double dx = BlockPos.getX(p) + 0.5 - at.x, dz = BlockPos.getZ(p) + 0.5 - at.z;
            gap[i] = Math.min(gap[i], dx * dx + dz * dz);
        }
    }
}
