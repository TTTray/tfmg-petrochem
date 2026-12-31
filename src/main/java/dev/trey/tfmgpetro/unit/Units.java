package dev.trey.tfmgpetro.unit;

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
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Registration of the big units and the water mains. */
public final class Units {
    /** @param item what one places first; for the towers what goes inside and makes them what they are */
    /** What one makes and puts down is only the foundation; the machine stands there once its parts are on it. */
    public static final class Foundation extends BlockItem {
        Foundation(net.minecraft.world.level.block.Block b, Properties p) { super(b, p); }
        @Override public String getDescriptionId() { return super.getDescriptionId() + ".foundation"; }
    }
    public record Set(DeferredBlock<UnitBlock> block, DeferredItem<BlockItem> item) {}

    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    private static final Map<UnitKind, Set> KINDS = new EnumMap<>(UnitKind.class);
    /** What a tower is built from. The corner of its base turns into the block of {@link UnitKind#COLUMN}. */
    public static final DeferredBlock<TowerBlock.Base> BASE = PetroRegistry.BLOCKS.registerBlock("tower_base", TowerBlock.Base::new, steel());
    public static final DeferredBlock<TowerBlock.Shell> SHELL = PetroRegistry.BLOCKS.registerBlock("tower_shell", TowerBlock.Shell::new, steel());
    public static final DeferredBlock<TowerBlock.Hatch> HATCH = PetroRegistry.BLOCKS.registerBlock("tower_hatch", TowerBlock.Hatch::new, steel());
    public static final DeferredBlock<TowerBlock.Outlet> OUTLET = PetroRegistry.BLOCKS.registerBlock("tower_outlet", TowerBlock.Outlet::new, steel());
    public static final DeferredBlock<TowerBlock.Tray> TRAY = PetroRegistry.BLOCKS.registerBlock("tower_tray", p -> new TowerBlock.Tray(UnitKind.COLUMN, p), steel().sound(SoundType.COPPER));
    public static final DeferredBlock<TowerBlock.Tray> SPRAY = PetroRegistry.BLOCKS.registerBlock("spray_ring", p -> new TowerBlock.Tray(UnitKind.QUENCH, p), steel().sound(SoundType.COPPER));
    public static final DeferredBlock<TowerBlock.Tray> PACKING = PetroRegistry.BLOCKS.registerBlock("packing", p -> new TowerBlock.Tray(UnitKind.AMINE, p), steel().sound(SoundType.COPPER_GRATE));
    public static final DeferredBlock<TowerBlock.Tray> DRYING = PetroRegistry.BLOCKS.registerBlock("drying_packing", p -> new TowerBlock.Tray(UnitKind.GLYCOL, p), steel().sound(SoundType.COPPER_GRATE));
    /** Goes into furnaces, chillers and whatever else passes heat from one stream to the other. */
    public static final DeferredItem<Item> TUBES = PetroRegistry.ITEMS.registerSimpleItem("tube_bundle", new Item.Properties());
    /** What the machines are put together from. */
    private static final Map<String, DeferredItem<Item>> MACHINE = new java.util.LinkedHashMap<>();
    static { for (String s : new String[]{"compressor", "drum", "industrial_fan", "burner", "control_panel", "stator", "rotor", "transformer_core", "radiator", "bushings"}) MACHINE.put(s, PetroRegistry.ITEMS.registerSimpleItem(s, new Item.Properties())); }
    static Item part(String name) { return name.equals("tube_bundle") ? TUBES.get() : MACHINE.get(name).get(); }
    public static final DeferredBlock<TowerBlock.Head> HEAD = PetroRegistry.BLOCKS.registerBlock("tower_head", TowerBlock.Head::new, steel());
    private static final DeferredItem<BlockItem> BASE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(BASE);
    private static final List<DeferredItem<BlockItem>> TOWER = List.of(PetroRegistry.ITEMS.registerSimpleBlockItem(SHELL), PetroRegistry.ITEMS.registerSimpleBlockItem(HATCH), PetroRegistry.ITEMS.registerSimpleBlockItem(OUTLET), PetroRegistry.ITEMS.registerSimpleBlockItem(TRAY), PetroRegistry.ITEMS.registerSimpleBlockItem(HEAD));
    private static final DeferredItem<BlockItem> SPRAY_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(SPRAY), PACKING_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(PACKING), DRYING_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(DRYING);

