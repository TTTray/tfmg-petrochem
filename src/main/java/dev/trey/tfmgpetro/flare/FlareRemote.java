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

    public static int burns(FlareCapBlockEntity f) { return f.burning(); }
    public static int limit(FlareCapBlockEntity f) { return f.view(false).settings().limit(); }
    public static int start(FlareCapBlockEntity f) { return f.view(false).settings().start(); }

    public static void set(FlareCapBlockEntity f, String prop, int v) {
        FlarePanel.Settings s = f.view(false).settings();
        f.apply(new FlarePanel.Settings(prop.equals("start") ? v : s.start(), prop.equals("limit") ? v : s.limit(), s.size(), s.redstone()));
    }

    private FlareRemote() {}
}
