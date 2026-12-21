package dev.trey.tfmgpetro;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import java.util.List;

/** Self-test part two: places the real optional-mod blocks, ticks them by hand and logs what they do. */
final class SelfTestMachines {
    static void run(ServerLevel level) throws Exception {
        burners(level);
        steamBoiler(level);
        thrusterFuels();
    }

    private static void thrusterFuels() throws Exception {
        List<String> ids = List.of("minecraft:lava", "tfmg:diesel", "tfmg:kerosene", "tfmg:gasoline",
                "tfmgpetro:ultra_low_sulfur_diesel", "tfmgpetro:jet_fuel", "tfmgpetro:premium_gasoline", "tfmgpetro:benzene");
        var mods = net.neoforged.fml.ModList.get();
        if (mods.isLoaded("create_flight_control")) {
            Class<?> c = Class.forName("ace.flight.fuel.SmartVectorThrusterFuels");
            for (String id : ids) log("flight control " + id + ": valid=" + c.getMethod("isValidFuel", String.class).invoke(null, id)
                    + ", mB/min=" + c.getMethod("getMbPerMinuteAtFullThrust", String.class).invoke(null, id));
        } else log("flight control SKIPPED, not loaded");
        if (mods.isLoaded("createpropulsion")) {
            Class<?> c = Class.forName("dev.propulsionteam.propulsionsimulated.content.thruster.ThrusterFuelManager");
            for (String id : ids) log("propulsion " + id + ": " + c.getMethod("getProperties", Fluid.class).invoke(null, fluid(id)));
        } else log("propulsion SKIPPED, not loaded");
    }

    private static void burners(ServerLevel level) {
        Block burner = block("createaddition:liquid_blaze_burner");
        if (burner == null) { log("burners SKIPPED, createaddition not loaded"); return; }
        BlockPos pos = new BlockPos(8, 100, 8);
        for (String id : List.of("minecraft:lava", "tfmg:diesel", "tfmg:gasoline", "tfmg:kerosene", "tfmg:naphtha", "tfmg:lpg",
                "tfmgpetro:ultra_low_sulfur_diesel", "tfmgpetro:jet_fuel", "tfmgpetro:premium_gasoline",
                "tfmgpetro:reformate", "tfmgpetro:methane", "tfmgpetro:tail_gas", "tfmgpetro:benzene")) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(pos, burner.defaultBlockState(), 3);
            BlockEntity be = level.getBlockEntity(pos);
            IFluidHandler tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
            if (tank == null) tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
            if (tank == null) { log("burner has no fluid handler"); return; }
            int filled = tank.fill(new FluidStack(fluid(id), 1000), FluidAction.EXECUTE);
            for (int i = 0; i < 3; i++) tick(level, pos);
            CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());
            log("burner " + id + ": took " + filled + " mB, fuel=" + tag.get("fuelLevel") + ", ticks=" + tag.get("burnTimeRemaining")
                    + ", state=" + level.getBlockState(pos).getValues());
        }
    }

    private static void steamBoiler(ServerLevel level) throws Exception {
        Block tank = block("create:fluid_tank");
        Block export = block("create_massive_turbines:steam_export_pipe");
        Block pipe = block("create_massive_turbines:steam_pipe");
        if (export == null) { log("steam SKIPPED, create_massive_turbines not loaded"); return; }
        BlockPos o = new BlockPos(20, 100, 8);
        List<BlockPos> tanks = BlockPos.betweenClosedStream(o, o.offset(1, 3, 1)).map(BlockPos::immutable).toList(); // 16 tanks = 4 levels
        for (BlockPos p : tanks) level.setBlock(p, tank.defaultBlockState(), 3);
        for (int i = 0; i < 20; i++) for (BlockPos p : tanks) tick(level, p);
        // Try each facing: only the one touching the tank connects.
        BlockPos ex = o.offset(2, 1, 0);
        for (Direction d : Direction.values()) {
            BlockState s = export.defaultBlockState().setValue(BlockStateProperties.FACING, d);
            if (!s.canSurvive(level, ex)) continue;
            level.setBlock(ex, s, 3);
            break;
        }
        level.setBlock(ex.east(), pipe.defaultBlockState(), 3);
        log("export pipe placed: " + level.getBlockState(ex));
        for (int i = 0; i < 20; i++) for (BlockPos p : tanks) tick(level, p);
        Fluid steam = fluid("tfmgpetro:steam");
        log("steam, no input: supply=" + supply(level, ex));
        for (int rate : new int[]{20, 60, 500}) {
            int taken = 0;
            for (int t = 0; t < 80; t++) {
                IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, o, Direction.WEST);
                if (h != null) taken += h.fill(new FluidStack(steam, rate), FluidAction.EXECUTE);
                for (BlockPos p : tanks) tick(level, p);
            }
            log("steam at " + rate + " mB/t: took " + taken / 80 + " mB/t, supply=" + supply(level, ex) + " levels (size cap 4)");
        }
        for (int t = 0; t < 80; t++) for (BlockPos p : tanks) tick(level, p);
        log("steam shut off: supply=" + supply(level, ex));
    }

    /** What the turbine pipe network would hand its turbines, straight from Massive Turbines. */
    private static float supply(ServerLevel level, BlockPos pipe) throws Exception {
        Class<?> networks = Class.forName("com.kompot.massiveturbines.steam.SteamNetworks");
        networks.getMethod("invalidate", Level.class).invoke(null, level);
        Object net = networks.getMethod("get", Level.class, BlockPos.class).invoke(null, level, pipe);
        if (net == null) return -1;
        net.getClass().getMethod("refresh", Level.class).invoke(net, level);
        return (float) net.getClass().getMethod("supply").invoke(net);
    }

    @SuppressWarnings("unchecked")
    private static void tick(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || !(state.getBlock() instanceof EntityBlock eb)) return;
        BlockEntityTicker<BlockEntity> t = (BlockEntityTicker<BlockEntity>) eb.getTicker(level, state, (BlockEntityType<BlockEntity>) be.getType());
        if (t != null) t.tick(level, pos, state, be);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElse(null);
    }

    private static Fluid fluid(String id) {
        return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
    }

    private static void log(String s) {
        TfmgPetro.LOG.info("[tfmgpetro selftest] {}", s);
    }

    private SelfTestMachines() {}
}
