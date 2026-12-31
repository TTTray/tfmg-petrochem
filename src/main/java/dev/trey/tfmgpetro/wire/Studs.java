package dev.trey.tfmgpetro.wire;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import org.patryk3211.powergrid.electricity.base.IDecoratedTerminal;
import org.patryk3211.powergrid.electricity.base.TerminalBoundingBox;

/** Where wires are hooked on. Given as it stands when the front looks south, in pixels; tools/create_look.py draws them at the same places. */
record Studs(TerminalBoundingBox[][] all) {
    /** The motors' and the pylon's are in tools/plant_models.py; the bigger motors have theirs one block back, the large one on its roof. */
    static final Studs SMALL_MOTOR = top(5.9, 10.1, 8.2, 14, 17.2), MEDIUM_MOTOR = top(5.5, 10.5, 11, 14, 17.5), LARGE_MOTOR = top(1.6, 14.4, 11, 14, 15), BIG_MOTOR = of(new double[]{2.2, 6.6, 12.5, 5.8, 10.2, 17.6}, new double[]{10.2, 6.6, 12.5, 13.8, 10.2, 17.6}), HIGH_MOTOR = of(new double[]{-0.9, 13, 8.5, 4.1, 19.5, 13.5}, new double[]{11.9, 13, 8.5, 16.9, 19.5, 13.5}),
            BATTERY = top(4.6, 11.4, 8, 16, 16.8), POST = top(4.3, 11.7, 8, 5, 7), PYLON = top(4.6, 11.4, 8, 16, 17.4), TERMINAL = top(4.6, 11.4, 8, 14, 15.4), UNIT = of(new double[]{3.6, 6.6, 11.9, 6.4, 9.4, 15}, new double[]{9.6, 6.6, 11.9, 12.4, 9.4, 15}),
            // Transformers, seen from the foundation: the two big insulators on top (the high side), then two screws low on the box in front. tools/power_models.py draws them there.
            TRANSFORMER = transformer(9.68, 44, -5, 14.8), BIG_TRANSFORMER = transformer(16.13, 61, -16, 14.8), LINE_TRANSFORMER = transformer(14.78, 58.5, -37.3, 2.8);

    /** @param x how far the top ones are from the middle  @param y their foot  @param z their place  @param front that of the low ones */
    private static Studs transformer(double x, double y, double z, double front) {
        return of(top(8 - x, y, z), top(8 + x, y, z), low(4, front), low(12, front));
    }
    private static double[] top(double x, double y, double z) { return new double[]{x - 1.8, y, z - 1.8, x + 1.8, y + 2.8, z + 1.8}; }
    private static double[] low(double x, double z) { return new double[]{x - 1.5, 6.5, z - 1.3, x + 1.5, 9.5, z + 1.5}; }

    /** On top of a face at this height, wires at the tip. */
    private static Studs top(double plus, double minus, double z, double face, double tip) {
        double from = face - 0.5, to = Math.max(tip, face + 1);
        return of(new double[]{plus - 1.5, from, z - 1.5, plus + 1.5, to, z + 1.5}, new double[]{minus - 1.5, from, z - 1.5, minus + 1.5, to, z + 1.5});
    }

    /** Plus and minus in turn. */
    static Studs of(double[]... boxes) {
        TerminalBoundingBox[][] all = new TerminalBoundingBox[4][boxes.length];
        for (int i = 0; i < boxes.length; i++) {
            double[] b = boxes[i];
            TerminalBoundingBox t = new TerminalBoundingBox(i % 2 == 0 ? IDecoratedTerminal.POSITIVE : IDecoratedTerminal.NEGATIVE, b[0], b[1], b[2], b[3], b[4], b[5], 0.9).withColor(i % 2 == 0 ? IDecoratedTerminal.RED : IDecoratedTerminal.BLUE);
            for (Rotation r : Rotation.values()) all[r.ordinal()][i] = t.rotateAroundY(r);
        }
        return new Studs(all);
    }

    private record Key(net.minecraft.world.level.block.state.BlockState state, TerminalBoundingBox[][] studs) {}
    private static final java.util.Map<Key, net.minecraft.world.phys.shapes.VoxelShape> SHAPES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The shape of a machine with its terminals, so that looking at one is enough to click it. One walks through them as before. */
    net.minecraft.world.phys.shapes.VoxelShape on(net.minecraft.world.phys.shapes.VoxelShape machine, net.minecraft.world.level.block.state.BlockState s, Direction front) {
        return SHAPES.computeIfAbsent(new Key(s, all), k -> {
            var whole = machine;
            for (int i = 0; at(front, i) != null; i++) whole = net.minecraft.world.phys.shapes.Shapes.or(whole, at(front, i).getShape());
            return whole.optimize();
        });
    }

    /** South, west, north, east count from 0, as do the quarter turns. */
    TerminalBoundingBox at(Direction front, int i) { return i < 0 || i >= all[0].length ? null : all[front.get2DDataValue()][i]; }
}
