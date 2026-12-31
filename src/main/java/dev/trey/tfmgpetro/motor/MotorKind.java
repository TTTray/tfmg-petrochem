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

/** The sizes. FACING is the way the shaft sticks out; the body lies behind it. The core is the block with the shaft. */
public enum MotorKind {
    SMALL("small_motor", 1, 0, 0, 9.28F, 13.21F, 0.127F, 4.82F, 1.89F, 0.12F),
    MEDIUM("medium_motor", 3, 0, 0, 25.92F, 13.21F, 0.158F, 5.54F, 3.01F, 0.14F),
    LARGE("large_motor", 3, 1, 1, 25.92F, 39.81F, 0.408F, 13.03F, 3.01F, 0.36F),
    /** The bearing at the front of the one that is built on a foundation, {@link dev.trey.tfmgpetro.unit.BigMotorBlockEntity}. */
    EXTRA("extra_large_motor_core", 1, 0, 0, 40, 40.5F, 0.62F, 16.8F, 17.8F, 0.52F);

    /** What one puts down in one piece. */
    public static final MotorKind[] LOOSE = {SMALL, MEDIUM, LARGE};

    public final String id;
    /** Blocks from front to back, to either side of the middle, and from the ground up to the shaft. */
    public final int length, side, up;
    /** The display, in pixels: back from the front face, up from the ground, size of a letter's pixel, distance from the middle. */
    public final float lcdBack, lcdUp, lcdScale, lcdOut;
    /** The name plate at the end of the same box: back from the front face, size of a letter's pixel. */
    public final float plateBack, plateScale;
    /** Everything but the core. */
    public final List<Spot> spots = new ArrayList<>();

    /** A place in the motor, counted from the core. */
    public record Spot(int side, int back, int up) {
        public BlockPos at(BlockPos core, Direction shaft) { return core.relative(shaft, -back).relative(shaft.getClockWise(), side).above(up); }
    }

    MotorKind(String id, int length, int side, int up, float lcdBack, float lcdUp, float lcdScale, float lcdOut, float plateBack, float plateScale) {
        this.plateBack = plateBack;
        this.plateScale = plateScale;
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

    private static final int[] LOW = {120, 240, 480}, ALL = {120, 240, 480, 4160, 13_800}, HIGH = {4160, 13_800};
    /** Volts it can be set to. */
    public int[] steps(boolean kit) { return this == EXTRA ? HIGH : kit ? ALL : LOW; }
    /** The block with the terminals on it. */
    public Spot roof() { return new Spot(0, length > 1 ? 1 : 0, up); }

    public double stress() { return Config.motorStress(this); }
    /** Forge Energy per tick at this speed under full load. */
    public double use(float speed) { return Math.abs(speed) * stress() / Config.motorSuPerFe(); }
    /** One second at full power. */
    public int buffer() { return Math.max(1000, (int) (use(256) * 20)); }

    private int w() { return 2 * side + 1; }
    public int index(Spot s) { return s.side + side + w() * s.back + w() * length * (s.up + up); }
    public Spot spot(int i) { return new Spot(i % w() - side, i / w() % length, i / (w() * length) - up); }

    BlockPos core(BlockPos part, BlockState s) {
        Spot spot = spot(s.getValue(MotorPartBlock.PART));
        Direction shaft = s.getValue(MotorPartBlock.FACING);
        return part.relative(shaft, spot.back).relative(shaft.getClockWise(), -spot.side).below(spot.up);
    }

    /** What there is of the model in each of its blocks, for shafts that look south, west, north and east. Made by tools/shapes.py. */
    private static final java.util.Map<String, VoxelShape[][]> SHAPES = new java.util.HashMap<>();
    static {
        try (var in = new java.io.InputStreamReader(java.util.Objects.requireNonNull(MotorKind.class.getResourceAsStream("/tfmgpetro_motor_shapes.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            for (var e : com.google.gson.JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                var blocks = e.getValue().getAsJsonArray();
                VoxelShape[][] all = new VoxelShape[4][blocks.size()];
                for (int i = 0; i < blocks.size(); i++) for (int turn = 0; turn < 4; turn++) {
                    VoxelShape v = Shapes.empty();
                    for (var x : blocks.get(i).getAsJsonArray()) {
                        int[] b = new int[6];
                        for (int k = 0; k < 6; k++) b[k] = x.getAsJsonArray().get(k).getAsInt();
                        for (int k = 0; k < turn; k++) b = new int[]{16 - b[5], b[1], b[0], 16 - b[2], b[4], b[3]}; // a quarter turn: south to west
                        v = Shapes.or(v, Block.box(b[0], b[1], b[2], b[3], b[4], b[5]));
                    }
                    all[turn][i] = v.optimize();
                }
                SHAPES.put(e.getKey(), all);
            }
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    VoxelShape shape(Spot s, Direction shaft) {
        VoxelShape[] all = SHAPES.get(id)[shaft.get2DDataValue()];
        int i = index(s);
        return i < all.length ? all[i] : Shapes.block(); // the game asks for the medium one's block 26 too
    }
}
