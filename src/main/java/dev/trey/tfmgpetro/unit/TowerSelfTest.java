package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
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
            for (UnitPort p : t.ports()) if (p.role() == UnitPort.Role.OUT && (p.face() == UnitPort.Face.RIGHT || p.face() == UnitPort.Face.TOP)) found.add(p.out());
            if (found.size() < t.made().size()) no.append(j.like().getFirst().getHoverName().getString()).append(' ').append(found.size()).append(" of ").append(t.made().size()).append(" with ").append(t.trays()).append(" trays, ");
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

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
        BlockPos o = new BlockPos(1000, 90, 700);
        for (int x = -16; x <= 48; x += 16) for (int z = -16; z <= 32; z += 16) l.getChunk(o.offset(x, 0, z));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "builder"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(o.getX() - 3.5, 90, o.getZ() + 0.5, 0, 0);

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

        // the head, and closed
        hold(new ItemStack(Units.HEAD.get(), 2));
        click(l, o.offset(0, 12, 1), Direction.WEST);
        t.seconds(1);
        boolean open = t.look().contains("hatch");
        hold(ItemStack.EMPTY);
        click(l, o.offset(1, 1, 0), Direction.NORTH);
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

        // a pipe on the wall: a flange that gives what is made at its height
        ItemStack pipe = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:fluid_pipe")), 8);
        hold(pipe);
        p.moveTo(o.getX() + 7, o.getY() + 1, o.getZ() + 1.5, 0, 0);
        BlockPos low = o.offset(3, 2, 1), high = o.offset(3, 11, 1), top = o.offset(3, 12, 1);
        for (BlockPos q : new BlockPos[]{low, high, top}) click(l, q, Direction.EAST);
        t.scan();
        boolean joined = true;
        for (BlockPos q : new BlockPos[]{low, high, top}) joined &= l.getBlockState(q.east()).getBlock() instanceof com.simibubi.create.content.fluids.pipes.FluidPipeBlock && l.getBlockState(q.east()).getValue(net.minecraft.world.level.block.PipeBlock.WEST) && com.simibubi.create.content.fluids.FluidPropagator.hasFluidCapability(l, q, Direction.EAST);
        FluidStack heavy = give(l, low), light = give(l, high), ret = give(l, top), dome = l.getCapability(Capabilities.FluidHandler.BLOCK, o.offset(2, 13, 2), Direction.UP).getFluidInTank(0);
        int last = job.out().size() - 1;
        boolean right = heavy.is(job.out().getFirst().getFluid()) && (light.is(job.out().get(last).getFluid()) || light.is(job.out().get(last - 1).getFluid())) && dome.is(job.out().get(last).getFluid()) && ret.is(Job.fluid("warm_water"));
        int in = l.getCapability(Capabilities.FluidHandler.BLOCK, low, Direction.EAST).fill(crude.copyWithAmount(100), IFluidHandler.FluidAction.SIMULATE);
        hold(ItemStack.EMPTY);
        t.turn(low);
        t.turn(low);
        boolean other = give(l, low).is(job.out().get(Math.min(1, last)).getFluid());
        check.accept("tower: a pipe on the wall gets a flange; heavy low, light high, coolant back at the top ring, light on the head; a click chooses another: " + joined + right + in + other + " " + heavy + light + ret + dome, joined && right && in == 100 && other);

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
        t.seconds(9);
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
    private static FluidStack give(ServerLevel l, BlockPos q) { return l.getCapability(Capabilities.FluidHandler.BLOCK, q, Direction.EAST).getFluidInTank(0); }
    private static int count(ServerLevel l, BlockPos o, net.minecraft.world.item.Item i) { return l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(20)).stream().filter(e -> e.getItem().is(i)).mapToInt(e -> e.getItem().getCount()).sum(); }
    static void wipe(ServerLevel l, BlockPos o) { for (int y = 80; y >= -1; y--) for (int x = -1; x < 6; x++) for (int z = -1; z < 6; z++) if (!l.getBlockState(o.offset(x, y, z)).isAir()) l.setBlock(o.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2); }
    private TowerSelfTest() {}
}
