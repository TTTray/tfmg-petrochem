package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/** The computer cabinet, two blocks high. Each one runs one control system. */
public class ComputerBlock extends Block implements EntityBlock, com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation {
    @Override public BlockPos getInformationSource(Level l, BlockPos p, BlockState s) { return lower(s, p); }
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    public ComputerBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(Dyeable.COLOR, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF, Dyeable.COLOR); }
    @Override protected RenderShape getRenderShape(BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER ? RenderShape.MODEL : RenderShape.INVISIBLE; }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER ? new ScreenBlockEntity(p, s) : null; }

    static BlockPos lower(BlockState s, BlockPos p) { return s.getBlock() instanceof ComputerBlock && s.getValue(HALF) == DoubleBlockHalf.UPPER ? p.below() : p; }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos up = c.getClickedPos().above();
        return c.getLevel().isInWorldBounds(up) && c.getLevel().getBlockState(up).canBeReplaced(c) ? defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        level.setBlock(p.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), UPDATE_ALL);
        if (level.isClientSide || level.getServer() == null || !(level.getBlockEntity(p) instanceof ScreenBlockEntity be)) return;
        Dcs all = Dcs.of(level.getServer());
        Plant plant = null;
        // Moving the computer: the one that lost its cabinet carries on.
        if (by instanceof Player pl) for (Plant x : all.plants.values()) if (x.computer == null && pl.getUUID().equals(x.owner)) plant = x;
        if (plant == null) {
            plant = all.create("Plant");
            plant.needsName = true;
            if (by instanceof Player pl) {
                plant.owner = pl.getUUID();
                plant.ownerName = pl.getGameProfile().getName();
            }
        }
        plant.computer = GlobalPos.of(level.dimension(), p.immutable());
        plant.log("Computer placed" + (by instanceof Player pl ? " by " + pl.getGameProfile().getName() : ""));
        all.setDirty();
        be.join(plant.code);
        if (by instanceof Player pl) pl.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.dcs.code", plant.code).withStyle(net.minecraft.ChatFormatting.GOLD), true);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos p, BlockPos at) {
        boolean lower = s.getValue(HALF) == DoubleBlockHalf.LOWER;
        if (d == (lower ? Direction.UP : Direction.DOWN) && !(other.is(this) && other.getValue(HALF) != s.getValue(HALF))) return Blocks.AIR.defaultBlockState();
        return d == (lower ? Direction.UP : Direction.DOWN) ? s.setValue(Dyeable.COLOR, other.getValue(Dyeable.COLOR)) : s;
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) {
        if (!next.is(this) && !level.isClientSide && level.getServer() != null && level.getBlockEntity(p) instanceof ScreenBlockEntity be) {
            Plant plant = Dcs.of(level.getServer()).plant(be.code());
            if (plant != null && plant.computer != null && plant.computer.equals(GlobalPos.of(level.dimension(), p))) {
                plant.computer = null;
                plant.log("Computer removed, the program rests");
            }
        }
        super.onRemove(s, level, p, next, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) DcsNet.openMain(sp, lower(s, p));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
