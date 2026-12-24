package dev.trey.tfmgpetro.pump;

import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * The four sizes. FACING of the straight ones is the way they pump, with the shaft across. The two small ones are bent:
 * they pump upwards, draw from the side counter-clockwise of FACING and take the shaft from the clockwise side.
 */
public enum PumpKind {
    UTILITY("utility_pump", 0, 0, 1, 0, true),
    FEED("feed_pump", 1, 0, 1, 0, true),
    STANDARD("big_pump", 1, 1, 2, 0, false),
    LARGE("large_pump", 2, 2, 3, 1, false);

    public final String id;
    /** Blocks from the core to the side (along the shaft) and to the front (along the flow). */
    public final int side, front, height;
    /** Height of the shaft above the pipes, in blocks. */
    public final int shaftUp;
    public final boolean bent;
    /** Everything around the core that belongs to it. */
    final List<BigPumpPartBlock.Spot> spots = new ArrayList<>();

    PumpKind(String id, int side, int front, int height, int shaftUp, boolean bent) {
        this.id = id;
        this.side = side;
        this.front = front;
        this.height = height;
        this.shaftUp = shaftUp;
        this.bent = bent;
        for (int up = 0; up < height; up++) for (int along = -front; along <= front; along++) for (int s = -side; s <= side; s++) {
            var spot = new BigPumpPartBlock.Spot(s, along, up);
            // The standard pump has always taken up its whole box; the large one leaves out what it does not touch.
            if ((s != 0 || along != 0 || up != 0) && (front < 2 || !shape(spot).isEmpty())) spots.add(spot);
        }
    }

    public int flow() { return switch (this) { case UTILITY -> Config.utilityPumpFlow(); case FEED -> Config.feedPumpFlow(); case STANDARD -> Config.bigPumpFlow(); case LARGE -> Config.largePumpFlow(); }; }
    public double stress() { return switch (this) { case UTILITY -> Config.utilityPumpStress(); case FEED -> Config.feedPumpStress(); case STANDARD -> Config.bigPumpStress(); case LARGE -> Config.largePumpStress(); }; }
    /** Create pipes it reaches on either side, 0 for the same as a mechanical pump. */
    public int range() { return bent ? 0 : Config.bigPumpRange(); }
    /** Blocks of pipeline it pushes through, 0 if it is no pipeline pump. */
    public int pipeline() { return switch (this) { case STANDARD -> Config.pipelineBlocksPerPump(); case LARGE -> Config.pipelineBlocksPerLargePump(); default -> 0; }; }
    /** Blocks it adds to the length of a pipeline. */
    public int length() { return 2 * front + 1; }

    int index(BigPumpPartBlock.Spot s) { return s.side() + side + (2 * side + 1) * (s.along() + front) + (2 * side + 1) * (2 * front + 1) * s.up(); }
    BigPumpPartBlock.Spot spot(int i) {
        int w = 2 * side + 1, d = 2 * front + 1;
        return new BigPumpPartBlock.Spot(i % w - side, i / w % d - front, i / (w * d));
    }

    boolean nozzle(BigPumpPartBlock.Spot s) { return this == FEED ? s.side() == -1 : s.side() == 0 && s.along() != 0 && s.up() == 0; }
    boolean shaft(BigPumpPartBlock.Spot s) { return this == FEED ? s.side() == 1 : s.along() == 0 && s.up() == shaftUp; }

    Direction discharge(BlockState s) { return bent ? Direction.UP : s.getValue(BigPumpBlock.FACING); }
    Direction suction(BlockState s) { return bent ? s.getValue(BigPumpBlock.FACING).getCounterClockWise() : s.getValue(BigPumpBlock.FACING).getOpposite(); }

    /** Whether the core itself has a shaft on that side. */
    boolean coreShaft(BlockState s, Direction face) {
        if (shaftUp > 0) return face == Direction.UP; // from the row of shafts above it
        Direction flow = s.getValue(BigPumpBlock.FACING);
        return bent ? face == flow.getClockWise() : face.getAxis() == BigPumpBlock.shaftAxis(flow);
    }

    /** The two ways through a nozzle. */
    boolean nozzleOpen(Direction flow, Direction d) { return this == FEED ? d == flow || d == flow.getClockWise() : d.getAxis() == flow.getAxis(); }

    VoxelShape shape(BigPumpPartBlock.Spot s) {
        int x = Math.abs(s.side()), z = Math.abs(s.along());
        return switch (this) {
            case UTILITY, FEED -> Shapes.block();
            case STANDARD -> s.up() == 1 ? x == 0 ? low(9) : z == 0 ? low(3) : Shapes.empty() : x != 0 && z != 0 ? low(4) : Shapes.block();
            case LARGE -> switch (s.up()) {
                case 0 -> x == 0 || z == 0 ? Shapes.block() : z == 1 ? low(4) : Shapes.empty();
                case 1 -> z == 0 ? Shapes.block() : z == 1 && x < 2 ? low(10) : Shapes.empty();
                default -> z == 0 && x < 2 ? low(12) : Shapes.empty();
            };
        };
    }

    private static VoxelShape low(int h) { return Block.box(0, 0, 0, 16, h, 16); }

    BlockPos core(BlockPos part, BlockState s) {
        var spot = spot(s.getValue(BigPumpPartBlock.PART));
        Direction flow = s.getValue(BigPumpPartBlock.FACING);
        return part.relative(flow, -spot.along()).relative(flow.getClockWise(), -spot.side()).below(spot.up());
    }
}
