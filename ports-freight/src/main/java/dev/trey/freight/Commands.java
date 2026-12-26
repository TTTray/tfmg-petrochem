package dev.trey.freight;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /freight balance and pay for everybody, admin, give, place and list for operators. */
final class Commands {
    /** How far the deck of a port is above the bottom of its structure. See tools/ports.py. */
    static final int DECK = 24;

    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(literal("freight")
                .then(literal("balance").executes(c -> say(c, bank() ? "You have " + Harbor.of(c.getSource().getServer()).balance(c.getSource().getPlayerOrException().getUUID()) + " " + Config.CREDITS.get() : "There are no accounts here, money is things")))
                .then(literal("pay").then(argument("player", EntityArgument.player()).then(argument("amount", IntegerArgumentType.integer(1)).executes(Commands::pay))))
                .then(literal("contracts").executes(Commands::contracts))
                .then(literal("admin").requires(s -> s.hasPermission(2)).executes(c -> { DockNet.admin(c.getSource().getPlayerOrException()); return 1; }))
                .then(literal("give").requires(s -> s.hasPermission(2)).then(argument("player", EntityArgument.player()).then(argument("amount", IntegerArgumentType.integer()).executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                    Harbor.of(p.server).bank(p.getUUID(), IntegerArgumentType.getInteger(c, "amount"));
                    return say(c, p.getGameProfile().getName() + " has " + Harbor.of(p.server).balance(p.getUUID()) + " " + Config.CREDITS.get());
                }))))
                .then(literal("list").requires(s -> s.hasPermission(2)).executes(c -> {
                    Harbor.of(c.getSource().getServer()).docks().forEach((p, i) -> say(c, i.name() + (i.air() ? ", air dock at " : ", boat dock at ") + p.pos().toShortString() + (i.ownerName().isEmpty() ? "" : ", " + i.ownerName())));
                    return Harbor.of(c.getSource().getServer()).docks().size();
                }))
                .then(literal("place").requires(s -> s.hasPermission(2)).then(literal("port").executes(c -> place(c, false))).then(literal("airport").executes(c -> place(c, true)))));
    }

    private static boolean bank() { return Money.mode() == Money.Mode.BANK; }

    private static int say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), false);
        return 1;
    }

    private static int pay(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer from = c.getSource().getPlayerOrException(), to = EntityArgument.getPlayer(c, "player");
        int n = IntegerArgumentType.getInteger(c, "amount");
        if (!bank() || from == to || !Money.take(from, Money.BANK, n)) { c.getSource().sendFailure(Component.literal(bank() ? from == to ? "That is you" : "You do not have that much" : "There are no accounts here, money is things")); return 0; }
        Harbor.of(from.server).bank(to.getUUID(), n);
        to.sendSystemMessage(Component.literal(from.getGameProfile().getName() + " sent you " + n + " " + Config.CREDITS.get()));
        return say(c, "Sent " + n + " " + Config.CREDITS.get() + " to " + to.getGameProfile().getName());
    }

    private static int contracts(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        Harbor h = Harbor.of(p.server);
        h.tidy(p.server);
        var l = h.of(p.getUUID());
        if (l.isEmpty()) say(c, "You have no contracts. Every dock has a list of them");
        for (Harbor.Contract x : l) say(c, x.crates + " crates of " + x.goods + (x.ship == null ? ", to be loaded at " + x.fromName + ", " + x.from.getX() + " " + x.from.getZ() : ", loaded") + ", for " + x.toName + " at " + x.to.getX() + " " + x.to.getZ() + ", " + Math.round(x.pays) + " " + Money.name(x.pay) + ", days left: " + (x.until - Orders.day(p.server)));
        return l.size();
    }

    private static int place(CommandContext<CommandSourceStack> c, boolean air) {
        ServerLevel l = c.getSource().getLevel();
        BlockPos p = BlockPos.containing(c.getSource().getPosition());
        // A port's deck lies just above the sea; one in the sky is where you stand.
        BlockPos deck = air ? p.below() : p.atY(l.getSeaLevel());
        if (!place(l, deck, air, Rotation.getRandom(l.random))) { c.getSource().sendFailure(Component.literal("Its structure is missing")); return 0; }
        return say(c, (air ? "An airport" : "A port") + " stands at " + deck.toShortString());
    }

    static boolean place(ServerLevel l, BlockPos deck, boolean air, Rotation r) {
        StructureTemplate t = l.getStructureManager().get(Freight.id(air ? "airport" : "port")).orElse(null);
        if (t == null) return false;
        Vec3i size = t.getSize();
        StructurePlaceSettings s = new StructurePlaceSettings().setRotation(r).setRotationPivot(new BlockPos(size.getX() / 2, 0, size.getZ() / 2)).addProcessor(BlockIgnoreProcessor.STRUCTURE_AND_AIR);
        BlockPos at = deck.offset(-size.getX() / 2, air ? -Ports.AIR_DECK : -DECK, -size.getZ() / 2);
        return t.placeInWorld(l, at, at, s, l.random, 2);
    }

    /** Heights in the structures. */
    static final class Ports { static final int AIR_DECK = 4; }

    private Commands() {}
}
