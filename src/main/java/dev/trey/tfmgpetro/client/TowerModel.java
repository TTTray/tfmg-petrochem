package dev.trey.tfmgpetro.client;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IDynamicBakedModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * What a multipart blockstate does, for blocks with thousands of states. The game keeps the whole list of parts once for every state, some four million entries for
 * the walls and doors of a tower; this keeps it once, and looks up the parts of a state when one is drawn for the first time. Written by tools/tower_models.py.
 */
final class TowerModel implements IUnbakedGeometry<TowerModel> {
    private record Rule(Map<String, Set<String>> when, ResourceLocation model, int turn) {
        boolean fits(BlockState s) {
            for (var e : when.entrySet()) {
                Property<?> p = s.getBlock().getStateDefinition().getProperty(e.getKey());
                if (p == null || !e.getValue().contains(name(s, p))) return false;
            }
            return true;
        }
        private static <T extends Comparable<T>> String name(BlockState s, Property<T> p) { return p.getName(s.getValue(p)); }
    }

    static final IGeometryLoader<TowerModel> LOADER = new IGeometryLoader<>() {
        @Override public TowerModel read(JsonObject o, JsonDeserializationContext c) {
            List<Rule> l = new ArrayList<>();
            for (var x : o.getAsJsonArray("parts")) {
                JsonObject q = x.getAsJsonObject();
                Map<String, Set<String>> when = new LinkedHashMap<>();
                for (var e : q.getAsJsonObject("when").entrySet()) when.put(e.getKey(), Set.of(e.getValue().getAsString().split("\\|")));
                l.add(new Rule(when, ResourceLocation.parse(q.get("model").getAsString()), q.has("y") ? q.get("y").getAsInt() : 0));
            }
            return new TowerModel(List.copyOf(l));
        }
    };

    private final List<Rule> rules;
    private TowerModel(List<Rule> rules) { this.rules = rules; }

    @Override public void resolveParents(Function<ResourceLocation, UnbakedModel> get, IGeometryBakingContext c) { for (Rule r : rules) get.apply(r.model).resolveParents(get); }

    @Override
    public BakedModel bake(IGeometryBakingContext c, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        BakedModel[] parts = new BakedModel[rules.size()];
        for (int i = 0; i < parts.length; i++) parts[i] = baker.bake(rules.get(i).model, BlockModelRotation.by(0, rules.get(i).turn), sprites);
        return new Baked(rules, parts, sprites.apply(c.getMaterial("particle")));
    }

    private static final class Baked implements IDynamicBakedModel {
        private final List<Rule> rules;
        private final BakedModel[] parts;
        private final TextureAtlasSprite dust;
        /** Only states somebody has seen. */
        private final Map<BlockState, BakedModel[]> seen = new ConcurrentHashMap<>();

        Baked(List<Rule> rules, BakedModel[] parts, TextureAtlasSprite dust) { this.rules = rules; this.parts = parts; this.dust = dust; }

        private BakedModel[] of(BlockState s) {
            return seen.computeIfAbsent(s, x -> {
                List<BakedModel> l = new ArrayList<>();
                for (int i = 0; i < parts.length; i++) if (parts[i] != null && rules.get(i).fits(x)) l.add(parts[i]);
                return l.toArray(BakedModel[]::new);
            });
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r, ModelData data, @Nullable RenderType type) {
            if (s == null) return List.of();
            List<BakedQuad> l = new ArrayList<>();
            for (BakedModel m : of(s)) if (type == null || m.getRenderTypes(s, r, data).contains(type)) l.addAll(m.getQuads(s, side, r, data, type));
            return l;
        }
        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData data) {
            BakedModel[] m = of(s);
            ChunkRenderTypeSet[] l = new ChunkRenderTypeSet[m.length];
            for (int i = 0; i < l.length; i++) l[i] = m[i].getRenderTypes(s, r, data);
            return l.length == 0 ? ChunkRenderTypeSet.none() : ChunkRenderTypeSet.union(l);
        }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return dust; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
