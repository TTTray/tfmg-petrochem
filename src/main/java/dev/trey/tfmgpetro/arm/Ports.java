package dev.trey.tfmgpetro.arm;

import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Fuel ports on Sable ships (Create Aeronautics). A ship's blocks lie far away in the same level; Sable says where they show up. */
public final class Ports {
    public static final TagKey<Block> PORTS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("tfmgpetro", "loading_ports"));
    private static final int PIPES = 64;

    /** End of the nozzle and the way the port looks, both in the world. */
    public record Spot(Vec3 tip, Vec3 out) {}

    // Sable's companion library comes inside TFMG and does nothing without Sable. Called by name, so that this mod builds and runs without it.
    private static Object sable;
    private static Method near, containing, pose, out, in, turn;
    private static java.lang.reflect.Constructor<?> box;

    static {
        try {
            Class<?> c = Class.forName("dev.ryanhcode.sable.companion.SableCompanion"), s = Class.forName("dev.ryanhcode.sable.companion.SubLevelAccess"),
                    p = Class.forName("dev.ryanhcode.sable.companion.math.Pose3dc"), b = Class.forName("dev.ryanhcode.sable.companion.math.BoundingBox3dc");
            near = c.getMethod("getAllIntersecting", Level.class, b);
            containing = c.getMethod("getContaining", Level.class, Vec3i.class);
            pose = s.getMethod("logicalPose");
            out = p.getMethod("transformPosition", Vec3.class);
            in = p.getMethod("transformPositionInverse", Vec3.class);
            turn = p.getMethod("transformNormal", Vec3.class);
            box = Class.forName("dev.ryanhcode.sable.companion.math.BoundingBox3d").getConstructor(AABB.class);
            sable = c.getField("INSTANCE").get(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            TfmgPetro.LOG.info("Loading arms will not look for ships: {}", e.toString());
        }
    }

    private static Object call(Method m, Object on, Object... with) {
        try {
            return m.invoke(on, with);
        } catch (ReflectiveOperationException e) {
            TfmgPetro.LOG.error("Sable has changed, loading arms no longer look for ships", e);
            sable = null;
            return null;
        }
    }

    /** The ship this block belongs to. */
    @Nullable
    static Object ship(Level level, BlockPos p) { return sable == null ? null : call(containing, sable, level, p); }

    /** Where a block on a ship is in the world now; null if it is on none. */
    @Nullable
    public static Vec3 where(Level level, BlockPos p) {
        Object ship = ship(level, p);
        return ship == null ? null : (Vec3) call(out, call(pose, ship), p.getCenter());
    }

    /** A point in the numbers a ship's blocks live in, as a place in the world. The same if it is on no ship. */
    public static Vec3 world(Level level, Vec3 at) {
        Object ship = ship(level, BlockPos.containing(at));
        return ship != null && call(out, call(pose, ship), at) instanceof Vec3 v ? v : at;
    }

    /** A place in the world as seen from a block, in the numbers that block lives in. The same place if it is on no ship. */
    public static Vec3 local(Level level, BlockPos from, Vec3 at) {
        Object ship = ship(level, from);
        return ship != null && call(in, call(pose, ship), at) instanceof Vec3 v ? v : at;
    }

    /** Where a port on a ship is now; null when it is gone. */
    @Nullable
    static Spot spot(Level level, BlockPos p) {
        Object ship = ship(level, p);
        if (ship == null || !level.isLoaded(p)) return null;
        BlockState s = level.getBlockState(p);
        return s.is(PORTS) ? spot(call(pose, ship), s, p) : null;
    }

    @Nullable
    private static Spot spot(@Nullable Object pose, BlockState s, BlockPos p) {
        if (pose == null) return null;
        Vec3 d = Vec3.atLowerCornerOf(facing(s).getNormal());
        return call(out, pose, p.getCenter().add(d.scale(0.5))) instanceof Vec3 tip && call(turn, pose, d) instanceof Vec3 n ? new Spot(tip, n.normalize()) : null;
    }

    static Direction facing(BlockState s) {
        return s.hasProperty(BlockStateProperties.FACING) ? s.getValue(BlockStateProperties.FACING)
                : s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? s.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.UP;
    }

    /** All ports on ships around a place in the world. Every port has a block entity, so only those are looked at. */
    public static List<BlockPos> around(Level level, Vec3 at, double reach) {
        List<BlockPos> found = new ArrayList<>();
        if (sable == null) return found;
        Object b;
        try { b = box.newInstance(new AABB(at, at).inflate(reach)); } catch (ReflectiveOperationException e) { return found; }
        if (!(call(near, sable, level, b) instanceof Iterable<?> ships)) return found;
        for (Object ship : ships) {
            Object pose_ = call(pose, ship);
            if (pose_ == null || !(call(in, pose_, at) instanceof Vec3 here)) continue;
            BlockPos lo = BlockPos.containing(here.subtract(reach, reach, reach)), hi = BlockPos.containing(here.add(reach, reach, reach));
            for (int x = lo.getX() >> 4; x <= hi.getX() >> 4; x++) for (int z = lo.getZ() >> 4; z <= hi.getZ() >> 4; z++) {
                if (!level.isLoaded(new BlockPos(x << 4, lo.getY(), z << 4))) continue;
                for (var e : level.getChunk(x, z).getBlockEntities().entrySet())
                    if (e.getValue().getBlockState().is(PORTS) && e.getKey().getCenter().closerThan(here, reach)) found.add(e.getKey().immutable());
            }
        }
        return found;
    }

    /** What a port feeds: itself if it holds fluid, and everything that touches it or hangs on pipes from it. */
    public static List<IFluidHandler> tanks(Level level, BlockPos port, FluidStack load) {
        List<IFluidHandler> found = new ArrayList<>();
        IFluidHandler own = level.getCapability(Capabilities.FluidHandler.BLOCK, port, facing(level.getBlockState(port)));
        if (own != null && usable(own, load)) found.add(own);
        Set<BlockPos> seen = new HashSet<>(Set.of(port));
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(port));
        Direction front = facing(level.getBlockState(port));
        for (int n = 0; !next.isEmpty() && n < PIPES; n++) {
            BlockPos p = next.poll();
            var from = p.equals(port) ? null : FluidPropagator.getPipe(level, p);
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (from == null ? d == front : !from.canHaveFlowToward(level.getBlockState(p), d)) continue;
                if (!level.isLoaded(q) || seen.contains(q) || level.getBlockState(q).is(PORTS)) continue;
                var pipe = FluidPropagator.getPipe(level, q);
                if (pipe != null) {
                    if (pipe.canHaveFlowToward(level.getBlockState(q), d.getOpposite()) && seen.add(q)) next.add(q);
                    continue;
                }
                IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
                if (h != null && seen.add(q)) found.add(h);
            }
        }
        return found;
    }

    /** A Docking Connector has a tank too, but only takes or gives fluid while it is docked to another one. */
    private static boolean usable(IFluidHandler h, FluidStack load) {
        for (int i = 0; i < h.getTanks(); i++) if (!h.getFluidInTank(i).isEmpty()) return true;
        return !load.isEmpty() && h.fill(load.copyWithAmount(1), IFluidHandler.FluidAction.SIMULATE) > 0;
    }

    private Ports() {}
}
