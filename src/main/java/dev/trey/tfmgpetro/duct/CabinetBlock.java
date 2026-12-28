package dev.trey.tfmgpetro.duct;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import dev.trey.tfmgpetro.Hands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * Switchgear (for ducts) and Motor Cabinet (for trays): a breaker each. Cabinets side by side share the bus in their lower half, which a duct
 * reaches from behind, below or the ends of the row; the feeder of each leaves at the top or the back of its upper half.
 */
public class CabinetBlock extends Block implements IBE<CabinetBlockEntity>, IWrenchable, DuctBlock.Plugged {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty ON = BooleanProperty.create("on"), TRIPPED = BooleanProperty.create("tripped");
    public final boolean high;

    public CabinetBlock(Properties p, boolean high) {
        super(p);
        this.high = high;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(ON, true).setValue(TRIPPED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF, ON, TRIPPED); }
    @Override public Class<CabinetBlockEntity> getBlockEntityClass() { return CabinetBlockEntity.class; }
    @Override public BlockEntityType<? extends CabinetBlockEntity> getBlockEntityType() { return Ducts.CABINET_ENTITY.get(); }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return lower(s) ? IBE.super.newBlockEntity(p, s) : null; }

    static boolean lower(BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER; }
    public static BlockPos foot(BlockState s, BlockPos p) { return lower(s) ? p : p.below(); }

    @Override public boolean high() { return high; }
    @Override public boolean fits(BlockState s, Direction side) {
        Direction f = s.getValue(FACING);
        return side == f.getOpposite() || (lower(s) ? side == Direction.DOWN || side.getAxis() == f.getClockWise().getAxis() : side == Direction.UP);
    }
    /** Whether the bus goes on through this side. */
    static boolean bus(BlockState s, Direction side) { return s.getBlock() instanceof CabinetBlock b && lower(s) && b.fits(s, side); }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos up = c.getClickedPos().above();
        return c.getLevel().isInWorldBounds(up) && c.getLevel().getBlockState(up).canBeReplaced(c) ? defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()) : null;
    }
    @Override public void setPlacedBy(Level l, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) { l.setBlock(p.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_ALL); }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos q) {
        if (d != (lower(s) ? Direction.UP : Direction.DOWN)) return s;
        if (!n.is(this) || lower(n) == lower(s)) return Blocks.AIR.defaultBlockState();
        return lower(s) ? s : s.setValue(ON, n.getValue(ON)).setValue(TRIPPED, n.getValue(TRIPPED)).setValue(FACING, n.getValue(FACING));
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, l, p, old, moving);
        if (l.isClientSide || old.is(this) && old.getValue(FACING) == s.getValue(FACING)) return;
        DuctNet.touch(l, p);
        for (Direction d : Direction.values()) DuctBlock.greet(l, p.relative(d), d.getOpposite());
    }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState now, boolean moving) {
        if (!l.isClientSide && !now.is(this)) { DuctNet.touch(l, p); DuctNet.gone(l, p); }
        IBE.onRemove(s, l, p, now);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s, Level l, BlockPos p) { return s.getValue(ON) ? 15 : 0; }
    @Override protected void neighborChanged(BlockState s, Level l, BlockPos p, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, l, p, block, from, moving);
        BlockPos f = foot(s, p);
        if (!l.isClientSide && l.getBlockEntity(f) instanceof CabinetBlockEntity b) b.redstone(l.hasNeighborSignal(f) || l.hasNeighborSignal(f.above()));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || Hands.busy(player)) return InteractionResult.PASS;
        if (!l.isClientSide && l.getBlockEntity(foot(s, p)) instanceof CabinetBlockEntity b) {
            b.set(b.tripped() || !b.on());
            player.displayClientMessage(b.status(), true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    static void click(Level l, BlockPos p, boolean on) { l.playSound(null, p, on ? SoundEvents.IRON_TRAPDOOR_CLOSE : SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1, on ? 0.9F : 0.6F); }
    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return InteractionResult.PASS; }
}
