package dev.trey.tfmgpetro.dcs;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/** The control room in the hand. Learns its plant from a screen or a computer. */
public class TabletItem extends Item {
    /** No block is ever down there: stands for "from the tablet" where a screen's place would be. */
    static final BlockPos NOWHERE = new BlockPos(0, -9999, 0);

    public TabletItem(Properties p) { super(p); }

    static int code(ItemStack s) { return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("Plant"); }

    /** The plant of the tablet somebody holds, null if it has none or is too far from its computer. */
    @Nullable
    static Plant held(ServerPlayer p) {
        for (InteractionHand h : InteractionHand.values()) if (p.getItemInHand(h).getItem() instanceof TabletItem && Dcs.of(p.server).plant(code(p.getItemInHand(h))) instanceof Plant x && reaches(p, x)) return x;
        return null;
    }

    private static boolean reaches(ServerPlayer p, Plant x) {
        int most = dev.trey.tfmgpetro.Config.tabletRange();
        return x.computer != null && (most == 0 || x.computer.dimension() == p.level().dimension() && p.distanceToSqr(x.computer.pos().getCenter()) <= (double) most * most);
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (!(c.getLevel().getBlockEntity(c.getClickedPos()) instanceof ScreenBlockEntity s)) return InteractionResult.PASS;
        if (!(c.getPlayer() instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        Plant x = s.main() == null ? s.plant() : s.main().plant();
        if (x == null) return InteractionResult.PASS;
        CompoundTag t = new CompoundTag();
        t.putInt("Plant", x.code);
        t.putString("Name", x.name);
        c.getItemInHand().set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        p.displayClientMessage(Component.translatable("tfmgpetro.tablet.linked", x.name).withStyle(ChatFormatting.GREEN), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            if (held(p) instanceof Plant x) DcsNet.openTablet(p, x);
            else p.displayClientMessage(Component.translatable(code(s) == 0 ? "tfmgpetro.tablet.none" : "tfmgpetro.tablet.lost").withStyle(ChatFormatting.YELLOW), true);
        }
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext c, List<Component> t, TooltipFlag f) {
        if (code(s) != 0) t.add(Component.literal(s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("Name") + "  " + code(s)).withStyle(ChatFormatting.AQUA));
    }
}
