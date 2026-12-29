package dev.trey.tfmgpetro;

import dev.trey.tfmgpetro.PetroContent.FluidDef;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static dev.trey.tfmgpetro.TfmgPetro.MODID;

/** Registers every fluid (type, source, flowing, block, bucket) and item listed in the generated {@link PetroContent}. */
public final class PetroRegistry {
    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.FLUID_TYPES, MODID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, MODID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);
    public static final DeferredRegister<com.mojang.serialization.MapCodec<? extends net.neoforged.neoforge.common.conditions.ICondition>> CONDITIONS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, MODID);

    /** One registered fluid and all of its parts. */
    public static final class PetroFluid {
        public final FluidDef def;
        public DeferredHolder<FluidType, FluidType> type;
        public DeferredHolder<Fluid, BaseFlowingFluid.Source> source;
        public DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing;
        public DeferredBlock<LiquidBlock> block; // null for gases
        public DeferredItem<BucketItem> bucket;

        PetroFluid(FluidDef def) { this.def = def; }
    }

    public static final Map<String, PetroFluid> FLUID_MAP = new LinkedHashMap<>();
    public static final List<DeferredItem<Item>> PLAIN_ITEMS = new ArrayList<>();

    static {
        CONDITIONS.register("naphtha_shortcut_enabled", () -> NaphthaShortcutCondition.CODEC);
        CONDITIONS.register("splitters_required", () -> SplittersRequiredCondition.CODEC);
        CONDITIONS.register("fires_on", () -> dev.trey.tfmgpetro.fire.FiresOnCondition.CODEC);
        for (FluidDef def : PetroContent.FLUIDS) FLUID_MAP.put(def.id(), registerFluid(def));
        for (String id : PetroContent.ITEMS) PLAIN_ITEMS.add(ITEMS.registerSimpleItem(id));

        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup." + MODID))
                .icon(() -> FLUID_MAP.get("light_charge_gas").bucket.get().getDefaultInstance())
                .displayItems((params, out) -> {
                    for (PetroFluid f : FLUID_MAP.values()) if (Config.firesOn() || !f.def.id().equals("fire_foam")) out.accept(f.bucket.get());
                    if (Config.firesOn()) for (Item i : dev.trey.tfmgpetro.fire.FireGear.items()) out.accept(i);
                    for (var i : List.of(dev.trey.tfmgpetro.tank.LargeTanks.TANK_ITEM, dev.trey.tfmgpetro.tank.LargeTanks.GAUGE_ITEM,
                            dev.trey.tfmgpetro.tank.LargeTanks.LADDER_ITEM, dev.trey.tfmgpetro.tank.LargeTanks.CATWALK_ITEM,
                            dev.trey.tfmgpetro.flare.Flares.CAP_ITEM, dev.trey.tfmgpetro.flare.Flares.HULL_ITEM, dev.trey.tfmgpetro.flare.Flares.STACK_ITEM, dev.trey.tfmgpetro.flare.Flares.BASE_ITEM,
                            pump("UTILITY"), pump("FEED"), pump("STANDARD"), pump("LARGE"),
                            dev.trey.tfmgpetro.pipeline.Pipelines.PIPE_ITEM, dev.trey.tfmgpetro.pipeline.Pipelines.TERMINAL_ITEM, dev.trey.tfmgpetro.pipeline.Pipelines.TAP_ITEM, dev.trey.tfmgpetro.pipeline.Pipelines.SORTER_ITEM, dev.trey.tfmgpetro.pipeline.Pipelines.TRESTLE_ITEM, dev.trey.tfmgpetro.pipeline.Pipelines.BRIDGE_ITEM, dev.trey.tfmgpetro.valve.Valves.VALVE_ITEM, dev.trey.tfmgpetro.valve.Valves.MANIFOLD_ITEM)) out.accept(i.get());
                    for (Item i : dev.trey.tfmgpetro.motor.Motors.items()) out.accept(i);
                    for (Item i : dev.trey.tfmgpetro.plant.Instruments.items()) out.accept(i);
                    for (Item i : dev.trey.tfmgpetro.dcs.Dcs.items()) out.accept(i);
                    for (Item i : dev.trey.tfmgpetro.power.Power.items()) out.accept(i);
                    for (Item i : dev.trey.tfmgpetro.duct.Ducts.items()) out.accept(i);
                    for (Item i : dev.trey.tfmgpetro.well.Wells.items()) out.accept(i);
                    for (Item i : dev.trey.tfmgpetro.unit.Units.items()) out.accept(i);
                    out.accept(dev.trey.tfmgpetro.trade.Trade.METER_ITEM.get());
                    out.accept(dev.trey.tfmgpetro.valve.Valves.CREATIVE_PUMP_ITEM.get());
                    for (Item i : dev.trey.tfmgpetro.site.Site.items()) out.accept(i);
                    for (DeferredItem<Item> i : PLAIN_ITEMS) out.accept(i.get());
                })
                .build());
    }

    private static DeferredItem<dev.trey.tfmgpetro.pump.BigPumpItem> pump(String kind) { return dev.trey.tfmgpetro.pump.BigPumps.of(dev.trey.tfmgpetro.pump.PumpKind.valueOf(kind)).item(); }

    private static PetroFluid registerFluid(FluidDef def) {
        PetroFluid f = new PetroFluid(def);
        String id = def.id();

        FluidType.Properties tp = FluidType.Properties.create()
                .descriptionId("fluid_type." + MODID + "." + id)
                .temperature(def.temperature())
                .canSwim(!def.gas())
                .canDrown(!def.gas())
                .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY);
        if (def.gas()) {
            // density <= 0 makes FluidType#isLighterThanAir() true, which is how TFMG treats its own gases.
            tp.density(-100).viscosity(200);
        } else {
            tp.density(def.density()).viscosity(def.viscosity());
        }
        f.type = FLUID_TYPES.register(id, () -> new FluidType(tp));

        Supplier<BaseFlowingFluid.Properties> props = new Supplier<>() {
            BaseFlowingFluid.Properties cached;
            @Override public BaseFlowingFluid.Properties get() {
                if (cached == null) {
                    cached = new BaseFlowingFluid.Properties(f.type, f.source, f.flowing).bucket(f.bucket);
                    if (f.block != null) cached.block(f.block);
                }
                return cached;
            }
        };
        f.source = FLUIDS.register(id, () -> new BaseFlowingFluid.Source(props.get()));
        f.flowing = FLUIDS.register("flowing_" + id, () -> new BaseFlowingFluid.Flowing(props.get()));

        if (!def.gas()) {
            f.block = BLOCKS.register(id, () -> new LiquidBlock(f.source.get(),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).noLootTable()));
        }
        Item.Properties bp = new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1);
        f.bucket = def.gas()
                ? ITEMS.register(id + "_bucket", () -> new GasBucketItem(f.source.get(), bp))
                : ITEMS.register(id + "_bucket", () -> new BucketItem(f.source.get(), bp));
        return f;
    }

    public static void register(IEventBus modBus) {
        FLUID_TYPES.register(modBus);
        FLUIDS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        TABS.register(modBus);
        CONDITIONS.register(modBus);
    }

    /** NeoForge only auto-wraps items whose class is exactly BucketItem, so gas canisters need their own fluid capability. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        for (PetroFluid f : FLUID_MAP.values()) {
            if (f.def.gas()) {
                event.registerItem(Capabilities.FluidHandler.ITEM, (stack, ctx) -> new FluidBucketWrapper(stack), f.bucket.get());
            }
        }
    }

    public static ItemStack bucketOf(String id) {
        return FLUID_MAP.get(id).bucket.get().getDefaultInstance();
    }

    private PetroRegistry() {}
}
