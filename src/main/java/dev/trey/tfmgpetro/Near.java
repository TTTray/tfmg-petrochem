package dev.trey.tfmgpetro;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Numbers that only goggles show are sent to players who could be looking, and to nobody else. */
public final class Near {
    public static boolean anybody(Level level, BlockPos p) { return level.hasNearbyAlivePlayer(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 16); }
    private Near() {}
}
