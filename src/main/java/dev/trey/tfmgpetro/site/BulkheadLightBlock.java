package dev.trey.tfmgpetro.site;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A lamp in a cage for walls, ceilings and floors. Shines unless it gets a redstone signal. */
public class BulkheadLightBlock extends Block implements IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public BulkheadLightBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LIT, true));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIT); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) { case NORTH -> box(4, 3, 11, 12, 13, 16); case SOUTH -> box(4, 3, 0, 12, 13, 5); case WEST -> box(11, 3, 4, 16, 13, 12); case EAST -> box(0, 3, 4, 5, 13, 12); case UP -> box(4, 0, 3, 12, 5, 13); case DOWN -> box(4, 11, 3, 12, 16, 13); };
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace()).setValue(LIT, !c.getLevel().hasNeighborSignal(c.getClickedPos())); }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos p, Block block, BlockPos from, boolean moving) {
        boolean on = !level.hasNeighborSignal(p);
        if (!level.isClientSide && s.getValue(LIT) != on) level.setBlock(p, s.setValue(LIT, on), Block.UPDATE_CLIENTS);
    }
}
