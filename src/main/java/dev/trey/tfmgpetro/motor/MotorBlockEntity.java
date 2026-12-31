package dev.trey.tfmgpetro.motor;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.unit.BigMotorBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Turns Forge Energy into rotation. It pays for the share of its power that is really used, and for a part of it when idling.
 * Fed by nothing but FE it knows no volts. On wires or a power duct the voltage has to fit what it is set to: too little makes it weak and
 * stalls it, too much trips it, and so does a load it cannot turn.
 */
public class MotorBlockEntity extends GeneratingKineticBlockEntity {
    /** Why it stands still though it is switched on. HIGH and JAM stay until somebody resets it, LOW goes by itself. */
    public enum Fault { NONE, HIGH, JAM, LOW }
    /** Ticks without any power it runs on for, ticks of too much load until it trips, ticks of far too few volts until it stalls. */
    private static final int PATIENCE = 25, JAM = 60, SAG = 20;
    /** Ticks of too many volts until it trips, so a bump does nothing, and of about double, a wrong hookup. */
    private static final int OVER = 24, WRONG = 3;
    /** How long it keeps saying that the supply is too weak. */
    private static final int REMEMBER = 200;
    /** And ticks the volts have to be down first: after the supply was turned down it takes 40 to see that nothing gave way. */
    private static final int SURE = 60;
    /** Times its full power it takes at the end of that. */
    private static final int LOCKED = 5;

    public final MotorKind kind;
    boolean lookAtRedstone = true;
    private int target = 64, redstone, energy, shown;
    private boolean on = true, running;
    private double owed, use, carry;
    /** Share of its speed the control room leaves it while power is short; forgotten when nobody repeats it. */
    private float share = 1;
    private long shareUntil;
    private int rated;
    /** A motor of an older version says nothing about volts: it takes on what it finds. */
    private boolean adopt, kit;
    /** Somebody chose its volts. One that nobody did takes on what is on its terminals. */
    private boolean hand;
    /** Ticks it still says the supply is too weak, and what that gave. */
    private int weakFor, weak, sagFor;
    private Fault fault = Fault.NONE;
    /** The volts it tripped or stalled at, for whoever comes to look. */
    private int seen;
    /** Ticks without power though it had room for some, and how long that usually takes between two helpings. */
    private int dry, gap = 1;
    /** Nothing came in for a while. */
    private boolean none;
    /** The blocks that pushed FE in lately and when, null for one that did not say which side; then what the client is told of them. */
    private final java.util.Map<BlockPos, Long> senders = new java.util.HashMap<>();
    private String from = "";
    /** Screws with a wire on them and whether there is a duct, as the client hears them. */
    private int toldHooked = -1;
    private boolean toldDuct;
    private int settled, high, sag, jam, wait, rest = 100, ran;
    /** Tenths of its strength that the volts leave it. */
    private int strength = 10;

