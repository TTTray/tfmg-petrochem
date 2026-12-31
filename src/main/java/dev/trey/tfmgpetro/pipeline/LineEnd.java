package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumpPartBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Where a line goes on. Click any part of a line with a pipe, pump or terminal in hand and it is added here, so nobody has
 * to hit the right face of the right block.
 * @param next the free spot  @param ahead the direction the line runs there
 */
public record LineEnd(BlockPos next, Direction ahead) {
    static BlockPos clicked(BlockPlaceContext c) { return c.replacingClickedOnBlock() ? c.getClickedPos() : c.getClickedPos().relative(c.getClickedFace().getOpposite()); }

    /** True if the click was meant for the line. Same answer on both sides. Sneaking places a block the ordinary way. */
    public static boolean wants(BlockPlaceContext c) {
        if (c.getPlayer() == null || c.getPlayer().isSecondaryUseActive() || !isLine(c)) return false;
        BlockState s = c.getLevel().getBlockState(clicked(c)); // on a tap with nothing on it there is no line yet that could end
        return !(s.getBlock() instanceof TapBlock) || Pipelines.isPipe(c.getLevel().getBlockState(clicked(c).relative(s.getValue(TapBlock.FACING))).getBlock());
    }

    /** Whether the click hit any part of a line. */
    static boolean isLine(BlockPlaceContext c) {
        if (c.replacingClickedOnBlock()) return false;
        Block b = c.getLevel().getBlockState(clicked(c)).getBlock();
        return Pipelines.isPipe(b) || b instanceof PipelineTerminalBlock || b instanceof TapBlock || b instanceof BigPumpBlock k && !k.kind.bent || b instanceof BigPumpPartBlock x && !x.kind.bent;
    }

    @Nullable
    public static LineEnd find(ServerLevel level, BlockPlaceContext c) {
        BlockPos p = clicked(c);
        BlockState s = level.getBlockState(p);
        PipelineData data = PipelineData.of(level);
        Direction look = c.getHorizontalDirection();
        if (s.getBlock() instanceof PipelineTerminalBlock) {
            Direction d = s.getValue(PipelineTerminalBlock.FACING);
            return follow(level, data, p.relative(d), d, look);
        }
        if (s.getBlock() instanceof TapBlock) {
            Direction d = s.getValue(TapBlock.FACING);
            return follow(level, data, p.relative(d), d, look);
        }
        if (s.getBlock() instanceof BigPumpPartBlock) {
            p = BigPumpPartBlock.core(s, p);
            if (!level.isLoaded(p)) return null;
            s = level.getBlockState(p);
        }
        if (s.getBlock() instanceof BigPumpBlock pump) {
            if (pump.kind.bent) return null;
            Direction flow = s.getValue(BigPumpBlock.FACING);
            var hit = c.getClickLocation().subtract(p.getCenter());
            boolean front = hit.x * flow.getStepX() + hit.z * flow.getStepZ() >= 0;
            for (Direction d : front ? new Direction[]{flow, flow.getOpposite()} : new Direction[]{flow.getOpposite(), flow}) {
                LineEnd e = follow(level, data, p.relative(d, pump.kind.front + 1), d, look);
                if (e != null) return e;
            }
            return null;
        }
        return follow(level, data, p, null, look);
    }

    /** Past whatever pipe already lies there, through pumps, to a free end. */
    @Nullable
    private static LineEnd follow(ServerLevel level, PipelineData data, BlockPos p, @Nullable Direction ahead, Direction look) {
        if (!level.isLoaded(p)) return null;
        if (!Pipelines.isPipe(level.getBlockState(p).getBlock())) return ahead != null && level.getBlockState(p).canBeReplaced() ? new LineEnd(p, ahead) : null;
        PipelineData.repair(level, p);
        PipelineData.Chain chain = data.chain(level, p);
        for (BlockPos end : chain.open()) {
            if (!level.isLoaded(end)) continue;
            Direction d = onward(data, end, look);
            if (level.isLoaded(end.relative(d)) && level.getBlockState(end.relative(d)).canBeReplaced()) return new LineEnd(end.relative(d), d);
        }
        for (PipelineData.Joint j : chain.pumps()) { // a pump the line reaches, with nothing on its other side yet
            BlockPos core = BlockPos.of(j.pos());
            if (!level.isLoaded(core)) continue;
            BlockState s = level.getBlockState(core);
            if (!(s.getBlock() instanceof BigPumpBlock pump) || pump.kind.bent) continue;
            Direction d = j.kind() == 2 ? s.getValue(BigPumpBlock.FACING) : s.getValue(BigPumpBlock.FACING).getOpposite();
            BlockPos next = core.relative(d, pump.kind.front + 1);
            if (level.isLoaded(next) && level.getBlockState(next).canBeReplaced()) return new LineEnd(next, d);
        }
        return null;
    }

