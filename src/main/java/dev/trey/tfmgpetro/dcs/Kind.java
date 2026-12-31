package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.flare.FlareCapBlockEntity;
import dev.trey.tfmgpetro.flare.FlareCapBlock;
import dev.trey.tfmgpetro.flare.FlareRemote;
import dev.trey.tfmgpetro.motor.MotorBlock;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorPartBlock;
import dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock;
import dev.trey.tfmgpetro.pipeline.TapBlock;
import dev.trey.tfmgpetro.pipeline.TapBlockEntity;
import dev.trey.tfmgpetro.plant.InstrumentBlock;
import dev.trey.tfmgpetro.plant.InstrumentBlockEntity;
import dev.trey.tfmgpetro.plant.InstrumentKind;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.BigPumpPartBlock;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.power.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/** What can be linked to a control system, and what it can read and set there. The first reading is the main one, so is the first setting. */
public enum Kind {
    MOTOR("M", "RPM", 256, List.of("rpm", "speed", "on", "power", "load", "energy", "volts", "cut", "trip", "rated"), List.of("speed", "on", "rated")),
    PUMP("P", "mB/t", 3072, List.of("flow", "rpm", "on", "dry"), List.of("on")),
    /** dry: the booster pump at its start is missing, stands still or is too far from its tank */
    LINE("PL", "mB/t", 3072, List.of("flow", "most", "on", "dry"), List.of("on")),
    TAP("TP", "mB/t", 3072, List.of("flow", "amount", "on"), List.of("amount", "on")),
    TANK("TK", "%", 100, List.of("level", "amount", "most", "fire"), List.of()),
    /** total: buckets since it last began to count; batch: how many it lets pass before it shuts the valve, 0 for no end. Setting it begins anew. */
    FLOW("FT", "mB/t", 1024, List.of("flow", "most", "match", "total", "batch"), List.of("batch")),
    PRESSURE("PT", "bar", InstrumentBlockEntity.BAR, List.of("pressure"), List.of()),
    FLARE("FL", "mB/t", 1000, List.of("flow", "limit", "start"), List.of("limit", "start")),
    BOX("IO", "", 15, List.of("in", "out"), List.of("out")),
    LIGHT("LP", "%", 100, List.of("charge", "in", "on", "load"), List.of("on", "load")),
    BATTERY("BT", "%", 100, List.of("charge", "stored", "in", "out", "volts"), List.of()),
    BREAKER("CB", "FE/t", 16_000, List.of("power", "on", "on1", "on2", "on3", "on4", "load1", "load2", "load3", "load4"), List.of("on", "on1", "on2", "on3", "on4")),
    /** level: from which alarms on it sounds, 1 all, 2 high, 3 critical, 0 mute */
    SIREN("SN", "", 3, List.of("tone", "level"), List.of("level")),
    ARM("LA", "mB/t", 1000, List.of("flow", "on", "joined"), List.of("on")),
    /** open: how far, in percent, set from here; amount: never more than so many mB per tick, 3072 for no limit. */
    VALVE("CV", "mB/t", 3072, List.of("flow", "open", "on", "amount"), List.of("open", "on", "amount")),
    /** Shares of the outlets, by side. */
    MANIFOLD("MF", "mB/t", 1024, List.of("flow", "down", "up", "north", "south", "west", "east"), List.of("down", "up", "north", "south", "west", "east")),
    /** Columns, furnaces, towers, chillers. All but flow, on, speed and trip in percent; full is its fullest outlet. */
    UNIT("U", "mB/t", 400, List.of("flow", "on", "limit", "heat", "ready", "feed", "cooling", "fuel", "full", "speed", "trip", "fire", "misfit"), List.of("limit", "on")),
    /** open: mB still to come of this batch or of what was paid for; sold: all it ever let through, in buckets; batch: how much a batch is, in buckets; run: starts one. */
    METER("MV", "mB/t", 1024, List.of("flow", "open", "sold", "on", "batch", "run"), List.of("on", "batch", "run")),
    DOCK("XD", "mB/t", 1024, List.of("flow", "orders", "left", "filled"), List.of()),
    /** One end of a power line: what goes in and out here, how full the line is, and what it carries altogether. short: more is wanted than comes in. */
    PYLON("PY", "FE/t", 32_000, List.of("flow", "in", "out", "level", "short", "on", "volts"), List.of("on")),
    /** A water cannon. fire: 1 while something in its reach burns. */
    MONITOR("FM", "mB/t", 200, List.of("flow", "fire", "level", "on"), List.of("on")),
    /** flow: raw gas; oil: crude; pressure and fracked in percent. */
    WELL("WH", "mB/t", 160, List.of("flow", "oil", "pressure", "fracked", "on"), List.of("on")),
    RIG("DR", "m", 128, List.of("depth", "drills", "on"), List.of("on")),
    /** On the wires of Power Grid. energy in kWh; limit: amps it trips at, 0 never; on again takes back a trip. */
    FEEDER("FB", "W", 20_000, List.of("power", "volts", "amps", "on", "trip", "limit", "energy"), List.of("on", "limit")),
    VOLTS("VM", "V", 500, List.of("volts"), List.of()),
    AMPS("AM", "A", 100, List.of("amps"), List.of()),
    WATTS("WM", "W", 20_000, List.of("power"), List.of()),
    ENERGY("EM", "kWh", 100, List.of("energy"), List.of()),
    SWITCH("SW", "", 1, List.of("on"), List.of("on")),
    /** A number that code on a computer of CC: Tweaked shares with the control room. It has no block; it can be set from both ends. */
    CODE("PC", "", 100, List.of("value"), List.of("value")),
    /** power in watts, load in percent of what it can; rpm of its shaft. */
    GENERATOR("G", "W", 940_000, List.of("power", "load", "volts", "rpm", "on", "limit"), List.of("limit", "on")),
    /** volts of the duct, low of the tray. */
    TRANSFORMER("TR", "W", 27_000, List.of("power", "load", "volts", "low", "on", "limit"), List.of("limit", "on")),
    /** Switchgear and motor cabinets. limit: amps it trips at, 0 never; on again takes back a trip. */
    CABINET("SG", "A", 100, List.of("amps", "volts", "power", "on", "trip", "limit", "energy"), List.of("on", "limit"));

