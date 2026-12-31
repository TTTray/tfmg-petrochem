package dev.trey.tfmgpetro.tank;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.leak.Source;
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
    /** What is left standing of the tank that bursts right now. */
    @javax.annotation.Nullable private static java.util.function.Predicate<BlockPos> stays;

    private static TagKey<Fluid> tag(String name) {
        return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, name));
    }

    static boolean canBurn(FluidStack fluid) { return !fluid.isEmpty() && (fluid.is(BURNS) || fluid.is(EXPLOSIVE)); }

    /** A tank as something that can leak. */
    record Leaky(LargeTankBlockEntity t) implements Source {
        @Override public BlockPos core() { return t.getBlockPos(); }
        @Override public AABB room() { return t.hot(); }
        @Override public java.util.List<Vessel> vessels() { return t.box == null || t.fluid.isEmpty() ? java.util.List.of() : java.util.List.of(new Vessel(t, t.fluid, t.fillFraction(), t.box.y(), t.box.h(), false)); }
        @Override public Fires.Burning fire() { return t; }
        @Override public boolean light(boolean again) { return ignite(t, again); }
    }

    static boolean ignite(LargeTankBlockEntity tank) { return ignite(tank, false); }
    static boolean ignite(LargeTankBlockEntity tank, boolean again) {
        if (Config.tankFires() == Config.TankFires.OFF || tank.box == null || tank.extras.fire() > 0 || !canBurn(tank.fluid)) return false;
        boolean bang = !again && Config.tankExplosions() && tank.fluid.is(EXPLOSIVE);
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
        if (!Config.firesOn() || !(event.getLevel() instanceof ServerLevel level)) return;
        if (stays != null) { event.getAffectedBlocks().removeIf(stays); return; } // our own: what is close is lit afterwards
        // no creeper, ghast or skeleton ever sets a plant on fire
        if (!Config.explosionsIgniteTanks() || event.getExplosion().getIndirectSourceEntity() instanceof LivingEntity who && !(who instanceof net.minecraft.world.entity.player.Player) || event.getExplosion().getDirectSourceEntity() instanceof net.minecraft.world.entity.Mob) return;
        Set<LargeTankBlockEntity> hit = new LinkedHashSet<>();
        TankIndex index = TankIndex.of(level);
        for (BlockPos p : event.getAffectedBlocks()) {
            LargeTankBlockEntity t = index.get(p);
            if (t != null && t != source) hit.add(t);
        }
        hit.forEach(TankFire::ignite);
        for (BlockPos p : event.getAffectedBlocks()) dev.trey.tfmgpetro.unit.UnitFire.ignite(level, p);
        var c = event.getExplosion().center();
        if (Config.leaks()) dev.trey.tfmgpetro.leak.Leaks.igniteIn(level, new AABB(c, c).inflate(event.getExplosion().radius()), null);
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
            if (level.isLoaded(p) && level.isEmptyBlock(p) && BaseFireBlock.canBePlacedAt(level, p, net.minecraft.core.Direction.UP)
                    && !dev.trey.tfmgpetro.leak.Leaks.burningAt(level, p))
                level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
        }
    }

    static float power(int millibuckets) {
        return (float) Math.min(Config.maxExplosionPower(), 2 + Math.sqrt(millibuckets / 1000.0) / 12);
    }

    /** In FULL: from the inside, and the more the bigger. */
    static float blast(int millibuckets) { return (float) Math.min(Config.maxTankBlast(), 3 + Math.sqrt(millibuckets / 1000.0) / 6); }

    private static void explode(LargeTankBlockEntity tank, ServerLevel level) {
        if (Config.tankFires() == Config.TankFires.FULL) { burst(tank, level); return; }
        TankBox b = tank.box;
        float power = power(tank.fluid.getAmount());
        tank.drain((int) (tank.fluid.getAmount() / 100L * Config.explosionLossPercent()), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        tank.setExtras(tank.extras.withFire(0, 0));
        double x = b.x() + b.w() / 2.0, y = b.maxY() + 1.5, z = b.z() + b.d() / 2.0;
        source = tank;
        try { TankRemote.bang(level, x, y, z, power); } finally { source = null; }
        show(level, b, x, y, z);
        if (!Config.leaks()) return;
        // no block breaks, but the wall is torn low down on two sides
        Leaky s = new Leaky(tank);
        dev.trey.tfmgpetro.leak.Leaks.tear(level, s, new BlockPos(b.maxX(), b.y() + b.h() / 4, b.z() + b.d() / 2), net.minecraft.core.Direction.EAST);
        dev.trey.tfmgpetro.leak.Leaks.tear(level, s, new BlockPos(b.x() + b.w() / 2, b.y() + b.h() / 4, b.z()), net.minecraft.core.Direction.NORTH);
        dev.trey.tfmgpetro.leak.Leaks.blown(level, s);
        ignite(tank, true);
    }

    private static void show(ServerLevel level, TankBox b, double x, double y, double z) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 3, b.w() / 4.0, 0.5, b.d() / 4.0, 0);
        level.sendParticles(ParticleTypes.LAVA, x, y, z, 40, b.w() / 4.0, 0.5, b.d() / 4.0, 0);
    }

    /** It is gone but for a few torn pieces of the foot, and what did not burn in the blast lies there on fire. One explosion, and a few blocks to pick up. */
    private static void burst(LargeTankBlockEntity tank, ServerLevel level) {
        TankBox b = tank.box;
        FluidStack was = tank.fluid.copy();
        double x = b.x() + b.w() / 2.0, y = b.y() + b.h() / 2.0, z = b.z() + b.d() / 2.0;
        java.util.function.Predicate<BlockPos> torn = p -> {
            boolean rim = p.getX() == b.x() || p.getX() == b.maxX() || p.getZ() == b.z() || p.getZ() == b.maxZ();
            int up = p.getY() - b.y();
            return b.contains(p) && b.h() > 2 && rim && up < 3 && Math.floorMod(p.getX() * 31 + p.getZ() * 17, 10) < 6 - up * 2;
        };
        int gone = TankBuilder.of(level).burst(tank, torn);
        source = tank;
        stays = torn;
        try {
            level.explode(null, x, y, z, blast(was.getAmount()), true, Level.ExplosionInteraction.BLOCK);
        } finally {
            source = null;
            stays = null;
        }
        show(level, b, x, y, z);
        for (int i = 0, n = Math.min(64, gone / 10); n > 0 && i < 3; i++, n -= 24) net.minecraft.world.level.block.Block.popResource(level, BlockPos.containing(x, y, z).offset(i - 1, 0, 0), new net.minecraft.world.item.ItemStack(LargeTanks.TANK_ITEM.get(), Math.min(24, n)));
        int left = (int) (was.getAmount() / 100.0 * (100 - Config.explosionLossPercent()));
        if (left > 0) dev.trey.tfmgpetro.leak.Leaks.flood(level, b.aabb(), was.copyWithAmount(left));
        // Include tanks exactly six air blocks away. AABB.intersects excludes touching faces.
        Fires.igniteIn(level, b.aabb().inflate(6, 3, 6).inflate(1.0e-6), null);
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
