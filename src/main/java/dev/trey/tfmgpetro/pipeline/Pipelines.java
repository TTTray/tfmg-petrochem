package dev.trey.tfmgpetro.pipeline;

import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pump.BigPumpPartBlock;
import dev.trey.tfmgpetro.pump.BigPumpNozzleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** Registration for the overland pipeline. */
public final class Pipelines {
    public static final DeferredBlock<PipelineBlock> PIPE = PetroRegistry.BLOCKS.registerBlock("pipeline", PipelineBlock::new, steel());
    public static final DeferredBlock<PipelineTerminalBlock> TERMINAL = PetroRegistry.BLOCKS.registerBlock("pipeline_terminal", PipelineTerminalBlock::new, steel());
    public static final DeferredItem<PipelineItem> PIPE_ITEM = PetroRegistry.ITEMS.register("pipeline", () -> new PipelineItem(PIPE.get(), new Item.Properties()));
    public static final DeferredItem<PipelineTerminalBlock.TerminalItem> TERMINAL_ITEM =
            PetroRegistry.ITEMS.register("pipeline_terminal", () -> new PipelineTerminalBlock.TerminalItem(TERMINAL.get(), new Item.Properties()));
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TfmgPetro.MODID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipelineWindow>> WINDOW_ENTITY = ENTITIES.register("pipeline_window",
            () -> BlockEntityType.Builder.of(PipelineWindow::new, PIPE.get()).build(null));
    /** What goggles read on a terminal. One from an older world gets its own when it is first looked at. */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipelineTerminalBlock.Sign>> SIGN_ENTITY = ENTITIES.register("pipeline_terminal",
            () -> BlockEntityType.Builder.of(PipelineTerminalBlock.Sign::new, TERMINAL.get()).build(null));
    public static final DeferredBlock<TapBlock> TAP = PetroRegistry.BLOCKS.registerBlock("pipeline_tap", TapBlock::new, steel());
    public static final DeferredItem<TapBlock.TapItem> TAP_ITEM = PetroRegistry.ITEMS.register("pipeline_tap", () -> new TapBlock.TapItem(TAP.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TapBlockEntity>> TAP_ENTITY = ENTITIES.register("pipeline_tap",
            () -> BlockEntityType.Builder.of(TapBlockEntity::new, TAP.get()).build(null));
    public static final DeferredBlock<SorterBlock> SORTER = PetroRegistry.BLOCKS.registerBlock("sorting_valve", SorterBlock::new, steel());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SORTER_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(SORTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SorterBlockEntity>> SORTER_ENTITY = ENTITIES.register("sorting_valve",
            () -> BlockEntityType.Builder.of(SorterBlockEntity::new, SORTER.get()).build(null));
    /** No item: it is made by covering a pipe. */
    public static final DeferredBlock<BuriedPipeBlock> BURIED = PetroRegistry.BLOCKS.registerBlock("buried_pipeline", BuriedPipeBlock::new, BlockBehaviour.Properties.of().strength(2, 8));
    public static final DeferredBlock<TrestleBlock> BRIDGE = PetroRegistry.BLOCKS.registerBlock("pipe_bridge", TrestleBlock::new, steel());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> BRIDGE_ITEM = PetroRegistry.ITEMS.registerSimpleBlockItem(BRIDGE);
    static final TicketController TICKETS = new TicketController(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "pipelines"));

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3, 8).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion();
    }

    public static boolean isPipe(Block b) { return b instanceof PipelineBlock || b instanceof BuriedPipeBlock; }
    /** Whether what stands there belongs to a pipeline, so it brings a flange of its own or needs none. */
    public static boolean goesOn(BlockState s) { return isPipe(s.getBlock()) || isEnd(s.getBlock()); }
    static boolean isEnd(Block b) { return b instanceof PipelineTerminalBlock || b instanceof TapBlock || b instanceof BigPumpPartBlock; }

    /** What a pipe pointing in direction d runs into at this spot. */
    static PipelineData.Joint jointAt(Level level, BlockPos p, Direction d) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof PipelineTerminalBlock) return s.getValue(PipelineTerminalBlock.FACING) == d.getOpposite() ? new PipelineData.Joint(1, p.asLong()) : PipelineData.Joint.NONE;
        if (s.getBlock() instanceof TapBlock) return s.getValue(TapBlock.FACING) == d.getOpposite() ? new PipelineData.Joint(1, p.asLong()) : PipelineData.Joint.NONE; // a branch starts here
        if (!(s.getBlock() instanceof BigPumpNozzleBlock nozzle) || nozzle.kind.pipeline() == 0 || s.getValue(BigPumpPartBlock.FACING).getAxis() != d.getAxis()) return PipelineData.Joint.NONE;
        BlockPos core = BigPumpPartBlock.core(s, p);
        if (!core.equals(p.relative(d, nozzle.kind.front))) return PipelineData.Joint.NONE; // coming at it from inside the pump
        if (level instanceof ServerLevel server) PipelineData.of(server).sawPump(core, nozzle.kind);
        return new PipelineData.Joint(s.getValue(BigPumpPartBlock.FACING) == d ? 2 : 3, core.asLong());
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((RegisterTicketControllersEvent e) -> e.register(TICKETS));
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> level instanceof ServerLevel s && side != state.getValue(PipelineTerminalBlock.FACING) ? new Access(s, pos.immutable()) : null, TERMINAL.get()));
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TAP_ENTITY.get(), (t, side) -> side == null || side == t.getBlockState().getValue(TapBlock.FACING) ? t.tank : null));
        NeoForge.EVENT_BUS.addListener(GirderPost::click);
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlockEntity(Capabilities.FluidHandler.BLOCK, SORTER_ENTITY.get(), SorterBlockEntity::at));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> { if (e.getLevel() instanceof ServerLevel l) PipelineData.of(l).tick(l); });
    }

    /** Create pipes on a terminal: in at the sending end, out at the receiving end. */
    private record Access(ServerLevel level, BlockPos pos) implements IFluidHandler {
        private PipelineData.Line line() { return PipelineData.of(level).line(pos); }
        private boolean sends(PipelineData.Line l) { return l.start == pos.asLong(); }
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int i) { return PipelineData.BUFFER; }
        @Override public boolean isFluidValid(int i, FluidStack f) { return true; }

        @Override
        public FluidStack getFluidInTank(int i) {
            PipelineData.Line l = line();
            int n = l == null ? 0 : sends(l) ? l.atStart : l.atEnd;
            return n == 0 ? FluidStack.EMPTY : (sends(l) ? l.fluid : l.endFluid).copyWithAmount(n);
        }

        @Override
        public int fill(FluidStack f, FluidAction a) {
            PipelineData.Line l = line();
            // A pump too far from its tank or above it brings nothing, however fast it turns.
            return l == null || !l.whole || !sends(l) || PipelineData.of(level).booster(pos).state().dry() ? 0 : l.fill(f, a.execute());
        }

        @Override
        public FluidStack drain(FluidStack f, FluidAction a) {
            PipelineData.Line l = line();
            return l != null && FluidStack.isSameFluidSameComponents(l.endFluid, f) ? drain(f.getAmount(), a) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int n, FluidAction a) {
            PipelineData.Line l = line();
            return l == null || sends(l) ? FluidStack.EMPTY : l.drain(n, a.execute());
        }
    }

    public static void init() {}

    private Pipelines() {}
}
