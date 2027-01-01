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
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered e) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (e.isUseItem() && mc.level != null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                    && mc.level.getBlockState(h.getBlockPos()).getBlock().builtInRegistryHolder().key().location().getNamespace().equals(TfmgPetro.MODID)) mc.hitResult = dev.trey.tfmgpetro.Hands.reach(h);
        });
        // The same config screens Create uses.
        net.createmod.catnip.config.ui.BaseConfigScreen.setDefaultActionFor(TfmgPetro.MODID, s -> s.withSpecs(dev.trey.tfmgpetro.ClientConfig.SPEC, dev.trey.tfmgpetro.Config.SPEC, null)
                .withButtonLabels("My graphics", "Machines and recipes", null));
        net.neoforged.fml.ModList.get().getModContainerById(TfmgPetro.MODID).orElseThrow().registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                (mod, parent) -> new net.createmod.catnip.config.ui.BaseConfigScreen(parent, TfmgPetro.MODID));
        event.enqueueWork(() -> {
            Moving.register(dev.trey.tfmgpetro.arm.Arms.ENTITY.get(), ArmRenderer.IT, at -> ArmRenderer.PARTS, at -> ArmRenderer.FAR);
            Moving.register(dev.trey.tfmgpetro.unit.Units.ENTITY.get(), UnitRenderer.IT, u -> UnitRenderer.PARTS.get(u.kind), u -> UnitRenderer.FAR.get(u.kind));
            dev.trey.tfmgpetro.unit.Units.puff = UnitRenderer::puff;
            Moving.register(BigPumps.CORE_ENTITY.get(), BigPumpRenderer.IT, at -> BigPumpRenderer.PARTS.get(at.kind), at -> BigPumpRenderer.FAR.get(at.kind));
        });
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
        dev.trey.tfmgpetro.well.ScannerItem.show = ScannerScreen::show;
        dev.trey.tfmgpetro.motor.MotorPanel.show = MotorScreen::show;
        dev.trey.tfmgpetro.trade.TradePanel.show = TradeScreen::show;
        dev.trey.tfmgpetro.plant.ValuePanel.show = ValueScreen::show;
        dev.trey.tfmgpetro.valve.ManifoldPanel.show = ManifoldScreen::show;
        dev.trey.tfmgpetro.dcs.DcsNet.show = v -> { if (v.what() == dev.trey.tfmgpetro.dcs.DcsNet.LINK) LinkScreen.show(v); else DcsScreen.show(v); };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(FlareRenderer::render);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(UnitFlames::render);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> { FlareRenderer.tickSounds(); StringPreview.tick(); });
        LeakRenderer.register();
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
        // Flywheel loads the models of parts that are known by now.
        var known = List.of(ArmRenderer.PARTS, BigPumpRenderer.PARTS, UnitRenderer.PARTS);
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) VoxelFire::load);
    }

    /** /petro smoke 0..5: only this player's screen, so the server need not know. */
    @SubscribeEvent
    static void commands(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("petro").then(net.minecraft.commands.Commands.literal("smoke")
                .then(net.minecraft.commands.Commands.argument("amount", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 5)).executes(c -> {
                    int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "amount");
                    dev.trey.tfmgpetro.ClientConfig.setSmoke(n);
                    c.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.translatable("tfmgpetro.smoke.set", n), false);
                    return 1;
                }))));
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(LargeTanks.BLOCK_ENTITY.get(), c -> new LargeTankRenderer());
        event.registerBlockEntityRenderer(Flares.CAP_ENTITY.get(), c -> new FlareCapRenderer());
        event.registerBlockEntityRenderer(BigPumps.CORE_ENTITY.get(), c -> BigPumpRenderer.IT);
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.motor.Motors.ENTITY.get(), c -> new MotorRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.plant.Instruments.ENTITY.get(), c -> new InstrumentRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.dcs.Dcs.SCREEN.get(), c -> new WallRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.arm.Arms.ENTITY.get(), c -> ArmRenderer.IT);
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.unit.Units.ENTITY.get(), c -> UnitRenderer.IT);
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.trade.Trade.METER_ENTITY.get(), c -> new MeterRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.power.Power.PYLON_ENTITY.get(), c -> new PylonRenderer());
        if (dev.trey.tfmgpetro.power.Wires.ON) WireClient.renderers(event);
        if (dev.trey.tfmgpetro.power.Wires.ON) net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> WireClient.hints());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.well.Wells.RIG_ENTITY.get(), c -> new RigRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.well.Wells.INTERFACE_ENTITY.get(), c -> new InterfaceRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.well.Wells.FRAC_ENTITY.get(), c -> new FracRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.duct.Ducts.POLE_ENTITY.get(), c -> new PoleRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.duct.Ducts.CABINET_ENTITY.get(), c -> new CabinetRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.unit.Units.SHAFT_ENTITY.get(), c -> (b, partial, pose, buffers, light, overlay) -> RigRenderer.shaft(b, b.getBlockState().getValue(dev.trey.tfmgpetro.unit.ShaftBlock.FACING), pose, buffers, net.minecraft.client.renderer.LevelRenderer.getLightColor(b.getLevel(), b.getBlockPos().relative(b.getBlockState().getValue(dev.trey.tfmgpetro.unit.ShaftBlock.FACING)))));
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.well.Wells.TABLE_ENTITY.get(), c -> new DrillStringRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.valve.Valves.DOSER_ENTITY.get(), c -> new DosingPumpRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.well.Wells.HEAD_ENTITY.get(), c -> (w, partial, pose, buffers, light, overlay) -> { if (w.getSpeed() != 0) RigRenderer.shaft(w, net.minecraft.core.Direction.UP, pose, buffers, light); });
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.fire.FireGear.MONITOR_ENTITY.get(), c -> new FireMonitorRenderer());
        event.registerBlockEntityRenderer(Pipelines.SORTER_ENTITY.get(), c -> new SorterRenderer());
        event.registerBlockEntityRenderer(dev.trey.tfmgpetro.valve.Valves.MANIFOLD_ENTITY.get(), c -> new ManifoldRenderer());
        event.registerBlockEntityRenderer(Pipelines.TAP_ENTITY.get(), c -> new TapRenderer());
        event.registerBlockEntityRenderer(Pipelines.WINDOW_ENTITY.get(), c -> new PipelineWindowRenderer());
        event.registerBlockEntityRenderer(LargeTanks.GAUGE_ENTITY.get(), c -> new TankGaugeRenderer());
    }

    /** Walls are built into the chunks, so those are made anew when somebody changes how much of them to draw. */
    @SubscribeEvent
    static void detail(net.neoforged.fml.event.config.ModConfigEvent.Reloading event) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (event.getConfig().getSpec() == dev.trey.tfmgpetro.ClientConfig.SPEC && mc.level != null) mc.execute(() -> mc.levelRenderer.allChanged());
    }

    @SubscribeEvent
    static void loaders(ModelEvent.RegisterGeometryLoaders event) { event.register(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(dev.trey.tfmgpetro.TfmgPetro.MODID, "parts"), TowerModel.LOADER); }

    @SubscribeEvent
    static void extraModels(ModelEvent.RegisterAdditional event) {
        MotorRenderer.SHAFTS.values().forEach(event::register);
        event.register(MotorRenderer.KIT);
        PipeModel.register(event);
        BigPipeModel.register(event);
        FlareStubModel.register(event);
        if (dev.trey.tfmgpetro.power.Wires.ON) StudModel.register(event);
        event.register(UnitRenderer.BEARING);
        event.register(UnitRenderer.DRIVE);
        for (ModelResourceLocation m : List.of(PylonRenderer.STUB, PylonRenderer.STUB_LONG, PoleRenderer.HIGH, PoleRenderer.LOW)) event.register(m);
        event.register(InstrumentRenderer.NEEDLE);
        event.register(TapRenderer.WHEEL);
        event.register(FireMonitorRenderer.GUN);
        for (ModelResourceLocation m : List.of(DrillStringRenderer.COLLAR, DrillStringRenderer.RING, DrillStringRenderer.STEM, RigRenderer.TABLE, RigRenderer.STRING, RigRenderer.TIP, FracRenderer.PLUNGER, InterfaceRenderer.PIPE)) event.register(m);
    }

    @SubscribeEvent
    static void wrapTankModel(ModelEvent.ModifyBakingResult event) {
        PipeModel.wrap(event);
        BigPipeModel.wrap(event);
        FlareStubModel.wrap(event);
        if (dev.trey.tfmgpetro.power.Wires.ON) StudModel.wrap(event);
        for (var block : List.of(LargeTanks.TANK, LargeTanks.CONTROLLER)) {
            event.getModels().computeIfPresent(new ModelResourceLocation(block.getId(), ""),
                    (id, model) -> new LargeTankModel(model, event.getTextureGetter()));
        }
    }

    @SubscribeEvent
    static void blockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> state.getValue(dev.trey.tfmgpetro.pipeline.BuriedPipeBlock.COVER) != dev.trey.tfmgpetro.pipeline.BuriedPipeBlock.Cover.GRASS_BLOCK ? -1
                : level == null || pos == null ? net.minecraft.world.level.GrassColor.getDefaultColor() : net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos), Pipelines.BURIED.get());
        event.register((state, level, pos, tint) -> {
            if (tint < 0 || tint > 1) return -1;
            LargeTankBlockEntity tank = LargeTankModel.tankAt(pos);
            if (level instanceof net.minecraft.world.level.Level other && other != Minecraft.getInstance().level && pos != null
                    && other.getBlockEntity(LargeTankModel.scan(other, pos).corner()) instanceof LargeTankBlockEntity shown) tank = shown; // ponder
            int dye = tank == null ? -1 : tint == 0 ? tank.bodyColor() : tank.accentColor();
            return dye < 0 ? -1 : DyeColor.byId(dye).getTextureDiffuseColor() | 0xFF000000;
        }, LargeTanks.TANK.get(), LargeTanks.CONTROLLER.get());
        // The ladder keeps TFMG's own texture while undyed; the catwalk is drawn in grey and always tinted.
        event.register((state, level, pos, tint) -> level != null && pos != null && level.getBlockEntity(pos) instanceof dev.trey.tfmgpetro.unit.BigPipeBlockEntity m ? dyed(m.color(), -1) : -1, dev.trey.tfmgpetro.unit.Units.PIPE.get(), dev.trey.tfmgpetro.unit.Units.STEEL_PIPE.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), -1), LargeTanks.LADDER.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), STEEL), LargeTanks.CATWALK.get(), dev.trey.tfmgpetro.site.Site.STAIRS.get(), dev.trey.tfmgpetro.site.Site.RACK.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), tint == 0 ? -1 : STEEL), dev.trey.tfmgpetro.site.Site.CAGED_LADDER.get());
        event.register((state, level, pos, tint) -> tint == 0 ? dyed(state.getValue(Dyeable.COLOR), STEEL) : TRIM, Flares.STACK.get(), Flares.HULL.get(), Flares.BASE.get());
        event.register((state, level, pos, tint) -> TRIM, Flares.CAP.get());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), PLANT), BigPumps.cores());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), PLANT), dev.trey.tfmgpetro.motor.Motors.cores());
        event.register((state, level, pos, tint) -> dyed(state.getValue(Dyeable.COLOR), PLANT), dev.trey.tfmgpetro.dcs.Dcs.COMPUTER.get(), dev.trey.tfmgpetro.dcs.Dcs.DESK.get(), dev.trey.tfmgpetro.power.Power.LIGHT_POST.get(), dev.trey.tfmgpetro.power.Power.SOLAR_POST.get(), dev.trey.tfmgpetro.power.Power.BATTERY.get(), dev.trey.tfmgpetro.power.Power.BREAKER.get(), dev.trey.tfmgpetro.power.Power.PYLON.get(), Pipelines.PIPE.get(), Pipelines.TERMINAL.get(), Pipelines.TAP.get(), Pipelines.SORTER.get(), dev.trey.tfmgpetro.valve.Valves.VALVE.get(), dev.trey.tfmgpetro.valve.Valves.MANIFOLD.get(), Pipelines.BRIDGE.get(), dev.trey.tfmgpetro.arm.Arms.ARM.get());
    }

    @SubscribeEvent
    static void spriteSources(net.neoforged.neoforge.client.event.RegisterSpriteSourceTypesEvent event) {
        DyeableTankSprites.type = event.register(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "dyeable_tank"), DyeableTankSprites.CODEC);
    }

    private static final int STEEL = 0xFF8A9093, TRIM = 0xFF5F676C, PLANT = 0xFF70777C;

    private static int dyed(int color, int plain) {
        return color == 0 ? plain : DyeColor.byId(color - 1).getTextureDiffuseColor() | 0xFF000000;
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> STEEL, LargeTanks.CATWALK_ITEM.get(), dev.trey.tfmgpetro.site.Site.STAIRS.get(), dev.trey.tfmgpetro.site.Site.RACK.get());
        event.register((stack, tint) -> tint == 0 ? -1 : STEEL, dev.trey.tfmgpetro.site.Site.CAGED_LADDER.get());
        event.register((stack, tint) -> tint == 0 ? STEEL : TRIM, Flares.STACK_ITEM.get(), Flares.HULL_ITEM.get(), Flares.BASE_ITEM.get());
        event.register((stack, tint) -> TRIM, Flares.CAP_ITEM.get());
        event.register((stack, tint) -> tint == 0 ? PLANT : -1, java.util.Arrays.stream(dev.trey.tfmgpetro.pump.PumpKind.values()).map(k -> BigPumps.of(k).item().get()).toArray(net.minecraft.world.item.Item[]::new));
        event.register((stack, tint) -> tint == 0 ? PLANT : -1, dev.trey.tfmgpetro.motor.Motors.items());
        event.register((stack, tint) -> tint == 0 ? PLANT : -1, dev.trey.tfmgpetro.dcs.Dcs.COMPUTER.get(), dev.trey.tfmgpetro.dcs.Dcs.DESK.get(), dev.trey.tfmgpetro.power.Power.LIGHT_POST.get(), dev.trey.tfmgpetro.power.Power.SOLAR_POST.get(), dev.trey.tfmgpetro.power.Power.BATTERY.get(), dev.trey.tfmgpetro.power.Power.BREAKER.get(), dev.trey.tfmgpetro.power.Power.PYLON.get(), Pipelines.PIPE_ITEM.get(), Pipelines.TERMINAL_ITEM.get(), Pipelines.TAP_ITEM.get(), Pipelines.SORTER_ITEM.get(), dev.trey.tfmgpetro.valve.Valves.VALVE_ITEM.get(), dev.trey.tfmgpetro.valve.Valves.MANIFOLD_ITEM.get(), Pipelines.BRIDGE_ITEM.get(), dev.trey.tfmgpetro.arm.Arms.ITEM.get());
    }

    private PetroClient() {}
}
