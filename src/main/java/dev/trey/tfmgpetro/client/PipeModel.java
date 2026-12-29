package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.pipeline.PipelineBlock;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Straight pipes with a bolted joint and, once dyed, a coloured band every fourth block. Which one gets what follows from where it lies, so no block has to remember it. */
final class PipeModel extends BakedModelWrapper<BakedModel> {
    /** Bits: 1 flange at the low end, 2 at the high end, 4 band, 8 and 16 the open face of a flange at an end; then the axis. */
    private static final ModelProperty<Integer> LOOK = new ModelProperty<>();
    private static final int LOW = 1, HIGH = 2, BAND = 4, OPEN_LOW = 8, OPEN_HIGH = 16;
    private static final ModelResourceLocation[][] PARTS = new ModelResourceLocation[3][5];

    static {
        for (Direction.Axis a : Direction.Axis.values()) for (int i = 0; i < 5; i++)
            PARTS[a.ordinal()][i] = BigPumpRenderer.model("pipeline_" + new String[]{"flange_low_", "flange_high_", "band_", "mouth_low_", "mouth_high_"}[i] + a.getName());
    }

    private final Map<ModelResourceLocation, BakedModel> models;

    private PipeModel(BakedModel original, Map<ModelResourceLocation, BakedModel> models) {
        super(original);
        this.models = models;
    }

    static void register(ModelEvent.RegisterAdditional event) { for (var a : PARTS) for (var m : a) event.register(m); }

    static void wrap(ModelEvent.ModifyBakingResult event) {
        Map<BakedModel, BakedModel> done = new IdentityHashMap<>();
        for (BlockState s : dev.trey.tfmgpetro.pipeline.Pipelines.PIPE.get().getStateDefinition().getPossibleStates())
            event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(s), (id, m) -> m instanceof PipeModel ? m : done.computeIfAbsent(m, x -> new PipeModel(x, event.getModels())));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState s, ModelData data) {
        ModelData d = super.getModelData(level, pos, s, data);
        Direction.Axis a = PipelineBlock.straight(s);
        if (a == null || s.getValue(PipelineBlock.WINDOW)) return d;
        int at = Math.floorMod(along(pos, a), 8), look = at == 7 ? LOW : at == 6 ? HIGH : 0; // supports stand at 0 and 4
        // An end that is still open gets one too, or one looks at the bare edge of the pipe.
        if (level.getBlockState(pos.relative(a, -1)).isAir()) look |= LOW | OPEN_LOW;
        if (level.getBlockState(pos.relative(a, 1)).isAir()) look |= HIGH | OPEN_HIGH;
        if (s.getValue(Dyeable.COLOR) != 0 && band(level, pos, s, a)) look |= BAND;
        return d.derive().with(LOOK, look | a.ordinal() << 5).build();
    }

    /** Goes up by one from pipe to pipe, whichever way the line runs. */
    private static int along(BlockPos p, Direction.Axis a) { return a == Direction.Axis.Y ? p.getY() : p.getX() + p.getZ(); }

    /** Every fourth pipe; in a piece too short for that the first one, so that its colour always shows. */
    private static boolean band(BlockAndTintGetter level, BlockPos pos, BlockState s, Direction.Axis a) {
        int ahead = Math.floorMod(1 - along(pos, a), 4);
        if (ahead == 0) return true;
        if (reaches(level, pos, s, a, ahead) || reaches(level, pos, s, a, ahead - 4)) return false;
        return !same(level.getBlockState(pos.relative(a, -1)), s, a);
    }

    private static boolean reaches(BlockAndTintGetter level, BlockPos pos, BlockState s, Direction.Axis a, int by) {
        for (int i = 1; i <= Math.abs(by); i++) if (!same(level.getBlockState(pos.relative(a, by < 0 ? -i : i)), s, a)) return false;
        return true;
    }

    private static boolean same(BlockState o, BlockState s, Direction.Axis a) {
        return o.getBlock() instanceof PipelineBlock && o.getValue(Dyeable.COLOR).equals(s.getValue(Dyeable.COLOR)) && PipelineBlock.straight(o) == a;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
        List<BakedQuad> own = super.getQuads(s, side, rand, data, type);
        Integer look = data.get(LOOK);
        if (side != null || look == null) return own;
        List<BakedQuad> all = new ArrayList<>(own);
        for (int i = 0; i < 5; i++) if ((look & 1 << i) != 0) {
            BakedModel m = models.get(PARTS[look >> 5][i]);
            if (m != null) all.addAll(m.getQuads(null, null, rand, ModelData.EMPTY, type));
        }
        return all;
    }
}
