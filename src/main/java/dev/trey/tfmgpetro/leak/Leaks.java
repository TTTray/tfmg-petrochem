package dev.trey.tfmgpetro.leak;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.fire.Fires;
import dev.trey.tfmgpetro.tank.TankRemote;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** All leaks of a dimension: open doors, holes, and what an explosion left behind. As long as nothing leaks this does nothing. */
public final class Leaks extends SavedData {
    public static final TagKey<Fluid> GAS = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("tfmg", "gas"));
    /** What a hole is patched with: a steel plate. */
    public static final TagKey<Item> PATCH = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "plates/steel"));
    private static final String NAME = "tfmgpetro_leaks";
    private static final Map<Level, Leaks> LEVELS = new WeakHashMap<>();
    /** Seconds a real fire has to burn beside a machine, and how many of them are watched. */
    private static final int SINGE = 4, WATCHED = 64;

    /** What a client is told about one of them; without a core it is over. */
    public record Show(int id, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "leak"));
        static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Show::id, ByteBufCodecs.COMPOUND_TAG, Show::data, Show::new);
        @Override public Type<Show> type() { return TYPE; }
    }

    private final ServerLevel level;
    private final List<Spill> all = new ArrayList<>();
    private int ids;
    /** A real fire beside a machine: the fire, the piece of the machine it burns at, and since when. */
    private record Beside(BlockPos fire, BlockPos machine) {}
    private final Map<Beside, Long> beside = new HashMap<>();
    private final FireWatch watch = new FireWatch();
    static FireWatch watch(ServerLevel l) { return of(l).watch; }
    public static void testReloadFires(ServerLevel l, BlockPos p) { FireWatch.scan(l, l.getChunkAt(p)); }

    private Leaks(ServerLevel level) { this.level = level; }
    private static Factory<Leaks> factory(ServerLevel l) { return new Factory<>(() -> new Leaks(l), (t, r) -> { Leaks x = new Leaks(l); for (Tag s : t.getList("All", Tag.TAG_COMPOUND)) { Spill p = Spill.read(l, (CompoundTag) s, r); x.all.add(p); x.ids = Math.max(x.ids, p.id + 1); } return x; }); }

    /** Null as long as nothing ever leaked here. */
    @Nullable private static Leaks peek(Level l) { return LEVELS.isEmpty() ? null : LEVELS.get(l); }
    private static Leaks of(ServerLevel l) {
        Leaks x = peek(l);
        if (x == null) LEVELS.put(l, x = l.getDataStorage().computeIfAbsent(factory(l), NAME));
        return x;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag l = new ListTag();
        for (Spill s : all) l.add(s.write(r, false));
        t.put("All", l);
        return t;
    }

    // ---- what makes a leak

    @Nullable
    private Spill find(AABB room, BlockPos core) {
        for (Spill s : all) if (s.core.equals(core) || room.contains(s.core.getCenter())) return s;
        return null;
    }
    private Spill get(AABB room, BlockPos core) {
        Spill s = find(room, core);
        if (s == null) all.add(s = new Spill(level, ids++, core));
        if (!s.core.equals(core)) s.moved(core); // a tank that has grown has its corner somewhere else
        setDirty();
        return s;
    }

    /** The liquid on top determines both the stream and the puddle. Gas never covers liquid. */
    static int layer(FluidStack f) {
        if (f.isEmpty()) return -1;
        if (f.is(GAS)) return 0;
        if (TankRemote.burns(f)) return 3;
        return f.is(net.minecraft.tags.FluidTags.WATER) ? 1 : 2;
    }
    public static boolean prefer(FluidStack f, FluidStack other) {
        int a = layer(f), b = layer(other);
        return a > b || a == b && f.getAmount() > other.getAmount();
    }

    /** What comes out of an open door in one second. */
    public static void door(ServerLevel l, Source of, Vec3 sill, Direction out, List<FluidStack> what) {
        if (what.isEmpty()) return;
        Spill s = of(l).get(of.room(), of.core());
        FluidStack most = FluidStack.EMPTY;
        int sum = 0;
        for (FluidStack f : what) { sum += f.getAmount(); if (prefer(f, most)) most = f; }
        if (most.isEmpty()) return;
        s.door(s.jet(sill.add(0, 0.12, 0), out, Math.min(2.5, sum / 1500.0), 0.33F, most));
        for (FluidStack f : what) if (f != most) s.pour(f, null);
    }

    /** Only a fresh hole rolls for tank ignition. A repeat hit still tears the metal. */
    static boolean puncture(ServerLevel l, Source of, BlockPos block, Vec3 at, Direction out) {
        if (!Config.leaks() || Config.holesPerMachine() == 0) return false;
        Spill s = of(l).get(of.room(), of.core());
        boolean fresh = s.puncture(new Spill.Hole(block.immutable(), at, out, 1), Config.holesPerMachine());
        l.playSound(null, block, SoundEvents.SHIELD_BREAK, SoundSource.BLOCKS, 1, 0.6F);
        l.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 8, 0.1, 0.1, 0.1, 0.2);
        return fresh;
    }

    /** The wall gives way at this block. */
    public static void tear(ServerLevel l, Source of, BlockPos p, Direction out) { puncture(l, of, p, p.getCenter().relative(out, 0.5), out); }

    /** Pieces were blown or broken out of a tank, and this much no longer has room in it. */
    public static void lost(ServerLevel l, AABB tank, BlockPos where, FluidStack what, boolean burns) {
        if (!Config.leaks() || what.isEmpty()) return;
        // out at the side that is nearest
        double w = where.getX() - tank.minX, e = tank.maxX - 1 - where.getX(), n = where.getZ() - tank.minZ, s = tank.maxZ - 1 - where.getZ(), m = Math.min(Math.min(w, e), Math.min(n, s));
        BlockPos p = m == w ? BlockPos.containing(tank.minX - 1, where.getY(), where.getZ()) : m == e ? BlockPos.containing(tank.maxX, where.getY(), where.getZ()) : m == n ? BlockPos.containing(where.getX(), where.getY(), tank.minZ - 1) : BlockPos.containing(where.getX(), where.getY(), tank.maxZ);
        Spill x = of(l).get(tank, BlockPos.containing(tank.minX, tank.minY, tank.minZ));
        x.pour(what, Cells.below(l, p));
        if (burns) x.light(true);
    }

    /** A whole tank is gone: what is left of the fuel lies where it stood, and burns. */
    public static void flood(ServerLevel l, AABB tank, FluidStack what) {
        Vec3 c = tank.getCenter();
        Spill s = of(l).get(tank, BlockPos.containing(tank.minX, tank.minY, tank.minZ));
        s.burst();
        for (int i = 0; i < 5; i++) {
            BlockPos p = Cells.below(l, BlockPos.containing(c.x + (i == 1 ? 1 : i == 2 ? -1 : 0) * tank.getXsize() * 0.4, c.y, c.z + (i == 3 ? 1 : i == 4 ? -1 : 0) * tank.getZsize() * 0.4));
            if (p != null) s.flood(p, what.copyWithAmount(Math.max(1, what.getAmount() / 5)));
        }
        if (s.burning()) s.clearFlames(); else s.light(true);
        // Send alongside the disappearing tank instead of leaving the old jets for another second.
        of(l).send(s, new Show(s.id, s.update(l.registryAccess())));
    }

    /** Its gas or gasoline has gone off already; its own leak does not set it off again. */
    public static void blown(ServerLevel l, Source of) { if (peek(l) instanceof Leaks x && x.find(of.room(), of.core()) instanceof Spill s) s.blown = true; }

    /** A bang that hurts and lights what is close. Blocks only break in FULL. */
    static void bang(ServerLevel l, double x, double y, double z, float power) {
        if (Config.tankFires() == Config.TankFires.FULL) l.explode(null, x, y, z, power, false, Level.ExplosionInteraction.BLOCK); else TankRemote.bang(l, x, y, z, power);
    }

    // ---- fire

    public static int igniteIn(ServerLevel l, AABB box, @Nullable Fires.Burning not) {
        int n = 0;
        if (Config.leaks() && peek(l) instanceof Leaks x) for (Spill s : List.copyOf(x.all)) if (s != not && !s.burning() && s.burnable() && l.isLoaded(s.core) && s.hot().intersects(box) && s.light(false)) n++;
        return n;
    }
    /** Don't place vanilla fire on top of an already burning spill. */
    public static boolean burningAt(ServerLevel l, BlockPos p) {
        if (peek(l) instanceof Leaks x) for (Spill s : x.all) if (s.burningAt(p)) return true;
        return false;
    }
    /** A flame or spark at one place. */
    public static void spark(ServerLevel l, Vec3 at) { igniteIn(l, new AABB(at, at).inflate(0.6, 1, 0.6), null); }

    /** Whether something runs out of it right now. */
    public static boolean pours(ServerLevel l, Source of) { return peek(l) instanceof Leaks x && x.find(of.room(), of.core()) instanceof Spill s && s.pours(); }

    /** A block beside a machine has changed. If a fire burns there now it is looked at again every other second. */
    public static void beside(Level level, BlockPos machine, BlockPos fire) {
        if (!(level instanceof ServerLevel l) || !Config.firesOn() || !l.isLoaded(fire) || !(l.getBlockState(fire).getBlock() instanceof BaseFireBlock)) return;
        Leaks x = of(l);
        if (x.beside.size() < WATCHED) x.beside.putIfAbsent(new Beside(fire.immutable(), machine.immutable()), l.getGameTime());
    }
    private void besides(boolean late) {
        for (var it = beside.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            Beside b = e.getKey();
            if (!level.isLoaded(b.fire) || !FireWatch.present(level, b.machine) || !(level.getBlockState(b.fire).getBlock() instanceof BaseFireBlock)) { it.remove(); continue; }
            if (!late && level.getGameTime() - e.getValue() < SINGE * 20L) continue;
            Source s = Source.at(level, b.machine);
            if (s != null) s.light(false); // the controller can be in a third chunk, loaded later
        }
    }

    // ---- time

    private static void tick(LevelTickEvent.Post e) {
        if (LEVELS.isEmpty() || !(e.getLevel() instanceof ServerLevel l) || l.getGameTime() % 20 != 7 || !(peek(l) instanceof Leaks x)) return;
        if (x.all.isEmpty() && x.beside.isEmpty() && x.watch.empty()) return;
        x.second(l.getGameTime() % 40 == 7, false);
    }
    private void second(boolean look, boolean late) {
        watch.restore(level);
        if (!Config.firesOn()) beside.clear();
        else if (look && !beside.isEmpty()) besides(late);
        if (all.isEmpty()) return;
        for (Spill s : List.copyOf(all)) {
            double amount = s.amount;
            boolean stays = s.second();
            if (!stays || s.changed || amount != s.amount || s.burning()) setDirty();
            if (!stays) { all.remove(s); send(s, new Show(s.id, new CompoundTag())); }
            else if (s.changed) send(s, new Show(s.id, s.update(level.registryAccess())));
        }
    }
    private void send(Spill s, Show what) { PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(s.core), what); }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playToClient(Show.TYPE, Show.CODEC, (s, c) -> c.enqueueWork(() -> Shown.take(c.player().level(), s))));
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(Leaks::tick);
        bus.addListener(FireWatch::load);
        bus.addListener((LevelEvent.Load e) -> { if (e.getLevel() instanceof ServerLevel l && l.getDataStorage().get(factory(l), NAME) instanceof Leaks x) LEVELS.put(l, x); });
        bus.addListener((LevelEvent.Unload e) -> { if (e.getLevel() instanceof ServerLevel l) LEVELS.remove(l); });
        bus.addListener((ChunkWatchEvent.Sent e) -> {
            if (peek(e.getLevel()) instanceof Leaks x) for (Spill s : x.all) if (new ChunkPos(s.core).equals(e.getPos())) PacketDistributor.sendToPlayer(e.getPlayer(), new Show(s.id, s.write(e.getLevel().registryAccess(), true)));
        });
        bus.addListener(Leaks::patch);
        Shots.register(bus);
    }

    // ---- patching

    /** A steel plate on a hole closes it. */
    private static void patch(PlayerInteractEvent.RightClickBlock e) {
        if (!e.getItemStack().is(PATCH)) return;
        Vec3 at = e.getHitVec().getLocation();
        Level l = e.getLevel();
        if (l.isClientSide) { if (Shown.hole(at)) done(e); return; }
        if (!(peek(l) instanceof Leaks x) || !e.getEntity().mayBuild()) return;
        Spill s = null;
        Spill.Hole best = null;
        double nearest = 1.5 * 1.5;
        for (Spill spill : x.all) for (Spill.Hole h : spill.holes) {
            double d = h.at().distanceToSqr(at);
            if (d < nearest) { s = spill; best = h; nearest = d; }
        }
        if (best == null) return;
        done(e);
        if (s.burning() || Source.at(l, best.block()) instanceof Source o && o.fire().burning()) { e.getEntity().displayClientMessage(Component.translatable("tfmgpetro.leak.burning").withStyle(ChatFormatting.RED), true); return; }
        s.holes.remove(best);
        s.holesChanged();
        x.setDirty();
        e.getItemStack().consume(1, e.getEntity());
        l.playSound(null, e.getPos(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7F, 1.3F);
        e.getEntity().displayClientMessage((s.holes.isEmpty() ? Component.translatable("tfmgpetro.leak.patched_all") : Component.translatable("tfmgpetro.leak.patched", s.holes.size())).withStyle(ChatFormatting.GREEN), true);
    }
    private static void done(PlayerInteractEvent.RightClickBlock e) { e.setCanceled(true); e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide)); }

    // ---- tests

    /** Self-test only: so many seconds at once. */
    public static void testSeconds(ServerLevel l, int n) { for (int i = 0; i < n; i++) if (peek(l) instanceof Leaks x) x.second(true, false); }
    /** Self-test only: as if every fire beside a machine had burned long enough. */
    public static void testBeside(ServerLevel l) { if (peek(l) instanceof Leaks x) x.second(true, true); }
    @Nullable public static Spill testAt(ServerLevel l, Source of) { return peek(l) instanceof Leaks x ? x.find(of.room(), of.core()) : null; }
    public static int testCount(ServerLevel l) { return peek(l) instanceof Leaks x ? x.all.size() + x.beside.size() : 0; }
    public static void testClear(ServerLevel l) { if (peek(l) instanceof Leaks x) { x.all.forEach(s -> { if (s.burning()) s.putOut(); }); x.all.clear(); x.beside.clear(); } }
    public static List<Spill> testAll(ServerLevel l) { return peek(l) instanceof Leaks x ? List.copyOf(x.all) : List.of(); }
    public static Spill testRead(ServerLevel l, CompoundTag saved) { return factory(l).deserializer().apply(saved.copy(), l.registryAccess()).all.getFirst(); }
    /** Self-test only: what is saved comes back the same. */
    public static CompoundTag testSaved(ServerLevel l) {
        CompoundTag t = of(l).save(new CompoundTag(), l.registryAccess());
        return factory(l).deserializer().apply(t.copy(), l.registryAccess()).save(new CompoundTag(), l.registryAccess()).equals(t) ? t : new CompoundTag();
    }
}
