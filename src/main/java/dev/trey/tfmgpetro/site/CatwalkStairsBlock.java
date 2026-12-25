package dev.trey.tfmgpetro.site;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** Stairs of open grating. A railing on each side that has no more stairs next to it. */
public class CatwalkStairsBlock extends Block implements IWrenchable {
    /** The way up. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right");
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
    static {
        SHAPES.put(Direction.NORTH, Shapes.or(box(0, 6, 8, 16, 8, 16), box(0, 14, 0, 16, 16, 8)));
        SHAPES.put(Direction.SOUTH, Shapes.or(box(0, 6, 0, 16, 8, 8), box(0, 14, 8, 16, 16, 16)));
        SHAPES.put(Direction.WEST, Shapes.or(box(8, 6, 0, 16, 8, 16), box(0, 14, 0, 8, 16, 16)));
        SHAPES.put(Direction.EAST, Shapes.or(box(0, 6, 0, 8, 8, 16), box(8, 14, 0, 16, 16, 16)));
    }

    public CatwalkStairsBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(LEFT, true).setValue(RIGHT, true).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LEFT, RIGHT, Dyeable.COLOR); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPES.get(s.getValue(FACING)); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return rails(defaultBlockState().setValue(FACING, c.getHorizontalDirection()), c.getLevel(), c.getClickedPos()); }
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) { return rails(s, l, p); }

    private static BlockState rails(BlockState s, BlockGetter l, BlockPos p) {
        Direction f = s.getValue(FACING);
        return s.setValue(LEFT, !same(s, l.getBlockState(p.relative(f.getCounterClockWise())))).setValue(RIGHT, !same(s, l.getBlockState(p.relative(f.getClockWise()))));
    }

    private static boolean same(BlockState s, BlockState o) { return o.is(s.getBlock()) && o.getValue(FACING) == s.getValue(FACING); }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }
}
