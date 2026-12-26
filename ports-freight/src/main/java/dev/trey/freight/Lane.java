package dev.trey.freight;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/**
 * The way a ship takes: a straight strip of water along the front of the dock, or of sky down to it. Nothing has to be
 * found on the way there, because a ship only exists where it can be seen.
 *
 * @param along the way it comes in, @param in from how far, @param out how far it goes on, 0 if it has to back out
 * @param off middle of the ship in front of the dock, @param y the water, or the floor of the gondola
 */
public record Lane(boolean air, boolean big, Direction front, Direction along, int in, int out, int off, double y) {
    static final int FAR = 40, SEE = 10;

    /** Half the length and half the width of a ship. */
    public static int half(boolean air, boolean big) { return air ? big ? 13 : 7 : big ? 12 : 7; }
    public static int side(boolean air, boolean big) { return air ? big ? 5 : 3 : big ? 3 : 2; }

    /** @param why is told what is in the way */
    static Lane find(Level l, BlockPos dock, Direction front, boolean air, boolean flip, Consumer<String> why) {
        int off0, wy = 0;
        if (air) off0 = 2;
        else {
            // The first open water in front of the dock, up to 8 blocks further down.
            int d = 1, found = -1;
            for (; d <= SEE && found < 0; d++) for (int y = dock.getY(); y >= dock.getY() - 8; y--) {
                BlockPos p = dock.relative(front, d).atY(y);
                if (water(l, p) && !water(l, p.above())) {
                    if (l.getBlockState(p.above()).isAir()) { found = d; wy = y; }
                    break;
                }
                if (!l.getBlockState(p).getCollisionShape(l, p).isEmpty()) break;
            }
            if (found < 0) { why.accept("No open water within " + SEE + " blocks in front of the dock"); return null; }
            off0 = found;
        }
        Direction right = front.getClockWise();
        String last = null;
        for (boolean big : new boolean[]{true, false}) {
            int half = half(air, big), side = side(air, big), off = off0 + side;
            String[] stop = {null};
            int a = reach(l, dock, front, right, air, big, off, side, half, wy, stop), b = reach(l, dock, front, right.getOpposite(), air, big, off, side, half, wy, stop);
            last = stop[0]; // what keeps even the small one out is what counts
            if (Math.min(a, b) < half || Math.max(a, b) < half + 8) continue;
            // It comes from the side with more room, unless that is turned round.
            Direction from = (a >= b) != flip && a >= half + 8 || b < half + 8 ? right : right.getOpposite();
            int in = from == right ? a : b, out = from == right ? b : a;
            return new Lane(air, big, front, from.getOpposite(), in, out >= half + 8 ? out : 0, off, air ? dock.getY() + 1 : wy + 0.89);
        }
        why.accept(last == null ? "Not enough room" : last);
        return null;
    }

    private static boolean water(Level l, BlockPos p) { return l.getFluidState(p).is(FluidTags.WATER); }

    /** How far it is free that way, counted from the dock. */
    private static int reach(Level l, BlockPos dock, Direction front, Direction to, boolean air, boolean big, int off, int side, int half, int wy, String[] stop) {
        for (int s = 0; s <= FAR; s++) for (int w = -side; w <= side; w++) {
            BlockPos p = dock.relative(front, off + w).relative(to, s);
            if (!l.hasChunk(p.getX() >> 4, p.getZ() >> 4)) continue; // nobody sees it there
            int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()), bad = Integer.MIN_VALUE;
            if (air) {
                if (top > dock.getY() + 1 + climb(s, half)) bad = top - 1;
            } else if (!water(l, p.atY(wy))) bad = wy;
            else if (top > wy + 1) for (int y = wy + 1; y <= wy + (big ? 12 : 7) && bad == Integer.MIN_VALUE; y++) if (!l.getBlockState(p.atY(y)).getCollisionShape(l, p.atY(y)).isEmpty()) bad = y;
            if (bad == Integer.MIN_VALUE) continue;
            if (stop[0] == null) stop[0] = (air ? "No open sky: something" : bad == wy ? "No water" : "Something") + (bad == wy && !air ? "" : " is in the way") + " at " + p.getX() + " " + bad + " " + p.getZ();
            return s - 1;
        }
        return FAR;
    }

    /** Airships come down at a slant. */
    static double climb(double s, int half) { return Math.max(0, Math.abs(s) - half) * 0.9; }

    // ---- where the ship is

    /** @param s along the lane from the dock, negative while it comes in  @param alpha it fades in and out at the ends */
    public record Pose(Vec3 at, float yaw, float alpha, double s) {}

    /** @param t 0 to 1 */
    public Pose coming(BlockPos dock, double t) { double e = Math.pow(1 - t, 2.4); return pose(dock, -in * e, (float) Math.min(1, t * 6)); }

    public Pose leaving(BlockPos dock, double t) {
        double e = Math.pow(t, 2.4);
        return pose(dock, out > 0 ? out * e : -in * e, (float) Math.min(1, (1 - t) * 6));
    }

    public Pose pose(BlockPos dock, double s, float alpha) {
        Vec3 v = Vec3.atBottomCenterOf(dock).add(front.getStepX() * off + along.getStepX() * s, 0, front.getStepZ() * off + along.getStepZ() * s);
        return new Pose(new Vec3(v.x, y + (air ? climb(s, half(true, big)) : 0), v.z), along.toYRot(), alpha, s);
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("Air", air);
        t.putBoolean("Big", big);
        t.putInt("Front", front.get2DDataValue());
        t.putInt("Along", along.get2DDataValue());
        t.putInt("In", in);
        t.putInt("Out", out);
        t.putInt("Off", off);
        t.putDouble("Y", y);
        return t;
    }

    static Lane load(CompoundTag t) { return new Lane(t.getBoolean("Air"), t.getBoolean("Big"), Direction.from2DDataValue(t.getInt("Front")), Direction.from2DDataValue(t.getInt("Along")), t.getInt("In"), t.getInt("Out"), t.getInt("Off"), t.getDouble("Y")); }
}
