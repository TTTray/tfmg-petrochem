package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;

import java.util.function.BiConsumer;

/** Posts, batteries and breakers on a real server level. */
public final class PowerSelfTest {
    private static boolean mayAppear(ServerLevel level, EntityType<? extends Mob> t, BlockPos p, MobSpawnType how) {
        Mob m = t.create(level);
        m.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        return NeoForge.EVENT_BUS.post(new MobSpawnEvent.PositionCheck(m, level, how, null)).getResult() != MobSpawnEvent.PositionCheck.Result.FAIL;
    }

    private static int lights(ServerLevel level, BlockPos o) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-34, -14, -34), o.offset(34, 20, 34))) if (level.getBlockState(p).is(Blocks.LIGHT)) n++;
        return n;
    }

    public static void run(ServerLevel level, BiConsumer<String, Boolean> check) {
        BlockPos o = new BlockPos(8, 150, 8);
        for (BlockPos b : BlockPos.betweenClosed(o.offset(-12, 0, -12), o.offset(12, 8, 12))) if (!level.getBlockState(b).isAir()) level.setBlock(b, Blocks.AIR.defaultBlockState(), 18);

        // wired post
        level.setBlock(o, Power.LIGHT_POST.get().defaultBlockState(), 3);
        Power.LIGHT_POST.get().setPlacedBy(level, o, level.getBlockState(o), null, ItemStack.EMPTY);
        PostBlockEntity post = (PostBlockEntity) level.getBlockEntity(o);
        ChunkPos c = new ChunkPos(o);
        post.second(level);
        boolean none = post.stage() == 0 && mayAppear(level, EntityType.ZOMBIE, o.offset(10, 0, 5), MobSpawnType.NATURAL);
        for (int i = 0; i < 400; i++) { post.put(1_000_000, false); if (i % 25 == 0) post.second(level); }
        post.second(level);
        int lit = lights(level, o);
        check.accept("power: a post with power lights up, " + lit + " hidden lights, lamp " + level.getBlockState(o.above(5)).getLightEmission(), none && post.stage() == 3 && lit >= 6 && level.getBlockState(o.above(5)).getLightEmission() == 15);
        check.accept("power: monsters stay away, spawners and cows do not care", !mayAppear(level, EntityType.ZOMBIE, o.offset(30, 0, -30), MobSpawnType.NATURAL) && mayAppear(level, EntityType.ZOMBIE, o.offset(40, 0, 0), MobSpawnType.NATURAL)
                && mayAppear(level, EntityType.ZOMBIE, o.offset(5, 0, 0), MobSpawnType.SPAWNER) && mayAppear(level, EntityType.COW, o.offset(5, 0, 0), MobSpawnType.NATURAL));
        check.accept("power: it keeps its chunk", level.getForcedChunks() != null && Posts.of(level).load(level, o, true, 0));
        int seconds = 0, dark = 0, mobs = 0;
        while (post.stage() > 0 && seconds < 5000) {
            post.second(level);
            seconds++;
            if (dark == 0 && post.stage() < 3) dark = seconds;
            if (mobs == 0 && post.stage() < 2) mobs = seconds;
        }
        check.accept("power: without power the light goes after " + dark + " s, the mob guard after " + mobs + ", the chunk after " + seconds, dark > 200 && mobs > dark && seconds > mobs && lights(level, o) == 0);
        for (int i = 0; i < 400; i++) post.put(1_000_000, false);
        post.second(level);
        level.setBlock(o, Blocks.AIR.defaultBlockState(), 3);
        check.accept("power: taken down, nothing is left behind", lights(level, o) == 0 && level.getBlockState(o.above(5)).isAir() && mayAppear(level, EntityType.ZOMBIE, o, MobSpawnType.NATURAL));
        for (int i = 1; i < 6; i++) level.setBlock(o.above(i), Blocks.AIR.defaultBlockState(), 18);
        long day = level.getDayTime();
        // solar: a whole day has to pay for a day and a night
        level.setBlock(o, Power.SOLAR_POST.get().defaultBlockState(), 3);
        Power.SOLAR_POST.get().setPlacedBy(level, o, level.getBlockState(o), null, ItemStack.EMPTY);
        PostBlockEntity sun = (PostBlockEntity) level.getBlockEntity(o);
        double[] at = new double[3];
        for (int i = 0; i < 3 * 1200; i++) {
            level.setDayTime(day - day % 24000 + i * 20L);
            level.updateSkyBrightness();
            sun.second(level);
            if (i % 1200 == 1199) at[i / 1200] = sun.charge();
        }
        level.setDayTime(day);
        check.accept(String.format("power: solar post after three nights: %.0f, %.0f, %.0f %%", at[0], at[1], at[2]), at[0] > 30 && at[1] >= at[0] && at[2] > 45);
        level.setBlock(o, Blocks.AIR.defaultBlockState(), 3);
        for (int i = 1; i < 6; i++) level.setBlock(o.above(i), Blocks.AIR.defaultBlockState(), 18);

        // batteries
        for (int i = 0; i < 3; i++) level.setBlock(o.east(i), Power.BATTERY.get().defaultBlockState(), 3);
        BatteryBlockEntity b = (BatteryBlockEntity) level.getBlockEntity(o), e = (BatteryBlockEntity) level.getBlockEntity(o.east(2));
        int first = b.put(1_000_000, false), again = e.put(1_000_000, false), dry = b.put(100, true);
        check.accept("power: three cabinets are one, " + first + " FE per tick in, whichever is asked", first == 3 * Config.batteryRate() && again == 0 && dry == 0 && b.capacity() == 3 * Config.batteryCapacity());
        int out = e.take(1_000_000, false);
        check.accept("power: a battery gives back what it got and no more", out == first && b.stored() == 0 && e.take(10, false) == 0);
        for (int i = 0; i < 3; i++) level.setBlock(o.east(i), Blocks.AIR.defaultBlockState(), 3);

        // a breaker panel with four motors and too little power
        level.setBlock(o, Power.BREAKER.get().defaultBlockState().setValue(BreakerBlock.FACING, Direction.NORTH), 3);
        BreakerBlockEntity p = (BreakerBlockEntity) level.getBlockEntity(o);
        MotorBlockEntity[] m = new MotorBlockEntity[4];
        for (int i = 0; i < 4; i++) {
            BlockPos at2 = o.relative(BreakerBlock.side(level.getBlockState(o), i));
            Motors.testPlace(MotorKind.SMALL, level, at2, Direction.EAST);
            m[i] = (MotorBlockEntity) level.getBlockEntity(at2);
        }
        long given = 0;
        for (int i = 0; i < 40; i++) { given += p.put(Config.breakerRate(), false); p.tick(); }
        long has = p.stored();
        for (MotorBlockEntity x : m) has += x.energy();
        boolean all = m[0].energy() > 0 && m[1].energy() > 0 && m[2].energy() > 0 && m[3].energy() > 0;
        check.accept("power: the panel fills all four and loses nothing, " + given + " FE", all && given == has);
        // The motors want more than there is: new ones, a trickle of power.
        for (int round = 0; round < 3; round++) for (int i = 0; i < 4; i++) { // three times, they hold only a second's worth
            while (i == 0 && p.stored() > 0) { int before = p.stored(); p.tick(); if (p.stored() == before) break; }
            BlockPos at2 = o.relative(BreakerBlock.side(level.getBlockState(o), i));
            level.setBlock(at2, Blocks.AIR.defaultBlockState(), 3);
            Motors.testPlace(MotorKind.SMALL, level, at2, Direction.EAST);
            m[i] = (MotorBlockEntity) level.getBlockEntity(at2);
        }
        while (p.stored() > 0) { int before = p.stored(); p.tick(); if (p.stored() == before) break; }
        for (MotorBlockEntity x : m) if (x.energy() > 0) { BlockPos q = x.getBlockPos(); level.setBlock(q, Blocks.AIR.defaultBlockState(), 3); Motors.testPlace(MotorKind.SMALL, level, q, Direction.EAST); }
        for (int s = 0; s < 6; s++) { p.put(5, false); p.tick(); p.second(); }
        boolean last = p.shed(3) && !p.shed(0);
        for (int s = 0; s < 31; s++) p.second();
        check.accept("power: too little power sheds the least important first and tries it again", last && !p.shed(3));
        p.set(1, false);
        p.setMain(false);
        check.accept("power: breakers can be switched", !p.closed(1) && p.put(100, false) == 0 && !level.getBlockState(o).getValue(BreakerBlock.ON[0]));
        for (BlockPos x : BlockPos.betweenClosed(o.offset(-3, -3, -3), o.offset(3, 3, 3))) if (!level.getBlockState(x).isAir()) level.setBlock(x, Blocks.AIR.defaultBlockState(), 18);
    }

    private PowerSelfTest() {}
}
