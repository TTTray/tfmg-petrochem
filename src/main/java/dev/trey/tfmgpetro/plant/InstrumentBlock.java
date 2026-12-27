package dev.trey.tfmgpetro.plant;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A flow meter or pressure gauge, on top of a pipe or at its side. FACING is where its face looks. */
public class InstrumentBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** At the side of the pipe instead of on top. */
    public static final BooleanProperty WALL = BooleanProperty.create("wall");
    private static final VoxelShape TOP = Shapes.or(box(2, 0, 2, 14, 11, 14), box(6, 0, 6, 10, 2, 10)), SIDE = box(1, 2, 1, 15, 14, 15);

    private static final java.util.Map<Direction, VoxelShape> PLATE = java.util.Map.of(Direction.SOUTH, box(0, 4, 0, 16, 12, 2), Direction.NORTH, box(0, 4, 14, 16, 12, 16),
            Direction.EAST, box(0, 4, 0, 2, 12, 16), Direction.WEST, box(14, 4, 0, 16, 12, 16));

    public final InstrumentKind kind;

    public InstrumentBlock(InstrumentKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WALL, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, WALL); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(WALL) ? kind == InstrumentKind.LABEL ? PLATE.get(s.getValue(FACING)) : SIDE : TOP; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new InstrumentBlockEntity(p, s); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction face = c.getClickedFace();
        return face.getAxis().isHorizontal() ? defaultBlockState().setValue(FACING, face).setValue(WALL, true) : defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    /** The pipe it sits on. */
    static BlockPos pipe(BlockState s, BlockPos pos) { return s.getValue(WALL) ? pos.relative(s.getValue(FACING).getOpposite()) : pos.below(); }

    /** On top of a pipe it can look any way. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (s.getValue(WALL)) return InteractionResult.PASS;
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return kind != InstrumentKind.LABEL; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos pos) { return level.getBlockEntity(pos) instanceof InstrumentBlockEntity i ? i.signal() : 0; }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof InstrumentBlockEntity i) i.tick(); };
    }

    /** A flow meter clicked with a bucket looks out for that fluid; with an empty bucket for any. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState s, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos p, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        var f = net.neoforged.neoforge.fluids.FluidUtil.getFluidContained(stack).orElse(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
        if (kind != InstrumentKind.FLOW || f.isEmpty() && !stack.is(net.minecraft.world.item.Items.BUCKET)) return super.useItemOn(stack, s, level, p, player, hand, hit);
        if (!level.isClientSide && player.mayBuild() && level.getBlockEntity(p) instanceof InstrumentBlockEntity i) {
            i.watch(f);
            player.displayClientMessage(i.watching(), true);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A flow meter clicked with an empty hand: how much may pass before it shuts the valve. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (kind != InstrumentKind.FLOW || dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        ValuePanel.open(level, p, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos p, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, p, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(p) instanceof InstrumentBlockEntity i) i.powered(level.hasNeighborSignal(p));
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!now.is(this) && !level.isClientSide && level.getBlockEntity(p) instanceof InstrumentBlockEntity i) i.release();
        super.onRemove(s, level, p, now, moving);
    }
}
