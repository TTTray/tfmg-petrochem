package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A furnace stack stands higher than the furnace's own blocks: these, unseen, make it solid. They stand only on the furnace and on each other, so they go with it. */
public class StackBlock extends Block {
    /** Which way the middle of the stack lies half a block off the middle of this one: 0 not at all, else a horizontal direction. */
    public static final IntegerProperty SHIFT = IntegerProperty.create("shift", 0, 4);
    private static final VoxelShape[] SHAPES = new VoxelShape[5];
    static {
        for (int s = 0; s < 5; s++) {
            Direction d = s == 0 ? null : Direction.from2DDataValue(s - 1);
            int x = d == null ? 0 : d.getStepX() * 8, z = d == null ? 0 : d.getStepZ() * 8;
            // eight sides near enough, 18 pixels across like the pipe in the model
            SHAPES[s] = Shapes.or(part(-1 + x, 3 + z, 17 + x, 13 + z), part(3 + x, -1 + z, 13 + x, 17 + z), part(1 + x, 1 + z, 15 + x, 15 + z)).optimize();
        }
    }
    /** A column over two blocks is cut at their border, one over its own block may stick out a pixel. */
    private static VoxelShape part(int x0, int z0, int x1, int z1) {
        if (x1 - x0 < 1 || z1 - z0 < 1) return Shapes.empty();
        x0 = Math.max(x0, -1); z0 = Math.max(z0, -1); x1 = Math.min(x1, 17); z1 = Math.min(z1, 17);
        return box(x0, 0, z0, x1, 16, z1);
    }

    public StackBlock(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(SHIFT, 0)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(SHIFT); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPES[s.getValue(SHIFT)]; }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Override protected VoxelShape getVisualShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }

    private static boolean holds(BlockState below) { return below.is(Units.STACK.get()) || below.is(Units.PART.get()) || below.is(Units.SHAFT.get()); }
    @Override protected boolean canSurvive(BlockState s, LevelReader l, BlockPos p) { return holds(l.getBlockState(p.below())); }
    @Override protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor l, BlockPos p, BlockPos from) {
        return d == Direction.DOWN && !holds(other) ? Blocks.AIR.defaultBlockState() : s;
    }

    /** Whose stack it is: the furnace at the foot of the column. */
    private static BlockPos foot(Level l, BlockPos p) { while (l.getBlockState(p).getBlock() instanceof StackBlock) p = p.below(); return p; }
    @Override public boolean onDestroyedByPlayer(BlockState s, Level level, BlockPos p, Player player, boolean harvest, net.minecraft.world.level.material.FluidState f) {
        BlockPos foot = foot(level, p);
        if (UnitIndex.of(level).get(foot) instanceof UnitBlockEntity u) u.broken(foot, player); // as hitting the furnace does: the last part comes off
        else return super.onDestroyedByPlayer(s, level, p, player, harvest, f);
        return false;
    }
    @Override protected float getDestroyProgress(BlockState s, Player player, BlockGetter l, BlockPos p) { return super.getDestroyProgress(s, player, l, p) * UnitPartBlock.TOUGH; }
    @Override public ItemStack getCloneItemStack(BlockState s, HitResult h, LevelReader level, BlockPos p, Player player) {
        return level instanceof Level l && UnitIndex.of(l).get(foot(l, p)) instanceof UnitBlockEntity u ? UnitPartBlock.named(u) : ItemStack.EMPTY;
    }
}
