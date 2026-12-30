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

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

import static dev.trey.tfmgpetro.wire.WireSelfTest.*;

/** Wires hooked on by a player who stands there and looks, and a generator of Power Grid that is really turned. */
final class WireFieldTest {
    private static String how = "";

    /** Looks from where people stand at every place of a terminal that can be seen, and clicks. @return clicks that did not find it, of all */
    private static int[] aim(ServerLevel l, FakePlayer p, BlockPos at, BlockPos core) {
        int miss = 0, all = 0, wrong = 0;
        ItemStack wire = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire")), 64);
        for (int i = 0; i < IElectric.getAt(l, at).terminalCount(); i++) {
            var box = ((org.patryk3211.powergrid.electricity.base.TerminalBoundingBox) IElectric.getAt(l, at).terminal(l.getBlockState(at), i)).getShape().bounds().move(at);
            for (int turn = 0; turn < 16; turn++) for (double far : new double[]{1.6, 2.6, 3.6}) for (double up : new double[]{0.5, 1}) {
                double a = Math.PI * turn / 8;
                Vec3 to = new Vec3(box.getCenter().x, box.minY + (box.maxY - box.minY) * (up == 1 ? 0.92 : 0.6), box.getCenter().z);
                double floor = 61 + Math.max(0, Math.ceil(to.y - 61 - 1.4));
                p.moveTo(to.x + Math.cos(a) * far, floor, to.z + Math.sin(a) * far, 0, 0);
                p.lookAt(EntityAnchorArgument.Anchor.EYES, to);
                p.setOldPosAndRot();
                p.yHeadRotO = p.yHeadRot = p.getYRot();
                Vec3 eye = p.getEyePosition();
                if (l.noCollision(p, new AABB(eye, eye).inflate(0.2)) && !hides(l, p, eye, to, box)) {
                    all++;
                    wire.remove((net.minecraft.core.component.DataComponentType<?>) ModdedDataComponents.CONNECTION_DATA.get());
                    p.setItemInHand(InteractionHand.MAIN_HAND, wire);
                    HitResult hit = p.pick(p.blockInteractionRange(), 0, false);
                    if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) p.gameMode.useItemOn(p, l, wire, InteractionHand.MAIN_HAND, b);
                    var c = (WireConnection) wire.get((net.minecraft.core.component.DataComponentType<?>) ModdedDataComponents.CONNECTION_DATA.get());
                    if (c != null && !c.endpoint().equals(new BlockWireEndpoint(core, i))) wrong++;
                    if (c == null || !c.endpoint().equals(new BlockWireEndpoint(core, i))) { miss++; how = hit.getType() + " " + (c == null ? "nothing" : c.endpoint().toString()); }
                }
            }
        }
        return new int[]{miss, all, wrong};
    }

    /** Whether something else is in front of it. */
    private static boolean hides(ServerLevel l, FakePlayer p, Vec3 eye, Vec3 to, AABB box) {
        var hit = l.clip(new net.minecraft.world.level.ClipContext(eye, to, net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.BLOCK && !box.inflate(0.03).contains(hit.getLocation());
    }

    private static void look(FakePlayer p, Vec3 to, double dx, double dz) {
        p.moveTo(to.x + dx, 61 + Math.max(0, Math.ceil(to.y - 61 - 1.4)), to.z + dz, 0, 0);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, to);
        p.setOldPosAndRot();
        p.yHeadRotO = p.yHeadRot = p.getYRot();
    }

    static void click(ServerLevel l, FakePlayer p, BlockPos at, int i) {
        look(p, IElectric.getTerminalPos(l, at, i), 0.4, 2.2);
        if (p.pick(p.blockInteractionRange(), 0, false) instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK) p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, b);
    }

    static void hands(ServerLevel l, BiConsumer<String, Boolean> check) {
        FakePlayer p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "wirer"));
        p.setGameMode(GameType.SURVIVAL);
        clear(l);
        BlockPos at = O.offset(8, 0, 6);
        Block[] single = {WireContent.FEEDER.get(), Power.BATTERY.get()};
        for (Block b : single) for (Direction d : Direction.Plane.HORIZONTAL) {
            l.setBlock(at, b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d), 3);
            tell(check, l, p, at, at, b.getName().getString(), d);
            l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        }
        for (MotorKind k : MotorKind.LOOSE) for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos core = at.above(k == MotorKind.LARGE ? 1 : 0);
            Motors.testPlace(k, l, core, d);
            tell(check, l, p, k == MotorKind.SMALL ? core : Wiring.under(k).at(core, d), core, k.id, d);
            l.setBlock(core, Blocks.AIR.defaultBlockState(), 3);
            clear(l);
        }
        for (Block b : new Block[]{Power.PYLON.get(), Power.LIGHT_POST.get()}) for (Direction d : Direction.Plane.HORIZONTAL) {
            l.setBlock(at, b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d), 2);
            b.setPlacedBy(l, at, l.getBlockState(at), null, ItemStack.EMPTY);
            tell(check, l, p, at, at, b.getName().getString(), d);
            l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            clear(l);
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            l.setBlock(at, Units.of(UnitKind.ELECTROLYZER).block().get().defaultBlockState().setValue(UnitBlock.FACING, d), 3);
            ((dev.trey.tfmgpetro.unit.UnitBlockEntity) l.getBlockEntity(at)).finish();
            tell(check, l, p, at, at, "electrolyzer", d);
            l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
            clear(l);
        }

        // two wires from a source to a motor by hand, and what that does
        clear(l);
        SmartBlockEntity bat = source(l, O.offset(2, 0, 2), 480);
        Motors.testPlace(MotorKind.LARGE, l, O.offset(9, 1, 4), Direction.SOUTH);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(O.offset(9, 1, 4));
        ALL.add(m);
        m.set(16, true);
        m.rate(480);
        ticks(l, 2);
        BlockPos roof = Wiring.under(MotorKind.LARGE).at(m.getBlockPos(), Direction.SOUTH);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire")), 64));
        for (int i = 0; i < 2; i++) { click(l, p, bat.getBlockPos(), i); click(l, p, roof, i); }
        List<HangingWireEntity> hung = hung(l);
        int left = p.getMainHandItem().getCount();
        ticks(l, 300);
        for (int i = 0; i < 1000 && !m.running(); i++) ticks(l, 1);
        boolean runs = m.running() && Math.abs(m.getSpeed()) == 16;
        double v = Wiring.volts(m);
        l.destroyBlock(m.getBlockPos(), false);
        ticks(l, 5);
        for (HangingWireEntity e : hung(l)) e.tick();
        int after = hung(l).size();
        check.accept(String.format("wires by hand: a source to a large motor, %d wires for %d items, %.0f V there, it %s; gone with the motor: %d left", hung.size(), 64 - left, v, runs ? "runs" : "does not run, " + m.getSpeed() + " RPM " + m.energy() + " FE", after), hung.size() == 2 && left < 64 && left > 40 && runs && v > 150 && after == 0);
        clear(l);
    }

    static List<HangingWireEntity> hung(ServerLevel l) { return l.getEntitiesOfClass(HangingWireEntity.class, new AABB(O).inflate(40), e -> !e.isRemoved()); }

    private static void tell(BiConsumer<String, Boolean> check, ServerLevel l, FakePlayer p, BlockPos at, BlockPos core, String name, Direction d) {
        how = "";
        int[] n = aim(l, p, at, core);
        check.accept(String.format("wires by hand: %s facing %s, %d of %d clicks on a terminal one sees find it %s", name, d, n[1] - n[0], n[1], how), n[1] > 20 && n[2] == 0 && n[0] <= n[1] * 0.2);
    }

    // ---- a real generator

    static CommutatorBlockEntity rotor;
    static GeneratorClutchBlockEntity clutch;
    static org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity field;

    /** A creative motor, a clutch, four rotors between two windings, and the commutator, along x from here. */
    static void generator(ServerLevel l, BlockPos p, float fieldVolts) {
        BlockState shaft = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")).defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST);
        CreativeMotorBlockEntity mo = put(l, p, shaft);
        clutch = put(l, p.east(), pg("generator_clutch").setValue(BlockStateProperties.FACING, Direction.WEST));
        for (int i = 2; i < 6; i++) put(l, p.east(i), pg("generator_induction_rotor").setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        l.setBlock(p.east(6), pg("generator_commutator").setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), 3);
        ALL.add(rotor = (CommutatorBlockEntity) l.getBlockEntity(p.east(6)));
        BlockState w = pg("winding").setValue(BlockStateProperties.AXIS, Direction.Axis.X).setValue(org.patryk3211.powergrid.kinetics.generator.winding.WindingBlock.ALONG_FIRST_AXIS, false);
        for (int side : new int[]{-1, 1}) {
            for (int i = 0; i < 4; i++) l.setBlock(p.offset(2 + i, 0, side), w.setValue(org.patryk3211.powergrid.kinetics.generator.winding.WindingBlock.PART, i == 0 ? 0 : i == 3 ? 2 : 1), 2);
            for (int i = 0; i < 4; i++) ALL.add((SmartBlockEntity) l.getBlockEntity(p.offset(2 + i, 0, side)));
        }
        field = source(l, p.offset(3, 0, 4), fieldVolts);
        ticks(l, 3);
        mo.getBehaviour(com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour.TYPE).setValue(256);
        ticks(l, 3);
        for (int side : new int[]{-1, 1}) pair(l, field, (SmartBlockEntity) l.getBlockEntity(p.offset(2, 0, side)));
        ticks(l, 100);
    }

    static double taken() { return clutch.calculateStressApplied() * Math.abs(clutch.getSpeed()); }

    static void generator(ServerLevel l, BiConsumer<String, Boolean> check) {
        double worth = Rates.machine(), suPerWatt = 94.24778 / org.patryk3211.powergrid.collections.ModdedConfigs.server().kinetics.torqueForStress.getF();
        clear(l);
        generator(l, O.offset(0, 0, 4), 40);
        SmartBlockEntity load = coil(l, O.offset(10, 0, 4), 1000);
        pair(l, rotor, load);
        ticks(l, 100);
        double open = Math.sqrt(Links2.load(load) * 1000), best = 0, rpm = 0;
        StringBuilder all = new StringBuilder();
        for (double ohms : new double[]{400, 200, 100, 50, 35, 25, 18, 12, 8}) {
            Links2.inside(load).setResistance(ohms);
            ticks(l, 200);
            double w = 0;
            for (int i = 0; i < 40; i++) { ticks(l, 1); w += Links2.load(load) / 40; }
            double part = (w - Links2.power(field)) * suPerWatt / taken();
            all.append(String.format(" %.0f ohm %.0f W %.0f%%,", ohms, w, part * 100));
            if (part > best) { best = part; rpm = rotor.getBehaviour(org.patryk3211.powergrid.kinetics.generator.rotor.RotorBehaviour.TYPE).getAngularVelocity(); }
        }
        TfmgPetro.LOG.info("[tfmgpetro selftest] generator:{} field {} W", all, Links2.power(field));
        check.accept(String.format("real generator: %.0f V open, takes %,.0f SU, at best %.0f%% of that comes out as watts, at %.0f RPM", open, taken(), best * 100, rpm), open > 100 && best > 0.5 && best <= 1.02);

        // our motors on it
        l.setBlock(load.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        ticks(l, 3);
        Motors.testPlace(MotorKind.MEDIUM, l, O.offset(12, 0, 8), Direction.SOUTH);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(O.offset(12, 0, 8));
        ALL.add(m);
        m.set(256, true);
        pair(l, rotor, m);
        ticks(l, 10);
        m.rate(480);
        m.reset();
        ticks(l, 400);
        double lo = 1e9, hi = 0;
        for (int i = 0; i < 100; i++) { ticks(l, 1); lo = Math.min(lo, Wiring.volts(m)); hi = Math.max(hi, Wiring.volts(m)); }
        boolean idle = m.running() && Math.abs(m.getSpeed()) == 256;
        double l2 = 1e9, h2 = 0, got = 0;
        for (int i = 0; i < 900; i++) { drain(m); ticks(l, 1); if (i < 800) continue; l2 = Math.min(l2, Wiring.volts(m)); h2 = Math.max(h2, Wiring.volts(m)); got += ((OnWire) m).plug().watts / 100; }
        double back = got * suPerWatt * dev.trey.tfmgpetro.Config.wireEfficiency() / taken();
        check.accept(String.format("real generator: medium motor runs on it at %.0f to %.0f V; asked for all it can take %.0f to %.0f V, %,.0f W, which gives back %.0f%% of the rotation", lo, hi, l2, h2, got, back * 100), idle && hi - lo < 5 && h2 - l2 < h2 * 0.15 && got > 2000 && back < 0.95);

        // a battery filled by it, then the generator stops: nothing runs backwards into it for free
        l.setBlock(m.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        ticks(l, 3);
        var bat = (dev.trey.tfmgpetro.power.BatteryBlockEntity) (SmartBlockEntity) put(l, O.offset(12, 0, 4), Power.BATTERY.get().defaultBlockState());
        pair(l, rotor, bat);
        int was = bat.stored();
        ticks(l, 400);
        int in = bat.stored() - was;
        l.setBlock(O.offset(0, 0, 4), Blocks.AIR.defaultBlockState(), 3);
        was = bat.stored();
        ticks(l, 400);
        double spin = Math.abs(rotor.getBehaviour(org.patryk3211.powergrid.kinetics.generator.rotor.RotorBehaviour.TYPE).getAngularVelocity());
        TfmgPetro.LOG.info("[tfmgpetro selftest] generator: battery took {} FE in 20 s; shaft off, {} FE went back out in 20 s, rotor at {} RPM", in, was - bat.stored(), spin);
        check.accept(String.format("real generator: fills a battery, %,d FE in 20 seconds", in), in > 1000);

        // Power Grid's own motors: rotation for a watt, idle and with work
        for (String id : new String[]{"electric_motor", "constant_speed_motor"}) {
            double most = 0;
            StringBuilder s = new StringBuilder();
            for (float volts : new float[]{60, 120, 240, 480}) {
                clear(l);
                var src = source(l, O, volts);
                var own = (com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity) (SmartBlockEntity) put(l, O.offset(4, 0, 4), pg(id).setValue(BlockStateProperties.FACING, Direction.EAST));
                GeneratorClutchBlockEntity work = put(l, O.offset(5, 0, 4), pg("generator_clutch").setValue(BlockStateProperties.FACING, Direction.WEST));
                own.getAllBehaviours().stream().filter(b -> b instanceof com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour).forEach(b -> ((com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour) b).setValue(64));
                pair(l, src, own);
                ticks(l, 60);
                if (own.isRemoved()) { s.append(String.format(" %.0f V: blew up,", volts)); continue; }
                double w = 0;
                for (int i = 0; i < 20; i++) { ticks(l, 1); w += out(src) / 20; }
                double su = work.isOverStressed() ? 0 : work.calculateStressApplied() * Math.abs(work.getSpeed());
                s.append(String.format(" %.0f V %.0f RPM %.0f W %.0f SU %.2f SU/W,", volts, own.getSpeed(), w, su, su / w));
                most = Math.max(most, su / w);
            }
            check.accept(String.format("Power Grid's %s:%s at most %.0f%% of what a generator needs for a watt", id, s, most / suPerWatt * 100), most > 0 && most <= suPerWatt * 1.03);
        }
        clear(l);
    }

    private WireFieldTest() {}
}
