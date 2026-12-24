package dev.trey.tfmgpetro.motor;

import com.simibubi.create.content.kinetics.base.IRotate;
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

import java.util.ArrayList;
import java.util.List;

/** Points its shaft at a shaft next to where you click, or else at you, and lies behind that. */
public class MotorItem extends BlockItem {
    private final MotorKind kind;

    public MotorItem(MotorKind kind, Block block, Properties p) {
        super(block, p);
        this.kind = kind;
    }

    private static boolean shaft(Level level, BlockPos p, Direction towards) {
        BlockState s = level.getBlockState(p.relative(towards));
        return s.getBlock() instanceof IRotate r && r.hasShaftTowards(level, p.relative(towards), s, towards.getOpposite());
    }

    /** @return the core's place and where its shaft points */
    private record Plan(BlockPos core, Direction shaft) {}

    private Plan plan(BlockPlaceContext c) {
        BlockPos at = c.getClickedPos();
        Level level = c.getLevel();
        // The clicked spot is either level with the shaft or on the ground below it.
        for (int up = 0; up <= kind.up; up++) {
            if (c.getClickedFace().getAxis().isHorizontal() && shaft(level, at.above(up), c.getClickedFace().getOpposite())) return new Plan(at.above(up), c.getClickedFace().getOpposite());
            for (Direction d : Direction.Plane.HORIZONTAL) if (shaft(level, at.above(up), d)) return new Plan(at.above(up), d);
        }
        return new Plan(at.above(kind.up), c.getHorizontalDirection().getOpposite());
    }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        Plan plan = plan(c);
        Level level = c.getLevel();
        List<BlockPos> cells = new ArrayList<>(List.of(plan.core));
        for (var spot : kind.spots) cells.add(spot.at(plan.core, plan.shaft));
        List<BlockSnapshot> before = new ArrayList<>();
        for (BlockPos p : cells) {
            if (!level.getBlockState(p).canBeReplaced() || level.isOutsideBuildHeight(p) || c.getPlayer() != null && !level.mayInteract(c.getPlayer(), p)) {
                if (level.isClientSide && c.getPlayer() != null)
                    c.getPlayer().displayClientMessage(Component.translatable("tfmgpetro.big_pump.room", 2 * kind.side + 1, kind.length, 2 * kind.up + 1).withStyle(ChatFormatting.YELLOW), true);
                return InteractionResult.FAIL;
            }
            before.add(BlockSnapshot.create(level.dimension(), level, p));
        }
        if (!level.isClientSide && c.getPlayer() != null && EventHooks.onMultiBlockPlace(c.getPlayer(), before, c.getClickedFace())) return InteractionResult.FAIL;
        return super.place(new At(c, plan));
    }

    /** The same click, moved to where the core goes. */
    private static final class At extends BlockPlaceContext {
        final Plan plan;

        At(BlockPlaceContext c, Plan plan) {
            super(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new net.minecraft.world.phys.BlockHitResult(plan.core.getCenter(), c.getClickedFace(), plan.core, false));
            this.plan = plan;
        }

        @Override public BlockPos getClickedPos() { return plan == null ? super.getClickedPos() : plan.core; }
        @Override public boolean canPlace() { return true; }
    }

    @Override protected BlockState getPlacementState(BlockPlaceContext c) { return getBlock().defaultBlockState().setValue(MotorBlock.FACING, c instanceof At at ? at.plan.shaft : c.getHorizontalDirection().getOpposite()); }

    @Override
    protected boolean placeBlock(BlockPlaceContext c, BlockState state) {
        if (!super.placeBlock(c, state)) return false;
        if (!c.getLevel().isClientSide) addParts(kind, c.getLevel(), c.getClickedPos(), state.getValue(MotorBlock.FACING));
        return true;
    }

    static void addParts(MotorKind kind, Level level, BlockPos core, Direction shaft) {
        for (var spot : kind.spots) level.setBlock(spot.at(core, shaft), Motors.of(kind).part().get().defaultBlockState().setValue(MotorPartBlock.FACING, shaft).setValue(MotorPartBlock.PART, kind.index(spot)), Block.UPDATE_ALL);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tfmgpetro.motor.tip1", String.format("%,d", (int) (kind.stress() * 256)), String.format("%,d", (int) Math.ceil(kind.use(256)))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tfmgpetro.motor.tip2").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("tfmgpetro.motor.tip3").withStyle(ChatFormatting.GRAY));
    }
}
