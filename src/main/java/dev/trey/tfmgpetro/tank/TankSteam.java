package dev.trey.tfmgpetro.tank;

import dev.trey.tfmgpetro.SteamBoiler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import javax.annotation.Nullable;

/**
 * Where the steam pipes of Create: Massive Turbines and our steam meet. Two ways:
 * a steam pipe that ends at a large tank fills it, like one more turbine on the line, and
 * a large tank with steam in it is a boiler: the Steam Export Pipe goes right on its wall.
 * The tank gives by pressure. Above a tenth full it is all a pipe can carry, below that less and less, so a turbine
 * settles at what comes in and does not start and stop all the time.
 */
public final class TankSteam {
    private TankSteam() {}

    /** Five full boilers, what the largest turbine takes. */
    public static final float MOST = 90;
    private static final float FULL_FROM = 0.1F;

    /** The levels it offered last, and the part of a mB that is still owed. */
    public static final class State {
        float levels, owed, wants, due;
        long at = Long.MIN_VALUE, askedAt = Long.MIN_VALUE, holds = Long.MIN_VALUE;
        private boolean loaded;
        /** What it gave when the world was saved. */
        void load(float was) { levels = was; loaded = true; }
    }

    /** The network of steam pipes, which the mixin makes remember the tanks at its ends. */
    public interface Net {
        void tfmgpetro$ends(BlockPos wall);
        void tfmgpetro$feed(BlockPos machine, net.minecraft.core.Direction side);
        /** Whether anything but turbines and engines hangs on it. */
        boolean tfmgpetro$feeds();
    }

    /** For tests, where no time goes by. */
    public static void forget(LargeTankBlockEntity tank) { tank.steam.at = tank.steam.askedAt = Long.MIN_VALUE; }

    @Nullable
    public static LargeTankBlockEntity at(Level level, BlockPos wall) {
        return level.isLoaded(wall) && level.getBlockState(wall).getBlock() instanceof LargeTankBlock ? TankBuilder.find(level, wall) : null;
    }

    /** Boiler levels it can give now. Changes at most once a second and in steps, because every change goes through the whole shaft. */
    public static float levels(Level level, LargeTankBlockEntity tank) {
        if (!SteamBoiler.isSteam(tank.fluid())) { tank.steam.levels = 0; tank.steam.at = Long.MIN_VALUE; return 0; }
        State s = tank.steam;
        long now = level.getGameTime();
        if (s.at != Long.MIN_VALUE && now >= s.at && now - s.at < 20) return s.levels;
        s.at = now;
        // Create counts a shaft twice that changes its speed while it is still put together, and it stands for good: nothing changes in the first ten seconds.
        if (s.loaded) { s.loaded = false; s.holds = now + 200; }
        if (s.levels > 0 && now < s.holds && now >= s.holds - 200) return s.levels;
        float part = Math.min(1, tank.fillFraction() / FULL_FROM);
        // Squared: a small flow keeps a cushion many times what an exchanger hands over at once, or the turbine would stall between two batches.
        float raw = MOST * part * part, step = raw < 10 ? 0.5F : raw < 30 ? 1 : 5;
        if (raw >= MOST || raw < 0.5F || Math.abs(raw - s.levels) >= step) s.levels = raw >= MOST ? MOST : (float) Math.floor(raw / step) * step;
        return s.levels;
    }

    /** One tick of a turbine at that many levels. */
    public static void use(LargeTankBlockEntity tank, float levels) {
        State s = tank.steam;
        s.owed += levels * SteamBoiler.MB_PER_LEVEL;
        int mb = (int) s.owed;
        if (mb <= 0) return;
        tank.drain(mb, FluidAction.EXECUTE);
        s.owed -= mb;
    }

    /** Boiler levels it takes off the steam pipes: as much as one boiler gives, and less and less over the last tenth. */
    public static float wants(Level level, LargeTankBlockEntity tank) {
        if (!tank.fluid().isEmpty() && !SteamBoiler.isSteam(tank.fluid())) return 0;
        State s = tank.steam;
        long now = level.getGameTime();
        if (s.askedAt != Long.MIN_VALUE && now >= s.askedAt && now - s.askedAt < 20) return s.wants;
        s.askedAt = now;
        return s.wants = (float) Math.ceil(18 * Math.min(1, (1 - tank.fillFraction()) / 0.1F));
    }

    public static void give(LargeTankBlockEntity tank, float levels) {
        State s = tank.steam;
        s.due += levels * SteamBoiler.MB_PER_LEVEL;
        int mb = (int) s.due;
        if (mb <= 0) return;
        s.due -= mb; // what does not fit is blown off
        tank.fill(new net.neoforged.neoforge.fluids.FluidStack(tank.fluid().isEmpty() ? net.minecraft.core.registries.BuiltInRegistries.FLUID.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("tfmgpetro", "steam")) : tank.fluid().getFluid(), mb), FluidAction.EXECUTE);
    }
}
