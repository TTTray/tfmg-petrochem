package dev.trey.tfmgpetro.wire;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import dev.trey.tfmgpetro.power.Grid;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.power.PylonBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import static dev.trey.tfmgpetro.wire.WireSelfTest.*;

/** Real wires of Power Grid on our terminals, behind them a load that wants far more than they can take. */
final class TerminalSelfTest {
    private static final List<HangingWireEntity> HUNG = new ArrayList<>();

    private static void hang(ServerLevel l, String wire, BlockPos a, BlockPos b) {
        for (int i = 0; i < 2; i++) {
            var w = HangingWireEntity.create(l, new BlockWireEndpoint(a, i), new BlockWireEndpoint(b, i), new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:" + wire)), 2), null);
            l.addFreshEntity(w);
            HUNG.add(w);
        }
    }
    private static double amps() { double m = 0; for (var w : HUNG) if (!w.isRemoved()) m = Math.max(m, Math.abs(w.current())); return Double.isFinite(m) ? m : 0; }

    /** Runs it with the wires warming up as in the game. @return the most amps there ever were in one */
    private static double run(ServerLevel l, int n, Runnable each) {
        double most = 0;
        for (int i = 0; i < n; i++) {
            each.run();
            ticks(l, 1);
            for (var w : HUNG) if (!w.isRemoved()) w.tick();
            most = Math.max(most, amps());
        }
        return most;
    }
    private static void down() { for (var w : HUNG) if (!w.isRemoved()) w.discard(); HUNG.clear(); }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        // as it is set in the pack; Power Grid's own 10 FE for a watt leaves next to no watts
        var worth = org.patryk3211.powergrid.collections.ModdedConfigs.server().electricity.forgeEnergyPerWatt;
        double was = worth.get();
        worth.set(0.184);
        try { all(l, check); } finally { worth.set(was); }
    }

    private static void all(ServerLevel l, BiConsumer<String, Boolean> check) {
        for (boolean high : new boolean[]{false, true}) for (String wire : new String[]{"wire", "golden_wire"}) {
            clear(l);
            BlockPos d = O.offset(2, 0, 2);
            l.setBlock(d, (high ? Ducts.DUCT : Ducts.TRAY).get().defaultBlockState(), 3);
            TerminalBlockEntity t = put(l, d.east(), (high ? WireContent.HIGH : WireContent.LOW).get().defaultBlockState());
            SmartBlockEntity load = coil(l, d.east(6), high ? 20 : 0.6); // 9.5 MW, or 384 kW: hundreds of amps
            hang(l, wire, t.getBlockPos(), load.getBlockPos());
            double takes = HUNG.getFirst().getWireEntry().maximumCurrent(), most = run(l, 400, () -> { if (DuctNet.at(l, d) instanceof DuctNet n) n.put(1e9); });
            boolean there = HUNG.stream().noneMatch(w -> w.isRemoved() || w.isOverheated());
            double watts = Links2.load(load);
            List<net.minecraft.network.chat.Component> says = new ArrayList<>();
            t.addToGoggleTooltip(says, false);
            String last = says.getLast().getString();
            Links2.inside(load).setResistance(high ? 2000 : 48);
            run(l, 200, () -> { if (DuctNet.at(l, d) instanceof DuctNet n) n.put(1e9); });
            double easy = Links2.load(load);
            check.accept(String.format("%s terminal: %s for %.0f A behind a load that wants more: %.0f A at most, %.0f kW, still hangs: %s; a load it can take gets %.1f kW at %.0f V; says: %s", high ? "duct" : "tray", wire, takes, most, watts / 1000, there, easy / 1000, t.plug().volts, last),
                    there && most > takes * 0.3 && most <= takes * 1.05 && watts > 1000 && says.size() >= 5 && easy > (high ? 80_000 : 4000) && t.plug().volts > (high ? 13_000 : 460));
            down();
        }

        // high voltage out of a pylon at the other end of a line, over a thin wire
        clear(l);
        BlockPos a = O.offset(4, 0, 0), z = O.offset(4, 0, 10);
        PylonBlock.testLine(l, a, z);
        l.setBlock(a.west(), Ducts.DUCT.get().defaultBlockState(), 3);
        dev.trey.tfmgpetro.duct.DuctBlock.greet(l, a.west(), Direction.EAST);
        SmartBlockEntity in = (SmartBlockEntity) l.getBlockEntity(a), out = (SmartBlockEntity) l.getBlockEntity(z);
        ALL.add(in);
        ALL.add(out);
        Grid.of(l).out(z, true);
        ((com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour) out.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE)).setValue(207);
        SmartBlockEntity load = coil(l, z.east(5), 3000);
        hang(l, "wire", z, load.getBlockPos());
        run(l, 400, () -> { if (DuctNet.at(l, a.west()) instanceof DuctNet n) n.put(1e9); });
        double kw = Links2.load(load) / 1000;
        check.accept(String.format("pylon: a duct at the first, %.0f V on wires at the last, %.0f kW over copper wire with %.1f A", Wiring.volts(out), kw, amps()), Wiring.volts(out) > 13_000 && kw > 50 && amps() < 10);
        down();
        for (BlockPos p : new BlockPos[]{a, z}) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        clear(l);
    }

    private TerminalSelfTest() {}
}
