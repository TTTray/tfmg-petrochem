package dev.trey.tfmgpetro.dcs;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An LCD panel, which joins up with those next to it, or a desk with a monitor and a stop button. FACING is the side you look at. */
public class ScreenBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape[] WALL = {box(0, 0, 0, 16, 16, 6), box(10, 0, 0, 16, 16, 16), box(0, 0, 10, 16, 16, 16), box(0, 0, 0, 6, 16, 16)};
    private static final VoxelShape TABLE = box(0, 0, 0, 16, 14.5, 16);
    final boolean desk;

    public ScreenBlock(Properties p, boolean desk) {
        super(p);
        this.desk = desk;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        // Goes on with the wall it is put against.
        BlockState on = c.getLevel().getBlockState(c.getClickedPos().relative(c.getClickedFace().getOpposite()));
        if (!desk && on.is(this) && c.getClickedFace().getAxis() != on.getValue(FACING).getAxis()) return defaultBlockState().setValue(FACING, on.getValue(FACING)).setValue(Dyeable.COLOR, on.getValue(Dyeable.COLOR));
        return defaultBlockState().setValue(FACING, !desk && c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        Direction f = s.getValue(FACING); // south, west, north, east
        return !desk ? WALL[f.get2DDataValue()] : Shapes.or(TABLE, f.getAxis() == Direction.Axis.Z ? box(1, 14.5, 5, 15, 32, 11) : box(5, 14.5, 1, 11, 32, 15));
    }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return desk ? TABLE : getShape(s, l, p, c); }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new ScreenBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof ScreenBlockEntity sc) sc.tick(); };
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos p, BlockState old, boolean moving) {
        if (!level.isClientSide && !desk && !old.is(this)) ScreenBlockEntity.join(level, p, s);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) {
        super.onRemove(s, level, p, next, moving);
        if (level.isClientSide || desk || next.is(this)) return;
        for (Direction d : new Direction[]{Direction.UP, Direction.DOWN, s.getValue(FACING).getClockWise(), s.getValue(FACING).getCounterClockWise()}) {
            BlockState o = level.getBlockState(p.relative(d));
            if (o.is(this) && o.getValue(FACING) == s.getValue(FACING)) ScreenBlockEntity.join(level, p.relative(d), o);
        }
    }

    /** Next page; sneaking takes it down. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (c.getLevel() instanceof net.minecraft.server.level.ServerLevel && c.getLevel().getBlockEntity(c.getClickedPos()) instanceof ScreenBlockEntity be && be.main() instanceof ScreenBlockEntity m) {
            m.turn();
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** The red button on the desk, on the right for whoever sits there. */
    private boolean button(BlockState s, BlockPos p, BlockHitResult hit) {
        if (!desk) return false;
        Direction f = s.getValue(FACING), right = f.getCounterClockWise();
        var v = hit.getLocation().subtract(p.getBottomCenter());
        double x = v.x * right.getStepX() + v.z * right.getStepZ(), z = v.x * f.getStepX() + v.z * f.getStepZ();
        return v.y > 0.85 && v.y < 1.1 && x > 0.2 && z > 0.2;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer sp) || !(level.getBlockEntity(p) instanceof ScreenBlockEntity be)) return InteractionResult.sidedSuccess(level.isClientSide);
        ScreenBlockEntity m = be.main();
        if (m == null || m.plant() == null) DcsNet.openLink(sp, p, "");
        else if (button(s, p, hit)) DcsNet.stopButton(sp, m);
        else DcsNet.openMain(sp, m.getBlockPos());
        return InteractionResult.CONSUME;
    }
}
