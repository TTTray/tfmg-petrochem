package dev.trey.tfmgpetro.power;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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

/** Power in at the back, out at top, left, right and bottom, in that order of importance. A breaker for each on the front. */
public class BreakerBlock extends Block implements EntityBlock, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty[] ON = {BooleanProperty.create("on1"), BooleanProperty.create("on2"), BooleanProperty.create("on3"), BooleanProperty.create("on4")};

    public BreakerBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0);
        for (BooleanProperty o : ON) s = s.setValue(o, true);
        registerDefaultState(s);
    }

    /** Left and right as you stand in front of it. */
    static Direction side(BlockState s, int i) {
        Direction f = s.getValue(FACING);
        return switch (i) { case 0 -> Direction.UP; case 1 -> f.getClockWise(); case 2 -> f.getCounterClockWise(); default -> Direction.DOWN; };
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR).add(ON); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new BreakerBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof BreakerBlockEntity b) b.tick(); };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** The breaker you click, counted from the top. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!player.mayBuild()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(p) instanceof BreakerBlockEntity b) {
            if (hit.getDirection() == s.getValue(FACING)) {
                int i = Math.clamp((int) ((1 - (hit.getLocation().y - p.getY())) * 4), 0, 3);
                b.set(i, !b.closed(i));
                level.playSound(null, p, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, b.closed(i) ? 0.9F : 0.6F);
                player.displayClientMessage(b.status(i), true);
            } else player.displayClientMessage(b.status(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
