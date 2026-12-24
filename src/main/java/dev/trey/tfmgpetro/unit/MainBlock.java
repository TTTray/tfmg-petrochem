package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/** A piece of water main: two by two by two blocks. Part 0, the corner with the lowest numbers, stands for all of it. */
public class MainBlock extends Block implements EntityBlock, IWrenchable {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);

    public MainBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(PART, 0);
        for (var side : PipeBlock.PROPERTY_BY_DIRECTION.values()) s = s.setValue(side, false);
        registerDefaultState(s);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART); PipeBlock.PROPERTY_BY_DIRECTION.values().forEach(b::add); }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(PART) == 0 ? RenderShape.MODEL : RenderShape.INVISIBLE; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PART) == 0 ? new MainBlockEntity(p, s) : null; }

    static BlockPos corner(BlockState s, BlockPos p) { int i = s.getValue(PART); return p.offset(-(i & 1), -(i >> 1 & 1), -(i >> 2 & 1)); }
    static BlockPos at(BlockPos corner, int i) { return corner.offset(i & 1, i >> 1 & 1, i >> 2 & 1); }

    /** Shows an arm wherever another piece lines up. */
    static void arms(Level level, BlockPos corner) {
        BlockState s = level.getBlockState(corner);
        if (!(s.getBlock() instanceof MainBlock)) return;
        BlockState n = s;
        for (Direction d : Direction.values()) {
            BlockState o = level.getBlockState(corner.relative(d, 2));
            n = n.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), o.getBlock() instanceof MainBlock && o.getValue(PART) == 0);
        }
        if (n != s) level.setBlock(corner, n, Block.UPDATE_CLIENTS);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!now.is(this) && !level.isClientSide && !moving) {
            BlockPos c = corner(s, p);
            Mains.loosen(level, c);
            boolean mine = p.equals(c) || level.getBlockState(c).is(this);
            super.onRemove(s, level, p, now, false);
            if (mine) popResource(level, p, Units.MAIN_ITEM.get().getDefaultInstance());
            // The corner goes first, so the rest knows that the item has been given out.
            if (level.getBlockState(c).is(this)) level.setBlock(c, Blocks.AIR.defaultBlockState(), UPDATE_ALL | UPDATE_SUPPRESS_DROPS | 64);
            for (int i = 1; i < 8; i++) if (level.getBlockState(at(c, i)).is(this)) level.setBlock(at(c, i), Blocks.AIR.defaultBlockState(), UPDATE_ALL | 64);
            for (Direction d : Direction.values()) arms(level, c.relative(d, 2));
            return;
        }
        super.onRemove(s, level, p, now, moving);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!level.isClientSide && Mains.at(level, p) instanceof Mains.Net n) player.displayClientMessage(n.isEmpty() ? Component.translatable("tfmgpetro.main.empty", n.size())
                : Component.translatable("tfmgpetro.main.holds", n.getFluidInTank(0).getHoverName(), n.getFluidInTank(0).getAmount(), n.getTankCapacity(0), n.size()), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
