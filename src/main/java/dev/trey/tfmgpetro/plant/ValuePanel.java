package dev.trey.tfmgpetro.plant;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/** A window with one slider, for everything that has a single number to set. */
public final class ValuePanel {
    /** A block entity with such a number. */
    public interface Dial {
        int value();
        /** Has to cope with any number. */
        void dial(int value);
        int most();
        int step();
        Component title();
        /** What the slider says; one %s for the number. */
        String unit();
        Component status();
    }

    /** A block entity with several, one for each side for example. */
    public interface Parts { @javax.annotation.Nullable Dial part(int i); }

    /** @param open show the window; otherwise only the status of one already showing */
    public record View(BlockPos at, boolean open, int value, int most, int step, String unit, Component title, Component status, int part) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "value_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.at).writeBoolean(v.open);
            b.writeVarInt(v.value).writeVarInt(v.most).writeVarInt(v.step).writeUtf(v.unit);
            ComponentSerialization.STREAM_CODEC.encode(b, v.title);
            ComponentSerialization.STREAM_CODEC.encode(b, v.status);
            b.writeVarInt(v.part);
        }, b -> new View(b.readBlockPos(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(), ComponentSerialization.STREAM_CODEC.decode(b), ComponentSerialization.STREAM_CODEC.decode(b), b.readVarInt()));
        @Override public Type<View> type() { return TYPE; }
    }

    /** @param change false only asks for the status */
    public record Edit(BlockPos at, boolean change, int value, int part) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "value_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((b, e) -> b.writeBlockPos(e.at).writeBoolean(e.change).writeInt(e.value).writeInt(e.part), b -> new Edit(b.readBlockPos(), b.readBoolean(), b.readInt(), b.readInt()));
        @Override public Type<Edit> type() { return TYPE; }
    }

    /** The number for a handle that stands this far along, 0 to 1. */
    public static int snap(double along, int most, int step) { return (int) Math.clamp(Math.round(along * most / step) * step, 0, most); }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Edit.TYPE, Edit.CODEC, (e, c) -> c.enqueueWork(() -> edit(e, c)));
    }

    public static void open(Level level, BlockPos at, Player player) {
        open(level, at, player, 0);
    }

    public static void open(Level level, BlockPos at, Player player, int part) {
        if (player instanceof ServerPlayer p && dial(level, at, part) instanceof Dial d) PacketDistributor.sendToPlayer(p, view(at, d, true, part));
    }

    @javax.annotation.Nullable
    private static Dial dial(Level level, BlockPos at, int part) {
        var be = level.getBlockEntity(at);
        return be instanceof Parts p ? p.part(part) : be instanceof Dial d ? d : null;
    }

    private static View view(BlockPos at, Dial d, boolean open, int part) { return new View(at, open, d.value(), d.most(), d.step(), d.unit(), d.title(), d.status(), part); }

    private static void edit(Edit e, IPayloadContext c) {
        if (!(c.player() instanceof ServerPlayer p) || !p.level().isLoaded(e.at) || p.distanceToSqr(e.at.getCenter()) > 144) return;
        if (!(dial(p.level(), e.at, e.part) instanceof Dial d)) return;
        if (e.change && !p.isSpectator() && p.mayBuild() && p.level().mayInteract(p, e.at)) d.dial(e.value);
        PacketDistributor.sendToPlayer(p, view(e.at, d, false, e.part));
    }

    private ValuePanel() {}
}
