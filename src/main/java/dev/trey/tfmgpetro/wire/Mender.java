package dev.trey.tfmgpetro.wire;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.patryk3211.powergrid.electricity.wire.WireEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Power Grid 0.6.2 puts its lines together while the chunks of a world come up one by one. Now and then it ends with two halves of one line that
 * pass nothing between them: every wire hangs, and every motor says 0 V until the next restart. Nothing in its circuits tells that from a good
 * line. So when the wires of some chunks have been there for three seconds, they are all taken off and hung up once more: a tick without power.
 * Found by the restart in tools/playtest/whole.py.
 */
public final class Mender {
    private static final int WAIT = 60;
    private static final Map<ServerLevel, Mender> ALL = new WeakHashMap<>();
    private final List<WireEntity> fresh = new ArrayList<>();
    private List<WireEntity> off;
    private int left;
    /** For tests. */
    static int mended;

    private Mender() {}

    public static void listen() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (!e.loadedFromDisk() || !(e.getLevel() instanceof ServerLevel l) || !(e.getEntity() instanceof WireEntity w)) return;
            Mender m = ALL.computeIfAbsent(l, k -> new Mender());
            m.fresh.add(w);
            m.left = WAIT;
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> { if (!ALL.isEmpty() && e.getLevel() instanceof ServerLevel l && ALL.get(l) instanceof Mender m) m.tick(l); });
    }

    private void tick(ServerLevel l) {
        if (off != null) { // a tick later, so that the circuits without them are done
            for (WireEntity w : off) if (!w.isRemoved()) w.makeWire();
            off = null;
        }
        if (fresh.isEmpty() || --left > 0) return;
        fresh.removeIf(w -> w.isRemoved() || w.getWire() == null || !there(w, l));
        if (!fresh.isEmpty()) {
            off = new ArrayList<>(fresh);
            for (WireEntity w : off) w.dropWire();
            mended++;
        }
        fresh.clear();
    }

    private static boolean there(WireEntity w, ServerLevel l) { return w.getEndpoint1() != null && w.getEndpoint2() != null && w.getEndpoint1().isValid(l) && w.getEndpoint2().isValid(l); }
}
