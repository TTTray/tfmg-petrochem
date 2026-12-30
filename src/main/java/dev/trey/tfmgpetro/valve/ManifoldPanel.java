package dev.trey.tfmgpetro.valve;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The window of a Manifold: all six sides at once, also those with a tank or a pipe on them. */
public final class ManifoldPanel {
    /** One side. @param color of its dot  @param what stands there, empty if nothing does  @param percent of what comes in, -1 for a side that leads nowhere */
    public record Row(int color, boolean in, int share, int percent, Component what) {}

    /** Rows in the order of {@link Direction#from3DDataValue}. @param open show the window; otherwise only news for one already showing */
    public record View(BlockPos at, boolean open, List<Row> rows) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "manifold_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeBlockPos(v.at).writeBoolean(v.open);
            for (Row r : v.rows) {
                b.writeInt(r.color).writeBoolean(r.in);
                b.writeVarInt(r.share).writeByte(r.percent);
                ComponentSerialization.STREAM_CODEC.encode(b, r.what);
            }
        }, b -> {
            BlockPos at = b.readBlockPos();
            boolean open = b.readBoolean();
            List<Row> l = new ArrayList<>();
            for (int i = 0; i < 6; i++) l.add(new Row(b.readInt(), b.readBoolean(), b.readVarInt(), b.readByte(), ComponentSerialization.STREAM_CODEC.decode(b)));
            return new View(at, open, l);
        });
        @Override public Type<View> type() { return TYPE; }
    }

    /** What an order is about. */
    public static final int ASK = 0, SHARE = 1, INLET = 2;

    /** @param value the share, or 1 for in and 0 for out */
    public record Edit(BlockPos at, int side, int what, int value) implements CustomPacketPayload {
        public static final Type<Edit> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "manifold_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((b, e) -> b.writeBlockPos(e.at).writeByte(e.side).writeByte(e.what).writeInt(e.value), b -> new Edit(b.readBlockPos(), b.readByte(), b.readByte(), b.readInt()));
        @Override public Type<Edit> type() { return TYPE; }
    }

    /** Set by the client. */
    public static Consumer<View> show = v -> {};

    static void register(PayloadRegistrar r) {
        r.playToClient(View.TYPE, View.CODEC, (v, c) -> c.enqueueWork(() -> show.accept(v)));
        r.playToServer(Edit.TYPE, Edit.CODEC, (e, c) -> c.enqueueWork(() -> { if (c.player() instanceof ServerPlayer p && edit(p, e) instanceof View v) PacketDistributor.sendToPlayer(p, v); }));
    }

    public static void open(Level level, BlockPos at, Player player) {
        if (player instanceof ServerPlayer p && level.getBlockEntity(at) instanceof ManifoldBlockEntity m) PacketDistributor.sendToPlayer(p, view(m, true));
    }

    static View view(ManifoldBlockEntity m, boolean open) {
        List<Row> l = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Direction d = Direction.from3DDataValue(i);
            Component what = m.leads(d);
            l.add(new Row(m.dot(d), ManifoldBlock.inlet(m.getBlockState(), d), m.share(i), m.percent(d), what == null ? Component.empty() : what));
        }
        return new View(m.getBlockPos(), open, l);
    }

    /** Whatever a client may send. @return how it stands now, null for nobody who may know */
    @javax.annotation.Nullable
    static View edit(ServerPlayer p, Edit e) {
        if (e.side < 0 || e.side > 5 || !p.level().isLoaded(e.at) || p.distanceToSqr(e.at.getCenter()) > 144 || !(p.level().getBlockEntity(e.at) instanceof ManifoldBlockEntity m)) return null;
        if (e.what != ASK && !p.isSpectator() && p.mayBuild() && p.level().mayInteract(p, e.at)) {
            if (e.what == SHARE) m.share(e.side, e.value);
            else if (e.what == INLET) ManifoldBlock.inlet(p.level(), e.at, Direction.from3DDataValue(e.side), e.value != 0);
        }
        return view(m, false);
    }

    private ManifoldPanel() {}
}
