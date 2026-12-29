package dev.trey.tfmgpetro.fire;

import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Everything that burns right now. As long as the list is empty nothing that fights fires does any work. */
public final class Fires {
    /** A tank, a unit or what ran out of one. */
    public interface Burning {
        AABB hot();
        boolean burning();
        void putOut();
    }

    private static final class Fight { double got; long wetUntil; }
    private static final Map<Level, Map<Burning, Fight>> ALL = new WeakHashMap<>();
    /** Foam does as much as so many times the water. */
    static final int FOAM = 4;

    private static Map<Burning, Fight> of(Level l) { return ALL.getOrDefault(l, Map.of()); }

    /** Said by whatever burns for as long as it does, so the list is right again after loading. */
    public static void keep(Level l, Burning b) { ALL.computeIfAbsent(l, x -> new IdentityHashMap<>()).computeIfAbsent(b, x -> new Fight()); }

    /** A new fire: what was poured on the last one does not count. */
    public static void start(Level l, Burning b) { ALL.computeIfAbsent(l, x -> new IdentityHashMap<>()).put(b, new Fight()); }

    public static void forget(Level l) { ALL.remove(l); }

    public static boolean any(Level l) {
        Map<Burning, Fight> m = of(l);
        if (m.isEmpty()) return false;
        m.keySet().removeIf(b -> !b.burning());
        return !m.isEmpty();
    }

    /** While water or foam comes down on it a fire neither goes off nor spreads. */
    public static boolean wet(Level l, Burning b) { Fight f = of(l).get(b); return f != null && l.getGameTime() < f.wetUntil; }

    /** mB of water it takes: more for a large roof. */
    public static double need(Burning b) { AABB a = b.hot(); return 4000 + a.getXsize() * a.getZsize() * 150; }

    /** @return whether it is out now */
    public static boolean hose(Level l, Burning b, int mb, boolean foam) {
        Fight f = of(l).get(b);
        if (f == null) return false;
        f.wetUntil = l.getGameTime() + 40;
        f.got += mb * (foam ? FOAM : 1);
        if (f.got < need(b)) return false;
        of(l).remove(b);
        b.putOut();
        return true;
    }

    @Nullable
    public static Burning nearest(Level l, Vec3 from, double range) {
        if (!any(l)) return null;
        Burning best = null;
        double d = range * range;
        for (Burning b : of(l).keySet()) {
            double x = b.hot().distanceToSqr(from);
            if (x <= d) { d = x; best = b; }
        }
        return best;
    }

    @Nullable
    static Burning at(Level l, Vec3 p) {
        if (any(l)) for (Burning b : of(l).keySet()) if (b.hot().inflate(0.6).expandTowards(0, 2, 0).contains(p)) return b;
        return null;
    }

    /** A fire that nobody fights goes over to what stands close by. */
    public static void spread(ServerLevel l, Burning from) {
        if (Config.firesSpread() && !wet(l, from)) igniteIn(l, from.hot().inflate(4, 2, 4), from);
    }

    public static int igniteIn(ServerLevel l, AABB box, @Nullable Burning not) {
        return dev.trey.tfmgpetro.tank.TankRemote.igniteIn(l, box, not) + dev.trey.tfmgpetro.unit.UnitFire.igniteIn(l, box, not) + dev.trey.tfmgpetro.leak.Leaks.igniteIn(l, box, not);
    }

    /** Puts out burning blocks around a place. */
    static int douse(ServerLevel l, BlockPos at, int r) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -1, -r), at.offset(r, 1, r))) if (l.isLoaded(p) && l.getBlockState(p).getBlock() instanceof BaseFireBlock) { l.removeBlock(p, false); n++; }
        return n;
    }

    private Fires() {}
}
