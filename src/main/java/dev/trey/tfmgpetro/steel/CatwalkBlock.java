package dev.trey.tfmgpetro.steel;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A see-through walkway. Puts up its own railings on open sides; a wrench opens or closes one side. */
public class CatwalkBlock extends Block implements IWrenchable {
    private static final VoxelShape[] SHAPES = new VoxelShape[16], SOLID = new VoxelShape[16];

    static {
        for (int i = 0; i < 16; i++) {
            SHAPES[i] = shape(i, 16);
            SOLID[i] = shape(i, 24); // like a fence: you do not walk off by accident
        }
    }

    private static VoxelShape shape(int rails, int h) {
        VoxelShape s = box(0, 0, 0, 16, 2, 16);
        if ((rails & 1) != 0) s = Shapes.or(s, box(0, 2, 15, 16, h, 16)); // south
        if ((rails & 2) != 0) s = Shapes.or(s, box(0, 2, 0, 1, h, 16));   // west
        if ((rails & 4) != 0) s = Shapes.or(s, box(0, 2, 0, 16, h, 1));   // north
        if ((rails & 8) != 0) s = Shapes.or(s, box(15, 2, 0, 16, h, 16)); // east
        return s;
    }

    public CatwalkBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(Dyeable.COLOR, 0);
        for (Direction d : Direction.Plane.HORIZONTAL) s = s.setValue(rail(d), true);
        registerDefaultState(s);
    }

    public static BooleanProperty rail(Direction d) { return PipeBlock.PROPERTY_BY_DIRECTION.get(d); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Dyeable.COLOR, PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST);
    }

    private static int bits(BlockState s) {
        int m = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) if (s.getValue(rail(d))) m |= 1 << d.get2DDataValue();
        return m;
    }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPES[bits(s)]; }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SOLID[bits(s)]; }

    private boolean needsRail(BlockGetter level, BlockPos next, Direction d) {
        BlockState n = level.getBlockState(next);
        return !n.is(this) && !n.is(BlockTags.CLIMBABLE) && !n.is(BlockTags.STAIRS) && !n.isFaceSturdy(level, next, d.getOpposite());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos n = c.getClickedPos().relative(d);
            s = s.setValue(rail(d), needsRail(c.getLevel(), n, d));
            BlockState o = c.getLevel().getBlockState(n);
            if (o.is(this)) s = s.setValue(Dyeable.COLOR, o.getValue(Dyeable.COLOR));
        }
        return s;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return d.getAxis().isVertical() ? s : s.setValue(rail(d), needsRail(l, np, d));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** The railing nearest to where you clicked. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        double x = c.getClickLocation().x - c.getClickedPos().getX() - 0.5, z = c.getClickLocation().z - c.getClickedPos().getZ() - 0.5;
        Direction side = Direction.getNearest(x, 0, z);
        if (side.getAxis().isVertical()) return InteractionResult.PASS;
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.cycle(rail(side)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected boolean skipRendering(BlockState s, BlockState n, Direction d) { return false; }
}
