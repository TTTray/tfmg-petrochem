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
        level.getEntitiesOfClass(ItemEntity.class, new AABB(core).inflate(8)).forEach(ItemEntity::discard); // from a run that broke off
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
            if (items.size() != 1) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] big pump drops {}: {}", d, items.stream().map(i -> i.getItem() + " age " + i.getAge() + " at " + i.position()).toList());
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
        // clicked a block beside the gap between two pipes: it slides in
        level.setBlock(core.offset(1, 1, 1), Blocks.AIR.defaultBlockState(), 3);
        var end = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("tfmgpetro:steel_main")).defaultBlockState();
        level.setBlock(core.offset(0, 0, 1), end, 3);
        level.setBlock(core.offset(0, 0, -3), end, 3);
        click(player, level, ground, new ItemStack(BigPumps.ITEM.get()));
        check.accept("big pump: slides into the gap between two pipes", level.getBlockState(core.north()).is(BigPumps.CORE.get()));
        level.destroyBlock(core.north(), false);
        for (int z : new int[]{1, -3}) level.setBlock(core.offset(0, 0, z), Blocks.AIR.defaultBlockState(), 3);
        // looking north at a line that runs from west to east: it goes into the line
        level.setBlock(core.offset(-2, 0, 0), end, 3);
        level.setBlock(core.offset(2, 0, 0), end, 3);
        player.setYRot(180);
        click(player, level, ground, new ItemStack(BigPumps.ITEM.get()));
        check.accept("big pump: turns into a line that runs across " + level.getBlockState(core), level.getBlockState(core).is(BigPumps.CORE.get()) && level.getBlockState(core).getValue(BigPumpBlock.FACING).getAxis() == Direction.Axis.X);
        level.destroyBlock(core, false);
        click(player, level, ground.south(), new ItemStack(BigPumps.ITEM.get()));
        check.accept("big pump: finds that line from one block beside it " + level.getBlockState(core), level.getBlockState(core).is(BigPumps.CORE.get()) && level.getBlockState(core).getValue(BigPumpBlock.FACING).getAxis() == Direction.Axis.X);
        level.destroyBlock(core, false);
        level.setBlock(core.offset(2, 0, 0), Blocks.AIR.defaultBlockState(), 3);
        click(player, level, ground.south(), new ItemStack(BigPumps.ITEM.get()));
        check.accept("big pump: with a pipe at one end only it draws from that pipe " + level.getBlockState(core), level.getBlockState(core).is(BigPumps.CORE.get()) && level.getBlockState(core).getValue(BigPumpBlock.FACING) == Direction.EAST);
        level.destroyBlock(core, false);
        for (int x : new int[]{-2, 2}) level.setBlock(core.offset(x, 0, 0), Blocks.AIR.defaultBlockState(), 3);
        check.accept("big pump: draws " + BlockStressValues.getImpact(BigPumps.CORE.get()) + " SU per RPM, reach " + Config.bigPumpRange(),
                BlockStressValues.getImpact(BigPumps.CORE.get()) == Config.bigPumpStress());
        kinds(level, player, check);
        for (BlockPos p : BlockPos.betweenClosed(ground.offset(-5, 0, -5), ground.offset(5, 5, 5))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        player.getInventory().clearContent();
    }

    /** The other sizes: all blocks there, shaft and pipes where they belong, gone in one piece. */
    private static void kinds(ServerLevel level, net.minecraft.server.level.ServerPlayer player, BiConsumer<String, Boolean> check) {
        BlockPos ground = new BlockPos(500, 60, 100), core = ground.above();
        for (PumpKind k : PumpKind.values()) {
            boolean whole = true, joined = true, gone = true, turns = true;
            for (BlockPos p : BlockPos.betweenClosed(ground.offset(-5, 0, -5), ground.offset(5, 5, 5)))
                level.setBlock(p, p.getY() == 60 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
            for (Direction look : Direction.Plane.HORIZONTAL) {
                player.setYRot(look.toYRot());
                player.setPos(500.5 - look.getStepX() * 4, 61, 100.5 - look.getStepZ() * 4);
                click(player, level, ground, new ItemStack(BigPumps.of(k).item().get()));
                BlockState s = level.getBlockState(core);
                whole &= s.is(BigPumps.of(k).core().get()) && player.getMainHandItem().isEmpty();
                if (!whole) break;
                Direction flow = s.getValue(BigPumpBlock.FACING);
                for (var spot : k.spots) {
                    BlockState part = level.getBlockState(spot.at(core, flow));
                    whole &= part.getBlock() instanceof BigPumpPartBlock b && b.kind == k && BigPumpPartBlock.core(part, spot.at(core, flow)).equals(core);
                }
                // follow the pipe from the core to both ends
                for (Direction way : new Direction[]{k.discharge(s), k.suction(s)}) {
                    var pipe = FluidPropagator.getPipe(level, core);
                    joined &= pipe != null && pipe.canHaveFlowToward(s, way);
                    BlockPos p = core.relative(way);
                    for (int i = 0; i < 3 && level.getBlockState(p).getBlock() instanceof BigPumpNozzleBlock n && n.kind == k; i++) {
                        joined &= n.kind.nozzleOpen(flow, way.getOpposite());
                        if (k == PumpKind.FEED) way = flow;
                        joined &= FluidPropagator.getPipe(level, p).canHaveFlowToward(level.getBlockState(p), way);
                        p = p.relative(way);
                    }
                }
                // turn the outermost shaft: the core has to follow
                BlockPos shaft = core.above(k.shaftUp).relative(flow.getClockWise(), k.side);
                joined &= level.getBlockState(shaft).getBlock() instanceof IRotate r && r.hasShaftTowards(level, shaft, level.getBlockState(shaft), flow.getClockWise());
                var motor = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:creative_motor")).defaultBlockState()
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, flow.getCounterClockWise());
                BlockPos m = shaft.relative(flow.getClockWise());
                level.setBlock(m, motor, 3);
                for (int i = 0; i < 6; i++) for (BlockPos p : BlockPos.betweenClosed(ground.offset(-5, 0, -5), ground.offset(5, 5, 5)))
                    if (level.getBlockEntity(p) instanceof com.simibubi.create.content.kinetics.base.KineticBlockEntity be) be.tick();
                turns &= level.getBlockEntity(core) instanceof BigPumpBlockEntity be && Math.abs(be.shaftSpeed()) == 16 && Math.abs(be.getSpeed()) == 16 * k.flow();
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 3);
                level.destroyBlock(k.spots.isEmpty() ? core : k.spots.getLast().at(core, flow), true, player);
                for (BlockPos p : BlockPos.betweenClosed(core.offset(-3, 0, -3), core.offset(3, 3, 3))) gone &= level.getBlockState(p).isAir();
                var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(core).inflate(5), e -> e.getItem().is(BigPumps.of(k).item().get()));
                gone &= items.size() == 1;
                items.forEach(ItemEntity::discard);
            }
            check.accept(k.id + ": all " + (k.spots.size() + 1) + " blocks in every direction, back to one item", whole && gone);
            check.accept(k.id + ": pipes and shaft are where they belong and turn the pump, " + k.flow() * 128 + " mB per tick for " + (int) (k.stress() * 256) + " SU", joined && turns
                    && BlockStressValues.getImpact(BigPumps.of(k).core().get()) == k.stress());
        }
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
