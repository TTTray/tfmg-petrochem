package dev.trey.tfmgpetro.power;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Poles and pylons: what wires hang on. Strung like the chain conveyors of Create: with Power Line Cable click one, then the next, at any angle;
 * the same two again take the wire off. One that is set up is strung to the last one, or to the nearest, by itself.
 */
public interface Strung {
    int MOST = 6;
    /** Ticks after which a wire somebody began is forgotten. */
    int PATIENCE = 6000;

    /** Blocks between two of them at most. */
    int span();
    BlockPos footOf(BlockState s, BlockPos p);
    /** Where its wires go; null if none of this kind stands there. */
    @Nullable List<BlockPos> wires(Level l, BlockPos foot);
    void join(ServerLevel l, BlockPos a, BlockPos b);
    void part(ServerLevel l, BlockPos a, BlockPos b);
    /** The nearest other one a wire would reach, with room for it. */
    @Nullable BlockPos nearest(ServerLevel l, BlockPos foot);

    /** Where a wire begins. */
    record From(GlobalPos at, Strung kind, long when) {
        public boolean good(Level l) { return at.dimension().equals(l.dimension()) && Math.abs(l.getGameTime() - when) < PATIENCE && kind.wires(l, at.pos()) != null; }
    }
    /** What a player with cable clicked, and the one a player set up last or pointed at with another in the hand. */
    Map<UUID, From> FROM = new HashMap<>(), LAST = new HashMap<>();

    static int cables(BlockPos a, BlockPos b) { return Math.max(1, (int) Math.ceil(Math.sqrt(a.distSqr(b)) / 16)); }
    static int has(Player p) { return p.hasInfiniteMaterials() ? Integer.MAX_VALUE : p.getInventory().countItem(Power.CABLE.get()); }
    static int away(BlockPos a, BlockPos b) { return (int) Math.ceil(Math.sqrt(a.distSqr(b))); }
    private static void pay(Player p, int n) {
        Inventory v = p.getInventory();
        if (!p.hasInfiniteMaterials()) for (int i = 0; i < v.getContainerSize() && n > 0; i++) if (v.getItem(i).is(Power.CABLE.get())) { int k = Math.min(n, v.getItem(i).getCount()); v.getItem(i).shrink(k); n -= k; }
    }
    /** @param to null drops it there */
    static void give(Level l, BlockPos p, @Nullable Player to, int n) {
        for (int k; n > 0; n -= k) {
            ItemStack s = new ItemStack(Power.CABLE.get(), k = Math.min(n, 64));
            if (to != null) to.getInventory().placeItemBackInInventory(s); else Block.popResource(l, p, s);
        }
    }

    /** What would happen with a wire from one to the other: "" it hangs, "joined" it comes off, or the reason why not. Both sides ask this. */
    static String why(Level l, Strung a, BlockPos from, Strung b, BlockPos to, int cable) {
        if (a != b) return "kinds";
        if (from.equals(to)) return "same";
        List<BlockPos> x = a.wires(l, from), y = b.wires(l, to);
        if (x == null || y == null) return "gone";
        if (x.contains(to)) return "joined";
        if (from.distSqr(to) > (double) a.span() * a.span()) return "far";
        if (x.size() >= MOST || y.size() >= MOST) return "many";
        return cable < cables(from, to) ? "cable" : "";
    }
    static Component reason(String why, Strung k, BlockPos from, BlockPos to) {
        return (why.equals("far") ? Component.translatable("tfmgpetro.string.far", away(from, to), k.span()) : why.equals("cable") ? Component.translatable("tfmgpetro.string.cable", cables(from, to)) : Component.translatable("tfmgpetro.string." + why, MOST)).withStyle(ChatFormatting.YELLOW);
    }
    private static void say(Player p, String key, ChatFormatting k, Object... args) { p.displayClientMessage(Component.translatable("tfmgpetro.string." + key, args).withStyle(k), true); }

    private static From here(Level l, BlockPos foot, Strung k) { return new From(GlobalPos.of(l.dimension(), foot.immutable()), k, l.getGameTime()); }

    /** Click with cable in the hand. */
    static void click(ServerLevel l, BlockPos foot, Strung k, Player p, boolean ends) {
        UUID id = p.getUUID();
        From f = FROM.get(id), now = here(l, foot, k);
        if (ends) { FROM.remove(id); say(p, "ended", ChatFormatting.GRAY); return; }
        LAST.put(id, now);
        if (f == null || !f.good(l)) { FROM.put(id, now); say(p, "begun", ChatFormatting.AQUA, k.span()); return; }
        BlockPos from = f.at.pos();
        String why = why(l, f.kind, from, k, foot, has(p));
        switch (why) {
            case "" -> {
                int n = cables(from, foot);
                k.join(l, from, foot);
                pay(p, n);
                FROM.put(id, now);
                say(p, "done", ChatFormatting.GREEN, n);
                l.playSound(null, foot, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1, 0.9F);
            }
            case "joined" -> {
                k.part(l, from, foot);
                if (!p.hasInfiniteMaterials()) give(l, foot, p, cables(from, foot));
                FROM.remove(id);
                say(p, "parted", ChatFormatting.AQUA);
                l.playSound(null, foot, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1, 0.9F);
            }
            case "same" -> { FROM.remove(id); say(p, "ended", ChatFormatting.GRAY); }
            default -> p.displayClientMessage(reason(why, k, from, foot), true);
        }
    }

    /** Click on one with another of its kind in the hand: the next one goes to this. */
    static void point(ServerLevel l, BlockPos foot, Strung k, Player p) { LAST.put(p.getUUID(), here(l, foot, k)); say(p, "next", ChatFormatting.AQUA, k.span()); }

    /** One was set up. Sneaking leaves it alone. */
    static void placed(ServerLevel l, BlockPos foot, Strung k, Player p) {
        UUID id = p.getUUID();
        From f = LAST.get(id), now = here(l, foot, k);
        LAST.put(id, now);
        if (FROM.containsKey(id)) FROM.put(id, now);
        if (p.isSecondaryUseActive()) { say(p, "alone", ChatFormatting.GRAY); return; }
        BlockPos from = f != null && f.good(l) && f.kind == k && (why(l, k, f.at.pos(), k, foot, Integer.MAX_VALUE).isEmpty()) ? f.at.pos() : k.nearest(l, foot);
        if (from == null) {
            if (f != null && f.good(l) && f.kind == k) p.displayClientMessage(reason(why(l, k, f.at.pos(), k, foot, Integer.MAX_VALUE), k, f.at.pos(), foot), true);
            else say(p, "first", ChatFormatting.AQUA, k.span());
            return;
        }
        String why = why(l, k, from, k, foot, has(p));
        if (!why.isEmpty()) { p.displayClientMessage(reason(why, k, from, foot), true); return; }
        k.join(l, from, foot);
        pay(p, cables(from, foot));
        say(p, "hung", ChatFormatting.GREEN, away(from, foot), cables(from, foot));
        l.playSound(null, foot, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1, 0.9F);
    }

    // ---- the player who clicks sees the wire before it hangs; the client keeps its own note of where it began

    From[] MINE = {null};
    static void mine(Level l, BlockPos foot, Strung k, Player p, boolean ends) {
        From f = MINE[0];
        if (ends) MINE[0] = null;
        else if (f == null || !f.good(l)) MINE[0] = here(l, foot, k);
        else switch (why(l, f.kind, f.at.pos(), k, foot, has(p))) { case "" -> MINE[0] = here(l, foot, k); case "joined", "same" -> MINE[0] = null; default -> {} }
    }
}
