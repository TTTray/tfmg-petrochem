package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.kinetics.base.IRotate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** The block of a generator the shaft goes into. Like all its blocks it belongs to the foundation, only that rotation gets in here. */
public class ShaftBlock extends UnitPartBlock implements IRotate {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public ShaftBlock(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(FACING); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new ShaftBlockEntity(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof ShaftBlockEntity x) x.tick(); }; }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face == s.getValue(FACING); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(FACING).getAxis(); }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        super.onRemove(s, level, p, now, moving);
        if (!now.is(this)) level.removeBlockEntity(p);
    }
}
