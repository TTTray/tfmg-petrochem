package dev.trey.tfmgpetro.power;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** A steel tower for power lines. Every part draws its own piece; the foot is the plug. */
public class PylonBlock extends Block implements EntityBlock, IWrenchable, IProxyHoveringInformation, dev.trey.tfmgpetro.duct.DuctBlock.Plugged, Strung {
    public static final int TOP = 13;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, TOP);
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 16, 15), OPEN = box(1, 8, 1, 15, 16, 15), // so that one can reach the terminals under it
           
            FOOT_X = net.minecraft.world.phys.shapes.Shapes.or(box(1.5, 0, 2.5, 14.5, 14.2, 13.5), box(3.2, 14.2, 6.6, 6, 16, 9.4), box(10, 14.2, 6.6, 12.8, 16, 9.4)), FOOT_Z = net.minecraft.world.phys.shapes.Shapes.or(box(2.5, 0, 1.5, 13.5, 14.2, 14.5), box(6.6, 14.2, 3.2, 9.4, 16, 6), box(6.6, 14.2, 10, 9.4, 16, 12.8));

    public PylonBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(PART, 0).setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    public static BlockPos foot(BlockState s, BlockPos p) { return p.below(s.getValue(PART)); }
    /** Whether the arms go along x; the wires go the way it faces. */
    public static boolean alongX(BlockState s) { return s.getValue(FACING).getAxis() == Direction.Axis.Z; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART, FACING, Dyeable.COLOR); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(PART) == 1 ? OPEN : s.getValue(PART) == 0 && Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.pylon(alongX(s) ? FOOT_X : FOOT_Z, s) : getCollisionShape(s, l, p, c); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(PART) != 0 ? SHAPE : alongX(s) ? FOOT_X : FOOT_Z; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override public BlockPos getInformationSource(Level level, BlockPos p, BlockState s) { return foot(s, p); }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PART) == 0 ? Power.PYLON_ENTITY.get().create(p, s) : null; }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide && !Wires.ON ? null : (l, p, st, be) -> { if (be instanceof PylonBlockEntity x) x.tick(); };
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        for (int i = 1; i <= TOP; i++) {
            BlockPos p = c.getClickedPos().above(i);
            if (c.getLevel().isInWorldBounds(p) && c.getLevel().getBlockState(p).canBeReplaced(c)) continue;
            if (c.getPlayer() != null && c.getLevel().isClientSide) c.getPlayer().displayClientMessage(Component.translatable("tfmgpetro.post.room", TOP + 1).withStyle(ChatFormatting.YELLOW), true);
            return null;
        }
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        for (int i = 1; i <= TOP; i++) level.setBlock(p.above(i), s.setValue(PART, i), UPDATE_ALL);
        if (!(level instanceof ServerLevel l)) return;
        Grid.of(l).add(p, alongX(s));
        for (Direction d : Direction.values()) if (d != Direction.UP) dev.trey.tfmgpetro.duct.DuctBlock.greet(l, p.relative(d), d.getOpposite());
        if (by instanceof Player x) Strung.placed(l, p.immutable(), this, x);
    }

    /** A duct goes onto the box at its foot. A tray does too: it finds FE there. */
    @Override public boolean high() { return true; }
    @Override public boolean takesFe() { return true; }
    @Override public boolean fits(BlockState s, Direction side) { return s.getValue(PART) == 0 && side != Direction.UP; }

    // ---- wires, all of them in the Grid, so the other end need not be loaded
    @Override public int span() { return dev.trey.tfmgpetro.Config.lineSpan(); }
    @Override public BlockPos footOf(BlockState s, BlockPos p) { return foot(s, p); }
    @Nullable @Override public java.util.List<BlockPos> wires(Level l, BlockPos foot) {
        if (l instanceof ServerLevel w) return Grid.of(w).node(foot) == null ? null : java.util.Arrays.stream(Grid.of(w).wires(foot)).mapToObj(BlockPos::of).toList();
        if (l.getBlockEntity(foot) instanceof PylonBlockEntity b) return java.util.stream.IntStream.range(0, b.wireCount()).mapToObj(b::wireTo).toList();
        return l.isLoaded(foot) ? null : java.util.List.of(); // too far away for the client to know
    }
    @Override public void join(ServerLevel l, BlockPos a, BlockPos b) { Grid.of(l).join(l, a, b); }
    @Override public void part(ServerLevel l, BlockPos a, BlockPos b) { Grid.of(l).part(l, a, b); }
    @Nullable @Override public BlockPos nearest(ServerLevel l, BlockPos foot) { return Grid.of(l).nearest(foot, span()); }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos p, BlockPos at) {
        if (d.getAxis().isHorizontal()) return s;
        int part = s.getValue(PART), next = part + d.getStepY();
        if (next < 0 || next > TOP) return s;
        if (!other.is(this) || other.getValue(PART) != next) return Blocks.AIR.defaultBlockState();
        return s.setValue(Dyeable.COLOR, other.getValue(Dyeable.COLOR));
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) {
        if (!next.is(this) && s.getValue(PART) == 0 && level instanceof ServerLevel l) Strung.give(l, p, null, Grid.of(l).remove(l, p));
        super.onRemove(s, level, p, next, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Items.SHEARS) && player.mayBuild()) {
            if (level instanceof ServerLevel l) {
                int n = Grid.of(l).cut(l, foot(s, p));
                if (n > 0) level.playSound(null, p, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
                if (!player.hasInfiniteMaterials()) Strung.give(level, p, player, n);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Power.CABLE.get())) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION; // the cable does the rest
        if (stack.is(asItem()) && player.mayBuild()) { // the next one goes on from this
            if (level instanceof ServerLevel l) Strung.point(l, foot(s, p), this, player);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** Takes power in or gives it out. */
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        BlockPos foot = foot(s, p);
        if (level instanceof ServerLevel l && level.getBlockEntity(foot) instanceof PylonBlockEntity be) {
            Grid.of(l).out(foot, !be.out());
            level.invalidateCapabilities(foot);
            level.updateNeighborsAt(foot, this);
            be.wires();
            player.displayClientMessage(be.status(), true);
            level.playSound(null, p, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, be.out() ? 1.1F : 0.8F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Whether it keeps its chunks loaded. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        BlockPos foot = foot(s, c.getClickedPos());
        if (c.getLevel() instanceof ServerLevel l && Grid.of(l).node(foot) instanceof Grid.Node n) {
            boolean had = n.keep, now = Grid.of(l).keep(l, foot, !had);
            if (c.getPlayer() != null) c.getPlayer().displayClientMessage((!had && !now ? Component.translatable("tfmgpetro.pylon.too_many", dev.trey.tfmgpetro.Config.pylonsKeep()) : Component.translatable(now ? "tfmgpetro.pylon.keeps" : "tfmgpetro.pylon.keeps_not")).withStyle(now ? ChatFormatting.GREEN : ChatFormatting.YELLOW), true);
            IWrenchable.playRotateSound(l, c.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    /** The plug may be asked at the lowest two parts. */
    @Nullable
    static net.neoforged.neoforge.energy.IEnergyStorage plug(Level level, BlockPos p, BlockState s) {
        if (s.getValue(PART) > 1 || !(level.getBlockEntity(foot(s, p)) instanceof PylonBlockEntity b)) return null;
        return new Fe.Access(b, !b.out(), b.out());
    }

    /** Self-test only: two pylons with a wire between them. */
    public static void testLine(net.minecraft.server.level.ServerLevel l, BlockPos a, BlockPos b) {
        for (BlockPos p : new BlockPos[]{a, b}) { BlockState s = Power.PYLON.get().defaultBlockState(); l.setBlock(p, s, 3); s.getBlock().setPlacedBy(l, p, s, null, net.minecraft.world.item.ItemStack.EMPTY); }
        Grid.of(l).join(l, a, b);
    }
}
