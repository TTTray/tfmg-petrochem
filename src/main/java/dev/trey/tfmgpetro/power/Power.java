package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Light posts, batteries, breakers, sirens and power lines. */
public final class Power {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<PostBlock> LIGHT_POST = PetroRegistry.BLOCKS.registerBlock("light_post", p -> new PostBlock(false, p), lamp());
    public static final DeferredBlock<PostBlock> SOLAR_POST = PetroRegistry.BLOCKS.registerBlock("solar_light_post", p -> new PostBlock(true, p), lamp());
    public static final DeferredBlock<BatteryBlock> BATTERY = PetroRegistry.BLOCKS.registerBlock("battery_cabinet", BatteryBlock::new, metal());
    public static final DeferredBlock<BreakerBlock> BREAKER = PetroRegistry.BLOCKS.registerBlock("breaker_panel", BreakerBlock::new, metal());
    public static final DeferredBlock<SirenBlock> SIREN = PetroRegistry.BLOCKS.registerBlock("siren", SirenBlock::new, metal().lightLevel(s -> s.getValue(SirenBlock.TONE) > 0 ? 9 : 0));
    public static final DeferredBlock<PylonBlock> PYLON = PetroRegistry.BLOCKS.registerBlock("power_pylon", PylonBlock::new, metal());
    private static final List<DeferredItem<BlockItem>> ITEMS = List.of(item(LIGHT_POST), item(SOLAR_POST), item(BATTERY), item(BREAKER), item(SIREN), item(PYLON));
    public static final DeferredItem<CableItem> CABLE = PetroRegistry.ITEMS.registerItem("power_cable", CableItem::new, new Item.Properties());
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PylonBlockEntity>> PYLON_ENTITY = ENTITIES.register("power_pylon", () -> BlockEntityType.Builder.of(Wires.<BlockEntityType.BlockEntitySupplier<PylonBlockEntity>>or(() -> dev.trey.tfmgpetro.wire.Wiring::pylon, () -> PylonBlockEntity::new), PYLON.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PostBlockEntity>> POST = ENTITIES.register("light_post", () -> BlockEntityType.Builder.of(Wires.<BlockEntityType.BlockEntitySupplier<PostBlockEntity>>or(() -> dev.trey.tfmgpetro.wire.Wiring::post, () -> PostBlockEntity::new), LIGHT_POST.get(), SOLAR_POST.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBlockEntity>> BATTERY_ENTITY = ENTITIES.register("battery_cabinet", () -> BlockEntityType.Builder.of(Wires.<BlockEntityType.BlockEntitySupplier<BatteryBlockEntity>>or(() -> dev.trey.tfmgpetro.wire.Wiring::battery, () -> BatteryBlockEntity::new), BATTERY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BreakerBlockEntity>> BREAKER_ENTITY = ENTITIES.register("breaker_panel", () -> BlockEntityType.Builder.of(BreakerBlockEntity::new, BREAKER.get()).build(null));

    private static DeferredItem<BlockItem> item(DeferredBlock<? extends Block> b) { return PetroRegistry.ITEMS.registerSimpleBlockItem(b); }
    public static Item[] items() { return java.util.stream.Stream.concat(ITEMS.stream().map(DeferredItem::get), Wires.ON ? java.util.stream.Stream.of(CABLE.get(), dev.trey.tfmgpetro.wire.WireContent.FEEDER_ITEM.get(), dev.trey.tfmgpetro.wire.WireContent.HIGH_ITEM.get(), dev.trey.tfmgpetro.wire.WireContent.LOW_ITEM.get()) : java.util.stream.Stream.of(CABLE.get())).toArray(Item[]::new); }
    private static BlockBehaviour.Properties metal() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion(); }
    private static BlockBehaviour.Properties lamp() { return metal().lightLevel(s -> s.getValue(PostBlock.LIT) && s.getValue(PostBlock.PART) == ((PostBlock) s.getBlock()).top() ? 15 : 0); }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((RegisterTicketControllersEvent e) -> { e.register(Posts.TICKETS); e.register(Grid.TICKETS); });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> { if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel l && l.getGameTime() % 20 == 0) Grid.of(l).second(); });
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, POST.get(), (b, side) -> new Fe.Access(b, true, false));
            e.registerBlock(Capabilities.EnergyStorage.BLOCK, (l, p, s, b, side) -> PylonBlock.plug(l, p, s), PYLON.get());
            e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BATTERY_ENTITY.get(), (b, side) -> new Fe.Access(b, true, true));
            e.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BREAKER_ENTITY.get(), (b, side) -> side == null || side == b.getBlockState().getValue(BreakerBlock.FACING).getOpposite() ? new Fe.Access(b, true, false) : null);
        });
        NeoForge.EVENT_BUS.addListener(Posts::spawn);
        if (Wires.ON) dev.trey.tfmgpetro.wire.WireContent.register(modBus);
    }

    public static void init() { if (Wires.ON) dev.trey.tfmgpetro.wire.WireContent.init(); }

    private Power() {}
}
