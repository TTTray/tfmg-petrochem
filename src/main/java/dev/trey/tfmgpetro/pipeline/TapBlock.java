package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.plant.ValuePanel;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Bolted to the side of a pipeline pipe: takes part of what passes. FACING is its open end, away from the pipeline. */
public class TapBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public TapBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FACING).getAxis() == Direction.Axis.Z ? box(2, 2, 0, 14, 16, 16) : box(0, 2, 2, 16, 16, 14); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new TapBlockEntity(p, s); }

    /** Against the pipe you click, else against one next to it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction out = c.getClickedFace();
        if (out.getAxis().isVertical() || !Pipelines.isPipe(c.getLevel().getBlockState(c.getClickedPos().relative(out, -1)).getBlock())) {
            out = c.getHorizontalDirection().getOpposite();
            for (Direction d : Direction.Plane.HORIZONTAL) if (Pipelines.isPipe(c.getLevel().getBlockState(c.getClickedPos().relative(d)).getBlock())) out = d.getOpposite();
        }
        BlockState pipe = c.getLevel().getBlockState(c.getClickedPos().relative(out, -1));
        return defaultBlockState().setValue(FACING, out).setValue(Dyeable.COLOR, pipe.hasProperty(Dyeable.COLOR) ? pipe.getValue(Dyeable.COLOR) : 0);
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TapBlockEntity t) t.redstone(level.getBestNeighborSignal(pos));
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) { neighborChanged(s, level, pos, this, pos, moving); }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        ValuePanel.open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return !(level instanceof ServerLevel server) ? null : (l, p, st, be) -> {
            // The line has moved its oil just before, see PipelineData.
            if (be instanceof TapBlockEntity tap && server.getGameTime() % PipelineData.PERIOD == 1) tap.step(server);
        };
    }
}
