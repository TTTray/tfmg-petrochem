package dev.trey.tfmgpetro.trade;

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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Only its owner can take it down or turn it. */
abstract class TradeBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    TradeBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }

    @Override
    public void setPlacedBy(Level level, BlockPos p, BlockState s, @javax.annotation.Nullable LivingEntity by, ItemStack stack) {
        if (!level.isClientSide && by instanceof Player x && level.getBlockEntity(p) instanceof TradeBlockEntity t) t.placedBy(x);
    }

    @Override protected float getDestroyProgress(BlockState s, Player p, BlockGetter l, BlockPos at) { return l.getBlockEntity(at) instanceof TradeBlockEntity t && !t.owns(p) ? 0 : super.getDestroyProgress(s, p, l, at); }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!moving && !now.is(this) && !level.isClientSide && level.getBlockEntity(p) instanceof TradeBlockEntity t) for (ItemStack x : t.till.all()) Block.popResource(level, p, x.copy());
        super.onRemove(s, level, p, now, moving);
    }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (c.getPlayer() == null || c.getLevel().getBlockEntity(c.getClickedPos()) instanceof TradeBlockEntity t && !t.owns(c.getPlayer())) return InteractionResult.FAIL;
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            c.getLevel().invalidateCapabilities(c.getClickedPos());
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) {
        return c.getPlayer() == null || c.getLevel().getBlockEntity(c.getClickedPos()) instanceof TradeBlockEntity t && !t.owns(c.getPlayer()) ? InteractionResult.FAIL : IWrenchable.super.onSneakWrenched(s, c);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        // A pipe, a pump or a wrench gets its turn; whoever comes with the money in their hand gets the window.
        var held = player.getMainHandItem().getItem();
        if (held instanceof com.simibubi.create.content.equipment.wrench.WrenchItem || held instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof IWrenchable) return InteractionResult.PASS;
        if (player instanceof ServerPlayer x) TradePanel.open(x, p);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
