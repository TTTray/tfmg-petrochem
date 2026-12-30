package dev.trey.tfmgpetro.motor;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Invisible filler that belongs to a bigger motor. Power goes in and settings open anywhere on it. */
public class MotorPartBlock extends Block implements EntityBlock, IWrenchable, IProxyHoveringInformation {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 26);

    /** Does nothing. Power Grid only plugs into blocks that have one. */
    public static class Socket extends BlockEntity {
        public Socket(BlockPos p, BlockState s) { super(Motors.SOCKET.get(), p, s); }
    }

    public final MotorKind kind;

    public MotorPartBlock(MotorKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PART, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, PART); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return Motors.SOCKET.get().create(p, s); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return dev.trey.tfmgpetro.power.Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.shape(kind, kind.spot(s.getValue(PART)), kind.shape(kind.spot(s.getValue(PART)), s.getValue(FACING)), s, s.getValue(FACING), kit(l, s, p)) : kind.shape(kind.spot(s.getValue(PART)), s.getValue(FACING)); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind.shape(kind.spot(s.getValue(PART)), s.getValue(FACING)); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    private boolean kit(BlockGetter l, BlockState s, BlockPos p) { return kind == MotorKind.LARGE && kind.roof().equals(kind.spot(s.getValue(PART))) && l.getBlockEntity(core(s, p)) instanceof MotorBlockEntity m && m.kit(); }
    /** Whether a power duct goes in there: on top, once the High Voltage Kit is on. */
    public static boolean plug(Level l, BlockPos p, Direction side) { return side == Direction.UP && l.getBlockState(p) instanceof BlockState s && s.getBlock() instanceof MotorPartBlock b && b.kit(l, s, p); }

    public static BlockPos core(BlockState s, BlockPos pos) { return s.getBlock() instanceof MotorPartBlock p ? p.kind.core(pos, s) : pos; }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(core(s, pos)) instanceof MotorBlockEntity m) m.lookAtRedstone = true;
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(s, level, pos, next, moving);
        if (level.isClientSide || next.is(this)) return;
        BlockPos core = core(s, pos);
        if (level.getBlockState(core).getBlock() instanceof MotorBlock) level.destroyBlock(core, true);
    }

    /** No drops in creative: take the core out first, quietly. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState s, Player player) {
        BlockPos core = core(s, pos);
        if (!level.isClientSide && player.isCreative() && level.getBlockState(core).getBlock() instanceof MotorBlock) level.setBlock(core, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return super.playerWillDestroy(level, pos, s, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos core = core(s, pos);
        return level.getBlockState(core).getBlock() instanceof MotorBlock m ? m.useWithoutItem(level.getBlockState(core), level, core, player, hit) : InteractionResult.PASS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos core = core(s, pos);
        return level.getBlockState(core).getBlock() instanceof MotorBlock m ? m.useItemOn(stack, level.getBlockState(core), level, core, player, hand, hit) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return onCore(s, c, false); }
    @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) { return onCore(s, c, true); }

    private static InteractionResult onCore(BlockState s, UseOnContext c, boolean sneak) {
        BlockPos core = core(s, c.getClickedPos());
        BlockState state = c.getLevel().getBlockState(core);
        if (!sneak && s.getBlock() instanceof MotorPartBlock b && b.kit(c.getLevel(), s, c.getClickedPos()) && state.getBlock() instanceof MotorBlock m) return m.kitOff(c.getLevel(), core, c.getPlayer());
        if (!(state.getBlock() instanceof MotorBlock motor)) return InteractionResult.PASS;
        UseOnContext on = new UseOnContext(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(core.getCenter(), c.getClickedFace(), core, false));
        return sneak ? motor.onSneakWrenched(state, on) : motor.onWrenched(state, on);
    }

    @Override public ItemStack getCloneItemStack(BlockState s, HitResult hit, LevelReader level, BlockPos pos, Player player) { return new ItemStack(Motors.of(kind).item().get()); }
    @Override public BlockPos getInformationSource(Level level, BlockPos pos, BlockState s) { return core(s, pos); }
}
