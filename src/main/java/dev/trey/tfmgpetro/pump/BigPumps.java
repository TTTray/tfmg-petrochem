package dev.trey.tfmgpetro.pump;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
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

/** Registration for the between-bearings pump. */
public final class BigPumps {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<BigPumpBlock> CORE = PetroRegistry.BLOCKS.registerBlock("big_pump", BigPumpBlock::new, steel());
    public static final DeferredBlock<BigPumpPartBlock> PART = PetroRegistry.BLOCKS.registerBlock("big_pump_part", BigPumpPartBlock::new, steel().noLootTable());
    public static final DeferredBlock<BigPumpNozzleBlock> NOZZLE = PetroRegistry.BLOCKS.registerBlock("big_pump_nozzle", BigPumpNozzleBlock::new, steel().noLootTable());
    public static final DeferredBlock<BigPumpShaftBlock> SHAFT = PetroRegistry.BLOCKS.registerBlock("big_pump_shaft", BigPumpShaftBlock::new, steel().noLootTable());
    public static final DeferredItem<BigPumpItem> ITEM = PetroRegistry.ITEMS.register("big_pump", () -> new BigPumpItem(CORE.get(), new Item.Properties()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BigPumpBlockEntity>> CORE_ENTITY = ENTITIES.register("big_pump",
            () -> BlockEntityType.Builder.of((p, s) -> new BigPumpBlockEntity(BigPumps.CORE_ENTITY.get(), p, s), CORE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BigPumpNozzleBlock.Nozzle>> NOZZLE_ENTITY = ENTITIES.register("big_pump_nozzle",
            () -> BlockEntityType.Builder.of(BigPumpNozzleBlock.Nozzle::new, NOZZLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KineticBlockEntity>> SHAFT_ENTITY = ENTITIES.register("big_pump_shaft",
            () -> BlockEntityType.Builder.of((p, s) -> new KineticBlockEntity(BigPumps.SHAFT_ENTITY.get(), p, s), SHAFT.get()).build(null));

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion();
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> BlockStressValues.IMPACTS.register(CORE.get(), Config::bigPumpStress)));
    }

    /** Screenshot test only: a whole pump, flowing south. */
    public static void testPlace(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) { testPlace(level, pos, net.minecraft.core.Direction.SOUTH); }

    public static void testPlace(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction flow) {
        level.setBlock(pos, CORE.get().defaultBlockState().setValue(BigPumpBlock.FACING, flow), 3);
        BigPumpItem.addParts(level, pos, flow);
    }

    public static void init() {}

    private BigPumps() {}
}
