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
    public static MotorBlockEntity motor(BlockPos p, BlockState s) { return new Motor(p, s); }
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
        static MotorKind.Spot under(MotorKind k) { return k == MotorKind.SMALL ? null : new MotorKind.Spot(0, 1, k.up); }
        static Studs studs(MotorKind k) { return k == MotorKind.SMALL ? Studs.SMALL_MOTOR : k == MotorKind.MEDIUM ? Studs.MEDIUM_MOTOR : Studs.LARGE_MOTOR; }
        private Plug plug;
        private ElectricBehaviour wires;
        private final Purse purse = new Purse();

        Motor(BlockPos p, BlockState s) { super(Motors.ENTITY.get(), p, s); }

        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return studs(kind); }

        /** Told as seen from the core. */
        @Override public ITerminalPlacement terminal(BlockState s, int i) {
            var box = OnWire.super.terminal(s, i);
            return under(kind) != null && box instanceof org.patryk3211.powergrid.electricity.base.TerminalBoundingBox b ? b.offset(Vec3.atLowerCornerOf(under(kind).at(BlockPos.ZERO, s.getValue(MotorBlock.FACING)))) : box;
        }

        @Override public void addBehaviours(List<BlockEntityBehaviour> all) {
            super.addBehaviours(all);
            all.add(wires = wires(this));
        }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, false); }

        @Override public void tick() {
            super.tick();
            if (level == null || level.isClientSide) return;
            // What it burns, and a bit for its buffer.
            double want = Math.min(kind.use(256) * 1.25, use() + room() / 40.0);
            int n = purse.add(plug.draw(want / Rates.machine()) * Rates.machine());
            if (n > 0) receive(n, false);
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); return true; }
    }

    /** The unseen blocks of a big motor. The one under the terminals passes a wire on to the motor. */
    private static final class Socket extends MotorPartBlock.Socket implements IElectric {
        Socket(BlockPos p, BlockState s) { super(p, s); }

        private boolean roof(BlockState s) { return s.getBlock() instanceof MotorPartBlock b && b.kind.spot(s.getValue(MotorPartBlock.PART)).equals(Motor.under(b.kind)); }
        @Override public int terminalCount() { return roof(getBlockState()) ? 2 : 0; }
        @Override public boolean accepts(ItemStack wire) { return true; }
        @Override public ITerminalPlacement terminal(BlockState s, int i) { return roof(s) ? Motor.studs(((MotorPartBlock) s.getBlock()).kind).at(s.getValue(MotorPartBlock.FACING), i) : null; }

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
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); return true; }
    }

    // ---- the electrolyzer; the other units only turn

    public static dev.trey.tfmgpetro.unit.UnitBlockEntity unit(BlockPos p, BlockState s) { return s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock b && b.kind == dev.trey.tfmgpetro.unit.UnitKind.ELECTROLYZER ? new Unit(p, s) : new dev.trey.tfmgpetro.unit.UnitBlockEntity(p, s); }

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
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); return true; }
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
            if (plug.loose()) { plug.tell(this); return; }
            double fe = Rates.stored(), emf = volts.getValue() * 10;
            int give = take(Integer.MAX_VALUE, true), room = put(Integer.MAX_VALUE, true);
            open += plug.hold(emf, (double) Config.batteryRate() * bankSize() / fe, open <= -1 ? 0 : give / fe, room / fe) * fe;
            if (open >= 1) { int n = (int) open; put(n, false); open -= n; } // what a full bank cannot take is lost
            else if (open <= -1) open += take((int) Math.ceil(-open), false);
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); else t.putDouble("Open", open); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); else open = t.getDouble("Open"); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); return true; }
    }

    private static final class Pylon extends PylonBlockEntity implements OnWire {
        private Plug plug;
        private ElectricBehaviour wires;
        private ScrollValueBehaviour volts;
        private double open;

        Pylon(BlockPos p, BlockState s) { super(p, s); }
        @Override public Plug plug() { return plug; }
        @Override public Studs studs() { return Studs.PYLON; }
        @Override public void addBehaviours(List<BlockEntityBehaviour> all) {
            all.add(wires = wires(this));
            all.add(volts = dial(this, 3, 15));
        }
        @Override public void buildCircuit(CircuitBuilder b) { (plug == null ? plug = new Plug() : plug).build(b, true); }

        @Override public void tick() {
            super.tick();
            if (level.isClientSide) return;
            if (plug.loose()) { plug.tell(this); return; }
            double fe = Rates.stored(), rate = Config.lineRate() / fe;
            if (out()) {
                int give = on() ? Math.min(Config.lineRate(), take(Integer.MAX_VALUE, true)) : 0;
                open += plug.hold(volts.getValue() * 10, rate, open <= -1 ? 0 : give / fe, 0) * fe;
                if (open <= -1) open += take((int) Math.ceil(-open), false);
                open = Math.min(open, 0);
                if (plug.pressed && on()) lacks();
            } else {
                plug.hold(volts.getValue() * 10, rate, 0, 0);
                open = Math.max(0, open) + plug.draw(on() ? Math.min(Config.lineRate(), put(Integer.MAX_VALUE, true)) / fe : 0) * fe;
                int n = (int) open;
                if (n > 0) { put(n, false); open -= n; }
            }
            plug.tell(this);
        }

        @Override public void remove() { super.remove(); end(wires); }
        @Override protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) { super.write(t, r, client); if (client) plug.write(t); else t.putDouble("Open", open); }
        @Override protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); if (client) plug.read(t); else open = t.getDouble("Open"); }
        @Override public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) { super.addToGoggleTooltip(t, sneaking); plug.goggles(t); return true; }
    }

    // ---- what one can click on

    public static VoxelShape shape(MotorKind k, @Nullable MotorKind.Spot part, VoxelShape own, BlockState s, Direction front) { return java.util.Objects.equals(part, Motor.under(k)) ? Motor.studs(k).on(own, s, front) : own; }
    public static VoxelShape post(VoxelShape own, BlockState s) { return Studs.POST.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)); }
    public static VoxelShape pylon(VoxelShape own, BlockState s) { return Studs.PYLON.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)); }
    public static VoxelShape battery(BlockState s) { return Studs.BATTERY.on(net.minecraft.world.phys.shapes.Shapes.block(), s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)); }
    public static VoxelShape unit(VoxelShape own, BlockState s) { return s.getBlock() instanceof dev.trey.tfmgpetro.unit.UnitBlock b && b.kind == dev.trey.tfmgpetro.unit.UnitKind.ELECTROLYZER ? Studs.UNIT.on(own, s, s.getValue(BlockStateProperties.HORIZONTAL_FACING)) : own; }

    private Wiring() {}
}
