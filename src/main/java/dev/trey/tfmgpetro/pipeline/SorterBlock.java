package dev.trey.tfmgpetro.pipeline;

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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

/** Four-way valve: in at the back, three outlets with a fluid each, all the rest goes up. A pipeline that ends in one may carry several fluids. */
public class SorterBlock extends Block implements EntityBlock, IWrenchable {
    /** Away from the inlet. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public SorterBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    /** 0 front, 1 left, 2 right, 3 up; -1 for the inlet and below. */
    static int outlet(BlockState s, Direction side) {
        Direction f = s.getValue(FACING);
        return side == f ? 0 : side == f.getCounterClockWise() ? 1 : side == f.getClockWise() ? 2 : side == Direction.UP ? 3 : -1;
    }

    static Direction side(BlockState s, int outlet) {
        Direction f = s.getValue(FACING);
        return switch (outlet) { case 0 -> f; case 1 -> f.getCounterClockWise(); case 2 -> f.getClockWise(); default -> Direction.UP; };
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new SorterBlockEntity(p, s); }

    /** Away from a terminal if there is one, otherwise the way you look. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState o = c.getLevel().getBlockState(c.getClickedPos().relative(d));
            if (o.getBlock() instanceof PipelineTerminalBlock && o.getValue(PipelineTerminalBlock.FACING) != d.getOpposite()) return defaultBlockState().setValue(FACING, d.getOpposite()).setValue(Dyeable.COLOR, o.getValue(Dyeable.COLOR));
        }
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection());
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof SorterBlockEntity b) b.tick(); };
    }

    /** The outlet you mean: the side you click, or the part of the top. */
    private static int meant(BlockState s, BlockPos p, BlockHitResult hit) {
        if (hit.getDirection().getAxis().isHorizontal()) return outlet(s, hit.getDirection());
        var v = hit.getLocation().subtract(p.getCenter());
        return outlet(s, Direction.getNearest(v.x, 0, v.z));
    }

    /** A bucket or any other fluid container sets what comes out there. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (Dyeable.dyeOne(stack, s, level, p, player)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        FluidStack f = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
        if (f.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int i = meant(s, p, hit);
        if (i >= 0 && i < 3 && player.mayBuild() && !level.isClientSide && level.getBlockEntity(p) instanceof SorterBlockEntity b) {
            b.filter(i, f);
            player.displayClientMessage(b.line(i), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Tells, and forgets when you sneak. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        int i = meant(s, p, hit);
        if (i >= 0 && !level.isClientSide && level.getBlockEntity(p) instanceof SorterBlockEntity b) {
            if (player.isSecondaryUseActive() && i < 3 && player.mayBuild()) b.filter(i, FluidStack.EMPTY);
            player.displayClientMessage(b.line(i), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
