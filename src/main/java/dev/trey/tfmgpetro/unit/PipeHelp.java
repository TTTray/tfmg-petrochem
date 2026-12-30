package dev.trey.tfmgpetro.unit;

/** Lets the self-tests of other packages describe a line of pipes. */
public final class PipeHelp {
    public static String line(net.minecraft.server.level.ServerLevel l, net.minecraft.core.BlockPos a, net.minecraft.core.BlockPos b) { return PipeSelfTest.pressures(l, a, b); }
    private PipeHelp() {}
}
