package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.ArrayList;
import java.util.List;

/** Steel lattice that carries pipes: a tower to stand under them, or a truss that runs along below them across a gap. */
public class TrestleBlock extends Block implements IWrenchable {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    private static final VoxelShape TOWER = box(2, 0, 2, 14, 16, 14), ALONG_Z = Shapes.or(box(1, 0, 0, 3, 16, 16), box(13, 0, 0, 15, 16, 16), box(1, 13, 0, 15, 16, 16)),
            ALONG_X = Shapes.or(box(0, 0, 1, 16, 16, 3), box(0, 0, 13, 16, 16, 15), box(0, 13, 1, 16, 16, 15));
    public final boolean tower;

    public TrestleBlock(Properties p, boolean tower) {
        super(p);
        this.tower = tower;
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AXIS, Dyeable.COLOR); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return tower ? TOWER : s.getValue(AXIS) == Direction.Axis.Z ? ALONG_Z : ALONG_X; }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    /** Goes on like the one it is put against. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState o = c.getLevel().getBlockState(c.getClickedPos().relative(c.getClickedFace().getOpposite()));
        return o.is(this) ? o : defaultBlockState().setValue(AXIS, c.getHorizontalDirection().getAxis());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** Clicked on the underside of a pipe the tower goes all the way down to the ground, as far as the stack lasts. */
    public static class TowerItem extends BlockItem {
        private static final int MOST = 64;
        public TowerItem(Block b, Properties p) { super(b, p); }

        @Override
        public InteractionResult place(BlockPlaceContext c) {
            Player player = c.getPlayer();
            Level level = c.getLevel();
            if (player == null || player.isSecondaryUseActive() || c.getClickedFace() != Direction.DOWN || !Pipelines.isPipe(level.getBlockState(c.getClickedPos().above()).getBlock())) return super.place(c);
            if (!(level instanceof ServerLevel)) return InteractionResult.SUCCESS;
            int most = player.isCreative() ? MOST : Math.min(MOST, c.getItemInHand().getCount());
            List<BlockPos> cells = new ArrayList<>();
            BlockPos p = c.getClickedPos();
            for (; cells.size() < most && level.isLoaded(p) && !level.isOutsideBuildHeight(p) && level.getBlockState(p).canBeReplaced() && level.mayInteract(player, p); p = p.below()) cells.add(p);
            // Nothing below within reach: one, like any block, instead of a pillar into the void.
            if (!level.isLoaded(p) || level.isOutsideBuildHeight(p) || level.getBlockState(p).canBeReplaced()) return super.place(c);
            List<BlockSnapshot> before = new ArrayList<>();
            for (BlockPos q : cells) before.add(BlockSnapshot.create(level.dimension(), level, q));
            if (cells.isEmpty() || EventHooks.onMultiBlockPlace(player, before, Direction.DOWN)) return InteractionResult.FAIL;
            BlockState s = getBlock().defaultBlockState();
            for (BlockPos q : cells) level.setBlock(q, s, Block.UPDATE_ALL);
            c.getItemInHand().consume(cells.size(), player);
            level.playSound(null, c.getClickedPos(), s.getSoundType().getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.8F);
            return InteractionResult.CONSUME;
        }
    }
}
