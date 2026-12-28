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
    private static final List<DeferredItem<BlockItem>> ITEMS = List.of(PetroRegistry.ITEMS.registerSimpleBlockItem(DUCT), PetroRegistry.ITEMS.registerSimpleBlockItem(TRAY));

    private static BlockBehaviour.Properties metal() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.5F, 6).sound(SoundType.COPPER).noOcclusion(); }
    public static Item[] items() { return ITEMS.stream().map(DeferredItem::get).toArray(Item[]::new); }

    public static void register(IEventBus modBus) {
        DuctNet.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(Capabilities.EnergyStorage.BLOCK, (l, p, s, be, side) -> l instanceof ServerLevel w && (side == null || s.getValue(DuctBlock.ARM.get(side))) ? new DuctNet.Socket(w, p.immutable()) : null, TRAY.get()));
    }

    private Ducts() {}
}
