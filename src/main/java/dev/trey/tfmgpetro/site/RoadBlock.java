package dev.trey.tfmgpetro.site;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Asphalt with lines on it. White or yellow dye paints, and paints the next kind of line when there is one already. */
public class RoadBlock extends Block implements IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** None, middle, dashed, edge, double, crossing, arrow, stop. */
    public static final IntegerProperty MARK = IntegerProperty.create("mark", 0, 7);
    public static final BooleanProperty YELLOW = BooleanProperty.create("yellow");
    private static final VoxelShape HALF = box(0, 0, 0, 16, 8, 16);
    private final boolean slab;

    public RoadBlock(Properties p, boolean slab) {
        super(p);
        this.slab = slab;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(MARK, 0).setValue(YELLOW, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, MARK, YELLOW); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return slab ? HALF : super.getShape(s, l, p, c); }
    @Override protected boolean useShapeForLightOcclusion(BlockState s) { return slab; }

    /** Goes on with the line of the road it is put against. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState on = c.getLevel().getBlockState(c.getClickedPos().relative(c.getClickedFace().getOpposite()));
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection());
        return !(on.getBlock() instanceof RoadBlock) || !c.getClickedFace().getAxis().isHorizontal() ? s
                : s.setValue(FACING, on.getValue(FACING)).setValue(YELLOW, on.getValue(YELLOW)).setValue(MARK, c.getClickedFace().getAxis() == on.getValue(FACING).getAxis() && on.getValue(MARK) < 5 ? on.getValue(MARK) : 0);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean clean = stack.is(Items.WET_SPONGE), yellow = stack.is(Items.YELLOW_DYE) || DyeColor.getColor(stack) == DyeColor.YELLOW;
        if (!clean && !yellow && DyeColor.getColor(stack) != DyeColor.WHITE || !player.mayBuild()) return super.useItemOn(stack, s, level, p, player, hand, hit);
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        int mark = clean ? 0 : s.getValue(MARK) > 0 && s.getValue(YELLOW) != yellow ? s.getValue(MARK) : s.getValue(MARK) % 7 + 1;
        // One dye is good for all the lines of a block.
        if (!clean && s.getValue(MARK) == 0) stack.consume(1, player);
        level.setBlock(p, s.setValue(MARK, mark).setValue(YELLOW, !clean && yellow), Block.UPDATE_ALL);
        level.playSound(null, p, clean ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide) {
            c.getLevel().setBlock(c.getClickedPos(), s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }
}
