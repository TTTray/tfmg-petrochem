package dev.trey.tfmgpetro.motor;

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

/** The settings window of a motor, both ends of the wire. */
public final class MotorPanel {
    /** @param open show the window; otherwise only the status of one already showing */
    public record View(BlockPos at, boolean open, int speed, boolean on, int energy, int buffer, int rated, boolean kit, Component status, int volts, Component runsOn) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "motor_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.at).writeBoolean(v.open);
            b.writeVarInt(v.speed + 256).writeBoolean(v.on);
            b.writeVarInt(v.energy).writeVarInt(v.buffer).writeVarInt(v.rated).writeBoolean(v.kit);
            ComponentSerialization.STREAM_CODEC.encode(b, v.status);
            b.writeVarInt(v.volts + 1);
            ComponentSerialization.STREAM_CODEC.encode(b, v.runsOn);
        }, b -> new View(b.readBlockPos(), b.readBoolean(), b.readVarInt() - 256, b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), ComponentSerialization.STREAM_CODEC.decode(b), b.readVarInt() - 1, ComponentSerialization.STREAM_CODEC.decode(b)));
        @Override public Type<View> type() { return TYPE; }
    }

    /** @param change false only asks for the status  @param rated volts it is set to from now on */
    public record Edit(BlockPos at, boolean change, int speed, boolean on, int rated) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "motor_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((b, e) -> {
            b.writeBlockPos(e.at).writeBoolean(e.change);
            b.writeVarInt(e.speed + 256).writeBoolean(e.on).writeVarInt(e.rated);
        }, b -> new Edit(b.readBlockPos(), b.readBoolean(), b.readVarInt() - 256, b.readBoolean(), b.readVarInt()));
        @Override public Type<Edit> type() { return TYPE; }
    }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Edit.TYPE, Edit.CODEC, (e, c) -> c.enqueueWork(() -> edit(e, c)));
    }

    public static void open(Level level, BlockPos core, Player player) {
        if (player instanceof ServerPlayer p && level.getBlockEntity(core) instanceof MotorBlockEntity m) PacketDistributor.sendToPlayer(p, view(m, true));
    }

    private static View view(MotorBlockEntity m, boolean open) { return new View(m.getBlockPos(), open, m.target(), m.on(), m.energy(), m.kind.buffer(), m.rated(), m.kit(), m.advice() instanceof Component c ? m.status().copy().append(". ").append(c) : m.status(), Math.max(-1, m.measured()), m.runsOn()); }

    private static void edit(Edit e, IPayloadContext c) {
        if (!(c.player() instanceof ServerPlayer p) || !p.level().isLoaded(e.at) || p.distanceToSqr(e.at.getCenter()) > 144) return;
        if (!(p.level().getBlockEntity(e.at) instanceof MotorBlockEntity m)) return;
        if (e.change && !p.isSpectator() && p.mayBuild() && p.level().mayInteract(p, e.at)) {
            if (e.rated > 0) m.rate(e.rated); // 0 unless a volts button was pressed
            m.set(e.speed, e.on);
        }
        PacketDistributor.sendToPlayer(p, view(m, false));
    }

    private MotorPanel() {}
}
