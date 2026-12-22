package dev.trey.tfmgpetro.tank;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import dev.trey.tfmgpetro.Config;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Clicking a side of a tank adds a whole layer there if you carry enough. Sneak to place a single block. */
public class LargeTankItem extends BlockItem {
    public LargeTankItem(Block block, Properties properties) { super(block, properties); }

    @Override
    public InteractionResult place(BlockPlaceContext ctx) {
        InteractionResult layer = placeLayer(ctx);
        return layer != null ? layer : super.place(ctx);
    }

    /** Null means: do the normal single placement. */
    private InteractionResult placeLayer(BlockPlaceContext ctx) {
        Player player = ctx.getPlayer();
        Level level = ctx.getLevel();
        if (player == null || player.isShiftKeyDown() || ctx.replacingClickedOnBlock()) return null;
        Direction side = ctx.getClickedFace();
        LargeTankBlockEntity tank = TankIndex.of(level).get(ctx.getClickedPos().relative(side.getOpposite()));
        if (tank == null || tank.box == null) return null;
        TankBox layer = tank.box.layerOutside(side);
        TankBox grown = tank.box.bounds(layer);
        int need = (int) layer.volume();
        if (need == 1 || grown.w() > Config.maxTankWidth() || grown.d() > Config.maxTankWidth() || grown.h() > Config.maxTankHeight()) return null;
        if (layer.y() < level.getMinBuildHeight() || layer.maxY() >= level.getMaxBuildHeight()) return null;

        int have = player.getInventory().countItem(this);
        if (!player.isCreative() && have < need) {
            if (level.isClientSide) player.displayClientMessage(
                    Component.translatable("tfmgpetro.large_tank.need", need, have).withStyle(ChatFormatting.YELLOW), true);
            return null;
        }
        if (!level.getEntitiesOfClass(LivingEntity.class, layer.aabb(), e -> e.blocksBuilding && !e.isSpectator()).isEmpty()) return null;
        Collection<BlockPos> cells = TankBuilder.list(layer);
        for (BlockPos p : cells) {
            if (!level.isLoaded(p) || !level.getBlockState(p).canBeReplaced() || !level.mayInteract(player, p)) return null;
        }
        if (level.isClientSide) return InteractionResult.SUCCESS;

        List<BlockSnapshot> before = new ArrayList<>(need);
        for (BlockPos p : cells) before.add(BlockSnapshot.create(level.dimension(), level, p));
        if (EventHooks.onMultiBlockPlace(player, before, side)) return InteractionResult.FAIL; // claims and protection
        BlockState state = getBlock().defaultBlockState();
        for (BlockPos p : cells) level.setBlock(p, state, Block.UPDATE_ALL);
        if (!player.isCreative()) player.getInventory().clearOrCountMatchingItems(s -> s.is(this), need, player.inventoryMenu.getCraftSlots());
        SoundType sound = state.getSoundType();
        level.playSound(null, ctx.getClickedPos(), sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 5; i++) lines.add(Component.translatable("tfmgpetro.large_tank.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
