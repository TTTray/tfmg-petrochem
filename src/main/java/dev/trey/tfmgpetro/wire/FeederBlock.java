package dev.trey.tfmgpetro.wire;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A switch, a meter and a fuse for a pair of wires, for the hand and for the control room. */
public class FeederBlock extends Block implements IBE<FeederBlockEntity>, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty ON = BooleanProperty.create("on"), TRIPPED = BooleanProperty.create("tripped");
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 13, 16);

    public FeederBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ON, true).setValue(TRIPPED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, ON, TRIPPED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getOcclusionShape(BlockState s, net.minecraft.world.level.BlockGetter l, BlockPos p) { return SHAPE; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return WireContent.FEEDER_STUDS.on(SHAPE, s, s.getValue(FACING)); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override public Class<FeederBlockEntity> getBlockEntityClass() { return FeederBlockEntity.class; }
    @Override public BlockEntityType<? extends FeederBlockEntity> getBlockEntityType() { return WireContent.FEEDER_ENTITY.get(); }
    @Override protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) { IBE.onRemove(s, level, p, next); }
    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return s.getValue(ON) ? 15 : 0; }

    /** A signal opens it. */
    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos p, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, p, block, from, moving);
        if (!level.isClientSide) withBlockEntityDo(level, p, f -> f.redstone(level.hasNeighborSignal(p)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(p) instanceof FeederBlockEntity f) {
            f.set(f.tripped() || !f.on());
            player.displayClientMessage(f.status(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static void click(Level level, BlockPos p, boolean on) { level.playSound(null, p, on ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.8F, on ? 1.2F : 0.8F); }

    /** The wires would hang in the air. */
    @Override public InteractionResult onWrenched(BlockState s, net.minecraft.world.item.context.UseOnContext c) {
        InteractionResult r = IWrenchable.super.onWrenched(s, c);
        if (r.consumesAction() && !c.getLevel().isClientSide) withBlockEntityDo(c.getLevel(), c.getClickedPos(), FeederBlockEntity::turned);
        return r;
    }
}
