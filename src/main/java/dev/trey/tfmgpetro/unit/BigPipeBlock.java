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
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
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
    public static final EnumProperty<Rims> NODE = EnumProperty.create("node", Rims.class);
    /** Which arms have one: a straight piece only where the line ends or meets something else, bends and branches all of them. */
    public enum Rims implements StringRepresentable {
        NONE("false"), ALL("true"), LOW("low"), HIGH("high");
        private final String id; // the first two are what older worlds have
        Rims(String id) { this.id = id; }
        @Override public String getSerializedName() { return id; }
        static Rims of(boolean low, boolean high) { return low ? high ? ALL : LOW : high ? HIGH : NONE; }
    }
    /** With a window, by wrench. Such a piece runs straight through and joins nothing beside it. */
    public static final BooleanProperty GLASS = BooleanProperty.create("glass");
    /** Somebody has taken it off a tank or a machine with a wrench, and it stays off. Which side is in the block entity. */
    public static final BooleanProperty CUT = BooleanProperty.create("cut");
    public static final BooleanProperty PAINT = BooleanProperty.create("paint");
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    public BigPipeBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(NODE, Rims.ALL).setValue(PAINT, false).setValue(GLASS, false).setValue(CUT, false);
        for (Direction d : Direction.values()) s = s.setValue(ARM.get(d), d.getAxis() == Direction.Axis.Z);
        registerDefaultState(s);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(NODE, PAINT, GLASS, CUT); for (var a : ARM.values()) b.add(a); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    /** Only a painted one, or one that was cut, has something to remember. */
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PAINT) || s.getValue(CUT) ? new BigPipeBlockEntity(p, s) : null; }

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

    /** Whether a pipe on that side may join: not where somebody has cut it, and not beside a window. */
    public static boolean open(BlockGetter l, BlockPos p, BlockState s, Direction d) {
        return is(s) && (s.getValue(ARM.get(d)) || !s.getValue(GLASS) && !(s.getValue(CUT) && l.getBlockEntity(p) instanceof BigPipeBlockEntity b && (b.cuts() >> d.ordinal() & 1) == 1));
    }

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

    /** Sides somebody has cut. */
    static int cuts(Level l, BlockPos p, BlockState s) { return s.getValue(CUT) && l.getBlockEntity(p) instanceof BigPipeBlockEntity b ? b.cuts() : 0; }

    /** @param on the side that was clicked; null if it is there already
     *  @param along how it lies as long as it is joined to nothing */
    private BlockState look(Level l, BlockPos p, BlockState s, @Nullable Direction on, Direction.Axis along) { return look(l, p, s, on, along, false); }
    /** A new piece also joins every end beside it that leads nowhere yet. @param ground put on the ground and not onto a pipe: then also the ends of lines that run the same way */
    private BlockState look(Level l, BlockPos p, BlockState s, @Nullable Direction on, Direction.Axis along, boolean ground) {
        boolean fresh = on != null, glass = s.getValue(GLASS);
        int cut = cuts(l, p, s);
        boolean[] arm = new boolean[6], rim = new boolean[6];
        int n = 0;
        Direction one = null;
        for (Direction d : Direction.values()) {
            int i = d.ordinal();
            if (glass && d.getAxis() != along) continue;
            BlockPos q = p.relative(d);
            if (!l.isLoaded(q)) { arm[i] = s.getValue(ARM.get(d)); rim[i] = arm[i] && s.getValue(NODE) == (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? Rims.HIGH : Rims.LOW); if (arm[i]) { n++; one = d; } continue; }
            BlockState o = l.getBlockState(q);
            boolean own = is(o), join = own ? fresh ? (d == on || !beside(l, p, d) || loose(l, q, o) && (ground || !level(l, p, on, along, d, q, o))) && !(o.getValue(GLASS) && !o.getValue(ARM.get(d))) : o.getValue(ARM.get(d.getOpposite())) : (cut >> i & 1) == 0 && fits(l, p, d);
            if (!join) continue;
            arm[i] = true;
            rim[i] = !own || !o.is(this) || o.getValue(PAINT) != s.getValue(PAINT) && !fresh;
            n++;
            one = d;
        }
        // An end is open and has a flange, so one sees where the line goes on.
        if (n <= 1 || glass) for (Direction d : Direction.values()) if (d.getAxis() == (glass || one == null ? along : one.getAxis()) && !arm[d.ordinal()] && (glass || (cut >> d.ordinal() & 1) == 0 && !(l.isLoaded(p.relative(d)) && is(l.getBlockState(p.relative(d)))))) { arm[d.ordinal()] = true; rim[d.ordinal()] = true; }
        int all = 0;
        Direction through = null;
        for (Direction d : Direction.values()) if (arm[d.ordinal()]) { all++; if (arm[d.getOpposite().ordinal()]) through = d; }
        for (Direction d : Direction.values()) s = s.setValue(ARM.get(d), arm[d.ordinal()]);
        if (all != 2 || through == null) return s.setValue(NODE, Rims.ALL);
        if (through.getAxisDirection() == Direction.AxisDirection.NEGATIVE) through = through.getOpposite();
        return s.setValue(NODE, Rims.of(rim[through.getOpposite().ordinal()], rim[through.ordinal()]));
    }

    /** A side where the line just stops, though it looks as if it went on. Null if there is none. */
    @Nullable
    public static Direction end(BlockGetter l, BlockPos p, BlockState s) {
        if (is(s)) for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) {
            BlockState o = l.getBlockState(p.relative(d));
            if (is(o) ? !o.getValue(ARM.get(d.getOpposite())) : o.canBeReplaced()) return d;
        }
        return null;
    }

    /** Two lines side by side stay two: it joins a pipe that was clicked, one whose end looks here, and one it runs into. */
    private static boolean beside(Level l, BlockPos p, Direction d) { return !l.getBlockState(p.relative(d)).getValue(ARM.get(d.getOpposite())) && !is(l.getBlockState(p.relative(d, -1))); }

    /** Two lines that run side by side the same way: the one that is being laid now goes past the end of the other. If they come from both sides, their ends meet. */
    private static boolean level(Level l, BlockPos p, Direction on, Direction.Axis along, Direction d, BlockPos q, BlockState o) {
        if (d.getAxis() == along) return false;
        Direction from = null;
        for (Direction x : Direction.values()) if (o.getValue(ARM.get(x)) && (is(l.getBlockState(q.relative(x))) ? l.getBlockState(q.relative(x)).getValue(ARM.get(x.getOpposite())) : fits(l, q, x))) from = x;
        if (from == null || from.getAxis() != along) return false; // on its own, or round a corner
        BlockPos b = p.relative(on);
        return from != on.getOpposite() || !is(l.getBlockState(b)) && !fits(l, p, on);
    }

    /** The end of a line, or a piece on its own: at most one of its sides is joined to anything. */
    private static boolean loose(Level l, BlockPos p, BlockState s) {
        int n = 0;
        for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) {
            BlockState o = l.getBlockState(p.relative(d));
            if (is(o) ? o.getValue(ARM.get(d.getOpposite())) : fits(l, p, d)) n++;
        }
        return n <= 1;
    }

    private static Direction.Axis along(BlockState s) { for (Direction d : Direction.values()) if (s.getValue(ARM.get(d)) && s.getValue(ARM.get(d.getOpposite()))) return d.getAxis(); for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) return d.getAxis(); return Direction.Axis.Z; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction face = c.getClickedFace();
        BlockState at = c.getLevel().getBlockState(c.getClickedPos().relative(face, -1));
        boolean on = is(at) || fits(c.getLevel(), c.getClickedPos(), face.getOpposite());
        BlockState s = look(c.getLevel(), c.getClickedPos(), defaultBlockState(), face.getOpposite(), on || face.getAxis().isHorizontal() ? face.getAxis() : c.getHorizontalDirection().getAxis(), !on && face.getAxis().isVertical());
        // Looking down on top of something with no port it stands up, like a pipe of Create.
        if (on || face.getAxis().isHorizontal() || c.getNearestLookingDirection().getAxis() != Direction.Axis.Y) return s;
        for (Direction d : Direction.values()) if (s.getValue(ARM.get(d)) && (is(c.getLevel().getBlockState(c.getClickedPos().relative(d))) || fits(c.getLevel(), c.getClickedPos(), d))) return s;
        for (Direction d : Direction.values()) s = s.setValue(ARM.get(d), d.getAxis() == Direction.Axis.Y);
        return s.setValue(NODE, Rims.ALL);
    }

    /** For tests and pictures: laid as if by hand. */
    static void lay(Level l, BlockPos p, Block what, Direction way, int color) {
        BigPipeBlock b = (BigPipeBlock) what;
        l.setBlock(p, b.look(l, p, b.defaultBlockState(), way.getOpposite(), way.getAxis()), UPDATE_ALL);
        if (color > 0) color(l, p, color);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor a, BlockPos p, BlockPos q) {
        if (!(a instanceof Level l) || l.isClientSide) return s;
        BlockState now = look(l, p, s, null, along(s));
        // An open end looks the same before and after a tank is put against it, so nobody else would tell the line.
        if (now == s && !is(n)) BigPipes.met(l, p, q, s.getValue(ARM.get(d)) && !n.isAir());
        return now;
    }

    /** For tests: clicked onto the ground. */
    static void drop(Level l, BlockPos p, Block what, Direction.Axis along) { BigPipeBlock b = (BigPipeBlock) what; l.setBlock(p, b.look(l, p, b.defaultBlockState(), Direction.DOWN, along, true), UPDATE_ALL); }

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
        // Whatever it joins learns of it before anybody looks around: with several at once the first would make it let go of the others.
        if (!old.is(this)) for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) {
            BlockPos q = p.relative(d);
            if (l.isLoaded(q) && is(l.getBlockState(q)) && !l.getBlockState(q).getValue(ARM.get(d.getOpposite())) && !l.getBlockState(q).getValue(GLASS)) l.setBlock(q, l.getBlockState(q).setValue(ARM.get(d.getOpposite()), true), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        }
        BigPipes.touch(l, p);
        if (!old.is(this)) l.invalidateCapabilities(p);
    }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState now, boolean moving) {
        if (!l.isClientSide) BigPipes.touch(l, p);
        super.onRemove(s, l, p, now, moving);
        if (!l.isClientSide && !now.is(this)) l.invalidateCapabilities(p);
    }

    // ---- by hand

    /** Where on the face: near an edge it is about that side, in the middle about the piece itself. */
    @Nullable
    static Direction near(BlockPos p, UseOnContext c) {
        net.minecraft.world.phys.Vec3 at = c.getClickLocation().subtract(net.minecraft.world.phys.Vec3.atCenterOf(p));
        Direction best = null;
        double most = 0.28;
        for (Direction d : Direction.values()) if (d.getAxis() != c.getClickedFace().getAxis()) {
            double x = at.x * d.getStepX() + at.y * d.getStepY() + at.z * d.getStepZ();
            if (x > most) { most = x; best = d; }
        }
        return best;
    }

    /** Like a pipe of Create: a straight one gets a window and lets go of everything beside it, and back. On bends and branches it takes off the side that was clicked, or puts it on again. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        Level l = c.getLevel();
        BlockPos p = c.getClickedPos();
        if (l.isClientSide) return InteractionResult.SUCCESS;
        Direction face = c.getClickedFace(), d = near(p, c);
        if (s.getValue(GLASS)) l.setBlock(p, look(l, p, s.setValue(GLASS, false), null, along(s)), UPDATE_ALL);
        else if (is(l.getBlockState(p.relative(face)))) turn(l, p, s, face, !s.getValue(ARM.get(face)) || !l.getBlockState(p.relative(face)).getValue(ARM.get(face.getOpposite()))); // two lines side by side
        else if (d != null && is(l.getBlockState(p.relative(d))) && !(s.getValue(ARM.get(d)) && l.getBlockState(p.relative(d)).getValue(ARM.get(d.getOpposite())))) turn(l, p, s, d, true); // on the seam between two that do not know of each other
        else {
            Direction.Axis line = null;
            int arms = 0;
            for (Direction x : Direction.values()) if (s.getValue(ARM.get(x))) { arms++; if (s.getValue(ARM.get(x.getOpposite())) && (line == null || x.getAxis() == face.getClockWise(axis(face)).getAxis())) line = x.getAxis(); }
            boolean side = d != null && (s.getValue(ARM.get(d)) || is(l.getBlockState(p.relative(d))) || fits(l, p, d));
            if (line != null && line != face.getAxis() && (arms == 2 || !side || d.getAxis() == line)) window(l, p, s, line);
            else if (side) turn(l, p, s, d, !s.getValue(ARM.get(d)));
            else return InteractionResult.PASS;
        }
        IWrenchable.playRotateSound(l, p);
        return InteractionResult.SUCCESS;
    }
    private static Direction.Axis axis(Direction face) { return face.getAxis() == Direction.Axis.Y ? Direction.Axis.X : Direction.Axis.Y; }

    private void window(Level l, BlockPos p, BlockState s, Direction.Axis line) {
        BlockState now = s.setValue(GLASS, true).setValue(CUT, false);
        for (Direction x : Direction.values()) now = now.setValue(ARM.get(x), x.getAxis() == line);
        // what was joined beside it lets go
        l.setBlock(p, look(l, p, now, null, line), UPDATE_ALL);
        for (Direction x : Direction.values()) if (x.getAxis() != line) greet(l, p.relative(x));
        l.invalidateCapabilities(p);
    }

    /** One arm off or on. */
    private void turn(Level l, BlockPos p, BlockState s, Direction d, boolean now) {
        BlockPos q = p.relative(d);
        BlockState n = l.getBlockState(q);
        if (is(n)) {
            if (n.getValue(GLASS) && !(now && n.getValue(ARM.get(d.getOpposite())))) return;
            l.setBlock(q, n.setValue(ARM.get(d.getOpposite()), now), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
            if (!now) l.setBlock(p, s.setValue(ARM.get(d), false), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        } else {
            int k = cuts(l, p, s), m = now ? k & ~(1 << d.ordinal()) : k | 1 << d.ordinal();
            l.setBlock(p, l.getBlockState(p).setValue(CUT, m != 0), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
            if (l.getBlockEntity(p) instanceof BigPipeBlockEntity b) b.cuts(m);
        }
        greet(l, p);
        greet(l, q);
        BigPipes.touch(l, p);
        l.invalidateCapabilities(p);
        l.updateNeighborsAt(p, this); // a pipe of Create on that side has to look again
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return BigPipes.paint(level, p, stack, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn
        if (!l.isClientSide && BigPipes.at(l, p) instanceof BigPipes.Net n) player.displayClientMessage(end(l, p, s) instanceof Direction d ? n.status().copy().append(". ").append(net.minecraft.network.chat.Component.translatable("tfmgpetro.pipe.open_end")) : n.status(), true);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    static void color(Level l, BlockPos p, int c) {
        BlockState s = l.getBlockState(p);
        if (!is(s)) return;
        if (s.getValue(PAINT) != c > 0) l.setBlock(p, s.setValue(PAINT, c > 0), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        if (l.getBlockEntity(p) instanceof BigPipeBlockEntity b) b.color(c);
    }
    static int color(Level l, BlockPos p) { return l.getBlockEntity(p) instanceof BigPipeBlockEntity b && l.getBlockState(p).getValue(PAINT) ? b.color() : 0; }
}
