package dev.trey.tfmgpetro.wire;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.power.Power;
import dev.trey.tfmgpetro.power.PylonBlock;
import dev.trey.tfmgpetro.unit.ElectricBlockEntity;
import dev.trey.tfmgpetro.unit.Site;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.patryk3211.powergrid.collections.ModdedDataComponents;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.base.TerminalBoundingBox;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

import static dev.trey.tfmgpetro.wire.WireSelfTest.*;

/** Transformers with wires clicked on their insulators and screws, terminals on a duct, and what a motor says when it stands. */
final class TransformerSelfTest {
    private static FakePlayer p;
    private static String how = "", seen = "";

    static FakePlayer hand(ServerLevel l) {
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "wireman"));
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    static void run(ServerLevel l, BiConsumer<String, Boolean> check) {
        p = new FakePlayer(l, new GameProfile(UUID.randomUUID(), "wireman"));
        p.setGameMode(GameType.SURVIVAL);
        var worth = org.patryk3211.powergrid.collections.ModdedConfigs.server().electricity.forgeEnergyPerWatt;
        double was = worth.get();
        worth.set(0.184);
        try {
            motorSays(l, check);
            screws(l, check);
            transformers(l, check);
            terminals(l, check);
            lines(l, check);
        } finally { worth.set(was); fresh(l); }
    }

    /** Watts over a while: at the source and at the load. */
    private static double[] mean(ServerLevel l, CreativeSourceBlockEntity s, SmartLoad load, int n) {
        double in = 0, out = 0;
        for (int i = 0; i < n; i++) { ticks(l, 1); in += out(s) / n; if (load != null) out += load.watts() / n; }
        return new double[]{in, out};
    }

    /** The blocks and the wires that hung on them. */
    static void fresh(ServerLevel l) {
        WireFieldTest.hung(l).forEach(e -> e.discard());
        clear(l);
    }

    /** As a player sets it down, on the floor. */
    private static void place(ServerLevel l, net.minecraft.world.level.block.Block b, BlockPos at) {
        p.moveTo(at.getX() + 0.5, 61, at.getZ() + 3, 180, 30);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(b));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(at.below().getCenter().add(0, 0.5, 0), Direction.UP, at.below(), false));
    }

    static List<String> keys(Object be) {
        List<Component> t = new ArrayList<>();
        if (be instanceof MotorBlockEntity m) m.lines(t); else ((IHaveGoggleInformation) be).addToGoggleTooltip(t, false);
        List<String> k = new ArrayList<>();
        for (Component c : t) collect(c, k);
        return k;
    }
    private static void collect(Component c, List<String> k) {
        if (c.getContents() instanceof TranslatableContents x) k.add(x.getKey().replace("tfmgpetro.", ""));
        for (Component s : c.getSiblings()) collect(s, k);
    }

    /** Clicks the wire in the hand on a screw, from a place where the player sees it, the way a player finds one. */
    static boolean click(ServerLevel l, BlockPos at, int i) {
        AABB box = ((TerminalBoundingBox) IElectric.getAt(l, at).terminal(l.getBlockState(at), i)).getShape().bounds().move(at);
        var key = (net.minecraft.core.component.DataComponentType<?>) ModdedDataComponents.CONNECTION_DATA.get();
        for (double far : new double[]{2.2, 1.6, 3, 2.6, 3.6}) for (double up : new double[]{0.92, 0.6}) for (int turn = 0; turn < 16; turn++) {
            double a = Math.PI / 2 + Math.PI * turn / 8;
            Vec3 to = new Vec3(box.getCenter().x, box.minY + box.getYsize() * up, box.getCenter().z);
            p.moveTo(to.x + Math.cos(a) * far, 61 + Math.max(0, Math.ceil(to.y - 61 - 1.4)), to.z + Math.sin(a) * far, 0, 0);
            p.lookAt(EntityAnchorArgument.Anchor.EYES, to);
            p.setOldPosAndRot();
            p.yHeadRotO = p.yHeadRot = p.getYRot();
            Vec3 eye = p.getEyePosition();
            if (!(p.pick(p.blockInteractionRange(), 0, false) instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK || !box.inflate(0.03).contains(b.getLocation())) { if (turn == 0 && far == 2.2) seen = " box " + box + " hit " + p.pick(p.blockInteractionRange(), 0, false).getLocation() + " eye " + eye; continue; }
            boolean second = p.getMainHandItem().has(key);
            int before = p.getMainHandItem().getCount();
            var result = p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, b);
            if (second ? p.getMainHandItem().getCount() < before : p.getMainHandItem().has(key)) return true;
            how += " [" + at.toShortString() + " " + i + (second ? " second " : " first ") + result + " at " + b.getBlockPos().toShortString() + "]";
            return false;
        }
        how += " [no view of " + at.toShortString() + " " + i + seen + "]";
        return false;
    }
    /** Both wires from one machine to another by hand. @return how many hang for it now */
    static int join(ServerLevel l, BlockPos a, int ai, BlockPos b, int bi) {
        int before = WireFieldTest.hung(l).size();
        ItemStack wire = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire")), 64);
        p.setItemInHand(InteractionHand.MAIN_HAND, wire);
        for (int i = 0; i < 2; i++) { click(l, a, ai + i); click(l, b, bi + i); }
        ticks(l, 2);
        int n = WireFieldTest.hung(l).size() - before;
        if (n != 2) dev.trey.tfmgpetro.TfmgPetro.LOG.info("[tfmgpetro selftest] FAIL click: {}", how);
        how = "";
        return n;
    }

    /** The foundation put down and its parts clicked on it. */
    static ElectricBlockEntity build(ServerLevel l, BlockPos o, UnitKind k) {
        ElectricBlockEntity u = put(l, o, Units.of(k).block().get().defaultBlockState());
        for (var x : Site.kit(k).parts()) {
            p.moveTo(o.getX() + 0.5, 61, o.getZ() + 4, 180, 0);
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(x.item()));
            p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(o.getCenter().add(0, 0.2, 0), Direction.UP, o, false));
        }
        return u;
    }

    static MotorBlockEntity motor(ServerLevel l, MotorKind k, BlockPos at, int volts) {
        Motors.testPlace(k, l, at, Direction.EAST);
        MotorBlockEntity m = (MotorBlockEntity) l.getBlockEntity(at);
        ALL.add(m);
        m.set(64, true);
        m.rate(volts);
        return m;
    }

    /** Trey's small motor with red and blue wires from a switched off breaker, and the other ways to stand still. */
    private static void motorSays(ServerLevel l, BiConsumer<String, Boolean> check) {
        fresh(l);
        MotorBlockEntity large = motor(l, MotorKind.LARGE, O.offset(9, 1, 5), 240);
        kit(l, large);
        BlockPos duct = Wiring.under(MotorKind.LARGE).at(large.getBlockPos(), Direction.EAST).above();
        l.setBlock(duct, Ducts.DUCT.get().defaultBlockState(), 3);
        DuctBlock.greet(l, duct, Direction.DOWN);
        DuctNet.at(l, duct).put(1e9);
        var tag = large.getUpdateTag(l.registryAccess());
        check.accept("motor: goggles get the live duct voltage even with bare screws", tag.getBoolean("OnDuct") && tag.getInt("MotorVolts") > 0 && tag.getInt("MotorVolts") == Math.round(large.terminalVolts()) && tag.getFloat("Volts") == 0);
        fresh(l);
        CreativeSourceBlockEntity s = source(l, O, 240);
        FeederBlockEntity f = put(l, O.offset(3, 0, 0), WireContent.FEEDER.get().defaultBlockState());
        f.limit(0);
        BlockPos at = O.offset(9, 0, 5);
        MotorBlockEntity m = motor(l, MotorKind.SMALL, at, 240);
        ticks(l, 60);
        List<String> bare = keys(m);
        pair(l, s, f);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("powergrid:insulated_copper_wire")), 64));
        click(l, f.getBlockPos(), 2);
        click(l, at, 0);
        ticks(l, 60);
        List<String> one = keys(m);
        click(l, f.getBlockPos(), 3);
        click(l, at, 1);
        ticks(l, 400);
        List<String> runs = keys(m);
        boolean ran = m.running();
        f.set(false);
        ticks(l, 200);
        List<String> off = keys(m);
        check.accept("motor says why it stands: no wires " + bare + ", one " + one + ", ran " + ran + " " + runs + ", off " + off + " " + m.energy(), bare.contains("motor.no_wires") && bare.contains("motor.screws_top") && one.contains("motor.one_wire")
                && ran && runs.contains("wire.takes") && !runs.contains("motor.screws_top") && off.contains("motor.dead") && off.contains("motor.kept") && !off.contains("motor.stored") && m.energy() > 0);

        // fed with FE by a cable tray beside it, as on station 8
        fresh(l);
        m = motor(l, MotorKind.SMALL, at, 240);
        BlockPos tray = at.relative(Direction.SOUTH, 1);
        place(l, Ducts.TRAY.get(), tray);
        place(l, Ducts.TRAY.get(), tray.south());
        boolean joined = l.getBlockState(tray).getValue(DuctBlock.ARM.get(Direction.NORTH));
        for (int i = 0; i < 300; i++) { DuctNet.at(l, tray.south()).put(5000); DuctNet.testTick(l); ticks(l, 1); }
        List<String> fe = keys(m);
        check.accept("small motor on a cable tray beside it: joined " + joined + ", runs " + m.running() + ", says " + fe + " " + m.energy() + " FE " + DuctNet.at(l, tray).energy() + " " + DuctNet.at(l, tray).size(), joined && m.running() && fe.contains("motor.fe_from") && !fe.contains("motor.none"));
    }

    /** Every insulator and screw of the three transformers, clicked from where people stand, in all four directions. */
    private static void screws(ServerLevel l, BiConsumer<String, Boolean> check) {
        for (UnitKind k : new UnitKind[]{UnitKind.TRANSFORMER, UnitKind.BIG_TRANSFORMER, UnitKind.LINE_TRANSFORMER}) for (Direction d : Direction.Plane.HORIZONTAL) {
            fresh(l);
            BlockPos o = O.offset(9, 0, 7);
            l.setBlock(o, Units.of(k).block().get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, d), 3);
            ((ElectricBlockEntity) l.getBlockEntity(o)).finish();
            ticks(l, 2);
            WireFieldTest.tell(check, l, p, o, o, k.id, d);
        }
    }

    private static void transformers(ServerLevel l, BiConsumer<String, Boolean> check) {
        for (UnitKind k : new UnitKind[]{UnitKind.TRANSFORMER, UnitKind.BIG_TRANSFORMER}) {
            // wires in on top at 13.8 kV, wires out in front at 480 V: no duct, no tray
            fresh(l);
            CreativeSourceBlockEntity s = source(l, O.offset(2, 0, 7), 13_800);
            BlockPos o = O.offset(7, 0, 7);
            ElectricBlockEntity u = build(l, o, k);
            SmartLoad load = new SmartLoad(l, O.offset(12, 0, 9), 100);
            ticks(l, 30);
            List<String> bare = keys(u);
            int a = join(l, s.getBlockPos(), 0, o, 0), b = join(l, o, 2, load.pos, 0);
            ticks(l, 600);
            double[] w = mean(l, s, load, 200);
            double in = w[0], got = w[1];
            List<String> says = keys(u);
            var saved = u.saveWithFullMetadata(l.registryAccess());
            var copy = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(o, u.getBlockState(), saved, l.registryAccess());
            var again = copy == null ? null : copy.saveWithoutMetadata(l.registryAccess());
            for (int i = 0; i < 2; i++) {
                double held = u.tanks(i).isEmpty() ? 0 : u.tanks(i).getFirst().spare();
                check.accept(k.id + ": wire buffer " + i + " survives a reload, " + held + " FE", held > 0 && again != null && again.getDouble("WireBuffer" + i) == held && again.getBoolean("Takes" + i) == (i == 0));
            }
            check.accept(String.format("%s: %d and %d wires by hand, %.0f W in at 13.8 kV, %.0f W out, lines %s", k.id, a, b, in, got, says), a == 2 && b == 2 && bare.contains("wire.top") && bare.contains("wire.front")
                    && got > 2000 && got < 2900 && in >= got * 0.99 && in < got * 1.1 && says.contains("wire.side_takes") && says.contains("wire.side_gives"));
            // the source gone: nothing is left over that keeps the load going
            s.setValue(0);
            ticks(l, 2000);
            check.accept(String.format("%s: source off, %.0f W are left at the load", k.id, load.watts()), load.watts() < 1);

            // the other way: 480 V in front, 13.8 kV from the top to a motor with the High Voltage Kit
            fresh(l);
            s = source(l, O.offset(2, 0, 9), 480);
            u = build(l, o, k);
            MotorBlockEntity m = motor(l, MotorKind.LARGE, O.offset(14, 1, 9), 240);
            kit(l, m);
            a = join(l, s.getBlockPos(), 0, o, 2);
            b = join(l, o, 0, Wiring.under(MotorKind.LARGE).at(m.getBlockPos(), Direction.EAST), 0);
            ticks(l, 2000);
            double from = mean(l, s, null, 400)[0];
            check.accept(String.format("%s the other way: %d and %d wires, high voltage motor runs %b at %.0f V, source %.0f W on average", k.id, a, b, m.running(), Wiring.volts(m), from), a == 2 && b == 2 && m.running() && Wiring.volts(m) > 12_000 && from > 50);
        }

        // a duct feeds it, the front screws feed a motor; no tray anywhere
        fresh(l);
        BlockPos o = O.offset(9, 0, 7);
        ElectricBlockEntity u = build(l, o, UnitKind.TRANSFORMER);
        BlockPos duct = o.relative(Direction.NORTH, 3).above();
        l.setBlock(duct, Ducts.DUCT.get().defaultBlockState(), 3);
        DuctBlock.greet(l, duct, Direction.SOUTH);
        MotorBlockEntity m = motor(l, MotorKind.MEDIUM, O.offset(15, 0, 10), 480);
        ticks(l, 20);
        int b = join(l, o, 2, Wiring.under(MotorKind.MEDIUM).at(m.getBlockPos(), Direction.EAST), 0);
        double fed = 0;
        for (int i = 0; i < 600; i++) { if (DuctNet.at(l, duct) instanceof DuctNet n) fed += n.put(2000); ticks(l, 1); }
        double used = 0;
        for (int i = 0; i < 200; i++) { used += DuctNet.at(l, duct).put(2000); ticks(l, 1); }
        used /= 200;
        check.accept(String.format("unit transformer fed by a duct, %d wires from its front: motor runs %b at %.0f V, takes %.1f FE per tick from the duct for %.1f used, %s %s %d FE", b, m.running(), Wiring.volts(m), used, m.use(), keys(u), keys(m), m.energy()), b == 2 && m.running() && Math.abs(Wiring.volts(m) - 480) < 40 && used >= m.use() * 0.97 && used < m.use() * 1.2);
        for (int i = 0; i < 10; i++) { DuctNet.at(l, duct).take(1e9); ticks(l, 1); } // a line gives so much a tick at most
        ticks(l, 1200);
        check.accept(String.format("unit transformer: duct empty, the motor stands once the buffers are used up, %.0f V %s %d FE", Wiring.volts(m), keys(u), m.energy()), !m.running());
    }

    static void kit(ServerLevel l, MotorBlockEntity m) {
        BlockPos roof = Wiring.under(MotorKind.LARGE).at(m.getBlockPos(), Direction.EAST);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Motors.KIT.get()));
        p.gameMode.useItemOn(p, l, p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(roof.getCenter().add(0, 0.4, 0), Direction.UP, roof, false));
        m.set(64, true);
    }

    /** A Tray Terminal put on a Power Duct works at its 13.8 kV. */
    private static void terminals(ServerLevel l, BiConsumer<String, Boolean> check) {
        for (boolean duct : new boolean[]{true, false}) {
            fresh(l);
            BlockPos d = O.offset(2, 0, 3);
            l.setBlock(d, (duct ? Ducts.DUCT : Ducts.TRAY).get().defaultBlockState(), 3);
            TerminalBlockEntity t = put(l, d.east(), (duct ? WireContent.LOW : WireContent.HIGH).get().defaultBlockState());
            boolean joined = l.getBlockState(d).getValue(DuctBlock.ARM.get(Direction.EAST));
            MotorKind kind = duct ? MotorKind.LARGE : MotorKind.MEDIUM;
            MotorBlockEntity m = motor(l, kind, O.offset(9, duct ? 1 : 0, 5), duct ? 240 : 480);
            if (duct) kit(l, m);
            ticks(l, 5);
            int n = join(l, t.getBlockPos(), 0, Wiring.under(kind).at(m.getBlockPos(), Direction.EAST), 0);
            for (int i = 0; i < 600; i++) { if (DuctNet.at(l, d) instanceof DuctNet net) net.put(5000); ticks(l, 1); }
            double v = Wiring.volts(m);
            check.accept(String.format("%s terminal on a %s: arm %b, %d wires, motor runs %b at %.0f V %s %d FE %s", duct ? "tray" : "duct", duct ? "power duct" : "cable tray", joined, n, m.running(), v, keys(m), m.energy(), keys(t)), joined && n == 2 && m.running() && Math.abs(v - (duct ? 13_800 : 480)) < (duct ? 600 : 40));
        }
    }

    /** Two line transformers joined by wires on their top insulators carry 69 kV without a pylon. */
    private static void lines(ServerLevel l, BiConsumer<String, Boolean> check) {
        fresh(l);
        BlockPos a = O.offset(3, 0, 8), b = O.offset(14, 0, 8);
        ElectricBlockEntity one = build(l, a, UnitKind.LINE_TRANSFORMER), two = build(l, b, UnitKind.LINE_TRANSFORMER);
        CreativeSourceBlockEntity s = source(l, O.offset(3, 0, 12), 13_800);
        SmartLoad load = new SmartLoad(l, O.offset(14, 0, 12), 40_000);
        ticks(l, 30);
        List<String> bare = keys(one);
        int w = join(l, a, 0, b, 0) + join(l, s.getBlockPos(), 0, a, 2) + join(l, b, 2, load.pos, 0);
        ticks(l, 4000);
        double[] r = mean(l, s, load, 2000);
        check.accept(String.format("two line transformers: %d wires, %.0f W in at 13.8 kV, %.0f W out, lines %s and %s", w, r[0], r[1], keys(one), keys(two)), w == 6 && r[1] > 4000 && r[1] < 5200 && r[0] >= r[1] * 0.99 && r[0] < r[1] * 1.2 && bare.contains("wire.top"));
        // Two empty ducts draw from the same high side, sharing the one limit.
        for (Direction d : new Direction[]{Direction.WEST, Direction.EAST}) {
            BlockPos q = b.north().relative(d, 3);
            l.setBlock(q, Ducts.DUCT.get().defaultBlockState(), 3);
            DuctBlock.greet(l, q, d.getOpposite());
        }
        two.limit(1);
        ticks(l, 1);
        var ducts = two.tanks(1);
        double received = ducts.stream().mapToDouble(t -> t.room() * t.fill()).sum();
        check.accept("line transformer: two ducts share the one percent limit, " + received + " FE", ducts.size() == 2 && received > 0 && received <= two.passes() / 100);
        fresh(l);
    }

    /** A resistor of Power Grid as a load. */
    private static final class SmartLoad {
        final com.simibubi.create.foundation.blockEntity.SmartBlockEntity block;
        final BlockPos pos;
        SmartLoad(ServerLevel l, BlockPos at, double ohms) { block = coil(l, at, ohms); pos = at; }
        double watts() { return Links2.load(block); }
    }

    private TransformerSelfTest() {}
}
