package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/** Which unit a block belongs to, by chunk section. The blocks of a unit know nothing themselves. */
final class UnitIndex {
    private static final Map<Level, UnitIndex> LEVELS = new WeakHashMap<>();
    private final Map<Long, UnitBlockEntity[]> sections = new ConcurrentHashMap<>();
    final PartChecks checks = new PartChecks();
    final Set<UnitBlockEntity> all = ConcurrentHashMap.newKeySet();

    static UnitIndex of(Level level) { synchronized (LEVELS) { return LEVELS.computeIfAbsent(level, l -> new UnitIndex()); } }
    static void forget(Level level) { synchronized (LEVELS) { LEVELS.remove(level); } }

    @Nullable
    UnitBlockEntity get(BlockPos p) {
        UnitBlockEntity[] here = sections.get(SectionPos.asLong(p));
        if (here != null) for (UnitBlockEntity u : here) if (u.has(p)) return u;
        return null;
    }

    /** After it was placed, loaded or has grown. */
    void put(UnitBlockEntity u) {
        drop(u);
        all.add(u);
        for (long key : u.sectionsTouched()) sections.compute(key, (k, old) -> {
            UnitBlockEntity[] next = old == null ? new UnitBlockEntity[1] : Arrays.copyOf(old, old.length + 1);
            next[next.length - 1] = u;
            return next;
        });
    }

    void drop(UnitBlockEntity u) {
        if (!all.remove(u)) return;
        for (long key : sections.keySet()) sections.computeIfPresent(key, (k, old) -> {
            UnitBlockEntity[] next = Arrays.stream(old).filter(x -> x != u).toArray(UnitBlockEntity[]::new);
            return next.length == 0 ? null : next;
        });
    }

    private UnitIndex() {}
}
