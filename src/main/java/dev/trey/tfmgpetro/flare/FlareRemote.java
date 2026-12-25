package dev.trey.tfmgpetro.flare;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;

/** A flare as the control room sees it. */
public final class FlareRemote {
    /** The cap of the stack this block belongs to. */
    @Nullable
    public static BlockPos cap(Level level, BlockPos piece) {
        Block b = level.getBlockState(piece).getBlock();
        if (!(b instanceof FlareCapBlock || b instanceof FlareStackBlock)) return null;
        FlareCapBlockEntity cap = FlareAccess.find(level, piece);
        return cap == null ? null : cap.getBlockPos();
    }

    /** The nearest flare of all chunks that are loaded there. */
    @javax.annotation.Nullable
    public static FlareCapBlockEntity near(Level level, BlockPos at, int reach) {
        FlareCapBlockEntity best = null;
        for (int x = (at.getX() - reach) >> 4; x <= (at.getX() + reach) >> 4; x++) for (int z = (at.getZ() - reach) >> 4; z <= (at.getZ() + reach) >> 4; z++) {
            if (!level.hasChunk(x, z)) continue;
            for (var be : level.getChunk(x, z).getBlockEntities().values()) if (be instanceof FlareCapBlockEntity f && f.getBlockPos().distSqr(at) <= (double) reach * reach
                    && (best == null || f.getBlockPos().distSqr(at) < best.getBlockPos().distSqr(at))) best = f;
        }
        return best;
    }

    public static int burns(FlareCapBlockEntity f) { return f.burning(); }
    public static int limit(FlareCapBlockEntity f) { return f.view(false).settings().limit(); }
    public static int start(FlareCapBlockEntity f) { return f.view(false).settings().start(); }

    public static void set(FlareCapBlockEntity f, String prop, int v) {
        FlarePanel.Settings s = f.view(false).settings();
        f.apply(new FlarePanel.Settings(prop.equals("start") ? v : s.start(), prop.equals("limit") ? v : s.limit(), s.size(), s.redstone()));
    }

    private FlareRemote() {}
}
