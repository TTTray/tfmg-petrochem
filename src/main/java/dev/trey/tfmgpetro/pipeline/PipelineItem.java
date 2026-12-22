package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.Config;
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

    public PipelineItem(Block block, Properties p) { super(block, p); }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        if (!LineEnd.wants(c)) {
            BlockPos against = LineEnd.clicked(c);
            // Block updates of an item click come after the click, so the pipe is told now what it was put against.
            if (c.getLevel() instanceof ServerLevel && c.getLevel().getBlockState(against).getBlock() instanceof PipelineBlock)
                PipelineBlock.PUT_AGAINST.put(c.getClickedPos().asLong(), c.getClickedFace().getOpposite());
            InteractionResult r = super.place(c);
            if (!r.consumesAction()) PipelineBlock.PUT_AGAINST.remove(c.getClickedPos().asLong());
            return r;
        }
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = c.getPlayer();
        LineEnd end = LineEnd.find(level, c);
        if (end == null) {
            LineEnd.sayBlocked(level, player);
            return InteractionResult.FAIL;
        }
        Direction ahead = end.ahead();
        int most = player.isCreative() ? Config.pipesPerClick() : Math.min(Config.pipesPerClick(), c.getItemInHand().getCount());
        List<BlockPos> cells = new ArrayList<>();
        for (BlockPos p = end.next(); cells.size() < most && level.isLoaded(p) && !level.isOutsideBuildHeight(p)
                && level.getBlockState(p).canBeReplaced() && level.mayInteract(player, p); p = p.relative(ahead)) cells.add(p);
        List<BlockSnapshot> before = new ArrayList<>();
        for (BlockPos p : cells) before.add(BlockSnapshot.create(level.dimension(), level, p));
        if (cells.isEmpty() || EventHooks.onMultiBlockPlace(player, before, ahead)) return InteractionResult.FAIL;
        BlockState state = getBlock().getStateForPlacement(c);
        for (BlockPos p : cells) {
            PipelineBlock.PUT_AGAINST.put(p.asLong(), ahead.getOpposite());
            level.setBlock(p, state, Block.UPDATE_ALL);
        }
        c.getItemInHand().consume(cells.size(), player);
        var sound = state.getSoundType();
        level.playSound(null, end.next(), sound.getPlaceSound(), SoundSource.BLOCKS, 1, sound.getPitch() * 0.8F);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) lines.add(Component.translatable("tfmgpetro.pipeline.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
