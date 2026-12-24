package dev.trey.tfmgpetro.plant;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.source.SingleLineDisplaySource;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Registration for what measures and warns. */
public final class Instruments {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    private static final DeferredRegister<DisplaySource> SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, TfmgPetro.MODID);

    public static final DeferredBlock<InstrumentBlock> FLOW = PetroRegistry.BLOCKS.registerBlock("flow_meter", p -> new InstrumentBlock(InstrumentKind.FLOW, p), metal());
    public static final DeferredBlock<InstrumentBlock> PRESSURE = PetroRegistry.BLOCKS.registerBlock("pressure_gauge", p -> new InstrumentBlock(InstrumentKind.PRESSURE, p), metal());
    public static final DeferredBlock<InstrumentBlock> LABEL = PetroRegistry.BLOCKS.registerBlock("pipe_label", p -> new InstrumentBlock(InstrumentKind.LABEL, p), metal());
    public static final DeferredBlock<LampBlock> LAMP = PetroRegistry.BLOCKS.registerBlock("alarm_lamp", LampBlock::new, metal().lightLevel(s -> 9));
    private static final List<DeferredItem<BlockItem>> ITEMS = List.of(item(FLOW), item(PRESSURE), item(LABEL), item(LAMP));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InstrumentBlockEntity>> ENTITY = ENTITIES.register("instrument",
            () -> BlockEntityType.Builder.of(InstrumentBlockEntity::new, FLOW.get(), PRESSURE.get(), LABEL.get()).build(null));

    private static final DeferredHolder<DisplaySource, DisplaySource> READING = SOURCES.register("instrument", () -> new SingleLineDisplaySource() {
        @Override
        protected MutableComponent provideLine(DisplayLinkContext c, DisplayTargetStats stats) { return c.getSourceBlockEntity() instanceof InstrumentBlockEntity i ? i.text() : EMPTY_LINE; }
        @Override protected boolean allowsLabeling(DisplayLinkContext c) { return true; }
        @Override protected String getTranslationKey() { return "instrument"; }
    });

    private static DeferredItem<BlockItem> item(DeferredBlock<? extends Block> b) { return PetroRegistry.ITEMS.registerSimpleBlockItem(b); }
    public static Item[] items() { return ITEMS.stream().map(DeferredItem::get).toArray(Item[]::new); }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 6).sound(SoundType.COPPER).noOcclusion();
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        SOURCES.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent e) -> ValuePanel.register(e.registrar("1").optional()));
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> DisplaySource.BY_BLOCK_ENTITY.add(ENTITY.get(), READING.get())));
    }

    public static void init() {}

    private Instruments() {}
}
