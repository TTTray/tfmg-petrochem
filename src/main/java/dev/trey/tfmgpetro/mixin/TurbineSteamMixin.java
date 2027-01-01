package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.SteamFeeds;
import dev.trey.tfmgpetro.tank.TankSteam;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Create: Massive Turbines adds up its boilers and turbines here once a tick. Large tanks with steam count as boilers
 * and pay for what the turbines take; tanks at the end of a steam pipe count like a turbine and are filled.
 */
@Pseudo
@Mixin(targets = "com.kompot.massiveturbines.steam.SteamNetwork", remap = false)
abstract class TurbineSteamMixin implements TankSteam.Net {
    @Shadow @Final Set<BlockPos> boilerTanks;
    @Shadow @Final Set<BlockPos> engines;
    @Shadow @Final Set<BlockPos> vents;
    @Shadow private float supply;
    @Shadow private float demand;
    @Shadow private float ratio;
    @Unique private Set<BlockPos> tfmgpetro$ends;

    @Override
    public void tfmgpetro$ends(BlockPos wall) {
        if (tfmgpetro$ends == null) tfmgpetro$ends = new HashSet<>();
        tfmgpetro$ends.add(wall);
    }

    @Unique private Map<BlockPos, SteamFeeds.End> tfmgpetro$machines;
    @Override
    public void tfmgpetro$feed(BlockPos machine, net.minecraft.core.Direction side) {
        if (tfmgpetro$machines == null) tfmgpetro$machines = new java.util.HashMap<>();
        tfmgpetro$machines.putIfAbsent(machine.immutable(), new SteamFeeds.End(machine, side));
    }
    @Override public boolean tfmgpetro$feeds() { return tfmgpetro$machines != null || tfmgpetro$ends != null; }

    @Inject(method = "refresh", at = @At("TAIL"), require = 0)
    private void tfmgpetro$largeTanks(Level level, CallbackInfo ci) {
        Map<LargeTankBlockEntity, Float> from = new IdentityHashMap<>(2), to = new IdentityHashMap<>(2);
        for (BlockPos p : boilerTanks) {
            LargeTankBlockEntity tank = TankSteam.at(level, p);
            if (tank == null || from.containsKey(tank)) continue;
            float levels = TankSteam.levels(level, tank);
            from.put(tank, levels);
            supply += levels;
        }
        if (tfmgpetro$ends != null) for (BlockPos p : tfmgpetro$ends) {
            LargeTankBlockEntity tank = TankSteam.at(level, p);
            if (tank == null || from.containsKey(tank) || to.containsKey(tank)) continue; // never back into the tank it comes from
            float levels = TankSteam.wants(level, tank);
            to.put(tank, levels);
            demand += levels;
        }
        boolean machines = tfmgpetro$machines != null && !level.isClientSide;
        if (machines) for (SteamFeeds.End e : tfmgpetro$machines.values()) demand += e.wants(level);
        if (from.isEmpty() && to.isEmpty() && !machines) return;
        ratio = demand <= 0 ? 0 : Math.min(1, supply / demand);
        if (level.isClientSide || supply <= 0) return;
        // steam engines only run on a real boiler, so they use none of it
        float used = Math.max(0, demand - engines.size() - vents.size()) * ratio;
        for (var e : from.entrySet()) if (e.getValue() > 0) TankSteam.use(e.getKey(), used * e.getValue() / supply);
        for (var e : to.entrySet()) TankSteam.give(e.getKey(), e.getValue() * ratio);
        if (machines) for (SteamFeeds.End e : tfmgpetro$machines.values()) e.give(level, e.wants(level) * ratio);
    }
}
