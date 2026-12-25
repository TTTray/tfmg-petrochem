package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.steel.Dyeable;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** The foot of a stack: fuel flanges, and a control box in front where redstone turns the flare down. As wide as what stands on it. */
public class FlareBaseBlock extends FlareStackBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape SLIM = box(0, 0, 0, 16, 16, 16), HULL = box(-14, 0, -14, 30, 16, 30);

    public FlareBaseBlock(Properties p) {
        super(p, false);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(POWERED, false).setValue(FlareCapBlock.WIDE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(GLOW, Dyeable.COLOR, FACING, POWERED, FlareCapBlock.WIDE);
    }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FlareCapBlock.WIDE) ? HULL : SLIM; }

    private static boolean carriesHull(BlockState above) { return above.getBlock() instanceof FlareStackBlock f && f.isHull(); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return super.getStateForPlacement(c).setValue(FACING, c.getHorizontalDirection().getOpposite())
                .setValue(FlareCapBlock.WIDE, carriesHull(c.getLevel().getBlockState(c.getClickedPos().above())));
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return d == Direction.UP ? s.setValue(FlareCapBlock.WIDE, carriesHull(n)) : s;
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(s, level, pos, old, moving);
        if (!level.isClientSide) FlareInletBlock.arrange(level, pos, s.getValue(FlareCapBlock.WIDE));
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (!level.isClientSide && !next.is(this)) FlareInletBlock.arrange(level, pos, false);
    }

    /** How far redstone turns the flare down: 0 full blast, 15 shut. Read at the base and, if it is wide, at its flanges. */
    static int signal(Level level, BlockPos pos, BlockState s) {
        int most = level.getBestNeighborSignal(pos);
        if (s.getValue(FlareCapBlock.WIDE)) for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos p = pos.relative(d);
            if (level.getBlockState(p).getBlock() instanceof FlareInletBlock) most = Math.max(most, level.getBestNeighborSignal(p));
        }
        return Math.min(15, most);
    }

    /** Dust runs up to the control box. */
    @Override
    public boolean canConnectRedstone(BlockState s, BlockGetter level, BlockPos pos, @Nullable Direction side) { return side == s.getValue(FACING).getOpposite(); }

    /** Turns the control box to the next side. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }
}
