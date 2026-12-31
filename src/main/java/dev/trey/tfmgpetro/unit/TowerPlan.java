package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.mixin.TowerLayoutAccess;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** A build starting on ring 2, then clicking each new tray to place the next. */
public record TowerPlan(int rings, List<Integer> trays, List<Outlet> outlets) {
    public record Outlet(int ring, int product) {}
    public record Kit(int bases, int shells, int hatches, int inside, int heads, int outputs, int returned) {}

    public static TowerPlan of(UnitKind k, Job job) {
        int outputs = job.out().size();
        int layers = k == UnitKind.COLUMN ? Math.max(k.layers(), Math.max(outputs - 2, (job.blocks() + 2) / 3)) : k.layers();
        int rings = layers * 3 + 2;
        // No world, index entry or scan. Only the fields used by the placement calculation.
        TowerLayoutAccess tower = (TowerLayoutAccess) new TowerBlockEntity(BlockPos.ZERO, Units.of(k).block().get().defaultBlockState());
        tower.tfmgpetro$rings(rings);
        for (int i = 0; i < layers; i++) tower.tfmgpetro$trays().set(2 + i * 3);
        List<Outlet> taps = new ArrayList<>();
        for (int i = 0; i < outputs; i++) taps.add(new Outlet(tower.tfmgpetro$spot(i, outputs), tower.tfmgpetro$nth(i, outputs)));
        return new TowerPlan(rings, tower.tfmgpetro$trays().stream().boxed().toList(), List.copyOf(taps));
    }

    /** Bring whole rings. Installing hatches and wall outlets gives those shells back. */
    public Kit kit(int n) {
        int side = (int) outlets.stream().filter(o -> o.ring <= rings).count();
        return new Kit(n * n, Round.ring(n).size() * rings, 2, (n - 2) * (n - 2) * trays.size(), 1, outlets.size(), side + 2);
    }

    /** The tray at a side outlet belongs to the interval below it. */
    public int between(int lower, int upper) {
        int count = 0;
        for (int ring : trays) if (ring > lower && ring <= upper) count++;
        return count;
    }
}
