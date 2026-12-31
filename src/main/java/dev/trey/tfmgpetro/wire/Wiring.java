package dev.trey.tfmgpetro.wire;

import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.motor.MotorBlock;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.MotorPartBlock;
import dev.trey.tfmgpetro.motor.Motors;
import dev.trey.tfmgpetro.power.BatteryBlockEntity;
import dev.trey.tfmgpetro.power.PostBlockEntity;
import dev.trey.tfmgpetro.power.PylonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.base.ITerminalPlacement;

import javax.annotation.Nullable;
import java.util.List;

/** Our machines with terminals for the wires of Power Grid. They take FE as before, and both at once if they like. */
public final class Wiring {
    public static MotorBlockEntity motor(BlockPos p, BlockState s) { return ((MotorBlock) s.getBlock()).kind == MotorKind.EXTRA ? new MotorBlockEntity(Motors.ENTITY.get(), p, s) : new Motor(p, s); }
    public static MotorPartBlock.Socket socket(BlockPos p, BlockState s) { return new Socket(p, s); }
    public static PostBlockEntity post(BlockPos p, BlockState s) { return new Post(p, s); }
    public static BatteryBlockEntity battery(BlockPos p, BlockState s) { return new Battery(p, s); }
    public static PylonBlockEntity pylon(BlockPos p, BlockState s) { return new Pylon(p, s); }

    /** For whoever asks what power is worth. */
    public static double wattPerSu() { return Rates.wattPerSu(); }
    public static double fePerWatt() { return Rates.stored(); }
    /** FE one watt stands for in a machine of ours. */
    public static double feWorth() { return Rates.machine(); }

    static MotorKind.Spot under(MotorKind k) { return Motor.under(k); }

    /** The screws of our machine that has this block, as boxes in the world, plus and minus in turn. Empty for anything else. */
    public static List<net.minecraft.world.phys.AABB> screws(Level l, BlockPos p) {
        Object be = l.getBlockState(p).getBlock() instanceof MotorPartBlock ? l.getBlockEntity(MotorPartBlock.core(l.getBlockState(p), p)) : l.getBlockEntity(p);
        if (!(be instanceof OnWire)) be = Part.owner(l, p);
        if (!(be instanceof OnWire w && be instanceof net.minecraft.world.level.block.entity.BlockEntity e)) return List.of();
        var boxes = new java.util.ArrayList<net.minecraft.world.phys.AABB>(4);
        for (int i = 0; i < w.terminalCount(); i++)
            if (w.terminal(e.getBlockState(), i) instanceof org.patryk3211.powergrid.electricity.base.TerminalBoundingBox t) boxes.add(t.getShape().bounds().move(e.getBlockPos()));
        return boxes;
    }

    /** Volts between the terminals, 0 without. */
    public static double volts(Object be) { return be instanceof OnWire w && w.plug() != null ? w.plug().volts : 0; }
    /** There are wires on it, but nothing comes through them: a breaker is open somewhere, or the generator stands still. */
    public static boolean cut(Object be) { return be instanceof OnWire w && w.plug() != null && w.plug().wired && w.plug().volts < 5; }
    /** Only the terminals are told to the clients; the numbers for goggles we send ourselves, once a second. */
    static <T extends com.simibubi.create.foundation.blockEntity.SmartBlockEntity & org.patryk3211.powergrid.electricity.base.IElectricEntity> ElectricBehaviour wires(T be) {
        ElectricBehaviour w = new ElectricBehaviour(be);
        w.reducedSync();
        return w;
    }

    static void end(BlockEntityBehaviour b) { if (b instanceof ElectricBehaviour e) e.remove(); }

    /** Whole FE out of parts of them. */
    static final class Purse {
        private double owed;
        int add(double fe) {
            owed += fe;
            int n = (int) owed;
            owed -= n;
            return n;
        }
    }

    // ---- motors

