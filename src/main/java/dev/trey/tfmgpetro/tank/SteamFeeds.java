package dev.trey.tfmgpetro.tank;

import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import dev.trey.tfmgpetro.SteamBoiler;
import dev.trey.tfmgpetro.unit.Steamed;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The steam pipes of Create: Massive Turbines go right into whatever takes steam: heat exchangers with crude, furnaces, amine and glycol towers, vats
 * and machines of other mods. One boiler level is 20 mB per tick.
 * <p>That mod only works out a network when a turbine or an engine asks for it. So every Steam Export Pipe is asked here, once a tick, if there is
 * something of this kind on its pipes.
 */
public final class SteamFeeds {
    private SteamFeeds() {}

    private static final int MOST = 18, HOLD = 20, AGAIN = 100;
    private static final Map<Level, Set<BlockPos>> EXPORTS = new WeakHashMap<>();
    private static MethodHandle get, forget;
    private static boolean broken;

    public static void listen() { NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> { if (!EXPORTS.isEmpty() && e.getLevel() instanceof ServerLevel l && EXPORTS.get(l) instanceof Set<BlockPos> s) tick(l, s); }); }
    /** A Steam Export Pipe is there, or gone. */
    public static void export(Level l, BlockPos p, boolean there) {
        if (l == null || l.isClientSide) return;
        if (there) EXPORTS.computeIfAbsent(l, k -> new HashSet<>()).add(p.immutable());
        else if (EXPORTS.get(l) instanceof Set<BlockPos> s) s.remove(p);
    }

    private static void tick(ServerLevel l, Set<BlockPos> all) {
        if (broken || all.isEmpty()) return;
        try {
            if (get == null) {
                Class<?> c = Class.forName("com.kompot.massiveturbines.steam.SteamNetworks"), n = Class.forName("com.kompot.massiveturbines.steam.SteamNetwork");
                forget = MethodHandles.publicLookup().findStatic(c, "invalidateNear", MethodType.methodType(void.class, Level.class, BlockPos.class));
                get = MethodHandles.publicLookup().findStatic(c, "get", MethodType.methodType(n, Level.class, BlockPos.class)).asType(MethodType.methodType(Object.class, Level.class, BlockPos.class));
            }
            long now = l.getGameTime();
            for (BlockPos p : all.toArray(BlockPos[]::new)) {
                if (!l.isLoaded(p)) continue;
                long turn = now + p.hashCode();
                // a machine that grew or was given another job since: looked at again every five seconds
                if (Math.floorMod(turn, AGAIN) == 0) forget.invokeExact((Level) l, p);
                if (Math.floorMod(turn, HOLD) == 0 || LIVE.contains(p)) {
                    Object n = (Object) get.invokeExact((Level) l, p);
                    if (n instanceof TankSteam.Net x && x.tfmgpetro$feeds()) LIVE.add(p); else LIVE.remove(p);
                }
            }
        } catch (Throwable e) {
            broken = true;
            dev.trey.tfmgpetro.TfmgPetro.LOG.error("Steam pipes of Create: Massive Turbines cannot be used", e);
        }
    }
    /** Those with something to fill. */
    private static final Set<BlockPos> LIVE = new HashSet<>();

    private static FluidStack steam(int n) { return new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("tfmgpetro", "steam")), n); }

    /** Whether a steam pipe joins what stands there, on that side of it. */
    public static boolean joins(BlockGetter g, BlockPos p, Direction side) {
        BlockState s = g.getBlockState(p);
        if (s.isAir()) return false;
        if (s.getBlock() instanceof LargeTankBlock) return true;
        if (s.getBlock() instanceof FluidTankBlock || !(g instanceof Level l) || !l.isLoaded(p)) return false; // those of Create are boilers
        Boolean ours = Steamed.takes(l, p, s, side);
        if (ours != null) return ours;
        return s.hasBlockEntity() && l.getCapability(Capabilities.FluidHandler.BLOCK, p, side) instanceof IFluidHandler h && h.fill(steam(1000), FluidAction.SIMULATE) > 0;
    }
    /** May change what a network ends at. */
    public static boolean matters(BlockState s) { return s.hasBlockEntity() || s.getBlock() instanceof LargeTankBlock || Steamed.ours(s); }

    /** One machine at the end of a steam pipe. */
    public static final class End {
        final BlockPos at;
        final Direction side;
        private float wants, due;
        private long asked = Long.MIN_VALUE;
        public End(BlockPos at, Direction side) { this.at = at.immutable(); this.side = side; }
        private IFluidHandler tank(Level l) { return l.isLoaded(at) ? l.getCapability(Capabilities.FluidHandler.BLOCK, at, side) : null; }

        /** Boiler levels it could do with: what there is room for within a second, one boiler's worth at most. */
        public float wants(Level l) {
            long now = l.getGameTime();
            if (asked != Long.MIN_VALUE && now >= asked && now - asked < HOLD) return wants;
            asked = now;
            int second = SteamBoiler.MB_PER_LEVEL * 20;
            IFluidHandler h = tank(l);
            int room = h == null ? 0 : h.fill(steam(MOST * second), FluidAction.SIMULATE);
            return wants = Math.min(MOST, (float) Math.ceil(room * 2.0 / second) / 2);
        }
        public void give(Level l, float levels) {
            due = Math.min(due + levels * SteamBoiler.MB_PER_LEVEL, MOST * SteamBoiler.MB_PER_LEVEL);
            int mb = (int) due;
            if (mb <= 0 || !(tank(l) instanceof IFluidHandler h)) return;
            due -= h.fill(steam(mb), FluidAction.EXECUTE);
        }
    }
}
