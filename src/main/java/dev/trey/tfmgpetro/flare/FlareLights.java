package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Which flares burn, per dimension. Kept apart from the blocks and saved, because the point is to see a flare whose chunk
 * is nowhere near loaded. A far flare keeps looking the way it did when its chunk was last loaded.
 */
public final class FlareLights extends SavedData {
    /** @param power 1 to 15, plus 16 for a wide cap */
    public record Light(BlockPos pos, byte power) {
        static final StreamCodec<ByteBuf, Light> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Light::pos, ByteBufCodecs.BYTE, Light::power, Light::new);
        public int intensity() { return power & 15; }
        public boolean wide() { return (power & 16) != 0; }
    }

    public record Update(List<Light> lights) implements CustomPacketPayload {
        public static final Type<Update> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "flares"));
        public static final StreamCodec<ByteBuf, Update> CODEC = Light.CODEC.apply(ByteBufCodecs.list()).map(Update::new, Update::lights);
        @Override public Type<Update> type() { return TYPE; }
    }

    private static final int CHECK_TICKS = 20;
    private final Map<BlockPos, Byte> lit = new HashMap<>();
    /** What each player was last told, so a steady flare sends nothing. */
    private final Map<UUID, List<Light>> told = new HashMap<>();

    public static FlareLights of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(FlareLights::new, FlareLights::load), "tfmgpetro_flares");
    }

    public void set(BlockPos pos, int intensity, boolean wide) {
        if (intensity <= 0 ? lit.remove(pos) != null : !Byte.valueOf(power(intensity, wide)).equals(lit.put(pos.immutable(), power(intensity, wide)))) setDirty();
    }

    private static byte power(int intensity, boolean wide) { return (byte) (intensity | (wide ? 16 : 0)); }

    public int count() { return lit.size(); }

    void tick(ServerLevel level) {
        if (level.getGameTime() % CHECK_TICKS != 0 || lit.isEmpty() && told.isEmpty()) return;
        double range = Config.flareVisibleDistance();
        told.keySet().removeIf(id -> !(level.getPlayerByUUID(id) instanceof ServerPlayer));
        for (ServerPlayer player : level.players()) {
            List<Light> now = new ArrayList<>();
            for (var e : lit.entrySet()) if (e.getKey().distToCenterSqr(player.position()) <= range * range) now.add(new Light(e.getKey(), e.getValue()));
            if (now.equals(told.getOrDefault(player.getUUID(), List.of()))) continue;
            if (now.isEmpty()) told.remove(player.getUUID()); else told.put(player.getUUID(), now);
            PacketDistributor.sendToPlayer(player, new Update(now));
        }
    }

    /** Clients forget everything when they change dimension or log in. */
    void forget(ServerPlayer player) { told.remove(player.getUUID()); }

    private static FlareLights load(CompoundTag tag, HolderLookup.Provider registries) {
        FlareLights f = new FlareLights();
        for (Tag t : tag.getList("Lit", Tag.TAG_COMPOUND)) f.lit.put(BlockPos.of(((CompoundTag) t).getLong("Pos")), ((CompoundTag) t).getByte("Power"));
        return f;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        lit.forEach((pos, power) -> {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", pos.asLong());
            t.putByte("Power", power);
            list.add(t);
        });
        tag.put("Lit", list);
        return tag;
    }
}
