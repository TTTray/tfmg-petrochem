package dev.trey.tfmgpetro.fire;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Registration of the water cannon and the extinguisher. */
public final class FireGear {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    private static final DeferredRegister.DataComponents PARTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, TfmgPetro.MODID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> CONTENT = PARTS.registerComponentType("content", b -> b.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    public static final DeferredBlock<FireMonitorBlock> MONITOR = PetroRegistry.BLOCKS.registerBlock("fire_monitor", FireMonitorBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(3, 24).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion());
    public static final DeferredItem<BlockItem> MONITOR_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(MONITOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FireMonitorBlockEntity>> MONITOR_ENTITY = ENTITIES.register("fire_monitor", () -> BlockEntityType.Builder.of(FireMonitorBlockEntity::new, MONITOR.get()).build(null));
    public static final DeferredItem<ExtinguisherItem> EXTINGUISHER = PetroRegistry.ITEMS.registerItem("fire_extinguisher", ExtinguisherItem::new, new Item.Properties().stacksTo(1));

    public static boolean foam(FluidStack f) { return !f.isEmpty() && f.is(PetroRegistry.FLUID_MAP.get("fire_foam").source.get()); }
    public static List<Item> items() { return List.of(MONITOR_ITEM.get(), EXTINGUISHER.get()); }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        PARTS.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MONITOR_ENTITY.get(), (m, side) -> m.tank);
            e.registerItem(Capabilities.FluidHandler.ITEM, (s, c) -> new ExtinguisherItem.Bottle(s), EXTINGUISHER.get());
        });
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> { if (e.getLevel() instanceof ServerLevel l) Fires.forget(l); });
        NeoForge.EVENT_BUS.addListener(FireGear::lightning);
    }

    /** A lightning rod keeps it away, like from any house. */
    private static void lightning(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof LightningBolt && e.getLevel() instanceof ServerLevel l && !e.loadedFromDisk() && dev.trey.tfmgpetro.Config.lightningIgnites())
            strike(l, e.getEntity().getBoundingBox());
    }

    /** Self-test only. */
    public static int testStrike(ServerLevel l, AABB where) { return strike(l, where); }

    static int strike(ServerLevel l, AABB where) { return dev.trey.tfmgpetro.Config.firesOn() ? Fires.igniteIn(l, where.inflate(1.5), null) : 0; }

    public static void init() {}

    private FireGear() {}
}
