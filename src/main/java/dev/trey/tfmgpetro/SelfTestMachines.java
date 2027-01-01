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
        steamTanks(level);
        if (block("create_massive_turbines:steam_pipe") != null) try { dev.trey.tfmgpetro.unit.SteamSelfTest.run(level, new BlockPos(600, 100, 0), SelfTestMachines::steam); } catch (Throwable e) { steam("it runs: " + e, false); dev.trey.tfmgpetro.TfmgPetro.LOG.error("steam test", e); }
        thrusterFuels();
        towers(level);
    }

    private static int towerFails;

    private static void towers(ServerLevel level) {
        tower(level, "tfmg:crude_oil", 6, 1, 12, true);
        tower(level, "tfmg:crude_oil", 6, 1, 11, false);          // TFMG's own rule still holds
        tower(level, "tfmg:crude_oil", 3, 4, 12, true);           // stock recipes may be spaced out too
        tower(level, "tfmgpetro:light_charge_gas", 5, 1, 12, false);
        tower(level, "tfmgpetro:light_charge_gas", 5, 3, 22, false);
        tower(level, "tfmgpetro:light_charge_gas", 5, 4, 22, true);
        tower(level, "tfmgpetro:light_charge_gas", 5, 4, 20, false); // tank too short for the column
        tower(level, "tfmgpetro:heavy_charge_gas", 5, 4, 22, true);
        tower(level, "tfmgpetro:heavy_charge_gas", 4, 4, 17, true);
        tower(level, "tfmgpetro:c2_cut", 2, 24, 28, false);
        tower(level, "tfmgpetro:c2_cut", 2, 25, 28, true);
        tower(level, "tfmgpetro:c3_cut", 2, 29, 32, true);
        tower(level, "tfmgpetro:associated_gas", 4, 2, 11, true);
        tower(level, "tfmg:lpg", 2, 9, 12, true);
        tower(level, "tfmgpetro:reformate", 4, 3, 14, true);
        log(towerFails == 0 ? "towers: ALL PASSED" : "towers: " + towerFails + " FAILED");
    }

    /** Builds a real tower over lit burners, feeds it and runs it. */
    private static void tower(ServerLevel level, String fluid, int outputs, int pipes, int tankHeight, boolean works) {
        BlockPos base = new BlockPos(60, 101, 8);
        int wide = outputs > 3 ? 2 : 1;
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-1, -1, -2), base.offset(3, 45, 3))) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        var tanks = BlockPos.betweenClosedStream(base, base.offset(wide - 1, tankHeight - 1, wide - 1)).map(BlockPos::immutable).toList();
        for (BlockPos p : tanks) level.setBlock(p, block("tfmg:steel_fluid_tank").defaultBlockState(), 3);
        for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) level.setBlock(base.offset(x, -1, z), block("create:blaze_burner").defaultBlockState()
                .setValue(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL, com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED), 3);
        BlockPos controller = base.north();
        level.setBlock(controller, block("tfmg:steel_distillation_controller").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), 3);
        java.util.List<BlockPos> outs = new java.util.ArrayList<>();
        BlockPos p = controller;
        for (int i = 0; i < outputs; i++) {
            if (i > 0) for (int k = 0; k < pipes; k++) level.setBlock(p = p.above(), block("tfmg:industrial_pipe").defaultBlockState(), 3);
            level.setBlock(p = p.above(), block("tfmg:steel_distillation_output").defaultBlockState(), 3);
            outs.add(p);
        }
        for (int i = 0; i < 30; i++) for (BlockPos t : tanks) tick(level, t);
        for (int i = 0; i < 2600; i++) {
            if (i % 50 == 0) {
                IFluidHandler in = level.getCapability(Capabilities.FluidHandler.BLOCK, controller, Direction.DOWN);
                if (in == null) in = level.getCapability(Capabilities.FluidHandler.BLOCK, controller, null);
                if (in != null) in.fill(new FluidStack(fluid(fluid), 1000), FluidAction.EXECUTE);
            }
            if (i % 20 == 0) for (BlockPos t : tanks) tick(level, t);
            tick(level, controller);
        }
        StringBuilder got = new StringBuilder();
        int filled = 0;
        for (BlockPos o : outs) {
            CompoundTag tag = level.getBlockEntity(o).saveWithoutMetadata(level.registryAccess());
            String text = tag.toString();
            var m = java.util.regex.Pattern.compile("amount:(\\d+)[^}]*id:\"([a-z_]+:[a-z0-9_]+)\"").matcher(text);
            if (m.find()) { filled++; got.append(m.group(2).split(":")[1]).append(' ').append(m.group(1)).append(", "); }
        }
        boolean ok = works ? filled == outputs : filled == 0;
        if (!ok) towerFails++;
        log((ok ? "pass" : "FAIL") + ": tower " + fluid + ", " + outputs + " outputs, " + pipes + " pipes apart, tank " + tankHeight + ": "
                + (filled == 0 ? "does not run" : "bottom to top " + got));
        // Goggle text itself is client code; this is the part we add to it.
        var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        var rule = TowerRules.check(controller, TowerRules.findOutputs(level, controller), new FluidStack(fluid(fluid), 1), base.getY() + tankHeight - 1);
        rule.describe(lines);
        if (rule.special() && !works) log("  goggles say: " + String.join(" | ", lines.stream().map(l -> l.toString()).toList()).replaceAll("[a-zA-Z]+\\{|siblings=\\[|style=[^,\\]]*|\\}", "").trim());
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

    /** A large tank with steam, a Steam Export Pipe on it, two steam pipes, and a second large tank at their end. */
    private static void steamTanks(ServerLevel level) throws Exception {
        Block export = block("create_massive_turbines:steam_export_pipe"), pipe = block("create_massive_turbines:steam_pipe");
        if (export == null) return;
        BlockPos o = new BlockPos(40, 100, 24), ex = o.offset(5, 1, 2);
        dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(level, o, "tfmgpetro:steam", 50);
        dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(level, o.offset(8, 0, 0), "tfmgpetro:steam", 0);
        var from = dev.trey.tfmgpetro.tank.TankBuilder.find(level, o);
        var to = dev.trey.tfmgpetro.tank.TankBuilder.find(level, o.offset(8, 0, 0));
        BlockState s = export.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
        steam("the Steam Export Pipe of Massive Turbines holds on to a large tank, not to thin air", s.canSurvive(level, ex) && !s.canSurvive(level, ex.above(20)));
        level.setBlock(ex, s, 3);
        for (int i = 1; i < 3; i++) level.setBlock(ex.east(i), pipe.defaultBlockState(), 3);
        for (int i = 1; i < 3; i++) level.setBlock(ex.east(i), net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(ex.east(i)), level, ex.east(i)), 3);
        steam("a steam pipe reaches out to the large tank at its end: " + level.getBlockState(ex.east(2)), level.getBlockState(ex.east(2)).getValue(BlockStateProperties.EAST));
        float full = supply(level, ex);
        int a = from.fluid().getAmount(), b = to.fluid().getAmount();
        for (int i = 0; i < 10; i++) supply(level, ex);
        int gone = a - from.fluid().getAmount(), come = to.fluid().getAmount() - b;
        steam("half a tank of steam is as good as five boilers: " + full, full == 90);
        steam("the tank at the end takes one boiler's worth, and nothing is lost or made: " + gone + " out, " + come + " in over ten ticks", gone == 3600 && come == 3600);
        dev.trey.tfmgpetro.tank.TankSteam.forget(from);
        from.drain(from.fluid().getAmount() - from.getTankCapacity(0) / 50, FluidAction.EXECUTE);
        float low = supply(level, ex);
        steam("at two percent it gives a little: " + low, low >= 3 && low <= 4);
        from.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        from.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 50_000), FluidAction.EXECUTE);
        dev.trey.tfmgpetro.tank.TankSteam.forget(from);
        steam("water drives nothing, and none of it is lost: " + from.fluid().getAmount(), supply(level, ex) == 0 && from.fluid().getAmount() == 50_000);
    }

    private static void steam(String what, boolean ok) { dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] {}: steam: {}", ok ? "pass" : "FAIL", what); }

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
