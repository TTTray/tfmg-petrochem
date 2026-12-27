package dev.trey.freight;

import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.logistics.vault.ItemVaultBlockEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ships of the players: what Sable (Create Aeronautics) makes fly and swim, and trains and other contraptions. A ship's
 * blocks lie far away in the same level, Sable says where they show up. Only vaults, shipping containers and tanks on them
 * are used. Containers of Create Deco and Design n' Decor are vaults to the game, so nothing special is needed for them.
 */
final class Fleet {
    static final TagKey<Block> STORAGE = TagKey.create(Registries.BLOCK, Freight.id("ship_storage")), TANKS = TagKey.create(Registries.BLOCK, Freight.id("ship_tanks"));

    record Ship(UUID id, String name, List<IItemHandler> items, List<IFluidHandler> fluids) {}

    // By name, so that this mod builds and runs without Sable.
    private static Object sable;
    private static Method near, containing, pose, last, bounds, uuid, name, toWorld;
    private static final Method[] EDGE = new Method[6];
    private static Method intoShip;
    private static java.lang.reflect.Constructor<?> box;

    static {
        try {
            String p = "dev.ryanhcode.sable.companion.";
            Class<?> c = Class.forName(p + "SableCompanion"), s = Class.forName(p + "SubLevelAccess"), q = Class.forName(p + "math.Pose3dc"), b = Class.forName(p + "math.BoundingBox3dc");
            near = c.getMethod("getAllIntersecting", Level.class, b);
            containing = c.getMethod("getContaining", Level.class, Vec3i.class);
            pose = s.getMethod("logicalPose");
            last = s.getMethod("lastPose");
            bounds = s.getMethod("boundingBox");
            uuid = s.getMethod("getUniqueId");
            name = s.getMethod("getName");
            toWorld = q.getMethod("transformPosition", Vec3.class);
            intoShip = q.getMethod("transformPositionInverse", Vec3.class);
            String[] e = {"minX", "minY", "minZ", "maxX", "maxY", "maxZ"};
            for (int i = 0; i < 6; i++) EDGE[i] = b.getMethod(e[i]);
            box = Class.forName(p + "math.BoundingBox3d").getConstructor(AABB.class);
            sable = c.getField("INSTANCE").get(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            Freight.LOG.info("No Sable ships here, only trains and contraptions: {}", e.toString());
        }
    }

    @Nullable
    private static Object call(Method m, Object on, Object... with) {
        try {
            return m.invoke(on, with);
        } catch (ReflectiveOperationException e) {
            Freight.LOG.error("Sable has changed, docks no longer look for ships", e);
            sable = null;
            return null;
        }
    }

    /** Whether this block is part of a ship. */
    static boolean aboard(Level l, BlockPos p) { return sable != null && call(containing, sable, l, p) != null; }

    /** Self-test only. */
    @Nullable static List<Ship> test;

    /** Ships that lie still close to a place. */
    static List<Ship> near(ServerLevel l, BlockPos at) { return near(l, at, Config.REACH.get()); }

    static List<Ship> near(ServerLevel l, BlockPos at, double reach) {
        if (test != null) return test;
        List<Ship> found = new ArrayList<>();
        AABB here = new AABB(at).inflate(reach);
        if (sable != null) ships(l, here, found);
        Map<UUID, Ship> trains = new LinkedHashMap<>();
        for (AbstractContraptionEntity e : l.getEntitiesOfClass(AbstractContraptionEntity.class, here)) {
            if (e.getContraption() == null || e.getContraption().getStorage() == null || e.position().distanceToSqr(e.xo, e.yo, e.zo) > 0.0004) continue;
            // Whether a train rolls cannot be seen from its carriages: they are put where they belong before anybody looks.
            if (e instanceof CarriageContraptionEntity c && c.getCarriage() != null && Math.abs(c.getCarriage().train.speed) > 0.001) continue;
            boolean train = e instanceof CarriageContraptionEntity;
            UUID id = train ? ((CarriageContraptionEntity) e).trainId : e.getUUID();
            if (id == null) continue;
            Ship s = trains.computeIfAbsent(id, x -> new Ship(x, train ? "your train" : "your contraption", new ArrayList<>(), new ArrayList<>()));
            if (e.getContraption().getStorage().getMountedItems() instanceof IItemHandler h && h.getSlots() > 0) s.items.add(h);
            if (e.getContraption().getStorage().getFluids() instanceof IFluidHandler h && h.getTanks() > 0) s.fluids.add(h);
        }
        found.addAll(trains.values());
        found.removeIf(s -> s.items.isEmpty() && s.fluids.isEmpty());
        return found;
    }

    /** Where a ship, train or contraption is now, null if it is not to be found: gone, or in chunks that are not loaded. Trains are found everywhere. */
    @Nullable
    static BlockPos where(ServerLevel l, UUID id, BlockPos last) {
        if (test != null) return null;
        Train t = Create.RAILWAYS.trains.get(id);
        if (t != null) {
            if (t.graph == null || t.carriages.isEmpty()) return null;
            TravellingPoint p = t.carriages.get(0).getLeadingPoint();
            return p == null || p.node1 == null || p.edge == null || !p.node1.getLocation().dimension.equals(l.dimension()) ? null : BlockPos.containing(p.getPosition(t.graph));
        }
        if (l.getEntity(id) instanceof AbstractContraptionEntity e) return e.blockPosition();
        if (sable == null) return null;
        try {
            if (!(call(near, sable, l, box.newInstance(new AABB(last).inflate(128))) instanceof Iterable<?> all)) return null;
            for (Object ship : all) if (id.equals(call(uuid, ship))) {
                Object size = call(bounds, ship);
                double[] e = new double[6];
                for (int i = 0; i < 6; i++) if (size != null && call(EDGE[i], size) instanceof Double v) e[i] = v; else return null;
                return BlockPos.containing((e[0] + e[3]) / 2, (e[1] + e[4]) / 2, (e[2] + e[5]) / 2);
            }
        } catch (ReflectiveOperationException ignored) {}
        return null;
    }

    private static void ships(ServerLevel l, AABB here, List<Ship> found) {
        Object b;
        try { b = box.newInstance(here); } catch (ReflectiveOperationException e) { return; }
        if (!(call(near, sable, l, b) instanceof Iterable<?> all)) return;
        for (Object ship : all) {
            Object now = call(pose, ship), was = call(last, ship), size = call(bounds, ship);
            if (now == null || size == null || !(call(uuid, ship) instanceof UUID id)) continue;
            double[] e = new double[6];
            for (int i = 0; i < 6; i++) if (call(EDGE[i], size) instanceof Double v) e[i] = v; else return;
            Vec3 middle = new Vec3((e[0] + e[3]) / 2, (e[1] + e[4]) / 2, (e[2] + e[5]) / 2);
            if (!(call(intoShip, now, middle) instanceof Vec3 in)) continue;
            if (was != null && call(toWorld, was, in) instanceof Vec3 before && before.distanceToSqr(middle) > 0.01) continue; // under way
            // Its corners, seen from the ship.
            double x0 = 1e18, x1 = -1e18, z0 = 1e18, z1 = -1e18;
            for (int i = 0; i < 8; i++) if (call(intoShip, now, new Vec3(e[(i & 1) * 3], e[1 + (i >> 1 & 1) * 3], e[2 + (i >> 2) * 3])) instanceof Vec3 v) {
                x0 = Math.min(x0, v.x); x1 = Math.max(x1, v.x); z0 = Math.min(z0, v.z); z1 = Math.max(z1, v.z);
            }
            if (x1 - x0 > 1024 || z1 - z0 > 1024) continue;
            Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            Ship s = new Ship(id, call(name, ship) instanceof String n && !n.isBlank() ? n : "your ship", new ArrayList<>(), new ArrayList<>());
            for (int cx = (int) Math.floor(x0) >> 4; cx <= (int) Math.floor(x1) >> 4; cx++) for (int cz = (int) Math.floor(z0) >> 4; cz <= (int) Math.floor(z1) >> 4; cz++) {
                if (!l.hasChunk(cx, cz)) continue;
                for (Map.Entry<BlockPos, BlockEntity> x : l.getChunk(cx, cz).getBlockEntities().entrySet()) {
                    BlockEntity be = x.getValue();
                    boolean items = be instanceof ItemVaultBlockEntity v ? v.isController() : be.getBlockState().is(STORAGE), fluids = be instanceof FluidTankBlockEntity t ? t.isController() : be.getBlockState().is(TANKS);
                    if (!items && !fluids || !(call(containing, sable, l, x.getKey()) instanceof Object o) || !id.equals(call(uuid, o))) continue;
                    if (items && l.getCapability(Capabilities.ItemHandler.BLOCK, x.getKey(), null) instanceof IItemHandler h && seen.add(h)) s.items.add(h);
                    if (fluids && l.getCapability(Capabilities.FluidHandler.BLOCK, x.getKey(), null) instanceof IFluidHandler h && seen.add(h)) s.fluids.add(h);
                }
            }
            found.add(s);
        }
    }

    private Fleet() {}
}
