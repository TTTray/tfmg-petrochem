package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.PipeConnection;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Pressure in Create pipes at the side of a valve or of our small pump, worked out by Create itself: it is asked as if a
 * mechanical pump stood there. A valve has none of its own. It hands on what a pump pushes into it or draws out of it, so one
 * pump does for the pipes before and behind it, wherever it stands. Without a pump nothing moves.
 */
public final class Push extends PumpBlockEntity {
    private static final ResourceLocation PUMP = ResourceLocation.fromNamespaceAndPath("create", "mechanical_pump");
    private final Direction front;
    private final float force;

    private Push(Level l, BlockPos p, Direction front, float force) {
        super(BuiltInRegistries.BLOCK_ENTITY_TYPE.get(PUMP), p, BuiltInRegistries.BLOCK.get(PUMP).defaultBlockState());
        this.front = front;
        this.force = force;
        setLevel(l);
    }

    @Override public float getSpeed() { return force; }
    @Override protected Direction getFront() { return front; }
    @Override protected boolean isFront(Direction side) { return side == front; }

    /** What a pump that stands behind something of ours draws out of it. It is passed on to the side in front, so a pump works before a valve or after it. */
    public static final class Draw {
        private long asked = -100;
        private boolean busy;

        /** mB per tick a pump draws on that side, from the pressure in Create's pipes. @param own what we press into that pipe ourselves */
        public int by(Level l, BlockPos p, Direction out, Side own) {
            BlockPos q = p.relative(out);
            if (!l.isLoaded(q)) return 0;
            if (l.getBlockEntity(q) instanceof PumpBlockEntity b) return b.getBlockState().getValue(com.simibubi.create.content.fluids.pump.PumpBlock.FACING) == out ? (int) (Math.abs(b.getSpeed()) / 2) : 0;
            var pipe = FluidPropagator.getPipe(l, q);
            if (pipe != null) return own.fresh() ? 0 : Math.max(0, -own.felt(l, p, out));
            return 0;
        }
        /** Whether something that is no pipe of Create, like a big pipe or a pipeline, has just asked for some. It does not say how much. */
        public boolean lately(Level l) { return l.getGameTime() - asked < 20 && l.getGameTime() >= asked; }
        /** Pressure for that. */
        public static final int SOME = 256;

        /** What stands right in front and is no pipe of Create gives it at once. @param has what is here already */
        public net.neoforged.neoforge.fluids.FluidStack through(Level l, java.util.function.Supplier<java.util.List<net.neoforged.neoforge.fluids.capability.IFluidHandler>> from, net.neoforged.neoforge.fluids.capability.templates.FluidTank has, @javax.annotation.Nullable net.neoforged.neoforge.fluids.FluidStack like, int n, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction a) {
            var got = like == null || net.neoforged.neoforge.fluids.FluidStack.isSameFluidSameComponents(like, has.getFluid()) ? has.drain(n, a) : net.neoforged.neoforge.fluids.FluidStack.EMPTY;
            asked = l.getGameTime();
            if (busy || got.getAmount() >= n || got.isEmpty() && !has.isEmpty()) return got;
            busy = true;
            try {
                for (var h : from.get()) {
                    var want = got.isEmpty() ? like : got;
                    int left = n - got.getAmount();
                    if (left <= 0) break;
                    var more = want == null ? h.drain(left, a) : h.drain(want.copyWithAmount(left), a);
                    if (!more.isEmpty()) got = more.copyWithAmount(got.getAmount() + more.getAmount());
                }
            } finally { busy = false; }
            return got;
        }
    }

    /** The end of a pipe or pump of Create that looks at that side of a block, or null. */
    @javax.annotation.Nullable
    public static PipeConnection pipe(Level l, BlockPos p, Direction d) {
        BlockPos q = p.relative(d);
        if (!l.isLoaded(q)) return null;
        var pipe = FluidPropagator.getPipe(l, q);
        return pipe == null ? null : pipe.getConnection(d.getOpposite());
    }
    /** All pressure in that pipe goes, and the pumps on it give theirs again by themselves. */
    public static void afresh(Level l, BlockPos q) { if (l.isLoaded(q)) FluidPropagator.propagateChangedPipe(l, q, l.getBlockState(q)); }

    /** One side of a block. */
    public static final class Side {
        private int last = -1;
        /** How much of the pressure in the pipe there is ours, and which way. */
        private float mine;
        private boolean draws;
        public boolean pushes() { return mine > 0 && !draws; }
        public boolean draws() { return mine > 0 && draws; }
        /** Not looked at since the world was loaded: what is in the pipe may still be ours. */
        public boolean fresh() { return last < 0; }

        /** mB per tick that others push in from that side, negative if they draw. What we do ourselves is left out. */
        public int felt(Level l, BlockPos p, Direction d) {
            if (!(pipe(l, p, d) instanceof PipeConnection c)) return 0;
            float out = c.getPressure().getFirst() - (pushes() ? mine : 0), in = c.getPressure().getSecond() - (draws() ? mine : 0);
            return Math.round((Math.max(0, in) - Math.max(0, out)) / 2);
        }

        /** Now and then. @param pull draws from there instead of pushing into it  @param mb per tick, 0 for no pressure */
        public void want(Level l, BlockPos p, Direction d, boolean pull, int mb) {
            BlockPos q = p.relative(d);
            if (!l.isLoaded(q)) return;
            if (l.getBlockEntity(q) instanceof PumpBlockEntity || !(pipe(l, p, d) instanceof PipeConnection c)) { mine = last = 0; return; }
            if (last < 0) { // the pipe has kept it when the world was saved, we have not
                last = 0;
                mine = 0;
                if (c.hasPressure()) { afresh(l, q); return; }
            }
            if (mb == 0) {
                if (mine > 0) afresh(l, q);
                mine = last = 0;
                return;
            }
            float have = pull ? c.getPressure().getSecond() : c.getPressure().getFirst(), need = mb * 2;
            boolean other = mine > 0 && (draws != pull || mb > last || mb * 2 < last);
            if (!other && have >= (mine > 0 ? mine : need) * 0.9F) return;
            if (other) { // real pumps on that line give theirs again by themselves
                afresh(l, q);
                have = 0;
            }
            new Push(l, p, pull ? d.getOpposite() : d, need).distributePressureTo(d);
            mine = (pull ? c.getPressure().getSecond() : c.getPressure().getFirst()) - have; // less where the pipe branches off at once
            draws = pull;
            last = mb;
        }
    }

    /** Something that knows exactly how much went through it. */
    public interface Counter {
        /** mB, ever. */
        long passed();
    }
}
