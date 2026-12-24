package dev.trey.tfmgpetro.pump;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.registries.Registries;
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

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/** Registration for the pumps. */
public final class BigPumps {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);

    /** The blocks of one kind. Those a kind has no use for are null. */
    public record Blocks(DeferredBlock<BigPumpBlock> core, DeferredBlock<BigPumpPartBlock> part, DeferredBlock<BigPumpNozzleBlock> nozzle, DeferredBlock<BigPumpShaftBlock> shaft, DeferredItem<BigPumpItem> item) {}

    private static final Map<PumpKind, Blocks> KINDS = new EnumMap<>(PumpKind.class);
    static {
        for (PumpKind k : PumpKind.values()) {
            var blocks = PetroRegistry.BLOCKS;
            DeferredBlock<BigPumpBlock> core = blocks.registerBlock(k.id, p -> new BigPumpBlock(k, p), steel());
            KINDS.put(k, new Blocks(core,
                    k.bent ? null : blocks.registerBlock(k.id + "_part", p -> new BigPumpPartBlock(k, p), steel().noLootTable()),
                    k == PumpKind.UTILITY ? null : blocks.registerBlock(k.id + "_nozzle", p -> new BigPumpNozzleBlock(k, p), steel().noLootTable()),
                    k == PumpKind.UTILITY ? null : blocks.registerBlock(k.id + "_shaft", p -> new BigPumpShaftBlock(k, p), steel().noLootTable()),
                    PetroRegistry.ITEMS.register(k.id, () -> new BigPumpItem(k, core.get(), new Item.Properties()))));
        }
    }

    public static Blocks of(PumpKind k) { return KINDS.get(k); }

    public static final DeferredBlock<BigPumpBlock> CORE = of(PumpKind.STANDARD).core();
    public static final DeferredItem<BigPumpItem> ITEM = of(PumpKind.STANDARD).item();

    private static Block[] all(Function<Blocks, DeferredBlock<? extends Block>> which) {
        return KINDS.values().stream().map(which).filter(Objects::nonNull).map(DeferredBlock::get).toArray(Block[]::new);
    }

    public static Block[] cores() { return all(Blocks::core); }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BigPumpBlockEntity>> CORE_ENTITY = ENTITIES.register("big_pump",
            () -> BlockEntityType.Builder.of((p, s) -> new BigPumpBlockEntity(BigPumps.CORE_ENTITY.get(), p, s), cores()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BigPumpNozzleBlock.Nozzle>> NOZZLE_ENTITY = ENTITIES.register("big_pump_nozzle",
            () -> BlockEntityType.Builder.of(BigPumpNozzleBlock.Nozzle::new, all(Blocks::nozzle)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KineticBlockEntity>> SHAFT_ENTITY = ENTITIES.register("big_pump_shaft",
            () -> BlockEntityType.Builder.of((p, s) -> new KineticBlockEntity(BigPumps.SHAFT_ENTITY.get(), p, s), all(Blocks::shaft)).build(null));

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion();
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> KINDS.forEach((k, b) -> BlockStressValues.IMPACTS.register(b.core().get(), k::stress))));
    }

    /** Screenshot test only: a whole pump, flowing south. */
    public static void testPlace(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) { testPlace(level, pos, net.minecraft.core.Direction.SOUTH); }

    public static void testPlace(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction flow) { testPlace(PumpKind.STANDARD, level, pos, flow); }

    public static void testPlace(PumpKind kind, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction flow) {
        level.setBlock(pos, of(kind).core().get().defaultBlockState().setValue(BigPumpBlock.FACING, flow), 3);
        BigPumpItem.addParts(kind, level, pos, flow);
    }

    public static void init() {}

    private BigPumps() {}
}
