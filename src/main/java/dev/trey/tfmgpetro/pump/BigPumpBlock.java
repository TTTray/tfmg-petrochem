package dev.trey.tfmgpetro.pump;

import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The middle of a between-bearings pump, 3 x 3 blocks and 2 high. To Create it is an ordinary mechanical pump that
 * happens to push harder and to have its shaft across the flow instead of a cog around it. {@link BigPumpPartBlock}s
 * fill the rest: two of them are pipe nozzles, two carry the shaft out to the sides.
 */
public class BigPumpBlock extends PumpBlock {
    /** The upper half of the casing in glass, so you can see the impeller. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty OPEN = net.minecraft.world.level.block.state.properties.BooleanProperty.create("open");

    public final PumpKind kind;

    public BigPumpBlock(PumpKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0).setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(Dyeable.COLOR, OPEN);
    }

    @Override public Direction.Axis getRotationAxis(BlockState s) { return shaftAxis(s.getValue(FACING)); }
    static Direction.Axis shaftAxis(Direction flow) { return flow.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X; }

    @Override
    public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState s, Direction face) { return kind.coreShaft(s, face); }

    // Not a cogwheel, unlike the small pump.
    @Override public boolean isSmallCog() { return false; }
    @Override public boolean isLargeCog() { return false; }

    @Override public BlockEntityType<? extends PumpBlockEntity> getBlockEntityType() { return BigPumps.CORE_ENTITY.get(); }
    @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.block(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }

    /** Flow goes the way you look. Upright pumps do not exist in this size. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        // The utility pump draws from ahead of you and takes its shaft from your side.
        return defaultBlockState().setValue(FACING, kind == PumpKind.UTILITY ? c.getHorizontalDirection().getClockWise() : c.getHorizontalDirection());
    }

    /** Create looks along FACING for changed pipes, which is not where the pipes of a bent pump are. */
    @Override
    public void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (kind.bent && !level.isClientSide && (from.equals(pos.above()) || from.equals(pos.relative(kind.suction(s))))) level.scheduleTick(pos, this, 1);
    }

    /** Opens the casing to glass or closes it again. The pipe ends turn the flow around instead, see {@link BigPumpPartBlock}. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (c.getLevel() instanceof ServerLevel level && kind != PumpKind.FEED) {
            if (kind == PumpKind.UTILITY) KineticBlockEntity.switchToBlockState(level, c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()));
            else level.setBlock(c.getClickedPos(), s.cycle(OPEN), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            com.simibubi.create.content.equipment.wrench.IWrenchable.playRotateSound(level, c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    /** The blocks stay where they are; only the direction they were built for changes. */
    public static boolean reverse(ServerLevel level, BlockPos core) {
        BlockState s = level.getBlockState(core);
        if (!(s.getBlock() instanceof BigPumpBlock pump) || pump.kind.bent) return false;
        Direction flow = s.getValue(FACING).getOpposite();
        KineticBlockEntity.switchToBlockState(level, core, s.setValue(FACING, flow));
        for (BigPumpPartBlock.Spot spot : pump.kind.spots) {
            BlockPos p = spot.at(core, flow);
            BlockState part = level.getBlockState(p);
            if (part.getBlock() instanceof BigPumpPartBlock) level.setBlock(p, part.setValue(BigPumpPartBlock.FACING, flow).setValue(BigPumpPartBlock.PART, pump.kind.index(spot)),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (Direction d : new Direction[]{flow, flow.getOpposite()}) level.updateNeighborsAt(core.relative(d, pump.kind.front), pump);
        return true;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, pos, player, hand, hit);
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level.isClientSide || next.is(this)) return;
        for (BigPumpPartBlock.Spot spot : kind.spots) {
            BlockPos p = spot.at(pos, s.getValue(FACING));
            if (level.getBlockState(p).getBlock() instanceof BigPumpPartBlock) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }
}
