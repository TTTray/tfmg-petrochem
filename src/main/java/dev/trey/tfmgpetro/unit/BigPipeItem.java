package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/** A big pipe in the hand. Sneaking, the next piece goes on at the far end of the line, so nobody needs a scaffold to get up or down a tower. */
public class BigPipeItem extends BlockItem {
    static final int REACH = 32;

    public BigPipeItem(Block b, Properties p) { super(b, p); }

    @Nullable
    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext c) {
        if (c.getPlayer() == null || !c.getPlayer().isSecondaryUseActive()) return c;
        Direction face = c.getClickedFace();
        BlockPos p = c.getClickedPos().relative(face, -1);
        Direction way = way(c.getLevel().getBlockState(p), face, c.getClickLocation().subtract(p.getCenter()));
        BlockPos end = way == null ? null : end(c.getLevel(), p, way);
        if (end == null || !c.getLevel().getBlockState(end).canBeReplaced() || !c.getLevel().isInWorldBounds(end)) return c;
        return BlockPlaceContext.at(c, end, way);
    }

    /** Along the pipe, to the side of its middle that was clicked. Null where it is no straight piece, or was clicked at its end. */
    @Nullable
    static Direction way(BlockState s, Direction face, net.minecraft.world.phys.Vec3 at) {
        if (!BigPipeBlock.is(s)) return null;
        Direction best = null;
        double most = -1;
        for (Direction d : Direction.values()) {
            if (d.getAxis() == face.getAxis() || !s.getValue(BigPipeBlock.ARM.get(d))) continue;
            double x = at.x * d.getStepX() + at.y * d.getStepY() + at.z * d.getStepZ();
            if (x > most) { most = x; best = d; }
        }
        return best;
    }

    /** The first place behind the last piece that way, as long as the line runs straight on. */
    @Nullable
    static BlockPos end(Level l, BlockPos p, Direction way) {
        for (int i = 0; i < REACH; i++) {
            BlockState s = l.getBlockState(p);
            if (!BigPipeBlock.is(s)) return p;
            if (!s.getValue(BigPipeBlock.ARM.get(way))) return null; // it turns off or ends against something
            p = p.relative(way);
        }
        return null;
    }
}
