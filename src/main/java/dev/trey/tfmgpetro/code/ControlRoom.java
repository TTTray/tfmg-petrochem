package dev.trey.tfmgpetro.code;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dev.trey.tfmgpetro.dcs.Room;
import dev.trey.tfmgpetro.dcs.ScreenBlockEntity;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

/** peripheral.find("control_room"): the plant for programs in Lua. What it can do is in the README, "Code". */
public final class ControlRoom implements IPeripheral {
    private static final String ONLY_COMPUTER = "only the Control Computer takes orders, a screen just shows";
    /** By computer; an event has to say to each which side it came from. */
    private static final class Ear { final Room room; final BiConsumer<String, Object[]> hears; Ear(Room r, BiConsumer<String, Object[]> h) { room = r; hears = h; } }

    private final ScreenBlockEntity screen;
    private final boolean orders;
    private final Map<IComputerAccess, Ear> attached = new HashMap<>();

    ControlRoom(ScreenBlockEntity screen, boolean orders) {
        this.screen = screen;
        this.orders = orders;
    }

    @Override public String getType() { return "control_room"; }
    @Override public Object getTarget() { return screen; }
    @Override public boolean equals(@Nullable IPeripheral o) { return o instanceof ControlRoom c && c.screen == screen && c.orders == orders; }

    @Override
    public void attach(IComputerAccess c) {
        var level = screen.getLevel();
        if (level != null && level.getServer() != null) level.getServer().execute(() -> {
            Room r = Room.of(screen);
            if (r == null || attached.containsKey(c)) return;
            Ear e = new Ear(r, (name, with) -> {
                Object[] all = new Object[with.length + 1];
                try {
                    all[0] = c.getAttachmentName();
                    System.arraycopy(with, 0, all, 1, with.length);
                    c.queueEvent(name, all);
                } catch (dan200.computercraft.api.peripheral.NotAttachedException gone) { drop(c); }
            });
            attached.put(c, e);
            r.hear(e.hears, true);
        });
    }

    @Override
    public void detach(IComputerAccess c) {
        var level = screen.getLevel();
        if (level != null && level.getServer() != null) level.getServer().execute(() -> drop(c));
    }

    private void drop(IComputerAccess c) { if (attached.remove(c) instanceof Ear e) e.room.hear(e.hears, false); }

    private Room room() throws LuaException {
        Room r = screen.isRemoved() ? null : Room.of(screen);
        if (r == null) throw new LuaException("not linked to a plant");
        return r;
    }

    private Room order() throws LuaException {
        if (!orders) throw new LuaException(ONLY_COMPUTER);
        return room();
    }

    private static String who(IComputerAccess c) { return "computer " + c.getID(); }
    private static Object[] done(@Nullable String no) { return no == null ? new Object[] {true} : new Object[] {false, no}; }

    // ---- looking

    @LuaFunction(mainThread = true) public final String getName() throws LuaException { return room().name(); }
    @LuaFunction(mainThread = true) public final int getCode() throws LuaException { return room().code(); }
    @LuaFunction public final boolean canControl() { return orders; }
    @LuaFunction(mainThread = true) public final Map<String, Object> devices() throws LuaException { return room().devices(); }
    @LuaFunction(mainThread = true) public final Object device(String tag) throws LuaException { return room().device(tag); }

    /** read("TK-1") or read("TK-1", "amount"); nil if it is not known now. */
    @LuaFunction(mainThread = true)
    public final Object read(String tag, Optional<String> prop) throws LuaException {
        try {
            double v = room().read(tag, prop.orElse(""));
            return v != v ? null : v;
        } catch (IllegalArgumentException e) {
            throw new LuaException(e.getMessage());
        }
    }

    @LuaFunction(mainThread = true) public final Object history(String tag) throws LuaException { return room().history(tag); }
    @LuaFunction(mainThread = true) public final List<Object> alarms() throws LuaException { return room().alarms(); }
    @LuaFunction(mainThread = true) public final List<Object> sequences() throws LuaException { return room().sequences(); }
    @LuaFunction(mainThread = true) public final List<String> getLog() throws LuaException { return room().log(); }
    @LuaFunction(mainThread = true) public final Object[] isStopped() throws LuaException { Room r = room(); return r.stopped() ? new Object[] {true, r.reason()} : new Object[] {false}; }

    // ---- doing

    /** write("M-1", 128), write("M-1", "speed", 128) or write("M-1", "on", false); false and why if it did not happen. */
    @LuaFunction(mainThread = true)
    public final Object[] write(IComputerAccess c, IArguments a) throws LuaException {
        boolean named = a.count() > 2;
        int i = named ? 2 : 1;
        double v = a.get(i) instanceof Boolean b ? b ? 1 : 0 : a.getFiniteDouble(i);
        return done(order().write(a.getString(0), named ? a.getString(1) : "", v, who(c)));
    }

    @LuaFunction(mainThread = true) public final Object[] on(IComputerAccess c, String tag) throws LuaException { return done(order().write(tag, "on", 1, who(c))); }
    @LuaFunction(mainThread = true) public final Object[] off(IComputerAccess c, String tag) throws LuaException { return done(order().write(tag, "on", 0, who(c))); }
    @LuaFunction(mainThread = true) public final Object[] share(IComputerAccess c, String tag, double value) throws LuaException { return done(order().share(tag, value, who(c))); }
    @LuaFunction(mainThread = true) public final Object[] start(IComputerAccess c, String sequence) throws LuaException { return done(order().start(sequence, who(c))); }
    @LuaFunction(mainThread = true) public final void cancel(IComputerAccess c, String sequence) throws LuaException { order().cancel(sequence, who(c)); }
    @LuaFunction(mainThread = true) public final void raise(String text, Optional<Integer> priority) throws LuaException { order().raise(priority.orElse(2), text); }
    @LuaFunction(mainThread = true) public final void clear(String text) throws LuaException { order().clear(text); }
    @LuaFunction(mainThread = true) public final void acknowledge(IComputerAccess c) throws LuaException { order().acknowledge(who(c)); }
    @LuaFunction(mainThread = true) public final void announce(IComputerAccess c, String text) throws LuaException { order().announce(text, who(c)); }
    @LuaFunction(mainThread = true) public final void log(IComputerAccess c, String text) throws LuaException { order().log(text, who(c)); }

    /** Only a person can take it back. */
    @LuaFunction(mainThread = true) public final void emergencyStop(IComputerAccess c, Optional<String> reason) throws LuaException { order().stop(reason.orElse("stopped by code"), who(c)); }

    // ---- the plant's own program

    @LuaFunction(mainThread = true) public final Object[] getProgram() throws LuaException { Room r = room(); return new Object[] {r.program(), r.runs(), r.error()}; }
    @LuaFunction(mainThread = true) public final Object[] setProgram(IComputerAccess c, String text, Optional<Boolean> run) throws LuaException { return done(order().program(text, run.orElse(true), who(c))); }
    @LuaFunction(mainThread = true) public final List<String> tryProgram(String text) throws LuaException { return order().dryRun(text); }
}
