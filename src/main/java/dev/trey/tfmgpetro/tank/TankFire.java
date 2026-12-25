package dev.trey.tfmgpetro.tank;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.fire.Fires;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.LinkedHashSet;
import java.util.Set;

/** Burning and exploding tanks. Always ends by itself, and is all behind the config. */
final class TankFire {
    static final TagKey<Fluid> BURNS = tag("burns"), EXPLOSIVE = tag("explosive");
    /** The tank whose explosion is going off right now, so it does not light itself again. */
    private static LargeTankBlockEntity source;

    private static TagKey<Fluid> tag(String name) {
        return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, name));
    }

    static boolean canBurn(FluidStack fluid) { return !fluid.isEmpty() && (fluid.is(BURNS) || fluid.is(EXPLOSIVE)); }

    static boolean ignite(LargeTankBlockEntity tank) {
        if (Config.tankFires() == Config.TankFires.OFF || tank.box == null || tank.extras.fire() > 0 || !canBurn(tank.fluid)) return false;
        boolean bang = Config.tankExplosions() && tank.fluid.is(EXPLOSIVE);
        tank.setExtras(tank.extras.withFire(Config.burnSeconds() * 20, bang ? Config.fuseSeconds() * 20 : 0));
        Fires.start(tank.getLevel(), tank);
        Level level = tank.getLevel();
        level.playSound(null, tank.box.corner(), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 3, 0.7F);
        if (bang) level.playSound(null, tank.box.corner(), SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 3, 0.6F);
        return true;
    }

    static boolean extinguish(LargeTankBlockEntity tank) {
        if (tank.extras.fire() <= 0) return false;
        tank.setExtras(tank.extras.withFire(0, 0));
        tank.getLevel().playSound(null, tank.box.corner(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2, 0.8F);
        return true;
    }

    static void hitByExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Config.explosionsIgniteTanks()) return;
        Set<LargeTankBlockEntity> hit = new LinkedHashSet<>();
        TankIndex index = TankIndex.of(level);
        for (BlockPos p : event.getAffectedBlocks()) {
            LargeTankBlockEntity t = index.get(p);
            if (t != null && t != source) hit.add(t);
        }
        hit.forEach(TankFire::ignite);
        if (Config.firesOn()) for (BlockPos p : event.getAffectedBlocks()) dev.trey.tfmgpetro.unit.UnitFire.ignite(level, p);
    }

    /** Runs only while the tank burns. */
    static void tick(LargeTankBlockEntity tank, ServerLevel level) {
        TankExtras e = tank.extras;
        if (Config.tankFires() == Config.TankFires.OFF || !canBurn(tank.fluid)) {
            tank.setExtras(e.withFire(0, 0));
            return;
        }
        Fires.keep(level, tank);
        boolean wet = Fires.wet(level, tank);
        int fire = e.fire() - 1, fuse = wet ? e.fuse() : Math.max(0, e.fuse() - 1);
        // Quiet update: clients only need to hear about the start and the end.
        tank.extras = e.withFire(fire, fuse);
        if (e.fuse() == 1 && !wet) {
            explode(tank, level);
            return;
        }
        if (fire <= 0) {
            tank.setExtras(tank.extras);
            return;
        }
        if (fire % 20 != 0) return;
        double burnt = tank.getTankCapacity(0) * Config.burnPercentPerSecond() / 100;
        tank.drain((int) Math.max(1, burnt), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        TankBox b = tank.box;
        level.playSound(null, b.x() + b.w() / 2, b.maxY() + 1, b.z() + b.d() / 2, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 4, 0.7F);
        AABB hot = new AABB(b.x(), b.maxY() + 1, b.z(), b.x() + b.w(), b.maxY() + 4, b.z() + b.d()).inflate(1, 0, 1);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, hot)) near.igniteForSeconds(3);
        if (Config.tankFires() == Config.TankFires.FULL && !wet) spread(level, b, level.random);
        int age = Config.burnSeconds() * 20 - fire;
        if (age >= 200 && fire % 100 == 0) Fires.spread(level, tank);
    }

    private static void spread(ServerLevel level, TankBox b, RandomSource r) {
        for (int i = 0; i < 4; i++) {
            BlockPos p = new BlockPos(r.nextIntBetweenInclusive(b.x() - 3, b.maxX() + 3), r.nextIntBetweenInclusive(b.y(), b.maxY() + 1),
                    r.nextIntBetweenInclusive(b.z() - 3, b.maxZ() + 3));
            if (level.isLoaded(p) && level.isEmptyBlock(p) && BaseFireBlock.canBePlacedAt(level, p, net.minecraft.core.Direction.UP))
                level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
        }
    }

    static float power(int millibuckets) {
        return (float) Math.min(Config.maxExplosionPower(), 2 + Math.sqrt(millibuckets / 1000.0) / 12);
    }

    private static void explode(LargeTankBlockEntity tank, ServerLevel level) {
        TankBox b = tank.box;
        float power = power(tank.fluid.getAmount());
        tank.drain((int) (tank.fluid.getAmount() / 100L * Config.explosionLossPercent()), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        boolean full = Config.tankFires() == Config.TankFires.FULL;
        tank.setExtras(tank.extras.withFire(full ? Config.burnSeconds() * 10 : 0, 0));
        double x = b.x() + b.w() / 2.0, y = b.maxY() + 1.5, z = b.z() + b.d() / 2.0;
        source = tank;
        try {
            level.explode(null, x, y, z, power, full, full ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
        } finally {
            source = null;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 3, b.w() / 4.0, 0.5, b.d() / 4.0, 0);
        level.sendParticles(ParticleTypes.LAVA, x, y, z, 40, b.w() / 4.0, 0.5, b.d() / 4.0, 0);
    }

    /** Smoke and embers. The flames themselves are drawn by the tank's renderer. */
    static void clientTick(LargeTankBlockEntity tank, Level level) {
        TankBox b = tank.box;
        if (b == null || tank.extras.fire() <= 0) return;
        RandomSource r = level.random;
        int n = Mth.clamp(b.w() * b.d() / 16, 1, 10);
        for (int i = 0; i < n; i++) {
            double x = b.x() + r.nextDouble() * b.w(), z = b.z() + r.nextDouble() * b.d(), y = b.maxY() + 1.2;
            level.addAlwaysVisibleParticle(r.nextInt(3) == 0 ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.LARGE_SMOKE, true, x, y + 1.5, z,
                    0, 0.08 + r.nextDouble() * 0.06, 0);
            level.addParticle(ParticleTypes.FLAME, x, y, z, 0, 0.1 + r.nextDouble() * 0.15, 0);
            if (r.nextInt(8) == 0) level.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
        }
    }

    private TankFire() {}
}
