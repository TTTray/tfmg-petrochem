package dev.trey.tfmgpetro.motor;

import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/** The three sizes. FACING is the way the shaft sticks out; the body lies behind it. The core is the block with the shaft. */
public enum MotorKind {
    SMALL("small_motor", 1, 0, 0, 9.28F, 13.21F, 0.127F, 4.82F),
    MEDIUM("medium_motor", 3, 0, 0, 25.92F, 13.21F, 0.158F, 5.54F),
    LARGE("large_motor", 3, 1, 1, 25.92F, 39.81F, 0.408F, 13.03F);

    public final String id;
    /** Blocks from front to back, to either side of the middle, and from the ground up to the shaft. */
    public final int length, side, up;
    /** The display, in pixels: back from the front face, up from the ground, size of a letter's pixel, distance from the middle. */
    public final float lcdBack, lcdUp, lcdScale, lcdOut;
    /** Everything but the core. */
    public final List<Spot> spots = new ArrayList<>();

    /** A place in the motor, counted from the core. */
    public record Spot(int side, int back, int up) {
        public BlockPos at(BlockPos core, Direction shaft) { return core.relative(shaft, -back).relative(shaft.getClockWise(), side).above(up); }
    }

    MotorKind(String id, int length, int side, int up, float lcdBack, float lcdUp, float lcdScale, float lcdOut) {
        this.id = id;
        this.length = length;
        this.side = side;
        this.up = up;
        this.lcdBack = lcdBack;
        this.lcdUp = lcdUp;
        this.lcdScale = lcdScale;
        this.lcdOut = lcdOut;
        for (int u = -up; u <= up; u++) for (int b = 0; b < length; b++) for (int s = -side; s <= side; s++) if (u != 0 || b != 0 || s != 0) spots.add(new Spot(s, b, u));
    }

    public double stress() { return Config.motorStress(this); }
    /** Forge Energy per tick at this speed under full load. */
    public double use(float speed) { return Math.abs(speed) * stress() / Config.motorSuPerFe(); }
    /** Two seconds at full power. */
    public int buffer() { return Math.max(1000, (int) (use(256) * 40)); }

    private int w() { return 2 * side + 1; }
    public int index(Spot s) { return s.side + side + w() * s.back + w() * length * (s.up + up); }
    public Spot spot(int i) { return new Spot(i % w() - side, i / w() % length, i / (w() * length) - up); }

    BlockPos core(BlockPos part, BlockState s) {
        Spot spot = spot(s.getValue(MotorPartBlock.PART));
        Direction shaft = s.getValue(MotorPartBlock.FACING);
        return part.relative(shaft, spot.back).relative(shaft.getClockWise(), -spot.side).below(spot.up);
    }

    VoxelShape shape(Spot s) {
        if (this != LARGE) return Block.box(1, 0, 1, 15, 14, 15);
        if (s.up < 1) return Shapes.block();
        return Block.box(0, 0, 0, 16, s.side != 0 ? 7 : s.back == 0 ? 9 : 14, 16);
    }
}
