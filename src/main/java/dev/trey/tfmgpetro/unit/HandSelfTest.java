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

    private static void wrench(FakePlayer p, ServerLevel l, BlockPos at, Vec3 where, Direction face) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"))));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(where), face, at, false));
    }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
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
                if (!l.getBlockState(q).isAir() || d == Direction.NORTH && id.endsWith("battery_cabinet") || d == Direction.WEST && id.endsWith("small_motor")) continue; // there is a dial of Create there, and for a fake player it is as large as the side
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

        // shells clicked on the floor beside a machine under construction go into it; sneaking, or farther off, they are blocks like any other
        for (int x = -16; x <= 16; x++) for (int z = -10; z <= 10; z++) l.setBlock(o.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        l.setBlock(o, block("tfmgpetro:cooling_tower").defaultBlockState(), 3);
        if (l.getBlockEntity(o) instanceof UnitBlockEntity u) {
            AABB room = u.next();
            BlockPos near = BlockPos.containing(room.minX - 1, o.getY() - 1, room.getCenter().z), far = near.west(3);
            java.util.function.BiConsumer<BlockPos, Boolean> click = (q, sneak) -> {
                p.setShiftKeyDown(sneak);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Units.SHELL.get(), 64));
                p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(q).add(0, 0.5, 0), Direction.UP, q, false));
                p.setShiftKeyDown(false);
            };
            click.accept(near, false);
            boolean in = u.layers() == 1 && l.getBlockState(near.above()).isAir();
            click.accept(near, true);
            boolean sneaked = u.layers() == 1 && l.getBlockState(near.above()).is(Units.SHELL.get());
            click.accept(far, false);
            boolean apart = u.layers() == 1 && l.getBlockState(far.above()).is(Units.SHELL.get());
            check.accept("hand: a shell clicked beside a machine goes into it " + in + ", sneaking it stays a block " + sneaked + ", so it does farther off " + apart, in && sneaked && apart);
        } else check.accept("hand: a shell clicked beside a machine goes into it: no machine", false);
        clear(l, o);
        for (int x = -16; x <= 16; x++) for (int y = -1; y <= 8; y++) for (int z = -10; z <= 10; z++) l.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);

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
        BigPipeBlock.lay(l, o.offset(6, 1, -2), Units.STEEL_PIPE.get(), Direction.SOUTH, 0);
        boolean flange = l.getCapability(Capabilities.FluidHandler.BLOCK, o.offset(5 + 1, 1, -1), Direction.NORTH) != null;
        int fed = l.getCapability(Capabilities.FluidHandler.BLOCK, o.offset(6, 1, -2), Direction.NORTH) instanceof IFluidHandler h ? h.fill(Job.of("tfmg:crude_oil", 7000), IFluidHandler.FluidAction.EXECUTE) : -1;
        check.accept("hand: a big pipe on the way in of a tower feeds it: " + fed + " " + flange, flange && fed == 7000 && glass.feed.getFluidAmount() == 7000);
        for (BlockPos q : BlockPos.betweenClosed(o, o.offset(6, 2, 0))) if (BigPipeBlock.is(l.getBlockState(q))) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(o.offset(6, 1, -2), Blocks.AIR.defaultBlockState(), 3);
        TowerSelfTest.wipe(l, o.offset(5, 0, -1));
        clear(l, o);

        // second playtest: a tank that comes after the pipe is joined like one that was there before
        for (int i = 0; i < 3; i++) BigPipeBlock.lay(l, o.east(i), Units.STEEL_PIPE.get(), Direction.EAST, 0);
        BigPipes.at(l, o);
        l.setBlock(o.east(3), block("create:fluid_tank").defaultBlockState(), 3);
        l.setBlock(o.west(), block("create:fluid_tank").defaultBlockState(), 3);
        var late = BigPipes.at(l, o);
        int got = l.getCapability(Capabilities.FluidHandler.BLOCK, o, Direction.WEST) instanceof IFluidHandler h ? h.fill(Job.of("tfmg:kerosene", 900), IFluidHandler.FluidAction.EXECUTE) : -1;
        check.accept("hand: a tank put on the open end of a big pipe that lies there already is filled through it: " + (late == null ? 0 : late.ends()) + " ends, " + got, late != null && late.ends() == 2 && got == 900);
        BlockState a = l.getBlockState(o), b = l.getBlockState(o.east());
        check.accept("hand: flanges only where a big pipe meets something else: " + a.getValue(BigPipeBlock.NODE) + " " + b.getValue(BigPipeBlock.NODE), a.getValue(BigPipeBlock.NODE) == BigPipeBlock.Rims.LOW && b.getValue(BigPipeBlock.NODE) == BigPipeBlock.Rims.NONE);

        // a tank above a line is joined; the wrench lets go of it, once with a window, once near the edge, and it stays off
        BlockPos mid = o.east();
        l.setBlock(mid.above(), block("create:fluid_tank").defaultBlockState(), 3);
        boolean tee = l.getBlockState(mid).getValue(BigPipeBlock.ARM.get(Direction.UP));
        wrench(p, l, mid, new Vec3(0, 0, -0.5), Direction.NORTH);
        l.setBlock(mid.south(), block("create:fluid_tank").defaultBlockState(), 3);
        BlockState pane = l.getBlockState(mid);
        boolean window = pane.getValue(BigPipeBlock.GLASS) && !pane.getValue(BigPipeBlock.ARM.get(Direction.UP)) && !pane.getValue(BigPipeBlock.ARM.get(Direction.SOUTH)) && pane.getValue(BigPipeBlock.ARM.get(Direction.EAST)) && BigPipes.at(l, o).size() == 3 && BigPipes.at(l, o).ends() == 2;
        l.setBlock(mid.south(), Blocks.AIR.defaultBlockState(), 3);
        wrench(p, l, mid, new Vec3(0, 0, -0.5), Direction.NORTH);
        boolean back = !l.getBlockState(mid).getValue(BigPipeBlock.GLASS) && l.getBlockState(mid).getValue(BigPipeBlock.ARM.get(Direction.UP));
        wrench(p, l, mid, new Vec3(0, 0.45, -0.5), Direction.NORTH);
        l.setBlock(mid.north(), Blocks.STONE.defaultBlockState(), 3);
        l.setBlock(mid.north(), Blocks.AIR.defaultBlockState(), 3);
        boolean cut = !l.getBlockState(mid).getValue(BigPipeBlock.ARM.get(Direction.UP)) && BigPipes.at(l, o).ends() == 2;
        wrench(p, l, mid, new Vec3(0, 0.45, -0.5), Direction.NORTH);
        boolean pane2 = cut && l.getBlockState(mid).getValue(BigPipeBlock.GLASS);
        check.accept("hand: a wrench on a big pipe under a tank makes a window and lets go, or takes one side off for good: " + tee + window + back + cut + pane2, tee && window && back && cut && pane2);
        clear(l, o);

        // the last pipe makes room for a terminal
        l.setBlock(o, block("create:fluid_tank").defaultBlockState(), 3);
        l.setBlock(o.east(), block("tfmgpetro:pipeline_terminal").defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        for (int i = 2; i < 6; i++) l.setBlock(o.east(i), block("tfmgpetro:pipeline").defaultBlockState(), 3);
        l.setBlock(o.east(6), block("create:fluid_tank").defaultBlockState(), 3);
        p.moveTo(o.getX() + 4.5, o.getY(), o.getZ() + 3, 180, 0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block("tfmgpetro:pipeline_terminal")));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(o.east(4)).relative(Direction.SOUTH, 0.5), Direction.SOUTH, o.east(4), false));
        check.accept("hand: a line laid right up to a tank gives its last pipe up for the terminal: " + l.getBlockState(o.east(5)), l.getBlockState(o.east(5)).is(block("tfmgpetro:pipeline_terminal")) && l.getBlockState(o.east(5)).toString().contains("facing=west"));
        for (int i = 6; i >= 0; i--) l.setBlock(o.east(i), Blocks.AIR.defaultBlockState(), 3);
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
        BlockPos port = o.offset(1, 1, 0);
        l.setBlock(port.north(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("create:mechanical_pump")).defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.SOUTH), 3);
        var pipe = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, l, port, Direction.NORTH);
        int before = pipe.getCapability() == null ? -1 : pipe.getCapability().fill(Job.of("tfmg:crude_oil", 100), IFluidHandler.FluidAction.EXECUTE);
        t = (TowerBlockEntity) reload(l, o);
        t.tick();
        int after = pipe.getCapability() == null ? -1 : pipe.getCapability().fill(Job.of("tfmg:crude_oil", 100), IFluidHandler.FluidAction.EXECUTE);
        boolean tower = before == 100 && after == 100 && t.feed.getFluidAmount() == 200;
        l.setBlock(port.north(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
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

        tower(l, o, p, check);
        UnitBlockEntity.testing = UnitBlockEntity.pushing = false;
    }

    private static void tower(ServerLevel l, BlockPos o, FakePlayer p, BiConsumer<String, Boolean> check) {
        // two opposite corners make a whole base; a shell on one that is not whole says so and stays in the hand; sneaking lays single blocks
        for (int x = -2; x <= 8; x++) for (int z = -2; z <= 8; z++) l.setBlock(o.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        java.util.function.BiConsumer<BlockPos, ItemStack> on = (q, what) -> { p.setItemInHand(InteractionHand.MAIN_HAND, what); p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(q).add(0, 0.5, 0), Direction.UP, q, false)); };
        p.moveTo(o.getX() - 5, o.getY(), o.getZ() - 5, 0, 0);
        on.accept(o.below(), Units.BASE.toStack(16));
        int left = p.getMainHandItem().getCount();
        BlockPos other = o.offset(2, -1, 2);
        var hit = new BlockHitResult(other.getCenter().add(0, 0.5, 0), Direction.UP, other, false);
        p.setItemInHand(InteractionHand.OFF_HAND, Units.BASE.toStack(9));
        p.gameMode.useItemOn(p, l, p.getOffhandItem(), InteractionHand.OFF_HAND, hit);
        check.accept("hand: the other corner spends eight offhand bases and none from the main hand", p.getOffhandItem().getCount() == 1 && p.getMainHandItem().getCount() == left && l.getBlockState(o.offset(1, 0, 1)).is(Units.BASE.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        // Create's own Deployer, as it does it: above the corner that is missing, looking down
        l.removeBlock(o, false);
        l.removeBlock(o.offset(1, 0, 1), false);
        var deployer = new com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer(l, null);
        deployer.setItemInHand(InteractionHand.MAIN_HAND, Units.BASE.toStack(8));
        deployer.setXRot(90);
        try {
            Class<?> mode = Class.forName("com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity$Mode");
            var act = com.simibubi.create.content.kinetics.deployer.DeployerHandler.class.getDeclaredMethod("activate", deployer.getClass(), Vec3.class, BlockPos.class, Vec3.class, mode);
            act.setAccessible(true);
            act.invoke(null, deployer, Vec3.atCenterOf(o.above(2)), o, new Vec3(0, -1, 0), mode.getEnumConstants()[1]);
        } catch (ReflectiveOperationException e) { dev.trey.tfmgpetro.TfmgPetro.LOG.error("deployer", e); }
        check.accept("hand: a deployer fills only the two missing bases and pays for both: " + deployer.getMainHandItem().getCount() + " left", deployer.getMainHandItem().getCount() == 6 && l.getBlockState(o).is(Units.BASE.get()) && l.getBlockState(o.offset(1, 0, 1)).is(Units.BASE.get()));
        l.setBlock(o, Units.BASE.get().defaultBlockState(), 3);
        for (BlockPos q : BlockPos.betweenClosed(o, o.offset(2, 0, 2))) if (!q.equals(o)) l.removeBlock(q, false);
        on.accept(o, Units.SHELL.toStack(64));
        boolean kept = left == 15 && p.getMainHandItem().getCount() == 64 && l.getBlockState(o.above()).isAir();
        p.setShiftKeyDown(true);
        on.accept(o.offset(3, -1, 3), Units.BASE.toStack(15));
        boolean single = p.getMainHandItem().getCount() == 14;
        p.setShiftKeyDown(false);
        l.setBlock(o.offset(3, 0, 3), Blocks.AIR.defaultBlockState(), 3);
        on.accept(o.offset(3, -1, 3), Units.BASE.toStack(14));
        boolean few = p.getMainHandItem().getCount() == 13;
        l.setBlock(o.offset(3, 0, 3), Blocks.AIR.defaultBlockState(), 3);
        on.accept(o.offset(3, -1, 3), Units.BASE.toStack(15));
        boolean none = p.getMainHandItem().isEmpty();
        TowerBlockEntity.found(l, o.offset(1, 0, 1));
        boolean four = UnitIndex.of(l).get(o.offset(2, 0, 2)) instanceof TowerBlockEntity b && b.size() == 4;
        check.accept("hand: two corners make a tower base " + none + four + ", with too few in the hand " + few + " or sneaking " + single + " only one block; a shell waits for the whole base " + kept, none && four && few && single && kept);
        clear(l, o);

        // the walkway stays when an output goes on the wall there, and leaves out only the block a pump stands in; a flange goes with its pipe
        TowerBlockEntity w = TowerBlockEntity.raise(l, o, 4, 14, 3, false);
        BlockPos tap = o.offset(3, 8, 1);
        boolean before = l.getBlockState(tap).getValue(TowerBlock.Shell.BAND) == TowerBlock.Shell.Band.DECK;
        l.setBlock(tap, Units.OUTLET.get().defaultBlockState(), 3);
        w.scan();
        boolean on1 = l.getBlockState(tap).getValue(TowerBlock.Outlet.DECK), beside = l.getBlockState(o.offset(3, 8, 2)).getValue(TowerBlock.Shell.BAND) == TowerBlock.Shell.Band.DECK;
        l.setBlock(tap.east(), block("create:mechanical_pump").defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.EAST), 3);
        if (w.look) w.scan();
        boolean off1 = !l.getBlockState(tap).getValue(TowerBlock.Outlet.DECK) && l.getBlockState(o.offset(3, 8, 2)).getValue(TowerBlock.Shell.BAND) == TowerBlock.Shell.Band.DECK;
        l.setBlock(tap.east(), Blocks.AIR.defaultBlockState(), 3);
        if (w.look) w.scan();
        boolean back1 = l.getBlockState(tap).getValue(TowerBlock.Outlet.DECK);
        BlockPos in = o.offset(3, 2, 2);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(block("create:fluid_pipe"), 2));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(in).relative(Direction.EAST, 0.4), Direction.EAST, in, false));
        boolean port = TowerBlock.Shell.look(l.getBlockState(in)) == TowerBlock.Shell.Look.PORT && !l.getBlockState(in.east()).isAir();
        l.setBlock(in.east(), Blocks.AIR.defaultBlockState(), 3);
        boolean gone = TowerBlock.Shell.look(l.getBlockState(in)) == TowerBlock.Shell.Look.WALL;
        check.accept("hand: a walkway " + before + " stays at an output " + on1 + beside + ", makes room for a pump " + off1 + " and comes back " + back1 + "; a flange is there " + port + " as long as its pipe " + gone, before && on1 && beside && off1 && back1 && port && gone);
        clear(l, o);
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
