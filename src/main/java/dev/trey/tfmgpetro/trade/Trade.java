package dev.trey.tfmgpetro.trade;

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
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration of what makes money: the metering valve. */
public final class Trade {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<MeterBlock> METER = PetroRegistry.BLOCKS.registerBlock("metering_valve", MeterBlock::new, safe());
    public static final DeferredItem<BlockItem> METER_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(METER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MeterBlockEntity>> METER_ENTITY = ENTITIES.register("metering_valve", () -> BlockEntityType.Builder.of(MeterBlockEntity::new, METER.get()).build(null));

    /** There is money inside, so no creeper opens it. */
    private static BlockBehaviour.Properties safe() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 1200).sound(SoundType.NETHERITE_BLOCK).noOcclusion(); }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> TradePanel.register(e.registrar("2").optional()));
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, METER_ENTITY.get(), MeterBlockEntity::pipes);
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, METER_ENTITY.get(), (m, side) -> m.hatch());
        });
    }

    public static void init() {}

    private Trade() {}
}
