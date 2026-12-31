package dev.trey.tfmgpetro.pump;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import dev.trey.tfmgpetro.pipeline.LineEnd;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/** Needs 3 x 3 blocks of room, 2 high. Clicked against a wall it moves out by one so it fits. */
public class BigPumpItem extends BlockItem {
    private final PumpKind kind;

    public BigPumpItem(PumpKind kind, Block block, Properties p) {
        super(block, p);
        this.kind = kind;
    }

    /** Whether a pipe ends right at its front or back there. */
    private boolean meets(Level level, BlockPos at, Direction flow) {
        for (Direction d : new Direction[]{flow, flow.getOpposite()}) {
            BlockPos q = at.relative(d, kind.front + 1);
            if (level.getBlockState(q).getBlock() instanceof dev.trey.tfmgpetro.unit.BigPipeBlock || dev.trey.tfmgpetro.pipeline.Pipelines.isPipe(level.getBlockState(q).getBlock()) || com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, q) != null) return true;
        }
        return false;
    }

    private static boolean piped(Level level, BlockPos q) {
        net.minecraft.world.level.block.state.BlockState s = level.getBlockState(q);
        return s.getBlock() instanceof dev.trey.tfmgpetro.unit.BigPipeBlock || dev.trey.tfmgpetro.pipeline.Pipelines.isPipe(s.getBlock());
    }

    private static BlockPlaceContext turned(BlockPlaceContext c, BlockPos at, Direction flow) {
        return new BlockPlaceContext(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new net.minecraft.world.phys.BlockHitResult(at.getCenter(), Direction.UP, at, false)) {
            @Override public Direction getHorizontalDirection() { return flow; }
        };
    }

    private boolean fits(Level level, BlockPlaceContext c, BlockPos at, Direction flow) {
        for (BigPumpPartBlock.Spot spot : kind.spots) {
            BlockPos p = spot.at(at, flow);
            if (!level.getBlockState(p).canBeReplaced() || level.isOutsideBuildHeight(p) || c.getPlayer() != null && !level.mayInteract(c.getPlayer(), p)) return false;
        }
        return true;
    }

    private Component room() { return Component.translatable("tfmgpetro.big_pump.room", 2 * kind.side + 1, 2 * kind.front + 1, kind.height).withStyle(ChatFormatting.YELLOW); }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        if (kind.pipeline() > 0 && LineEnd.wants(c)) {
            if (!(c.getLevel() instanceof ServerLevel server)) return InteractionResult.SUCCESS;
            LineEnd end = LineEnd.find(server, c);
            if (end == null || end.ahead().getAxis().isVertical()) {
                LineEnd.sayBlocked(server, c.getPlayer(), c);
                return InteractionResult.FAIL;
            }
            return placeAt(server, c, end.next().relative(end.ahead(), kind.front), end.ahead());
        }
        Direction side = c.getClickedFace();
        if (side.getAxis().isHorizontal() && !c.replacingClickedOnBlock()) c = BlockPlaceContext.at(c, c.getClickedPos().relative(side, side.getAxis() == c.getHorizontalDirection().getAxis() ? kind.front : kind.side), side);
        else if (side == Direction.DOWN) c = BlockPlaceContext.at(c, c.getClickedPos().below(kind.height - 1), side);
        Level level = c.getLevel();
        Direction flow = c.getHorizontalDirection();
        if (!fits(level, c, c.getClickedPos(), flow)) { // a block or two beside the gap somebody has left for it: it slides in
            BlockPos at = c.getClickedPos();
            Direction right = flow.getClockWise();
            search:
            for (int b : new int[]{0, 1, -1, 2, -2}) for (int a : new int[]{0, 1, -1, 2, -2}) { // rather along the line than sideways
                BlockPos q = at.relative(flow, a).relative(right, b);
                if (!meets(level, q, flow) || !fits(level, c, q, flow)) continue;
                c = BlockPlaceContext.at(c, q, Direction.UP);
                break search;
            }
        }
        if (kind != PumpKind.UTILITY && !meets(level, c.getClickedPos(), flow)) { // a line runs across: into that line, whichever way somebody happens to look
            BlockPos at = c.getClickedPos();
            Direction look = flow;
            across:
            for (int a : new int[]{0, 1, -1}) for (int b : new int[]{0, 1, -1, 2, -2}) for (Direction d : new Direction[]{look.getClockWise(), look.getCounterClockWise()}) {
                BlockPos q = at.relative(look, a).relative(d, b);
                if (!piped(level, q.relative(d, -kind.front - 1)) || !fits(level, c, q, d)) continue;
                c = turned(c, q, d);
                flow = d;
                break across;
            }
        }
        List<BlockSnapshot> before = new ArrayList<>();
        for (BigPumpPartBlock.Spot spot : kind.spots) {
            BlockPos p = spot.at(c.getClickedPos(), flow);
            if (!level.getBlockState(p).canBeReplaced() || level.isOutsideBuildHeight(p) || c.getPlayer() != null && !level.mayInteract(c.getPlayer(), p)) {
                if (level.isClientSide && c.getPlayer() != null)
                    c.getPlayer().displayClientMessage(room(), true);
                return InteractionResult.FAIL;
            }
            before.add(BlockSnapshot.create(level.dimension(), level, p));
        }
        if (!level.isClientSide && c.getPlayer() != null && !before.isEmpty() && EventHooks.onMultiBlockPlace(c.getPlayer(), before, side)) return InteractionResult.FAIL;
        return super.place(c);
    }

    /** At the end of a pipeline, pumping away from it. */
    private InteractionResult placeAt(ServerLevel level, BlockPlaceContext c, BlockPos core, Direction flow) {
        Player player = c.getPlayer();
        List<BlockSnapshot> before = new ArrayList<>(List.of(BlockSnapshot.create(level.dimension(), level, core)));
        boolean room = level.getBlockState(core).canBeReplaced() && level.mayInteract(player, core);
        for (BigPumpPartBlock.Spot spot : kind.spots) {
            BlockPos p = spot.at(core, flow);
            room &= level.getBlockState(p).canBeReplaced() && !level.isOutsideBuildHeight(p) && level.mayInteract(player, p);
            before.add(BlockSnapshot.create(level.dimension(), level, p));
        }
        if (!room) {
            player.displayClientMessage(room(), true);
            return InteractionResult.FAIL;
        }
        if (EventHooks.onMultiBlockPlace(player, before, flow)) return InteractionResult.FAIL;
        level.setBlock(core, getBlock().defaultBlockState().setValue(BigPumpBlock.FACING, flow), Block.UPDATE_ALL);
        addParts(kind, level, core, flow);
        level.playSound(null, core, net.minecraft.sounds.SoundEvents.NETHERITE_BLOCK_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.7F);
        c.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext c, BlockState state) {
        if (!super.placeBlock(c, state)) return false;
        if (!c.getLevel().isClientSide) addParts(kind, c.getLevel(), c.getClickedPos(), state.getValue(BigPumpBlock.FACING));
        return true;
    }

    static void addParts(PumpKind kind, Level level, BlockPos core, Direction flow) {
        for (BigPumpPartBlock.Spot spot : kind.spots) {
            Block block = kind.nozzle(spot) ? BigPumps.of(kind).nozzle().get() : kind.shaft(spot) ? BigPumps.of(kind).shaft().get() : BigPumps.of(kind).part().get();
            level.setBlock(spot.at(core, flow), block.defaultBlockState().setValue(BigPumpPartBlock.FACING, flow).setValue(BigPumpPartBlock.PART, kind.index(spot)), Block.UPDATE_ALL);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int flow = kind.flow() * 128;
        lines.add(Component.translatable("tfmgpetro.big_pump.tip1", flow, (int) (kind.stress() * 256)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tfmgpetro.big_pump.tip2" + (kind.bent ? "_up" : "")).withStyle(ChatFormatting.GRAY));
        if (kind.pipeline() > 0) lines.add(Component.translatable("tfmgpetro.big_pump.tip3", kind.pipeline()).withStyle(ChatFormatting.GRAY));
        if (kind == PumpKind.FEED) lines.add(Component.translatable("tfmgpetro.big_pump.tip3_feed", flow / 180).withStyle(ChatFormatting.GRAY));
    }
}
