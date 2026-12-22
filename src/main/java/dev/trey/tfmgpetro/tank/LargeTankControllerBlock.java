package dev.trey.tfmgpetro.tank;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** The lowest corner of every large tank. Looks and drops like the rest, but carries the tank's one block entity. */
public class LargeTankControllerBlock extends LargeTankBlock implements EntityBlock {
    public LargeTankControllerBlock(Properties properties) { super(properties); }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new LargeTankBlockEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return (l, p, s, be) -> { if (be instanceof LargeTankBlockEntity t && t.extras.fire() > 0) TankFire.clientTick(t, l); };
        return (l, p, s, be) -> { if (be instanceof LargeTankBlockEntity t) t.serverTick(); };
    }

    @Override public Item asItem() { return LargeTanks.TANK_ITEM.get(); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
}
