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
import net.minecraft.world.item.Item;
import java.util.List;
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
    private static String said = "";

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

    /** Raw crude and two outputs: the gas goes off at the top. */
    private static void stabilizer(ServerLevel l, BlockPos o, BiConsumer<String, Boolean> check) {
        StringBuilder told = new StringBuilder();
        boolean good = true;
        for (int outs : new int[]{2, 3, 2}) for (int trays : outs == 3 ? new int[]{4} : new int[]{4, 3}) {
            TowerBlockEntity t = TowerBlockEntity.raise(l, o, 3, trays * 3 + 2, 3, false);
            t.suits = false;
            t.flanges(outs);
            t.feed.setFluid(Job.of("tfmg:crude_oil", 16_000));
            t.cool.setFluid(Job.of("minecraft:water", 16_000));
            t.seconds(4);
            int used = 16_000 - t.feed.getFluidAmount(), low = t.out[0].getFluidAmount(), high = t.out[1].getFluidAmount();
            boolean gas = t.out[0].getFluid().is(Job.fluid("stabilized_crude")) && t.out[1].getFluid().is(Job.fluid("associated_gas"));
            boolean wants = outs == 2 && t.trays() >= 4;
            good &= gas == wants && used > 0 && (!gas || Math.abs(low - used * 0.9) <= 4 && Math.abs(high - used * 0.3) <= 4 && t.rate() == 40);
            told.append(outs).append(" outputs, ").append(t.trays()).append(" trays: ").append(t.out[0].getFluid().getHoverName().getString()).append(' ').append(low).append(" + ").append(t.out[1].getFluid().getHoverName().getString()).append(' ').append(high).append(" of ").append(used).append(" at ").append(t.rate()).append("; ");
            wipe(l, o);
        }
        int[] rate = new int[2];
        for (int i = 0; i < 2; i++) {
            TowerBlockEntity t = TowerBlockEntity.raise(l, o, 4, 14, 3, false);
            t.suits = false;
            t.flanges(5);
            t.feed.setFluid(Job.of(i == 0 ? "stabilized_crude" : "hot_stabilized_crude", 16_000));
            t.cool.setFluid(Job.of("minecraft:water", 16_000));
            t.seconds(3);
            rate[i] = t.made().size() == 5 && t.out[0].getFluid().is(Job.fluid("tfmg:heavy_oil")) ? t.rate() : -1;
            wipe(l, o);
        }
        check.accept("tower: hot stabilized crude gives the same five products without burners, and goes at twice the full rate: " + rate[0] + " cold, " + rate[1] + " hot", rate[0] == 20 && rate[1] == 80);
        check.accept("tower: crude with two outputs and four trays is stabilized, four times as fast as a split; with others it is split as ever: " + told, good);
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

    private static net.minecraft.world.level.block.Block block(String id) { return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)); }
    private static ItemStack create(String id, int n) { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:" + id)), n); }

    private static boolean free(ServerLevel l, double x, double h, double z) {
        p.setPos(x, h, z);
        return l.noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(x, h + 1e-4, z));
    }
    /** How high one stands there, walking at this floor or stepping up from it; NaN if one cannot. */
    private static double stands(ServerLevel l, double x, double floor, double z) {
        for (double h = floor - 1 / 16.0; h <= floor + 0.66; h += 1 / 32.0) {
            if (!free(l, x, h, z)) continue;
            p.setPos(x, h, z);
            if (!l.noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(x, h - 0.05, z))) return h;
        }
        return Double.NaN;
    }
    /** Whether one gets from the south side of the walkway all the way round it and back, on foot, without a jump. Empty if so. */
    private static String around(ServerLevel l, BlockPos o, int n, int y) {
        double floor = o.getY() + y + 5.5 / 16, step = 0.125;
        int size = (int) ((n + 4) / step) + 1, mid = (int) ((n / 2.0 + 2) / step);
        double[][] high = new double[size][size];
        for (int i = 0; i < size; i++) for (int k = 0; k < size; k++) high[i][k] = stands(l, o.getX() - 2 + i * step, floor, o.getZ() - 2 + k * step);
        boolean[][] seen = new boolean[size][size];
        java.util.ArrayDeque<int[]> next = new java.util.ArrayDeque<>();
        for (int k = size / 2; k < size; k++) if (!Double.isNaN(high[mid - 1][k])) { seen[mid - 1][k] = true; next.add(new int[]{mid - 1, k}); }
        if (next.isEmpty()) return "nothing to stand on at the south side of ring " + y;
        double far = 0;
        while (!next.isEmpty()) {
            int[] at = next.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int i = at[0] + d[0], k = at[1] + d[1];
                if (i < 0 || k < 0 || i >= size || k >= size || Double.isNaN(high[i][k])) continue;
                if (k > size / 2 && (at[0] < mid) != (i < mid)) { if (i >= mid) continue; else return ""; }
                if (seen[i][k] || Math.abs(high[i][k] - high[at[0]][at[1]]) > 0.6) continue;
                if (!free(l, o.getX() - 2 + (i + at[0]) * step / 2, Math.max(high[i][k], high[at[0]][at[1]]), o.getZ() - 2 + (k + at[1]) * step / 2)) continue;
                seen[i][k] = true;
                next.add(new int[]{i, k});
            }
        }
        // the far side of the line in the south has to have been reached from the west round north and east
        for (int k = size / 2; k < size; k++) if (seen[mid][k]) return "";
        StringBuilder where = new StringBuilder();
        for (int[] side : new int[][]{{mid, 1}, {1, mid}, {size - 2, mid}}) { boolean any = false; for (int j = -16; j <= 16; j++) { int i = side[0] == mid ? mid : side[0] == 1 ? 8 + j + 8 : size - 9 - j - 8, k = side[0] == mid ? 16 + j : mid; if (i >= 0 && k >= 0 && i < size && k < size) any |= seen[i][k]; } where.append(any ? '+' : '-'); }
        return "ring " + y + " is cut (north, west, east reached " + where + ")";
    }
    private static String walksAll(ServerLevel l, TowerBlockEntity t, BlockPos o) {
        t.scan();
        t.scan();
        StringBuilder no = new StringBuilder(), rings = new StringBuilder();
        for (int y = 1; y <= t.rings(); y++) if (t.walkway(y)) { rings.append(y).append(' '); String s = around(l, o, t.size(), y); if (!s.isEmpty()) no.append(s).append("; "); }
        TfmgPetro.LOG.info("[tfmgpetro selftest] walkways at {}{}", rings, no);
        return rings.length() == 0 ? "no walkway at all" : no.toString();
    }
    private static String rings(TowerBlockEntity t) { StringBuilder s = new StringBuilder(); for (int y = 1; y <= t.rings(); y++) if (t.walkway(y)) s.append(y).append(' '); return s.toString(); }

    /** An empty tower with its ways in, nothing on the sides but what the test puts there. */
    private static TowerBlockEntity empty(ServerLevel l, BlockPos q, int n, int rings) {
        TowerBlockEntity t = TowerBlockEntity.raise(l, q, n, rings, 3, false);
        t.suits = false;
        return t;
    }
    private static void output(ServerLevel l, BlockPos cell, Direction side) { hold(new ItemStack(Units.OUTLET.get(), 2)); click(l, cell, side); }
    private static void pipes(ServerLevel l, BlockPos on, Direction side, int n) {
        for (int i = 0; i < n; i++) { hold(create("fluid_pipe", 2)); click(l, on.relative(side, i), side); }
    }
    private static void pump(ServerLevel l, BlockPos at, Direction to) { l.setBlock(at, block("create:mechanical_pump").defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, to), 3); }

    private static void walkways(ServerLevel l, BlockPos q, BiConsumer<String, Boolean> check) {
        p.setShiftKeyDown(false);
        for (int n = 3; n <= 5; n++) {
            TowerBlockEntity t = empty(l, q, n, 14);
            String no = walksAll(l, t, q);
            check.accept("walkway: one walks all round a bare " + n + " x " + n + " tower, past the rungs too " + no, no.isEmpty() && rings(t).equals("8 14 "));
            wipe(l, q);
        }
        TowerBlockEntity t = empty(l, q, 3, 26);
        BlockPos east = q.offset(2, 8, 1), south = q.offset(1, 20, 2);
        // the rungs: from below one climbs through the walkway, from above one stands on it, sneaking one goes down
        double floor = q.getY() + 8 + 5.5 / 16, x = q.getX() - 0.2, z = q.getZ() + 1.5;
        boolean up = free(l, x, floor - 0.2, z) && free(l, x, floor - 1, z);
        p.setPos(x, floor, z);
        boolean on = !l.noCollision(p, p.getBoundingBox().move(0, -0.05, 0));
        p.setShiftKeyDown(true);
        p.setPos(x, floor, z);
        boolean through = l.noCollision(p, p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(x, floor - 0.2, z));
        p.setShiftKeyDown(false);
        check.accept("walkway: climbing the rungs one passes it and can stand on it: " + up + on + through, up && on && through);

        output(l, east, Direction.EAST);
        output(l, south, Direction.SOUTH);
        String moved = rings(t), no = walksAll(l, t, q);
        check.accept("walkway: an output on its ring moves it one up, whole: " + moved + no, moved.startsWith("9 21 ") && no.isEmpty());
        pipes(l, east, Direction.EAST, 3);
        pipes(l, south, Direction.SOUTH, 3);
        String after = rings(t);
        no = walksAll(l, t, q);
        check.accept("walkway: pipes out of the outputs change nothing about it: " + after + no, after.equals(moved) && no.isEmpty());
        // a pipe put on the wall a ring above it, then one right at it
        pipes(l, q.offset(2, 10, 1), Direction.EAST, 2);
        after = rings(t);
        no = walksAll(l, t, q);
        check.accept("walkway: a pipe at chest height sends it to another ring: " + after + no, !after.startsWith("9 ") && no.isEmpty());
        pipes(l, q.offset(1, Integer.parseInt(after.split(" ")[0]), 2), Direction.SOUTH, 2);
        no = walksAll(l, t, q);
        check.accept("walkway: a pipe on its own ring too: " + rings(t) + no, no.isEmpty());
        wipe(l, q);

        // a pipe run that comes down the side, and a pump right at an output
        for (int n = 3; n <= 5; n += 2) {
            TowerBlockEntity c = empty(l, q, n, 14);
            BlockPos out = q.offset(n - 1, 12, n / 2);
            output(l, out, Direction.EAST);
            for (int y = 1; y <= 12; y++) l.setBlock(q.offset(n, y, n / 2), block("create:fluid_pipe").defaultBlockState(), 3);
            for (int y = 1; y <= 12; y++) if (l.getBlockState(q.offset(n, y, n / 2)).isAir()) l.setBlock(q.offset(n, y, n / 2), block("create:fluid_pipe").defaultBlockState(), 3);
            for (int y = 2; y <= 14; y++) l.setBlock(q.offset(n / 2, y, -1), block("create:fluid_pipe").defaultBlockState(), 3);
            no = walksAll(l, c, q);
            boolean bay = false;
            for (int y = 1; y <= c.rings(); y++) bay |= c.walkway(y) && TowerBlock.Shell.walk(l.getBlockState(q.offset(n - 1, y, n / 2))) == 2;
            check.accept("walkway: " + n + " x " + n + ", pipe runs up the wall: it goes out round them " + bay + " " + no, bay && no.isEmpty());
            for (int y = 2; y <= 14; y++) l.setBlock(q.offset(n / 2, y, -1), Blocks.AIR.defaultBlockState(), 3);
            for (int y = 1; y <= 12; y++) l.setBlock(q.offset(n, y, n / 2), Blocks.AIR.defaultBlockState(), 3);
            pump(l, out.east(), Direction.EAST);
            BlockPos more = q.offset(n / 2, 9, n - 1);
            pipes(l, more, Direction.SOUTH, 1);
            pump(l, more.south(), Direction.SOUTH);
            no = walksAll(l, c, q);
            check.accept("walkway: " + n + " x " + n + ", with pumps on the wall " + rings(c) + no, no.isEmpty());
            wipe(l, q);
        }

        // whichever comes first
        String[] how = new String[2];
        for (int first = 0; first < 2; first++) {
            TowerBlockEntity c = empty(l, q, 3, 14);
            BlockPos at = q.offset(2, 8, 1);
            if (first == 0) pipes(l, at, Direction.EAST, 2);
            output(l, at, Direction.EAST);
            if (first == 1) pipes(l, at, Direction.EAST, 2);
            no = walksAll(l, c, q);
            how[first] = rings(c) + no + l.getBlockState(at).is(Units.OUTLET.get());
            wipe(l, q);
        }
        check.accept("walkway: pipe first or output first gives the same: " + how[0] + " / " + how[1], how[0].equals(how[1]) && how[0].endsWith("true"));

        // outputs all the way up: there is no free ring, it stays and one steps over
        TowerBlockEntity c = empty(l, q, 3, 14);
        for (int y = 2; y <= 11; y += 3) { BlockPos at = q.offset(2, y, 1); output(l, at, Direction.EAST); pipes(l, at, Direction.EAST, 2); }
        no = walksAll(l, c, q);
        check.accept("walkway: with an output and a pipe on every third ring it is still there and whole: " + rings(c) + no, !rings(c).isEmpty() && no.isEmpty());
        wipe(l, q);
    }

    // ---- choosing what it is for, and the green boxes

    private static void choose(ServerLevel l, BlockPos on, String feed, int outs) {
        hold(new ItemStack(Units.OUTLET.get(), 1));
        String want = Component.translatable("tfmgpetro.tower.chosen_for", Job.of(feed, 1).getHoverName(), outs, 0).getString();
        want = want.substring(0, want.lastIndexOf(':'));
        p.setShiftKeyDown(true);
        for (int i = 0; i < 40 && !said.startsWith(want + ": " + outs); i++) click(l, on, Direction.NORTH);
        p.setShiftKeyDown(false);
    }
    private static String boxes(TowerBlockEntity t) { StringBuilder s = new StringBuilder(); for (var g : t.ghosts()) s.append(g.getKey()).append(' ').append(g.getValue().getString()).append(", "); return s.toString(); }

    private static void purpose(ServerLevel l, BlockPos q, BiConsumer<String, Boolean> check) {
        TowerBlockEntity t = empty(l, q, 3, 44);
        said = "";
        choose(l, q.offset(1, 2, 0), "light_charge_gas", 5);
        boolean kept = held() == 1 && t.ghosts().size() == 5 && l.getBlockState(q.offset(1, 2, -1)).isAir();
        check.accept("purpose: sneak and click with an output chooses charge gas, five boxes and nothing is placed: " + said + " | " + boxes(t), kept && boxes(t).contains(Job.of("c2_cut", 1).getHoverName().getString()));
        // one somewhere of the player's own: on the head first, then on ring 7
        var before = t.ghosts();
        hold(new ItemStack(Units.OUTLET.get(), 2));
        click(l, q.offset(1, 45, 1), Direction.UP);
        t.scan();
        String top = t.what(q.offset(1, 45, 1)).getString();
        output(l, q.offset(2, 17, 1), Direction.EAST);
        t.scan();
        var after = t.ghosts();
        boolean apart = after.size() == 3 && after.stream().allMatch(g -> g.getKey() <= 44 && g.getKey() != 17 && (t.trays() == 14));
        String named = t.what(q.offset(2, 17, 1)).getString();
        boolean once = after.stream().noneMatch(g -> named.endsWith(g.getValue().getString()) || top.endsWith(g.getValue().getString()));
        check.accept("purpose: outputs put elsewhere count, the other boxes move and no product has both: " + top + " / " + named + " / " + boxes(t), apart && once && before.size() == 5);
        check.accept("purpose: the choice survives a save", t.saveWithoutMetadata(l.registryAccess()).getString("Plan").endsWith("light_charge_gas"));

        // the alarm: something in it and outputs that do not do
        boolean quiet = !t.misfit();
        fill(l, t, "light_charge_gas", 8000);
        t.testSecond();
        boolean two = t.misfit();
        for (var x : List.copyOf(t.taps())) if (!x.at().equals(t.dome())) TowerBlock.Outlet.off(l, x.at(), null);
        t.dome(false);
        t.scan();
        boolean none = t.misfit() && t.taps().isEmpty();
        for (var g : t.ghosts()) if (g.getKey() > 44) output(l, q.offset(1, 45, 1), Direction.UP); else output(l, q.offset(2, g.getKey(), 1), Direction.EAST);
        t.scan();
        t.cool.setFluid(Job.of("chilled_coolant", 16000));
        t.seconds(2);
        check.accept("alarm: nothing in it is no fault, outputs that do not do and none at all are, the right ones clear it: " + quiet + two + none + " " + t.look(), quiet && two && none && !t.misfit() && t.runs());
        wipe(l, q);
    }

    // ---- built from nothing by clicks, with the goggles saying what comes next

    private static final List<String> wrong = new java.util.ArrayList<>();
    private static void says(TowerBlockEntity t, String step, Component want) {
        t.scan();
        t.testSecond();
        String is = t.status().getString();
        TfmgPetro.LOG.info("[tfmgpetro selftest] build, {}: {}", step, is);
        if (!is.equals(want.getString()) && wrong.size() < 4) wrong.add(step + ": " + is + " not " + want.getString());
    }
    private static Component say(String key, Object... with) { return Component.translatable("tfmgpetro.tower." + key, with); }
    private static Component name(String fluid) { return Job.of(fluid, 1).getHoverName(); }

    private static void fromNothing(ServerLevel l, BlockPos q, BiConsumer<String, Boolean> check) {
        for (UnitKind kind : new UnitKind[]{UnitKind.COLUMN, UnitKind.QUENCH}) {
            boolean gas = kind == UnitKind.COLUMN;
            wrong.clear();
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) l.setBlock(q.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
            hold(new ItemStack(Units.BASE.get(), 9));
            click(l, q.below(), Direction.UP);
            click(l, q.offset(2, -1, 2), Direction.UP);
            TowerBlockEntity.found(l, q);
            TowerBlockEntity t = at(l, q);
            if (t == null) { check.accept("from nothing: no base", false); return; }
            says(t, "base", say("no_shell"));
            if (gas) { said = ""; choose(l, q.offset(1, 0, 1), "light_charge_gas", 5); }
            Item inside = gas ? Units.TRAY.get().asItem() : BuiltInRegistries.ITEM.get(ResourceLocation.parse("tfmgpetro:spray_ring"));
            Component what = gas ? say("tray_name") : inside.getDescription();
            int layers = gas ? 14 : 6, top = gas ? 44 : 18;
            for (int i = 0, rings = 0; i < layers; i++) {
                int at = 2 + 3 * i;
                while (rings < at) {
                    hold(new ItemStack(Units.SHELL.get(), 64));
                    click(l, q.offset(1, rings, 0), rings == 0 ? Direction.UP : Direction.NORTH);
                    t = at(l, q);
                    rings++;
                    says(t, "ring " + rings, rings < at ? say("next_wall", at) : !gas && i == 0 ? say("next_first", at) : say("next_layer", what, at, i + 1, layers));
                }
                hold(new ItemStack(inside, 4));
                click(l, q.offset(1, at, 0), Direction.NORTH);
                t = at(l, q);
                if (i + 1 < layers) says(t, "layer " + (i + 1), say("next_wall", at + 3));
            }
            for (int rings = t.rings(); rings < top; rings++) { hold(new ItemStack(Units.SHELL.get(), 64)); click(l, q.offset(1, rings, 0), Direction.NORTH); }
            says(t, "walls done", say("next_head", layers));
            hold(new ItemStack(Units.HEAD.get(), 1));
            click(l, q.offset(1, top, 0), Direction.NORTH);
            int n = 0;
            List<String> products = gas ? List.of("pyrolysis_gasoline", "butadiene", "c3_cut", "c2_cut", "tail_gas") : List.of("pyrolysis_fuel_oil", "light_charge_gas");
            for (String product : products) {
                t.scan();
                var box = t.ghosts().stream().findFirst().orElse(null);
                if (box == null) { wrong.add("no green box for output " + (n + 1)); break; }
                int ring = box.getKey();
                says(t, "output " + n, ring > top ? say("next_output_head", n + 1, products.size(), name(product)) : say("next_output", n + 1, products.size(), name(product), ring));
                if (ring > top) output(l, q.offset(1, top + 1, 1), Direction.UP); else output(l, q.offset(2, ring, 1), Direction.EAST);
                n++;
            }
            String water = gas ? "chilled_coolant" : "minecraft:water", feed = gas ? "light_charge_gas" : "hot_light_charge_gas";
            says(t, "outputs on", say("next_way_in", name(water)));
            pipes(l, q.offset(1, 1, 0), Direction.NORTH, 1);
            says(t, "pipe on", say("next_pump", name(water)));
            BlockPos way = q.offset(1, 1, 0);
            List<Component> goggles = new java.util.ArrayList<>();
            t.wayIn(goggles);
            String read = goggles.stream().map(Component::getString).collect(java.util.stream.Collectors.joining("|"));
            boolean told = read.contains(name(feed).getString()) && read.contains(name(water).getString()) && read.contains(say("way_back", name(gas ? "tfmg:cooling_fluid" : "warm_water")).getString()) && t.intake(way).getString().contains(name(water).getString());
            TfmgPetro.LOG.info("[tfmgpetro selftest] build, the way in: {} / {}", read, t.intake(way).getString());
            fill(l, t, water, 16000);
            says(t, "water in", say("next_pump", name(feed)));
            fill(l, t, feed, 8000);
            t.seconds(2);
            boolean runs = t.runs() && t.rings() == top && t.trays() == layers && t.taps().size() == products.size();
            check.accept("from nothing: " + (gas ? "a 3 x 3 charge gas tower of 44 rings, 14 trays, 5 outputs" : "a 3 x 3 quench tower") + ", every step named: " + wrong + " " + t.look(), wrong.isEmpty() && runs);
            check.accept("inlet: looking at it names feed, water and the warm water " + read, told);
            wipe(l, q);
        }
    }

    private static void foundation(ServerLevel l, BlockPos q, BiConsumer<String, Boolean> check) {
        TowerBlockEntity t = empty(l, q, 3, 3);
        String want = Component.translatable("tfmgpetro.tower.one_higher").getString();
        for (String item : new String[]{"fluid_pipe", "mechanical_pump"}) {
            l.setBlock(q.offset(3, -1, 1), Blocks.STONE.defaultBlockState(), 3);
            said = "";
            hold(create(item, 1));
            click(l, q.offset(3, 0, 1).west(), Direction.EAST);
            boolean placed = !l.getBlockState(q.offset(3, 0, 1)).isAir();
            check.accept("foundation: a " + item + " against it says to go one higher: " + said, placed && said.equals(want));
            l.setBlock(q.offset(3, 0, 1), Blocks.AIR.defaultBlockState(), 3);
        }
        wipe(l, q);
        l.setBlock(q.offset(3, 0, 1), block("create:fluid_pipe").defaultBlockState(), 3);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) l.setBlock(q.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
        hold(new ItemStack(Units.BASE.get(), 9));
        click(l, q.below(), Direction.UP);
        said = "";
        click(l, q.offset(2, -1, 2), Direction.UP);
        check.accept("foundation: a base put against a pipe says it too: " + said, said.equals(want));
        wipe(l, q);
        l.setBlock(q.offset(3, 0, 1), Blocks.AIR.defaultBlockState(), 3);
    }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
        BlockPos o = new BlockPos(1000, 90, 700);
        for (int x = -16; x <= 48; x += 16) for (int z = -16; z <= 32; z += 16) l.getChunk(o.offset(x, 0, z));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "builder")) {
            @Override public void displayClientMessage(Component c, boolean bar) { said = c.getString(); }
        };
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(o.getX() - 3.5, 90, o.getZ() + 0.5, 0, 0);

        plans(l, o.offset(0, 40, 0), check);
        outlets(l, o.offset(0, 40, 0), check);
        stabilizer(l, o.offset(0, 40, 0), check);
        walkways(l, o.offset(24, 0, 0), check);
        purpose(l, o.offset(24, 0, 0), check);
        fromNothing(l, o.offset(24, 0, 0), check);
        foundation(l, o.offset(24, 0, 0), check);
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

        // something that cannot go in, pumped at the same way in
        int turned = in.fill(Job.of("minecraft:lava", 100), IFluidHandler.FluidAction.SIMULATE);
        t.feed.setFluid(FluidStack.EMPTY);
        List<Component> box = new java.util.ArrayList<>(List.of(Component.literal("name")));
        t.details(box, t.refusal());
        String first = box.size() > 1 ? box.get(1).toString() : "";
        check.accept("tower: the long box starts with In, and a fluid it does not take is named: " + turned + " " + box.stream().map(Component::getString).toList(),
                turned == 0 && first.contains("goggles.in_") && box.stream().anyMatch(c -> c.getString().contains("cannot be used here")) && box.stream().anyMatch(c -> c.getString().contains("Takes ")));
        t.feed.setFluid(crude.copyWithAmount(100));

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
        boolean two = t.rate() > 0 && t.made().size() == 2 && !t.out[0].getFluid().is(Job.fluid("stabilized_crude")) && !l.getBlockState(o.offset(3, 1, 1)).getValue(TowerBlock.Outlet.WRONG);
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
