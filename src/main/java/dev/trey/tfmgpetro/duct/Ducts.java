package dev.trey.tfmgpetro.duct;

import dev.trey.tfmgpetro.PetroRegistry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/** Placeable power lines for inside a plant. */
public final class Ducts {
    public static final DeferredBlock<DuctBlock> DUCT = PetroRegistry.BLOCKS.registerBlock("power_duct", p -> new DuctBlock(p, true), metal()), TRAY = PetroRegistry.BLOCKS.registerBlock("cable_tray", p -> new DuctBlock(p, false), metal());
    public static final DeferredBlock<CabinetBlock> SWITCHGEAR = PetroRegistry.BLOCKS.registerBlock("switchgear", p -> new CabinetBlock(p, true), metal().strength(2, 6).sound(SoundType.NETHERITE_BLOCK)), MOTOR_CABINET = PetroRegistry.BLOCKS.registerBlock("motor_cabinet", p -> new CabinetBlock(p, false), metal().strength(2, 6).sound(SoundType.NETHERITE_BLOCK));
    private static final net.neoforged.neoforge.registries.DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<?>> ENTITIES = net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, dev.trey.tfmgpetro.TfmgPetro.MODID);
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<CabinetBlockEntity>> CABINET_ENTITY = ENTITIES.register("cabinet", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(CabinetBlockEntity::new, SWITCHGEAR.get(), MOTOR_CABINET.get()).build(null));
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<DuctEndBlockEntity>> END_ENTITY = ENTITIES.register("duct_end", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(DuctEndBlockEntity::new, DUCT.get(), TRAY.get()).build(null));
    public static final DeferredBlock<dev.trey.tfmgpetro.power.PoleBlock> HIGH_POLE = PetroRegistry.BLOCKS.registerBlock("high_pole", p -> new dev.trey.tfmgpetro.power.PoleBlock(p, true), pole()), LOW_POLE = PetroRegistry.BLOCKS.registerBlock("service_pole", p -> new dev.trey.tfmgpetro.power.PoleBlock(p, false), pole());
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.world.level.block.entity.BlockEntityType<dev.trey.tfmgpetro.power.PoleBlockEntity>> POLE_ENTITY = ENTITIES.register("pole", () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(dev.trey.tfmgpetro.power.PoleBlockEntity::new, HIGH_POLE.get(), LOW_POLE.get()).build(null));
    /** Goes on a pole. */
    public static final DeferredItem<Item> LAMP_ITEM = PetroRegistry.ITEMS.registerSimpleItem("pole_lamp", new Item.Properties());
    private static final List<DeferredItem<BlockItem>> ITEMS = List.of(PetroRegistry.ITEMS.registerSimpleBlockItem(HIGH_POLE), PetroRegistry.ITEMS.registerSimpleBlockItem(LOW_POLE), PetroRegistry.ITEMS.registerSimpleBlockItem(SWITCHGEAR), PetroRegistry.ITEMS.registerSimpleBlockItem(MOTOR_CABINET), PetroRegistry.ITEMS.registerSimpleBlockItem(DUCT), PetroRegistry.ITEMS.registerSimpleBlockItem(TRAY));

    private static BlockBehaviour.Properties metal() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 6).sound(SoundType.COPPER).noOcclusion(); }
    private static BlockBehaviour.Properties pole() { return metal().strength(2, 6).lightLevel(s -> s.getValue(dev.trey.tfmgpetro.power.PostBlock.LIT) && s.getValue(dev.trey.tfmgpetro.power.PoleBlock.LAMP) && s.getValue(dev.trey.tfmgpetro.power.PostBlock.PART) == 5 ? 15 : 0); }
    public static Item[] items() { return java.util.stream.Stream.concat(ITEMS.stream().map(DeferredItem::get), java.util.stream.Stream.of(LAMP_ITEM.get())).toArray(Item[]::new); }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        DuctNet.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(Capabilities.EnergyStorage.BLOCK, (l, p, s, be, side) -> l instanceof ServerLevel w && (side == null || s.getValue(DuctBlock.ARM.get(side))) ? new DuctNet.Socket(w, p.immutable()) : null, TRAY.get()));
    }

    private Ducts() {}
}
