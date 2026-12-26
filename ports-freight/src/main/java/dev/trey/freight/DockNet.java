package dev.trey.freight;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Objects;
import java.util.function.Consumer;

/** The window of a dock and the one for admins. The server says what is in it, about once a second while it is open. */
public final class DockNet {
    /** @param at null: the window for admins */
    public record View(BlockPos at, boolean admin, boolean open, CompoundTag data) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Freight.id("view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> b.writeBlockPos(v.at).writeBoolean(v.admin).writeBoolean(v.open).writeNbt(v.data),
                b -> new View(b.readBlockPos(), b.readBoolean(), b.readBoolean(), Objects.requireNonNullElseGet(b.readNbt(), CompoundTag::new)));
        @Override public Type<View> type() { return TYPE; }
    }

    public record Act(BlockPos at, boolean admin, String tab, String verb, int n, String s) implements CustomPacketPayload {
        public static final Type<Act> TYPE = new Type<>(Freight.id("act"));
        static final StreamCodec<RegistryFriendlyByteBuf, Act> CODEC = StreamCodec.of((b, a) -> b.writeBlockPos(a.at).writeBoolean(a.admin).writeUtf(a.tab, 8).writeUtf(a.verb, 24).writeInt(a.n).writeUtf(a.s, 200),
                b -> new Act(b.readBlockPos(), b.readBoolean(), b.readUtf(8), b.readUtf(24), b.readInt(), b.readUtf(200)));
        @Override public Type<Act> type() { return TYPE; }
    }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Act.TYPE, Act.CODEC, (a, c) -> c.enqueueWork(() -> act(a, c)));
    }

    static void open(ServerPlayer p, BlockPos at) { if (p.level().getBlockEntity(at) instanceof DockBlockEntity d) PacketDistributor.sendToPlayer(p, new View(at, false, true, d.view(p, "SELL"))); }
    static void admin(ServerPlayer p) { PacketDistributor.sendToPlayer(p, new View(BlockPos.ZERO, true, true, Admin.view("RULES"))); }

    private static void act(Act a, IPayloadContext c) {
        if (!(c.player() instanceof ServerPlayer p)) return;
        if (a.admin) {
            if (!p.hasPermissions(2)) return;
            Admin.act(p, a.verb, a.s);
            PacketDistributor.sendToPlayer(p, new View(a.at, true, false, Admin.view(a.tab)));
            return;
        }
        if (!p.level().isLoaded(a.at) || p.distanceToSqr(a.at.getCenter()) > 144 || !(p.level().getBlockEntity(a.at) instanceof DockBlockEntity d)) return;
        if (!a.verb.equals("poll") && !p.isSpectator()) d.act(p, a.verb, a.n, a.s);
        PacketDistributor.sendToPlayer(p, new View(a.at, false, false, d.view(p, a.tab)));
    }

    private DockNet() {}
}
