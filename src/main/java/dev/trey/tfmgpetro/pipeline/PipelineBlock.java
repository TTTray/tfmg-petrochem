package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Big-bore pipe. No block entity, no ticking, no fluid: it only tells {@link PipelineData} where it is. */
public class PipelineBlock extends Block implements IWrenchable {
    /** Stands on a saddle. Every fourth pipe that has ground under it does. */
    public static final BooleanProperty SUPPORT = BooleanProperty.create("support");
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    static {
        for (int i = 0; i < 64; i++) {
            VoxelShape s = box(1.5, 1.5, 1.5, 14.5, 14.5, 14.5);
            for (Direction d : Direction.values()) if ((i & 1 << d.ordinal()) != 0) s = Shapes.or(s, box(
                    d == Direction.WEST ? 0 : 1.5, d == Direction.DOWN ? 0 : 1.5, d == Direction.NORTH ? 0 : 1.5,
                    d == Direction.EAST ? 16 : 14.5, d == Direction.UP ? 16 : 14.5, d == Direction.SOUTH ? 16 : 14.5));
            SHAPES[i] = s;
        }
    }

    public PipelineBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(Dyeable.COLOR, 0).setValue(SUPPORT, false);
        for (BooleanProperty side : PipeBlock.PROPERTY_BY_DIRECTION.values()) s = s.setValue(side, false);
        registerDefaultState(s);
    }

    /** Which side a pipe about to be placed belongs to. */
    static final Map<Long, Direction> PUT_AGAINST = new HashMap<>();

    static BooleanProperty side(Direction d) { return PipeBlock.PROPERTY_BY_DIRECTION.get(d); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Dyeable.COLOR, SUPPORT, PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.UP, PipeBlock.DOWN);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        int i = 0;
        for (Direction d : Direction.values()) if (s.getValue(side(d))) i |= 1 << d.ordinal();
        return SHAPES[i];
    }

    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState from = c.getLevel().getBlockState(c.getClickedPos().relative(c.getClickedFace().getOpposite()));
        return from.is(this) ? defaultBlockState().setValue(Dyeable.COLOR, from.getValue(Dyeable.COLOR)) : defaultBlockState();
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!(level instanceof ServerLevel server) || old.is(this)) return;
        PipelineData.of(server).add(pos);
        connect(server, pos, PUT_AGAINST.remove(pos.asLong()));
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (!(level instanceof ServerLevel server) || next.is(this)) return;
        PipelineData.of(server).remove(pos);
        for (Direction d : Direction.values()) if (s.getValue(side(d))) refresh(server, pos.relative(d));
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (level instanceof ServerLevel server && (Pipelines.isEnd(block) || Pipelines.isEnd(level.getBlockState(from).getBlock()))) refresh(server, pos);
    }

    /** Joins the pipe to the one it was put against and to one straight ahead of it; to any free end if it stands alone. */
    static void connect(ServerLevel level, BlockPos pos, @Nullable Direction back) {
        PipelineData data = PipelineData.of(level);
        List<Direction> order = new ArrayList<>(back == null ? List.of() : List.of(back, back.getOpposite()));
        if (back == null || !data.canJoin(pos.relative(back)) && !data.joined(pos, pos.relative(back))) for (Direction d : Direction.values()) if (!order.contains(d)) order.add(d);
        for (Direction d : order) if (data.join(pos, pos.relative(d))) refresh(level, pos.relative(d));
        refresh(level, pos);
    }

    /** Looks what an end is bolted to and draws the pipe to match. */
    static void refresh(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!(s.getBlock() instanceof PipelineBlock)) return;
        PipelineData data = PipelineData.of(level);
        BlockState next = s;
        int links = 0;
        for (Direction d : Direction.values()) {
            boolean on = data.joined(pos, pos.relative(d));
            if (on) links++;
            next = next.setValue(side(d), on);
        }
        List<PipelineData.Joint> joints = new ArrayList<>();
        for (Direction d : Direction.values()) {
            if (links + joints.size() >= 2) break;
            if (next.getValue(side(d))) continue;
            PipelineData.Joint j = Pipelines.jointAt(level, pos.relative(d), d);
            if (j.kind() == 0) continue;
            joints.add(j);
            next = next.setValue(side(d), true);
        }
        if (links < 2) data.joints(pos, joints);
        boolean flat = next.getValue(PipeBlock.NORTH) && next.getValue(PipeBlock.SOUTH) || next.getValue(PipeBlock.EAST) && next.getValue(PipeBlock.WEST);
        next = next.setValue(SUPPORT, flat && Math.floorMod(pos.getX() + pos.getZ(), 4) == 0 && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP));
        if (next != s) level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dye(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Takes back a stretch: up to 32 pipes from here to the open end, or a clump of loose ones. */
    @Override
    public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel level) || c.getPlayer() == null) return InteractionResult.SUCCESS;
        int n = 0;
        for (BlockPos p : PipelineData.of(level).stretch(c.getClickedPos(), 32)) {
            BlockState at = level.getBlockState(p);
            if (!(at.getBlock() instanceof PipelineBlock) || !level.mayInteract(c.getPlayer(), p)) continue;
            if (net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, p, at, c.getPlayer())).isCanceled()) continue;
            level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            n++;
        }
        for (; !c.getPlayer().isCreative() && n > 0; n -= 64) c.getPlayer().getInventory().placeItemBackInInventory(new ItemStack(this, Math.min(64, n)));
        IWrenchable.playRemoveSound(level, c.getClickedPos());
        return InteractionResult.SUCCESS;
    }

    /** Connects or disconnects the pipe next to the clicked side. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos a = c.getClickedPos();
        var at = c.getClickLocation().subtract(a.getCenter());
        PipelineData data = PipelineData.of(level);
        // The face you hit, or the end of the pipe you hit near.
        for (Direction d : new Direction[]{c.getClickedFace(), Direction.getNearest(at.x, at.y, at.z)}) {
            BlockPos b = a.relative(d);
            if (!data.isPipe(b)) continue;
            if (data.joined(a, b)) data.separate(a, b);
            else if (!data.join(a, b)) continue;
            refresh(level, a);
            refresh(level, b);
            IWrenchable.playRotateSound(level, a);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.SUCCESS;
    }
}
