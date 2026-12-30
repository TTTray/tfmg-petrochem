package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** How long the pipes of Create at a pump are, for goggles: Create says nowhere that a pump only reaches so far. */
public final class Reach {
    private static BlockPos at = BlockPos.ZERO;
    private static long when = Long.MIN_VALUE;
    private static int long_;

    /** @param reach as Create counts it: one less is what it gets through */
    public static void tell(List<Component> t, Level l, BlockPos p, Direction a, Direction b, int reach) {
        if (!at.equals(p) || Math.abs(l.getGameTime() - when) >= 20) {
            at = p.immutable();
            when = l.getGameTime();
            long_ = Math.max(length(l, p, a), length(l, p, b));
        }
        if (long_ < reach) return;
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.pump.too_long", long_).withStyle(ChatFormatting.GOLD)));
        t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.pump.reaches", reach - 1).withStyle(ChatFormatting.GOLD)));
    }

    /** Pipes up to the nearest tank, machine, pump or open end. 0 if there is none. */
    public static int length(Level l, BlockPos p, Direction side) {
        Map<BlockPos, Integer> far = new HashMap<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        far.put(p, 0);
        todo.add(p.relative(side));
        far.put(p.relative(side), 1);
        while (!todo.isEmpty() && far.size() < 2048) {
            BlockPos q = todo.poll();
            int n = far.get(q);
            if (!l.isLoaded(q)) continue;
            var pipe = FluidPropagator.getPipe(l, q);
            if (pipe == null || l.getBlockEntity(q) instanceof PumpBlockEntity) return n - 1;
            for (Direction d : FluidPropagator.getPipeConnections(l.getBlockState(q), pipe)) {
                BlockPos r = q.relative(d);
                if (far.containsKey(r) || !l.isLoaded(r)) continue;
                var next = FluidPropagator.getPipe(l, r);
                if (next != null ? !next.canHaveFlowToward(l.getBlockState(r), d.getOpposite()) : !FluidPropagator.hasFluidCapability(l, r, d.getOpposite()) && !FluidPropagator.isOpenEnd(l, q, d)) continue;
                far.put(r, n + 1);
                todo.add(r);
            }
        }
        return 0;
    }

    private Reach() {}
}
