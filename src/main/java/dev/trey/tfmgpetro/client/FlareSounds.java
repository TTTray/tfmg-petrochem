package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** One roar per flare in earshot, following its size and your distance. Played by the client, so it costs no packets. */
final class FlareSounds {
    static final SoundEvent ROAR = event("flare.roar"), IGNITE = event("flare.ignite");
    private static final int MOST = 6;
    private static final Map<BlockPos, Roar> PLAYING = new HashMap<>();

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, name));
    }

    /** @param burn 0 to 1  @return how loud it is where the player stands, before the volume settings */
    static float loudness(double distance, float burn) {
        if (burn <= 0.01F) return 0;
        double reach = Config.flareSoundDistance() * (0.3 + 0.7 * burn);
        double near = Mth.clamp(1 - distance / reach, 0, 1);
        return (float) (near * near) * (0.35F + 0.65F * burn);
    }

    static float pitch(float burn) { return 1.35F - 0.5F * burn; }

    static void tick(Map<BlockPos, ? extends Supplier<Float>> flames) {
        Minecraft mc = Minecraft.getInstance();
        PLAYING.values().removeIf(r -> r.isStopped());
        if (mc.player == null || !Config.flareSound()) return;
        for (var e : flames.entrySet()) {
            if (PLAYING.size() >= MOST || PLAYING.containsKey(e.getKey())) continue;
            if (loudness(Math.sqrt(e.getKey().distToCenterSqr(ear())), e.getValue().get()) <= 0.002F) continue;
            Roar roar = new Roar(e.getKey(), e.getValue());
            PLAYING.put(e.getKey(), roar);
            mc.getSoundManager().play(roar);
        }
    }

    static void ignite(BlockPos pos, float target, boolean wide) {
        Minecraft mc = Minecraft.getInstance();
        // Not for flares that were already burning when you joined.
        if (mc.player == null || mc.player.tickCount < 60 || !Config.flareSound()) return;
        float volume = loudness(Math.sqrt(pos.distToCenterSqr(ear())), Math.max(0.5F, target)) * Config.flareIgniteVolume() * (wide ? 1 : 0.4F);
        if (volume <= 0.002F) return;
        mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(IGNITE.getLocation(), SoundSource.BLOCKS, volume, (wide ? 1.05F : 1.35F) - 0.2F * target,
                RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, false));
    }

    private static Vec3 ear() { return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(); }

    private static final class Roar extends AbstractTickableSoundInstance {
        private final BlockPos pos;
        private final Supplier<Float> burn;
        private int silent;

        Roar(BlockPos pos, Supplier<Float> burn) {
            super(ROAR, SoundSource.BLOCKS, RandomSource.create());
            this.pos = pos;
            this.burn = burn;
            looping = true;
            delay = 0;
            attenuation = Attenuation.NONE; // distance is worked out above: vanilla stops at 16 blocks per unit of volume
            x = pos.getX() + 0.5;
            y = pos.getY() + 4;
            z = pos.getZ() + 0.5;
            volume = 0.001F;
            tick();
        }

        @Override
        public void tick() {
            float now = burn.get();
            float target = Config.flareSound() ? loudness(Math.sqrt(pos.distToCenterSqr(ear())), now) * Config.flareRoarVolume() : 0;
            volume += (target - volume) * 0.2F;
            pitch = pitch(now);
            silent = target <= 0.002F ? silent + 1 : 0;
            if (silent > 40 || Minecraft.getInstance().level == null) stop();
        }

        @Override public boolean canStartSilent() { return true; }
    }

    private FlareSounds() {}
}
