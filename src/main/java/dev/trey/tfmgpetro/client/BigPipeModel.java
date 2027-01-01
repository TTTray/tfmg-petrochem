package dev.trey.tfmgpetro.client;

import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.EncasedPipeBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.trey.tfmgpetro.unit.BigPipeBlock;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A big pipe is put together here from the parts of tools/bigpipe_models.py, like our pipeline: round, with bolted flanges. How the ends look follows
 * from what is next to it, so the block does not have to remember it: a flange to tanks, machines and at an open end and every eighth block of a
 * long run, a narrowing to a small pipe, pump or valve. At bends and branches the flange sits on the straight piece beside it.
 */
final class BigPipeModel extends BakedModelWrapper<BakedModel> {
    private static final int NOTHING = 0, FLANGE = 1, THIN = 2, REDUCER = 3, COLLAR = 4;
    private static final String[] NAMES = {"", "flange_", "thin_", "small_", "collar_"};
    /** Three bits for each side, then six for the open ones, and one for the foot under a line on the ground. */
    private static final ModelProperty<Integer> ENDS = new ModelProperty<>();
    private static final int OPEN = 18, FOOT = 24;
    private static final Map<String, ModelResourceLocation> PARTS = new HashMap<>();

    static {
        for (String m : new String[]{"s", "c", "p"}) {
            String b = "bigpipe_" + m + "_";
            for (int mask = 1; mask < 64; mask++) if (mask != 3 && mask != 12 && mask != 48) add(b + "node_" + mask);
            for (Direction d : Direction.values()) add(b + "cone_" + d.getName());
            for (Direction.Axis a : Direction.Axis.values()) for (String c : new String[]{"full", "low", "high", "both"}) { add(b + "body_" + a.getName() + "_" + c); if (!m.equals("p")) add(b + "window_" + a.getName() + "_" + c); }
            if (m.equals("p")) continue;
            for (Direction d : Direction.values()) for (String n : new String[]{"flange_", "thin_", "small_", "collar_", "plug_"}) add(b + n + d.getName());
            add(b + "support_x"); add(b + "support_z");
        }
    }
    private static void add(String n) { PARTS.put(n, BigPumpRenderer.model(n)); }

    private final Map<ModelResourceLocation, BakedModel> models;

    private BigPipeModel(BakedModel original, Map<ModelResourceLocation, BakedModel> models) {
        super(original);
        this.models = models;
    }

    static void register(ModelEvent.RegisterAdditional event) { PARTS.values().forEach(event::register); }

