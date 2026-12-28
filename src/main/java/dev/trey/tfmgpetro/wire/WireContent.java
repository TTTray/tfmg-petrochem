package dev.trey.tfmgpetro.wire;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What is only there together with Power Grid. */
public final class WireContent {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<FeederBlock> FEEDER = PetroRegistry.BLOCKS.registerBlock("feeder_breaker", FeederBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion());
    public static final DeferredItem<BlockItem> FEEDER_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(FEEDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FeederBlockEntity>> FEEDER_ENTITY = ENTITIES.register("feeder_breaker", () -> BlockEntityType.Builder.of(FeederBlockEntity::new, FEEDER.get()).build(null));
    public static final DeferredBlock<TerminalBlock> HIGH = PetroRegistry.BLOCKS.registerBlock("duct_terminal", p -> new TerminalBlock(p, true), BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion()),
            LOW = PetroRegistry.BLOCKS.registerBlock("tray_terminal", p -> new TerminalBlock(p, false), BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).noOcclusion());
    public static final DeferredItem<BlockItem> HIGH_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(HIGH), LOW_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(LOW);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TerminalBlockEntity>> TERMINAL_ENTITY = ENTITIES.register("duct_terminal", () -> BlockEntityType.Builder.of(TerminalBlockEntity::new, HIGH.get(), LOW.get()).build(null));
    /** In at the left, out at the right as you stand in front of it: plus at the back, minus at the front. */
    static final Studs FEEDER_STUDS = Studs.of(stud(3.5, 4), stud(3.5, 10), stud(12.5, 4), stud(12.5, 10));

    private static double[] stud(double x, double z) { return new double[]{x - 1.3, 12.5, z - 1.3, x + 1.3, 15.5, z + 1.3}; }

    public static void init() {}

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> Rates.warn());
    }

    private WireContent() {}
}
