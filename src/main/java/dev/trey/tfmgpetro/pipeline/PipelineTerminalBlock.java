package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Either end of a pipeline. The sending end draws by itself from a tank up to 16 blocks of pipe away, or takes what a pump pushes into it.
 * Pumps on the line decide which end sends; without any see {@link PipelineData}, and a wrench turns it round. The receiving end fills tanks
 * that touch it or that Create pipes lead to. Right-click to read the line's state.
 */
public class PipelineTerminalBlock extends Block implements IWrenchable, EntityBlock {
    /** Shows with goggles what a click says in the chat, only shorter. The line itself is in {@link PipelineData}. */
    public static final class Sign extends BlockEntity implements IHaveGoggleInformation {
        private List<Component> lines = List.of();
        public Sign(BlockPos p, BlockState s) { super(Pipelines.SIGN_ENTITY.get(), p, s); }

        /** Once a second, if there is anybody to read it. */
        static void write(ServerLevel level, BlockPos p) {
            if (!level.isLoaded(p) || !dev.trey.tfmgpetro.Near.anybody(level, p) || !(level.getBlockEntity(p) instanceof Sign s)) return;
            s.tell(brief(level, p));
        }

        private void tell(List<Component> now) {
            if (now.equals(lines)) return;
            lines = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        @Override
        public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
            t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
            for (Component c : lines) t.add(Component.literal("    ").append(c));
            return true;
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider r) {
            CompoundTag t = saveWithoutMetadata(r);
            ListTag l = new ListTag();
            for (Component c : lines) l.add(StringTag.valueOf(Component.Serializer.toJson(c, r)));
            t.put("Lines", l);
            return t;
        }

        @Override
        protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            List<Component> l = new ArrayList<>();
            for (var x : t.getList("Lines", net.minecraft.nbt.Tag.TAG_STRING)) if (Component.Serializer.fromJson(x.getAsString(), r) instanceof Component c) l.add(c);
            lines = l;
        }

