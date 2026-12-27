package dev.trey.tfmgpetro.valve;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.plant.ValuePanel;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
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
import net.minecraft.world.phys.BlockHitResult;

/** One block for up to six pipes. The wrench makes a side an inlet or an outlet, a click sets the outlet's share. */
public class ManifoldBlock extends Block implements EntityBlock, IWrenchable {
    public ManifoldBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(Dyeable.COLOR, 0);
        for (BooleanProperty b : PipeBlock.PROPERTY_BY_DIRECTION.values()) s = s.setValue(b, false);
        registerDefaultState(s);
    }

    /** True: fluid comes in there. */
    static boolean inlet(BlockState s, Direction d) { return s.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d)); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Dyeable.COLOR);
        PipeBlock.PROPERTY_BY_DIRECTION.values().forEach(b::add);
    }

    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new ManifoldBlockEntity(p, s); }

    /** The side you put it against is the inlet. */
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(c.getClickedFace().getOpposite()), true); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState s, BlockEntityType<T> t) {
        return level.isClientSide ? null : (l, p, st, be) -> { if (be instanceof ManifoldBlockEntity m) m.tick(); };
    }

    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        Direction d = c.getClickedFace();
        if (!c.getLevel().isClientSide) {
            BlockState next = s.cycle(PipeBlock.PROPERTY_BY_DIRECTION.get(d));
            c.getLevel().setBlock(c.getClickedPos(), next, Block.UPDATE_ALL);
            c.getLevel().invalidateCapabilities(c.getClickedPos());
            IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
            if (c.getPlayer() != null) c.getPlayer().displayClientMessage(Component.translatable(inlet(next, d) ? "tfmgpetro.manifold.in" : "tfmgpetro.manifold.out", ManifoldBlockEntity.name(d)), true);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Dyeable.dyeOne(stack, s, level, p, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (dev.trey.tfmgpetro.Hands.busy(player)) return InteractionResult.PASS;
        Direction d = hit.getDirection();
        if (!inlet(s, d)) ValuePanel.open(level, pos, player, d.get3DDataValue());
        else if (!level.isClientSide) player.displayClientMessage(Component.translatable("tfmgpetro.manifold.in", ManifoldBlockEntity.name(d)), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
