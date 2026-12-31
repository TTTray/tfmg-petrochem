package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.UUID;
import java.util.function.BiConsumer;

/** A tower put up block by block by a player, and then what it does. */
final class TowerSelfTest {
    private static FakePlayer p;

    private static void click(ServerLevel l, BlockPos at, Direction side) {
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5), side, at, false));
    }
    private static void hold(ItemStack s) { p.setItemInHand(InteractionHand.MAIN_HAND, s); }
    private static int held() { return p.getMainHandItem().getCount(); }
    private static TowerBlockEntity at(ServerLevel l, BlockPos o) { return UnitIndex.of(l).get(o) instanceof TowerBlockEntity t ? t : null; }
    static int fill(ServerLevel l, TowerBlockEntity t, String fluid, int n) { return t.tankFor(Job.of(fluid, 1), false) instanceof net.neoforged.neoforge.fluids.capability.templates.FluidTank x ? x.fill(Job.of(fluid, n), IFluidHandler.FluidAction.EXECUTE) : 0; }

    /** What the owner ran into: every product has a flange of its own, leftovers of another feed do not stop it, few trays make a simple split. */
    private static void outlets(ServerLevel l, BlockPos o, BiConsumer<String, Boolean> check) {
        StringBuilder no = new StringBuilder(), cuts = new StringBuilder();
        for (Job j : Job.all(l, UnitKind.COLUMN)) {
            if (j.like().isEmpty()) continue;
            int trays = Math.min(24, Math.max(2, j.blocks() / 3));
            TowerBlockEntity t = TowerBlockEntity.raise(l, o, 3, trays * 2 + 1, 2, false);
            t.feed.setFluid(j.like().getFirst().copyWithAmount(16_000));
            t.cool.setFluid(Job.of(j.cold() ? "chilled_coolant" : "minecraft:water", 16_000));
            t.seconds(3);
            java.util.Set<Integer> found = new java.util.HashSet<>();
            for (UnitPort p : t.ports()) if (p.role() == UnitPort.Role.OUT) found.add(p.out());
            if (found.size() < t.made().size() || t.taps().size() != found.size() || t.rate() == 0) no.append(j.like().getFirst().getHoverName().getString()).append(' ').append(found.size()).append(" of ").append(t.made().size()).append(" with ").append(t.trays()).append(" trays: ").append(t.look()).append(", ");
            wipe(l, o);
        }
        check.accept("tower: with the trays it needs every product has a flange of its own " + no, no.isEmpty());

        TowerBlockEntity t = TowerBlockEntity.raise(l, o, 3, 8, 3, false);
        t.feed.setFluid(Job.of("tfmg:crude_oil", 8000));
        t.cool.setFluid(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 16_000));
        t.seconds(3);
        int made = 0; for (var x : t.out) made += x.getFluidAmount();
        int kinds = t.made().size(), used = 8000 - t.feed.getFluidAmount();
        cuts.append(t.trays()).append(" trays make ").append(kinds).append(" cuts, ").append(made).append(" of ").append(used);
        for (var x : t.out) x.setFluid(Job.of("tfmg:propane", 57));
        t.seconds(2);
        boolean on = t.runs() && t.out[0].getFluid().getFluid() != Job.fluid("tfmg:propane");
        for (var x : t.out) x.setFluid(Job.of("tfmg:propane", 9000));
        t.seconds(1);
        boolean waits = !t.runs();
        wipe(l, o);
        check.accept("tower: a short one makes a simple split, 57 mB of something else are flushed out, 9 buckets are not: " + cuts + " " + on + waits, kinds >= 2 && kinds <= 3 && made > used / 2 && made <= used && on && waits);
    }

    /** Count what left a survival inventory for the page, including the two different kinds of output. */
    private static void plans(ServerLevel l, BlockPos o, BiConsumer<String, Boolean> check) {
        for (int size = 3; size <= 5; size++) {
            int layers = size == 3 ? 4 : size == 4 ? 14 : 20;
            int outputs = size == 3 ? 6 : size == 4 ? 5 : 2;
            var job = new Job(f -> true, 1000, java.util.Collections.nCopies(outputs, Job.of("tfmg:diesel", 100)), layers * 3, false, java.util.List.of());
            var plan = TowerPlan.of(UnitKind.COLUMN, job);
            var kit = plan.kit(size);
            p.getInventory().clearContent();
            int end = size - 1, mid = (size - 1) / 2;
            BlockPos other = o.offset(end, 0, end);
            l.setBlock(o.below(), Blocks.STONE.defaultBlockState(), 3);
            l.setBlock(other.below(), Blocks.STONE.defaultBlockState(), 3);
            hold(Units.BASE.toStack(kit.bases()));
            click(l, o.below(), Direction.UP);
            click(l, other.below(), Direction.UP);
            TowerBlockEntity.found(l, other);
            TowerBlockEntity t = at(l, o);
            if (t == null) { check.accept("tower plan: base " + size, false); wipe(l, o); continue; }
            boolean ok = held() == 0 && t.size() == size;
            int shells = 0, inside = 0;
            for (int y = 0; y < plan.rings(); y++) {
                hold(Units.SHELL.toStack(64));
                click(l, o.offset(mid, y, 0), y == 0 ? Direction.UP : Direction.NORTH);
                shells += 64 - held();
            }
            hold(Units.HATCH.toStack(kit.hatches()));
            click(l, o.offset(mid, 1, 0), Direction.NORTH);
            click(l, o.offset(mid, 2, 0), Direction.NORTH);
            ok &= held() == 0;
            for (int i = 0; i < layers; i++) {
                hold(Units.TRAY.toStack(64));
                if (i == 0) click(l, o.offset(end, 2, mid), Direction.WEST);
                else click(l, o.offset(1, plan.trays().get(i - 1), 1), Direction.UP);
                inside += 64 - held();
                ok &= t.tray(plan.trays().get(i));
            }
            hold(Units.HEAD.toStack(kit.heads()));
            click(l, o.offset(end, plan.rings(), mid), Direction.EAST);
            ok &= held() == 0 && t.height() == plan.rings() + 2;
            hold(Units.OUTLET.toStack(kit.outputs()));
            for (var tap : plan.outlets()) {
                if (tap.ring() > plan.rings()) click(l, o.offset(size / 2, tap.ring(), size / 2), Direction.UP);
                else click(l, o.offset(end, tap.ring(), mid), Direction.EAST);
            }
            t.scan();
            int returned = p.getInventory().countItem(Units.SHELL.get().asItem());
            ok &= held() == 0 && t.taps().size() == outputs && t.trays() == layers && shells == kit.shells() && inside == kit.inside() && returned == kit.returned();
            ok &= (size == 3) == (t.dome() != null);
            int previous = 0, drawn = 0;
            for (int i = 0; i < t.taps().size(); i++) {
                int ring = t.taps().get(i).ring();
                ok &= i < outputs && ring == plan.outlets().get(i).ring();
                drawn += plan.between(previous, ring);
                previous = ring;
            }
            check.accept("tower plan: " + size + " wide, " + drawn + " layers, " + t.taps().size() + " outputs, spent " + shells + " shells and " + inside + " trays, got " + returned + " back", ok && drawn == layers);
            wipe(l, o);
        }
        p.getInventory().clearContent();
    }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
        BlockPos o = new BlockPos(1000, 90, 700);
        for (int x = -16; x <= 48; x += 16) for (int z = -16; z <= 32; z += 16) l.getChunk(o.offset(x, 0, z));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "builder"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(o.getX() - 3.5, 90, o.getZ() + 0.5, 0, 0);

        plans(l, o.offset(0, 40, 0), check);
        outlets(l, o.offset(0, 40, 0), check);
        // the base: 3 x 3 closes, and grows to 4 x 4 as long as there is no wall on it
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) l.setBlock(o.offset(x, 0, z), Units.BASE.get().defaultBlockState(), 3);
        TowerBlockEntity.found(l, o.offset(1, 0, 1));
        boolean three = at(l, o) != null && at(l, o).size() == 3 && l.getBlockEntity(o) instanceof TowerBlockEntity;
        for (int i = 0; i < 4; i++) { l.setBlock(o.offset(3, 0, i), Units.BASE.get().defaultBlockState(), 3); if (i < 3) l.setBlock(o.offset(i, 0, 3), Units.BASE.get().defaultBlockState(), 3); }
        TowerBlockEntity.found(l, o.offset(3, 0, 3));
        TowerBlockEntity t = at(l, o);
        boolean four = t != null && t.size() == 4 && TowerBlock.size(l.getBlockState(o.offset(2, 0, 2))) == 4;
        t.seconds(1);
        check.accept("tower: base blocks close to a round foundation of 3 x 3, and of 4 x 4 when more are laid: " + t.look(), three && four && t.lacks() != null);

        // walls: one click a ring, from a stack
        hold(new ItemStack(Units.SHELL.get(), 64));
        click(l, o.offset(1, 0, 0), Direction.UP);
        int one = held();
        boolean round = t.rings() == 1 && t.complete() && l.getBlockState(o.offset(3, 1, 2)).getValue(Round.SIZE) == Round.Size.FOUR;
        for (int i = 1; i < 5; i++) click(l, o.offset(1, i, 0), Direction.NORTH);
        boolean five = t.rings() == 5 && held() == 4;
        hold(new ItemStack(Units.SHELL.get(), 5));
        click(l, o.offset(1, 5, 0), Direction.NORTH);
        boolean partly = t.rings() == 6 && !t.complete() && t.gap() != null && TowerBlock.size(l.getBlockState(o.offset(0, 6, 0))) == 0;
        t.seconds(1);
        String gap = t.look();
        hold(new ItemStack(Units.SHELL.get(), 64));
        click(l, o.offset(1, 6, 0), Direction.NORTH); // on a loose one of the open ring
        check.accept("tower: a click puts up a ring of 12 and it snaps round, half a stack leaves a gap and says where: " + gap + ", then " + held() + " left", one == 52 && round && five && partly && gap.contains("gap") && t.complete() && held() == 57);
        for (int i = 6; i < 12; i++) { hold(new ItemStack(Units.SHELL.get(), 64)); click(l, o.offset(0, i, 1), Direction.WEST); }
        hold(new ItemStack(Units.SHELL.get(), 64));
        click(l, o.offset(0, 3, 1), Direction.WEST);
        boolean far = t.rings() == 12;

        // a door, and room behind it
        hold(new ItemStack(Units.HATCH.get(), 2));
        click(l, o.offset(1, 1, 0), Direction.NORTH);
        click(l, o.offset(1, 2, 0), Direction.NORTH);
        hold(ItemStack.EMPTY);
        t.scan();
        boolean shut = !l.noCollision(p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(o.getX() + 1.5, o.getY() + 1, o.getZ() + 0.4));
        click(l, o.offset(1, 1, 0), Direction.NORTH);
        boolean door = l.getBlockState(o.offset(1, 2, 0)).getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN && l.getBlockState(o.offset(1, 2, 0)).getValue(TowerBlock.Hatch.LINK) == TowerBlock.Hatch.Link.DOWN;
        click(l, o.offset(1, 3, 0), Direction.NORTH); // nothing: only the wall is there
        hold(new ItemStack(Units.HATCH.get(), 1));
        click(l, o.offset(1, 3, 0), Direction.NORTH);
        hold(ItemStack.EMPTY);
        check.accept("tower: a hatch added to an open door is open too", l.getBlockState(o.offset(1, 3, 0)).is(Units.HATCH.get()) && l.getBlockState(o.offset(1, 3, 0)).getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN);
        l.setBlock(o.offset(1, 3, 0), Units.SHELL.get().defaultBlockState(), 3);
        t.scan();
        boolean way = true;
        for (double z = -0.6; z < 1.7; z += 0.1) way &= l.noCollision(p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(o.getX() + 1.5, o.getY() + 1, o.getZ() + z));
        check.accept("tower: only from near the top one builds on; two hatches make a door one can walk through: " + shut + door + way, far && shut && door && way && t.complete());

        // trays from inside, and the way up past them
        p.moveTo(o.getX() + 2, o.getY() + 1, o.getZ() + 2, 0, 0);
        hold(new ItemStack(Units.TRAY.get(), 3));
        click(l, o.offset(3, 3, 2), Direction.WEST);
        boolean few = t.trays() == 0 && held() == 3;
        hold(new ItemStack(Units.TRAY.get(), 64));
        click(l, o.offset(3, 3, 2), Direction.WEST);
        click(l, o.offset(3, 4, 2), Direction.WEST);
        boolean close = t.trays() == 1 && held() == 60 && t.tray(3);
        click(l, o.offset(1, 3, 1), Direction.UP);
        click(l, o.offset(3, 8, 2), Direction.WEST);
        click(l, o.offset(3, 10, 2), Direction.WEST);
        boolean trays = t.trays() == 4 && t.tray(6) && t.tray(8) && t.tray(10);
        boolean up = true;
        for (double y = 1; y < 11; y += 0.1) {
            BlockPos q = o.offset(0, (int) y, 1);
            up &= l.noCollision(p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(o.getX() + 0.9, o.getY() + y, o.getZ() + 1.5)) && l.getBlockState(q).getBlock().isLadder(l.getBlockState(q), l, q, p);
        }
        boolean stands = !l.getBlockState(o.offset(1, 3, 1)).getCollisionShape(l, o.offset(1, 3, 1), CollisionContext.empty()).isEmpty() && l.getBlockState(o.offset(3, 3, 2)).getValue(TowerBlock.Shell.TRAY);
        check.accept("tower: trays go in from inside, four at a time, not too close, the next one from the last; rungs lead up past them: " + few + close + trays + up, few && close && trays && up && stands);

        // the outputs, clicked onto the wall like Trey does it: one on every floor, and one on the head
        p.moveTo(o.getX() + 7, o.getY() + 1, o.getZ() + 1.5, 0, 0);
        hold(new ItemStack(Units.OUTLET.get(), 6));
        click(l, o.offset(0, 6, 1), Direction.WEST); // on the ladder
        int ladder = held();
        for (int y : new int[]{1, 3, 6, 9, 11}) click(l, o.offset(3, y, 1), Direction.EAST);
        int left = held();
        t.scan();
        check.accept("tower: outputs go on the wall, not on the ladder: " + ladder + " " + left + " " + t.taps(), ladder == 6 && left == 1 && t.taps().size() == 5 && l.getBlockState(o.offset(3, 6, 1)).is(Units.OUTLET.get()));

        // the head, and closed
        hold(new ItemStack(Units.HEAD.get(), 2));
        click(l, o.offset(0, 12, 1), Direction.WEST);
        t.seconds(1);
        boolean open = t.look().contains("hatch");
        hold(ItemStack.EMPTY);
        click(l, o.offset(1, 1, 0), Direction.NORTH);
        t.scan();
        hold(new ItemStack(Units.OUTLET.get(), 1));
        click(l, o.offset(2, 13, 2), Direction.UP);
        t.scan();
        t.seconds(1);
        check.accept("tower: one head closes the top; it waits while a hatch is open: " + t.look(), t.height() == 14 && open && t.lacks() == null);

        // heat, width, and what leaves where
        FluidStack crude = Job.all(l, UnitKind.COLUMN).stream().filter(j -> j.blocks() <= 12 && !j.cold()).max(java.util.Comparator.comparingInt(j -> j.out().size())).orElseThrow().like().getFirst();
        Job job = Job.all(l, UnitKind.COLUMN).stream().filter(j -> j.feed().test(crude)).findFirst().orElseThrow();
        int[] rate = new int[4];
        for (int i = 0; i < 4; i++) {
            BlockState b = i == 0 ? Blocks.AIR.defaultBlockState() : BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:blaze_burner")).defaultBlockState();
            if (i > 0) for (var v : b.getProperties()) if (v.getName().equals("blaze")) b = set(b, v, i == 1 ? "smouldering" : i == 2 ? "kindled" : "seething");
            for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) l.setBlock(o.offset(1 + x, -1, 1 + z), b, 3);
            for (var x : t.out) x.setFluid(FluidStack.EMPTY);
            t.back.setFluid(FluidStack.EMPTY);
            t.feed.setFluid(crude.copyWithAmount(8000));
            t.cool.setFluid(Job.of("minecraft:water", 8000));
            t.seconds(1);
            rate[i] = t.rate();
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] tower: {} makes {}, {}", crude, job.out(), t.look());
        check.accept("tower: burners under the base heat it: " + java.util.Arrays.toString(rate) + " mB per tick cold, smouldering, kindled and superheated", rate[0] == 20 && rate[2] == 40 && rate[3] == 60);

        // every output gives its own, heaviest at the bottom; nothing goes in there
        boolean order = job.out().size() == 6 && t.taps().size() == 6, none = true;
        for (int i = 0; i < t.taps().size() && order; i++) {
            var x = t.taps().get(i);
            IFluidHandler h = l.getCapability(Capabilities.FluidHandler.BLOCK, x.at(), x.out());
            order = h != null && h.getFluidInTank(0).is(job.out().get(i).getFluid());
            none &= h != null && h.fill(crude.copyWithAmount(100), IFluidHandler.FluidAction.SIMULATE) == 0;
        }
        check.accept("tower: six outputs give the six products of crude in order, and take nothing in: " + t.made(), order && none);

        // a pipe on the wall and a pump that comes to stand against it: ways in, which also give back the warm water
        hold(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:fluid_pipe")), 8));
        p.moveTo(o.getX() + 7, o.getY() + 1, o.getZ() + 1.5, 0, 0);
        BlockPos entry = o.offset(3, 7, 2), pumped = o.offset(3, 4, 2);
        click(l, entry, Direction.EAST);
        l.setBlock(pumped.east(), BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_pump")).defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.WEST), 3);
        t.scan();
        IFluidHandler in = l.getCapability(Capabilities.FluidHandler.BLOCK, entry, Direction.EAST), by = l.getCapability(Capabilities.FluidHandler.BLOCK, pumped, Direction.EAST);
        t.feed.setFluid(FluidStack.EMPTY);
        t.cool.setFluid(FluidStack.EMPTY);
        int fed = in == null ? -1 : in.fill(crude.copyWithAmount(100), IFluidHandler.FluidAction.EXECUTE), wet = by == null ? -1 : by.fill(Job.of("minecraft:water", 100), IFluidHandler.FluidAction.EXECUTE);
        t.back.setFluid(Job.of("warm_water", 500));
        boolean warm = in != null && in.drain(200, IFluidHandler.FluidAction.EXECUTE).is(Job.fluid("warm_water"));
        check.accept("tower: a pipe on the wall and a pump against it let feed and water in and warm water out: " + fed + " " + wet + " " + warm, fed == 100 && wet == 100 && warm && t.feed.getFluidAmount() == 100 && t.cool.getFluidAmount() == 100);

        // the wrong number: it stands still, says so, and uses nothing up
        ItemStack tool = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")));
        hold(tool);
        for (int y : new int[]{3, 6, 9, 11}) click(l, o.offset(3, y, 1), Direction.EAST);
        click(l, o.offset(2, 13, 2), Direction.UP);
        t.scan();
        t.feed.setFluid(crude.copyWithAmount(8000));
        t.cool.setFluid(Job.of("minecraft:water", 8000));
        t.seconds(3);
        boolean single = t.taps().size() == 1 && t.rate() == 0 && t.feed.getFluidAmount() == 8000 && t.look().contains("outputs") && l.getBlockState(o.offset(3, 1, 1)).getValue(TowerBlock.Outlet.WRONG), stays = l.getBlockState(o.offset(3, 6, 1)).is(Units.SHELL.get());
        String said = t.look();
        hold(new ItemStack(Units.OUTLET.get(), 6));
        click(l, o.offset(3, 3, 1), Direction.EAST);
        click(l, o.offset(3, 4, 1), Direction.EAST); // the same floor as the one below it
        t.scan();
        t.seconds(1);
        boolean near = t.rate() == 0 && t.feed.getFluidAmount() == 8000 && t.look().contains("between");
        hold(tool);
        click(l, o.offset(3, 4, 1), Direction.EAST);
        t.scan();
        t.seconds(1);
        boolean two = t.rate() > 0 && t.made().size() == 2 && !l.getBlockState(o.offset(3, 1, 1)).getValue(TowerBlock.Outlet.WRONG);
        check.accept("tower: one output is too few, two on one floor too near, two apart make two products; idle it uses no feed: " + single + stays + near + two + " " + said, single && stays && near && two);
        hold(new ItemStack(Units.OUTLET.get(), 6));
        for (int y : new int[]{6, 9, 11}) click(l, o.offset(3, y, 1), Direction.EAST);
        click(l, o.offset(2, 13, 2), Direction.UP);
        t.scan();

        // hot crude, buckets, and a walkway
        t.feed.setFluid(Job.of("hot_crude_oil", 8000));
        for (var x : t.out) x.setFluid(FluidStack.EMPTY);
        t.back.setFluid(FluidStack.EMPTY);
        t.cool.setFluid(Job.of("minecraft:water", 8000));
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) l.setBlock(o.offset(1 + x, -1, 1 + z), Blocks.AIR.defaultBlockState(), 3);
        t.seconds(1);
        int hot = t.rate();
        t.cool.setFluid(FluidStack.EMPTY);
        hold(new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
        click(l, o.offset(2, 5, 0), Direction.NORTH);
        boolean bucket = t.cool.getFluidAmount() == 1000 && p.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET);
        check.accept("tower: hot crude goes twice as fast without burners: " + hot + "; a bucket on the wall goes into it: " + bucket, hot == 80 && bucket);
        boolean own = false;
        for (int y = 1; y <= 12; y++) own |= l.getBlockState(o.offset(1, y, 3)).getValue(TowerBlock.Shell.BAND) == TowerBlock.Shell.Band.DECK;
        hold(new ItemStack(dev.trey.tfmgpetro.tank.LargeTanks.CATWALK.get(), 1));
        click(l, o.offset(1, 8, 3), Direction.SOUTH);
        t.scan();
        boolean blocked = l.getBlockState(o.offset(1, 8, 3)).getValue(TowerBlock.Shell.BAND) == TowerBlock.Shell.Band.DECK;
        check.accept("tower: it finds a free ring for its walkway, one can put one up or take it off: " + own + " " + blocked, own || blocked);
        l.setBlock(entry.east(), Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(pumped.east(), Blocks.AIR.defaultBlockState(), 3);

        hold(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"))));
        BlockPos pane = o.offset(2, 5, 0);
        click(l, pane, Direction.NORTH);
        boolean window = TowerBlock.Shell.look(l.getBlockState(pane)) == TowerBlock.Shell.Look.WINDOW;
        click(l, pane, Direction.NORTH);
        hold(new ItemStack(Blocks.STONE, 2));
        click(l, pane, Direction.NORTH);
        check.accept("tower: a wrench makes a window and a wall again, other blocks can be put on the wall", window && TowerBlock.Shell.look(l.getBlockState(pane)) == TowerBlock.Shell.Look.WALL && l.getBlockState(pane.north()).is(Blocks.STONE));
        l.setBlock(pane.north(), Blocks.AIR.defaultBlockState(), 3);

        // the lock, and what an open door does to a tower at work
        hold(new ItemStack(Units.HATCH.get(), 1));
        click(l, o.offset(0, 4, 1), Direction.WEST);
        click(l, o.offset(0, 4, 0), Direction.NORTH);
        boolean refused = held() == 1;
        ItemStack wrench = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")));
        BlockPos handle = o.offset(1, 2, 0);
        p.moveTo(o.getX() + 1.5, o.getY() + 1, o.getZ() - 2, 0, 0);
        for (var x : t.out) x.setFluid(FluidStack.EMPTY);
        t.back.setFluid(FluidStack.EMPTY);
        t.feed.setFluid(crude.copyWithAmount(16000));
        t.cool.setFluid(Job.of("minecraft:water", 16000));
        hold(wrench);
        click(l, handle, Direction.NORTH);
        hold(ItemStack.EMPTY);
        click(l, handle, Direction.NORTH);
        t.scan();
        t.seconds(1);
        boolean locked = l.getBlockState(o.offset(1, 1, 0)).getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.BOLTED && t.rate() > 0 && !t.tripped();
        hold(wrench);
        click(l, handle, Direction.NORTH);
        hold(ItemStack.EMPTY);
        t.scan();
        t.seconds(1);
        boolean stillRuns = t.rate() > 0;
        click(l, handle, Direction.NORTH);
        int full = t.feed.getFluidAmount();
        t.scan();
        t.seconds(1);
        int less = t.feed.getFluidAmount();
        boolean spills = t.tripped() && t.rate() == 0 && t.pours() && less < full && t.drop() >= 1 && t.look().contains("door");
        click(l, handle, Direction.NORTH);
        t.scan();
        t.seconds(2);
        boolean saved = t.feed.getFluidAmount() == less && !t.pours() && t.tripped() && t.rate() == 0;
        t.reset();
        t.seconds(1);
        boolean again = t.rate() > 0;
        click(l, handle, Direction.NORTH);
        t.scan();
        t.seconds(20);
        boolean dry = t.tanks().stream().allMatch(net.neoforged.neoforge.fluids.capability.templates.FluidTank::isEmpty) && !t.pours();
        hold(wrench);
        click(l, handle, Direction.NORTH);
        p.moveTo(o.getX() + 2, o.getY() + 1, o.getZ() + 2, 0, 0);
        hold(ItemStack.EMPTY);
        boolean barred = l.getBlockState(handle).getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.BOLTED;
        click(l, handle, Direction.SOUTH);
        boolean escaped = barred && l.getBlockState(handle).getValue(TowerBlock.Hatch.DOOR) == TowerBlock.Hatch.Door.OPEN;
        click(l, handle, Direction.SOUTH);
        t.reset();
        t.scan();
        t.feed.setFluid(crude.copyWithAmount(8000));
        t.cool.setFluid(Job.of("minecraft:water", 8000));
        t.seconds(1);
        check.accept("tower: a wrench bolts the door; opened at work it pours out, trips the tower and empties it, shut in time the rest stays: " + refused + locked + stillRuns + spills + saved + again + dry + escaped + " " + full + " to " + less + ", " + t.look(), refused && locked && stillRuns && spills && saved && again && dry && escaped);

        // kept when saved
        var tag = t.saveWithFullMetadata(l.registryAccess());
        TowerBlockEntity copy = (TowerBlockEntity) net.minecraft.world.level.block.entity.BlockEntity.loadStatic(o, l.getBlockState(o), tag, l.registryAccess());
        check.accept("tower: size, trays, chosen flanges and contents survive a save", copy != null && copy.rings() == 12 && copy.trays() == 4 && copy.height() == 14 && copy.out[0].getFluidAmount() == t.out[0].getFluidAmount() && copy.feed.getFluidAmount() == t.feed.getFluidAmount());

        // what the goggles say changes with the block, not a second later, or never for whoever stands on top of a tall one
        {
            BlockPos q = o.offset(24, 0, 0);
            TowerBlockEntity c = TowerBlockEntity.raise(l, q, 4, 14, 3, false);
            c.suits = false;
            BlockPos top = q.offset(1, 15, 1);
            l.setBlock(top, Blocks.AIR.defaultBlockState(), 3);
            c.scan();
            c.testSecond();
            String without = c.status().getString();
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) l.setBlock(q.offset(x, 15, z), Units.HEAD.get().defaultBlockState(), 3); // it comes off and goes on as one
            c.scan();
            String with = c.status().getString(), head = Component.translatable("tfmgpetro.tower.next_head", 4).getString();
            c.testSecond();
            check.accept("tower: goggles notice the head at once: " + without + " / " + with + " / " + c.status().getString(), without.equals(head) && !with.equals(head));
            BlockPos wall = q.offset(3, 5, 1), at = wall.east();
            BlockState away = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_pump")).defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.EAST);
            l.setBlock(at, away, 3);
            c.scan();
            String no = c.waits().getString();
            l.setBlock(at, away.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.WEST), 3);
            c.scan();
            String yes = c.waits().getString();
            check.accept("tower: says which pump points the wrong way while it is empty: " + no + " / " + yes, no.contains(at.toShortString()) && !yes.contains(at.toShortString()));
            // being sent to players must not change anything: a block changed then silences its chunk
            c.feed.setFluid(crude.copyWithAmount(4000));
            c.scan();
            boolean unsettled = !c.settled();
            c.getUpdateTag(l.registryAccess());
            check.accept("tower: sending it to players leaves everything as it is", unsettled && !c.settled());
            c.feed.setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);
            // the pump stood there first, the wall comes after it
            l.setBlock(wall, Blocks.AIR.defaultBlockState(), 3);
            c.scan();
            l.setBlock(wall, Units.SHELL.get().defaultBlockState(), 3);
            c.scan();
            c.scan();
            check.accept("tower: a wall put behind a pump that is there already lets it in", TowerBlock.Shell.look(l.getBlockState(wall)) == TowerBlock.Shell.Look.PORT && l.getCapability(Capabilities.FluidHandler.BLOCK, wall, Direction.EAST) != null);
            // a way in without anything on it, as older worlds have them
            BlockPos bare = q.offset(1, 2, 0);
            l.setBlock(bare, l.getBlockState(bare).setValue(TowerBlock.Shell.LOOK, TowerBlock.Shell.Look.PORT), 2);
            c.loadWithComponents(c.saveWithoutMetadata(l.registryAccess()), l.registryAccess());
            c.scan();
            c.scan();
            check.accept("tower: a spare way in turns back into wall, one with a pump stays", TowerBlock.Shell.look(l.getBlockState(bare)) == TowerBlock.Shell.Look.WALL && TowerBlock.Shell.look(l.getBlockState(wall)) == TowerBlock.Shell.Look.PORT);
            l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            wipe(l, q);
        }

        // a tower from before the outputs were blocks: what had a pipe on it goes on giving what it gave
        {
            BlockPos q = o.offset(24, 0, 0);
            TowerBlockEntity c = TowerBlockEntity.raise(l, q, 4, 14, 3, false);
            BlockState pump = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:mechanical_pump")).defaultBlockState();
            var looks = net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
            for (int y : new int[]{1, 2, 5, 8, 11, 14}) TowerBlock.Shell.look(l, q.offset(3, y, 1), l.getBlockState(q.offset(3, y, 1)), TowerBlock.Shell.Look.PORT);
            for (int y : new int[]{1, 2, 5, 11}) l.setBlock(q.offset(4, y, 1), pump.setValue(looks, Direction.EAST), 3); // nothing on 8, that one was not wanted
            l.setBlock(q.offset(2, 16, 2), pump.setValue(looks, Direction.UP), 3);
            l.setBlock(q.offset(1, 1, -1), pump.setValue(looks, Direction.SOUTH), 3);
            c.feed.setFluid(crude.copyWithAmount(8000));
            c.seconds(1);
            var was = c.saveWithoutMetadata(l.registryAccess());
            for (String k : new String[]{"Outputs", "Dome", "Decks", "Bare"}) was.remove(k);
            c.suits = false;
            for (var x : c.taps()) if (x.at().equals(c.dome())) c.dome(false); else TowerBlock.Outlet.off(l, x.at(), null);
            c.loadWithComponents(was, l.registryAccess());
            c.scan();
            StringBuilder rings = new StringBuilder();
            for (var x : c.taps()) rings.append(x.ring()).append(' ');
            boolean feeds = l.getCapability(Capabilities.FluidHandler.BLOCK, q.offset(1, 1, 0), Direction.NORTH) != null, plain = TowerBlock.Shell.look(l.getBlockState(q.offset(3, 8, 1))) == TowerBlock.Shell.Look.WALL;
            check.accept("tower: an old one keeps its products where pipes are: rings " + rings + feeds + plain, rings.toString().equals("1 2 5 11 15 ") && feeds && plain);
            for (int y : new int[]{1, 2, 5, 11}) l.setBlock(q.offset(4, y, 1), Blocks.AIR.defaultBlockState(), 3);
            l.setBlock(q.offset(2, 16, 2), Blocks.AIR.defaultBlockState(), 3);
            wipe(l, q);
        }

        // what it costs
        long ns = System.nanoTime();
        for (int i = 0; i < 20_000; i++) t.tick();
        ns = System.nanoTime() - ns;
        long sc = System.nanoTime();
        for (int i = 0; i < 50; i++) t.scan();
        TfmgPetro.LOG.info("[tfmgpetro selftest] tower: {} ns per tick, {} us to look it over once after a block changed", ns / 20_000, (System.nanoTime() - sc) / 50_000);

        // broken
        l.destroyBlock(o.offset(3, 5, 2), true);
        t.tick();
        t.seconds(1);
        boolean stops = !t.runs() && t.gap() != null && t.out[0].getFluidAmount() > 0 && t.trays() == 4;
        l.destroyBlock(o.offset(1, 13, 1), true);
        t.tick();
        int heads = count(l, o, Units.HEAD.get().asItem());
        boolean off = t.height() == 13 && l.getBlockState(o.offset(2, 13, 2)).isAir();
        l.destroyBlock(o.offset(2, 0, 3), true);
        t.tick();
        boolean loose = at(l, o) == null && l.getBlockState(o).is(Units.BASE.get()) && TowerBlock.size(l.getBlockState(o.offset(0, 3, 0))) == 0;
        check.accept("tower: a hole stops it but loses nothing, the head comes off in one piece, without its base it is a heap of blocks: " + stops + off + heads + loose, stops && off && heads == 1 && loose);
        wipe(l, o);

        // the tall ones: ethylene wants 20 trays
        for (int n = 3; n <= 5; n++) {
            BlockPos q = o.offset(12 * (n - 2), 0, 0);
            TowerBlockEntity c = TowerBlockEntity.raise(l, q, n, 40, 2, false);
            c.feed.setFluid(Job.of("c2_cut", 8000));
            c.cool.setFluid(Job.of("chilled_coolant", 8000));
            c.seconds(1);
            String no = c.look();
            for (int x = 1; x < n - 1; x++) for (int z = 1; z < n - 1; z++) { l.setBlock(q.offset(x, 40, z), Units.TRAY.get().defaultBlockState(), 3); }
            c.scan();
            c.seconds(1);
            check.accept("tower: the ethylene splitter wants 20 trays; " + n + " x " + n + " does " + c.rate() + " mB per tick: " + no, no.contains("trays") && c.trays() == 20 && c.rate() == (n == 3 ? 20 : n == 4 ? 40 : 80));
            wipe(l, q);
        }
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
        UnitBlockEntity.testing = UnitBlockEntity.pushing = false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState set(BlockState b, net.minecraft.world.level.block.state.properties.Property p, String v) { return (BlockState) p.getValue(v).map(x -> b.setValue(p, (Comparable) x)).orElse(b); }
    private static int count(ServerLevel l, BlockPos o, net.minecraft.world.item.Item i) { return l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(20)).stream().filter(e -> e.getItem().is(i)).mapToInt(e -> e.getItem().getCount()).sum(); }
    static void wipe(ServerLevel l, BlockPos o) { for (int y = 80; y >= -1; y--) for (int x = -1; x < 6; x++) for (int z = -1; z < 6; z++) if (!l.getBlockState(o.offset(x, y, z)).isAir()) l.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2); }
    private TowerSelfTest() {}
}
