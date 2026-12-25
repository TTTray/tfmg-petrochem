package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.tank.TankRemote;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;

/** A unit that burns stands still and loses what is in it. It is never damaged: nobody wants to build 72 blocks again. */
public final class UnitFire implements Fires.Burning {
    /** On the client: what the renderer draws flames on. */
    public static final java.util.Set<UnitFire> SHOWN = java.util.concurrent.ConcurrentHashMap.newKeySet();
    final UnitBlockEntity u;
    /** Seconds left, and seconds until it goes off. */
    int left, fuse;

    UnitFire(UnitBlockEntity u) { this.u = u; }

    public Level level() { return u.getLevel(); }
    @Override public AABB hot() { return u.box(); }
    @Override public boolean burning() { return left > 0 && !u.isRemoved(); }
    @Override public void putOut() {
        left = fuse = 0;
        u.getLevel().playSound(null, u.getBlockPos(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 2, 0.8F);
        u.sendData();
    }

    boolean light() {
        if (!Config.firesOn() || !Config.unitsBurn() || left > 0) return false;
        boolean burns = false, bang = false;
        for (FluidTank t : u.tanks()) if (t != u.charge) { burns |= TankRemote.burns(t.getFluid()); bang |= TankRemote.explodes(t.getFluid()); }
        if (!burns) return false;
        left = Config.burnSeconds();
        fuse = bang && Config.tankExplosions() ? Config.fuseSeconds() : 0;
        Fires.start(u.getLevel(), this);
        u.getLevel().playSound(null, u.getBlockPos(), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 3, 0.7F);
        u.sendData();
        return true;
    }

    /** Once a second. */
    void second(ServerLevel l) {
        if (left <= 0) return;
        if (!Config.firesOn()) { putOut(); return; }
        Fires.keep(l, this);
        boolean wet = Fires.wet(l, this);
        if (fuse > 0 && !wet && --fuse == 0) bang(l);
        if (--left <= 0) { putOut(); return; }
        for (FluidTank t : u.tanks()) if (t != u.charge && TankRemote.burns(t.getFluid())) t.drain(Math.max(1, t.getCapacity() / 100), IFluidHandler.FluidAction.EXECUTE);
        l.playSound(null, u.getBlockPos(), SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 4, 0.7F);
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, u.box().inflate(1.5))) e.igniteForSeconds(3);
        int age = Config.burnSeconds() - left;
        if (age >= 10 && age % 5 == 0) Fires.spread(l, this);
    }

    private void bang(ServerLevel l) {
        AABB a = u.box();
        double x = a.getCenter().x, y = Math.min(a.maxY, a.minY + 6), z = a.getCenter().z;
        TankRemote.bang(l, x, y, z, (float) Math.min(5, Config.maxExplosionPower()));
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 3, a.getXsize() / 3, 2, a.getZsize() / 3, 0);
    }

    /** Flames and smoke all the way up. */
    void show(Level l) {
        if (left <= 0) return;
        SHOWN.add(this);
        AABB a = u.box();
        var r = l.random;
        double high = Math.min(a.getYsize(), 24);
        int n = (int) Math.clamp((a.getXsize() + a.getZsize()) * high / 24, 3, 14);
        for (int i = 0; i < n; i++) {
            boolean x = r.nextBoolean();
            double s = r.nextBoolean() ? -0.1 : 1.1, t = r.nextDouble(), h = a.minY + r.nextDouble() * high;
            double px = a.minX + (x ? s : t) * a.getXsize(), pz = a.minZ + (x ? t : s) * a.getZsize();
            l.addAlwaysVisibleParticle(ParticleTypes.FLAME, true, px, h, pz, 0, 0.08 + r.nextDouble() * 0.08, 0);
            if (r.nextInt(3) == 0) l.addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, px, h + 0.5, pz, 0, 0.1, 0);
            if (r.nextInt(20) == 0) l.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, a.getCenter().x, a.minY + high, a.getCenter().z, 0, 0.12, 0);
            if (r.nextInt(16) == 0) l.addParticle(ParticleTypes.LAVA, px, h, pz, 0, 0, 0);
        }
    }

    public static boolean ignite(Level l, BlockPos p) { return UnitIndex.of(l).get(p) instanceof UnitBlockEntity u && u.fire.light(); }

    public static int igniteIn(ServerLevel l, AABB box, @Nullable Fires.Burning not) {
        int n = 0;
        for (UnitBlockEntity u : UnitIndex.of(l).all) if (u.fire != not && !u.isRemoved() && u.box().intersects(box) && u.fire.light()) n++;
        return n;
    }
}