    static void wrap(ModelEvent.ModifyBakingResult event) {
        Map<BakedModel, BakedModel> done = new IdentityHashMap<>();
        for (Block b : new Block[]{Units.PIPE.get(), Units.STEEL_PIPE.get()}) for (BlockState s : b.getStateDefinition().getPossibleStates())
            event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(s), (id, m) -> m instanceof BigPipeModel ? m : done.computeIfAbsent(m, x -> new BigPipeModel(x, event.getModels())));
    }

    private static boolean arm(BlockState s, Direction d) { return s.getValue(BigPipeBlock.ARM.get(d)); }
    /** The way it runs if it is a straight piece, else null. */
    @Nullable
    private static Direction.Axis straight(BlockState s) {
        Direction.Axis a = null;
        for (Direction d : Direction.values()) if (arm(s, d)) {
            if (!arm(s, d.getOpposite()) || a != null && a != d.getAxis()) return null;
            a = d.getAxis();
        }
        return a;
    }
    /** Goes up by one from pipe to pipe, as with the pipeline: a joint between the sixth and seventh of eight, a foot at the first and fifth. */
    private static int along(BlockPos p, Direction.Axis a) { return Math.floorMod(a == Direction.Axis.Y ? p.getY() : p.getX() + p.getZ(), 8); }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState s, ModelData data) {
        int all = 0;
        for (Direction d : Direction.values()) if (arm(s, d)) {
            BlockPos q = pos.relative(d);
            BlockState o = level.getBlockState(q);
            all |= end(level, q, o, pos, s, d) << 3 * d.ordinal();
            if (!(o.getBlock() instanceof BigPipeBlock) && !o.hasBlockEntity() && !o.isSolidRender(level, q)) all |= 1 << OPEN + d.ordinal();
        }
        Direction.Axis line = straight(s);
        if (line != null && line != Direction.Axis.Y && along(pos, line) % 4 == 0 && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) all |= 1 << FOOT;
        return super.getModelData(level, pos, s, data).derive().with(ENDS, all).build();
    }

    private static int end(BlockAndTintGetter level, BlockPos q, BlockState o, BlockPos pos, BlockState s, Direction d) {
        Direction.Axis line = straight(s);
        if (o.getBlock() instanceof BigPipeBlock && arm(o, d.getOpposite())) {
            boolean same = o.is(s.getBlock()) && o.getValue(BigPipeBlock.PAINT) == s.getValue(BigPipeBlock.PAINT);
            if (line == null) return same || straight(o) != null ? NOTHING : THIN;
            if (!same || straight(o) == null) return FLANGE;
            return along(pos, line) == (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 6 : 7) ? FLANGE : NOTHING;
        }
        return small(level, q, o) ? line != null ? REDUCER : COLLAR : FLANGE;
    }

    /** Pipes, pumps and valves as thin as those of Create. A pipe in a casing fills its block, our big pumps have flanges as big as ours. */
    private static boolean small(BlockAndTintGetter level, BlockPos q, BlockState o) {
        Block b = o.getBlock();
        if (b instanceof EncasedPipeBlock || b instanceof dev.trey.tfmgpetro.pump.BigPumpBlock || b instanceof dev.trey.tfmgpetro.pump.BigPumpPartBlock) return false;
        return b instanceof dev.trey.tfmgpetro.valve.ControlValveBlock || b instanceof dev.trey.tfmgpetro.trade.MeterBlock || b instanceof dev.trey.tfmgpetro.valve.ManifoldBlock || b instanceof dev.trey.tfmgpetro.valve.DosingPumpBlock
                || o.hasBlockEntity() && BlockEntityBehaviour.get(level, q, FluidTransportBehaviour.TYPE) != null;
    }

    /** Where nobody can say what is next to it, on something that moves for example, the block still knows the most of it. */
    private static int guess(BlockState s) {
        int all = 0;
        String n = s.getValue(BigPipeBlock.NODE).getSerializedName();
        if (straight(s) != null) for (Direction d : Direction.values()) if (arm(s, d) && (n.equals("true") || n.equals(d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "high" : "low"))) all |= FLANGE << 3 * d.ordinal();
        return all;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        if (s == null || !(s.getBlock() instanceof BigPipeBlock)) return super.getQuads(s, side, rand, data, type);
        if (side != null) return List.of();
        Integer known = data.get(ENDS);
        int ends = known == null ? guess(s) : known, mask = 0;
        Direction.Axis line = straight(s);
        boolean low = false, high = false, paint = s.getValue(BigPipeBlock.PAINT);
        for (Direction d : Direction.values()) {
            if (arm(s, d)) mask |= 1 << d.ordinal();
            if ((ends >> 3 * d.ordinal() & 7) == REDUCER) { if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE) high = true; else low = true; }
        }
        String metal = s.is(Units.PIPE.get()) ? "bigpipe_c_" : "bigpipe_s_", coat = paint ? "bigpipe_p_" : metal;
        List<BakedQuad> all = new ArrayList<>();
        if (line != null) {
            String n = line.getName() + (low && high ? "_both" : low ? "_low" : high ? "_high" : "_full");
            put(all, s.getValue(BigPipeBlock.GLASS) ? metal + "window_" + n : coat + "body_" + n, rand, type);
        } else if (mask != 0) put(all, coat + "node_" + mask, rand, type);
        for (Direction d : Direction.values()) {
            int e = ends >> 3 * d.ordinal() & 7;
            if (e == REDUCER) put(all, coat + "cone_" + d.getName(), rand, type);
            if (e != NOTHING) put(all, metal + NAMES[e] + d.getName(), rand, type);
            // a bend or branch is not hollow all the way: dark and shut a little way in
            if (line == null && (ends >> OPEN + d.ordinal() & 1) == 1) put(all, metal + "plug_" + d.getName(), rand, type);
        }
        if ((ends >> FOOT & 1) == 1 && line != null) put(all, metal + "support_" + line.getName(), rand, type);
        return all;
    }

    private void put(List<BakedQuad> all, String part, RandomSource rand, @Nullable RenderType type) {
        BakedModel m = models.get(PARTS.get(part));
        if (m != null) all.addAll(m.getQuads(null, null, rand, ModelData.EMPTY, type));
    }
}
