package dev.trey.tfmgpetro.motor;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The end of an electric motor where the shaft comes out. {@link MotorPartBlock}s fill the rest of the bigger ones. */
public class MotorBlock extends KineticBlock implements IBE<MotorBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final MotorKind kind;

    public MotorBlock(MotorKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR); }
    @Override public Class<MotorBlockEntity> getBlockEntityClass() { return MotorBlockEntity.class; }
    @Override public BlockEntityType<? extends MotorBlockEntity> getBlockEntityType() { return Motors.ENTITY.get(); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face == s.getValue(FACING); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return dev.trey.tfmgpetro.power.Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.shape(kind, null, kind.shape(new MotorKind.Spot(0, 0, 0)), s, s.getValue(FACING)) : kind.shape(new MotorKind.Spot(0, 0, 0)); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind.shape(new MotorKind.Spot(0, 0, 0)); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (!level.isClientSide) withBlockEntityDo(level, pos, m -> m.lookAtRedstone = true);
    }

    /** Turns the other way round. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide) withBlockEntityDo(c.getLevel(), c.getClickedPos(), m -> {
            m.set(-m.target(), m.on());
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        });
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        MotorPanel.open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, pos, player, hand, hit);
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        IBE.onRemove(s, level, pos, next);
        if (level.isClientSide || next.is(this)) return;
        for (var spot : kind.spots) {
            BlockPos p = spot.at(pos, s.getValue(FACING));
            if (level.getBlockState(p).getBlock() instanceof MotorPartBlock) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }
}
