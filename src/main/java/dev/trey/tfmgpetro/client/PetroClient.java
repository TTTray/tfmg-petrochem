package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.flare.Flares;
import dev.trey.tfmgpetro.pipeline.Pipelines;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.steel.Dyeable;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import java.util.List;

@EventBusSubscriber(modid = TfmgPetro.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PetroClient {
    @SubscribeEvent
    static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        for (PetroRegistry.PetroFluid f : PetroRegistry.FLUID_MAP.values()) {
            String id = f.def.id();
            ResourceLocation still = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "fluid/" + id + "_still");
            ResourceLocation flow = ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "fluid/" + id + "_flow");
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return still; }
                @Override public ResourceLocation getFlowingTexture() { return flow; }
            }, f.type.get());
        }
    }

    @SubscribeEvent
    static void clientSetup(FMLClientSetupEvent event) {
        if (ShotTest.ENABLED) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ShotTest::tick);
        if (ShotTest.ENABLED) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ShotTest::frame);
        // The same config screens Create uses.
        net.createmod.catnip.config.ui.BaseConfigScreen.setDefaultActionFor(TfmgPetro.MODID, s -> s.withSpecs(dev.trey.tfmgpetro.ClientConfig.SPEC, dev.trey.tfmgpetro.Config.SPEC, null)
                .withButtonLabels("My graphics", "Machines and recipes", null));
        net.neoforged.fml.ModList.get().getModContainerById(TfmgPetro.MODID).orElseThrow().registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                (mod, parent) -> new net.createmod.catnip.config.ui.BaseConfigScreen(parent, TfmgPetro.MODID));
        event.enqueueWork(() -> net.createmod.ponder.foundation.PonderIndex.addPlugin(new PonderScenes()));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.ItemTooltipEvent e) -> {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem());
            if (id.getNamespace().equals(TfmgPetro.MODID)) for (int i = 1; net.minecraft.client.resources.language.I18n.exists("tooltip.tfmgpetro." + id.getPath() + "." + i); i++)
                e.getToolTip().add(net.minecraft.network.chat.Component.translatable("tooltip.tfmgpetro." + id.getPath() + "." + i).withStyle(net.minecraft.ChatFormatting.GRAY));
            if (!(e.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem bucket)) return;
            int pipes = dev.trey.tfmgpetro.TowerRules.spacing(new net.neoforged.neoforge.fluids.FluidStack(bucket.content, 1));
            if (pipes > 1) e.getToolTip().add(net.minecraft.network.chat.Component.translatable("tfmgpetro.tower.tip", pipes).withStyle(net.minecraft.ChatFormatting.GRAY));
        });
        dev.trey.tfmgpetro.flare.Flares.clientUpdate = FlareRenderer::update;
        dev.trey.tfmgpetro.flare.FlarePanel.show = FlareScreen::show;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FlareRenderer::render);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> FlareRenderer.tickSounds());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide()) FlareRenderer.clear();
        });
        LargeTankBlockEntity.clientRedraw = b -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.levelRenderer != null) mc.execute(() -> mc.levelRenderer.setBlocksDirty(b.x(), b.y(), b.z(), b.maxX(), b.maxY(), b.maxZ()));
        };
    }

    @SubscribeEvent
    static void reload(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) FlameModel::load);
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LargeTanks.BLOCK_ENTITY.get(), c -> new LargeTankRenderer());
        event.registerBlockEntityRenderer(Flares.CAP_ENTITY.get(), c -> new FlareCapRenderer());
        event.registerBlockEntityRenderer(BigPumps.CORE_ENTITY.get(), c -> new BigPumpRenderer());
        event.registerBlockEntityRenderer(LargeTanks.GAUGE_ENTITY.get(), c -> new TankGaugeRenderer());
    }

    @SubscribeEvent
    static void extraModels(ModelEvent.RegisterAdditional event) { event.register(BigPumpRenderer.ROTOR); }

    @SubscribeEvent
    static void wrapTankModel(ModelEvent.ModifyBakingResult event) {
        for (var block : List.of(LargeTanks.TANK, LargeTanks.CONTROLLER)) {
            event.getModels().computeIfPresent(new ModelResourceLocation(block.getId(), ""),
                    (id, model) -> new LargeTankModel(model, event.getTextureGetter()));
        }
    }

    @SubscribeEvent
    static void blockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            if (tint < 0 || tint > 1) return -1;
            LargeTankBlockEntity tank = LargeTankModel.tankAt(pos);
            if (level instanceof net.minecraft.world.level.Level other && other != Minecraft.getInstance().level && pos != null
                    && other.getBlockEntity(LargeTankModel.scan(other, pos).corner()) instanceof LargeTankBlockEntity shown) tank = shown; // ponder
            int dye = tank == null ? -1 : tint == 0 ? tank.bodyColor() : tank.accentColor();
            return dye < 0 ? -1 : DyeColor.byId(dye).getTextureDiffuseColor() | 0xFF000000;
        }, LargeTanks.TANK.get(), LargeTanks.CONTROLLER.get());
        // The ladder keeps TFMG's own texture while undyed; the catwalk is drawn in grey and always tinted.
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), -1), LargeTanks.LADDER.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), STEEL), LargeTanks.CATWALK.get());
        event.register((state, level, pos, tint) -> tint == 0 ? dyed(state.getValue(Dyeable.COLOR), STEEL) : TRIM, Flares.STACK.get(), Flares.HULL.get(), Flares.BASE.get());
        event.register((state, level, pos, tint) -> TRIM, Flares.CAP.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), PUMP_BLUE), BigPumps.CORE.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), PIPELINE), Pipelines.PIPE.get(), Pipelines.TERMINAL.get());
    }

    @SubscribeEvent
    static void spriteSources(net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent event) {
        DyeableTankSprites.type = event.register(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "dyeable_tank"), DyeableTankSprites.CODEC);
    }

    private static final int STEEL = 0xFF8A9093, TRIM = 0xFF5F676C, PUMP_BLUE = 0xFF3F74A6, PIPELINE = 0xFFC4CACC;

    private static int dyed(int color, int plain) {
        return color == 0 ? plain : DyeColor.byId(color - 1).getTextureDiffuseColor() | 0xFF000000;
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> STEEL, LargeTanks.CATWALK_ITEM.get());
        event.register((stack, tint) -> tint == 0 ? STEEL : TRIM, Flares.STACK_ITEM.get(), Flares.HULL_ITEM.get(), Flares.BASE_ITEM.get());
        event.register((stack, tint) -> TRIM, Flares.CAP_ITEM.get());
        event.register((stack, tint) -> tint == 0 ? PUMP_BLUE : -1, BigPumps.ITEM.get());
        event.register((stack, tint) -> tint == 0 ? PIPELINE : -1, Pipelines.PIPE_ITEM.get(), Pipelines.TERMINAL_ITEM.get());
    }

    private PetroClient() {}
}
