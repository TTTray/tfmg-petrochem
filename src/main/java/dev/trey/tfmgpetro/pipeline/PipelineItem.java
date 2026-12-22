package dev.trey.tfmgpetro.pipeline;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.ArrayList;
import java.util.List;

/** Clicked against a pipe it lays a whole stretch straight on, until something is in the way or you run out. */
public class PipelineItem extends BlockItem {
    private static final int STRETCH = 32;

    public PipelineItem(Block block, Properties p) { super(block, p); }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        Direction ahead = c.getClickedFace();
        Level level = c.getLevel();
        Player player = c.getPlayer();
        BlockPos first = c.getClickedPos();
        boolean on = !c.replacingClickedOnBlock() && level.getBlockState(first.relative(ahead.getOpposite())).getBlock() instanceof PipelineBlock;
        if (player == null || player.isSecondaryUseActive() || !on) {
            InteractionResult r = super.place(c);
            if (r.consumesAction() && level instanceof ServerLevel server) PipelineBlock.connect(server, first, ahead.getOpposite());
            return r;
        }
        int most = player.isCreative() ? STRETCH : Math.min(STRETCH, c.getItemInHand().getCount());
        List<BlockPos> cells = new ArrayList<>();
        for (BlockPos p = first; cells.size() < most && level.isLoaded(p) && !level.isOutsideBuildHeight(p)
                && level.getBlockState(p).canBeReplaced() && level.mayInteract(player, p); p = p.relative(ahead)) cells.add(p);
        if (cells.isEmpty()) return InteractionResult.FAIL;
        if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
        List<BlockSnapshot> before = new ArrayList<>();
        for (BlockPos p : cells) before.add(BlockSnapshot.create(level.dimension(), level, p));
        if (EventHooks.onMultiBlockPlace(player, before, ahead)) return InteractionResult.FAIL;
        BlockState state = getBlock().getStateForPlacement(c);
        for (BlockPos p : cells) {
            level.setBlock(p, state, Block.UPDATE_ALL);
            PipelineBlock.connect(server, p, ahead.getOpposite());
        }
        c.getItemInHand().consume(cells.size(), player);
        var sound = state.getSoundType();
        level.playSound(null, first, sound.getPlaceSound(), SoundSource.BLOCKS, 1, sound.getPitch() * 0.8F);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) lines.add(Component.translatable("tfmgpetro.pipeline.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
