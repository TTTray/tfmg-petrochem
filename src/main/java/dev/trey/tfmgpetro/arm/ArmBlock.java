package dev.trey.tfmgpetro.arm;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.content.kinetics.simpleRelays.ICogWheel;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** A loading arm, three blocks high. The lowest one is a cogwheel like the one of Create's Mechanical Arm and does the work; all above it turns and is drawn by a renderer. */
public class ArmBlock extends KineticBlock implements ICogWheel, EntityBlock, IProxyHoveringInformation {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 2);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape FOOT = net.minecraft.world.phys.shapes.Shapes.or(box(0, 0, 0, 16, 10, 16), box(3, 10, 3, 13, 16, 13)), COLUMN = box(3, 0, 3, 13, 16, 13);

    public ArmBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(PART, 0).setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    public static BlockPos foot(BlockState s, BlockPos p) { return p.below(s.getValue(PART)); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART, FACING, Dyeable.COLOR); }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(PART) == 0 ? RenderShape.MODEL : RenderShape.INVISIBLE; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(PART) == 0 ? FOOT : COLUMN; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return Direction.Axis.Y; }
    @Override public BlockPos getInformationSource(Level level, BlockPos p, BlockState s) { return foot(s, p); }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PART) == 0 ? new ArmBlockEntity(p, s) : null; }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof ArmBlockEntity a) a.tick(); }; }

    /** It rests over the side you stand on. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        for (int i = 1; i <= 2; i++) if (!c.getLevel().isInWorldBounds(c.getClickedPos().above(i)) || !c.getLevel().getBlockState(c.getClickedPos().above(i)).canBeReplaced(c)) return null;
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, p, s, by, stack);
        for (int i = 1; i <= 2; i++) level.setBlock(p.above(i), s.setValue(PART, i), UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos p, BlockPos at) {
        if (d.getAxis().isHorizontal()) return s;
        int next = s.getValue(PART) + d.getStepY();
        if (next < 0 || next > 2) return s;
        return !other.is(this) || other.getValue(PART) != next ? Blocks.AIR.defaultBlockState() : s.setValue(Dyeable.COLOR, other.getValue(Dyeable.COLOR));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** Fill or empty. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(foot(s, p)) instanceof ArmBlockEntity a) {
            a.turn();
            player.displayClientMessage(a.mode(), true);
            level.playSound(null, p, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
