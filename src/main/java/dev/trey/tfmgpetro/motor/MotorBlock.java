package dev.trey.tfmgpetro.motor;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import dev.trey.tfmgpetro.steel.Dyeable;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.unit.BigMotorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The end of an electric motor where the shaft comes out. {@link MotorPartBlock}s fill the rest of the bigger ones. */
public class MotorBlock extends KineticBlock implements IBE<MotorBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final MotorKind kind;

    public MotorBlock(MotorKind kind, Properties p) {
        super(p);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, Dyeable.COLOR); }
    @Override public Class<MotorBlockEntity> getBlockEntityClass() { return MotorBlockEntity.class; }
    @Override public BlockEntityType<? extends MotorBlockEntity> getBlockEntityType() { return Motors.ENTITY.get(); }
    @Override public Direction.Axis getRotationAxis(BlockState s) { return s.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader l, BlockPos p, BlockState s, Direction face) { return face == s.getValue(FACING); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind == MotorKind.EXTRA ? BigMotorBlockEntity.shape(l, p) : dev.trey.tfmgpetro.power.Wires.ON ? dev.trey.tfmgpetro.wire.Wiring.shape(kind, null, kind.shape(new MotorKind.Spot(0, 0, 0), s.getValue(FACING)), s, s.getValue(FACING), false) : kind.shape(new MotorKind.Spot(0, 0, 0), s.getValue(FACING)); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return kind == MotorKind.EXTRA ? BigMotorBlockEntity.shape(l, p) : kind.shape(new MotorKind.Spot(0, 0, 0), s.getValue(FACING)); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(s, level, pos, block, from, moving);
        if (!level.isClientSide) withBlockEntityDo(level, pos, m -> m.lookAtRedstone = true);
    }

    /** Turns the other way round. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!c.getLevel().isClientSide) withBlockEntityDo(c.getLevel(), c.getClickedPos(), m -> {
            m.set(-m.target(), m.on());
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
        });
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MotorBlockEntity m) ask(level, m, player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A click is enough to reset it. If that does not help the window says why. */
    public static void ask(Level level, MotorBlockEntity m, Player player) {
        int volts = player.mayBuild() ? m.offered() : 0;
        if (volts != 0) {
            m.rate(volts);
            m.reset();
            player.displayClientMessage(Component.translatable("tfmgpetro.motor.now_set", MotorBlockEntity.show(volts)).withStyle(net.minecraft.ChatFormatting.GREEN), true);
        } else if (m.tripped() && player.mayBuild() && m.reset()) player.displayClientMessage(Component.translatable("tfmgpetro.motor.was_reset").withStyle(net.minecraft.ChatFormatting.GREEN), true);
        else MotorPanel.open(level, m.getBlockPos(), player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Motors.KIT.get()) && kind == MotorKind.LARGE) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof MotorBlockEntity m && m.kit(true)) {
                stack.consume(1, player);
                IWrenchable.playRotateSound(level, pos);
                DuctBlock.greet(level, roof(level, pos, s).above(), Direction.DOWN);
                player.displayClientMessage(Component.translatable("tfmgpetro.motor.kit_on").withStyle(net.minecraft.ChatFormatting.GREEN), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return Dyeable.dyeOne(stack, s, level, pos, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, pos, player, hand, hit);
    }

    /** The extra large one comes apart piece by piece. */
    @Override
    public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) {
        if (kind != MotorKind.EXTRA) return super.onSneakWrenched(s, c);
        if (!c.getLevel().isClientSide && c.getPlayer() != null) BigMotorBlockEntity.lessOf(c.getLevel(), c.getClickedPos(), c.getPlayer());
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }
    @Override public ItemStack getCloneItemStack(BlockState s, net.minecraft.world.phys.HitResult hit, LevelReader level, BlockPos pos, Player player) { return kind == MotorKind.EXTRA && level instanceof Level l ? BigMotorBlockEntity.named(l, pos) : super.getCloneItemStack(s, hit, level, pos, player); }

    private BlockPos roof(Level level, BlockPos pos, BlockState s) { return kind.roof().at(pos, s.getValue(FACING)); }

    InteractionResult kitOff(Level level, BlockPos pos, @javax.annotation.Nullable Player player) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MotorBlockEntity m && m.kit(false)) {
            if (player != null && !player.isCreative()) player.getInventory().placeItemBackInInventory(new ItemStack(Motors.KIT.get()));
            IWrenchable.playRemoveSound(level, pos);
            DuctBlock.leave(level, roof(level, pos, level.getBlockState(pos)).above(), Direction.DOWN);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void onRemove(BlockState s, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!level.isClientSide && !moving && !next.is(this) && level.getBlockEntity(pos) instanceof MotorBlockEntity m && m.kit()) popResource(level, pos, new ItemStack(Motors.KIT.get()));
        super.onRemove(s, level, pos, next, moving);
        IBE.onRemove(s, level, pos, next);
        if (level.isClientSide || next.is(this)) return;
        if (kind == MotorKind.EXTRA && !moving) BigMotorBlockEntity.broken(level, pos);
        for (var spot : kind.spots) {
            BlockPos p = spot.at(pos, s.getValue(FACING));
            if (level.getBlockState(p).getBlock() instanceof MotorPartBlock) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }
}
