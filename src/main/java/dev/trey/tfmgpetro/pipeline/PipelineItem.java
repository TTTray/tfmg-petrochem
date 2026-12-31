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

/** Places like a Create pipe. Sneak and click a line to lay a stretch straight on from its end. */
public class PipelineItem extends BlockItem {

    public PipelineItem(Block block, Properties p) { super(block, p); }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        // Like any block, one where you click. Sneaking on a line adds a stretch to its end instead.
        if (c.getPlayer() == null || !c.getPlayer().isSecondaryUseActive() || !LineEnd.isLine(c)) {
            BlockPos against = LineEnd.clicked(c);
            // Block updates of an item click come after the click, so the pipe is told now what it was put against.
            if (c.getLevel() instanceof ServerLevel && Pipelines.isPipe(c.getLevel().getBlockState(against).getBlock()))
                PipelineBlock.PUT_AGAINST.put(c.getClickedPos().asLong(), new PipelineBlock.Put(c.getClickedFace().getOpposite(), false));
            boolean middle = c.getLevel() instanceof ServerLevel s && c.getPlayer() != null && PipelineData.of(s).isPipe(against) && !PipelineData.of(s).canJoin(against);
            InteractionResult r = super.place(c);
            if (r.consumesAction() && !middle && c.getLevel() instanceof ServerLevel s && againstTank(s, c.getClickedPos())) LineEnd.say(s, c.getPlayer(), "no_terminal");
            if (r.consumesAction() && middle) c.getPlayer().displayClientMessage(Component.translatable("tfmgpetro.pipeline.branch").withStyle(ChatFormatting.YELLOW), true);
            if (r.consumesAction() && c.getLevel() instanceof ServerLevel s && c.getPlayer() != null) BuriedPipeBlock.bury(s, c.getClickedPos(), c.getPlayer().getOffhandItem(), c.getPlayer());
            if (!r.consumesAction()) PipelineBlock.PUT_AGAINST.remove(c.getClickedPos().asLong());
            return r;
        }
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        Player player = c.getPlayer();
        LineEnd end = LineEnd.find(level, c);
        if (end == null) {
            LineEnd.sayBlocked(level, player, c);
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
            PipelineBlock.PUT_AGAINST.put(p.asLong(), new PipelineBlock.Put(ahead.getOpposite(), true));
            level.setBlock(p, state, Block.UPDATE_ALL);
            BuriedPipeBlock.bury(level, p, player.getOffhandItem(), player);
        }
        c.getItemInHand().consume(cells.size(), player);
        var sound = state.getSoundType();
        level.playSound(null, end.next(), sound.getPlaceSound(), SoundSource.BLOCKS, 1, sound.getPitch() * 0.8F);
        return InteractionResult.CONSUME;
    }

    /** Its open end meets a tank or a machine: that looks joined, but only a terminal lets anything in or out. */
    private static boolean againstTank(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof PipelineBlock)) return false;
        for (Direction d : Direction.values()) if (s.getValue(PipelineBlock.side(d)) && !Pipelines.goesOn(level.getBlockState(p.relative(d)))
                && level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, p.relative(d), d.getOpposite()) != null) return true;
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (int i = 1; i <= 4; i++) lines.add(Component.translatable("tfmgpetro.pipeline.tip" + i).withStyle(ChatFormatting.GRAY));
    }
}