    public MotorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        kind = ((MotorBlock) state.getBlock()).kind;
        rated = kind == MotorKind.EXTRA ? 13_800 : 240;
        dialed();
        setLazyTickRate(20);
    }

    // ---- volts

    /** What is on its terminals, 0 while a breaker is open, below zero when it has none in use and lives on FE. */
    protected double volts() {
        DuctNet n = duct();
        if (n != null) return n.volts();
        return kind != MotorKind.EXTRA ? -1 : BigMotorBlockEntity.of(level, worldPosition) instanceof BigMotorBlockEntity b ? b.wireVolts() : 0;
    }
    public double terminalVolts() { return Math.max(0, volts()); }
    /** The power duct on a High Voltage Kit, or on the extra large one. */
    @Nullable public DuctNet duct() { return kind == MotorKind.EXTRA ? level != null && !level.isClientSide && BigMotorBlockEntity.of(level, worldPosition) instanceof BigMotorBlockEntity b ? b.duct() : null : kit && level != null && !level.isClientSide ? DuctNet.beside(level, kind.roof().at(worldPosition, getBlockState().getValue(MotorBlock.FACING)), Direction.UP, true) : null; }

    public int rated() { return rated; }
    public Fault fault() { return fault; }
    /** Stands still until it is reset. */
    public boolean tripped() { return fault == Fault.HIGH || fault == Fault.JAM; }
    public boolean kit() { return kit; }
    /** No power comes in. */
    public boolean none() { return none; }
    public int[] steps() { return kind.steps(kit); }

    /** To the nearest step there is, chosen by somebody. */
    public void rate(int volts) {
        hand = true;
        adopt = false;
        setChanged();
        takeOn(volts);
    }
    private void takeOn(int volts) {
        int best = near(volts);
        if (best == rated) return;
        rated = best;
        weakFor = sagFor = 0;
        dialed();
        wait = 0;
        changed();
    }
    private int near(double volts) {
        int best = steps()[0];
        for (int s : steps()) if (Math.abs(Math.log(volts / s)) < Math.abs(Math.log(volts / best))) best = s;
        return best;
    }
    /** The step that would do for these volts, 0 for none. */
    private int fits(double volts) {
        int s = near(Math.max(1, volts));
        return volts <= most(s) && volts >= least(s) ? s : 0;
    }
    /** The step these volts are clearly meant for, 0 for none. */
    private int meant(double volts) {
        int s = near(Math.max(1, volts));
        return volts <= s * 1.1 && volts >= s * 0.9 ? s : 0;
    }
    /** The step one click would set it to: there are volts that do not fit, they would fit another, and it is not the supply giving way. */
    public int offered() {
        double v = volts();
        return v < 5 || v <= most(rated) && v >= least(rated) || weakFor > 0 ? 0 : fits(v);
    }
    /** The supply gives way under the load. */
    protected boolean sags() { return kind == MotorKind.EXTRA && duct() == null && BigMotorBlockEntity.of(level, worldPosition) instanceof BigMotorBlockEntity b && b.wireSags(); }
    protected void dialed() { if (dial != null) dial.show(); }
    private RatedDial dial;
    /** Whether it has terminals; without any there is no need for a dial. */
    protected boolean wired() { return ((MotorBlock) getBlockState().getBlock()).kind == MotorKind.EXTRA; }
    @Override public void addBehaviours(List<com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour> all) {
        super.addBehaviours(all);
        if (wired()) all.add(dial = new RatedDial(this));
    }
    private static double least(int rated) { return rated * 0.8; }
    private static double most(int rated) { return rated * 1.25; }

    /** @return false if it is on already, or does not go on this one */
    boolean kit(boolean on) {
        if (on == kit || kind != MotorKind.LARGE) return false;
        kit = on;
        rated = on ? 13_800 : 240;
        hand = false;
        dialed();
        terminals();
        changed();
        return true;
    }
    /** They are somewhere else now. */
    protected void terminals() {}

    private void trip(Fault f, double volts) {
        fault = f;
        seen = (int) Math.round(volts);
        running = false;
        jam = high = sag = 0;
        if (f == Fault.LOW) {
            // Every time it stalls again soon after a start it waits longer, so a weak generator is not dragged down over and over.
            rest = ran < 600 ? Math.min(200, rest * 2) : 100;
            wait = rest;
        } else if (level instanceof ServerLevel l) {
            var at = kind.roof().at(worldPosition, getBlockState().getValue(MotorBlock.FACING)).getCenter();
            l.playSound(null, worldPosition, f == Fault.HIGH ? SoundEvents.GENERIC_EXPLODE.value() : SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, f == Fault.HIGH ? 0.7F : 1, f == Fault.HIGH ? 1.7F : 0.7F);
            if (f == Fault.HIGH) l.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.5, at.z, 40, 0.4, 0.3, 0.4, 0.4);
            l.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 0.5, at.z, 15, 0.3, 0.2, 0.3, 0.02);
        }
        changed();
    }

    /** @return whether it may run again; not while there are still too many volts on it */
    public boolean reset() {
        if (fault == Fault.HIGH && volts() > most(rated)) return false;
        if (fault == Fault.NONE) return true;
        fault = Fault.NONE;
        wait = jam = high = sag = 0;
        changed();
        return true;
    }

    /** Watches the volts, once a tick. */
    private void watch(double volts) {
        boolean live = volts >= 5;
        // Once the volts have settled.
        sagFor = sags() ? Math.min(SURE, sagFor + 1) : 0;
        if (sagFor >= SURE) {
            if (weakFor == 0 || volts < weak) weak = (int) Math.round(volts);
            if (weakFor == 0) sendData();
            weakFor = REMEMBER;
        } else if (weakFor > 0 && --weakFor == 0) sendData();
        // An old one takes the nearest step of whatever is there, one that nobody set only volts that are clearly a step's.
        int own = adopt ? live ? near(volts) : 0 : hand || weakFor > 0 || !live ? 0 : meant(volts);
        settled = own != 0 && (adopt || own != rated) ? settled + 1 : 0;
        if (settled >= 20) {
            adopt = false;
            settled = 0;
            takeOn(own);
            setChanged();
        }
        boolean much = live && !adopt && volts > most(rated) && (hand || meant(volts) == 0);
        high = much ? high + 1 : 0;
        if (high >= (volts >= rated * 1.9 ? WRONG : OVER) && fault != Fault.HIGH) trip(Fault.HIGH, volts);
        if (tripped()) return;
        if (wait > 0) wait--;
        if (fault == Fault.LOW && (!live || wait == 0 && volts >= rated * 0.85)) { fault = Fault.NONE; changed(); }
        int now = !live || volts >= least(rated) ? 10 : Math.clamp(Math.round(10 * volts * volts / least(rated) / least(rated)), 1, 10);
        if (now != strength) { strength = now; if (running) changed(); }
        if (!running) { sag = jam = 0; return; }
        ran++;
        sag = live && volts < rated * 0.5 ? sag + 1 : 0;
        // Only on wires: on FE it just stands there, as it always did.
        jam = live && isOverStressed() && fault == Fault.NONE ? jam + 1 : 0;
        if (sag >= SAG || jam >= JAM && strength < 10) trip(Fault.LOW, volts);
        else if (jam >= JAM) trip(Fault.JAM, volts);
    }
    /** What it burns on top of its full power while it cannot turn. */
    protected double extra() { return running ? kind.use(wanted()) * (LOCKED - 1) * jam / JAM : 0; }
    /**
     * What it would like to have from its terminals, FE per tick: what it burns, and something for its buffer. Never much more than its full
     * power: filling up at a quarter over it pulled 80 A on 240 V, which one pair of wires does not give, and the volts sat at 187.
     */
    protected double wants() {
        double full = kind.use(256), fill = Math.max(0, room() - use) / 10;
        return tripped() ? 0 : running ? Math.min(full * 1.1, use + Math.min(fill, full * 0.1)) : Math.min(full, use + fill);
    }
    /** The same from outside, with what it burns while it is stalled. */
    public double asks() { return tripped() ? 0 : wants() + extra(); }
    /** Power out of wires, in whole FE; the rest of it is still to come. */
    public void gets(int fe, boolean flows) {
        if (flows) fed();
        if (fe > 0) receive(fe, false);
    }
    /** Watts at its terminals flow, whether or not they make a whole FE yet. */
    protected void fed() {
        gap = Math.clamp(dry, 1, 60);
        dry = 0;
        if (none) { none = false; sendData(); }
    }

    @Override
    public float calculateAddedStressCapacity() { return lastCapacityProvided = super.calculateAddedStressCapacity() * strength / 10; }

    // ---- what it is told

    public int target() { return target; }
    public boolean on() { return on; }
    public boolean running() { return running; }
    public int energy() { return energy; }
    public int redstone() { return redstone; }
    /** FE per tick right now. */
    public double use() { return use + extra(); }
    /** What it is told to do: the set speed, turned down by redstone (0 all of it, 15 stop). */
    public float wanted() { return on ? target * (15 - redstone) / 15F * share : 0; }
    public float share() { return share; }

    public void slow(float s) {
        shareUntil = level.getGameTime() + 100;
        if (s == share) return;
        share = s;
        changed();
    }

    /** From the settings window, a wrench or the control room. */
    public void set(int speed, boolean on) {
        if (on && tripped()) reset();
        speed = Math.clamp(speed, -256, 256);
        if (speed == target && on == this.on) return;
        target = speed;
        this.on = on;
        changed();
    }

    /** Ponder scenes only: what the display says. */
    public void show(int rpm, boolean on) {
        target = rpm;
        this.on = on;
        running = on;
    }

    private void changed() {
        setChanged();
        if (level == null || level.isClientSide) return;
        running &= wanted() != 0 && fault == Fault.NONE;
        updateGeneratedRotation();
        sendData();
    }

    @Override public float getGeneratedSpeed() { return running && getBlockState().getBlock() instanceof MotorBlock ? convertToDirection(wanted(), getBlockState().getValue(MotorBlock.FACING)) : 0; }

    @Override
    public void initialize() {
        super.initialize();
        if (!hasSource() || getGeneratedSpeed() > getTheoreticalSpeed()) updateGeneratedRotation();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (lookAtRedstone) {
            lookAtRedstone = false;
            int s = level.getBestNeighborSignal(worldPosition);
            for (var spot : kind.spots) if (s < 15) s = Math.max(s, level.getBestNeighborSignal(spot.at(worldPosition, getBlockState().getValue(MotorBlock.FACING))));
            if (s != redstone) {
                redstone = s;
                changed();
            }
        }
        if (share != 1 && level.getGameTime() > shareUntil) {
            share = 1;
            changed();
        }
        double volts = volts();
        watch(volts);
        DuctNet duct = duct();
        if (duct != null && !tripped()) {
            carry += duct.take(wants() + extra() - carry);
            if (volts >= 5) fed();
            int n = (int) carry;
            carry -= n;
            if (n > 0) receive(n, false);
        }
        float speed = wanted();
        // Nothing comes in any more: it stops, whatever it has left. A supply that comes in portions gets twice the time between them.
        dry = room() > 0 ? dry + 1 : 0;
        if (!none && dry > Math.max(PATIENCE, 2 * gap)) {
            none = true;
            energy = Math.min(energy, kind.buffer() / 2);
            running = false;
            changed();
        }
        // Starts on a full buffer, so a weak supply gives long runs and pauses instead of a flicker.
        if (!running && speed != 0 && fault == Fault.NONE && energy >= start()) {
            running = true;
            ran = 0;
            changed();
        }
        double idle = volts >= 5 ? Config.motorIdle(kind) : Config.motorIdleFe();
        use = !running ? 0 : kind.use(speed) * (volts >= 5 ? isOverStressed() ? 1 : idle + (1 - idle) * load() * strength / 10 : Math.max(idle, load()));
        owed += use;
        int pay = (int) owed;
        if (pay == 0) return;
        owed -= pay;
        energy = Math.max(0, energy - pay);
        setChanged();
        if (energy == 0) {
            running = false;
            if (volts >= 5) trip(Fault.LOW, volts); else changed();
        }
    }

    /** Share of the network's capacity in use; several motors on one shaft split the work. */
    public float load() { return overStressed || capacity <= 0 ? 0 : Math.min(1, stress / capacity); }

    private int start() { return kind.buffer() * 9 / 10; }

    /** Screws with a wire on them, below zero on a motor without any. */
    protected int hooked() { return kind == MotorKind.EXTRA && BigMotorBlockEntity.of(level, worldPosition) instanceof BigMotorBlockEntity b ? b.hooked() : -1; }
    /** What goes over its wires, for goggles. */
    protected void wireLines(List<Component> t) { if (kind == MotorKind.EXTRA && BigMotorBlockEntity.of(level, worldPosition) instanceof BigMotorBlockEntity b) b.wireLines(t); }

    /**
     * Where the FE comes from, as it came through: the id of the block, "several" for more than one kind, "unknown" when whoever pushed it
     * did not say from which side, "stored" when it runs on what it has left, "" for none.
     */
    private String source() {
        long now = level.getGameTime();
        senders.values().removeIf(t -> now - t > 40);
        if (senders.isEmpty()) return energy > 0 && volts() < 0 ? "stored" : "";
        var ids = senders.keySet().stream().map(p -> p == null || !level.isLoaded(p) || level.getBlockState(p).isAir() ? "unknown"
                : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).toString()).distinct().toList();
        return ids.size() > 1 ? "several" : ids.getFirst();
    }

    private static Component fe(String from) {
        return switch (from) {
            case "unknown", "several", "stored" -> Component.translatable("tfmgpetro.motor.fe_" + from);
            default -> Component.translatable("tfmgpetro.motor.fe_from", net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(from)).getName());
        };
    }

    /** What the settings window says it runs on. */
    public Component runsOn() {
        double v = volts();
        String f = source();
        if (duct() != null && (v >= 5 || f.isEmpty())) return Component.translatable("tfmgpetro.motor.on.duct");
        if (v >= 5 || v >= 0 && f.isEmpty()) return Component.translatable("tfmgpetro.motor.on.wires");
        return f.isEmpty() ? Component.translatable("tfmgpetro.motor.on.nothing") : fe(f);
    }
    /** Volts on its wires or duct, below zero when it has neither. */
    public int measured() { return (int) Math.round(volts()); }

    /** Somebody holds a wire of Power Grid; the client knows. */
    public static java.util.function.BooleanSupplier holdsWire = () -> false;
    /** Where its screws are. */
    private String screwKey() { return "tfmgpetro.motor.screws_" + (kind == MotorKind.EXTRA ? "front" : kit ? "kit" : "top"); }

    /** Why nothing comes in: no wires, one wire, wires without volts, too few volts, or nothing at all. */
    public Component trouble() {
        boolean client = level != null && level.isClientSide;
        int h = client ? toldHooked : hooked(), v = client ? told : (int) Math.round(volts());
        String key = (client ? toldDuct : duct() != null) ? v < 5 ? "duct_dead" : "none" : h < 0 ? "none" : h == 0 ? "no_wires" : h == 1 ? "one_wire" : v < 5 ? "dead" : "few";
        return Component.translatable("tfmgpetro.motor." + key, show(Math.max(0, v)), show(rated));
    }

    /** What it runs on right now: volts and amps from a duct or wires, FE from the block beside it. */
    private void supply(List<Component> t) {
        boolean client = level != null && level.isClientSide;
        int v = client ? told : (int) Math.round(volts());
        double watts = DuctNet.watts(use());
        if ((client ? toldDuct : duct() != null) && v >= 5) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.motor.on_duct", show(v), String.format("%.1f", watts / v)).withStyle(ChatFormatting.AQUA)));
        wireLines(t);
        if (!from.isEmpty()) t.add(Component.literal("    ").append(fe(from).copy().withStyle(ChatFormatting.AQUA)));
    }

    /** Goggles and display: every tenth of the buffer is close enough. */
    @Override
    public void lazyTick() {
        super.lazyTick();
        if (level == null || level.isClientSide) return;
        from = source();
        int now = java.util.Objects.hash(energy * 10 / kind.buffer(), (int) use, Math.min(jam, 1), hooked(), from, duct() != null, (int) volts() / 10, weakFor > 0);
        if (now != shown) {
            shown = now;
            sendData();
        }
    }

    /** Self-test only. */
    public void testEmpty() { energy = 0; }
    public int room() { return Math.max(0, kind.buffer() - energy); }

    public int receive(int most, boolean simulate) {
        int take = Math.clamp(most, 0, Math.max(0, kind.buffer() - energy));
        if (!simulate && take > 0) {
            energy += take;
            fed();
            setChanged();
        }
        return take;
    }

    /** Looks the motor up every time, so mods may hold on to it for as long as they like. */
    record Input(Level level, BlockPos core, BlockPos at, @Nullable Direction side) implements IEnergyStorage {
        private MotorBlockEntity motor() { return level.isLoaded(core) && level.getBlockEntity(core) instanceof MotorBlockEntity m ? m : null; }
        @Override public int receiveEnergy(int most, boolean simulate) {
            MotorBlockEntity m = motor();
            int n = m == null ? 0 : m.receive(most, simulate);
            if (n > 0 && !simulate) m.senders.put(side == null ? null : at.relative(side), level.getGameTime());
            return n;
        }
        @Override public int extractEnergy(int most, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { MotorBlockEntity m = motor(); return m == null ? 0 : m.energy; }
        @Override public int getMaxEnergyStored() { MotorBlockEntity m = motor(); return m == null ? 1 : m.kind.buffer(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        tag.putInt("Target", target);
        tag.putBoolean("On", on);
        tag.putBoolean("Running", running);
        tag.putInt("Redstone", redstone);
        tag.putInt("Energy", energy);
        tag.putFloat("Share", share);
        if (!adopt) tag.putInt("Rated", rated);
        tag.putBoolean("Kit", kit);
        tag.putBoolean("Hand", hand);
        if (client) tag.putInt("Weak", weakFor > 0 ? weak : 0);
        tag.putInt("Fault", fault.ordinal());
        tag.putInt("Seen", seen);
        if (client) tag.putInt("Strength", strength);
        if (client) tag.putInt("Jam", jam);
        tag.putBoolean("None", none);
        // The wire plug writes its own Volts even when the duct feeds the motor.
        if (client) { tag.putInt("MotorVolts", (int) Math.round(volts())); tag.putInt("Hooked", hooked()); tag.putString("From", from); tag.putBoolean("OnDuct", duct() != null); }
        if (client) tag.putDouble("Use", use());
        super.write(tag, r, client);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        if (tag.contains("Target")) {
            target = tag.getInt("Target");
            on = tag.getBoolean("On");
        }
        running = tag.getBoolean("Running");
        redstone = tag.getInt("Redstone");
        energy = Math.min(tag.getInt("Energy"), kind.buffer());
        kit = tag.getBoolean("Kit") && kind == MotorKind.LARGE;
        if (tag.contains("Rated")) { rated = near(tag.getInt("Rated")); adopt = false; } else adopt |= tag.contains("Target");
        // Saved before anybody asked: a rating that is not the one it came with was chosen.
        hand = tag.contains("Hand") ? tag.getBoolean("Hand") : tag.contains("Rated") && rated != (kit || kind == MotorKind.EXTRA ? 13_800 : 240);
        if (client) { weak = tag.getInt("Weak"); weakFor = weak > 0 ? REMEMBER : 0; }
        fault = Fault.values()[Math.clamp(tag.getInt("Fault"), 0, 3)];
        seen = tag.getInt("Seen");
        none = tag.getBoolean("None");
        if (client) { strength = tag.getInt("Strength"); jam = tag.getInt("Jam"); told = tag.getInt("MotorVolts"); toldHooked = tag.getInt("Hooked"); from = tag.getString("From"); toldDuct = tag.getBoolean("OnDuct"); }
        share = tag.contains("Share") ? tag.getFloat("Share") : 1;
        if (client) use = tag.getDouble("Use");
        super.read(tag, r, client);
    }

    /** The volts the server knows of, on the client. */
    private int told = -1;
    public static String show(double volts) { return String.format("%,d V", Math.round(volts)); }

    /** What to do about the volts, null if nothing. */
    @Nullable
    public Component advice() {
        int v = level != null && level.isClientSide ? told : (int) Math.round(volts());
        if (fault == Fault.JAM) return Component.translatable("tfmgpetro.motor.reset").withStyle(ChatFormatting.YELLOW);
        if (fault == Fault.HIGH && v <= most(rated)) return Component.translatable("tfmgpetro.motor.reset").withStyle(ChatFormatting.YELLOW);
        if (weakFor > 0 || v < 5 || v <= most(rated) && v >= least(rated)) return null;
        int s = fits(v);
        return (s == 0 ? Component.translatable(v > most(rated) ? "tfmgpetro.motor.needs_less" : "tfmgpetro.motor.needs_more", show(rated)) : Component.translatable("tfmgpetro.motor.set_to", show(s))).withStyle(ChatFormatting.YELLOW);
    }

    /** One line on how it is doing. */
    public Component status() {
        if (fault == Fault.HIGH) return Component.translatable("tfmgpetro.motor.high", show(seen)).withStyle(ChatFormatting.RED);
        if (fault == Fault.JAM) return Component.translatable("tfmgpetro.motor.jam").withStyle(ChatFormatting.RED);
        if (!on) return Component.translatable("tfmgpetro.motor.off").withStyle(ChatFormatting.RED);
        if (redstone == 15) return Component.translatable("tfmgpetro.motor.redstone").withStyle(ChatFormatting.RED);
        if (target == 0) return Component.translatable("tfmgpetro.motor.zero").withStyle(ChatFormatting.YELLOW);
        if (weakFor > 0) return Component.translatable("tfmgpetro.motor.supply", show(weak), show(rated)).withStyle(ChatFormatting.RED);
        if (fault == Fault.LOW) return Component.translatable("tfmgpetro.motor.low", show(seen)).withStyle(ChatFormatting.RED);
        if (!running && none) return trouble().copy().withStyle(ChatFormatting.RED);
        if (!running) return Component.translatable("tfmgpetro.motor.power", energy * 100 / Math.max(1, start())).withStyle(ChatFormatting.YELLOW);
        if (jam > 0) return Component.translatable("tfmgpetro.motor.stalls").withStyle(ChatFormatting.RED);
        if (strength < 10) return Component.translatable("tfmgpetro.motor.weak", strength * 10).withStyle(ChatFormatting.YELLOW);
        if (overStressed) return Component.translatable("tfmgpetro.motor.over").withStyle(ChatFormatting.RED);
        if (share < 1) return Component.translatable("tfmgpetro.motor.slowed", Math.round(Math.abs(getSpeed())), Math.round(use), Math.round(share * 100)).withStyle(ChatFormatting.YELLOW);
        return Component.translatable("tfmgpetro.motor.runs", Math.round(Math.abs(getSpeed())), Math.round(use), Math.round(load() * 100)).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        boolean all = dev.trey.tfmgpetro.GoggleText.all(sneaking);
        if (all) super.addToGoggleTooltip(tooltip, sneaking); else tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        lines(tooltip, all);
        if (!all) dev.trey.tfmgpetro.GoggleText.more(tooltip);
        return true;
    }
    /** Our own part of the goggles, apart from Create's, which only a client can make. */
    public void lines(List<Component> tooltip) { lines(tooltip, true); }
    private void lines(List<Component> tooltip, boolean all) {
        tooltip.add(Component.literal("    ").append(status()));
        if (advice() instanceof Component c) tooltip.add(Component.literal("    ").append(c));
        supply(tooltip);
        if (all) tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.motor.rated", show(rated)).withStyle(ChatFormatting.GRAY)));
        // FE that just lies there must not look like power it could run on.
        boolean idle = !running && none && energy > 0;
        if (all) tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.motor." + (idle ? "kept" : "stored"), energy, kind.buffer()).withStyle(idle ? ChatFormatting.DARK_GRAY : ChatFormatting.AQUA)));
        boolean client = level != null && level.isClientSide;
        int screws = client ? toldHooked : hooked();
        // Where they are: on a motor with none taken, and whenever somebody looks with a wire in the hand.
        if ((screws == 0 && !(client ? toldDuct : duct() != null)) || client && screws >= 0 && holdsWire.getAsBoolean())
            tooltip.add(Component.literal("    ").append(Component.translatable(screwKey(), show(rated)).withStyle(ChatFormatting.DARK_GRAY)));
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(kind == MotorKind.EXTRA ? 7 : kind.length); }
}
