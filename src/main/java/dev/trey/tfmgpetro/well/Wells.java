package dev.trey.tfmgpetro.well;

import com.simibubi.create.api.stress.BlockStressValues;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/** Registration of the oil and gas field: scanner, drilling rig, casing, wellhead. */
public final class Wells {
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    /** What a drill goes through. Everything else was built by somebody, and it stops. */
    static final TagKey<Block> DRILLABLE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "drillable"));

    /** What a drill string is made of: our own stem and head, and TFMG's industrial pipe, whose pumpjack wants the same tag. */
    static final TagKey<Block> STRING = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("tfmg", "industrial_pipe"));

    private static BlockBehaviour.Properties steel() { return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4, 12).sound(SoundType.NETHERITE_BLOCK).noOcclusion(); }

    public static final DeferredBlock<RigBlock> RIG = PetroRegistry.BLOCKS.registerBlock("drilling_rig", RigBlock::new, steel());
    public static final DeferredBlock<DrillStringBlock> STEM = PetroRegistry.BLOCKS.registerBlock("drill_stem", p -> new DrillStringBlock(p, false), steel()), HEAD = PetroRegistry.BLOCKS.registerBlock("drill_head", p -> new DrillStringBlock(p, true), steel());
    public static final DeferredBlock<RotaryTableBlock> TABLE = PetroRegistry.BLOCKS.registerBlock("rotary_table", RotaryTableBlock::new, steel());
    public static final DeferredItem<BlockItem> STEM_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(STEM), HEAD_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(HEAD), TABLE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(TABLE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RotaryTableBlockEntity>> TABLE_ENTITY = ENTITIES.register("rotary_table", () -> BlockEntityType.Builder.of(RotaryTableBlockEntity::new, TABLE.get()).build(null));
    public static final DeferredBlock<WellheadBlock> WELLHEAD = PetroRegistry.BLOCKS.registerBlock("wellhead", WellheadBlock::new, steel());
    public static final DeferredItem<BlockItem> WELLHEAD_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(WELLHEAD);

    /** For the client. */
    @javax.annotation.Nullable public static RotaryTableBlockEntity table(com.simibubi.create.content.contraptions.behaviour.MovementContext c) { return DrillHeadMovement.table(c); }
    /** A steel pipe down the hole. TFMG's pumpjack takes it for its own industrial pipe, by tag. */
    public static final DeferredBlock<Block> CASING = PetroRegistry.BLOCKS.registerBlock("well_casing", p -> new Block(p) {
        private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos at, CollisionContext c) { return SHAPE; }
    }, steel());
    /** The end of a well in the bedrock. Where there is oil and TFMG is here, its own deposit goes there instead. */
    public static final DeferredBlock<Block> TAPPED = PetroRegistry.BLOCKS.registerBlock("tapped_reservoir", Block::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1, 3_600_000).noLootTable());

    public static final DeferredBlock<FracBlock> PUMP = PetroRegistry.BLOCKS.registerBlock("frac_pump", p -> new FracBlock(p, false), steel()), MIXER = PetroRegistry.BLOCKS.registerBlock("frac_mixer", p -> new FracBlock(p, true), steel());
    public static final DeferredBlock<InterfaceBlock> INTERFACE = PetroRegistry.BLOCKS.registerBlock("frac_interface", InterfaceBlock::new, steel());
    public static final DeferredItem<BlockItem> PUMP_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(PUMP), MIXER_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(MIXER), INTERFACE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(INTERFACE);

    public static final DeferredItem<BlockItem> RIG_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(RIG), CASING_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(CASING);
    public static final DeferredItem<Item> PIPE = PetroRegistry.ITEMS.registerSimpleItem("drill_pipe"), BIT = PetroRegistry.ITEMS.registerSimpleItem("drill_bit", new Item.Properties().durability(600));
    public static final DeferredItem<ScannerItem> SCANNER = PetroRegistry.ITEMS.registerItem("seismic_scanner", ScannerItem::new, new Item.Properties().stacksTo(1));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RigBlockEntity>> RIG_ENTITY = ENTITIES.register("drilling_rig", () -> BlockEntityType.Builder.of(RigBlockEntity::new, RIG.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WellheadBlockEntity>> HEAD_ENTITY = ENTITIES.register("wellhead", () -> BlockEntityType.Builder.of(WellheadBlockEntity::new, WELLHEAD.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FracBlockEntity>> FRAC_ENTITY = ENTITIES.register("frac", () -> BlockEntityType.Builder.of(FracBlockEntity::new, PUMP.get(), MIXER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InterfaceBlockEntity>> INTERFACE_ENTITY = ENTITIES.register("frac_interface", () -> BlockEntityType.Builder.of(InterfaceBlockEntity::new, INTERFACE.get()).build(null));

    public static List<Item> items() { return List.of(SCANNER.get(), STEM_ITEM.get(), HEAD_ITEM.get(), TABLE_ITEM.get(), WELLHEAD_ITEM.get(), PUMP_ITEM.get(), INTERFACE_ITEM.get()); } // not the old Frac Mixer: a Basin does that now

    /** Air if TFMG has no such block. */
    static Block deposit() { return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("tfmg", "oil_deposit")); }
    static boolean isDeposit(BlockState s) { Block d = deposit(); return s.is(TAPPED.get()) || d != Blocks.AIR && s.is(d); }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            BlockStressValues.IMPACTS.register(RIG.get(), Config::drillStress);
            BlockStressValues.IMPACTS.register(TABLE.get(), Config::drillStress);
            com.simibubi.create.api.behaviour.movement.MovementBehaviour.REGISTRY.register(HEAD.get(), new DrillHeadMovement());
            // A string hangs together up and down, and its head does not push what lies in front of it.
            com.simibubi.create.api.contraption.BlockMovementChecks.registerAttachedCheck((s, l, p, d) -> d.getAxis().isVertical() && DrillStringBlock.is(s) && DrillStringBlock.is(l.getBlockState(p.relative(d))) && !(s.is(HEAD.get()) && d == net.minecraft.core.Direction.DOWN)
                    ? com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult.SUCCESS : com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult.PASS);
            com.simibubi.create.api.contraption.BlockMovementChecks.registerNotSupportiveCheck((s, d) -> s.is(HEAD.get()) && d == net.minecraft.core.Direction.DOWN ? com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult.SUCCESS : com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult.PASS);
            BlockStressValues.IMPACTS.register(WELLHEAD.get(), () -> 16);
            BlockStressValues.IMPACTS.register(PUMP.get(), Config::fracPumpStress);
            BlockStressValues.IMPACTS.register(MIXER.get(), () -> 8);
        }));
        bus.addListener((RegisterPayloadHandlersEvent e) -> ScannerItem.register(e.registrar("1").optional()));
        bus.addListener((RegisterCapabilitiesEvent e) -> {
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, RIG_ENTITY.get(), (r, side) -> r.mud);
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, RIG_ENTITY.get(), (r, side) -> r.hatch);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TABLE_ENTITY.get(), (r, side) -> r.mud);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, FRAC_ENTITY.get(), (f, side) -> f.pipes);
            e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, FRAC_ENTITY.get(), (f, side) -> f.mixer ? f.hatch : null);
            e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, HEAD_ENTITY.get(), WellheadBlockEntity::pipes);
        });
    }

    public static void init() {}

    private Wells() {}
}