    /** Straight on from the pipe before it, or away from what it is bolted to. */
    private static Direction onward(PipelineData data, BlockPos end, Direction look) {
        Direction d = look;
        for (Direction x : Direction.values()) if (data.joined(end, end.relative(x)) || data.savedJoint(end, x).kind() != 0) d = x.getOpposite();
        return d;
    }

    /** For a terminal, where the line already reaches the tank: the last pipe, which makes room for it. */
    @Nullable
    static LineEnd last(ServerLevel level, BlockPlaceContext c) {
        BlockPos p = clicked(c);
        if (!Pipelines.isPipe(level.getBlockState(p).getBlock())) return null;
        PipelineData data = PipelineData.of(level);
        PipelineData.repair(level, p);
        LineEnd best = null;
        double near = Double.MAX_VALUE;
        for (BlockPos end : data.openEnds(p)) for (Direction x : Direction.Plane.HORIZONTAL) {
            if (!level.isLoaded(end) || !data.joined(end, end.relative(x)) && data.savedJoint(end, x).kind() == 0 || end.distSqr(p) >= near) continue;
            near = end.distSqr(p);
            best = new LineEnd(end, x.getOpposite());
        }
        return best;
    }

    static void say(Level level, @Nullable Player player, String key) {
        if (!level.isClientSide && player != null) player.displayClientMessage(Component.translatable("tfmgpetro.pipeline." + key).withStyle(ChatFormatting.YELLOW), true);
    }

    /** Says what is in the way, and where: which end runs into what, or what the two ends are joined to. */
    public static void sayBlocked(ServerLevel level, @Nullable Player player, BlockPlaceContext c) {
        if (player != null) player.displayClientMessage(why(level, c).withStyle(ChatFormatting.YELLOW), true);
    }

    static MutableComponent why(ServerLevel level, BlockPlaceContext c) {
        BlockPos p = clicked(c);
        BlockState s = level.getBlockState(p);
        PipelineData data = PipelineData.of(level);
        if (s.getBlock() instanceof PipelineTerminalBlock || s.getBlock() instanceof TapBlock) {
            BlockPos front = p.relative(s.getValue(s.getBlock() instanceof TapBlock ? TapBlock.FACING : PipelineTerminalBlock.FACING));
            if (!level.isLoaded(front)) return text("blocked");
            if (!data.isPipe(front) && !level.getBlockState(front).canBeReplaced()) {
                return text("side_blocked", level.getBlockState(front).getBlock().getName(), front.getX(), front.getY(), front.getZ());
            }
            p = front;
        }
        if (data.isPipe(p)) {
            PipelineData.Chain chain = data.chain(level, p);
            if (!chain.open().isEmpty()) {
                BlockPos end = chain.open().getFirst(), next = end.relative(onward(data, end, c.getHorizontalDirection()));
                if (level.isLoaded(next) && !level.getBlockState(next).canBeReplaced()) {
                    return text("end_blocked", end.getX(), end.getY(), end.getZ(), level.getBlockState(next).getBlock().getName());
                }
            } else if (chain.terminals().size() > 1) {
                BlockPos a = chain.terminals().get(0), b = chain.terminals().get(1);
                return text("joined", a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
            }
        }
        return text("blocked");
    }

    private static MutableComponent text(String key, Object... args) { return Component.translatable("tfmgpetro.pipeline." + key, args); }
}