    /** Tanks of other mods that may be linked. */
    public static final TagKey<Block> TANKS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "linkable_tanks"));

    public final String prefix, unit;
    /** A usual full reading, to judge how far off a value is and to draw it. */
    public final double span;
    public final List<String> reads, sets;

    Kind(String prefix, String unit, double span, List<String> reads, List<String> sets) {
        this.prefix = prefix;
        this.unit = unit;
        this.span = span;
        this.reads = reads;
        this.sets = sets;
    }

    /** Empty when it does not have that. */
    String prop(String prop, boolean write) {
        List<String> all = write ? sets : reads;
        return prop.isEmpty() ? all.isEmpty() ? "" : all.getFirst() : all.contains(prop) ? prop : "";
    }

    @Nullable
    static String wrong(String tag, @Nullable Kind k, String prop, boolean write) {
        if (k == null) return "there is no device " + tag;
        if (!k.prop(prop, write).isEmpty()) return null;
        return write ? k.sets.isEmpty() ? tag + " can only be read" : tag + " has nothing called " + prop + " to set, only " + String.join(", ", k.sets) : tag + " has no reading " + prop + ", only " + String.join(", ", k.reads);
    }

    double span(String prop) { if (this == VALVE && prop.equals("open")) return 100; if (prop.equals("volts")) return 500; if (this == FEEDER && !prop.equals("power")) return prop.equals("on") || prop.equals("trip") ? 1 : 100; if (this == ENERGY) return 100; if (this == UNIT && !prop.equals("flow")) return prop.equals("speed") ? 256 : prop.equals("on") || prop.equals("trip") || prop.equals("fire") || prop.equals("misfit") ? 1 : 100;
        return switch (prop) { case "speed", "rpm" -> 256; case "trip", "cut" -> 1; case "rated" -> 500; case "load", "energy", "level", "start", "charge" -> 100; case "stored" -> 1e7; case "fire", "dry", "match", "joined", "run", "short" -> 1; case "batch" -> 1000; case "most" -> this == TANK ? 1_000_000 : span; case "amount" -> this == TANK ? 1_000_000 : span; case "on" -> 1; default -> span; }; }

    /** A device by the block it is read from. */
    public record At(Kind kind, BlockPos pos, String prefix) { At(Kind kind, BlockPos pos) { this(kind, pos, kind.prefix); } }

    /** What stands there, whichever part of it was clicked. */
    @Nullable
    public static At at(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        Block b = s.getBlock();
        if (b instanceof MotorBlock || b instanceof MotorPartBlock) return new At(MOTOR, MotorPartBlock.core(s, p).immutable());
        if (b instanceof BigPumpBlock || b instanceof BigPumpPartBlock) return new At(PUMP, BigPumpPartBlock.core(s, p).immutable());
        if (b instanceof PipelineTerminalBlock) return new At(LINE, p.immutable());
        if (b instanceof TapBlock) return new At(TAP, p.immutable());
        if (b instanceof InstrumentBlock i && i.kind != InstrumentKind.LABEL) return new At(i.kind == InstrumentKind.FLOW ? FLOW : PRESSURE, p.immutable());
        if (b instanceof ControlBoxBlock) return new At(BOX, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.arm.ArmBlock) return new At(ARM, dev.trey.tfmgpetro.arm.ArmBlock.foot(s, p).immutable());
        if (b instanceof dev.trey.tfmgpetro.valve.ControlValveBlock) return new At(VALVE, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.trade.MeterBlock || b instanceof dev.trey.tfmgpetro.valve.DosingPumpBlock) return new At(METER, p.immutable());
        if (dock(s)) return new At(DOCK, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.valve.ManifoldBlock) return new At(MANIFOLD, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.power.PoleBlock && !s.getValue(dev.trey.tfmgpetro.power.PoleBlock.LAMP)) return null;
        if (b instanceof PostBlock) return new At(LIGHT, PostBlock.foot(s, p).immutable());
        if (b instanceof BatteryBlock) return new At(BATTERY, p.immutable());
        if (b instanceof BreakerBlock) return new At(BREAKER, p.immutable());
        if (b instanceof PylonBlock) return new At(PYLON, PylonBlock.foot(s, p).immutable());
        if (b instanceof dev.trey.tfmgpetro.fire.FireMonitorBlock) return new At(MONITOR, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.well.WellheadBlock) return new At(WELL, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.well.RigBlock || b instanceof dev.trey.tfmgpetro.well.RotaryTableBlock) return new At(RIG, p.immutable());
        if (b instanceof SirenBlock) return new At(SIREN, p.immutable());
        if (b instanceof dev.trey.tfmgpetro.duct.CabinetBlock c) return new At(CABINET, dev.trey.tfmgpetro.duct.CabinetBlock.foot(s, p).immutable(), c.high ? "SG" : "MC");
        if (dev.trey.tfmgpetro.unit.UnitBlockEntity.of(level, p) instanceof dev.trey.tfmgpetro.unit.BigMotorBlockEntity m) return m.motor() == null ? null : new At(MOTOR, m.motor().getBlockPos());
        if (dev.trey.tfmgpetro.unit.UnitBlockEntity.of(level, p) instanceof dev.trey.tfmgpetro.unit.ElectricBlockEntity e) return new At(e.generator() ? GENERATOR : TRANSFORMER, e.getBlockPos());
        if (b instanceof dev.trey.tfmgpetro.unit.UnitBlock || b instanceof dev.trey.tfmgpetro.unit.UnitPartBlock || b instanceof dev.trey.tfmgpetro.unit.TowerBlock) return dev.trey.tfmgpetro.unit.UnitBlockEntity.of(level, p) instanceof dev.trey.tfmgpetro.unit.UnitBlockEntity u ? new At(UNIT, u.getBlockPos().immutable(), u.kind.prefix()) : null;
        if (Wires.ON && dev.trey.tfmgpetro.wire.Links.kind(level, p) instanceof Kind k) return new At(k, p.immutable());
        BlockPos cap = FlareRemote.cap(level, p);
        if (cap != null) return new At(FLARE, cap);
        // Not the tank itself: sneaking up to one with an empty hand belongs to whoever made it. A transmitter on it speaks for it.
        if (b instanceof dev.trey.tfmgpetro.tank.TankGaugeBlock) return tank(level, dev.trey.tfmgpetro.tank.TankGaugeBlock.on(s, p));
        return null;
    }

    /** Any tank, by the block a transmitter hangs on. */
    @Nullable
    static At tank(Level level, BlockPos p) {
        BlockPos tank = dev.trey.tfmgpetro.tank.TankRemote.tank(level, p);
        if (tank != null) return new At(TANK, tank);
        if (level.getBlockEntity(p) instanceof com.simibubi.create.content.fluids.tank.FluidTankBlockEntity f) return new At(TANK, f.getController().immutable()); // so two on one tank are one
        return level.getBlockState(p).is(TANKS) ? new At(TANK, p.immutable()) : null;
    }

    /** The docks of Ports & Freight. */
    private static boolean dock(BlockState s) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return id.getNamespace().equals("portsfreight") && id.getPath().endsWith("_dock");
    }

    @Nullable private static java.lang.reflect.Method readings;

    /** Asked for by name, so that neither mod needs the other: flow, orders, mB still wanted, orders filled. */
    @Nullable
    private static double[] readings(@Nullable net.minecraft.world.level.block.entity.BlockEntity d) {
        if (d == null) return null;
        try {
            if (readings == null || readings.getDeclaringClass() != d.getClass()) readings = d.getClass().getMethod("readings");
            return readings.invoke(d) instanceof double[] v && v.length >= 4 ? v : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** Self-test only. */
    public void testRead(ServerLevel l, BlockPos p, Map<String, Double> to) { read(l, p, to); }

    /** Puts the readings into the map. False if it is not there any more. Only ask for places that are loaded, except for lines. */
    boolean read(ServerLevel level, BlockPos p, Map<String, Double> to) {
        switch (this) {
            case MOTOR -> {
                if (!(level.getBlockEntity(p) instanceof MotorBlockEntity m)) return false;
                put(to, m.running() ? Math.abs(m.getSpeed()) : 0, m.target(), m.on() ? 1 : 0, m.use(), m.load() * 100, m.energy() * 100.0 / m.kind.buffer(), Math.round(m.terminalVolts()), m.none() || Wires.ON && dev.trey.tfmgpetro.wire.Wiring.cut(m) ? 1 : 0, m.fault().ordinal(), m.rated());
            }
            case PUMP -> {
                if (!(level.getBlockEntity(p) instanceof BigPumpBlockEntity b)) return false;
                put(to, Math.abs(b.getSpeed()) / 2, Math.abs(b.shaftSpeed()), b.stopped() ? 0 : 1, dry(level, p, b) ? 1 : 0);
            }
            case LINE -> {
                if (level.isLoaded(p) && !(level.getBlockState(p).getBlock() instanceof PipelineTerminalBlock)) return false;
                double[] v = PipelineTerminalBlock.remoteRead(level, p);
                put(to, v[0], v[1], v[2], PipelineTerminalBlock.remoteBoosterDry(level, p) ? 1 : 0);
            }
            case TAP -> {
                if (!(level.getBlockEntity(p) instanceof TapBlockEntity t)) return false;
                put(to, t.taken(), t.value(), t.stopped() ? 0 : 1);
            }
            case TANK -> {
                var h = level.getCapability(Capabilities.FluidHandler.BLOCK, p, null);
                if (h == null || h.getTanks() == 0) return false;
                double in = 0, most = 0;
                for (int i = 0; i < Math.min(8, h.getTanks()); i++) {
                    in += h.getFluidInTank(i).getAmount();
                    most += h.getTankCapacity(i);
                }
                put(to, most == 0 ? 0 : in * 100 / most, in, most, dev.trey.tfmgpetro.tank.TankRemote.fire(level, p));
            }
            case FLOW, PRESSURE -> {
                if (!(level.getBlockEntity(p) instanceof InstrumentBlockEntity i) || (i.kind() == InstrumentKind.FLOW) != (this == FLOW)) return false;
                if (this == FLOW) put(to, i.flow(), i.limit(), i.match() ? 1 : 0, i.total() / 1000.0, i.value());
                else put(to, Math.round(i.pressure() * InstrumentBlockEntity.BAR));
            }
            case FLARE -> {
                if (!(level.getBlockEntity(p) instanceof FlareCapBlockEntity f)) return false;
                put(to, FlareRemote.burns(f), FlareRemote.limit(f), FlareRemote.start(f));
            }
            case LIGHT -> {
                if (!(level.getBlockEntity(p) instanceof PostBlockEntity l)) return false;
                put(to, l.charge(), l.in(), l.on() ? 1 : 0, l.loads() ? 1 : 0);
            }
            case BATTERY -> {
                if (!(level.getBlockEntity(p) instanceof BatteryBlockEntity b)) return false;
                put(to, b.stored100(), b.storedAll(), b.in(), b.out(), volts(b));
            }
            case BREAKER -> {
                if (!(level.getBlockEntity(p) instanceof BreakerBlockEntity b)) return false;
                put(to, b.load(), b.main() ? 1 : 0, open(b, 0), open(b, 1), open(b, 2), open(b, 3), b.load(0), b.load(1), b.load(2), b.load(3));
            }
            case SIREN -> {
                BlockState s = level.getBlockState(p);
                if (!(s.getBlock() instanceof SirenBlock)) return false;
                put(to, s.getValue(SirenBlock.TONE), s.getValue(SirenBlock.LEVEL));
            }
            case VALVE -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity v)) return false;
                put(to, v.flow(), v.opening(), v.stopped() ? 0 : 1, v.value());
            }
            case MANIFOLD -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.valve.ManifoldBlockEntity m)) return false;
                put(to, m.flow(), m.share(0), m.share(1), m.share(2), m.share(3), m.share(4), m.share(5));
            }
            case METER -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.trade.Batch m)) return false;
                put(to, m.flow(), m.open(), m.sold() / 1000.0, m.stopped() ? 0 : 1, m.lot() / 1000.0, m.open() > 0 ? 1 : 0);
            }
            case DOCK -> {
                double[] d = dock(level.getBlockState(p)) ? readings(level.getBlockEntity(p)) : null;
                if (d == null) return false;
                put(to, d[0], d[1], d[2] / 1000, d[3]);
            }
            case WELL -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.well.WellheadBlockEntity w)) return false;
                put(to, w.gasFlow(), w.oilFlow(), w.pressure(), w.fracked(), w.on() ? 1 : 0);
            }
            case RIG -> {
                if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.well.RotaryTableBlockEntity r) { put(to, r.depth(), r.drills() ? 1 : 0, r.on() ? 1 : 0); return true; }
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.well.RigBlockEntity r)) return false;
                put(to, r.depth(), r.drills() ? 1 : 0, r.on() ? 1 : 0);
            }
            case MONITOR -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.fire.FireMonitorBlockEntity m)) return false;
                put(to, m.flow(), m.sees() ? 1 : 0, m.level(), m.on() ? 1 : 0);
            }
            case PYLON -> {
                double[] v = Grid.of(level).read(level, p);
                if (v == null) return false;
                put(to, v);
                to.put("volts", v[6] > 0 ? 69_000 : level.isLoaded(p) ? volts(level.getBlockEntity(p)) : 0);
            }
            case UNIT -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.unit.UnitBlockEntity u)) return false;
                put(to, u.rate(), u.held() ? 0 : 1, u.limit(), Math.round(u.heat() * 100), u.ready(), u.percent("feed"), u.percent("cooling"), u.percent("fuel"), u.percent("full"), Math.abs(u.getSpeed()), u.tripped() ? 1 : 0, u.burns() ? 1 : 0, u.misfit() ? 1 : 0);
            }
            case ARM -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.arm.ArmBlockEntity a)) return false;
                put(to, a.flow(), a.on() ? 1 : 0, a.joined() ? 1 : 0);
            }
            case CODE -> { to.putIfAbsent("value", 0.0); return true; }
            case GENERATOR, TRANSFORMER -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.unit.ElectricBlockEntity e)) return false;
                put(to, e.watts(), e.load(), e.volts(true), this == GENERATOR ? e.rpm() : e.volts(false), e.held() ? 0 : 1, e.limit());
            }
            case CABINET -> {
                if (!(level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.duct.CabinetBlockEntity c)) return false;
                put(to, c.amps(), c.volts(), c.watts(), c.on() ? 1 : 0, c.tripped() ? 1 : 0, c.limit(), c.used());
            }
            case FEEDER, VOLTS, AMPS, WATTS, ENERGY, SWITCH -> {
                double[] v = Wires.ON ? dev.trey.tfmgpetro.wire.Links.read(level, p, this) : null;
                if (v == null) return false;
                put(to, v);
            }
            case BOX -> {
                if (!(level.getBlockState(p).getBlock() instanceof ControlBoxBlock)) return false;
                put(to, ControlBoxBlock.in(level, p), level.getBlockState(p).getValue(ControlBoxBlock.OUT));
            }
        }
        return true;
    }

    /** The fluid in a tank, empty if there is none. */
    static String what(ServerLevel level, BlockPos p) {
        var h = level.getCapability(Capabilities.FluidHandler.BLOCK, p, null);
        if (h != null) for (int i = 0; i < Math.min(8, h.getTanks()); i++) if (!h.getFluidInTank(i).isEmpty()) return net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(h.getFluidInTank(i).getFluid()).toString();
        return "";
    }

    private static double volts(@Nullable Object be) { return Wires.ON ? Math.round(dev.trey.tfmgpetro.wire.Wiring.volts(be)) : 0; }
    private static double open(BreakerBlockEntity b, int i) { return b.closed(i) && !b.shed(i) ? 1 : 0; }

    /** Turns, but nothing comes in. */
    private static boolean dry(ServerLevel level, BlockPos p, BigPumpBlockEntity b) {
        if (b.stopped() || b.shaftSpeed() == 0) return false;
        Boolean line = PipelineTerminalBlock.remoteDry(level, p);
        if (line != null) return line;
        var pipe = com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.get(b, com.simibubi.create.content.fluids.FluidTransportBehaviour.TYPE);
        return pipe != null && (pipe.interfaces == null || pipe.interfaces.values().stream().noneMatch(c -> { var f = pipe.getFlow(c.side); return f != null && f.complete && !f.fluid.isEmpty(); }));
    }

    private void put(Map<String, Double> to, double... v) { for (int i = 0; i < v.length; i++) to.put(reads.get(i), v[i]); }

    public void write(ServerLevel level, BlockPos p, String prop, double v) {
        int n = (int) Math.round(Math.clamp(v, -1e6, 1e6));
        boolean on = v != 0;
        switch (this) {
            case FLOW -> { if (level.getBlockEntity(p) instanceof InstrumentBlockEntity i) i.dial(n); }
            case MOTOR -> { if (level.getBlockEntity(p) instanceof MotorBlockEntity m) if (prop.equals("rated")) m.rate(Math.max(1, n)); else m.set(prop.equals("speed") ? n : m.target(), prop.equals("on") ? on : m.on()); }
            case PUMP -> { if (level.getBlockEntity(p) instanceof BigPumpBlockEntity b) b.stop(!on); }
            case LINE -> PipelineTerminalBlock.remoteStop(level, p, !on);
            case TAP -> { if (level.getBlockEntity(p) instanceof TapBlockEntity t) if (prop.equals("on")) t.stop(!on); else t.dial(n); }
            case FLARE -> { if (level.getBlockEntity(p) instanceof FlareCapBlockEntity f) FlareRemote.set(f, prop, n); }
            case LIGHT -> { if (level.getBlockEntity(p) instanceof PostBlockEntity l) l.set(prop.equals("on") ? on : l.on(), prop.equals("load") ? on : l.loads()); }
            case BREAKER -> { if (level.getBlockEntity(p) instanceof BreakerBlockEntity b) if (prop.equals("on")) b.setMain(on); else b.set(prop.charAt(2) - '1', on); }
            case VALVE -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.valve.ControlValveBlockEntity c) switch (prop) { case "on" -> c.stop(!on); case "open" -> c.open(n); default -> c.dial(n); } }
            case MANIFOLD -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.valve.ManifoldBlockEntity m) m.share(sets.indexOf(prop), n); }
            case ARM -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.arm.ArmBlockEntity a) a.set(on); }
            case METER -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.trade.Batch m) switch (prop) { case "on" -> m.stop(!on); case "batch" -> m.lot(Math.max(1, n) * 1000); default -> { if (on) m.batch(); else m.cancel(); } } }
            case PYLON -> Grid.of(level).on(p, on);
            case WELL -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.well.WellheadBlockEntity w) w.set(on); }
            case RIG -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.well.RigBlockEntity r) r.set(on); else if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.well.RotaryTableBlockEntity r) r.set(on); }
            case MONITOR -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.fire.FireMonitorBlockEntity m) m.set(on); }
            case CABINET -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.duct.CabinetBlockEntity c) if (prop.equals("on")) c.set(on); else c.limit(n); }
            case UNIT, GENERATOR, TRANSFORMER -> { if (level.getBlockEntity(p) instanceof dev.trey.tfmgpetro.unit.UnitBlockEntity u) if (prop.equals("on")) u.hold(!on); else u.limit(n); }
            case FEEDER, SWITCH -> { if (Wires.ON) dev.trey.tfmgpetro.wire.Links.write(level, p, prop, v); }
            case SIREN -> SirenBlock.from(level, p, n);
            case BOX -> ControlBoxBlock.out(level, p, Math.clamp(n, 0, 15));
            default -> {}
        }
    }

    /** Always up to date, loaded or not. */
    boolean live() { return this == LINE || this == PYLON || this == CODE; }
}
