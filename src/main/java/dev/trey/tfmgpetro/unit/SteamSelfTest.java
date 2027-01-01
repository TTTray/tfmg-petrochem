package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.function.BiConsumer;

/** Steam pipes of Create: Massive Turbines, right into whatever takes steam. Only with that mod. */
public final class SteamSelfTest {
    private SteamSelfTest() {}
    private static Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }

    public static void run(ServerLevel l, BlockPos o, BiConsumer<String, Boolean> check) throws Exception {
        for (UnitKind k : new UnitKind[]{UnitKind.EXCHANGER, UnitKind.FURNACE}) {
            UnitBlockEntity u = UnitSelfTest.put(l, k, o, Direction.NORTH, k == UnitKind.EXCHANGER ? 1 : 2);
            if (k == UnitKind.EXCHANGER) u.feed.setFluid(Job.of("stabilized_crude", 8000));
            UnitPort port = null, wrong = null;
            for (UnitPort p : u.ports()) { if (p.role() == UnitPort.Role.COOL && port == null) port = p; if (p.role() == UnitPort.Role.OUT && wrong == null) wrong = p; }
            BlockPos at = u.at(port);
            Direction d = u.side(port.face());
            boolean arm = line(l, at, d);
            drive(l, at.relative(d, 2));
            boolean no = !dev.trey.tfmgpetro.tank.SteamFeeds.joins(l, u.at(wrong), u.side(wrong.face()));
            check.accept("steam pipes: right into a " + k.id + ", and not into its outlet: " + u.cool.getFluid(), arm && no && u.cool.getFluid().is(Job.fluid("steam")) && u.cool.getFluidAmount() > 1000);
            o = o.offset(0, 0, 40);
        }
        for (boolean amine : new boolean[]{true, false}) {
            TowerBlockEntity t = TowerBlockEntity.raise(l, o, 3, 17, 3, false, amine ? Units.PACKING.get() : Units.DRYING.get());
            BlockPos at = o.offset(0, 3, 1);
            boolean arm = line(l, at, Direction.WEST);
            drive(l, at.relative(Direction.WEST, 2));
            check.accept("steam pipes: right into the wall of a " + t.kind.id + ": " + t.cool.getFluid(), arm && t.cool.getFluid().is(Job.fluid("steam")) && t.cool.getFluidAmount() > 1000);
            o = o.offset(0, 0, 40);
        }
        TowerBlockEntity c = TowerBlockEntity.raise(l, o, 3, 14, 3, false);
        check.accept("steam pipes: they do not hold on to a crude tower", !dev.trey.tfmgpetro.tank.SteamFeeds.joins(l, o.offset(0, 3, 1), Direction.WEST) && c.size() == 3);
        o = o.offset(0, 0, 40);
        l.setBlock(o, block("tfmg:steel_chemical_vat").defaultBlockState(), 3);
        for (int i = 0; i < 5; i++) tick(l, o);
        boolean arm = line(l, o, Direction.WEST);
        drive(l, o.relative(Direction.WEST, 2));
        IFluidHandler h = l.getCapability(Capabilities.FluidHandler.BLOCK, o, Direction.WEST);
        int got = 0;
        for (int i = 0; h != null && i < h.getTanks(); i++) if (h.getFluidInTank(i).is(Job.fluid("steam"))) got += h.getFluidInTank(i).getAmount();
        check.accept("steam pipes: right into a chemical vat of TFMG: " + got + " mB", arm && got > 500);
    }

    /** From the machine outwards: a steam pipe, a Steam Export Pipe and a large tank of steam behind it. @return whether the pipe reaches out to the machine */
    private static boolean line(ServerLevel l, BlockPos at, Direction d) {
        BlockPos wall = at.relative(d, 3), low = wall.relative(d.getClockWise(), -2).below();
        BlockPos far = wall.relative(d.getClockWise(), 2).relative(d, 4);
        BlockPos corner = new BlockPos(Math.min(low.getX(), far.getX()), low.getY(), Math.min(low.getZ(), far.getZ()));
        dev.trey.tfmgpetro.pipeline.PipelineSelfTest.sceneTank(l, corner, "tfmgpetro:steam", 50);
        l.setBlock(at.relative(d, 2), block("create_massive_turbines:steam_export_pipe").defaultBlockState().setValue(BlockStateProperties.FACING, d.getOpposite()), 3);
        BlockPos p = at.relative(d);
        l.setBlock(p, block("create_massive_turbines:steam_pipe").defaultBlockState(), 3);
        l.setBlock(p, Block.updateFromNeighbourShapes(l.getBlockState(p), l, p), 3);
        return Steamed.arm(l.getBlockState(p), d.getOpposite());
    }

    /** Twenty ticks of it; no time goes by here, so the network is made anew for each. */
    private static void drive(ServerLevel l, BlockPos export) throws Exception {
        Class<?> c = Class.forName("com.kompot.massiveturbines.steam.SteamNetworks");
        for (int i = 0; i < 20; i++) {
            c.getMethod("invalidate", Level.class).invoke(null, l);
            c.getMethod("get", Level.class, BlockPos.class).invoke(null, l, export);
        }
    }

    @SuppressWarnings("unchecked")
    private static void tick(ServerLevel l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        BlockEntity be = l.getBlockEntity(p);
        if (be == null || !(s.getBlock() instanceof EntityBlock e)) return;
        BlockEntityTicker<BlockEntity> t = (BlockEntityTicker<BlockEntity>) e.getTicker(l, s, (BlockEntityType<BlockEntity>) be.getType());
        if (t != null) t.tick(l, p, s, be);
    }
}
