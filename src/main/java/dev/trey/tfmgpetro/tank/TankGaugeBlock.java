package dev.trey.tfmgpetro.tank;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A big percentage display for the side of a large tank, with redstone at a level you pick. */
public class TankGaugeBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape NORTH = box(0, 0, 13, 16, 16, 16), SOUTH = box(0, 0, 0, 16, 16, 3),
            WEST = box(13, 0, 0, 16, 16, 16), EAST = box(0, 0, 0, 3, 16, 16);

    public TankGaugeBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, POWERED); }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return switch (s.getValue(FACING)) { case SOUTH -> SOUTH; case WEST -> WEST; case EAST -> EAST; default -> NORTH; };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction side = c.getClickedFace();
        BlockState s = defaultBlockState().setValue(FACING, side.getAxis().isHorizontal() ? side : c.getHorizontalDirection().getOpposite());
        return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        BlockState t = level.getBlockState(on(s, pos));
        return LargeTanks.isTank(t) || t.is(dev.trey.tfmgpetro.dcs.Kind.TANKS);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return d == s.getValue(FACING).getOpposite() && !s.canSurvive(l, p) ? Blocks.AIR.defaultBlockState() : s;
    }

    /** Empty hand: raise the switching point by 10. A wrench switches between "at or above" and "below", sneak and click links it to a control system. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!player.mayBuild() || !(level.getBlockEntity(pos) instanceof TankGaugeBlockEntity g)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            g.raise();
            player.displayClientMessage(g.describe(), true);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, 0.9F + g.threshold() / 400F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The block it hangs on. */
    public static BlockPos on(BlockState s, BlockPos p) { return p.relative(s.getValue(FACING).getOpposite()); }

    @Override
    public net.minecraft.world.InteractionResult onWrenched(BlockState s, net.minecraft.world.item.context.UseOnContext c) {
        if (!c.getLevel().isClientSide && c.getLevel().getBlockEntity(c.getClickedPos()) instanceof TankGaugeBlockEntity g) {
            g.flip();
            if (c.getPlayer() != null) c.getPlayer().displayClientMessage(g.describe(), true);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    @Override protected boolean isSignalSource(BlockState s) { return true; }
    @Override protected int getSignal(BlockState s, BlockGetter l, BlockPos p, Direction d) { return s.getValue(POWERED) ? 15 : 0; }
    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }

    @Override
    protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TankGaugeBlockEntity g && g.tank() != null ? g.tank().signal() : level.getBlockEntity(pos) instanceof TankGaugeBlockEntity q ? (int) Math.ceil(q.filled() * 15) : 0;
    }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new TankGaugeBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof TankGaugeBlockEntity g) g.serverTick(); };
    }
}
