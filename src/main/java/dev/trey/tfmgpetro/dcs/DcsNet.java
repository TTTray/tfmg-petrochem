package dev.trey.tfmgpetro.dcs;

import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pipeline.PipelineTerminalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** What the windows of the control system and the server say to each other. */
public final class DcsNet {
    public static final int LINK = 0, OPEN = 1, FRESH = 2;

    /** @param what LINK, OPEN or FRESH */
    public record View(int what, BlockPos at, CompoundTag data) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "dcs_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> b.writeByte(v.what).writeBlockPos(v.at).writeNbt(v.data),
                b -> new View(b.readByte(), b.readBlockPos(), java.util.Objects.requireNonNullElseGet(b.readNbt(), CompoundTag::new)));
        @Override public Type<View> type() { return TYPE; }
    }

    public record Act(BlockPos at, String verb, List<String> args) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "dcs_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, a) -> {
            b.writeBlockPos(a.at).writeUtf(a.verb, 16).writeByte(a.args.size());
            for (String s : a.args) b.writeUtf(s, Script.MOST_CHARS);
        }, b -> {
            BlockPos at = b.readBlockPos();
            String verb = b.readUtf(16);
            int n = Math.min(b.readByte(), 6);
            List<String> args = new ArrayList<>();
            for (int i = 0; i < n; i++) args.add(b.readUtf(Script.MOST_CHARS));
            return new Act(at, verb, args);
        });
        @Override public Type<Act> type() { return TYPE; }
    }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Act.TYPE, Act.CODEC, (a, c) -> c.enqueueWork(() -> act(a, c)));
    }

    // ---- linking

    static void openLink(ServerPlayer p, BlockPos at, String message) {
        Dcs all = Dcs.of(p.server);
        CompoundTag t = new CompoundTag();
        Kind.At what = Kind.at(p.level(), at);
        t.putString("Message", message);
        if (what == null) {
            if (!(p.level().getBlockEntity(at) instanceof ScreenBlockEntity s)) return;
            t.putInt("Code", s.code());
        } else {
            t.putString("Kind", what.kind().name());
            for (Plant x : all.plants.values()) {
                Plant.Device d = x.deviceAt(p.level().dimension(), what.pos());
                if (d == null) continue;
                t.putInt("Code", x.code);
                t.putString("Tag", d.tag);
                break;
            }
            if (what.kind() == Kind.LINE) t.putInt("Kept", PipelineTerminalBlock.remoteKept(p.serverLevel(), what.pos()));
        }
        if (!t.contains("Code")) {
            // Your own plant is most likely the one you mean.
            Plant mine = null;
            for (Plant x : all.plants.values()) if (p.getUUID().equals(x.owner) && x.computer != null) mine = x;
            if (mine != null) {
                t.putInt("Guess", mine.code);
                if (what != null) t.putString("GuessTag", mine.freeTag(what.prefix()));
            }
        }
        PacketDistributor.sendToPlayer(p, new View(LINK, at, t));
    }

    private static void link(ServerPlayer p, Act a) {
        Dcs all = Dcs.of(p.server);
        Kind.At what = Kind.at(p.level(), a.at);
        int code;
        try {
            code = Integer.parseInt(a.args.getFirst().strip());
        } catch (NumberFormatException e) {
            code = 0;
        }
        Plant to = all.plant(code);
        if (what != null) {
            Plant from = null;
            for (Plant x : all.plants.values()) if (x.deviceAt(p.level().dimension(), what.pos()) != null) from = x;
            if (from != null && !from.mayChange(p)) { openLink(p, a.at, "not_yours"); return; }
            if (a.verb.equals("unlink")) {
                if (from != null) from.unlink(from.deviceAt(p.level().dimension(), what.pos()), name(p));
                all.setDirty();
                openLink(p, a.at, "unlinked");
                return;
            }
            if (to == null) { openLink(p, a.at, "no_plant"); return; }
            if (!to.mayChange(p)) { openLink(p, a.at, "not_yours"); return; }
            String no = to.link(a.args.get(1), what.kind(), p.level().dimension(), what.pos(), name(p));
            if (no == null && from != null && from != to) from.unlink(from.deviceAt(p.level().dimension(), what.pos()), name(p));
            all.setDirty();
            openLink(p, a.at, no == null ? "linked" : no);
        } else if (p.level().getBlockEntity(a.at) instanceof ScreenBlockEntity s && s.getBlockState().getBlock() instanceof ScreenBlock) {
            if (to == null) { openLink(p, a.at, "no_plant"); return; }
            ScreenBlockEntity m = s.main();
            if (m != null) m.join(to.code);
            if (m != s) s.join(to.code);
            if (m != null) m.tellNow();
            openLink(p, a.at, "linked");
        }
    }

    // ---- the big window

    static void openMain(ServerPlayer p, BlockPos at) {
        Plant plant = p.level().getBlockEntity(at) instanceof ScreenBlockEntity s ? s.plant() : null;
        if (plant != null) send(p, at, plant, OPEN, null);
    }

    static void openTablet(ServerPlayer p, Plant plant) { send(p, TabletItem.NOWHERE, plant, OPEN, null); }

    private static void send(ServerPlayer p, BlockPos at, Plant plant, int what, @Nullable CompoundTag more) {
        CompoundTag t = view(plant, -1, true);
        t.putBoolean("May", plant.mayChange(p));
        if (more != null) t.merge(more);
        PacketDistributor.sendToPlayer(p, new View(what, at, t));
    }

    static void stopButton(ServerPlayer p, ScreenBlockEntity s) {
        Plant plant = s.plant();
        if (plant == null) return;
        // Anybody may stop a plant. Only its people may let it run again.
        if (plant.tripped < 0) plant.shutdown("button on the desk", name(p));
        else p.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.dcs.reset_how").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
        p.level().playSound(null, s.getBlockPos(), net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.7F);
        s.tellNow();
    }

    private static String name(ServerPlayer p) { return p.getGameProfile().getName(); }

    private static void act(Act a, IPayloadContext c) {
        if (c.player() instanceof ServerPlayer p && a.at.equals(TabletItem.NOWHERE)) {
            if (TabletItem.held(p) instanceof Plant x) act(a, p, x);
            return;
        }
        if (!(c.player() instanceof ServerPlayer p) || !p.level().isLoaded(a.at) || p.distanceToSqr(a.at.getCenter()) > 400) return;
        if (a.verb.equals("link") && a.args.size() == 2 || a.verb.equals("unlink") && a.args.size() == 2 || a.verb.equals("keep")) {
            if (p.isSpectator() || !p.mayBuild() || !p.level().mayInteract(p, a.at)) return;
            if (!a.verb.equals("keep")) link(p, a);
            else if (Kind.at(p.level(), a.at) instanceof Kind.At w && w.kind() == Kind.LINE) {
                PipelineTerminalBlock.remoteKeep(p.serverLevel(), w.pos());
                openLink(p, a.at, "");
            }
            return;
        }
        if (!(p.level().getBlockEntity(a.at) instanceof ScreenBlockEntity s) || !(s.plant() instanceof Plant plant)) return;
        act(a, p, plant);
    }

    private static void act(Act a, ServerPlayer p, Plant plant) {
        CompoundTag more = new CompoundTag();
        if (a.verb.equals("text")) more.putString("Text", plant.text);
        else if (!a.verb.equals("poll")) {
            if (!plant.mayChange(p)) more.putString("Message", "Only " + plant.ownerName + " and the people they added can do that");
            else if (a.verb.equals("nearby")) {
                BlockPos at = a.at.equals(TabletItem.NOWHERE) ? p.blockPosition() : a.at;
                int n = p.isSpectator() || !p.mayBuild() ? 0 : Nearby.link(p, plant, at);
                more.putString(n > 0 ? "Good" : "Message", n > 0 ? n + (n == 1 ? " device" : " devices") + " linked. Tanks only answer with a Tank Transmitter on them" : "Nothing new within " + Nearby.FAR + " blocks. Tanks need a Tank Transmitter on their side");
            }
            else more = change(plant, a.verb, a.args, name(p));
            Dcs.of(p.server).setDirty();
        }
        send(p, a.at, plant, FRESH, more);
    }

    static CompoundTag change(Plant plant, String verb, List<String> a, String who) {
        CompoundTag t = new CompoundTag();
        try {
            Plant.Device d = a.isEmpty() ? null : plant.devices.get(a.getFirst());
            String no = null;
            switch (verb) {
                case "set" -> no = plant.set(a.get(0), a.get(1), Double.parseDouble(a.get(2)), who, true);
                case "auto" -> { if (d != null) plant.auto(d, a.get(1).equals("1"), who); }
                case "say" -> plant.announce(a.getFirst().length() > 120 ? a.getFirst().substring(0, 120) : a.getFirst(), who);
                case "seq" -> { if (a.get(1).equals("1")) no = plant.start(a.get(0), who); else plant.cancel(a.get(0), who); }
                case "ack" -> plant.acknowledge(who);
                case "stop" -> plant.shutdown("stopped at the computer", who);
                case "reset" -> plant.reset(who);
                case "save" -> {
                    // Two people at two screens: the second one gets to know, instead of wiping out what the first one wrote.
                    if (a.size() > 2 && !a.get(2).equals(mark(plant.text)) && !a.get(0).equals(plant.text)) {
                        t.putString("Text", plant.text);
                        no = "The program was changed meanwhile. Save again to put yours over it";
                        break;
                    }
                    no = plant.load(a.get(0), a.get(1).equals("1"), who);
                    t.putString("Text", plant.text);
                    if (no == null) t.putString("Good", plant.enabled ? "Saved and running" : "Saved, not running");
                }
                case "dry" -> t.put("Dry", Plant.strings(plant.dryRun(a.get(0))));
                case "place" -> {
                    if (d != null) {
                        d.x = Math.clamp(Integer.parseInt(a.get(1)), 0, 1000);
                        d.y = Math.clamp(Integer.parseInt(a.get(2)), 0, 1000);
                    }
                }
                case "area" -> { if (d != null) d.area = a.get(1).strip().substring(0, Math.min(16, a.get(1).strip().length())); }
                case "pipe" -> {
                    if (d == null || plant.devices.get(a.get(1)) == null || a.get(0).equals(a.get(1))) break;
                    Plant.Pipe one = new Plant.Pipe(a.get(0), a.get(1)), back = new Plant.Pipe(a.get(1), a.get(0));
                    if (!plant.pipes.remove(one) && !plant.pipes.remove(back) && plant.pipes.size() < 200) plant.pipes.add(one);
                }
                case "route" -> no = plant.farm.add(plant, a.get(0), a.get(1), a.get(2), a.get(3));
                case "farm" -> {
                    int i = Integer.parseInt(a.get(0)), n = a.size() > 2 ? Integer.parseInt(a.get(2)) : 0;
                    if (i < 0 || i >= plant.farm.routes.size()) break;
                    Farm.Route r = plant.farm.routes.get(i);
                    if (!r.from.equals(a.get(3)) || !r.to.equals(a.get(4))) break; // the list has changed since
                    switch (a.get(1)) {
                        case "send" -> no = plant.farm.send(plant, r, n);
                        case "auto" -> { r.auto = n != 0; if (r.auto) r.restUntil = 0; }
                        case "full" -> r.full = Math.clamp(n, 1, 100);
                        case "keep" -> r.keep = Math.clamp(n, 0, 99);
                        case "lot" -> r.lot = Math.clamp(n, 1, 100_000);
                        case "stop" -> { r.auto = false; plant.farm.stop(plant, r); }
                        case "drop" -> plant.farm.drop(plant, r);
                        default -> {}
                    }
                }
                case "saver" -> { plant.saver.enabled = a.getFirst().equals("1"); plant.log("Slowing down on low power switched " + (plant.saver.enabled ? "on" : "off") + " by " + who); }
                case "linked" -> { plant.linked = a.getFirst().equals("1"); plant.log("Live link switched " + (plant.linked ? "on" : "off") + " by " + who); }
                case "rank" -> { if (d != null) plant.saver.ranks.put(d.tag, Math.clamp(Integer.parseInt(a.get(1)), 0, 3)); }
                case "drop" -> { if (d != null) plant.unlink(d, who); }
                case "name" -> { if (!a.getFirst().isBlank()) { plant.name = a.getFirst().strip().substring(0, Math.min(24, a.getFirst().strip().length())); plant.needsName = false; } }
                case "member" -> {
                    String m = a.getFirst().strip();
                    if (!m.matches("[A-Za-z0-9_]{1,16}")) no = "That is not a player name";
                    else if (!plant.members.remove(m) && plant.members.size() < 40) plant.members.add(m);
                    if (no == null) plant.log(m + (plant.members.contains(m) ? " added" : " taken off") + " by " + who);
                }
                default -> {}
            }
            if (no != null) t.putString("Message", no);
        } catch (IndexOutOfBoundsException | NumberFormatException e) {
            t.putString("Message", "That did not work");
        }
        return t;
    }

    /** Tells one text from another. */
    public static String mark(String text) { return Integer.toString(text.hashCode()); }

    /** @param page what a wall shows, -1 for the window, which gets everything */
    static CompoundTag view(Plant p, int page, boolean all) {
        CompoundTag t = new CompoundTag();
        t.putString("Name", p.name);
        t.putBoolean("NeedsName", p.needsName);
        t.putInt("Code", p.code);
        t.putInt("Alarm", p.alarmLevel());
        t.putInt("Unseen", p.unseen());
        t.putBoolean("Runs", p.enabled && p.computer != null);
        if (p.tripped >= 0) t.putString("Tripped", p.why);
        t.put("Sequences", p.sequences());
        ListTag ds = new ListTag(), as = new ListTag();
        for (Plant.Device d : p.devices.values()) {
            CompoundTag c = new CompoundTag();
            c.putString("Tag", d.tag);
            c.putByte("Kind", (byte) d.kind.ordinal());
            if (!d.area.isEmpty()) c.putString("Area", d.area);
            c.putShort("X", (short) d.x);
            c.putShort("Y", (short) d.y);
            boolean old = p.old(d);
            if (old) c.putBoolean("Old", true);
            if (d.gone) c.putBoolean("Gone", true);
            if (!d.blocked.isEmpty()) c.putString("Blocked", d.blocked);
            if (all && !d.what.isEmpty()) c.putString("What", d.what);
            if (all && d.kind == Kind.MOTOR) c.putFloat("Share", (float) p.saver.share(d.tag));
            if (all && d.kind == Kind.LINE && p.server() != null && p.server().getLevel(d.level) instanceof net.minecraft.server.level.ServerLevel l) c.put("Strip", Plant.strings(PipelineTerminalBlock.remoteContents(l, d.pos, 40)));
            CompoundTag v = new CompoundTag();
            for (String r : d.kind.reads) if (all || d.kind.reads.getFirst().equals(r) || r.equals("on")) v.putFloat(r, Math.round(d.values.getOrDefault(r, 0.0) * 10) / 10F);
            c.put("Values", v);
            if (all) {
                if (d.seen > 0) c.putInt("Age", (int) (p.clock - d.seen));
                c.putBoolean("Auto", d.auto);
                c.putBoolean("Used", p.automatic.contains(d.tag));
                if (!d.waiting.isEmpty()) c.putString("Waiting", String.join(", ", d.waiting.keySet()));
            }
            // Every fifth point is enough for a wall.
            if (all || page == 1) c.putIntArray("Past", past(p, d, all ? 2 : 6));
            ds.add(c);
        }
        for (int i = p.alarms.size() - 1; i >= 0 && as.size() < (all ? 100 : 20); i--) {
            Plant.Alarm a = p.alarms.get(i);
            if (!all && !a.active && a.seen) continue;
            CompoundTag c = new CompoundTag();
            c.putString("Text", a.text);
            c.putByte("P", (byte) a.priority);
            c.putBoolean("On", a.active);
            c.putBoolean("Seen", a.seen);
            c.putLong("At", a.since);
            as.add(c);
        }
        t.put("Devices", ds);
        t.put("Alarms", as);
        t.put("Pipes", Plant.strings(p.pipes.stream().map(x -> x.from() + " " + x.to()).toList()));
        if (all) {
            t.put("Log", Plant.strings(p.log));
            t.put("Members", Plant.strings(p.members));
            t.putString("Owner", p.ownerName);
            t.putInt("Revision", p.revision);
            t.putString("Error", p.error);
            t.put("Farm", p.farm.save(p));
            t.put("Saver", p.saver.save());
            t.putBoolean("Linked", p.linked);
        }
        return t;
    }

    /** Oldest first, in tenths; -1 where nothing is known. */
    private static int[] past(Plant p, Plant.Device d, int every) {
        int[] out = new int[Plant.SAMPLES / every];
        for (int i = 0; i < out.length; i++) {
            int n = p.samples - (out.length - i) * every;
            float v = n < 0 ? Float.NaN : d.past[n % Plant.SAMPLES];
            out[i] = v != v ? -1 : Math.max(0, Math.round(v * 10));
        }
        return out;
    }

    private DcsNet() {}
}
