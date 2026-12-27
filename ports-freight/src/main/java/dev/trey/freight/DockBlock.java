package dev.trey.freight;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;
import java.util.function.Consumer;

/** Looks towards the water. You stand behind it and look at the ship. Only its owner can take it down or turn it. */
public class DockBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final boolean air;
    /** Set by the client: smoke, wake, the way of the ship. */
    public static Consumer<DockBlockEntity> clientTick = d -> {};

    public DockBlock(Properties p, boolean air) {
        super(p);
        this.air = air;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection()); }
    @Override protected BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new DockBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? (l, p, st, be) -> { if (be instanceof DockBlockEntity d) clientTick.accept(d); } : (l, p, st, be) -> { if (be instanceof DockBlockEntity d) d.tick(); };
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos p) { return level.getBlockEntity(p) instanceof DockBlockEntity d ? d.signal() : 0; }

    @Override
    public void setPlacedBy(Level level, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        if (!level.isClientSide && by instanceof Player x && level.getBlockEntity(p) instanceof DockBlockEntity d) d.placedBy(x);
    }

    private static boolean locked(BlockGetter l, BlockPos at, Player p) { return l.getBlockEntity(at) instanceof DockBlockEntity d && (!d.owns(p) || d.natural && !p.hasPermissions(2)); }

    /** Nobody takes a port away, not even who claimed it. */
    @Override protected float getDestroyProgress(BlockState s, Player p, BlockGetter l, BlockPos at) { return locked(l, at, p) ? 0 : super.getDestroyProgress(s, p, l, at); }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!now.is(this) && !level.isClientSide && level.getBlockEntity(p) instanceof DockBlockEntity d) {
            if (!moving) d.drop();
            d.gone();
        }
        super.onRemove(s, level, p, now, moving);
    }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (c.getPlayer() == null || locked(c.getLevel(), c.getClickedPos(), c.getPlayer())) return InteractionResult.FAIL;
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            if (c.getLevel().getBlockEntity(c.getClickedPos()) instanceof DockBlockEntity d && d.phase() == DockBlockEntity.Phase.NONE) { d.look(); d.changed(); }
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) { return c.getPlayer() == null || locked(c.getLevel(), c.getClickedPos(), c.getPlayer()) ? InteractionResult.FAIL : IWrenchable.super.onSneakWrenched(s, c); }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        // A pipe, a pump or a wrench gets its turn; with anything else in the hand the window opens.
        var held = player.getMainHandItem().getItem();
        if (held instanceof com.simibubi.create.content.equipment.wrench.WrenchItem || held instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof IWrenchable) return InteractionResult.PASS;
        if (player instanceof ServerPlayer x) DockNet.open(x, p);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
