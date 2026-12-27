package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * Pressure in Create pipes at the side of a valve or of our small pump, worked out by Create itself: it is asked as if a
 * mechanical pump stood there. A valve has none of its own. It hands on what a pump has pushed into it, so one pump does for
 * the pipes before and behind it, and with nothing coming in there is nothing to hand on.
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

    /** One side of a block. */
    public static final class Side {
        private int last = -1;

        /** Now and then. @param pull draws from there instead of pushing into it  @param mb per tick, 0 for no pressure */
        public void want(Level l, BlockPos p, Direction d, boolean pull, int mb) {
            BlockPos q = p.relative(d);
            if (!l.isLoaded(q)) return;
            var pipe = FluidPropagator.getPipe(l, q);
            if (pipe == null || l.getBlockEntity(q) instanceof PumpBlockEntity || !(pipe.getConnection(d.getOpposite()) instanceof com.simibubi.create.content.fluids.PipeConnection c)) { last = -1; return; }
            float have = pull ? c.getPressure().getSecond() : c.getPressure().getFirst(), need = mb * 2;
            boolean other = last >= 0 && last != mb;
            last = mb;
            if (other ? have == need : have >= need * 0.9F) return;
            // What is there of an old setting goes; real pumps on that line give theirs again by themselves.
            if (have > 0) FluidPropagator.propagateChangedPipe(l, q, l.getBlockState(q));
            if (mb > 0) new Push(l, p, pull ? d.getOpposite() : d, need).distributePressureTo(d);
        }
    }

    /** Something that knows exactly how much went through it. */
    public interface Counter {
        /** mB, ever. */
        long passed();
    }
}
