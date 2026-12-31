package dev.trey.tfmgpetro.leak;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

import java.lang.reflect.Method;
import java.util.List;

/** Arrows, bullets and shells that hit a tank or a machine. Mobs never light or puncture anything. */
public final class Shots {
    /** Kinds of ammunition of the gun mods that burn or spark by themselves, by the names of their classes. */
    private static final List<String> HOT = List.of("Flame", "Incendiary", "Blaze", "Missile", "Rocket", "Grenade", "Laser", "Tesla");

    /** Called by every block of a tank, tower or machine that something was shot at. */
    public static void hit(Level level, BlockHitResult hit, Projectile shot) {
        if (level instanceof ServerLevel l && Config.firesOn() && shot.isOnFire() && shot.getOwner() instanceof Player) into(l, hit, true);
    }

    /** Only roll once per new tank hole, even if a gun also calls the block hit hook. */
    static void into(ServerLevel l, BlockHitResult hit, boolean hot) {
        Source s = Source.at(l, hit.getBlockPos());
        boolean hole = s != null && Leaks.puncture(l, s, hit.getBlockPos(), hit.getLocation(), hit.getDirection());
        if (Config.leaks() && s != null && s.fire() instanceof LargeTankBlockEntity) {
            if (!hole || l.random.nextDouble() >= (hot ? Config.HOT_IGNITION : Config.BULLET_IGNITION).get()) return;
        } else if (!hot) return;
        if (s != null) s.light(false);
        if (hot) Leaks.spark(l, hit.getLocation()); // whatever lies there, also below a machine that cannot burn itself
    }

    /** A burning arrow on the ground: it may lie in a puddle. */
    private static void impact(ProjectileImpactEvent e) {
        if (Config.leaks() && e.getProjectile().isOnFire() && e.getProjectile().level() instanceof ServerLevel l && e.getProjectile().getOwner() instanceof Player
                && e.getRayTraceResult() instanceof BlockHitResult h && h.getType() != HitResult.Type.MISS && Source.at(l, h.getBlockPos()) == null) Leaks.spark(l, h.getLocation());
    }

    private static boolean guns(Entity shot) { return shot.level() instanceof ServerLevel && Config.firesOn() && Config.gunsPuncture(); }

    /** Create Big Cannons, from our mixin. Its shells go off as ordinary explosions, this is for the hit itself. */
    public static void cannon(Projectile shot, HitResult hit) {
        if (!guns(shot) || !(hit instanceof BlockHitResult h) || h.getType() == HitResult.Type.MISS) return;
        if (shot.getOwner() instanceof LivingEntity who && !(who instanceof Player)) return; // a cannon has no owner of its own
        into((ServerLevel) shot.level(), h, shot.isOnFire());
    }

    private static Method ray, projectile, shooter;
    @SuppressWarnings("unchecked")
    static void register(IEventBus bus) {
        bus.addListener(Shots::impact);
        // NTGL and the guns built on it. By name, so that this mod builds and runs without them.
        if (ModList.get().isLoaded("ntgl")) try {
            Class<?> c = Class.forName("com.nukateam.ntgl.common.event.GunProjectileHitEvent");
            ray = c.getMethod("getRayTrace");
            projectile = c.getMethod("getProjectile");
            shooter = projectile.getReturnType().getMethod("getShooter");
            bus.addListener(EventPriority.LOWEST, false, (Class<Event>) c, Shots::gun);
        } catch (ReflectiveOperationException | LinkageError e) { TfmgPetro.LOG.warn("Guns will not puncture tanks: {}", e.toString()); }
    }
    private static void gun(Event e) {
        if (!Config.firesOn() || projectile == null) return;
        try {
            if (!(projectile.invoke(e) instanceof Entity shot) || !guns(shot) || !(shooter.invoke(shot) instanceof Player) || !(ray.invoke(e) instanceof BlockHitResult h) || h.getType() == HitResult.Type.MISS) return;
            into((ServerLevel) shot.level(), h, shot.isOnFire() || hot(shot.getClass()));
        } catch (ReflectiveOperationException x) { TfmgPetro.LOG.error("NTGL has changed, guns no longer puncture tanks", x); Shots.projectile = null; }
    }
    static boolean hot(Class<?> c) {
        for (; c != null && c != Entity.class; c = c.getSuperclass()) for (String s : HOT) if (c.getSimpleName().contains(s)) return true;
        return false;
    }

    private Shots() {}
}
