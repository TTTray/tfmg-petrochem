package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;
import java.util.function.Consumer;

/** Registration for the big flare. */
public final class Flares {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredBlock<FlareStackBlock> STACK = PetroRegistry.BLOCKS.registerBlock("flare_stack", p -> new FlareStackBlock(p, false), steel());
    public static final DeferredBlock<FlareStackBlock> HULL = PetroRegistry.BLOCKS.registerBlock("flare_hull", p -> new FlareStackBlock(p, true), steel());
    public static final DeferredBlock<FlareCapBlock> CAP = PetroRegistry.BLOCKS.registerBlock("flare_cap", FlareCapBlock::new, steel());
    public static final DeferredBlock<FlareBaseBlock> BASE = PetroRegistry.BLOCKS.registerBlock("flare_base", FlareBaseBlock::new, steel());
    public static final DeferredBlock<FlareInletBlock> INLET = PetroRegistry.BLOCKS.registerBlock("flare_inlet", FlareInletBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 12).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion().noLootTable());
    public static final DeferredItem<BlockItem> BASE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(BASE);
    public static final DeferredItem<BlockItem> STACK_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(STACK);
    public static final DeferredItem<BlockItem> HULL_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(HULL);
    public static final DeferredItem<BlockItem> CAP_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(CAP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FlareCapBlockEntity>> CAP_ENTITY =
            BLOCK_ENTITIES.register("flare_cap", () -> BlockEntityType.Builder.of(FlareCapBlockEntity::new, CAP.get()).build(null));

    /** Set by the client. */
    public static Consumer<List<FlareLights.Light>> clientUpdate = l -> {};

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 12).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops()
                .noOcclusion().lightLevel(FlareStackBlock::light);
    }

    /** The cap on top of the stack this piece is in. */
    @org.jetbrains.annotations.Nullable
    public static FlareCapBlockEntity capAbove(ServerLevel level, net.minecraft.core.BlockPos piece) { return FlareAccess.find(level, piece); }

    /** Screenshot test only. */
    public static void testTouch(ServerLevel level, String[] a) {
        var at = new net.minecraft.core.BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
        FlareCapBlockEntity cap = FlareAccess.find(level, at);
        if (cap != null && a[0].equals("@panel")) FlarePanel.open(level, at, level.players().getFirst());
        TfmgPetro.LOG.info("[shots] pumps flare {}: {}", a[4], cap == null ? "no cap" : "intensity " + cap.intensity() + ", " + cap.status().getString());
    }

    /** Any part of a flare: what pipes connect to, and what a large tank vents into. */
    public static boolean isFlare(BlockState s) { return s.getBlock() instanceof FlareStackBlock || s.getBlock() instanceof FlareCapBlock; }

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> new FlareAccess(level, pos), STACK.get(), HULL.get(), BASE.get(), CAP.get()));
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> new FlareAccess(level, FlareInletBlock.base(state, pos)), INLET.get()));
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var wire = e.registrar("3").optional();
            wire.playToClient(FlareLights.Update.TYPE, FlareLights.Update.CODEC, (update, context) -> context.enqueueWork(() -> clientUpdate.accept(update.lights())));
            FlarePanel.register(wire);
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> { if (e.getLevel() instanceof ServerLevel l) FlareLights.of(l).tick(l); });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> forget(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> forget(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> forget(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(Flares::sneakDye);
    }

    private static void forget(net.minecraft.world.entity.player.Player p) {
        if (p instanceof ServerPlayer s) for (ServerLevel l : s.server.getAllLevels()) FlareLights.of(l).forget(s);
    }

    /** Sneaking dyes a single piece, for the red and white bands real stacks have. */
    private static void sneakDye(PlayerInteractEvent.RightClickBlock e) {
        BlockState s = e.getLevel().getBlockState(e.getPos());
        if (!e.getEntity().isSecondaryUseActive() || !s.hasProperty(Dyeable.COLOR)) return;
        if (Dyeable.dyeOne(e.getItemStack(), s, e.getLevel(), e.getPos(), e.getEntity())) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        }
    }

    private static final java.util.Map<net.minecraft.core.BlockPos, Integer> TEST = new java.util.concurrent.ConcurrentHashMap<>();

    /** Screenshot test only: keeps a cap fed with this many mB per half second, until told otherwise. */
    public static void testFeed(ServerLevel level, net.minecraft.core.BlockPos where, int perWindow) {
        if (TEST.isEmpty()) NeoForge.EVENT_BUS.addListener((LevelTickEvent.Pre e) -> {
            if (e.getLevel() == level && level.getGameTime() % 10 == 5) TEST.forEach((pos, amount) -> {
                if (amount > 0 && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FlareCapBlockEntity c)
                    c.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("tfmg", "lpg")), amount), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            });
        });
        TEST.put(where, perWindow);
    }

    public static void init() {}

    private Flares() {}
}
