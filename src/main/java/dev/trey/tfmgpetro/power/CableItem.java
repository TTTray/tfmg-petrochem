package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Click one pylon, then the next: the wire goes on from pylon to pylon until you sneak and click. */
public class CableItem extends Item {
    private static final Map<UUID, GlobalPos> FROM = new HashMap<>();

    public CableItem(Properties p) { super(p); }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        BlockState s = c.getLevel().getBlockState(c.getClickedPos());
        if (!(s.getBlock() instanceof PylonBlock) || c.getPlayer() == null || !c.getPlayer().mayBuild()) return InteractionResult.PASS;
        if (c.getLevel() instanceof ServerLevel l) {
            if (c.getPlayer().isSecondaryUseActive()) {
                FROM.remove(c.getPlayer().getUUID());
                say(c.getPlayer(), "ended", ChatFormatting.GRAY);
            } else click(l, PylonBlock.foot(s, c.getClickedPos()), c.getPlayer(), c.getItemInHand(), false);
        }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    private static void say(Player p, String key, ChatFormatting k, Object... args) { p.displayClientMessage(Component.translatable("tfmgpetro.pylon." + key, args).withStyle(k), true); }

    /** @param placed the pylon was just put up; then nothing is said if there is no line to go on with */
    static void click(ServerLevel l, BlockPos foot, Player p, ItemStack cable, boolean placed) {
        GlobalPos from = FROM.get(p.getUUID());
        boolean begins = from == null || !from.dimension().equals(l.dimension()) || Grid.of(l).node(from.pos()) == null;
        if (begins || placed && from.pos().distSqr(foot) > (double) Config.lineSpan() * Config.lineSpan()) {
            if (!begins) say(p, "far", ChatFormatting.YELLOW, Config.lineSpan());
            else {
                FROM.put(p.getUUID(), GlobalPos.of(l.dimension(), foot));
                say(p, "begun", ChatFormatting.AQUA);
            }
            return;
        }
        int n = Grid.cables(from.pos(), foot);
        if (!p.hasInfiniteMaterials() && cable.getCount() < n) { say(p, "cable", ChatFormatting.YELLOW, n); return; }
        String no = Grid.of(l).join(l, from.pos(), foot);
        if (no.equals("same")) {
            FROM.remove(p.getUUID());
            say(p, "ended", ChatFormatting.GRAY);
            return;
        }
        if (!no.isEmpty()) {
            say(p, no, ChatFormatting.YELLOW, Config.lineSpan());
            if (no.equals("joined")) FROM.put(p.getUUID(), GlobalPos.of(l.dimension(), foot));
            return;
        }
        cable.consume(n, p);
        FROM.put(p.getUUID(), GlobalPos.of(l.dimension(), foot));
        say(p, "done", ChatFormatting.GREEN, n);
        l.playSound(null, foot, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1, 0.8F);
    }
}
