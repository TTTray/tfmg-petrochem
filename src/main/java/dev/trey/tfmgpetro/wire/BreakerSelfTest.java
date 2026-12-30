package dev.trey.tfmgpetro.wire;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.unit.UnitBlock;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.patryk3211.powergrid.collections.ModdedDataComponents;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;
import org.patryk3211.powergrid.electricity.wire.WireConnection;
import org.patryk3211.powergrid.kinetics.generator.clutch.GeneratorClutchBlockEntity;
import org.patryk3211.powergrid.kinetics.generator.inductionrotor.CommutatorBlockEntity;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

import static dev.trey.tfmgpetro.wire.WireSelfTest.*;

/** A breaker between a source and two motors, all of it hung up by hand with real wires, switched and rewired the way people do. */
final class BreakerSelfTest {
    private static FakePlayer p;
    private static CreativeSourceBlockEntity s;
    private static FeederBlockEntity f;
    private static MotorBlockEntity small, medium;

    private static void hang(ServerLevel l, BlockPos a, int i, BlockPos b, int j) {
        ItemStack wire = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire")), 64);
        p.setItemInHand(InteractionHand.MAIN_HAND, wire);
        WireFieldTest.click(l, p, a, i);
        WireFieldTest.click(l, p, b, j);
    }

    private static BlockPos roof(MotorBlockEntity m) { return m.kind == MotorKind.SMALL ? m.getBlockPos() : Wiring.under(m.kind).at(m.getBlockPos(), Direction.SOUTH); }
    private static void join(ServerLevel l, MotorBlockEntity m) { for (int i = 0; i < 2; i++) hang(l, f.getBlockPos(), 2 + i, roof(m), i); }

    private static void run(ServerLevel l, int n) { for (int i = 0; i < n; i += 10) { ticks(l, 10); for (HangingWireEntity e : WireFieldTest.hung(l)) e.tick(); } }

    private static MotorBlockEntity motor(ServerLevel l, MotorKind k, BlockPos at) {
        Motors.testPlace(k, l, at, Direction.SOUTH);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(at);
        ALL.add(m);
        m.set(128, true);
        return m;
    }

    private static void build(ServerLevel l) {
        clear(l);
        for (HangingWireEntity e : WireFieldTest.hung(l)) e.discard();
        s = source(l, O.offset(2, 0, 2), 240);
        f = put(l, O.offset(6, 0, 2), WireContent.FEEDER.get().defaultBlockState());
        small = motor(l, MotorKind.SMALL, O.offset(10, 0, 2));
        medium = motor(l, MotorKind.MEDIUM, O.offset(13, 0, 4));
        run(l, 10);
        for (int i = 0; i < 2; i++) hang(l, s.getBlockPos(), i, f.getBlockPos(), i);
    }

    private static boolean live(double v) { return Math.abs(Wiring.volts(small) - v) < v * 0.05 && Math.abs(Wiring.volts(medium) - v) < v * 0.05; }
    private static boolean dead() { return Wiring.volts(small) < 5 && Wiring.volts(medium) < 5; }
    private static String now() { return String.format(" %.0f/%.0f/%.0f", f.volts(), Wiring.volts(small), Wiring.volts(medium)); }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "switcher"));
        p.setGameMode(GameType.SURVIVAL);

        // hung while it is on, then off and on, briefly and for long
        build(l);
        join(l, small);
        join(l, medium);
        run(l, 60);
        int wires = WireFieldTest.hung(l).size();
        boolean ok = live(240);
        StringBuilder how = new StringBuilder(now());
        for (int off : new int[]{10, 200, 90, 110, 400}) {
            f.set(false);
            run(l, off);
            ok &= dead();
            f.set(true);
            run(l, 40);
            ok &= live(240);
            how.append(now());
        }
        check.accept("breaker, two motors on it: " + wires + " wires, off and on five times, volts in and at the motors" + how, wires == 6 && ok);

        // the source goes up and down again while it is off or on
        how = new StringBuilder();
        ok = true;
        s.setValue(25_000);
        run(l, 20);
        f.set(false);
        run(l, 150);
        boolean bang = small.fault() == MotorBlockEntity.Fault.HIGH && medium.fault() == MotorBlockEntity.Fault.HIGH;
        s.setValue(200);
        run(l, 20);
        f.set(true);
        run(l, 40);
        ok &= live(200) && bang && !small.running() && small.reset() && medium.reset();
        run(l, 100);
        ok &= small.running() && medium.running();
        how.append(now());
        check.accept("breaker, two motors on it: 25,000 V trips both, off, 200 V, on, reset, running" + how, ok);

        // hung while it is off
        for (int off : new int[]{10, 200}) {
            build(l);
            run(l, 30);
            f.set(false);
            run(l, off);
            join(l, small);
            run(l, 20);
            join(l, medium);
            run(l, 200);
            boolean none = dead();
            f.set(true);
            run(l, 60);
            how = new StringBuilder(now());
            ok = none && live(240);
            f.set(false);
            run(l, 200);
            ok &= dead();
            f.set(true);
            run(l, 60);
            ok &= live(240);
            check.accept("breaker, wires hung on it " + off + " ticks after it was opened:" + how + now(), ok);
        }

        // unhung and hung again while it is off, on both sides
        f.set(false);
        run(l, 200);
        for (HangingWireEntity e : WireFieldTest.hung(l)) e.discard();
        run(l, 20);
        join(l, medium);
        join(l, small);
        for (int i = 0; i < 2; i++) hang(l, s.getBlockPos(), i, f.getBlockPos(), i);
        run(l, 200);
        f.set(true);
        run(l, 60);
        check.accept("breaker, all wires taken off and hung again while it was open:" + now(), live(240));

        // the chunk goes to sleep and wakes up while it is open
        f.set(false);
        run(l, 200);
        SmartBlockEntity[] all = {f, small, medium, s};
        for (SmartBlockEntity b : all) wires(b).pause();
        run(l, 10);
        for (SmartBlockEntity b : all) wires(b).unpause();
        run(l, 150);
        boolean none = dead();
        f.set(true);
        run(l, 60);
        check.accept("breaker, asleep and awake again while it was open:" + now(), none && live(240));
        clear(l);
        for (HangingWireEntity e : WireFieldTest.hung(l)) e.discard();
    }

    private static org.patryk3211.powergrid.electricity.base.ElectricBehaviour wires(SmartBlockEntity b) { return com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(b, org.patryk3211.powergrid.electricity.base.ElectricBehaviour.TYPE); }

    private BreakerSelfTest() {}
}
