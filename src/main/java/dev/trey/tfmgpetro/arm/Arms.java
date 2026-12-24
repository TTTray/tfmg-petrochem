package dev.trey.tfmgpetro.arm;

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

/** Registration of the loading arm. */
public final class Arms {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<ArmBlock> ARM = PetroRegistry.BLOCKS.registerBlock("loading_arm", ArmBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 8).sound(SoundType.NETHERITE_BLOCK).noOcclusion());
    public static final DeferredItem<BlockItem> ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(ARM);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArmBlockEntity>> ENTITY = ENTITIES.register("loading_arm", () -> BlockEntityType.Builder.of(ArmBlockEntity::new, ARM.get()).build(null));

    public static void register(IEventBus modBus) {
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> com.simibubi.create.api.stress.BlockStressValues.IMPACTS.register(ARM.get(), dev.trey.tfmgpetro.Config::armStress)));
        ENTITIES.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ENTITY.get(), ArmBlockEntity::pipes));
    }

    public static void init() {}

    private Arms() {}
}
