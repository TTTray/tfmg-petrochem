package dev.trey.tfmgpetro.dcs;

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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Redstone in and out of the control system: gives its signal at the front, reads the other sides. */
public class ControlBoxBlock extends Block implements IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty OUT = BlockStateProperties.POWER;

    public ControlBoxBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OUT, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, OUT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getNearestLookingDirection().getOpposite()); }
    @Override protected boolean isSignalSource(BlockState s) { return true; }
    @Override protected int getSignal(BlockState s, BlockGetter l, BlockPos p, Direction d) { return d == s.getValue(FACING).getOpposite() ? s.getValue(OUT) : 0; }
    @Override protected int getDirectSignal(BlockState s, BlockGetter l, BlockPos p, Direction d) { return getSignal(s, l, p, d); }

    static int in(Level level, BlockPos p) {
        int most = 0;
        for (Direction d : Direction.values()) if (d != level.getBlockState(p).getValue(FACING)) most = Math.max(most, level.getSignal(p.relative(d), d));
        return most;
    }

    static void out(Level level, BlockPos p, int signal) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof ControlBoxBlock) || s.getValue(OUT) == signal) return;
        level.setBlock(p, s.setValue(OUT, signal), UPDATE_ALL);
        level.updateNeighborsAt(p.relative(s.getValue(FACING)), s.getBlock());
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) {
        super.onRemove(s, level, p, next, moving);
        if (!next.is(this) && s.getValue(OUT) > 0) level.updateNeighborsAt(p.relative(s.getValue(FACING)), this);
    }
}
