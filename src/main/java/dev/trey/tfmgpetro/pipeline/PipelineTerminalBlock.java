package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.Config;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Either end of a pipeline. The pumps decide which end sends. The sending end takes from tanks that touch it, the
 * receiving end fills them; Create pipes can be connected too. Right-click to read the line's state.
 */
public class PipelineTerminalBlock extends Block implements IWrenchable {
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
            if (c.getLevel().getBlockState(c.getClickedPos().relative(d)).getBlock() instanceof PipelineBlock) return s.setValue(FACING, d);
        return s.setValue(FACING, c.getHorizontalDirection());
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel server && !old.is(this)) PipelineData.of(server).addTerminal(pos);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level instanceof ServerLevel server && !next.is(this)) PipelineData.of(server).removeTerminal(server, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) report(server, pos).forEach(player::sendSystemMessage);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static List<Component> report(ServerLevel level, BlockPos pos) {
        List<Component> out = new ArrayList<>();
        PipelineData.Line l = PipelineData.of(level).line(pos);
        if (l == null) {
            out.add(line("none").withStyle(ChatFormatting.YELLOW));
            out.add(line("none_how").withStyle(ChatFormatting.GRAY));
            return out;
        }
        boolean start = l.start == pos.asLong();
        BlockPos other = BlockPos.of(start ? l.end : l.start);
        out.add(line(start ? "sends" : "receives", l.length, other.getX(), other.getY(), other.getZ()).withStyle(ChatFormatting.GOLD));
        int flow = PipelineData.of(level).flow(level, l);
        if (!l.whole) out.add(line("broken").withStyle(ChatFormatting.RED));
        else if (l.pumps.size() < l.pumpsNeeded()) out.add(line("pumps", l.pumps.size(), l.pumpsNeeded(), Config.pipelineBlocksPerPump()).withStyle(ChatFormatting.RED));
        else if (flow == 0) out.add(line("stopped").withStyle(ChatFormatting.RED));
        else out.add(line("flow", l.moved / PipelineData.PERIOD, flow).withStyle(ChatFormatting.GREEN));
        out.add(line("oil", l.empty() ? Component.translatable("tfmgpetro.large_tank.empty") : l.fluid.getHoverName(), l.inPipe() / 1000, l.capacity() / 1000,
                l.length / Config.pipelineSpeed()).withStyle(ChatFormatting.GRAY));
        if (start) out.add(line(l.kept.isEmpty() ? "asleep" : "awake", l.kept.size()).withStyle(ChatFormatting.GRAY));
        return out;
    }

    private static MutableComponent line(String key, Object... args) { return Component.translatable("tfmgpetro.pipeline." + key, args); }
}
