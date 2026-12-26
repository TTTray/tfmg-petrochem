package dev.trey.tfmgpetro.well;

import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/** Thumps on the ground and shows what lies below, as a map. */
public final class ScannerItem extends Item {
    /** Cells of the map to every side of the middle, and blocks between them. */
    public static final int HALF = 16, STEP = 16, SIDE = 2 * HALF + 1;

    public record Map(BlockPos at, int[] cells) implements CustomPacketPayload {
        public static final Type<Map> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "seismic_map"));
        static final StreamCodec<RegistryFriendlyByteBuf, Map> CODEC = StreamCodec.of((b, m) -> b.writeBlockPos(m.at).writeVarIntArray(m.cells), b -> new Map(b.readBlockPos(), b.readVarIntArray(SIDE * SIDE)));
        @Override public Type<Map> type() { return TYPE; }
    }

    /** Set by the client. */
    public static Consumer<Map> show = m -> {};

    public ScannerItem(Properties p) { super(p); }

    static void register(PayloadRegistrar r) { r.playToClient(Map.TYPE, Map.CODEC, (m, c) -> c.enqueueWork(() -> show.accept(m))); }

    static Map scan(ServerLevel l, BlockPos p) {
        int[] c = new int[SIDE * SIDE];
        for (int z = 0; z < SIDE; z++) for (int x = 0; x < SIDE; x++) c[z * SIDE + x] = Field.at(l, p.getX() + (x - HALF) * STEP, p.getZ() + (z - HALF) * STEP).pack();
        return new Map(p, c);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(s);
        if (level.dimension() != Level.OVERWORLD) { p.displayClientMessage(Component.translatable("tfmgpetro.well.nothing_here"), true); return InteractionResultHolder.fail(s); }
        level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F, 0.5F);
        p.getCooldowns().addCooldown(this, 60);
        PacketDistributor.sendToPlayer(p, scan(p.serverLevel(), p.blockPosition()));
        return InteractionResultHolder.success(s);
    }

    /** For the window. */
    public static int oil(int cell) { return Field.unpack(cell).oil(); }
    public static int gas(int cell) { return Field.unpack(cell).gas(); }
    public static boolean tight(int cell) { return Field.unpack(cell).tight(); }
}
