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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A frame of beams to lay pipes on. Next to each other they become one wide frame, on top of each other a tall one. */
public class PipeRackBlock extends Block implements IWrenchable {
    /** The way the pipes run. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** A post at the end with the lower and the higher number; a beam on top. */
    public static final BooleanProperty LOW = BooleanProperty.create("low"), HIGH = BooleanProperty.create("high");

    public PipeRackBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z).setValue(LOW, true).setValue(HIGH, true).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(AXIS, LOW, HIGH, Dyeable.COLOR); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        boolean z = s.getValue(AXIS) == Direction.Axis.Z;
        VoxelShape v = z ? box(0, 12, 6, 16, 16, 10) : box(6, 12, 0, 10, 16, 16);
        if (s.getValue(LOW)) v = Shapes.or(v, z ? box(0, 0, 6, 4, 12, 10) : box(6, 0, 0, 10, 12, 4));
        return s.getValue(HIGH) ? Shapes.or(v, z ? box(12, 0, 6, 16, 12, 10) : box(6, 0, 12, 10, 12, 16)) : v;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return posts(defaultBlockState().setValue(AXIS, c.getHorizontalDirection().getAxis()), c.getLevel(), c.getClickedPos()); }
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState o, LevelAccessor l, BlockPos p, BlockPos q) { return posts(s, l, p); }

    private static BlockState posts(BlockState s, BlockGetter l, BlockPos p) {
        Direction to = s.getValue(AXIS) == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
        return s.setValue(LOW, !same(s, l.getBlockState(p.relative(to.getOpposite())))).setValue(HIGH, !same(s, l.getBlockState(p.relative(to))));
    }

    private static boolean same(BlockState s, BlockState o) { return o.is(s.getBlock()) && o.getValue(AXIS) == s.getValue(AXIS); }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }
}
