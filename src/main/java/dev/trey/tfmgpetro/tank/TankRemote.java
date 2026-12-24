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

    private TankRemote() {}
}
