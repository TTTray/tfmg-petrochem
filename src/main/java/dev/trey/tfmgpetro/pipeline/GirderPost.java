package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.unit.BigPipeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.util.ArrayList;
import java.util.List;

/** A girder clicked on the underside of a pipe becomes a post that goes down to the ground, as far as the stack lasts. Sneaking places one, like any block. */
final class GirderPost {
    private static final int MOST = 64;
    /** Create's girder and TFMG's trusses; a pack can add more. */
    static final TagKey<Item> POSTS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "pipe_posts"));

    static void click(PlayerInteractEvent.RightClickBlock e) {
        Player player = e.getEntity();
        Level level = e.getLevel();
        if (e.getFace() != Direction.DOWN || player.isSecondaryUseActive() || !player.mayBuild() || !e.getItemStack().is(POSTS) || !(e.getItemStack().getItem() instanceof BlockItem item)) return;
        Block above = level.getBlockState(e.getPos()).getBlock();
        if (!Pipelines.isPipe(above) && !(above instanceof BigPipeBlock)) return;
        int most = player.isCreative() ? MOST : Math.min(MOST, e.getItemStack().getCount());
        List<BlockPos> cells = new ArrayList<>();
        BlockPos p = e.getPos().below();
        for (; cells.size() < most && level.isLoaded(p) && !level.isOutsideBuildHeight(p) && level.getBlockState(p).canBeReplaced() && level.mayInteract(player, p); p = p.below()) cells.add(p);
        // A survival stack may run out in midair. Still stop at a protected cell or the world limit.
        boolean spent = !player.isCreative() && cells.size() == e.getItemStack().getCount();
        if (cells.isEmpty() || !spent && (!level.isLoaded(p) || level.isOutsideBuildHeight(p) || level.getBlockState(p).canBeReplaced())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (!(level instanceof ServerLevel server)) return;
        List<BlockSnapshot> before = new ArrayList<>();
        for (BlockPos q : cells) before.add(BlockSnapshot.create(server.dimension(), server, q));
        if (EventHooks.onMultiBlockPlace(player, before, Direction.DOWN)) return;
        BlockState post = item.getBlock().defaultBlockState();
        if (post.hasProperty(BlockStateProperties.AXIS)) post = post.setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        for (BlockPos q : cells) {
            if (!server.getBlockState(q).canBeReplaced() || !server.setBlock(q, Block.updateFromNeighbourShapes(post, server, q), Block.UPDATE_ALL)) break;
            e.getItemStack().consume(1, player);
        }
        var sound = post.getSoundType(server, cells.getFirst(), player);
        server.playSound(null, cells.getFirst(), sound.getPlaceSound(), SoundSource.BLOCKS, 1, sound.getPitch() * 0.8F);
    }

    private GirderPost() {}
}
