package dev.trey.tfmgpetro.well;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Drill stem and drill head. A column of them hangs together, so whatever pushes the top, a mechanical piston for example, moves all
 * of it. It stays in the ground as the pipe of the well: TFMG's pumpjack takes it for its industrial pipe, by tag.
 */
public class DrillStringBlock extends Block {
    /** Only while it moves: then it is drawn turning, see client/DrillStringRenderer. */
    public static final BooleanProperty TURNING = BooleanProperty.create("turning");
    private static final VoxelShape STEM = box(4, 0, 4, 12, 16, 12), HEAD = box(1, 0, 1, 15, 16, 15);
    public final boolean head;

    public DrillStringBlock(Properties p, boolean head) {
        super(p);
        this.head = head;
        registerDefaultState(defaultBlockState().setValue(TURNING, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(TURNING); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return head ? HEAD : STEM; }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(TURNING) ? RenderShape.INVISIBLE : RenderShape.MODEL; }
    /** Back in the world it stands still. */
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) { return s.setValue(TURNING, false); }

    @Override
    protected void onPlace(BlockState s, net.minecraft.world.level.Level level, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, level, p, old, moving);
        if (!level.isClientSide && s.getValue(TURNING)) level.setBlock(p, s.setValue(TURNING, false), UPDATE_ALL);
    }

    /** Part of a drill string, TFMG's own pipe too. */
    static boolean is(BlockState s) { return s.is(Wells.STRING); }
}
