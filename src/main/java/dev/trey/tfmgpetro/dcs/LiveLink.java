package dev.trey.tfmgpetro.dcs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A plant as files in the world folder, tfmgpetro/live/CODE, for somebody outside the game who may do whatever its owner may:
 * status.json is written every second, program.txt is loaded when it is saved, do.txt holds orders and is gone when they are done,
 * done.txt says what came of them. Off until the owner switches it on.
 */
final class LiveLink {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int MOST_ORDERS = 200, MOST_BYTES = 200_000, SCAN = 24;
    static final String WHO = "the live link";

    private final Path dir;
    private final AtomicBoolean writing = new AtomicBoolean();
    /** The program as both sides last agreed on it, and what was wrong with the last one from outside. */
    private String agreed = null, wrong = "", refused = null;
    private long done;

    LiveLink(MinecraftServer server, int code) { dir = server.getWorldPath(LevelResource.ROOT).resolve("tfmgpetro/live/" + code); }

    /** Server thread, once a second. */
    void second(Plant p, MinecraftServer server) {
        try {
            if (agreed == null) Files.createDirectories(dir);
            program(p);
            orders(p, server);
        } catch (IOException | RuntimeException e) {
            wrong = "file trouble: " + e.getMessage();
        }
        if (!writing.compareAndSet(false, true)) return;
        String json = GSON.toJson(status(p));
        Util.ioPool().execute(() -> {
            try {
                write("status.json", json);
            } catch (IOException e) {
                TfmgPetro.LOG.warn("Live link {}: {}", dir, e.toString());
            } finally {
                writing.set(false);
            }
        });
    }

    /** Never half a file for the one who reads it. */
    private void write(String name, String text) throws IOException {
        Path to = dir.resolve(name), first = dir.resolve(name + ".new");
        Files.writeString(first, text);
        Files.move(first, to, StandardCopyOption.REPLACE_EXISTING);
    }

    /** What was changed in the game wins at the moment the link comes up and whenever only the game changed it. */
    private void program(Plant p) throws IOException {
        Path f = dir.resolve("program.txt");
        if (agreed == null || !p.text.equals(agreed)) {
            write("program.txt", p.text);
            agreed = p.text;
            refused = null;
            wrong = "";
            return;
        }
        if (!Files.isRegularFile(f) || Files.size(f) > MOST_BYTES) return;
        String now = Files.readString(f).replace("\r", "");
        if (now.equals(agreed) || now.equals(refused)) return;
        String no = load(p, now, true);
        if (no != null) {
            refused = now;
            wrong = no;
            return;
        }
        agreed = p.text;
        refused = null;
        wrong = "";
        p.log("Program changed by " + WHO);
    }

    @Nullable
    private static String load(Plant p, String text, boolean run) {
        try {
            Script.parse(text).check(p);
        } catch (Script.Wrong e) {
            return "line " + e.line + ": " + e.getMessage();
        }
        return p.load(text, run, WHO);
    }

