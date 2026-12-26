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
    /** Set where a block belongs to a tower nobody can look into. */
    private static final net.neoforged.neoforge.client.model.data.ModelProperty<Boolean> CLOSED = new net.neoforged.neoforge.client.model.data.ModelProperty<>(), DISTANT = new net.neoforged.neoforge.client.model.data.ModelProperty<>();
    /** Faces up to this size, in pixels, are bolts and edges. */
    private static final double SMALL = 12;

    private record Rule(Map<String, Set<String>> when, ResourceLocation model, int turn, boolean inside) {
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
                l.add(new Rule(when, ResourceLocation.parse(q.get("model").getAsString()), q.has("y") ? q.get("y").getAsInt() : 0, q.has("inside")));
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
        private final Map<BlockState, BakedModel[]> seen = new ConcurrentHashMap<>(), outside = new ConcurrentHashMap<>();

        Baked(List<Rule> rules, BakedModel[] parts, TextureAtlasSprite dust) { this.rules = rules; this.parts = parts; this.dust = dust; }

        private BakedModel[] of(BlockState s, boolean closed) {
            return (closed ? outside : seen).computeIfAbsent(s, x -> {
                List<BakedModel> l = new ArrayList<>();
                for (int i = 0; i < parts.length; i++) if (parts[i] != null && !(closed && rules.get(i).inside) && rules.get(i).fits(x)) l.add(parts[i]);
                return l.toArray(BakedModel[]::new);
            });
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState s, @Nullable Direction side, RandomSource r, ModelData data, @Nullable RenderType type) {
            if (s == null) return List.of();
            List<BakedQuad> l = new ArrayList<>();
            boolean low = dev.trey.tfmgpetro.ClientConfig.lowDetail() || data.has(DISTANT);
            for (BakedModel m : of(s, data.has(CLOSED))) if (type == null || m.getRenderTypes(s, r, data).contains(type)) {
                List<BakedQuad> q = m.getQuads(s, side, r, data, type);
                if (!low) l.addAll(q); else for (BakedQuad x : q) if (size(x) > SMALL) l.add(x);
            }
            return l;
        }
        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState s, RandomSource r, ModelData data) {
            BakedModel[] m = of(s, false);
            ChunkRenderTypeSet[] l = new ChunkRenderTypeSet[m.length];
            for (int i = 0; i < l.length; i++) l[i] = m[i].getRenderTypes(s, r, data);
            return l.length == 0 ? ChunkRenderTypeSet.none() : ChunkRenderTypeSet.union(l);
        }
        @Override
        public ModelData getModelData(net.minecraft.world.level.BlockAndTintGetter level, net.minecraft.core.BlockPos p, BlockState s, ModelData data) {
            int look = dev.trey.tfmgpetro.unit.TowerBlockEntity.look(net.minecraft.client.Minecraft.getInstance().level, p);
            if (look == 0) return data;
            var b = data.derive();
            if ((look & 1) != 0) b.with(CLOSED, true);
            if ((look & 2) != 0) b.with(DISTANT, true);
            return b.build();
        }
        /** In square pixels of a block. */
        private static double size(BakedQuad q) {
            int[] v = q.getVertices();
            int n = v.length / 4;
            float[][] p = new float[4][3];
            for (int i = 0; i < 4; i++) for (int a = 0; a < 3; a++) p[i][a] = Float.intBitsToFloat(v[i * n + a]) * 16;
            double x = 0, y = 0, z = 0;
            for (int i = 1; i < 3; i++) {
                double ax = p[i][0] - p[0][0], ay = p[i][1] - p[0][1], az = p[i][2] - p[0][2], bx = p[i + 1][0] - p[0][0], by = p[i + 1][1] - p[0][1], bz = p[i + 1][2] - p[0][2];
                x += ay * bz - az * by; y += az * bx - ax * bz; z += ax * by - ay * bx;
            }
            return Math.sqrt(x * x + y * y + z * z) / 2;
        }
        @Override public boolean useAmbientOcclusion() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return dust; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
    }
}
