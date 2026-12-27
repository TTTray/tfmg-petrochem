package dev.trey.tfmgpetro.arm;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/** Holds a Sable ship where it is, by one of its blocks. Sable is called by name, without it there are no ships to hold. */
public final class Mooring {
    private static boolean broken;
    private static Method require, pipeline, add, pose, orientation, contacts, remove, valid;
    private static java.lang.reflect.Constructor<?> fixed;

    private final Object joint;
    private Mooring(Object joint) { this.joint = joint; }

    private static void find() throws ReflectiveOperationException {
        if (add != null) return;
        String api = "dev.ryanhcode.sable.api.physics.";
        Class<?> system = Class.forName("dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem"), body = Class.forName(api + "PhysicsPipelineBody"), config = Class.forName(api + "constraint.PhysicsConstraintConfiguration"), handle = Class.forName(api + "constraint.PhysicsConstraintHandle");
        require = system.getMethod("require", Level.class);
        pipeline = system.getMethod("getPipeline");
        pose = Class.forName("dev.ryanhcode.sable.companion.SubLevelAccess").getMethod("logicalPose");
        orientation = Class.forName("dev.ryanhcode.sable.companion.math.Pose3dc").getMethod("orientation");
        contacts = handle.getMethod("setContactsEnabled", boolean.class);
        remove = handle.getMethod("remove");
        valid = handle.getMethod("isValid");
        fixed = Class.forName(api + "constraint.FixedConstraintConfiguration").getConstructor(Vector3dc.class, Vector3dc.class, Quaterniondc.class);
        add = Class.forName(api + "PhysicsPipeline").getMethod("addConstraint", body, body, config);
    }

    /** Block p of a ship stays with its middle at that place in the world, the ship level and headed as it is now. Null if it lies too askew for that. */
    @Nullable
    public static Mooring hold(ServerLevel level, BlockPos p, Vec3 at) {
        Object ship = broken ? null : Ports.ship(level, p);
        if (ship == null) return null;
        try {
            find();
            Quaterniond q = new Quaterniond((Quaterniondc) orientation.invoke(pose.invoke(ship)));
            if (q.transform(new Vector3d(0, 1, 0)).y < 0.97) return null;
            Vector3d front = q.transform(new Vector3d(0, 0, 1));
            Quaterniond level2 = new Quaterniond().rotationY(Math.atan2(front.x, front.z));
            Vec3 c = p.getCenter();
            Object joint = add.invoke(pipeline.invoke(require.invoke(null, level)), null, ship, fixed.newInstance(new Vector3d(at.x, at.y, at.z), new Vector3d(c.x, c.y, c.z), level2));
            if (joint == null) return null;
            contacts.invoke(joint, false);
            return new Mooring(joint);
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            broken = true;
            TfmgPetro.LOG.error("Sable has changed, ships are no longer held while they drill", e);
            return null;
        }
    }

    public boolean holds() {
        try { return (boolean) valid.invoke(joint); } catch (ReflectiveOperationException e) { return false; }
    }

    public void release() {
        try { if (holds()) remove.invoke(joint); } catch (ReflectiveOperationException e) { TfmgPetro.LOG.error("A ship could not be let go", e); }
    }
}