    private void orders(Plant p, MinecraftServer server) throws IOException {
        Path f = dir.resolve("do.txt");
        if (!Files.isRegularFile(f)) return;
        List<String> lines = Files.size(f) > MOST_BYTES ? List.of() : Files.readAllLines(f);
        Files.delete(f);
        StringBuilder out = new StringBuilder();
        int n = 0;
        for (String l : lines) {
            l = l.strip();
            if (l.isEmpty() || l.startsWith("#")) continue;
            if (++n > MOST_ORDERS) { out.append("too many orders at once\n"); break; }
            String says;
            try {
                says = order(p, server, l);
            } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
                says = "not understood";
            }
            out.append(++done).append(' ').append(l).append(" -> ").append(says == null ? "ok" : says).append('\n');
        }
        Path to = dir.resolve("done.txt");
        if (Files.exists(to) && Files.size(to) > MOST_BYTES) Files.delete(to);
        Files.writeString(to, out, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** @return null if it is done, otherwise what it says */
    @Nullable
    static String order(Plant p, MinecraftServer server, String line) {
        String[] w = line.split("\\s+");
        String verb = w[0].toLowerCase(Locale.ROOT), rest = line.substring(w[0].length()).strip();
        String[] at = w.length > 1 ? w[1].split("\\.", 2) : new String[] {""};
        String tag = at[0].toUpperCase(Locale.ROOT), prop = at.length > 1 ? at[1] : "";
        return switch (verb) {
            // like the owner's own hand at the window: past manual, but an interlock holds until the program is changed
            case "set" -> p.set(tag, prop, value(w[2]), WHO, true);
            case "on", "off" -> p.set(tag, "on", verb.equals("on") ? 1 : 0, WHO, true);
            case "auto", "manual" -> {
                Plant.Device d = p.devices.get(tag);
                if (d == null) yield "there is no " + tag;
                p.auto(d, verb.equals("auto"), WHO);
                yield null;
            }
            case "start" -> p.start(rest, WHO);
            case "cancel" -> { p.cancel(rest, WHO); yield null; }
            case "stop" -> { p.shutdown(rest.isEmpty() ? "stopped over the live link" : rest, WHO); yield null; }
            case "reset" -> { p.reset(WHO); yield null; }
            case "ack" -> { p.acknowledge(WHO); yield null; }
            case "raise" -> { p.raise(Math.clamp(Integer.parseInt(w[1]), 1, 3) - 1, rest.substring(w[1].length()).strip(), "link"); yield null; }
            case "clear" -> { p.clear(rest, "link"); yield null; }
            case "say" -> { p.announce(rest, WHO); yield null; }
            case "log" -> { p.log("Live link: " + rest); yield null; }
            case "share" -> p.share(tag, value(w[2]), WHO);
            case "run" -> load(p, p.text, true);
            case "halt" -> load(p, p.text, false);
            case "try" -> String.join(" | ", p.dryRun(p.text));
            case "name" -> message(DcsNet.change(p, "name", List.of(rest), WHO));
            // drag it on the plant page, draw a pipe there, and everything else the window can send
            case "window" -> message(DcsNet.change(p, w[1], Arrays.asList(Arrays.copyOfRange(w, 2, w.length)), WHO));
            case "unlink" -> {
                Plant.Device d = p.devices.get(tag);
                if (d == null) yield "there is no " + tag;
                p.unlink(d, WHO);
                yield null;
            }
            case "scan" -> scan(p, server, w.length > 1 ? Integer.parseInt(w[1]) : SCAN);
            case "link" -> {
                ServerLevel l = level(p, server, w.length > 5 ? w[5] : "");
                if (l == null) yield "there is no such dimension";
                BlockPos b = new BlockPos(Integer.parseInt(w[2]), Integer.parseInt(w[3]), Integer.parseInt(w[4]));
                if (!l.isLoaded(b)) yield "that place is not loaded";
                Kind.At what = Kind.at(l, b);
                if (what == null) yield "nothing to link there";
                for (Plant x : Dcs.of(server).plants.values()) if (x != p && x.deviceAt(l.dimension(), what.pos()) != null) yield "that belongs to plant " + x.code;
                yield p.link(tag.equals("?") ? p.freeTag(what.prefix()) : tag, what.kind(), l.dimension(), what.pos(), WHO);
            }
            default -> "orders are: set on off auto manual start cancel stop reset ack raise clear say log share run halt try name link unlink scan window";
        };
    }

    @Nullable private static String message(net.minecraft.nbt.CompoundTag t) { return t.contains("Message") ? t.getString("Message") : null; }
    private static double value(String w) { return w.equalsIgnoreCase("on") ? 1 : w.equalsIgnoreCase("off") ? 0 : Double.parseDouble(w); }

    @Nullable
    private static ServerLevel level(Plant p, MinecraftServer server, String id) {
        if (id.isEmpty()) return p.computer == null ? null : server.getLevel(p.computer.dimension());
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(id)));
    }

    /** What stands near the computer and belongs to nobody yet. */
    private static String scan(Plant p, MinecraftServer server, int r) {
        ServerLevel l = level(p, server, "");
        if (l == null) return "the plant has no computer";
        r = Math.clamp(r, 1, SCAN);
        List<String> found = new ArrayList<>();
        java.util.Set<BlockPos> had = new java.util.HashSet<>();
        for (BlockPos b : BlockPos.withinManhattan(p.computer.pos(), r, r, r)) {
            if (found.size() >= 60 || !l.isLoaded(b) || l.getBlockState(b).isAir()) continue;
            Kind.At what = Kind.at(l, b);
            if (what == null || !had.add(what.pos())) continue;
            boolean taken = false;
            for (Plant x : Dcs.of(server).plants.values()) taken |= x.deviceAt(l.dimension(), what.pos()) != null;
            if (!taken) found.add(what.kind().name().toLowerCase(Locale.ROOT) + " " + what.pos().getX() + " " + what.pos().getY() + " " + what.pos().getZ());
        }
        return found.isEmpty() ? "nothing new within " + r + " blocks" : String.join(", ", found);
    }

    private Map<String, Object> status(Plant p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("time", System.currentTimeMillis());
        m.put("name", p.name);
        m.put("code", p.code);
        m.put("emergencyStop", p.tripped >= 0 ? p.why : null);
        m.put("program", p.enabled && p.computer != null ? "running" : p.error.isEmpty() ? "off" : "off, " + p.error);
        m.put("programFile", wrong.isEmpty() ? "ok" : wrong);
        Map<String, Object> ds = new LinkedHashMap<>();
        for (Plant.Device d : p.devices.values()) {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("kind", d.kind.name().toLowerCase(Locale.ROOT));
            Map<String, Object> v = new LinkedHashMap<>();
            for (String r : d.kind.reads) if (d.values.get(r) instanceof Double n && Double.isFinite(n)) v.put(r, Math.rint(n * 100) / 100);
            x.put("values", v);
            if (!d.kind.sets.isEmpty()) x.put("sets", d.kind.sets);
            if (!d.what.isEmpty()) x.put("contents", d.what);
            if (p.old(d)) x.put("noSignal", true);
            if (!d.auto) x.put("manual", true);
            if (!d.blocked.isEmpty()) x.put("blocked", d.blocked);
            if (d.kind != Kind.CODE) x.put("at", d.pos.getX() + " " + d.pos.getY() + " " + d.pos.getZ());
            ds.put(d.tag, x);
        }
        m.put("devices", ds);
        List<Object> as = new ArrayList<>();
        for (Plant.Alarm a : p.alarms) if (a.active || !a.seen) as.add(Map.of("text", a.text, "priority", a.priority + 1, "active", a.active, "seen", a.seen, "by", a.by));
        m.put("alarms", as);
        List<Object> sq = new ArrayList<>();
        for (var t : p.sequences()) if (t instanceof net.minecraft.nbt.CompoundTag c) sq.add(c.getString("Name") + (c.contains("Now") ? ": " + c.getString("Now") : ""));
        m.put("sequences", sq);
        m.put("pipes", p.pipes.stream().map(x -> x.from() + " " + x.to()).toList());
        m.put("log", p.log.stream().skip(Math.max(0, p.log.size() - 40)).toList());
        return m;
    }
}
