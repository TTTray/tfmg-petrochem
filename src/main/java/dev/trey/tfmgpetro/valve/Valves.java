package dev.trey.tfmgpetro.valve;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration of the control valve and the manifold. */
public final class Valves {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<ControlValveBlock> VALVE = PetroRegistry.BLOCKS.registerBlock("control_valve", ControlValveBlock::new, steel());
    public static final DeferredItem<BlockItem> VALVE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(VALVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControlValveBlockEntity>> VALVE_ENTITY = ENTITIES.register("control_valve", () -> BlockEntityType.Builder.of(ControlValveBlockEntity::new, VALVE.get()).build(null));
    public static final DeferredBlock<ManifoldBlock> MANIFOLD = PetroRegistry.BLOCKS.registerBlock("manifold", ManifoldBlock::new, steel());
    public static final DeferredItem<BlockItem> MANIFOLD_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(MANIFOLD);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ManifoldBlockEntity>> MANIFOLD_ENTITY = ENTITIES.register("manifold", () -> BlockEntityType.Builder.of(ManifoldBlockEntity::new, MANIFOLD.get()).build(null));
    public static final DeferredBlock<DosingPumpBlock> DOSER = PetroRegistry.BLOCKS.registerBlock("metering_pump", DosingPumpBlock::new, steel());
    public static final DeferredItem<BlockItem> DOSER_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(DOSER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DosingPumpBlockEntity>> DOSER_ENTITY = ENTITIES.register("metering_pump", () -> BlockEntityType.Builder.of(DosingPumpBlockEntity::new, DOSER.get()).build(null));

    public static final DeferredBlock<CreativePump> CREATIVE_PUMP = PetroRegistry.BLOCKS.registerBlock("creative_pump", CreativePump::new, steel());
    public static final DeferredItem<BlockItem> CREATIVE_PUMP_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(CREATIVE_PUMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CreativePump.Entity>> CREATIVE_PUMP_ENTITY = ENTITIES.register("creative_pump", () -> BlockEntityType.Builder.of(CreativePump.Entity::new, CREATIVE_PUMP.get()).build(null));

    private static BlockBehaviour.Properties steel() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion(); }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) -> ManifoldPanel.register(e.registrar("1").optional()));
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, VALVE_ENTITY.get(), ControlValveBlockEntity::pipes);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MANIFOLD_ENTITY.get(), ManifoldBlockEntity::pipes);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, DOSER_ENTITY.get(), DosingPumpBlockEntity::pipes);
        });
        // As much for each RPM as a mechanical pump, for half the flow: exactness costs.
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> com.simibubi.create.api.stress.BlockStressValues.IMPACTS.register(DOSER.get(), () -> 4)));
    }

    public static void init() {}

    private Valves() {}
}
