package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.visual.DynamicVisual;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual;
import dev.engine_room.flywheel.lib.visual.SimpleDynamicVisual;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.List;
import java.util.function.Consumer;

/**
 * Moving parts of machines. Flywheel (inside Create) keeps their shapes on the graphics card and only gets told where they are, like Create's own
 * machines. Where Flywheel does not run (shader packs, Ponder) the renderer draws them the ordinary way.
 * A machine says in one place, {@link Machine#place}, where its parts are; both ways ask that.
 */
final class Moving {
    /** What a machine hands its parts to: which one, its colour (0xFFFFFF for none) and where. Parts that are not named are not there. */
    interface Out { void put(int part, int color, PoseStack pose); }

    interface Machine<T extends BlockEntity> {
        void place(T at, float partial, PoseStack pose, Out out);
        int light(T at);
        /** Nothing on it moves, so what was worked out last still holds until {@link #version} is another. */
        default boolean still(T at) { return false; }
        default int version(T at) { return 0; }
    }

    static PartialModel part(String name) { return PartialModel.of(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "block/" + name)); }

    static <T extends BlockEntity> void register(BlockEntityType<T> type, Machine<T> machine, java.util.function.Function<T, List<PartialModel>> parts, java.util.function.Function<T, List<PartialModel>> far) {
        SimpleBlockEntityVisualizer.builder(type).factory((c, at, partial) -> new Visual<>(c, at, partial, machine, parts.apply(at), far.apply(at))).skipVanillaRender(x -> !(x instanceof dev.trey.tfmgpetro.unit.UnitBlockEntity)).apply();
    }

    /** Without Flywheel the processor moves every corner of every face, so from further off it gets a model without bolts and edges. */
    private static final double CLOSE = 20;

    static <T extends BlockEntity> void draw(T at, float partial, PoseStack pose, MultiBufferSource buffers, Machine<T> machine, List<PartialModel> parts, List<PartialModel> far) {
        Minecraft mc = Minecraft.getInstance();
        List<PartialModel> now = dev.trey.tfmgpetro.ClientConfig.lowDetail() || dev.trey.tfmgpetro.ClientConfig.simplerFrom() > 0 && at.getLevel() == mc.level && at.getBlockPos().getCenter().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > CLOSE * CLOSE ? far : parts;
        int light = machine.light(at);
        var to = buffers.getBuffer(RenderType.cutout());
        var renderer = mc.getBlockRenderer().getModelRenderer();
        machine.place(at, partial, pose, (i, color, p) -> renderer.renderModel(p.last(), to, null, now.get(i).get(), (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F,
                light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout()));
    }

    private static final class Visual<T extends BlockEntity> extends AbstractBlockEntityVisual<T> implements SimpleDynamicVisual {
        private final Machine<T> machine;
        private final TransformedInstance[] parts;
        private final boolean[] there;
        /** Parts are made when they are first shown and given back when they go: a machine has places for many more than it ever shows, and hidden ones cost as much as seen ones. */
        private final List<PartialModel> near, far;
        private List<PartialModel> models;
        private int light;

        Visual(VisualizationContext c, T at, float partial, Machine<T> machine, List<PartialModel> models, List<PartialModel> far) {
            super(c, at, partial);
            this.machine = machine;
            parts = new TransformedInstance[models.size()];
            there = new boolean[parts.length];
            near = models;
            this.far = far;
            this.models = simple() ? far : near;
            light = machine.light(at);
            place(partial);
            updateLight(partial);
        }

        /** Far enough away that nobody can make out a bolt, or the player wants none. */
        private boolean simple() {
            if (dev.trey.tfmgpetro.ClientConfig.lowDetail()) return true;
            int from = dev.trey.tfmgpetro.ClientConfig.simplerFrom();
            if (from == 0 || near == far) return false;
            var at = dev.trey.tfmgpetro.arm.Ports.where(level, pos); // on a ship it is somewhere else
            if (at == null) at = pos.getCenter();
            if (models == far) from -= 4; // not to and fro at the border
            return at.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > (double) from * from;
        }

        private void place(float partial) {
            PoseStack pose = new PoseStack();
            pose.translate(visualPos.getX(), visualPos.getY(), visualPos.getZ());
            java.util.Arrays.fill(there, false);
            machine.place(blockEntity, partial, pose, (i, color, p) -> {
                if (parts[i] == null) { parts[i] = instancerProvider().instancer(InstanceTypes.TRANSFORMED, Models.partial(models.get(i))).createInstance(); parts[i].light(light); }
                parts[i].setTransform(p).colorRgb(color);
                parts[i].setChanged();
                there[i] = true;
            });
            for (int i = 0; i < parts.length; i++) if (!there[i] && parts[i] != null) {
                parts[i].delete();
                parts[i] = null;
            }
        }

        private long lit;
        private boolean rests;
        private int version;

        @Override
        public void beginFrame(DynamicVisual.Context c) {
            if (doDistanceLimitThisFrame(c)) return;
            int v = machine.version(blockEntity);
            boolean still = machine.still(blockEntity);
            if (!still || !rests || v != version) place(c.partialTick());
            rests = still;
            version = v;
            // The light is taken from above the machine, which may be another chunk section than the one we are told about.
            long now = level.getGameTime() / 20;
            if (now != lit) {
                lit = now;
                List<PartialModel> want = simple() ? far : near;
                if (want != models) {
                    models = want;
                    for (int i = 0; i < parts.length; i++) if (parts[i] != null) { parts[i].delete(); parts[i] = null; }
                    place(c.partialTick());
                }
                updateLight(c.partialTick());
            }
        }

        @Override
        public void updateLight(float partial) {
            int l = light = machine.light(blockEntity);
            for (TransformedInstance p : parts) if (p != null) {
                p.light(l);
                p.setChanged();
            }
        }

        @Override protected void _delete() { for (TransformedInstance p : parts) if (p != null) p.delete(); }
        @Override public void collectCrumblingInstances(Consumer<Instance> out) { for (TransformedInstance p : parts) if (p != null) out.accept(p); }
    }

    private Moving() {}
}
