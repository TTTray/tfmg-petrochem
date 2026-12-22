package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.ChatFormatting;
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

/** The settings window of a flare, both ends of the wire. */
public final class FlarePanel {
    /** @param start tank percentage  @param limit mB per tick  @param size percent  @param redstone 0 ignore, 1 only with a signal, 2 only without */
    public record Settings(int start, int limit, int size, int redstone) {
        static Settings read(RegistryFriendlyByteBuf b) { return new Settings(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()); }
        void write(RegistryFriendlyByteBuf b) { b.writeVarInt(start).writeVarInt(limit).writeVarInt(size).writeVarInt(redstone); }
    }

    /** @param open show the window; otherwise only the status of one already showing */
    public record View(BlockPos cap, boolean open, int most, int largest, Settings settings, Component status) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "flare_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.cap).writeBoolean(v.open);
            b.writeVarInt(v.most).writeVarInt(v.largest);
            v.settings.write(b);
            ComponentSerialization.STREAM_CODEC.encode(b, v.status);
        }, b -> new View(b.readBlockPos(), b.readBoolean(), b.readVarInt(), b.readVarInt(), Settings.read(b), ComponentSerialization.STREAM_CODEC.decode(b)));
        @Override public Type<View> type() { return TYPE; }
    }

    /** @param change false only asks for the status */
    public record Edit(BlockPos cap, boolean change, Settings settings) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "flare_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((b, e) -> {
            b.writeBlockPos(e.cap).writeBoolean(e.change);
            e.settings.write(b);
        }, b -> new Edit(b.readBlockPos(), b.readBoolean(), Settings.read(b)));
        @Override public Type<Edit> type() { return TYPE; }
    }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Edit.TYPE, Edit.CODEC, (e, c) -> c.enqueueWork(() -> edit(e, c)));
    }

    /** From any piece of the stack. */
    static void open(Level level, BlockPos piece, Player player) {
        if (!(player instanceof ServerPlayer p)) return;
        FlareCapBlockEntity cap = FlareAccess.find(level, piece);
        if (cap == null) p.displayClientMessage(Component.translatable("tfmgpetro.flare.no_cap").withStyle(ChatFormatting.YELLOW), true);
        else PacketDistributor.sendToPlayer(p, cap.view(true));
    }

    private static void edit(Edit e, IPayloadContext c) {
        if (!(c.player() instanceof ServerPlayer p) || !p.level().isLoaded(e.cap)) return;
        // You may stand at the foot of a tall stack, but not somewhere else.
        double dx = p.getX() - e.cap.getX() - 0.5, dz = p.getZ() - e.cap.getZ() - 0.5;
        if (dx * dx + dz * dz > 256 || Math.abs(p.getY() - e.cap.getY()) > FlareCapBlockEntity.MAX_STACK + 16) return;
        if (!(p.level().getBlockEntity(e.cap) instanceof FlareCapBlockEntity cap)) return;
        if (e.change && !p.isSpectator() && p.mayBuild() && p.level().mayInteract(p, e.cap)) cap.apply(e.settings);
        PacketDistributor.sendToPlayer(p, cap.view(false));
    }

    private FlarePanel() {}
}