    private static final class Motor extends MotorBlockEntity implements OnWire {
        /** Which of its blocks the terminals are on, null for the core. */
        static MotorKind.Spot under(MotorKind k) { return k == MotorKind.SMALL ? null : k.roof(); }
        static Studs studs(MotorKind k) { return k == MotorKind.SMALL ? Studs.SMALL_MOTOR : k == MotorKind.MEDIUM ? Studs.MEDIUM_MOTOR : Studs.LARGE_MOTOR; }
        private Plug plug;
        private ElectricBehaviour wires;
        private final Purse purse = new Purse();

        Motor(BlockPos p, BlockState s) { super(Motors.ENTITY.get(), p, s); }

        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return kit() ? Studs.HIGH_MOTOR : studs(kind); }

        /** Told as seen from the core. */
        @Override public ITerminalPlacement terminal(BlockState s, int i) {
            var box = OnWire.super.terminal(s, i);
            return under(kind) != null && box instanceof org.patryk3211.powergrid.electricity.base.TerminalBoundingBox b ? b.offset(Vec3.atLowerCornerOf(under(kind).at(BlockPos.ZERO, s.getValue(MotorBlock.FACING)))) : box;
        }

        @Override public void addBehaviours(List<BlockEntityBehaviour> all) {
            super.addBehaviours(all);
            all.add(wires = wires(this));
        }
        @Override protected boolean wired() { return true; }
        @Override protected void terminals() { if (wires != null) wires.refreshConnectionEntities(); }
        @Override protected double volts() { return plug.wired && duct() == null ? plug.volts : super.volts(); }
        @Override protected boolean sags() { return duct() == null && plug.sags(); }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, false); }

        @Override public void tick() {
            super.tick();
            if (level == null || level.isClientSide) return;
            // On a power duct already: nothing through the wires as well.
            double want = duct() != null ? 0 : asks();
            plug.top = rated();
            double got = plug.draw(want / Rates.machine(), kind.use(256) * 0.05 / Rates.machine(), rated() * 0.8) * Rates.machine();
            int n = purse.add(got);
            gets(n, plug.watts > 0.5); // an open switch still lets a millionth of an ampere through
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); }
        @Override protected int hooked() { if (level != null && !level.isClientSide) plug.look(this); return plug.hooked; }
        @Override protected void wireLines(List<Component> t) { if (plug.hooked == 2 && plug.volts >= 1) plug.goggles(t); }
    }

    /** The unseen blocks of a big motor. The one under the terminals passes a wire on to the motor. */
    private static final class Socket extends MotorPartBlock.Socket implements IElectric {
        Socket(BlockPos p, BlockState s) { super(p, s); }

        private boolean roof(BlockState s) { return s.getBlock() instanceof MotorPartBlock b && b.kind.spot(s.getValue(MotorPartBlock.PART)).equals(Motor.under(b.kind)); }
        @Override public int terminalCount() { return roof(getBlockState()) ? 2 : 0; }
        @Override public boolean accepts(ItemStack wire) { return true; }
        @Override public ITerminalPlacement terminal(BlockState s, int i) { return roof(s) ? (level != null && level.getBlockEntity(MotorPartBlock.core(s, worldPosition)) instanceof MotorBlockEntity m && m.kit() ? Studs.HIGH_MOTOR : Motor.studs(((MotorPartBlock) s.getBlock()).kind)).at(s.getValue(MotorPartBlock.FACING), i) : null; }

        @Override public InteractionResult onWire(BlockState s, UseOnContext c) {
            BlockPos core = MotorPartBlock.core(s, c.getClickedPos());
            Level l = c.getLevel();
            if (!roof(s) || !(l.getBlockEntity(core) instanceof Motor m)) return InteractionResult.PASS;
            return m.onWire(l.getBlockState(core), new UseOnContext(l, c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(c.getClickLocation(), c.getClickedFace(), core, false)));
        }

        @Nullable @Override public ElectricBehaviour getBehaviour(Level l, BlockPos p, BlockState s) { return roof(s) ? BlockEntityBehaviour.get(l, MotorPartBlock.core(s, p), ElectricBehaviour.TYPE) : null; }
    }

    // ---- lamps

    private static final class Post extends PostBlockEntity implements OnWire {
        private Plug plug;
        private ElectricBehaviour wires;
        private final Purse purse = new Purse();

        Post(BlockPos p, BlockState s) { super(p, s); }
        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return Studs.POST; }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) { all.add(wires = wires(this)); }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, false); }

        @Override public void tick() {
            super.tick();
            if (level.isClientSide) return;
            double want = on() || stored() < capacity() ? uses() * (stored() < capacity() * 0.95 ? 2 : 1) : 0;
            int n = purse.add(plug.draw(want / Rates.machine()) * Rates.machine());
            if (n > 0) put(n, false);
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); dev.trey.tfmgpetro.GoggleText.last(t); return true; }
    }

    // ---- the electrolyzer; the other units only turn

    public static dev.trey.tfmgpetro.unit.UnitBlockEntity unit(BlockPos p, BlockState s) { return s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock b && b.kind == dev.trey.tfmgpetro.unit.UnitKind.ELECTROLYZER ? new Unit(p, s) : s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock b && b.kind == dev.trey.tfmgpetro.unit.UnitKind.BIG_MOTOR ? new BigMotor(p, s) : s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock b && studs(b.kind) != null ? new Transformer(p, s) : dev.trey.tfmgpetro.unit.Units.make(p, s); }

    /** Where the screws of a unit are, null if it has none or is a motor or the electrolyzer with their own. */
    private static Studs studs(dev.trey.tfmgpetro.unit.UnitKind k) {
        return switch (k) { case TRANSFORMER -> Studs.TRANSFORMER; case BIG_TRANSFORMER -> Studs.BIG_TRANSFORMER; case LINE_TRANSFORMER -> Studs.LINE_TRANSFORMER; default -> null; };
    }

    // ---- transformers: a pair of screws for each side

    /**
     * Each pair works with the side it belongs to, on the line there or, without one, on a little buffer of its own, and the transformer moves
     * power between the two sides as ever. It finds out by itself which way: volts that are there while it gives nothing come from elsewhere,
     * so it takes from the wires; else it holds its own.
     */
    private static final class Transformer extends dev.trey.tfmgpetro.unit.ElectricBlockEntity implements OnWire {
        private Plug[] pairs;
        private ElectricBehaviour wires;
        private final Limits[] limits = {new Limits(), new Limits()};
        /** FE that went over the screws and is not booked yet: owed to the side, or by it. */
        private final double[] open = new double[2], got = new double[2], was = new double[2];
        private final boolean[] takes = new boolean[2], idle = new boolean[2];
        private final int[] odd = new int[2];

        Transformer(BlockPos p, BlockState s) { super(p, s); }
        private Plug pair(int side) {
            if (pairs == null) pairs = new Plug[]{new Plug(), new Plug()};
            return pairs[side];
        }
        @Override public Plug plug() { return pair(0); }
        @Override public Studs studs() { return Wiring.studs(kind); }
        @Override public int terminalCount() { return 4; }
        @Override public InteractionResult onWire(BlockState s, UseOnContext c) { return sections() == 0 ? InteractionResult.PASS : OnWire.super.onWire(s, c); }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) { super.addBehaviours(all); all.add(wires = wires(this)); }
        @Override public void buildCircuit(CircuitBuilder b) {
            b.setTerminalCount(4);
            for (int i = 0; i < 2; i++) pair(i).add(b, true, i * 2);
        }
        @Override protected boolean wired(int side) { return pair(side).hooked == 2; }
        @Override protected double screwVolts(int side) { return pair(side).hooked == 2 ? pair(side).volts : 0; }

        @Override public void tick() {
            super.tick();
            if (level == null || level.isClientSide) return;
            for (int side = 0; side < 2; side++) screws(side);
        }

        private void screws(int side) {
            Plug p = pair(side);
            if (p.loose()) { limits[side].thin = 0; limits[side].held = idle[side] = false; odd[side] = 0; p.tell(this); return; }
            dev.trey.tfmgpetro.duct.Tank t = may() && p.hooked == 2 ? tanks(side).stream().findFirst().orElse(null) : null;
            if (t == null) { p.rest(); p.tell(this); return; }
            double emf = sideVolts(side), fe = Rates.stored(), rate = passes() * limit() / 100 / fe;
            p.most = limits[side].amps(wires, level.getGameTime(), p.volts < 1 ? 0 : Math.abs(p.watts) / p.volts, side * 2);
            // Which way: a few ticks of the same before it turns round.
            // With nothing to give it holds no voltage at all, or it would read its own.
            boolean odds = takes[side] ? p.volts < emf * 0.3 : idle[side] && p.volts >= emf * 0.5;
            odd[side] = odds ? odd[side] + 1 : 0;
            boolean turn = odd[side] > 5;
            if (turn) { takes[side] = !takes[side]; odd[side] = 0; got[side] = 0; }
            if (takes[side]) {
                double last = p.hold(0, rate, 0, 0);
                if (turn) open[side] += Math.min(0, last) * fe;
                double e = t.fill() * t.room(), want = open[side] >= rate * fe ? 0 : Math.clamp(got[side] - 0.5 * (e - was[side]) + 0.15 * (0.85 * t.room() - e), 0, t.space());
                was[side] = e;
                got[side] = p.draw(Math.min(want / fe, p.most * Math.max(p.volts, Config.wireLeastVolts())), rate * 0.05) * fe;
                open[side] += got[side];
                idle[side] = false;
            } else {
                double last = p.draw(0);
                if (turn) open[side] += last * fe;
                double give = open[side] <= -rate * fe ? 0 : t.spare() / fe;
                open[side] += Math.min(0, p.hold(give > 0 ? emf : 0, rate, give, 0)) * fe;
                idle[side] = give <= 0;
            }
            // A change of direction cannot cancel what the wires already took or paid.
            if (open[side] < 0) open[side] += t.take(-open[side]);
            else if (open[side] > 0) open[side] -= t.put(open[side]);
            p.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
            super.write(t, r, client);
            for (int i = 0; i < 2; i++) if (client) { pair(i).write(t); limits[i].write(t, i); } else { t.putDouble("Open" + i, open[i]); t.putBoolean("Takes" + i, takes[i]); }
        }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
            super.read(t, r, client);
            for (int i = 0; i < 2; i++) if (client) { pair(i).read(t); limits[i].read(t, i); } else { open[i] = t.getDouble("Open" + i); takes[i] = t.getBoolean("Takes" + i); }
        }
        /** Per side one line: what its screws are for while they are bare, else what goes over them. */
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
            super.addToGoggleTooltip(t, sneaking);
            if (sections() == 0) return true;
            for (int i = 0; i < 2; i++) {
                Plug p = pair(i);
                String v = dev.trey.tfmgpetro.duct.DuctNet.show(sideVolts(i), "V");
                if (p.hooked == 0) Plug.line(t, net.minecraft.ChatFormatting.DARK_GRAY, "tfmgpetro.wire." + (i == 0 ? "top" : "front"), v);
                else if (p.hooked == 1) Plug.line(t, net.minecraft.ChatFormatting.YELLOW, "tfmgpetro.wire.side_one", v);
                else if (p.volts < 1) Plug.line(t, net.minecraft.ChatFormatting.YELLOW, "tfmgpetro.wire.side_dead", v);
                else Plug.line(t, net.minecraft.ChatFormatting.AQUA, p.watts < -1 ? "tfmgpetro.wire.side_gives" : "tfmgpetro.wire.side_takes", v, String.format("%,d", Math.round(Math.abs(p.watts))), String.format("%.1f", Math.abs(p.watts) / p.volts));
                limits[i].goggles(t);
            }
            dev.trey.tfmgpetro.GoggleText.last(t);
            return true;
        }
    }

    /**
     * The unseen blocks of the units. A click with a wire on one of a transformer's insulators, which stand on them, goes on to its foundation.
     */
    public static dev.trey.tfmgpetro.unit.UnitPartBlock part(net.minecraft.world.level.block.state.BlockBehaviour.Properties p) { return new Part(p); }

    private static final class Part extends dev.trey.tfmgpetro.unit.UnitPartBlock implements IElectric {
        Part(Properties p) { super(p); }
        static dev.trey.tfmgpetro.unit.UnitBlockEntity owner(Level l, BlockPos p) { return unit(l, p); }
        @Override public int terminalCount() { return 0; }
        @Override public boolean accepts(ItemStack wire) { return true; }
        @Override public ITerminalPlacement terminal(BlockState s, int i) { return null; }

        /** The foundation, if this is a block of a finished transformer. */
        private static Transformer of(Level l, BlockPos p) {
            return unit(l, p) instanceof Transformer t && t.sections() > 0 ? t : null;
        }
        @Override public InteractionResult onWire(BlockState s, UseOnContext c) {
            Level l = c.getLevel();
            Transformer t = of(l, c.getClickedPos());
            if (t == null) return InteractionResult.PASS;
            BlockPos core = t.getBlockPos();
            return t.onWire(l.getBlockState(core), new UseOnContext(l, c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(c.getClickLocation(), c.getClickedFace(), core, false)));
        }
        @Nullable @Override public ElectricBehaviour getBehaviour(Level l, BlockPos p, BlockState s) {
            Transformer t = of(l, p);
            return t == null ? null : BlockEntityBehaviour.get(t, ElectricBehaviour.TYPE);
        }
        @Override protected VoxelShape getShape(BlockState s, net.minecraft.world.level.BlockGetter l, BlockPos p, net.minecraft.world.phys.shapes.CollisionContext c) {
            VoxelShape own = super.getShape(s, l, p, c);
            Transformer t = l instanceof Level w ? of(w, p) : null;
            return t == null ? own : screws(own, t.studs(), t.facing(), p.subtract(t.getBlockPos()));
        }
    }

    private static final class Unit extends dev.trey.tfmgpetro.unit.UnitBlockEntity implements OnWire {
        private Plug plug;
        private ElectricBehaviour wires;
        private final Purse purse = new Purse();

        Unit(BlockPos p, BlockState s) { super(p, s); }
        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return Studs.UNIT; }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) { super.addBehaviours(all); all.add(wires = wires(this)); }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, false); }

        @Override public void tick() {
            super.tick();
            if (level == null || level.isClientSide) return;
            int n = purse.add(plug.draw(Math.min(Config.electrolyzerPower() * 1.25, powerUse() + powerRoom() / 60.0) / Rates.machine()) * Rates.machine());
            if (n > 0) power(n, false);
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); dev.trey.tfmgpetro.GoggleText.last(t); return true; }
    }

    /** The extra large motor. Its wires end at the foundation, the motor itself sits further up. */
    private static final class BigMotor extends dev.trey.tfmgpetro.unit.BigMotorBlockEntity implements OnWire {
        private Plug plug;
        private ElectricBehaviour wires;
        private final Purse purse = new Purse();

        BigMotor(BlockPos p, BlockState s) { super(p, s); }
        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return Studs.BIG_MOTOR; }
        @Override public double wireVolts() { return plug.wired ? plug.volts : 0; }
        @Override public boolean wireSags() { return plug.sags(); }
        @Override public int hooked() { if (level != null && !level.isClientSide) plug.look(this); return plug.hooked; }
        @Override public void wireLines(List<Component> t) { if (plug.hooked == 2 && plug.volts >= 1) plug.goggles(t); }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) { super.addBehaviours(all); all.add(wires = wires(this)); }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, false); }

        @Override public void tick() {
            super.tick();
            if (level == null || level.isClientSide) return;
            MotorBlockEntity m = motor();
            double want = m == null || m.duct() != null ? 0 : m.asks();
            plug.top = m == null ? 0 : m.rated();
            int n = purse.add(plug.draw(want / Rates.machine(), MotorKind.EXTRA.use(256) * 0.05 / Rates.machine(), m == null ? 4160 : m.rated() * 0.8) * Rates.machine());
            if (m != null) m.gets(n, plug.watts > 0.5);
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); }
    }

    // ---- what holds a voltage

    /** The voltage, set at the front like any number in Create, in tens. */
    private static ScrollValueBehaviour dial(com.simibubi.create.foundation.blockEntity.SmartBlockEntity be, double y, double z) {
        ScrollValueBehaviour v = new ScrollValueBehaviour(Component.translatable("tfmgpetro.wire.volts"), be, new CenteredSideValueBoxTransform((s, d) -> s.getValue(BlockStateProperties.HORIZONTAL_FACING) == d) {
            @Override protected Vec3 getSouthLocation() { return new Vec3(0.5, y / 16, z / 16); }
        });
        v.between(1, 200);
        v.value = Config.wireVolts() / 10;
        return v.withFormatter(n -> n * 10 + "V");
    }

    private static final class Battery extends BatteryBlockEntity implements OnWire {
        private Plug plug;
        private ElectricBehaviour wires;
        private ScrollValueBehaviour volts;
        /** FE that went over the wires and is not booked yet; below zero it owes them and gives nothing. */
        private double open;
        private final Limits limits = new Limits();

        Battery(BlockPos p, BlockState s) { super(p, s); }
        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return Studs.BATTERY; }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) {
            all.add(wires = wires(this));
            all.add(volts = dial(this, 2.6, 15));
        }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, true); }

        @Override public void tick() {
            super.tick();
            if (level.isClientSide) return;
            if (plug.loose()) { limits.thin = 0; plug.tell(this); return; }
            plug.most = limits.amps(wires, level.getGameTime(), plug.volts < 1 ? 0 : Math.abs(plug.watts) / plug.volts);
            double fe = Rates.stored(), emf = volts.getValue() * 10;
            int give = take(Integer.MAX_VALUE, true), room = put(Integer.MAX_VALUE, true);
            open += plug.hold(emf, (double) Config.batteryRate() * bankSize() / fe, open <= -1 ? 0 : give / fe, room / fe) * fe;
            if (open >= 1) { int n = (int) open; put(n, false); open -= n; } // what a full bank cannot take is lost
            else if (open <= -1) open += take((int) Math.ceil(-open), false);
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) { plug.write(t); limits.write(t); } else t.putDouble("Open", open); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) { plug.read(t); limits.read(t); } else open = t.getDouble("Open"); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); limits.goggles(t); dev.trey.tfmgpetro.GoggleText.last(t); return true; }
    }

    /** A pylon also gives high voltage: over 2,000 V in larger steps. */
    private static final int[] HIGH = {2400, 3300, 4160, 6000, 8000, 10_000, 13_800};
    static int volts(int dial) { return dial <= 200 ? dial * 10 : HIGH[Math.min(dial - 201, HIGH.length - 1)]; }
    private static ScrollValueBehaviour high(ScrollValueBehaviour v) { return v.between(1, 200 + HIGH.length).withFormatter(n -> volts(n) + "V"); }

    private static final class Pylon extends PylonBlockEntity implements OnWire {
        private Plug plug;
        private ElectricBehaviour wires;
        private ScrollValueBehaviour volts;
        private double open;
        private final Limits limits = new Limits();

        Pylon(BlockPos p, BlockState s) { super(p, s); }
        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return Studs.PYLON; }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) {
            all.add(wires = wires(this));
            all.add(volts = high(dial(this, 3, 15)));
        }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, true); }

        @Override public void tick() {
            super.tick();
            if (level.isClientSide) return;
            if (plug.loose()) { limits.thin = 0; plug.tell(this); return; }
            plug.most = limits.amps(wires, level.getGameTime(), plug.volts < 1 ? 0 : Math.abs(plug.watts) / plug.volts);
            double fe = Rates.stored(), rate = Config.lineRate() / fe;
            if (out()) {
                int give = on() ? Math.min(Config.lineRate(), take(Integer.MAX_VALUE, true)) : 0;
                open += plug.hold(volts(volts.getValue()), rate, open <= -1 ? 0 : give / fe, 0) * fe;
                if (open <= -1) open += take((int) Math.ceil(-open), false);
                open = Math.min(open, 0);
                if (plug.pressed && on()) lacks();
            } else {
                plug.hold(volts(volts.getValue()), rate, 0, 0);
                open = Math.max(0, open) + plug.draw(on() ? Math.min(Config.lineRate(), put(Integer.MAX_VALUE, true)) / fe : 0) * fe;
                int n = (int) open;
                if (n > 0) { put(n, false); open -= n; }
            }
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) { plug.write(t); limits.write(t); } else t.putDouble("Open", open); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) { plug.read(t); limits.read(t); } else open = t.getDouble("Open"); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); limits.goggles(t); dev.trey.tfmgpetro.GoggleText.last(t); return true; }
    }

    // ---- what one can click on

    public static VoxelShape shape(MotorKind k, @Nullable MotorKind.Spot part, VoxelShape own, BlockState s, Direction front, boolean kit) { return java.util.Objects.equals(part, Motor.under(k)) ? (kit ? Studs.HIGH_MOTOR : Motor.studs(k)).on(own, s, front) : own; }
    public static VoxelShape post(VoxelShape own, BlockState s) { return Studs.POST.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)); }
    public static VoxelShape pylon(VoxelShape own, BlockState s) { return Studs.PYLON.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)); }
    public static VoxelShape battery(BlockState s) { return Studs.BATTERY.on(net.minecraft.world.phys.shapes.Shapes.block(), s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)); }
    public static VoxelShape unit(VoxelShape own, BlockState s) { return s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock t && studs(t.kind) != null ? screws(own, studs(t.kind), s.getValue(BlockStateProperties.HORIZONTAL_FACING), BlockPos.ZERO) : s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock b && b.kind == dev.trey.tfmgpetro.unit.UnitKind.ELECTROLYZER ? Studs.UNIT.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)) : s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock m && m.kind == dev.trey.tfmgpetro.unit.UnitKind.BIG_MOTOR ? Studs.BIG_MOTOR.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)) : own; }

    private record Cell(Studs studs, Direction front, BlockPos at, VoxelShape own) {}
    private static final java.util.Map<Cell, VoxelShape> CELLS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The shape of a block of a transformer with its screws. The hull goes in steps of four pixels and would bury them, so what is over
     * an insulator on top, or in front of a screw low in front, is cut away from what one looks at.
     */
    private static VoxelShape screws(VoxelShape machine, Studs studs, Direction front, BlockPos cell) {
        return CELLS.computeIfAbsent(new Cell(studs, front, cell, machine), k -> {
            VoxelShape whole = machine, on = net.minecraft.world.phys.shapes.Shapes.empty();
            for (int i = 0; i < 4; i++) {
                var box = studs.at(front, i).getShape().bounds().move(-cell.getX(), -cell.getY(), -cell.getZ());
                var mid = box.getCenter();
                if (i < 2) {
                    if (mid.y >= 0 && mid.y < 1) whole = cut(whole, new net.minecraft.world.phys.AABB(0, box.minY, 0, 1, 2, 1));
                } else if (mid.x >= -0.5 && mid.x < 1.5 && mid.y >= 0 && mid.y < 1 && mid.z >= -0.5 && mid.z < 1.5) {
                    var out = box.expandTowards(front.getStepX() * 2, 1, front.getStepZ() * 2);
                    whole = cut(whole, out);
                }
                if (mid.x >= 0 && mid.x < 1 && mid.y >= 0 && mid.y < 1 && mid.z >= 0 && mid.z < 1) on = net.minecraft.world.phys.shapes.Shapes.or(on, studs.at(front, i).getShape().move(-cell.getX(), -cell.getY(), -cell.getZ()));
            }
            return net.minecraft.world.phys.shapes.Shapes.or(whole, on).optimize();
        });
    }
    private static VoxelShape cut(VoxelShape of, net.minecraft.world.phys.AABB away) { return net.minecraft.world.phys.shapes.Shapes.join(of, net.minecraft.world.phys.shapes.Shapes.create(away), net.minecraft.world.phys.shapes.BooleanOp.ONLY_FIRST); }

    private Wiring() {}
}
