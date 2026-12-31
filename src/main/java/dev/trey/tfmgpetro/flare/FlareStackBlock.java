package dev.trey.tfmgpetro.flare;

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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One piece of a flare stack. Pipes may feed any piece; the fluid goes straight to the cap on top. While the flare burns
 * every piece gives off light, so the ground around a tall stack is lit too.
 */
public class FlareStackBlock extends Block implements IWrenchable, com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation {
    @Override public BlockPos getInformationSource(Level level, BlockPos pos, BlockState s) {
        var cap = FlareAccess.find(level, pos);
        return cap == null ? pos : cap.getBlockPos();
    }
    /** How brightly the flare burns: 0 off, 1 small, 2 medium, 3 full. */
    public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, 3);
    /** Which third of a section this is, from the height: every third block carries a flange, like on the columns. */
    public static final IntegerProperty SECTION = IntegerProperty.create("section", 0, 2);

    static BlockState sectioned(BlockState s, BlockPos p) { return s.hasProperty(SECTION) ? s.setValue(SECTION, Math.floorMod(p.getY(), 3)) : s; }

    /** Stacks from before 0.9.8 find their place here. */
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState n, net.minecraft.world.level.LevelAccessor l, BlockPos p, BlockPos np) { return sectioned(s, p); }

    static int light(BlockState s) { return switch (s.getValue(GLOW)) { case 0 -> 0; case 1 -> 7; case 2 -> 11; default -> 15; }; }
    static int glowOf(int intensity) { return intensity <= 0 ? 0 : intensity < 5 ? 1 : intensity < 10 ? 2 : 3; }
    private static final VoxelShape SLIM = box(3, 0, 3, 13, 16, 13), HULL = box(-12, 0, -12, 28, 16, 28);
    private final boolean hull;

    public FlareStackBlock(Properties p, boolean hull) {
        super(p);
        this.hull = hull;
        registerDefaultState(defaultBlockState().setValue(GLOW, 0).setValue(Dyeable.COLOR, 0));
    }

    public boolean isHull() { return hull; }

    /** The sides of a slim piece a pipe comes in from, a bit for each horizontal direction: there, and only there, the model has a short neck. */
    public static int pipeSides(BlockGetter l, BlockPos p) {
        int m = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos q = p.relative(d);
            var t = com.simibubi.create.content.fluids.FluidPropagator.getPipe(l, q);
            if (t != null && t.canHaveFlowToward(l.getBlockState(q), d.getOpposite()) || l.getBlockState(q).getBlock() instanceof dev.trey.tfmgpetro.unit.BigPipeBlock) m |= 1 << d.get2DDataValue();
        }
        return m;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(GLOW, Dyeable.COLOR, SECTION); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return hull ? HULL : SLIM; }
    /** So ladders, levers and the like can be put on the stack. */
    @Override protected VoxelShape getBlockSupportShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.block(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = sectioned(defaultBlockState(), c.getClickedPos());
        for (Direction d : new Direction[]{Direction.DOWN, Direction.UP}) {
            BlockState n = c.getLevel().getBlockState(c.getClickedPos().relative(d));
            if (n.getBlock() instanceof FlareStackBlock) return s.setValue(Dyeable.COLOR, n.getValue(Dyeable.COLOR)).setValue(GLOW, n.getValue(GLOW));
        }
        return s;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        FlarePanel.open(level, pos, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
