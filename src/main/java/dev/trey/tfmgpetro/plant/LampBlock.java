package dev.trey.tfmgpetro.plant;

import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorPartBlock;
import dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.BigPumpPartBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

/** Green while what it is screwed to runs, red when it stands still. On anything else redstone decides. FACING points away from the wall. */
public class LampBlock extends Block {
    public enum Light implements StringRepresentable {
        GREEN, AMBER, RED;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final EnumProperty<Light> LIGHT = EnumProperty.create("light", Light.class);

    public LampBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP).setValue(LIGHT, Light.RED));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, LIGHT); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) {
            case UP -> box(4, 0, 4, 12, 10, 12);
            case DOWN -> box(4, 6, 4, 12, 16, 12);
            case NORTH -> box(4, 4, 6, 12, 12, 16);
            case SOUTH -> box(4, 4, 0, 12, 12, 10);
            case WEST -> box(6, 4, 4, 16, 12, 12);
            case EAST -> box(0, 4, 4, 10, 12, 12);
        };
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace()); }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (!level.isClientSide && !level.getBlockTicks().hasScheduledTick(pos, this)) level.scheduleTick(pos, this, 1);
    }

    /** Looks once a second, but only while screwed to a machine. */
    @Override
    protected void tick(BlockState s, ServerLevel level, BlockPos pos, RandomSource random) {
        Boolean runs = runs(level, pos.relative(s.getValue(FACING).getOpposite()));
        Light now = runs == null ? level.hasNeighborSignal(pos) ? Light.GREEN : Light.RED : runs ? Light.GREEN : Light.RED;
        if (now != s.getValue(LIGHT)) level.setBlock(pos, s.setValue(LIGHT, now), Block.UPDATE_CLIENTS);
        if (runs != null) level.scheduleTick(pos, this, 20);
    }

    /** Null if there is no machine there that could run. */
    static Boolean runs(ServerLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        if (s.getBlock() instanceof PipelineTerminalBlock) return PipelineTerminalBlock.runs(level, at) == Boolean.TRUE;
        if (s.getBlock() instanceof BigPumpPartBlock) at = BigPumpPartBlock.core(s, at);
        if (s.getBlock() instanceof MotorPartBlock) at = MotorPartBlock.core(s, at);
        var be = level.getBlockEntity(at);
        return be instanceof MotorBlockEntity m ? (Boolean) (m.getSpeed() != 0) : be instanceof BigPumpBlockEntity p ? (Boolean) (p.shaftSpeed() != 0) : null;
    }
}
