package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.UUID;
import java.util.function.BiConsumer;

/** What only turns up in play: a pipe in the hand, a chunk that goes and comes back, a hopper with everything mixed up. */
final class HandSelfTest {
    private static Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = true;
        BlockPos o = new BlockPos(1400, 90, 1400);
        for (int x = -32; x <= 32; x += 16) for (int z = -32; z <= 32; z += 16) l.getChunk(o.offset(x, 0, z));
        FakePlayer p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "plumber"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(o.getX() + 0.5, 95, o.getZ() - 20, 0, 0);

        // a pipe goes onto everything without sneaking
        StringBuilder no = new StringBuilder();
        for (String id : new String[]{"tfmgpetro:chiller", "tfmgpetro:wellhead", "tfmgpetro:drilling_rig", "tfmgpetro:frac_pump", "tfmgpetro:frac_mixer", "tfmgpetro:frac_interface", "tfmgpetro:metering_valve", "tfmgpetro:sorting_valve", "tfmgpetro:battery_cabinet",
                "tfmgpetro:breaker_panel", "tfmgpetro:control_valve", "tfmgpetro:manifold", "tfmgpetro:pipeline_tap", "tfmgpetro:pipeline_terminal", "tfmgpetro:large_steel_tank", "tfmgpetro:flare_base", "tfmgpetro:small_motor", "tfmgpetro:loading_arm", "tfmgpetro:fire_monitor", "tfmgpetro:flow_meter"}) {
            if (block(id) == Blocks.AIR) { no.append(id).append(" is not there  "); continue; }
            l.setBlock(o, block(id).defaultBlockState(), 3);
            if (l.getBlockEntity(o) instanceof UnitBlockEntity u) u.finish();
            for (Direction d : new Direction[]{Direction.NORTH, Direction.WEST, Direction.UP}) {
                BlockPos q = o.relative(d);
                if (!l.getBlockState(q).isAir() || d == Direction.NORTH && id.endsWith("battery_cabinet")) continue; // there is a dial of Create there, and for a fake player it is as large as the side
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block("create:fluid_pipe"), 2));
                p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o).relative(d, 0.5).add(d.getStepZ() * 0.4, 0, d.getStepX() * 0.4), d, o, false)); // not on a dial of Create
                if (l.getBlockState(q).isAir()) no.append(id).append(" ").append(d).append("  ");
                l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
            }
            clear(l, o);
        }
        BigPipeBlock.lay(l, o, Units.PIPE.get(), Direction.NORTH, 0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Units.PIPE_ITEM.get(), 2));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o).relative(Direction.NORTH, 0.5), Direction.NORTH, o, false));
        if (!BigPipeBlock.is(l.getBlockState(o.north())) || BigPipes.at(l, o) == null || BigPipes.at(l, o).size() != 2) no.append("big pipe on a big pipe");
        clear(l, o);
        check.accept("hand: a pipe in the hand is placed against every machine and valve without sneaking " + no, no.isEmpty());

        // the server throws a click away that lands more than one block from the middle of the block
        BlockHitResult wide = dev.trey.tfmgpetro.Hands.reach(new BlockHitResult(Vec3.atCenterOf(o).add(0.3, 1.5, -1.25), Direction.NORTH, o, false));
        Vec3 off = wide.getLocation().subtract(Vec3.atCenterOf(o));
        check.accept("hand: clicks on wide flares and tall screens get through " + off, Math.abs(off.x - 0.3) < 1e-6 && off.y == 1 && off.z == -1 && wide.getBlockPos().equals(o));

        // a terminal clicked onto a tank looks away from it, wherever the player stands, so there is room to lay the line
        l.setBlock(o, block("create:fluid_tank").defaultBlockState(), 3);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block("tfmgpetro:pipeline_terminal")));
        p.moveTo(o.getX() + 0.5, o.getY(), o.getZ() + 4, 180, 0);
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o).relative(Direction.SOUTH, 0.5), Direction.SOUTH, o, false));
        var end = l.getBlockState(o.south());
        check.accept("hand: a pipeline terminal put onto a tank looks away from it: " + end, end.toString().contains("facing=south"));
        clear(l, o);

        // by hand: a big pipe on a tank, on along the ground, and onto the wall of a tower, which gets its flange
        l.setBlock(o, block("create:fluid_tank").defaultBlockState(), 3);
        TowerBlockEntity glass = TowerBlockEntity.raise(l, o.offset(5, 0, -1), 4, 14, 3, false);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Units.STEEL_PIPE_ITEM.get(), 8));
        for (int i = 0; i < 4; i++) p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.east(i)).relative(Direction.EAST, 0.5), Direction.EAST, o.east(i), false));
        var line = BigPipes.at(l, o.east());
        check.accept("hand: big pipes go onto a tank and on from there to a machine: " + (line == null ? 0 : line.size()) + " pieces, " + (line == null ? 0 : line.ends()) + " ends", line != null && line.size() == 4 && line.ends() >= 1);
        glass.scan();
        boolean flange = l.getCapability(Capabilities.FluidHandler.BLOCK, o.offset(5 + 1, 1, -1), Direction.NORTH) != null;
        BigPipeBlock.lay(l, o.offset(6, 1, -2), Units.STEEL_PIPE.get(), Direction.SOUTH, 0);
        int fed = l.getCapability(Capabilities.FluidHandler.BLOCK, o.offset(6, 1, -2), Direction.NORTH) instanceof IFluidHandler h ? h.fill(Job.of("tfmg:crude_oil", 7000), IFluidHandler.FluidAction.EXECUTE) : -1;
        check.accept("hand: a big pipe on the way in of a tower feeds it: " + fed + " " + flange, flange && fed == 7000 && glass.feed.getFluidAmount() == 7000);
        for (BlockPos q : BlockPos.betweenClosed(o, o.offset(6, 2, 0))) if (BigPipeBlock.is(l.getBlockState(q))) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(o.offset(6, 1, -2), Blocks.AIR.defaultBlockState(), 3);
        TowerSelfTest.wipe(l, o.offset(5, 0, -1));
        clear(l, o);

        // what has no use on a block does not keep the window shut, what has one does
        StringBuilder wrong = new StringBuilder();
        for (String id : new String[]{"minecraft:iron_ingot", "minecraft:diamond_sword", "minecraft:iron_pickaxe"}) { p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)))); if (dev.trey.tfmgpetro.Hands.busy(p)) wrong.append(id).append(' '); }
        for (String id : new String[]{"create:wrench", "create:fluid_pipe", "minecraft:water_bucket", "tfmgpetro:power_cable", "minecraft:stone"}) { p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)))); if (!dev.trey.tfmgpetro.Hands.busy(p)) wrong.append(id).append(' '); }
        check.accept("hand: tools for the block get the click, swords and ingots do not " + wrong, wrong.isEmpty());

        // a foundation taken away under a finished tower gives one head, and a tower standing above keeps standing
        TowerBlockEntity t = TowerBlockEntity.raise(l, o, 3, 6, 2, false), high = TowerBlockEntity.raise(l, o.above(20), 3, 6, 2, false);
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        l.destroyBlock(o.offset(1, 0, 2), true);
        t.tick();
        int heads = 0;
        for (BlockPos q : BlockPos.betweenClosed(o, o.offset(2, 12, 2))) if (l.getBlockState(q).is(Units.HEAD.get())) heads++;
        int lie = l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(12)).stream().filter(e -> e.getItem().is(Units.HEAD.get().asItem())).mapToInt(e -> e.getItem().getCount()).sum();
        high.tick();
        check.accept("hand: a tower that loses its base gives back one head, not nine: " + heads + " + " + lie + "; the one above it stands", heads == 0 && lie == 1 && high.complete() && TowerBlock.size(l.getBlockState(o.above(21))) == 3);
        clear(l, o);
        clear(l, o.above(20));

        // the chunk of the corner goes and comes back while a pipe further on stays: what it holds on to must work again
        t = TowerBlockEntity.raise(l, o, 3, 14, 2, true);
        BlockPos port = o.offset(1, 5, 0);
        var pipe = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, l, port, Direction.NORTH);
        int before = pipe.getCapability() == null ? -1 : pipe.getCapability().fill(Job.of("tfmg:crude_oil", 100), IFluidHandler.FluidAction.EXECUTE);
        t = (TowerBlockEntity) reload(l, o);
        t.tick();
        int after = pipe.getCapability() == null ? -1 : pipe.getCapability().fill(Job.of("tfmg:crude_oil", 100), IFluidHandler.FluidAction.EXECUTE);
        boolean tower = before == 100 && after == 100 && t.feed.getFluidAmount() == 200;
        clear(l, o);
        l.setBlock(o, Units.of(UnitKind.COOLING).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(o);
        u.grow(2);
        u.seconds(1);
        UnitPort in = u.ports().getFirst();
        BlockPos wall = o.above(3).relative(Direction.NORTH.getCounterClockWise());
        var feed = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, l, u.at(in), u.side(in.face()));
        var chute = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, l, wall, Direction.UP);
        var old = chute.getCapability();
        feed.getCapability();
        u = (UnitBlockEntity) reload(l, o);
        ItemStack shells = new ItemStack(Units.SHELL.get(), 10);
        boolean refuses = old != null && old.insertItem(0, shells, false).getCount() == 10; // or they would be gone
        u.seconds(1);
        int water = feed.getCapability() == null ? -1 : feed.getCapability().fill(Job.of("warm_water", 100), IFluidHandler.FluidAction.EXECUTE);
        boolean takes = chute.getCapability() != null && chute.getCapability() != old && chute.getCapability().insertItem(0, shells, false).isEmpty();
        check.accept("hand: pipes and hoppers go on after the chunk of a machine was away: " + before + " " + after + " " + water + " " + refuses + takes, tower && water == 100 && refuses && takes);

        // a full stack of shells waiting must not keep the part out they are waiting for
        clear(l, o);
        l.setBlock(o, Units.of(UnitKind.COOLING).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        u = (UnitBlockEntity) l.getBlockEntity(o);
        var hatch = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
        for (int i = 0; i < 40; i++) { hatch.insertItem(0, new ItemStack(Units.SHELL.get(), 64), false); u.feedLayer(); }
        boolean stuck = u.sections() == 0 && u.layers() == 7, full = true;
        for (int i = 0; i < hatch.getSlots(); i++) full &= hatch.getStackInSlot(i).getCount() >= hatch.getSlotLimit(i);
        ItemStack fan = new ItemStack(Units.part("industrial_fan"));
        boolean sim = false;
        for (int i = 0; i < hatch.getSlots(); i++) sim |= hatch.insertItem(i, fan, true).isEmpty();
        for (int i = 0; i < hatch.getSlots() && !fan.isEmpty(); i++) fan = hatch.insertItem(i, fan, false);
        check.accept("hand: with 64 shells waiting a hopper still brings the fan: " + hatch.getStackInSlot(0).getCount() + " " + full + sim, stuck && !full && sim && fan.isEmpty() && u.sections() == 1);
        clear(l, o);
        UnitBlockEntity.testing = false;
    }

    /** As if only its own chunk had been away. */
    private static net.minecraft.world.level.block.entity.BlockEntity reload(ServerLevel l, BlockPos o) {
        var old = l.getBlockEntity(o);
        var tag = old.saveWithFullMetadata(l.registryAccess());
        BlockState s = l.getBlockState(o);
        old.onChunkUnloaded();
        l.removeBlockEntity(o);
        var now = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(o, s, tag, l.registryAccess());
        l.setBlockEntity(now);
        now.onLoad();
        return now;
    }

    private static void clear(ServerLevel l, BlockPos o) {
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-9, -1, -9), o.offset(12, 18, 12))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(30)).forEach(net.minecraft.world.entity.Entity::discard);
    }

    private HandSelfTest() {}
}
