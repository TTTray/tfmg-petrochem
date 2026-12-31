package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.flare.FlareStackBlock;
import dev.trey.tfmgpetro.flare.Flares;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** A slim flare piece or cap with a short neck to each pipe that comes in, and none where there is no pipe. Looked up when the chunk is drawn, so old flares have it too. */
final class FlareStubModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> SIDES = new ModelProperty<>();
    private final BakedModel[] stubs;

    private FlareStubModel(BakedModel piece, BakedModel[] stubs) {
        super(piece);
        this.stubs = stubs;
    }

    private static ModelResourceLocation stub(Direction d) { return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "block/flare_stub_" + d.getName())); }

    static void register(ModelEvent.RegisterAdditional event) { for (Direction d : Direction.Plane.HORIZONTAL) event.register(stub(d)); }

    static void wrap(ModelEvent.ModifyBakingResult event) {
        BakedModel[] stubs = new BakedModel[4];
        for (Direction d : Direction.Plane.HORIZONTAL) stubs[d.get2DDataValue()] = event.getModels().get(stub(d));
        for (var block : List.of(Flares.STACK.get(), Flares.CAP.get()))
            for (BlockState s : block.getStateDefinition().getPossibleStates())
                if (!s.toString().contains("wide=true")) event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(s), (id, m) -> new FlareStubModel(m, stubs));
    }

    @Override public ModelData getModelData(BlockAndTintGetter level, BlockPos p, BlockState s, ModelData data) {
        return originalModel.getModelData(level, p, s, data).derive().with(SIDES, FlareStackBlock.pipeSides(level, p)).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource random, ModelData data, @Nullable net.minecraft.client.renderer.RenderType type) {
        List<BakedQuad> all = originalModel.getQuads(s, side, random, data, type);
        Integer sides = data.get(SIDES);
        if (sides == null || sides == 0 || side != null) return all;
        List<BakedQuad> both = new ArrayList<>(all);
        for (int i = 0; i < 4; i++) if ((sides >> i & 1) != 0 && stubs[i] != null) both.addAll(stubs[i].getQuads(s, null, random, ModelData.EMPTY, type));
        return both;
    }
}
