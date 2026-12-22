package dev.trey.tfmgpetro.pump;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import dev.trey.tfmgpetro.Config;

import java.util.ArrayList;
import java.util.List;

/** Needs 3 x 3 blocks of room, 2 high. Clicked against a wall it moves out by one so it fits. */
public class BigPumpItem extends BlockItem {
    public BigPumpItem(Block block, Properties p) { super(block, p); }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        Direction side = c.getClickedFace();
        if (side.getAxis().isHorizontal() && !c.replacingClickedOnBlock()) c = BlockPlaceContext.at(c, c.getClickedPos().relative(side), side);
        else if (side == Direction.DOWN) c = BlockPlaceContext.at(c, c.getClickedPos().below(), side);
        Level level = c.getLevel();
        Direction flow = c.getHorizontalDirection();
        List<BlockSnapshot> before = new ArrayList<>();
        for (BigPumpPartBlock.Spot spot : BigPumpPartBlock.SPOTS) {
            BlockPos p = spot.at(c.getClickedPos(), flow);
            if (!level.getBlockState(p).canBeReplaced() || level.isOutsideBuildHeight(p) || c.getPlayer() != null && !level.mayInteract(c.getPlayer(), p)) {
                if (level.isClientSide && c.getPlayer() != null)
                    c.getPlayer().displayClientMessage(Component.translatable("tfmgpetro.big_pump.room").withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.FAIL;
            }
            before.add(BlockSnapshot.create(level.dimension(), level, p));
        }
        if (!level.isClientSide && c.getPlayer() != null && EventHooks.onMultiBlockPlace(c.getPlayer(), before, side)) return InteractionResult.FAIL;
        return super.place(c);
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext c, BlockState state) {
        if (!super.placeBlock(c, state)) return false;
        if (!c.getLevel().isClientSide) addParts(c.getLevel(), c.getClickedPos(), state.getValue(BigPumpBlock.FACING));
        return true;
    }

    static void addParts(Level level, BlockPos core, Direction flow) {
        for (BigPumpPartBlock.Spot spot : BigPumpPartBlock.SPOTS) {
            Block block = spot.nozzle() ? BigPumps.NOZZLE.get() : spot.shaft() ? BigPumps.SHAFT.get() : BigPumps.PART.get();
            level.setBlock(spot.at(core, flow), block.defaultBlockState().setValue(BigPumpPartBlock.FACING, flow).setValue(BigPumpPartBlock.PART, spot.index()), Block.UPDATE_ALL);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tfmgpetro.big_pump.tip1", Config.bigPumpFlow()).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tfmgpetro.big_pump.tip2").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tfmgpetro.big_pump.tip3", (int) Config.bigPumpStress()).withStyle(ChatFormatting.GRAY));
    }
}
