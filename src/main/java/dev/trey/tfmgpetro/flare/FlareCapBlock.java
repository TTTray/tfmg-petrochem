package dev.trey.tfmgpetro.flare;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The burner head. Goes on a stack, or straight on a pipe or a large tank. */
public class FlareCapBlock extends Block implements EntityBlock, IWrenchable {
    public static final BooleanProperty WIDE = BooleanProperty.create("wide");
    private static final VoxelShape SLIM = Shapes.or(box(1, 0, 1, 15, 16, 15), box(0, 5, 5, 16, 11, 11), box(5, 5, 0, 11, 11, 16)), HULL = box(-12, 0, -12, 28, 15, 28);

    public FlareCapBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FlareStackBlock.GLOW, 0).setValue(WIDE, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FlareStackBlock.GLOW, WIDE); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(WIDE) ? HULL : SLIM; }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    private static boolean onHull(BlockState below) { return below.getBlock() instanceof FlareStackBlock f && f.isHull(); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(WIDE, onHull(c.getLevel().getBlockState(c.getClickedPos().below())));
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos np) {
        return d == Direction.DOWN ? s.setValue(WIDE, onHull(n)) : s;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        FlarePanel.open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Only an empty hand opens the settings, so building against it works as usual. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !next.is(this)) {
            FlareCapBlockEntity.lightColumn(server, pos, 0);
            FlareLights.of(server).set(pos, 0, false, 100);
        }
        super.onRemove(s, level, pos, next, moving);
    }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new FlareCapBlockEntity(p, s); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof FlareCapBlockEntity f) f.serverTick(); };
    }
}
