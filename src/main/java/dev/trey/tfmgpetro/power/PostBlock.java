package dev.trey.tfmgpetro.power;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** A lamp post. Part 0 is the foot with the block entity, the last one the lamp; the pole in between is drawn by the foot. */
public class PostBlock extends Block implements EntityBlock, IWrenchable, IProxyHoveringInformation {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape POLE = box(6, 0, 6, 10, 16, 10), FOOT = net.minecraft.world.phys.shapes.Shapes.or(box(3, 0, 3, 13, 5, 13), POLE), LAMP = box(1, 0, 1, 15, 14, 15);
    public final boolean solar;

    public PostBlock(boolean solar, Properties p) {
        super(p);
        this.solar = solar;
        registerDefaultState(defaultBlockState().setValue(PART, 0).setValue(LIT, false).setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    int top() { return solar ? 4 : 5; }
    public static BlockPos foot(BlockState s, BlockPos p) { return p.below(s.getValue(PART)); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART, LIT, FACING, Dyeable.COLOR); }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(PART) == 0 || s.getValue(PART) == top() ? RenderShape.MODEL : RenderShape.INVISIBLE; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(PART) == 0 && Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.post(FOOT, s) : getCollisionShape(s, l, p, c); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(PART) == 0 ? FOOT : s.getValue(PART) == top() ? LAMP : POLE; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override public BlockPos getInformationSource(Level level, BlockPos p, BlockState s) { return foot(s, p); }

    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PART) == 0 ? Power.POST.get().create(p, s) : null; }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide && !Wires.ON ? null : (l, p, st, be) -> { if (be instanceof PostBlockEntity x) x.tick(); };
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        for (int i = 1; i <= top(); i++) {
            BlockPos p = c.getClickedPos().above(i);
            if (!c.getLevel().isInWorldBounds(p) || !c.getLevel().getBlockState(p).canBeReplaced(c)) {
                if (c.getPlayer() != null && c.getLevel().isClientSide) c.getPlayer().displayClientMessage(Component.translatable("tfmgpetro.post.room", top() + 1).withStyle(ChatFormatting.YELLOW), true);
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        for (int i = 1; i <= top(); i++) level.setBlock(p.above(i), s.setValue(PART, i), UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos p, BlockPos at) {
        if (d.getAxis().isHorizontal()) return s;
        int part = s.getValue(PART), next = part + d.getStepY();
        if (next < 0 || next > top()) return s;
        if (!other.is(this) || other.getValue(PART) != next) return Blocks.AIR.defaultBlockState();
        return s.setValue(Dyeable.COLOR, other.getValue(Dyeable.COLOR));
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) {
        if (!next.is(this) && level.getBlockEntity(p) instanceof PostBlockEntity be) be.end();
        super.onRemove(s, level, p, next, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** On and off. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(foot(s, p)) instanceof PostBlockEntity be) {
            be.set(!be.on(), be.loads());
            player.displayClientMessage(be.status(), true);
            level.playSound(null, p, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, be.on() ? 1.1F : 0.8F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Whether it keeps its chunk loaded. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide && c.getLevel().getBlockEntity(foot(s, c.getClickedPos())) instanceof PostBlockEntity be) {
            be.set(be.on(), !be.loads());
            if (c.getPlayer() != null) c.getPlayer().displayClientMessage(be.loadStatus(), true);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }
}
