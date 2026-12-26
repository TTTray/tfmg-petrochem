package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.power.PostBlock;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The light posts with terminals for wires on their foot, as long as Power Grid is there; the other machines have them anyway. Part of the block, so it costs nothing to draw. */
final class StudModel extends BakedModelWrapper<BakedModel> {
    private final BakedModel studs;

    private StudModel(BakedModel machine, BakedModel studs) {
        super(machine);
        this.studs = studs;
    }

    private static Map<String, Block> machines() {
        Map<String, Block> m = new LinkedHashMap<>();
        m.put("light_post", Power.LIGHT_POST.get());
        m.put("solar_light_post", Power.SOLAR_POST.get());
        return m;
    }

    private static ModelResourceLocation model(String name, int quarter) { return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "block/studs/" + (name.equals("solar_light_post") ? "light_post" : name) + "_" + quarter)); }

    static void register(ModelEvent.RegisterAdditional event) { for (String n : machines().keySet()) for (int q = 0; q < 4; q++) event.register(model(n, q)); }

    static void wrap(ModelEvent.ModifyBakingResult event) {
        machines().forEach((name, block) -> {
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                if (s.getValue(PostBlock.PART) != 0) continue;
                BakedModel studs = event.getModels().get(model(name, s.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue()));
                if (studs != null) event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(s), (id, m) -> new StudModel(m, studs));
            }
        });
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
        List<BakedQuad> mine = type == null || type == RenderType.cutout() ? studs.getQuads(s, side, random, ModelData.EMPTY, type) : List.of(), all = originalModel.getQuads(s, side, random, data, type);
        if (mine.isEmpty()) return all;
        List<BakedQuad> both = new ArrayList<>(all);
        both.addAll(mine);
        return both;
    }

    @Override public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource random, ModelData data) { return ChunkRenderTypeSet.union(originalModel.getRenderTypes(s, random, data), ChunkRenderTypeSet.of(RenderType.cutout())); }
}
