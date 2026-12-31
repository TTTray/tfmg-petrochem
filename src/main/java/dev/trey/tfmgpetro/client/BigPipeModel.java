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
 * How the ends of a big pipe look. That follows from what is next to it, so the block does not have to remember it:
 * a flange to tanks, machines and at an open end, a reducer to a small pipe, pump or valve. At bends and branches the flange sits on the
 * straight piece beside it, where it cannot run into another one.
 */
final class BigPipeModel extends BakedModelWrapper<BakedModel> {
    private static final int NOTHING = 0, FLANGE = 1, THIN = 2, REDUCER = 3, COLLAR = 4;
    private static final String[] NAMES = {"", "rim_", "thin_", "taper_", "collar_"};
    /** Three bits for each side. */
    private static final ModelProperty<Integer> ENDS = new ModelProperty<>();
    private static final Map<String, ModelResourceLocation> PARTS = new HashMap<>();

    static {
        for (String b : new String[]{"water_main/", "steel_main/"}) {
            for (Direction d : Direction.values()) for (String n : new String[]{"rim_", "thin_", "taper_", "collar_", "painted_taper_"}) add(b + n + d.getName());
            for (Direction.Axis a : Direction.Axis.values()) for (String c : new String[]{"low", "high", "both"}) for (String n : new String[]{b + "body_%s_%s_0", b + "body_%s_%s_1", b + "window_%s_%s", "main_paint/body_%s_%s"}) add(n.formatted(a.getName(), c));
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

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState s, ModelData data) {
        int all = 0;
        for (Direction d : Direction.values()) if (arm(s, d)) all |= end(level, pos.relative(d), s, d) << 3 * d.ordinal();
        return super.getModelData(level, pos, s, data).derive().with(ENDS, all).build();
    }

    private static int end(BlockAndTintGetter level, BlockPos q, BlockState s, Direction d) {
        boolean line = straight(s) != null;
        BlockState o = level.getBlockState(q);
        if (o.getBlock() instanceof BigPipeBlock && arm(o, d.getOpposite())) {
            boolean same = o.is(s.getBlock()) && o.getValue(BigPipeBlock.PAINT) == s.getValue(BigPipeBlock.PAINT);
            return line ? same && straight(o) != null ? NOTHING : FLANGE : same || straight(o) != null ? NOTHING : THIN;
        }
        return small(level, q, o) ? line ? REDUCER : COLLAR : line ? FLANGE : THIN;
    }

    /** Pipes, pumps and valves as thin as those of Create. A pipe in a casing fills its block, our big pumps have flanges as big as ours. */
    private static boolean small(BlockAndTintGetter level, BlockPos q, BlockState o) {
        Block b = o.getBlock();
        if (b instanceof EncasedPipeBlock || b instanceof dev.trey.tfmgpetro.pump.BigPumpBlock || b instanceof dev.trey.tfmgpetro.pump.BigPumpPartBlock) return false;
        return b instanceof dev.trey.tfmgpetro.valve.ControlValveBlock || b instanceof dev.trey.tfmgpetro.trade.MeterBlock || b instanceof dev.trey.tfmgpetro.valve.ManifoldBlock || b instanceof dev.trey.tfmgpetro.valve.DosingPumpBlock
                || o.hasBlockEntity() && BlockEntityBehaviour.get(level, q, FluidTransportBehaviour.TYPE) != null;
    }

    /** With goggles on: a big pipe that ends open says so. It has no block entity the goggles of Create could ask. */
    static void tellOpenEnd() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.player.tickCount % 10 != 0 || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)) return;
        BlockState s = mc.level.getBlockState(hit.getBlockPos());
        var held = mc.player.getMainHandItem(); // while building it would pop up with every piece, so only with a free hand or the wrench
        if (s.getBlock() instanceof BigPipeBlock && (held.isEmpty() || held.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem) && com.simibubi.create.content.equipment.goggles.GogglesItem.isWearingGoggles(mc.player) && BigPipeBlock.end(mc.level, hit.getBlockPos(), s) != null)
            mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.pipe.open_end").withStyle(net.minecraft.ChatFormatting.GOLD), false);
    }

    /** Where nobody can say what is next to it, on something that moves for example, the block still knows the most of it. */
    private static int guess(BlockState s) {
        int all = 0;
        boolean line = straight(s) != null;
        String n = s.getValue(BigPipeBlock.NODE).getSerializedName();
        if (line) for (Direction d : Direction.values()) if (arm(s, d) && (n.equals("true") || n.equals(d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? "high" : "low"))) all |= FLANGE << 3 * d.ordinal();
        return all;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        if (s == null || !(s.getBlock() instanceof BigPipeBlock)) return super.getQuads(s, side, rand, data, type);
        Integer known = data.get(ENDS);
        int ends = known == null ? guess(s) : known;
        Direction.Axis line = straight(s);
        boolean low = false, high = false, paint = s.getValue(BigPipeBlock.PAINT), glass = s.getValue(BigPipeBlock.GLASS);
        for (Direction d : Direction.values()) if ((ends >> 3 * d.ordinal() & 7) == REDUCER) { if (d.getAxisDirection() == Direction.AxisDirection.POSITIVE) high = true; else low = true; }
        boolean cut = line != null && (low || high);
        if (ends == 0) return super.getQuads(s, side, rand, data, type);
        List<BakedQuad> all = new ArrayList<>(cut ? List.of() : super.getQuads(s, side, rand, data, type));
        String of = s.is(Units.PIPE.get()) ? "water_main/" : "steel_main/";
        if (cut) {
            String n = line.getName() + (low && high ? "_both" : low ? "_low" : "_high");
            if (glass) put(all, s, of + "window_" + n, side, rand, type);
            else if (paint) put(all, s, "main_paint/body_" + n, side, rand, type);
            else for (int i = 0; i < 2; i++) put(all, s, of + "body_" + n + "_" + i, side, rand, type);
        }
        for (Direction d : Direction.values()) {
            int e = ends >> 3 * d.ordinal() & 7;
            if (e != NOTHING) put(all, s, of + (e == REDUCER && paint && !glass ? "painted_" : "") + NAMES[e] + d.getName(), side, rand, glass ? type == null || type == RenderType.cutout() ? null : NEVER : type);
        }
        return all;
    }

    /** A window is drawn in another layer than metal, and its flanges with it. */
    private static final RenderType NEVER = RenderType.lines();
    private void put(List<BakedQuad> all, BlockState state, String part, @Nullable Direction side, RandomSource rand, @Nullable RenderType type) {
        BakedModel m = models.get(PARTS.get(part));
        if (m != null && (type == null || m.getRenderTypes(state, rand, ModelData.EMPTY).contains(type))) all.addAll(m.getQuads(null, side, rand, ModelData.EMPTY, type));
    }
}
