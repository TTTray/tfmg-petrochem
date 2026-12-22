package dev.trey.tfmgpetro.tank;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Finds the tank a block belongs to, by chunk section. Only controllers have a block entity, so this is how every
 * other tank block (and pipe, comparator, model) reaches its tank. Lookups are safe from chunk render threads.
 */
public final class TankIndex {
    private static final Map<Level, TankIndex> LEVELS = new WeakHashMap<>();
    private final Map<Long, LargeTankBlockEntity[]> sections = new ConcurrentHashMap<>();
    /** Goes up whenever a tank appears, disappears or changes shape. Fluid handlers use it to drop stale lookups. */
    volatile int version;

    public static TankIndex of(Level level) {
        synchronized (LEVELS) {
            return LEVELS.computeIfAbsent(level, l -> new TankIndex());
        }
    }

    /** Must run on level unload: the tanks in the index hold on to the level. */
    public static void forget(Level level) {
        synchronized (LEVELS) {
            LEVELS.remove(level);
        }
    }

    @Nullable
    public LargeTankBlockEntity get(BlockPos p) {
        LargeTankBlockEntity[] here = sections.get(SectionPos.asLong(p));
        if (here != null) for (LargeTankBlockEntity t : here) {
            TankBox b = t.box;
            if (b != null && b.contains(p)) return t;
        }
        return null;
    }

    public Collection<LargeTankBlockEntity> touching(TankBox box) {
        Set<LargeTankBlockEntity> out = new LinkedHashSet<>();
        TankBox grown = new TankBox(box.x() - 1, box.y() - 1, box.z() - 1, box.w() + 2, box.h() + 2, box.d() + 2);
        forSections(grown, key -> {
            LargeTankBlockEntity[] here = sections.get(key);
            if (here != null) for (LargeTankBlockEntity t : here) if (t.box != null && t.box.touches(box)) out.add(t);
        });
        return out;
    }

    public Set<LargeTankBlockEntity> all() {
        Set<LargeTankBlockEntity> out = new LinkedHashSet<>();
        for (LargeTankBlockEntity[] here : sections.values()) out.addAll(Arrays.asList(here));
        return out;
    }

    void add(LargeTankBlockEntity tank, TankBox box) {
        forSections(box, key -> sections.compute(key, (k, old) -> {
            if (old == null) return new LargeTankBlockEntity[]{tank};
            for (LargeTankBlockEntity t : old) if (t == tank) return old;
            LargeTankBlockEntity[] next = Arrays.copyOf(old, old.length + 1);
            next[old.length] = tank;
            return next;
        }));
        version++;
    }

    void remove(LargeTankBlockEntity tank, TankBox box) {
        forSections(box, key -> sections.computeIfPresent(key, (k, old) -> {
            LargeTankBlockEntity[] next = Arrays.stream(old).filter(t -> t != tank).toArray(LargeTankBlockEntity[]::new);
            return next.length == 0 ? null : next;
        }));
        version++;
    }

    private static void forSections(TankBox b, java.util.function.LongConsumer action) {
        for (int sx = b.x() >> 4; sx <= b.maxX() >> 4; sx++)
            for (int sy = b.y() >> 4; sy <= b.maxY() >> 4; sy++)
                for (int sz = b.z() >> 4; sz <= b.maxZ() >> 4; sz++) action.accept(SectionPos.asLong(sx, sy, sz));
    }

    private TankIndex() {}
}
