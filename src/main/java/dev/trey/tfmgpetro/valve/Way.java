package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.fluids.FluidPropagator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * Which way it flows through something with two ends, like a valve. That is up to whoever pushes or draws, never to the way the block lies:
 * it is a piece of pipe. As long as nobody does anything it stays the way it was last.
 */
public final class Way {
    /** 0 is the side it faces, 1 the one behind. */
    private final Push.Side[] own = {new Push.Side(), new Push.Side()};
    /** When something that is no pipe of Create put something in there, or asked for some. */
    private final long[] gave = {-100, -100}, took = {-100, -100};
    private boolean back;
    private int force;

    private static boolean lately(Level l, long t) { long n = l.getGameTime() - t; return n >= 0 && n < 20; }
    public Direction out(Direction facing) { return back ? facing.getOpposite() : facing; }
    public boolean back() { return back; }
    public void back(boolean b) { back = b; }
    /** mB per tick of the pump that does the work, 0 if there is none or it cannot be told. */
    public int force() { return force; }

    private boolean idle(Level l) { return force == 0 && !lately(l, gave[back ? 0 : 1]) && !lately(l, took[back ? 1 : 0]); }
    /** Whether something may come in there. Against the way it flows only while nothing does. */
    public boolean in(Level l, Direction facing, Direction side) { return side != out(facing) || idle(l); }
    public boolean out(Level l, Direction facing, Direction side) { return side == out(facing) || idle(l); }

    /** Whether anybody pushes or draws. What is still inside waits until then. */
    public boolean on(Level l) { return force > 0 || lately(l, gave[0]) || lately(l, gave[1]) || lately(l, took[0]) || lately(l, took[1]); }

    /** Pipes of Create show by their pressure who does the work, and that may be ours. Only what is none counts here. */
    /** @param really not only tried */
    public void gave(Level l, BlockPos p, Direction facing, Direction side, boolean really) {
        if (really) back = side == facing;
        if (Push.pipe(l, p, side) == null) gave[side == facing ? 0 : 1] = l.getGameTime();
    }
    /** @param really not only asked */
    public void took(Level l, BlockPos p, Direction facing, Direction side, boolean really) {
        if (really) back = side != facing;
        if (Push.pipe(l, p, side) == null) took[side == facing ? 0 : 1] = l.getGameTime();
    }

    /** Now and then: finds the pump, whichever side it is on, and hands its pressure on to the other. @param most what may go through, asked after the pump is known */
    public void look(Level l, BlockPos p, Direction facing, java.util.function.IntSupplier most) {
        boolean fresh = own[0].fresh() || own[1].fresh();
        int[] felt = {fresh ? 0 : own[0].felt(l, p, facing), fresh ? 0 : own[1].felt(l, p, facing.getOpposite())};
        int there = Math.max(0, felt[1]) + Math.max(0, -felt[0]), home = Math.max(0, felt[0]) + Math.max(0, -felt[1]);
        boolean piped = there + home > 0, on = piped;
        if (there != home) back = home > there;
        else if (!piped) {
            boolean f = lately(l, gave[1]) || lately(l, took[0]), b = lately(l, gave[0]) || lately(l, took[1]);
            on = f || b;
            if (f != b) back = b;
        }
        force = piped ? Math.max(Math.abs(felt[0]), Math.abs(felt[1])) : 0;
        int o = back ? 1 : 0, i = 1 - o, may = on ? most.getAsInt() : 0;
        Direction out = out(facing);
        own[o].want(l, p, out, false, felt[o] == 0 ? may : 0);
        own[i].want(l, p, out.getOpposite(), true, felt[i] == 0 && !lately(l, gave[i]) ? Math.min(may, force > 0 ? force : Push.Draw.SOME) : 0);
    }

    /** Away from what it is put against. On the ground in line with the pipes that end there, otherwise the way you look. */
    public static Direction placed(BlockPlaceContext c) {
        if (c.getClickedFace().getAxis().isHorizontal()) return c.getClickedFace();
        Direction d = c.getHorizontalDirection();
        return !joins(c, d) && !joins(c, d.getOpposite()) && (joins(c, d.getClockWise()) || joins(c, d.getCounterClockWise())) ? d.getClockWise() : d;
    }
    private static boolean joins(BlockPlaceContext c, Direction d) {
        BlockPos q = c.getClickedPos().relative(d);
        return FluidPropagator.getPipe(c.getLevel(), q) != null || c.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite()) != null;
    }
}
