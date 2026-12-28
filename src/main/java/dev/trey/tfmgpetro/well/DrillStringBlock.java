package dev.trey.tfmgpetro.well;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Drill stem and drill head. A column of them hangs together, so whatever pushes the top, a mechanical piston for example, moves all
 * of it. It stays in the ground as the pipe of the well: TFMG's pumpjack takes it for its industrial pipe, by tag.
 */
public class DrillStringBlock extends Block {
    /** Only while it moves: then it is drawn turning, see client/DrillStringRenderer. */
    public static final BooleanProperty TURNING = BooleanProperty.create("turning");
    private static final VoxelShape STEM = box(4, 0, 4, 12, 16, 12), HEAD = box(1, 0, 1, 15, 16, 15);
    public final boolean head;

    public DrillStringBlock(Properties p, boolean head) {
        super(p);
        this.head = head;
        registerDefaultState(defaultBlockState().setValue(TURNING, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(TURNING); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return head ? HEAD : STEM; }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(TURNING) ? RenderShape.INVISIBLE : RenderShape.MODEL; }
    /** Back in the world it stands still. */
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) { return s.setValue(TURNING, false); }

    @Override
    protected void onPlace(BlockState s, net.minecraft.world.level.Level level, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, level, p, old, moving);
        if (!level.isClientSide && s.getValue(TURNING)) level.setBlock(p, s.setValue(TURNING, false), UPDATE_ALL);
    }

    /** A stem clicked onto a string goes on top of it, wherever it was clicked. Sneak to put one beside it. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState s, net.minecraft.world.level.Level level, BlockPos p, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem b) || !(b.getBlock() instanceof DrillStringBlock d) || d.head || !player.mayBuild()) return super.useItemOn(stack, s, level, p, player, hand, hit);
        BlockPos top = p;
        while (is(level.getBlockState(top)) && top.getY() - p.getY() < 96) top = top.above();
        if (!level.getBlockState(top).canBeReplaced() || !level.isInWorldBounds(top)) {
            if (level.isClientSide) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.drill.no_room").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            level.setBlock(top, d.defaultBlockState(), UPDATE_ALL);
            stack.consume(1, player);
            level.playSound(null, top, net.minecraft.sounds.SoundEvents.NETHERITE_BLOCK_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Part of a drill string, TFMG's own pipe too. */
    static boolean is(BlockState s) { return s.is(Wells.STRING); }
}