        @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new Sign(p, s); }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public PipelineTerminalBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.block(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    /** The pipeline side points at a pipe or pump if there is one next to it, otherwise away from you. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (Pipelines.isPipe(c.getLevel().getBlockState(c.getClickedPos().relative(d)).getBlock())) return s.setValue(FACING, d);
        // Beside a tank, a machine or an ordinary pipe the line starts away from that, wherever the player stands.
        for (Direction d : Direction.Plane.HORIZONTAL) if (open(c, d) && supply(c.getLevel(), c.getClickedPos().relative(d.getOpposite()), d)) return s.setValue(FACING, d);
        // Put onto the side of a tank it looks away from it, on the ground the way the player looks, and never into a wall if the other way is open.
        Direction way = c.getClickedFace().getAxis().isHorizontal() ? c.getClickedFace() : c.getHorizontalDirection();
        if (!open(c, way) && open(c, way.getOpposite())) way = way.getOpposite();
        return s.setValue(FACING, way);
    }

    private static boolean supply(Level level, BlockPos p, Direction side) {
        return level.isLoaded(p) && (com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, p) != null || dev.trey.tfmgpetro.unit.BigPipeBlock.is(level.getBlockState(p))
                || level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, p, side) != null);
    }

    private static boolean open(BlockPlaceContext c, Direction d) { return c.getLevel().getBlockState(c.getClickedPos().relative(d)).canBeReplaced(); }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!(level instanceof ServerLevel server) || old.is(this)) return;
        PipelineData.of(server).addTerminal(pos);
        PipelineData.of(server).hold(pos, level.hasNeighborSignal(pos));
    }

    /** A redstone signal at either end stops the line. */
    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (level instanceof ServerLevel server) PipelineData.of(server).hold(pos, level.hasNeighborSignal(pos));
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level instanceof ServerLevel server && !next.is(this)) PipelineData.of(server).removeTerminal(server, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (Dyeable.dyeOne(stack, s, level, pos, player)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        // The report is for an empty hand. Otherwise it would swallow the click of a pipe, pump or wrench.
        return stack.isEmpty() ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            PipelineData.of(server).lookForBooster(server, pos);
            report(server, pos).forEach(player::sendSystemMessage);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Turns the whole line round, so the other end sends; a terminal nothing is bolted to turns a quarter. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos pos = c.getClickedPos();
        PipelineData data = PipelineData.of(level);
        data.settle(level);
        PipelineData.Line l = data.line(pos);
        Block front = level.getBlockState(pos.relative(s.getValue(FACING))).getBlock();
        if (l != null && l.whole) reverseLine(level, data, l, c.getPlayer());
        else if (l == null && !Pipelines.isPipe(front)) {
            level.setBlock(pos, s.setValue(FACING, s.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            IWrenchable.playRotateSound(level, pos);
        } else LineEnd.say(level, c.getPlayer(), "unfinished");
        return InteractionResult.SUCCESS;
    }

    public static void reverseFromPump(ServerLevel level, BlockPos core, @Nullable Player player) {
        PipelineData data = PipelineData.of(level);
        data.settle(level);
        PipelineData.Line l = data.lineOfPump(core);
        if (l != null) {
            reverseLine(level, data, l, player);
            return;
        }
        BigPumpBlock.reverse(level, core);
        data.settle(level);
        IWrenchable.playRotateSound(level, core);
    }

    private static void reverseLine(ServerLevel level, PipelineData data, PipelineData.Line l, @Nullable Player player) {
        if (data.isTap(l.start)) { // nothing can be pushed back through a tap
            LineEnd.say(level, player, "tap_way");
            return;
        }
        if (l.pumps.isEmpty()) {
            for (long t : new long[]{l.start, l.end}) if (level.isLoaded(BlockPos.of(t))) data.lookForBooster(level, BlockPos.of(t));
            if (data.pushed(l.start) && !data.pushed(l.end)) { // the pump that pushes into it decides
                LineEnd.say(level, player, "follows_pump");
                return;
            }
            data.turn(level, l);
        } else for (long p : l.pumps) BigPumpBlock.reverse(level, BlockPos.of(p)); // loads the few chunks they are in
        data.settle(level);
        if (player == null) return;
        BlockPos to = BlockPos.of(l.start);
        IWrenchable.playRotateSound(level, player.blockPosition());
        player.displayClientMessage(line("reversed", to.getX(), to.getY(), to.getZ()).withStyle(ChatFormatting.GOLD), true);
    }

    /** Added to the open end of a line when you click one. */
    public static class TerminalItem extends net.minecraft.world.item.BlockItem {
        public TerminalItem(Block block, Properties p) { super(block, p); }

        @Override
        public InteractionResult place(BlockPlaceContext c) {
            if (!LineEnd.wants(c)) return super.place(c);
            if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            LineEnd end = LineEnd.find(level, c);
            boolean swap = end == null && (end = LineEnd.last(level, c)) != null;
            if (end == null || end.ahead().getAxis().isVertical() || !level.mayInteract(c.getPlayer(), end.next())
                    || net.neoforged.neoforge.event.EventHooks.onBlockPlace(c.getPlayer(), net.neoforged.neoforge.common.util.BlockSnapshot.create(level.dimension(), level, end.next()), end.ahead())) {
                LineEnd.sayBlocked(level, c.getPlayer(), c);
                return InteractionResult.FAIL;
            }
            if (swap) { level.removeBlock(end.next(), false); if (!c.getPlayer().isCreative()) c.getPlayer().getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(Pipelines.PIPE.get())); }
            level.setBlock(end.next(), getBlock().defaultBlockState().setValue(FACING, end.ahead().getOpposite()), Block.UPDATE_ALL);
            level.playSound(null, end.next(), net.minecraft.sounds.SoundEvents.NETHERITE_BLOCK_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.8F);
            c.getItemInHand().consume(1, c.getPlayer());
            return InteractionResult.CONSUME;
        }
    }

    /** For lamps and the control room: null if there is no line here. */
    @Nullable
    public static Boolean runs(ServerLevel level, BlockPos terminal) {
        PipelineData.Line l = PipelineData.of(level).line(terminal);
        return l == null ? null : PipelineData.of(level).flow(level, l) > 0;
    }

    /** For the control room: mB per tick, what the pumps allow, whether it may run. Works without the chunk. */
    public static double[] remoteRead(ServerLevel level, BlockPos terminal) {
        PipelineData data = PipelineData.of(level);
        PipelineData.Line l = data.line(terminal);
        int most = l == null ? 0 : data.flow(level, l);
        return new double[]{most == 0 ? 0 : l.moved / (double) PipelineData.PERIOD, most, data.isStopped(terminal) ? 0 : 1};
    }

    /** Seconds from one end to the other. */
    public static double remoteTravel(ServerLevel level, BlockPos terminal) {
        PipelineData.Line l = PipelineData.of(level).line(terminal);
        return l == null ? 0 : l.length / dev.trey.tfmgpetro.Config.pipelineSpeed();
    }

    /** What is in the line, cut into pieces from start to end: fluids, empty where there is nothing. */
    public static List<String> remoteContents(ServerLevel level, BlockPos terminal, int pieces) {
        PipelineData data = PipelineData.of(level);
        PipelineData.Line l = data.line(terminal);
        return l == null ? List.of() : l.contents(data.clock, pieces);
    }

    /** Whether nothing comes to a pump that is part of a line, null if it is not. */
    @Nullable
    public static Boolean remoteDry(ServerLevel level, BlockPos pump) {
        PipelineData.Line l = PipelineData.of(level).lineOfPump(pump);
        return l == null ? null : l.moved == 0 && l.atStart == 0;
    }

    /** For the control room: whether the booster pump of a line fails it. As it was last seen, if its chunk is not loaded. */
    public static boolean remoteBoosterDry(ServerLevel level, BlockPos terminal) {
        PipelineData data = PipelineData.of(level);
        PipelineData.Line l = data.line(terminal);
        if (l == null || !l.whole) return false;
        Booster.State s = (l.pumps.isEmpty() ? data.feed(l) : data.booster(BlockPos.of(l.start))).state();
        return s != Booster.State.OK && s != Booster.State.FED && (s != Booster.State.TANK || l.pumps.isEmpty());
    }

    public static void remoteStop(ServerLevel level, BlockPos terminal, boolean stop) { PipelineData.of(level).stop(terminal, stop); }

    /** 1 kept loaded, 0 not, -1 no line. */
    public static int remoteKept(ServerLevel level, BlockPos terminal) {
        PipelineData.Line l = PipelineData.of(level).line(terminal);
        return l == null || !l.whole ? -1 : l.kept.isEmpty() ? 0 : 1;
    }

    public static void remoteKeep(ServerLevel level, BlockPos terminal) {
        PipelineData.Line l = PipelineData.of(level).line(terminal);
        if (l != null && l.whole) PipelineData.of(level).toggleKeep(level, l);
    }

    static List<Component> report(ServerLevel level, BlockPos pos) {
        List<Component> out = new ArrayList<>();
        PipelineData data = PipelineData.of(level);
        PipelineData.Line l = data.line(pos);
        if (l == null || !l.whole) {
            data.findTerminal(pos);
            PipelineData.repairLine(level, pos, level.getBlockState(pos).getValue(FACING));
            data.settle(level);
            l = data.line(pos);
        }
        if (l == null) {
            List<BlockPos> pumps = data.pumpsToOtherEnd(pos);
            if (pumps != null) {
                // Joined up, but the pumps do not agree, or there are none.
                out.add((pumps.isEmpty() ? noSupply() : line("disagree")).withStyle(ChatFormatting.YELLOW));
                for (BlockPos p : pumps) out.add(line("backwards", p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.GRAY));
                return out;
            }
            out.add(line("none").withStyle(ChatFormatting.YELLOW));
            out.add(line("none_how").withStyle(ChatFormatting.GRAY));
            return out;
        }
        data.support(level, l);
        boolean start = l.start == pos.asLong();
        BlockPos other = BlockPos.of(start ? l.end : l.start);
        out.add(line(start ? "sends" : "receives", l.length, other.getX(), other.getY(), other.getZ()).withStyle(ChatFormatting.GOLD));
        int flow = PipelineData.of(level).flow(level, l);
        if (!l.whole) out.add(line("broken").withStyle(ChatFormatting.RED));
        else if (data.isStopped(l)) out.add(Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED));
        else if (data.isHeld(l)) out.add(line("held").withStyle(ChatFormatting.YELLOW));
        else if (flow > 0) { if (!dry(data, l)) out.add(line("flow", l.moved / PipelineData.PERIOD, flow).withStyle(ChatFormatting.GREEN)); }
        else if (!l.pumps.isEmpty()) out.add(line("stopped").withStyle(ChatFormatting.RED));
        if (data.slower(level, l) > 0) out.add(line("slower", data.slower(level, l)).withStyle(ChatFormatting.YELLOW));
        if (l.whole && start) out.addAll(booster(data, l, flow));
        if (l.whole && Config.pipelineLosses() && flow > 0 && data.flowWithOneMore(level, l) > flow) out.add(line("one_more", data.flowWithOneMore(level, l)).withStyle(ChatFormatting.GRAY));
        out.add(line("oil", l.empty() ? Component.translatable("tfmgpetro.large_tank.empty") : l.fluid.getHoverName(), l.inPipe() / 1000, l.capacity() / 1000,
                l.length / Config.pipelineSpeed()).withStyle(ChatFormatting.GRAY));
        if (l.mixed) out.add(line("mixed").withStyle(ChatFormatting.GRAY));
        if (start) out.add(line(l.kept.isEmpty() ? "asleep" : "awake", l.kept.size()).withStyle(ChatFormatting.GRAY));
        return out;
    }

    /** Says so if nothing supplies the line, or what the pump brings. */
    private static List<Component> booster(PipelineData data, PipelineData.Line l, int flow) {
        Booster b = l.pumps.isEmpty() ? data.feed(l) : data.booster(BlockPos.of(l.start));
        return switch (b.state()) {
            case FED -> List.of();
            case TANK -> l.pumps.isEmpty() ? List.of(line("no_pump").withStyle(ChatFormatting.RED), line("no_pump2").withStyle(ChatFormatting.GRAY)) : List.of();
            case NONE, FAR, HIGH -> List.of(noSupply().withStyle(ChatFormatting.RED));
            case STILL -> List.of(line("booster_still").withStyle(ChatFormatting.RED));
            case OK -> flow <= 0 ? List.of() : l.pumps.isEmpty() ? List.of(line("booster", b.rate()).withStyle(ChatFormatting.GRAY)) : List.of(line("booster", b.rate()).withStyle(ChatFormatting.GRAY), line(b.rate() < flow ? "booster_holds" : "line_holds").withStyle(ChatFormatting.GRAY));
        };
    }

    /** Nothing in it and nothing to fill it: the one line that says so is all there is to say. */
    private static boolean dry(PipelineData data, PipelineData.Line l) { return l.empty() && (l.pumps.isEmpty() ? data.feed(l) : data.booster(BlockPos.of(l.start))).state() == Booster.State.NONE; }

    private static MutableComponent noSupply() { return line("no_supply", Config.pipelineInputRange()); }

    /** For goggles: at most about 45 letters a line. */
    static List<Component> brief(ServerLevel level, BlockPos pos) {
        PipelineData data = PipelineData.of(level);
        PipelineData.Line l = data.line(pos);
        if (l == null) return List.of(line("none").withStyle(ChatFormatting.YELLOW));
        boolean start = l.start == pos.asLong();
        int flow = data.flow(level, l);
        List<Component> out = new ArrayList<>();
        if (!l.whole) out.add(line("brief_broken").withStyle(ChatFormatting.RED));
        else if (data.isStopped(l)) out.add(Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED));
        else if (data.isHeld(l)) out.add(line("brief_held").withStyle(ChatFormatting.YELLOW));
        else if (flow == 0) { if (!l.pumps.isEmpty()) out.add(line("brief_stopped").withStyle(ChatFormatting.RED)); }
        else if (!dry(data, l)) {
            out.add(line(start ? "brief_sends" : "brief_receives", l.moved / PipelineData.PERIOD).withStyle(ChatFormatting.GREEN));
            out.add(line("brief_most", flow, l.length).withStyle(ChatFormatting.GRAY));
            if (data.slower(level, l) > 0) out.add(line("slower", data.slower(level, l)).withStyle(ChatFormatting.YELLOW));
            if (Config.pipelineLosses() && data.flowWithOneMore(level, l) > flow) out.add(line("one_more", data.flowWithOneMore(level, l)).withStyle(ChatFormatting.GRAY));
        }
        if (start && l.whole) out.addAll(booster(data, l, flow));
        return out;
    }

    private static MutableComponent line(String key, Object... args) { return Component.translatable("tfmgpetro.pipeline." + key, args); }
}
