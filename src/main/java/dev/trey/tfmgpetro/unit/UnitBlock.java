package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/** The foundation: at the front, with the shaft going in from the front. Does all the work of its unit. */
public class UnitBlock extends KineticBlock implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final UnitKind kind;

    public UnitBlock(UnitKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s, net.minecraft.world.level.BlockGetter l, BlockPos p, net.minecraft.world.phys.shapes.CollisionContext c) {
        if (kind.walls() || !(l.getBlockEntity(p) instanceof UnitBlockEntity u)) return net.minecraft.world.phys.shapes.Shapes.block();
        if (u.bare()) return UnitPartBlock.SKID;
        if (u.sections() == 0) return net.minecraft.world.phys.shapes.Shapes.block();
        return dev.trey.tfmgpetro.power.Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.unit(Hull.of(u, p), s) : Hull.of(u, p);
    }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(BlockState s, net.minecraft.world.level.BlockGetter l, BlockPos p, net.minecraft.world.phys.shapes.CollisionContext c) { return l.getBlockEntity(p) instanceof UnitBlockEntity u && u.bare() ? UnitPartBlock.SKID : l.getBlockEntity(p) instanceof UnitBlockEntity u && u.sections() > 0 && !kind.walls() ? Hull.of(u, p) : net.minecraft.world.phys.shapes.Shapes.block(); }
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getOcclusionShape(BlockState s, net.minecraft.world.level.BlockGetter l, BlockPos p) { return net.minecraft.world.phys.shapes.Shapes.empty(); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos p, BlockState s, Direction face) { return face == s.getValue(FACING) && kind.shaft(); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return Units.ENTITY.get().create(p, s); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) { return (l, p, st, be) -> { if (be instanceof UnitBlockEntity u) u.tick(); }; }

    /** Only where the whole of it has room. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        for (BlockPos p : UnitBlockEntity.places(kind, c.getClickedPos(), s.getValue(FACING), 0, 1))
            if (!c.getLevel().isInWorldBounds(p) || !c.getLevel().getBlockState(p).canBeReplaced(c)) return null;
        return s;
    }

    @Override
    public void onPlace(BlockState s, Level level, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, level, p, old, moving);
        if (!level.isClientSide && !moving && !old.is(this) && level.getBlockEntity(p) instanceof UnitBlockEntity u) u.placed();
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!moving && !now.is(this) && !level.isClientSide && level.getBlockEntity(p) instanceof UnitBlockEntity u) u.fallApart();
        super.onRemove(s, level, p, now, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return level.getBlockEntity(p) instanceof UnitBlockEntity u && (u.take(stack, player) || !(u instanceof TowerBlockEntity) && u.pour(stack, player, hand, u.flange(hit))) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    /** One click must not take a machine down. */
    @Override
    public boolean onDestroyedByPlayer(BlockState s, Level level, BlockPos p, Player player, boolean harvest, net.minecraft.world.level.material.FluidState f) {
        return (!(level.getBlockEntity(p) instanceof UnitBlockEntity u) || u.broken(p, player)) && super.onDestroyedByPlayer(s, level, p, player, harvest, f);
    }
    @Override protected float getDestroyProgress(BlockState s, Player player, BlockGetter l, BlockPos p) { return super.getDestroyProgress(s, player, l, p) * (kind.walls() ? 1 : UnitPartBlock.TOUGH); }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS; // whatever is in the hand gets its turn: a pipe, a cable, a wrench
        if (!level.isClientSide && level.getBlockEntity(p) instanceof UnitBlockEntity u) u.ask(player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void neighborChanged(BlockState s, Level level, BlockPos p, net.minecraft.world.level.block.Block who, BlockPos from, boolean moving) { super.neighborChanged(s, level, p, who, from, moving); dev.trey.tfmgpetro.leak.Leaks.beside(level, p, from); }
    @Override
    protected void onProjectileHit(Level level, BlockState s, BlockHitResult hit, net.minecraft.world.entity.projectile.Projectile shot) {
        dev.trey.tfmgpetro.leak.Shots.hit(level, hit, shot);
    }

    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return InteractionResult.PASS; }

    @Override
    public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide && c.getPlayer() != null && c.getLevel().getBlockEntity(c.getClickedPos()) instanceof UnitBlockEntity u) u.giveBack(c.getPlayer());
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }
}
