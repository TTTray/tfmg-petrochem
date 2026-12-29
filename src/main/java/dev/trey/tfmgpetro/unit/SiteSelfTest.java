package dev.trey.tfmgpetro.unit;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.UUID;
import java.util.function.BiConsumer;

/** Every unit that is no tower, put up by a player with nothing but clicks, opened, shut and taken down again. */
final class SiteSelfTest {
    private static FakePlayer p;
    private static ServerLevel l;

    private static void hold(ItemStack s) { p.setItemInHand(InteractionHand.MAIN_HAND, s); }
    private static int held() { return p.getMainHandItem().getCount(); }
    private static void click(BlockPos at, Direction side) { p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).relative(side, 0.5), side, at, false)); }
    private static ItemStack wrench() { return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench"))); }
    private static int has(Item i) { return p.getInventory().countItem(i); }
    private static int lies(BlockPos o, Item i) { return l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(30)).stream().filter(e -> e.getItem().is(i)).mapToInt(e -> e.getItem().getCount()).sum(); }
    private static int solid(BlockPos o) { int n = 0; for (BlockPos q : BlockPos.betweenClosed(o.offset(-12, 0, -12), o.offset(12, 16, 12))) if (!l.getBlockState(q).isAir()) n++; return n; }

    static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        l = level;
        UnitBlockEntity.testing = UnitBlockEntity.pushing = true;
        BlockPos o = new BlockPos(1200, 90, 1100);
        for (int x = -32; x <= 32; x += 16) for (int z = -32; z <= 32; z += 16) l.getChunk(o.offset(x, 0, z));
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "fitter"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(o.getX() + 0.5, 91, o.getZ() - 11.5, 0, 0);
        Item shell = Units.SHELL.get().asItem(), hatch = Units.HATCH.get().asItem();
        StringBuilder bad = new StringBuilder();
        int kinds = 0;
        for (UnitKind k : UnitKind.values()) if (!k.walls()) {
            kinds++;
            String no = one(k, o, shell, hatch);
            if (no != null) bad.append(k).append(": ").append(no).append("  ");
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-12, 0, -12), o.offset(12, 16, 12))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
            p.getInventory().clearContent();
            l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
        }
        check.accept("site: all " + kinds + " units go up layer by layer with clicks, take what goes inside, those with a door are bolted, pour out and trip when opened, and give everything back " + bad, kinds == 18 && bad.isEmpty());

        // the foundations come out of Create's Mechanical Crafters and not out of a table; each has a shape of its own
        StringBuilder grids = new StringBuilder();
        for (UnitKind k : UnitKind.values()) if (!k.walls()) {
            Item what = Units.of(k).item().get();
            int found = 0;
            for (var h : l.getRecipeManager().getRecipes()) {
                if (!h.value().getResultItem(l.registryAccess()).is(what)) continue;
                if (!(h.value() instanceof com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe r)) { grids.append(k).append(" is made in a table  "); continue; }
                if (!made(r).is(what)) grids.append(k).append(" does not come out  ");
                found++;
            }
            if (found != 1) grids.append(k).append(" has ").append(found).append(" recipes  ");
        }
        check.accept("site: all foundations are made in Mechanical Crafters, each in its own shape " + grids, grids.isEmpty());

        // nobody there: a hopper with all it needs makes every one of them ready to run
        StringBuilder alone = new StringBuilder();
        for (UnitKind k : UnitKind.values()) if (!k.walls()) {
            l.setBlock(o, Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
            UnitBlockEntity x = (UnitBlockEntity) l.getBlockEntity(o);
            java.util.List<ItemStack> chest = new java.util.ArrayList<>(java.util.List.of(new ItemStack(hatch, 1), new ItemStack(shell, 200)));
            for (Site.Piece q : Site.kit(k).parts()) chest.add(new ItemStack(q.item(), 1));
            if (Site.pieces(k) > 0) chest.add(new ItemStack(Site.piece(k), Site.pieces(k)));
            for (int i = 0; i < 400 && (x.sections() == 0 || x.lacks() != null || Site.way(k) != null && x.door() == 0); i++) {
                var in = l.getCapability(Capabilities.ItemHandler.BLOCK, o, Direction.UP);
                if (in == null) break;
                ItemStack next = chest.get(i % chest.size());
                if (next.is(shell) && x.sections() > 0) continue;
                chest.set(i % chest.size(), net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(in, next, false));
                x.feedLayer();
            }
            if (x.sections() != 1 || x.lacks() != null || x.door() != (Site.way(k) == null ? 0 : 2)) alone.append(k).append(' ').append(x.sections()).append(' ').append(x.lacks() == null ? "" : x.lacks().getString()).append("  ");
            for (BlockPos q : BlockPos.betweenClosed(o.offset(-12, 0, -12), o.offset(12, 16, 12))) if (!l.getBlockState(q).isAir()) l.setBlock(q, Blocks.AIR.defaultBlockState(), 2);
            l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
        }
        check.accept("site: hoppers alone take every unit from its foundation to ready " + alone, alone.isEmpty());

        // single shells by hand, a second cell, and shells from a hopper
        l.setBlock(o, Units.of(UnitKind.COOLING).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        UnitBlockEntity u = (UnitBlockEntity) l.getBlockEntity(o);
        AABB next = u.next();
        int put = 0;
        for (BlockPos q : BlockPos.betweenClosed(BlockPos.containing(next.minX, next.minY, next.minZ), BlockPos.containing(next.maxX - 0.5, next.maxY - 0.5, next.maxZ - 0.5))) {
            boolean rim = q.getX() == (int) next.minX || q.getX() == (int) next.maxX - 1 || q.getZ() == (int) next.minZ || q.getZ() == (int) next.maxZ - 1;
            if (rim && !q.equals(o)) { l.setBlock(q, Units.SHELL.get().defaultBlockState(), 3); put++; }
        }
        u.tick();
        boolean single = put == 13 && u.layers() == 1;
        var hopper = l.getCapability(Capabilities.ItemHandler.BLOCK, o, null);
        int fed = 0, fans = 0;
        for (int i = 0; i < 400 && u.sections() < 2; i++) { int left = hopper == null ? 64 : hopper.insertItem(0, new ItemStack(shell, 64), false).getCount(); fed += 64 - left; u.feedLayer(); if (hopper != null && u.layers() == 7) { if (hopper.insertItem(1, new ItemStack(Units.part("industrial_fan"), 5), false).getCount() == 4) fans++; } }
        boolean auto = u.sections() == 2 && u.layers() == 0 && fed >= 13 * 14 && fed <= 13 * 14 + 64 && fans == 2 && !u.runs();
        check.accept("site: a ring of single shells closes by itself, and a hopper builds the rest: " + put + " " + fed + " " + u.sections(), single && auto);
        // longer: the new cell gets its packing with the door bolted
        u.door(2);
        u.inside(4);
        boolean wants = u.sections() == 2 && u.insides() == 4 && u.lacks() != null;
        hold(new ItemStack(Units.PACKING.get(), 64));
        click(o, Direction.NORTH);
        check.accept("site: what a second cell needs goes in with the door bolted: " + u.insides(), wants && held() == 60 && u.insides() == 8 && u.door() == 2 && u.lacks() == null);
        hold(ItemStack.EMPTY);
        l.destroyBlock(o.above(2).relative(Direction.SOUTH), false);
        int back = lies(o, shell);
        check.accept("site: broken, nothing stands any more and every shell lies there: " + back + " of " + (put + fed), back == put + fed && lies(o, Units.of(UnitKind.COOLING).item().get().asItem()) == 1 && solid(o) == 0);
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);

        // a tower turns into another by what is inside, and takes a big pipe against its wall
        TowerBlockEntity t = TowerBlockEntity.raise(l, o, 5, 14, 2, false, Units.SPRAY.get());
        boolean quench = t.kind == UnitKind.QUENCH && t.size() == 5 && t.trays() >= 6 && t.complete();
        BlockPos main = o.offset(5, 2, 2);
        BigPipeBlock.lay(l, main, Units.PIPE.get(), Direction.EAST, 0);
        t.scan();
        l.getCapability(Capabilities.FluidHandler.BLOCK, main, Direction.EAST).fill(Job.of("minecraft:water", 60_000), IFluidHandler.FluidAction.EXECUTE);
        t.scan();
        t.seconds(3);
        int water = t.cool.getFluidAmount();
        for (int y = 1; y < 15; y++) for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) if (l.getBlockState(o.offset(x, y, z)).is(Units.SPRAY.get())) l.setBlock(o.offset(x, y, z), Units.DRYING.get().defaultBlockState(), 3);
        t.scan();
        TowerBlockEntity g = UnitIndex.of(l).get(o) instanceof TowerBlockEntity x ? x : null;
        boolean glycol = g != null && g.kind == UnitKind.GLYCOL && g.complete() && g.size() == 5;
        l.setBlock(o.offset(2, 2, 2), Units.PACKING.get().defaultBlockState(), 3);
        boolean odd = false;
        if (g != null) { for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) l.setBlock(o.offset(x, 4, z), Units.PACKING.get().defaultBlockState(), 3); g.scan(); if (UnitIndex.of(l).get(o) instanceof TowerBlockEntity y) { y.seconds(1); odd = y.look().contains("different"); } }
        check.accept("tower: spray rings make it a quench tower that takes " + water + " mB from a big pipe on its wall, drying packing a glycol tower, both at once nothing: " + quench + glycol + odd, quench && glycol && odd && water == 16_000);
        for (BlockPos q : BlockPos.betweenClosed(o.offset(4, 0, 0), o.offset(9, 8, 8))) if (BigPipeBlock.is(l.getBlockState(q))) l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
        TowerSelfTest.wipe(l, o);
        l.getEntitiesOfClass(ItemEntity.class, new AABB(o).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
        UnitBlockEntity.testing = UnitBlockEntity.pushing = false;
    }

    /** What a square of Mechanical Crafters makes of these. */
    private static ItemStack made(com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe r) {
        try {
            var items = new com.simibubi.create.content.kinetics.crafter.RecipeGridHandler.GroupedItems();
            var field = items.getClass().getDeclaredField("grid");
            field.setAccessible(true);
            @SuppressWarnings("unchecked") var grid = (java.util.Map<org.apache.commons.lang3.tuple.Pair<Integer, Integer>, ItemStack>) field.get(items);
            int w = r.getWidth(), h = r.getHeight();
            for (int i = 0; i < w * h; i++) if (!r.getIngredients().get(i).isEmpty()) grid.put(org.apache.commons.lang3.tuple.Pair.of(i % w, h - 1 - i / w), r.getIngredients().get(i).getItems()[0].copy());
            ItemStack out = com.simibubi.create.content.kinetics.crafter.RecipeGridHandler.tryToApplyRecipe(l, items);
            return out == null ? ItemStack.EMPTY : out;
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    /** @return what went wrong, null if nothing did */
    private static String one(UnitKind k, BlockPos o, Item shell, Item hatch) {
        l.setBlock(o, Units.of(k).block().get().defaultBlockState().setValue(UnitBlock.FACING, Direction.NORTH), 3);
        if (!(l.getBlockEntity(o) instanceof UnitBlockEntity u)) return "no entity";
        Site.Kit kit = Site.kit(k);
        int skid = u.open() ? k.wide * k.deep : 1;
        if (solid(o) != skid) return "stands before it is built: " + solid(o);
        hold(new ItemStack(hatch));
        click(o, Direction.NORTH);
        if (held() != 1 || u.door() != 0) return "takes a door without a wall";
        int used = 0, ring = Site.ring(k);
        java.util.Map<Item, Integer> parts = new java.util.LinkedHashMap<>();
        // the last part first, to see that the order does not matter; what stands on the walls has to wait
        for (int i = kit.parts().size() - 1; i >= 0; i--) {
            Site.Piece x = kit.parts().get(i);
            parts.merge(x.item(), 1, Integer::sum);
            hold(new ItemStack(x.item(), 2));
            click(o, Direction.NORTH);
            if (x.after() > 0 ? held() != 2 : held() != 1) return "part " + x.part() + " " + held();
        }
        hold(new ItemStack(shell, 3));
        click(o, Direction.NORTH);
        if (kit.walls() == 0 && held() != 3) return "takes shells";
        if (kit.walls() > 0) {
            if (u.layers() != 0 || held() != 0) return "three shells: " + u.layers() + " " + held();
            used += 3;
            for (int i = 0; i < k.high; i++) {
                hold(new ItemStack(shell, 64));
                click(o, Direction.NORTH);
                used += 64 - held();
                if (i < k.high - 1 && (u.layers() != i + 1 || u.sections() != 0)) return "layer " + i + ": " + u.layers();
            }
            for (Site.Piece x : kit.parts()) if (x.after() > 0) {
                if (u.sections() != 0) return "whole without its " + x.part();
                hold(new ItemStack(x.item(), 2));
                click(o, Direction.NORTH);
                if (held() != 1) return "does not take its " + x.part();
            }
            if (used != ring * k.high - 1) return "built with " + used + " of " + (ring * k.high - 1);
        }
        if (u.sections() != 1 || u.layers() != 0 || u.pieces() != 0 || solid(o) != k.wide * k.deep * k.high) return "not whole: " + u.sections() + " " + solid(o);
        u.seconds(1);
        if (Site.way(k) == null) { // a generator has no inside
            if (Site.pieces(k) > 0) { // a heat exchanger takes its bundles at the ends
                hold(new ItemStack(Site.piece(k), Site.pieces(k) + 1));
                click(o, Direction.NORTH);
                if (held() != 1 || u.lacks() != null) return "does not take what goes in at its ends";
            }
            hold(new ItemStack(hatch));
            click(o, Direction.NORTH);
            if (held() != 1 || u.door() != 0 || u.lacks() != null) return "takes a door it has no use for";
            for (int i = 0; i < 40 && u.sections() + u.pieces() + u.layers() + u.insides() > 0; i++) u.giveBack(p);
            if (used > 0 && has(shell) + lies(o, shell) != used) return "gave back " + (has(shell) + lies(o, shell)) + " of " + used + " shells";
            for (var x : parts.entrySet()) if (has(x.getKey()) + lies(o, x.getKey()) != x.getValue()) return "gave back " + (has(x.getKey()) + lies(o, x.getKey())) + " " + x.getKey();
            if (solid(o) != skid) return "left standing: " + solid(o);
            u.giveBack(p);
            return solid(o) == 0 && has(Units.of(k).item().get().asItem()) + lies(o, Units.of(k).item().get().asItem()) == 1 ? null : "the foundation stays";
        }
        if (!u.look().contains("Hatch")) return "does not ask for a door: " + u.look();
        hold(new ItemStack(hatch));
        click(o, Direction.NORTH);
        if (held() != 0 || u.door() != 1) return "takes no door";
        BlockPos door = u.doorCells().getFirst();
        Direction side = u.side(Site.way(k).face());
        if (!l.getBlockState(door).is(Units.PART.get())) return "door is not in the wall";
        int need = u.wanted();
        if (need > 0) {
            hold(new ItemStack(Site.piece(k), 64));
            click(o, Direction.NORTH);
            if (held() != 64) return "filled through a shut door";
        }
        hold(ItemStack.EMPTY);
        click(door, side);
        if (u.door() != 3) return "does not open";
        u.seconds(1);
        if (u.tripped()) return "trips while empty";
        if (need > 0) {
            hold(new ItemStack(Site.piece(k), 64));
            click(door, side);
            if (64 - held() != need || u.insides() != need) return "took " + (64 - held()) + " pieces";
            if (u.door() != 3) return "shut by a piece";
        }
        hold(wrench());
        click(door, side);
        if (u.door() != 2) return "no bolt";
        hold(ItemStack.EMPTY);
        click(door, side);
        if (u.door() != 2) return "opens though bolted";
        if (u.lacks() != null) return "still lacks " + u.lacks().getString();
        // something in it, then the bolt off and the door open
        FluidStack f = Job.all(l, k).getFirst().like().getFirst();
        u.feed.setFluid(f.copyWithAmount(16_000));
        u.cool.setFluid(Job.of("minecraft:water", 16_000));
        u.stopForTest();
        hold(wrench());
        click(door, side);
        if (u.door() != 1) return "bolt stays";
        hold(ItemStack.EMPTY);
        click(door, side);
        u.seconds(1);
        if (!u.tripped() || u.runs() || !u.pours() || u.lip() == null || u.feed.getFluidAmount() >= 16_000) return "does not pour out: " + u.look();
        int left = u.feed.getFluidAmount();
        click(door, side);
        u.seconds(2);
        if (u.door() != 1 || u.pours() || u.feed.getFluidAmount() != left || !u.tripped()) return "runs out though shut";
        click(door, side);
        u.seconds(20);
        if (!u.tanks().stream().allMatch(net.neoforged.neoforge.fluids.capability.templates.FluidTank::isEmpty)) return "not empty: " + u.look();
        // kept when saved
        var tag = u.saveWithoutMetadata(l.registryAccess());
        UnitBlockEntity copy = new UnitBlockEntity(u.getBlockPos(), u.getBlockState());
        copy.loadWithComponents(tag, l.registryAccess());
        if (copy.sections() != 1 || copy.door() != 3 || copy.insides() != need || !copy.tripped()) return "not saved";
        // and down again
        for (int i = 0; i < 40 && u.sections() + u.pieces() + u.layers() + u.insides() + u.door() > 0; i++) u.giveBack(p);
        for (var x : parts.entrySet()) { int n = x.getValue() + (x.getKey() == Site.piece(k) ? need : 0); if (has(x.getKey()) + lies(o, x.getKey()) != n) return "gave back " + (has(x.getKey()) + lies(o, x.getKey())) + " of " + n + " " + x.getKey(); }
        if (u.sections() != 0 || u.layers() != 0 || solid(o) != skid) return "left standing: " + solid(o);
        if (has(shell) + lies(o, shell) != used || has(hatch) + lies(o, hatch) != 1 || need > 0 && !parts.containsKey(Site.piece(k)) && has(Site.piece(k)) + lies(o, Site.piece(k)) != need) return "gave back " + has(shell) + " of " + used + ", " + has(hatch) + ", " + (need > 0 ? has(Site.piece(k)) : 0);
        u.giveBack(p);
        return solid(o) == 0 && has(Units.of(k).item().get().asItem()) + lies(o, Units.of(k).item().get().asItem()) == 1 ? null : "the foundation stays";
    }

    private SiteSelfTest() {}
}
