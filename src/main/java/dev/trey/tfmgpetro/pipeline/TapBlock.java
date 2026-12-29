package dev.trey.tfmgpetro.pipeline;

import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.plant.ValuePanel;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Bolted to the side of a pipeline pipe: takes part of what passes. FACING is its open end, away from the pipeline. */
public class TapBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /** The pipeline goes up and down here, so the saddle is turned. */
    public static final BooleanProperty UPRIGHT = BooleanProperty.create("upright");

    public TapBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0).setValue(UPRIGHT, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR, UPRIGHT); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(FACING).getAxis() == Direction.Axis.Z ? box(2, 2, 0, 14, 16, 16) : box(0, 2, 2, 16, 16, 14); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new TapBlockEntity(p, s); }

    /** How the pipe behind a tap runs, null if the tap would not be on its side: at its end, on a bend, or no pipe at all. */
    @Nullable
    private static Direction.Axis sideOf(Level level, BlockPos tap, Direction out) {
        BlockPos p = tap.relative(out, -1);
        BlockState s = level.getBlockState(p);
        if (out.getAxis().isVertical() || !Pipelines.isPipe(s.getBlock())) return null;
        Direction.Axis a = level instanceof ServerLevel server ? PipelineData.of(server).through(p) : null;
        if (a == null && s.getBlock() instanceof PipelineBlock) {
            a = PipelineBlock.straight(s);
            int n = 0;
            if (a == null) for (Direction d : Direction.values()) if (s.getValue(PipelineBlock.side(d))) { a = d.getAxis(); n++; }
            if (n > 1) return null;
        }
        if (a == null && level.isClientSide && s.getBlock() instanceof BuriedPipeBlock) a = out.getClockWise().getAxis(); // only the server knows how that one runs
        return a == null || a == out.getAxis() ? null : a;
    }

    /** Whether it would go into the line instead of onto its side: there is a pipe, but none it fits on. */
    static boolean misses(BlockPlaceContext c) {
        for (Direction d : Direction.values()) {
            if (Pipelines.isPipe(c.getLevel().getBlockState(c.getClickedPos().relative(d)).getBlock())) return at(c) == null;
        }
        return false;
    }

    /** Away from the pipe you click, else from one next to it. */
    @Nullable
    private static Direction at(BlockPlaceContext c) {
        if (sideOf(c.getLevel(), c.getClickedPos(), c.getClickedFace()) != null) return c.getClickedFace();
        for (Direction d : Direction.Plane.HORIZONTAL) if (sideOf(c.getLevel(), c.getClickedPos(), d) != null) return d;
        return null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction out = at(c);
        if (out == null) return misses(c) ? null : defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        BlockState pipe = c.getLevel().getBlockState(c.getClickedPos().relative(out, -1));
        return defaultBlockState().setValue(FACING, out).setValue(UPRIGHT, sideOf(c.getLevel(), c.getClickedPos(), out) == Direction.Axis.Y)
                .setValue(Dyeable.COLOR, pipe.hasProperty(Dyeable.COLOR) ? pipe.getValue(Dyeable.COLOR) : 0);
    }

    /** Says why it does not go somewhere. */
    public static class TapItem extends net.minecraft.world.item.BlockItem {
        public TapItem(Block b, Properties p) { super(b, p); }

        @Override
        public InteractionResult place(BlockPlaceContext c) {
            if (c.canPlace() && misses(c)) {
                LineEnd.say(c.getLevel(), c.getPlayer(), "tap_side");
                return InteractionResult.FAIL;
            }
            return super.place(c);
        }
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TapBlockEntity t) t.redstone(level.getBestNeighborSignal(pos));
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel server && !old.is(this)) starts(server, pos, s);
        neighborChanged(s, level, pos, this, pos, moving);
    }

    /** A pipeline laid on from its open end is a line of its own, without a terminal in between. */
    static void starts(ServerLevel level, BlockPos pos, BlockState s) {
        if (!PipelineData.of(level).addTap(pos)) return;
        BlockPos next = pos.relative(s.getValue(FACING));
        if (level.isLoaded(next)) PipelineBlock.refresh(level, next);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level instanceof ServerLevel server && !next.is(this)) PipelineData.of(server).removeTerminal(server, pos);
    }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide) {
            // To the next pipe it fits on, or simply on if there is none.
            Direction out = s.getValue(FACING).getClockWise();
            for (int i = 0; i < 3 && sideOf(c.getLevel(), c.getClickedPos(), out) == null; i++) out = out.getClockWise();
            Direction.Axis along = sideOf(c.getLevel(), c.getClickedPos(), out);
            if (along == null) out = s.getValue(FACING).getClockWise();
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, out).setValue(UPRIGHT, along == Direction.Axis.Y), Block.UPDATE_ALL);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        ValuePanel.open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return !(level instanceof ServerLevel server) ? null : (l, p, st, be) -> {
            // The line has moved its oil just before, see PipelineData.
            if (be instanceof TapBlockEntity tap && server.getGameTime() % PipelineData.PERIOD == 1) tap.step(server);
        };
    }
}
