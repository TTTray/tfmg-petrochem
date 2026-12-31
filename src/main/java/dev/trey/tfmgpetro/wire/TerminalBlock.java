package dev.trey.tfmgpetro.wire;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import dev.trey.tfmgpetro.Hands;
import dev.trey.tfmgpetro.duct.DuctBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The end of a duct or a tray where the wires of Power Grid go on. A click turns round which of them feeds the other. */
public class TerminalBlock extends Block implements IBE<TerminalBlockEntity>, IWrenchable, DuctBlock.Plugged {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Power goes from the duct to the wires. */
    public static final BooleanProperty OUT = BooleanProperty.create("out");
    private static final VoxelShape SHAPE = box(2, 0, 2, 14, 11, 14);
    public final boolean high;

    public TerminalBlock(Properties p, boolean high) {
        super(p);
        this.high = high;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(OUT, true));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, OUT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Studs.TERMINAL.on(SHAPE, s, s.getValue(FACING)); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }
    @Override public Class<TerminalBlockEntity> getBlockEntityClass() { return TerminalBlockEntity.class; }
    @Override public BlockEntityType<? extends TerminalBlockEntity> getBlockEntityType() { return WireContent.TERMINAL_ENTITY.get(); }
    @Override protected void onRemove(BlockState s, Level level, BlockPos p, BlockState next, boolean moving) { IBE.onRemove(s, level, p, next); }
    @Override public boolean high() { return high; }
    @Override public boolean fits(BlockState s, Direction side) { return side != Direction.UP; }
    @Override public boolean either() { return true; }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || Hands.busy(player)) return InteractionResult.PASS;
        if (!level.isClientSide) {
            level.setBlock(p, s.cycle(OUT), UPDATE_ALL);
            FeederBlock.click(level, p, !s.getValue(OUT));
            if (level.getBlockEntity(p) instanceof TerminalBlockEntity t) player.displayClientMessage(t.status(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Wires hang on it as it stands. */
    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return InteractionResult.PASS; }
}
