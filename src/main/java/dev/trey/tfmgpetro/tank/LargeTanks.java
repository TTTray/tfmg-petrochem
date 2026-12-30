package dev.trey.tfmgpetro.tank;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.steel.CatwalkBlock;
import dev.trey.tfmgpetro.steel.DyedLadderBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration and event hooks for the large steel tank. */
public final class LargeTanks {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);

    public static final DeferredBlock<LargeTankBlock> TANK = PetroRegistry.BLOCKS.register("large_steel_tank", () -> new LargeTankBlock(properties()));
    public static final DeferredBlock<LargeTankControllerBlock> CONTROLLER =
            PetroRegistry.BLOCKS.register("large_steel_tank_controller", () -> new LargeTankControllerBlock(properties()));
    public static final DeferredItem<LargeTankItem> TANK_ITEM =
            PetroRegistry.ITEMS.register("large_steel_tank", () -> new LargeTankItem(TANK.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LargeTankBlockEntity>> BLOCK_ENTITY =
            BLOCK_ENTITIES.register("large_steel_tank", () -> BlockEntityType.Builder.of(LargeTankBlockEntity::new, CONTROLLER.get()).build(null));

    public static final DeferredBlock<TankGaugeBlock> GAUGE = PetroRegistry.BLOCKS.registerBlock("tank_level_gauge", TankGaugeBlock::new, steel().noOcclusion());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> GAUGE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(GAUGE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TankGaugeBlockEntity>> GAUGE_ENTITY =
            BLOCK_ENTITIES.register("tank_level_gauge", () -> BlockEntityType.Builder.of(TankGaugeBlockEntity::new, GAUGE.get()).build(null));
    public static final DeferredBlock<DyedLadderBlock> LADDER = PetroRegistry.BLOCKS.registerBlock("dyeable_steel_ladder", DyedLadderBlock::new, steel().noOcclusion());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> LADDER_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(LADDER);
    public static final DeferredBlock<CatwalkBlock> CATWALK = PetroRegistry.BLOCKS.registerBlock("steel_catwalk", CatwalkBlock::new, steel().noOcclusion());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> CATWALK_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(CATWALK);

    private static final DeferredRegister<DisplaySource> DISPLAY_SOURCES = DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE, TfmgPetro.MODID);
    private static final DeferredHolder<DisplaySource, DisplaySource> TANK_LIST = DISPLAY_SOURCES.register("tank_list", () -> new TankDisplaySource(true));
    private static final DeferredHolder<DisplaySource, DisplaySource> ONE_TANK = DISPLAY_SOURCES.register("tank_level", () -> new TankDisplaySource(false));

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2, 6).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops();
    }

    /** By name: TFMG is not a compile dependency. */
    static boolean isFlare(BlockState state) {
        return dev.trey.tfmgpetro.flare.Flares.isFlare(state) || BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(FLARE);
    }

    private static final ResourceLocation FLARE = ResourceLocation.fromNamespaceAndPath("tfmg", "flarestack");

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 6).sound(SoundType.NETHERITE_BLOCK)
                .requiresCorrectToolForDrops().noOcclusion().isValidSpawn((s, l, p, e) -> false);
    }

    public static boolean isTank(BlockState state) { return state.getBlock() instanceof LargeTankBlock; }

    /** Blocks without a block entity that pipes should still connect to. */
    public static boolean takesPipes(BlockState state) { return isTank(state) || state.getBlock() instanceof dev.trey.tfmgpetro.flare.FlareInletBlock || dev.trey.tfmgpetro.flare.Flares.isFlare(state) || state.getBlock() instanceof dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock; }

    /** The same for one side: a big pipe takes pipes wherever nobody has cut it. */
    public static boolean takesPipes(net.minecraft.world.level.BlockGetter l, net.minecraft.core.BlockPos p, net.minecraft.core.Direction side) {
        BlockState s = l.getBlockState(p);
        return takesPipes(s) || dev.trey.tfmgpetro.unit.BigPipeBlock.open(l, p, s, side);
    }

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
        DISPLAY_SOURCES.register(modBus);
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            for (var block : new net.minecraft.world.level.block.Block[]{TANK.get(), CONTROLLER.get()}) {
                DisplaySource.BY_BLOCK.add(block, TANK_LIST.get());
                DisplaySource.BY_BLOCK.add(block, ONE_TANK.get());
            }
            DisplaySource.BY_BLOCK.add(GAUGE.get(), ONE_TANK.get());
            DisplaySource.BY_BLOCK.add(GAUGE.get(), TANK_LIST.get());
        }));
        NeoForge.EVENT_BUS.addListener(TankFire::hitByExplosion);
        modBus.addListener(LargeTanks::capabilities);
        NeoForge.EVENT_BUS.addListener(LargeTanks::levelTick);
        NeoForge.EVENT_BUS.addListener(LargeTanks::levelUnload);
        NeoForge.EVENT_BUS.addListener(LargeTanks::sneakDye);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> new TankAccess(level, pos), TANK.get(), CONTROLLER.get());
    }

    private static void levelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) TankBuilder.of(level).endOfTick();
    }

    private static void levelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) TankIndex.forget(level);
        if (event.getLevel() instanceof ServerLevel level) TankBuilder.forget(level);
    }

    /** Sneaking with an item in hand normally skips the block, so the accent colour is applied from here. */
    private static void sneakDye(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isSecondaryUseActive() || !isTank(event.getLevel().getBlockState(event.getPos()))) return;
        if (LargeTankBlock.dye(event.getItemStack(), event.getLevel(), event.getPos(), event.getEntity(), true)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }

    /** Screenshot test only: "@look x y z body accent" or "@fill x y z fluid percent". */
    public static void testTouch(ServerLevel level, String[] a) {
        if (a[0].equals("@amount")) {
            LargeTankBlockEntity at = TankIndex.of(level).get(new net.minecraft.core.BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4])));
            TfmgPetro.LOG.info("[shots] pumps {}: {}", a[1], at == null ? "no tank" : at.fluid.getAmount());
            return;
        }
        if (a[0].equals("@plate")) {
            int n = Integer.parseInt(a[1]);
            for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) level.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    ((x + z) % 2 == 0 ? net.minecraft.world.level.block.Blocks.SNOW_BLOCK : net.minecraft.world.level.block.Blocks.WHITE_CONCRETE).defaultBlockState(), 2);
            return;
        }
        if (a[0].equals("@line") || a[0].equals("@line-state") || a[0].equals("@bend") || a[0].equals("@build")) {
            dev.trey.tfmgpetro.pipeline.PipelineSelfTest.command(level, a);
            return;
        }
        if (a[0].equals("@pipe")) {
            StringBuilder out = new StringBuilder();
            for (int z = Integer.parseInt(a[4]); z <= Integer.parseInt(a[5]); z += Integer.parseInt(a[6])) {
                var at = new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), z);
                var pipe = com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, at);
                out.append(z).append(':');
                if (pipe == null) out.append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(at).getBlock()).getPath());
                else for (var d : new net.minecraft.core.Direction[]{net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.SOUTH}) {
                    var c = pipe.getConnection(d);
                    out.append(c == null ? "-" : c.hasPressure() ? "P" : "o").append(c != null && c.hasFlow() ? "F" : ".");
                }
                out.append(level.shouldTickBlocksAt(at) ? " " : "(frozen) ");
            }
            TfmgPetro.LOG.info("[shots] pumps pipe {}: {}", a[3], out);
            return;
        }
        if (a[0].equals("@pump")) {
            dev.trey.tfmgpetro.pump.BigPumps.testPlace(level, new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])));
            return;
        }
        if (a[0].equals("@feed")) {
            dev.trey.tfmgpetro.flare.Flares.testFeed(level, new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])), Integer.parseInt(a[4]));
            return;
        }
        if (a[0].equals("@save")) {
            var template = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate();
            template.fillFromWorld(level, net.minecraft.core.BlockPos.ZERO, new net.minecraft.core.BlockPos(Integer.parseInt(a[2]), Integer.parseInt(a[3]), Integer.parseInt(a[4])), false, null);
            try {
                java.nio.file.Path dir = java.nio.file.Files.createDirectories(java.nio.file.Path.of("ponder"));
                net.minecraft.nbt.NbtIo.writeCompressed(template.save(new net.minecraft.nbt.CompoundTag()), dir.resolve(a[1] + ".nbt"));
            } catch (java.io.IOException e) {
                TfmgPetro.LOG.error("[shots] save", e);
            }
            return;
        }
        if (a[0].equals("@dye")) {
            var at = new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            var player = level.players().getFirst();
            level.getBlockState(at).useItemOn(net.minecraft.world.item.Items.YELLOW_DYE.getDefaultInstance(), level, player, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(at.getCenter(), net.minecraft.core.Direction.UP, at, false));
            return;
        }
        LargeTankBlockEntity t = TankIndex.of(level).get(new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])));
        if (t == null) TfmgPetro.LOG.error("[shots] no tank for {}", String.join(" ", a));
        else if (a[0].equals("@label")) t.setExtras(t.extras.withLabel(a[4].replace('_', ' '), 15));
        else if (a[0].equals("@ignite")) TfmgPetro.LOG.info("[shots] ignite {}: {}", a[4], TankFire.ignite(t));
        else if (a[0].equals("@look")) t.setLook(Integer.parseInt(a[4]), Integer.parseInt(a[5]), t.windows);
        else t.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(net.minecraft.resources.ResourceLocation.parse(a[4])),
                    (int) (t.getTankCapacity(0) / 100L * Integer.parseInt(a[5]))), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    }

    /** Touching this class registers its blocks with PetroRegistry. */
    public static void init() {}

    private LargeTanks() {}
}
