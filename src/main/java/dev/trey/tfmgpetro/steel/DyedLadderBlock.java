package dev.trey.tfmgpetro.steel;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/** TFMG's steel ladder, but it takes dye like the tanks. */
public class DyedLadderBlock extends LadderBlock {
    public DyedLadderBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(Dyeable.COLOR, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(Dyeable.COLOR);
    }

    /** New pieces match the ladder they continue. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = super.getStateForPlacement(c);
        if (s == null) return null;
        for (BlockPos n : new BlockPos[]{c.getClickedPos().below(), c.getClickedPos().above()}) {
            BlockState o = c.getLevel().getBlockState(n);
            if (o.is(this)) return s.setValue(Dyeable.COLOR, o.getValue(Dyeable.COLOR));
        }
        return s;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
}
