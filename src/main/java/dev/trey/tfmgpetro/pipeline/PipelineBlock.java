package dev.trey.tfmgpetro.pipeline;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Big-bore pipe. No ticking, no fluid: it only tells {@link PipelineData} where it is. Only one with a window has a block entity. */
public class PipelineBlock extends Block implements IWrenchable, EntityBlock {
    /** What holds the pipe up. The first two are named after the yes/no this was before 0.7.8, so old worlds load as they are. */
    public enum Support implements StringRepresentable {
        NONE("false"), GROUND("true"), GIRDER("girder"), HANGER("hanger");
        private final String name;
        Support(String name) { this.name = name; }
        @Override public String getSerializedName() { return name; }
    }

    public static final EnumProperty<Support> SUPPORT = EnumProperty.create("support", Support.class);
    /** Glass instead of steel, straight pipes only. */
    public static final BooleanProperty WINDOW = BooleanProperty.create("window");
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
        BlockState s = defaultBlockState().setValue(Dyeable.COLOR, 0).setValue(SUPPORT, Support.NONE).setValue(WINDOW, false);
        for (BooleanProperty side : PipeBlock.PROPERTY_BY_DIRECTION.values()) s = s.setValue(side, false);
        registerDefaultState(s);
    }

    /** What a pipe about to be placed belongs to; straight: one of a stretch, which only looks back and ahead. */
    record Put(Direction back, boolean straight) {}
    static final Map<Long, Put> PUT_AGAINST = new HashMap<>();

    public static BooleanProperty side(Direction d) { return PipeBlock.PROPERTY_BY_DIRECTION.get(d); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Dyeable.COLOR, SUPPORT, WINDOW, PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.UP, PipeBlock.DOWN);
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
        // On its own it lies the way you look; put against a line it carries on from there.
        boolean on = from.is(this) || Pipelines.isEnd(from.getBlock());
        Direction d = on ? c.getClickedFace() : c.getHorizontalDirection();
        BlockState s = defaultBlockState().setValue(side(d), true).setValue(side(d.getOpposite()), true);
        return from.is(this) ? s.setValue(Dyeable.COLOR, from.getValue(Dyeable.COLOR)) : s;
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel server) placed(server, pos, old);
    }

    static void placed(ServerLevel server, BlockPos pos, BlockState old) {
        if (Pipelines.isPipe(old.getBlock())) return;
        PipelineData.of(server).add(pos);
        Put put = PUT_AGAINST.remove(pos.asLong());
        connect(server, pos, put == null ? null : put.back, put != null && !put.straight);
        around(server, pos);
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (next.is(this) && s.getValue(WINDOW) && !next.getValue(WINDOW)) level.removeBlockEntity(pos);
        if (level instanceof ServerLevel server) taken(server, pos, next);
    }

    static void taken(ServerLevel server, BlockPos pos, BlockState next) {
        if (Pipelines.isPipe(next.getBlock())) return;
        PipelineData.of(server).remove(pos);
        around(server, pos);
    }

    /** An open end shows whether something it is not joined to stands in front of it. */
    private static void around(ServerLevel level, BlockPos pos) {
        for (Direction d : Direction.values()) if (level.isLoaded(pos.relative(d))) refresh(level, pos.relative(d));
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (level instanceof ServerLevel server && (Pipelines.isEnd(block) || Pipelines.isEnd(level.getBlockState(from).getBlock())
                || from.equals(pos.below()) || from.equals(pos.above()))) {
            refresh(server, pos);
            // What runs along under several pipes needs fewer clamps than a lone post: the ones before and after look again too.
            Direction.Axis a = from.getY() == pos.getY() ? null : straight(s);
            if (a != null && a.isHorizontal()) for (int i = -1; i <= 1; i += 2) if (level.isLoaded(pos.relative(a, i))) refresh(server, pos.relative(a, i));
        }
    }

    static void connect(ServerLevel level, BlockPos pos, @Nullable Direction back) { connect(level, pos, back, false); }

    /** Joins the pipe to the one it was put against and to one straight ahead of it; to any free end next to it if it stands alone or all is set. */
    static void connect(ServerLevel level, BlockPos pos, @Nullable Direction back, boolean all) {
        PipelineData data = PipelineData.of(level);
        List<Direction> order = new ArrayList<>(back == null ? List.of() : List.of(back, back.getOpposite()));
        if (all || back == null || !data.canJoin(pos.relative(back)) && !data.joined(pos, pos.relative(back))) for (Direction d : Direction.values()) if (!order.contains(d)) order.add(d);
        for (Direction d : order) if (data.join(pos, pos.relative(d))) refresh(level, pos.relative(d));
        refresh(level, pos);
    }

    /** Looks what an end is bolted to and draws the pipe to match. */
    static void refresh(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return;
        BlockState s = level.getBlockState(pos);
        boolean buried = s.getBlock() instanceof BuriedPipeBlock;
        if (!(s.getBlock() instanceof PipelineBlock) && !buried) return;
        PipelineData data = PipelineData.of(level);
        BlockState next = s;
        int links = 0;
        for (Direction d : Direction.values()) {
            boolean on = data.joined(pos, pos.relative(d));
            if (on) links++;
            if (!buried) next = next.setValue(side(d), on);
        }
        List<PipelineData.Joint> joints = new ArrayList<>();
        for (Direction d : Direction.values()) {
            if (links + joints.size() >= 2) break;
            if (data.joined(pos, pos.relative(d))) continue;
            PipelineData.Joint j = level.isLoaded(pos.relative(d)) ? Pipelines.jointAt(level, pos.relative(d), d) : data.savedJoint(pos, d);
            if (j.kind() == 0) continue;
            joints.add(j);
            if (!buried) next = next.setValue(side(d), true);
        }
        if (links < 2) data.joints(pos, joints);
        if (buried) return;
        // Free ends stay open, like Create's pipes: straight on from the one that is taken, or the way it was put down.
        Direction.Axis lies = straight(s);
        for (Direction d : Direction.values()) {
            boolean open = links + joints.size() == 1 ? next.getValue(side(d.getOpposite())) && !next.getValue(side(d))
                    : links + joints.size() == 0 && d.getAxis() == (lies == null ? Direction.Axis.Z : lies);
            if (!open || !level.isLoaded(pos.relative(d))) continue;
            Block there = level.getBlockState(pos.relative(d)).getBlock();
            if (!Pipelines.isPipe(there) && !Pipelines.isEnd(there)) next = next.setValue(side(d), true);
            if (links + joints.size() == 1) break;
        }
        Direction along = next.getValue(PipeBlock.NORTH) && next.getValue(PipeBlock.SOUTH) ? Direction.SOUTH
                : next.getValue(PipeBlock.EAST) && next.getValue(PipeBlock.WEST) ? Direction.EAST : null;
        boolean bend = along == null && links + joints.size() == 2 && !next.getValue(PipeBlock.UP) && !next.getValue(PipeBlock.DOWN);
        next = next.setValue(SUPPORT, along != null ? support(level, pos, along) : bend && hold(level, pos.below(), Direction.UP) != Hold.NOTHING ? Support.GROUND : Support.NONE);
        if (straight(next) == null) next = next.setValue(WINDOW, false);
        if (next != s) level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** The way a pipe with both ends taken runs, null for bends and open ends. */
    @Nullable
    public static Direction.Axis straight(BlockState s) {
        for (Direction.Axis a : Direction.Axis.values())
            if (s.getValue(side(Direction.get(Direction.AxisDirection.POSITIVE, a))) && s.getValue(side(Direction.get(Direction.AxisDirection.NEGATIVE, a)))) return a;
        return null;
    }

    @Nullable @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState s) { return s.getValue(WINDOW) ? new PipelineWindow(pos, s) : null; }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return !(level instanceof ServerLevel server) ? null : (l, p, st, be) -> {
            if ((server.getGameTime() + p.asLong()) % 20 == 0 && be instanceof PipelineWindow w) w.look(server);
        };
    }

    /** From below if it can be, otherwise from above. A lone post or a crossing girder always holds the pipe, a surface that runs along with it every fourth block. */
    private static Support support(ServerLevel level, BlockPos pos, Direction along) {
        for (Direction d : new Direction[]{Direction.DOWN, Direction.UP}) {
            BlockPos at = pos.relative(d);
            Hold h = hold(level, at, d.getOpposite());
            if (h == Hold.NOTHING) continue;
            boolean runsAlong = h == Hold.SOLID || hold(level, at.relative(along), d.getOpposite()) != Hold.NOTHING && hold(level, at.relative(along, -1), d.getOpposite()) != Hold.NOTHING;
            if (runsAlong && Math.floorMod(pos.getX() + pos.getZ(), 4) != 0) return Support.NONE;
            return d == Direction.UP ? Support.HANGER : h == Hold.SOLID ? Support.GROUND : Support.GIRDER;
        }
        return Support.NONE;
    }

    private enum Hold { NOTHING, THIN, SOLID }

    /** What a clamp finds there: a full face, or a girder, post or frame that comes within two pixels of it. */
    private static Hold hold(ServerLevel level, BlockPos at, Direction face) {
        if (!level.isLoaded(at)) return Hold.NOTHING;
        BlockState s = level.getBlockState(at);
        if (s.isAir() || s.getBlock() instanceof PipelineBlock || Pipelines.isEnd(s.getBlock()) || s.is(BlockTags.LEAVES)) return Hold.NOTHING;
        if (s.isFaceSturdy(level, at, face)) return s.getShape(level, at).equals(Shapes.block()) || Block.isShapeFullBlock(s.getShape(level, at)) ? Hold.SOLID : Hold.THIN;
        if (s.getCollisionShape(level, at).isEmpty()) return Hold.NOTHING;
        VoxelShape shape = s.getShape(level, at);
        boolean near = face == Direction.UP ? shape.max(Direction.Axis.Y, 0.5, 0.5) >= 0.87 : shape.min(Direction.Axis.Y, 0.5, 0.5) <= 0.13;
        return near ? Hold.THIN : Hold.NOTHING;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.isSecondaryUseActive() && player.mayBuild() && BuriedPipeBlock.Cover.of(stack) != null) {
            if (level instanceof ServerLevel server) BuriedPipeBlock.bury(server, pos, stack, player);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return dyeSection(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** One dye does everything up to the next pump or terminal, whatever colour it was. Out of sight it follows when its chunk loads. */
    private static boolean dyeSection(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player) {
        boolean clean = stack.is(net.minecraft.world.item.Items.WET_SPONGE);
        var dye = clean ? null : net.minecraft.world.item.DyeColor.getColor(stack);
        if (!clean && dye == null || !player.mayBuild()) return false;
        if (!(level instanceof ServerLevel server)) return true;
        if (!PipelineData.of(server).paint(server, pos, clean ? 0 : dye.getId() + 1)) return true;
        if (!clean) stack.consume(1, player);
        level.playSound(null, pos, clean ? net.minecraft.sounds.SoundEvents.SPONGE_ABSORB : net.minecraft.sounds.SoundEvents.DYE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
        return true;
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

    /** In the middle of a straight pipe: window on or off. Near an end: connects or disconnects the pipe next to it. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos a = c.getClickedPos();
        var at = c.getClickLocation().subtract(a.getCenter());
        Direction.Axis run = straight(s);
        if (run != null && Math.abs(at.get(run)) < 0.3) {
            BlockState next = s.cycle(WINDOW);
            level.setBlock(a, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (level.getBlockEntity(a) instanceof PipelineWindow w) w.look(level);
            IWrenchable.playRotateSound(level, a);
            return InteractionResult.SUCCESS;
        }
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