    static {
        for (UnitKind k : UnitKind.values()) {
            DeferredBlock<UnitBlock> b = PetroRegistry.BLOCKS.registerBlock(k.id, p -> k.walls() ? new TowerBlock.Core(k, p) : new UnitBlock(k, p), steel().noLootTable());
            KINDS.put(k, new Set(b, switch (k) { case COLUMN -> BASE_ITEM; case QUENCH -> SPRAY_ITEM; case AMINE -> PACKING_ITEM; case GLYCOL -> DRYING_ITEM; default -> PetroRegistry.ITEMS.registerItem(b.getId().getPath(), p -> new Foundation(b.get(), p)); }));
        }
    }
    public static final DeferredBlock<UnitPartBlock> PART = PetroRegistry.BLOCKS.registerBlock("unit_part", p -> dev.trey.tfmgpetro.power.Wires.<java.util.function.Function<BlockBehaviour.Properties, UnitPartBlock>>or(() -> dev.trey.tfmgpetro.wire.Wiring::part, () -> UnitPartBlock::new).apply(p), steel().noLootTable().dynamicShape());
    public static final DeferredBlock<ShaftBlock> SHAFT = PetroRegistry.BLOCKS.registerBlock("generator_shaft", ShaftBlock::new, steel().noLootTable().dynamicShape());
    public static final DeferredBlock<StackBlock> STACK = PetroRegistry.BLOCKS.registerBlock("furnace_stack", StackBlock::new, steel().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShaftBlockEntity>> SHAFT_ENTITY = ENTITIES.register("generator_shaft", () -> BlockEntityType.Builder.of(ShaftBlockEntity::new, SHAFT.get()).build(null));
    private static BlockBehaviour.Properties pipe() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.COPPER).noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false); }
    public static final DeferredBlock<BigPipeBlock> PIPE = PetroRegistry.BLOCKS.registerBlock("water_main", BigPipeBlock::new, pipe()), STEEL_PIPE = PetroRegistry.BLOCKS.registerBlock("steel_main", BigPipeBlock::new, pipe().strength(3, 9).sound(SoundType.NETHERITE_BLOCK));
    public static final DeferredItem<BlockItem> PIPE_ITEM = PetroRegistry.ITEMS.registerItem("water_main", p -> new BigPipeItem(PIPE.get(), p)), STEEL_PIPE_ITEM = PetroRegistry.ITEMS.registerItem("steel_main", p -> new BigPipeItem(STEEL_PIPE.get(), p));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<UnitBlockEntity>> ENTITY = ENTITIES.register("unit",
            () -> BlockEntityType.Builder.of(dev.trey.tfmgpetro.power.Wires.<BlockEntityType.BlockEntitySupplier<UnitBlockEntity>>or(() -> dev.trey.tfmgpetro.wire.Wiring::unit, () -> Units::make), KINDS.values().stream().map(s -> s.block.get()).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BigPipeBlockEntity>> PIPE_ENTITY = ENTITIES.register("water_main", () -> BlockEntityType.Builder.of(BigPipeBlockEntity::new, PIPE.get(), STEEL_PIPE.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DoorBlockEntity>> DOOR_ENTITY = ENTITIES.register("door", () -> BlockEntityType.Builder.of(DoorBlockEntity::new, PART.get(), SHELL.get(), OUTLET.get(), HEAD.get()).build(null));

    /** Steam and smoke, set by the client. */
    public static Consumer<UnitBlockEntity> puff = u -> {};

    private static BlockBehaviour.Properties steel() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 12).sound(SoundType.NETHERITE_BLOCK).noOcclusion().isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false); }

    public static UnitBlockEntity make(net.minecraft.core.BlockPos p, net.minecraft.world.level.block.state.BlockState s) { return s.getBlock() instanceof TowerBlock.Core ? new TowerBlockEntity(p, s) : ((UnitBlock) s.getBlock()).kind == UnitKind.BIG_MOTOR ? new BigMotorBlockEntity(p, s) : ElectricBlockEntity.electric(((UnitBlock) s.getBlock()).kind) ? new ElectricBlockEntity(p, s) : new UnitBlockEntity(p, s); }

    public static Set of(UnitKind k) { return KINDS.get(k); }

    public static List<Item> items() {
        List<Item> l = new ArrayList<>();
        for (Set s : KINDS.values()) { if (s.item == BASE_ITEM) { l.add(BASE_ITEM.get()); for (var i : TOWER) l.add(i.get()); continue; } l.add(s.item.get()); }
        l.add(TUBES.get());
        for (var m : MACHINE.values()) l.add(m.get());
        l.add(PIPE_ITEM.get());
        l.add(STEEL_PIPE_ITEM.get());
        return l;
    }


    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlock(Capabilities.FluidHandler.BLOCK, (l, p, s, be, side) -> TowerBlockEntity.flange(l, p, s, side), SHELL.get(), OUTLET.get(), HEAD.get());
            Block[] all = java.util.stream.Stream.concat(KINDS.values().stream().map(s -> (Block) s.block.get()), java.util.stream.Stream.of(PART.get(), SHAFT.get())).toArray(Block[]::new);
            e.registerBlock(Capabilities.FluidHandler.BLOCK, (l, p, s, be, side) -> UnitIndex.of(l).get(p) instanceof UnitBlockEntity u && u.port(p, side) instanceof UnitPort x ? new UnitBlockEntity.Access(u, x) : null, all);
            e.registerBlock(Capabilities.ItemHandler.BLOCK, (l, p, s, be, side) -> UnitIndex.of(l).get(p) instanceof UnitBlockEntity u && !(u instanceof TowerBlockEntity) ? new UnitBlockEntity.Hatch(u) : null, all);
            e.registerBlock(Capabilities.EnergyStorage.BLOCK, (l, p, s, be, side) -> UnitIndex.of(l).get(p) instanceof UnitBlockEntity u && u.kind == UnitKind.ELECTROLYZER ? new UnitBlockEntity.Socket(u) : null, of(UnitKind.ELECTROLYZER).block.get(), PART.get());
            e.registerBlock(Capabilities.FluidHandler.BLOCK, (l, p, s, be, side) -> BigPipes.tap(l, p, side), PIPE.get(), STEEL_PIPE.get());
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> BigPipes.chunk(e));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Unload e) -> BigPipes.chunk(e));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(BigPipes::unload);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PartChecks::loaded);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PartChecks::unloaded);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof net.minecraft.server.level.ServerLevel l) UnitIndex.of(l).checks.tick(l);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(UnitBlockEntity::beside);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> { if (!e.getLevel().isClientSide) BigPipes.tick(e.getLevel()); });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> { if (e.getLevel() instanceof net.minecraft.world.level.Level l) UnitIndex.forget(l); });
    }

    public static void init() {}

    private Units() {}
}
