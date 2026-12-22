package dev.trey.tfmgpetro.pump;

import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.fluids.FluidPropagator;
import com.simibubi.create.content.kinetics.base.IRotate;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.steel.Dyeable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.util.function.BiConsumer;

/** Places and breaks the pump the way a player does. */
public final class PumpSelfTest {
    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        var player = FakePlayerFactory.getMinecraft(level);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos ground = new BlockPos(500, 60, 100), core = ground.above();
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-4, 0, -4), ground.offset(4, 5, 4)))
            level.setBlock(p, p.getY() == 60 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        boolean all = true, ends = true, gone = true, drops = true;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            player.setYRot(d.toYRot());
            player.setXRot(40);
            player.setPos(500.5 - d.getStepX() * 3, 61, 100.5 - d.getStepZ() * 3);
            click(player, level, ground, new ItemStack(BigPumps.ITEM.get()));
            BlockState s = level.getBlockState(core);
            all &= s.is(BigPumps.CORE.get()) && s.getValue(BigPumpBlock.FACING) == d && count(level, core) == 18 && player.getMainHandItem().isEmpty();
            for (Direction side : new Direction[]{d, d.getOpposite()}) {
                BlockPos nozzle = core.relative(side);
                var pipe = FluidPropagator.getPipe(level, nozzle);
                ends &= pipe != null && pipe.canHaveFlowToward(level.getBlockState(nozzle), side);
            }
            for (Direction side : new Direction[]{d.getClockWise(), d.getCounterClockWise()}) {
                BlockPos shaft = core.relative(side);
                ends &= level.getBlockState(shaft).getBlock() instanceof IRotate r && r.hasShaftTowards(level, shaft, level.getBlockState(shaft), side);
            }
            click(player, level, core.above(), new ItemStack(Items.ORANGE_DYE));
            ends &= level.getBlockState(core).getValue(Dyeable.COLOR) == 2;
            // break some corner of it
            level.destroyBlock(core.relative(d).relative(d.getClockWise()), true, player);
            gone &= count(level, core) == 0;
            var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(core).inflate(4));
            drops &= items.stream().mapToInt(i -> i.getItem().is(BigPumps.ITEM.get()) ? i.getItem().getCount() : 100).sum() == 1;
            items.forEach(ItemEntity::discard);
        }
        check.accept("big pump: places all 18 blocks in every direction", all);
        check.accept("big pump: pipes front and back, shafts at both sides, dye works on any part", ends);
        check.accept("big pump: breaking one corner takes all of it and drops one pump", gone && drops);
        level.setBlock(core.offset(1, 1, 1), Blocks.STONE.defaultBlockState(), 3);
        player.setYRot(0);
        click(player, level, ground, new ItemStack(BigPumps.ITEM.get()));
        check.accept("big pump: refuses to be placed without room", count(level, core) == 0 && !player.getMainHandItem().isEmpty());
        check.accept("big pump: draws " + BlockStressValues.getImpact(BigPumps.CORE.get()) + " SU per RPM, reach " + Config.bigPumpRange(),
                BlockStressValues.getImpact(BigPumps.CORE.get()) == Config.bigPumpStress());
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-4, 0, -4), ground.offset(4, 5, 4))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        player.getInventory().clearContent();
    }

    private static int count(ServerLevel level, BlockPos core) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(core.offset(-1, 0, -1), core.offset(1, 1, 1)))
            if (level.getBlockState(p).getBlock() instanceof BigPumpPartBlock || level.getBlockState(p).getBlock() instanceof BigPumpBlock) n++;
        return n;
    }

    private static void click(net.minecraft.server.level.ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter().add(0, 0.5, 0), Direction.UP, pos, false));
    }

    private PumpSelfTest() {}
}
