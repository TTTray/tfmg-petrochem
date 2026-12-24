package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** A pipe with earth or stone around it. Looks like the block it was covered with; for the line it is a pipe like any other. */
public class BuriedPipeBlock extends Block implements IWrenchable {
    public enum Cover implements StringRepresentable {
        DIRT(Blocks.DIRT), GRASS_BLOCK(Blocks.GRASS_BLOCK), COARSE_DIRT(Blocks.COARSE_DIRT), PODZOL(Blocks.PODZOL), MUD(Blocks.MUD), CLAY(Blocks.CLAY), SAND(Blocks.SAND), RED_SAND(Blocks.RED_SAND),
        GRAVEL(Blocks.GRAVEL), SNOW_BLOCK(Blocks.SNOW_BLOCK), STONE(Blocks.STONE), COBBLESTONE(Blocks.COBBLESTONE), DEEPSLATE(Blocks.DEEPSLATE), GRANITE(Blocks.GRANITE), DIORITE(Blocks.DIORITE),
        ANDESITE(Blocks.ANDESITE), SANDSTONE(Blocks.SANDSTONE), TERRACOTTA(Blocks.TERRACOTTA), NETHERRACK(Blocks.NETHERRACK), SMOOTH_STONE(Blocks.SMOOTH_STONE), STONE_BRICKS(Blocks.STONE_BRICKS),
        GRAY_CONCRETE(Blocks.GRAY_CONCRETE), BLACK_CONCRETE(Blocks.BLACK_CONCRETE);
        public final Block block;
        Cover(Block block) { this.block = block; }
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }

        @Nullable
        static Cover of(ItemStack stack) {
            if (stack.getItem() instanceof BlockItem i) for (Cover c : values()) if (c.block == i.getBlock()) return c;
            return null;
        }
    }

    public static final EnumProperty<Cover> COVER = EnumProperty.create("cover", Cover.class);

    public BuriedPipeBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(COVER, Cover.DIRT).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(COVER, Dyeable.COLOR); }
    @Override public SoundType getSoundType(BlockState s, LevelReader l, BlockPos p, @Nullable net.minecraft.world.entity.Entity e) { return s.getValue(COVER).block.defaultBlockState().getSoundType(); }
    @Override public MapColor getMapColor(BlockState s, BlockGetter l, BlockPos p, MapColor d) { return s.getValue(COVER).block.defaultMapColor(); }
    @Override public ItemStack getCloneItemStack(LevelReader l, BlockPos p, BlockState s) { return new ItemStack(Pipelines.PIPE_ITEM.get()); }

    /** The pipe and what lay around it. */
    @Override
    protected List<ItemStack> getDrops(BlockState s, LootParams.Builder b) {
        List<ItemStack> l = new ArrayList<>();
        l.add(new ItemStack(Pipelines.PIPE_ITEM.get()));
        l.add(new ItemStack(s.getValue(COVER).block));
        return l;
    }

    @Override protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) { if (level instanceof ServerLevel server) PipelineBlock.placed(server, pos, old); }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level instanceof ServerLevel server) PipelineBlock.taken(server, pos, next);
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (level instanceof ServerLevel server && (Pipelines.isEnd(block) || Pipelines.isEnd(level.getBlockState(from).getBlock()))) PipelineBlock.refresh(server, pos);
    }

    /** Puts one block of the stack around a pipe. False if it is no pipe or nothing to cover it with. */
    static boolean bury(ServerLevel level, BlockPos pos, ItemStack stack, @Nullable Player player) {
        Cover c = Cover.of(stack);
        BlockState s = level.getBlockState(pos);
        if (c == null || !(s.getBlock() instanceof PipelineBlock)) return false;
        level.setBlock(pos, Pipelines.BURIED.get().defaultBlockState().setValue(COVER, c).setValue(Dyeable.COLOR, s.getValue(Dyeable.COLOR)), Block.UPDATE_ALL);
        if (player != null) stack.consume(1, player);
        level.playSound(null, pos, c.block.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1, 0.8F);
        return true;
    }

    /** Digs the pipe out again. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos p = c.getClickedPos();
        level.setBlock(p, Pipelines.PIPE.get().defaultBlockState().setValue(Dyeable.COLOR, s.getValue(Dyeable.COLOR)), Block.UPDATE_ALL);
        PipelineBlock.refresh(level, p);
        for (Direction d : Direction.values()) if (level.isLoaded(p.relative(d))) PipelineBlock.refresh(level, p.relative(d));
        if (c.getPlayer() != null && !c.getPlayer().isCreative()) c.getPlayer().getInventory().placeItemBackInInventory(new ItemStack(s.getValue(COVER).block));
        IWrenchable.playRotateSound(level, p);
        return InteractionResult.SUCCESS;
    }
}
