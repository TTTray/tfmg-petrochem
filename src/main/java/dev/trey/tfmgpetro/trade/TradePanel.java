package dev.trey.tfmgpetro.trade;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/** The window of the metering valve. */
public final class TradePanel {
    public record View(BlockPos at, boolean open, CompoundTag data) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "trade_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> b.writeBlockPos(v.at).writeBoolean(v.open).writeNbt(v.data),
                b -> new View(b.readBlockPos(), b.readBoolean(), java.util.Objects.requireNonNullElseGet(b.readNbt(), CompoundTag::new)));
        @Override public Type<View> type() { return TYPE; }
    }

    /** @param deal the offer the window showed */
    public record Act(BlockPos at, String verb, int n, int deal) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "trade_act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, a) -> b.writeBlockPos(a.at).writeUtf(a.verb, 16).writeInt(a.n).writeInt(a.deal), b -> new Act(b.readBlockPos(), b.readUtf(16), b.readInt(), b.readInt()));
        @Override public Type<Act> type() { return TYPE; }
    }

    /** What has this window. */
    public interface Window {
        CompoundTag view(ServerPlayer p);
        void act(ServerPlayer p, String verb, int n, int deal);
    }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Act.TYPE, Act.CODEC, (a, c) -> c.enqueueWork(() -> act(a, c)));
    }

    public static void open(ServerPlayer p, BlockPos at) { if (p.level().getBlockEntity(at) instanceof Window t) PacketDistributor.sendToPlayer(p, new View(at, true, t.view(p))); }

    private static void act(Act a, IPayloadContext c) {
        if (!(c.player() instanceof ServerPlayer p) || !p.level().isLoaded(a.at) || p.distanceToSqr(a.at.getCenter()) > 144 || !(p.level().getBlockEntity(a.at) instanceof Window t)) return;
        if (!a.verb.equals("poll") && !p.isSpectator()) t.act(p, a.verb, a.n, a.deal);
        PacketDistributor.sendToPlayer(p, new View(a.at, false, t.view(p)));
    }

    private TradePanel() {}
}
