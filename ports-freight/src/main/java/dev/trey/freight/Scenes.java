package dev.trey.freight;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Screenshot test only: puts docks into the state that is to be photographed. */
public final class Scenes {
    private static BlockPos found = BlockPos.ZERO;

    public static void run(MinecraftServer s, String c) {
        String[] a = c.split(" ");
        ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
        BlockPos at = a.length > 3 ? new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])) : BlockPos.ZERO;
        DockBlockEntity d = p.serverLevel().getBlockEntity(at) instanceof DockBlockEntity x ? x : null;
        switch (a[0]) {
            case "own" -> d.placedBy(p);
            case "call" -> d.called = p.level().getGameTime();
            case "moored" -> { d.look(); d.show(DockBlockEntity.Phase.MOORED, p.level().getGameTime(), d.lane); d.busy = p.level().getGameTime() + 100_000; d.changed(); Freight.LOG.info("[shots] lane {} {}", d.lane, d.blocked); }
            case "act" -> d.act(p, a[4], a.length > 5 ? Integer.parseInt(a[5]) : 0, a.length > 6 ? a[6] : "");
            case "first" -> { var l = Harbor.of(s).offers(p.serverLevel(), d.here()); if (!l.isEmpty()) d.act(p, "accept", l.getFirst().id, ""); }
            case "loadfirst" -> Harbor.of(s).of(p.getUUID()).stream().findFirst().ifPresent(x -> d.act(p, "load", x.id, ""));
            case "say" -> { for (Harbor.Contract x : Harbor.of(s).of(p.getUUID())) Freight.LOG.info("[shots] contract {} crates {} delivered {} ship {}", x.id, x.crates, x.delivered, x.ship); if (d != null) Freight.LOG.info("[shots] dock {} phase {} lane {} {} ships {}", d.name, d.phase, d.lane, d.blocked, Fleet.near(p.serverLevel(), at).stream().map(f -> f.name() + " " + f.items().size() + " " + f.fluids().size()).toList()); }
            case "done" -> { var o = d.book().open.getFirst(); o.done = o.amount * 2 / 3; }
            case "goto" -> {
                var l = p.serverLevel();
                var r = l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
                var f = l.getChunkSource().getGenerator().findNearestMapStructure(l, net.minecraft.core.HolderSet.direct(r.wrapAsHolder(r.get(Freight.id(a[1])))), BlockPos.ZERO, 100, false);
                Freight.LOG.info("[shots] {} at {}", a[1], f == null ? null : f.getFirst());
                if (f != null) { found = f.getFirst().offset(8, 0, 8); boolean air = a[1].startsWith("air"); p.teleportTo(l, found.getX() - 22, air ? 210 : 82, found.getZ() - 26, java.util.Set.of(), -38, 24); }
            }
            case "report" -> {
                var l = p.serverLevel();
                for (BlockPos q : BlockPos.betweenClosed(found.getX() - 24, 50, found.getZ() - 24, found.getX() + 24, 230, found.getZ() + 24)) if (l.getBlockEntity(q) instanceof DockBlockEntity x) { x.look(); p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR); p.teleportTo(l, q.getX() - 24, q.getY() + 12, q.getZ() - 22, java.util.Set.of(), -45, 22); Freight.LOG.info("[shots] {} {} at {} lane {} {}", x.name, x.natural, q, x.lane, x.blocked); x.show(DockBlockEntity.Phase.MOORED, l.getGameTime(), x.lane); x.busy = l.getGameTime() + 100_000; x.changed(); }
            }
            case "admin" -> DockNet.admin(p);
            case "water" -> { d.book().open.clear(); d.book().open.add(new Orders.Order("minecraft:water", true, 6000, 0, 1, Long.MAX_VALUE, "minecraft:diamond_ore")); }
            case "tank" -> p.serverLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, at, null).fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 8000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            case "flow" -> Freight.LOG.info("[shots] {} phase {} orders {} till {} fee {} coming {}", d.name, d.phase, d.book().open.stream().map(x -> x.done + "/" + x.amount).toList(), d.till.all(), d.purse.count(), Harbor.of(s).coming(d.here()));
            case "near" -> Config.NEAREST.set(10);
            case "huge" -> Config.testHuge = 100;
            default -> {}
        }
    }

    private Scenes() {}
}
