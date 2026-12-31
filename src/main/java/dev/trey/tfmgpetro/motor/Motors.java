package dev.trey.tfmgpetro.motor;

import com.simibubi.create.api.stress.BlockStressValues;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Registration for the electric motors. */
public final class Motors {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);

    /** The small one has no parts. */
    public record Blocks(DeferredBlock<MotorBlock> core, DeferredBlock<MotorPartBlock> part, DeferredItem<MotorItem> item) {}

    private static final Map<MotorKind, Blocks> KINDS = new EnumMap<>(MotorKind.class);
    static {
        for (MotorKind k : MotorKind.values()) {
            DeferredBlock<MotorBlock> core = PetroRegistry.BLOCKS.registerBlock(k.id, p -> new MotorBlock(k, p), k == MotorKind.EXTRA ? steel().noLootTable().dynamicShape() : steel());
            KINDS.put(k, new Blocks(core, k.spots.isEmpty() ? null : PetroRegistry.BLOCKS.registerBlock(k.id + "_part", p -> new MotorPartBlock(k, p), steel().noLootTable()),
                    k == MotorKind.EXTRA ? null : PetroRegistry.ITEMS.register(k.id, () -> new MotorItem(k, core.get(), new Item.Properties()))));
        }
    }

    /** Goes on the large motor: for 4,160 and 13,800 volts. */
    public static final DeferredItem<Item> KIT = PetroRegistry.ITEMS.registerSimpleItem("high_voltage_kit", new Item.Properties());

    public static Blocks of(MotorKind k) { return KINDS.get(k); }
    /** What one makes and puts down. */
    public static net.minecraft.world.item.ItemStack stack(MotorKind k) { return k == MotorKind.EXTRA ? dev.trey.tfmgpetro.unit.Units.of(dev.trey.tfmgpetro.unit.UnitKind.BIG_MOTOR).item().toStack() : new net.minecraft.world.item.ItemStack(of(k).item.get()); }
    public static Block[] cores() { return KINDS.values().stream().map(b -> b.core.get()).toArray(Block[]::new); }
    private static Block[] parts() { return KINDS.values().stream().map(Blocks::part).filter(Objects::nonNull).map(DeferredBlock::get).toArray(Block[]::new); }
    public static Item[] items() { return java.util.stream.Stream.concat(java.util.Arrays.stream(MotorKind.LOOSE).map(k -> (Item) of(k).item.get()), java.util.stream.Stream.of(KIT.get())).toArray(Item[]::new); }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MotorBlockEntity>> ENTITY = ENTITIES.register("motor",
            () -> BlockEntityType.Builder.of(dev.trey.tfmgpetro.power.Wires.<BlockEntityType.BlockEntitySupplier<MotorBlockEntity>>or(() -> dev.trey.tfmgpetro.wire.Wiring::motor, () -> (p, s) -> new MotorBlockEntity(Motors.ENTITY.get(), p, s)), cores()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MotorPartBlock.Socket>> SOCKET = ENTITIES.register("motor_socket",
            () -> BlockEntityType.Builder.of(dev.trey.tfmgpetro.power.Wires.<BlockEntityType.BlockEntitySupplier<MotorPartBlock.Socket>>or(() -> dev.trey.tfmgpetro.wire.Wiring::socket, () -> MotorPartBlock.Socket::new), parts()).build(null));

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion();
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> KINDS.forEach((k, b) -> BlockStressValues.CAPACITIES.register(b.core.get(), k::stress))));
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, s, be, side) -> new MotorBlockEntity.Input(level, pos, pos, side), java.util.Arrays.stream(MotorKind.LOOSE).map(k -> of(k).core.get()).toArray(Block[]::new)); // the extra large one takes high voltage only
            e.registerBlock(Capabilities.EnergyStorage.BLOCK, (level, pos, s, be, side) -> new MotorBlockEntity.Input(level, MotorPartBlock.core(s, pos), pos, side), parts());
        });
        modBus.addListener((RegisterPayloadHandlersEvent e) -> MotorPanel.register(e.registrar("1").optional()));
    }

    /** Tests only: a whole motor without a player. */
    public static void testPlace(MotorKind kind, Level level, BlockPos core, Direction shaft) {
        level.setBlock(core, of(kind).core.get().defaultBlockState().setValue(MotorBlock.FACING, shaft), 3);
        MotorItem.addParts(kind, level, core, shaft);
    }

    public static void init() {}

    private Motors() {}
}
