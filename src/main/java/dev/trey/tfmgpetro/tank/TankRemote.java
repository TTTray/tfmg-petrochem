package dev.trey.tfmgpetro.tank;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/** A large tank as the control room sees it. */
public final class TankRemote {
    /** The controller of the large tank this block is a part of. */
    @Nullable
    public static BlockPos tank(Level level, BlockPos piece) {
        if (!LargeTanks.isTank(level.getBlockState(piece))) return null;
        LargeTankBlockEntity t = TankIndex.of(level).get(piece);
        return t == null ? null : t.getBlockPos();
    }

    /** The tank a block belongs to, as something that can leak. */
    @Nullable
    public static dev.trey.tfmgpetro.leak.Source source(Level level, BlockPos piece) { return TankIndex.of(level).get(piece) instanceof LargeTankBlockEntity t && !t.isRemoved() ? new TankFire.Leaky(t) : null; }

    /** 1 while it burns. */
    public static int fire(Level level, BlockPos controller) { return level.getBlockEntity(controller) instanceof LargeTankBlockEntity t && t.burning() ? 1 : 0; }

    public static boolean burns(net.neoforged.neoforge.fluids.FluidStack f) { return TankFire.canBurn(f); }
    public static boolean explodes(net.neoforged.neoforge.fluids.FluidStack f) { return f.is(TankFire.EXPLOSIVE); }

    public static int igniteIn(net.minecraft.server.level.ServerLevel l, net.minecraft.world.phys.AABB box, @Nullable dev.trey.tfmgpetro.fire.Fires.Burning not) {
        int n = 0;
        for (LargeTankBlockEntity t : TankIndex.of(l).all()) if (t != not && t.box != null && !t.isRemoved() && t.box.aabb().intersects(box) && TankFire.ignite(t)) n++;
        return n;
    }

    /** A bang that hurts and lights what is close, and never breaks a block. */
    public static void bang(net.minecraft.server.level.ServerLevel l, double x, double y, double z, float power) { l.explode(null, x, y, z, power, false, Level.ExplosionInteraction.NONE); }

    private TankRemote() {}
}
