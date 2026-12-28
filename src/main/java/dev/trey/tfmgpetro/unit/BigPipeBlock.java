package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.trey.tfmgpetro.Hands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

import javax.annotation.Nullable;
import java.util.Map;

/** A thick pipe of one block. It joins whatever takes fluids: tanks, towers, machines, pumps and small pipes. It holds nothing, see {@link BigPipes}. */
public class BigPipeBlock extends Block implements EntityBlock, IWrenchable {
    public static final Map<Direction, BooleanProperty> ARM = PipeBlock.PROPERTY_BY_DIRECTION;
    /** With flanges: a bend, a branch, an end, or where it meets something that is no big pipe. */
    public static final BooleanProperty NODE = BooleanProperty.create("node");
    public static final BooleanProperty PAINT = BooleanProperty.create("paint");
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    public BigPipeBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(NODE, true).setValue(PAINT, false);
        for (Direction d : Direction.values()) s = s.setValue(ARM.get(d), d.getAxis() == Direction.Axis.Z);
        registerDefaultState(s);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(NODE, PAINT); for (var a : ARM.values()) b.add(a); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    /** Only a painted one has something to remember. */
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PAINT) ? new BigPipeBlockEntity(p, s) : null; }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        int k = 0;
        for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) k |= 1 << d.ordinal();
        if (SHAPES[k] == null) {
            VoxelShape v = box(1, 1, 1, 15, 15, 15);
            for (Direction d : Direction.values()) if ((k >> d.ordinal() & 1) == 1)
                v = Shapes.or(v, box(d == Direction.WEST ? 0 : 1, d == Direction.DOWN ? 0 : 1, d == Direction.NORTH ? 0 : 1, d == Direction.EAST ? 16 : 15, d == Direction.UP ? 16 : 15, d == Direction.SOUTH ? 16 : 15));
            SHAPES[k] = v.optimize();
        }
        return SHAPES[k];
    }

    // ---- what it is joined to

    static boolean is(BlockState s) { return s.getBlock() instanceof BigPipeBlock; }

    /** Whether something that is no big pipe can be joined on that side. */
    static boolean fits(Level l, BlockPos p, Direction d) {
        BlockPos q = p.relative(d);
        if (!l.isLoaded(q)) return false;
        BlockState s = l.getBlockState(q);
        if (s.isAir() || is(s)) return false;
        FluidTransportBehaviour pipe = BlockEntityBehaviour.get(l, q, FluidTransportBehaviour.TYPE);
        return pipe != null ? pipe.canHaveFlowToward(s, d.getOpposite()) : l.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite()) != null;
    }

    /** @param on the side that was clicked; null if it is there already
     *  @param along how it lies as long as it is joined to nothing */
    private BlockState look(Level l, BlockPos p, BlockState s, @Nullable Direction on, Direction.Axis along) {
        boolean fresh = on != null, node = false;
        boolean[] arm = new boolean[6];
        int n = 0;
        Direction one = null;
        for (Direction d : Direction.values()) {
            BlockPos q = p.relative(d);
            if (!l.isLoaded(q)) { arm[d.ordinal()] = s.getValue(ARM.get(d)); if (arm[d.ordinal()]) { n++; one = d; } continue; }
            BlockState o = l.getBlockState(q);
            boolean own = is(o), join = own ? fresh ? d == on || !beside(l, p, d) : o.getValue(ARM.get(d.getOpposite())) : fits(l, p, d);
            if (!join) continue;
            arm[d.ordinal()] = true;
            node |= !own || !o.is(this) || o.getValue(PAINT) != s.getValue(PAINT) && !fresh;
            n++;
            one = d;
        }
        // An end is open and has a flange, so one sees where the line goes on.
        if (n <= 1) for (Direction d : Direction.values()) if (d.getAxis() == (one == null ? along : one.getAxis()) && !arm[d.ordinal()] && !(l.isLoaded(p.relative(d)) && is(l.getBlockState(p.relative(d))))) { arm[d.ordinal()] = true; node = true; }
        int all = 0;
        boolean straight = false;
        for (Direction d : Direction.values()) if (arm[d.ordinal()]) { all++; straight |= arm[d.getOpposite().ordinal()]; }
        for (Direction d : Direction.values()) s = s.setValue(ARM.get(d), arm[d.ordinal()]);
        return s.setValue(NODE, node || !(all == 2 && straight));
    }

    /** Two lines side by side stay two: it joins a pipe that was clicked, one whose end looks here, and one it runs into. */
    private static boolean beside(Level l, BlockPos p, Direction d) { return !l.getBlockState(p.relative(d)).getValue(ARM.get(d.getOpposite())) && !is(l.getBlockState(p.relative(d, -1))); }

    private static Direction.Axis along(BlockState s) { for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) return d.getAxis(); return Direction.Axis.Z; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction face = c.getClickedFace();
        BlockState at = c.getLevel().getBlockState(c.getClickedPos().relative(face, -1));
        boolean on = is(at) || fits(c.getLevel(), c.getClickedPos(), face.getOpposite());
        return look(c.getLevel(), c.getClickedPos(), defaultBlockState(), face.getOpposite(), on || face.getAxis().isHorizontal() ? face.getAxis() : c.getHorizontalDirection().getAxis());
    }

    /** For tests and pictures: laid as if by hand. */
    static void lay(Level l, BlockPos p, Block what, Direction way, int color) {
        BigPipeBlock b = (BigPipeBlock) what;
        l.setBlock(p, b.look(l, p, b.defaultBlockState(), way.getOpposite(), way.getAxis()), UPDATE_ALL);
        if (color > 0) color(l, p, color);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor a, BlockPos p, BlockPos q) {
        return a instanceof Level l && !l.isClientSide ? look(l, p, s, null, along(s)) : s;
    }

    /** A machine has come to this side of it, or its flange has. */
    static void greet(Level l, BlockPos p) {
        BlockState s = l.getBlockState(p);
        if (!(s.getBlock() instanceof BigPipeBlock b)) return;
        BlockState now = b.look(l, p, s, null, along(s));
        if (now != s) l.setBlock(p, now, UPDATE_ALL);
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, l, p, old, moving);
        if (l.isClientSide || s == old) return;
        BigPipes.touch(l, p);
        if (!old.is(this)) l.invalidateCapabilities(p);
    }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState now, boolean moving) {
        if (!l.isClientSide) BigPipes.touch(l, p);
        super.onRemove(s, l, p, now, moving);
        if (!l.isClientSide && !now.is(this)) l.invalidateCapabilities(p);
    }

    // ---- by hand

    /** Takes one arm off, or puts it on again. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        Level l = c.getLevel();
        BlockPos p = c.getClickedPos();
        Direction d = c.getClickedFace();
        BlockState n = l.getBlockState(p.relative(d));
        if (!is(n)) return InteractionResult.PASS;
        if (l.isClientSide) return InteractionResult.SUCCESS;
        boolean now = !s.getValue(ARM.get(d));
        l.setBlock(p.relative(d), n.setValue(ARM.get(d.getOpposite()), now), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        greet(l, p);
        greet(l, p.relative(d));
        IWrenchable.playRotateSound(l, p);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return BigPipes.paint(level, p, stack, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn
        if (!l.isClientSide && BigPipes.at(l, p) instanceof BigPipes.Net n) player.displayClientMessage(n.status(), true);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    static void color(Level l, BlockPos p, int c) {
        BlockState s = l.getBlockState(p);
        if (!is(s)) return;
        if (s.getValue(PAINT) != c > 0) l.setBlock(p, s.setValue(PAINT, c > 0), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        if (l.getBlockEntity(p) instanceof BigPipeBlockEntity b) b.color(c);
    }
    static int color(Level l, BlockPos p) { return l.getBlockEntity(p) instanceof BigPipeBlockEntity b ? b.color() : 0; }
}
