package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;

import java.io.IOException;
import java.io.InputStream;

/**
 * Makes the dye layers from TFMG's own steel tank textures while the game loads: grey, brightened copies split into
 * panels and trim. Nothing of TFMG's art is shipped in this mod, and resource packs that change the tank are followed.
 */
final class DyeableTankSprites implements SpriteSource {
    static final MapCodec<DyeableTankSprites> CODEC = MapCodec.unit(DyeableTankSprites::new);
    static SpriteSourceType type;
    static final String[] SHEETS = {"steel_fluid_tank_connected", "steel_fluid_tank_top_connected"};
    /** The third one is the ladder: all panel, no trim. */
    private static final String[] ALL = {SHEETS[0], SHEETS[1], "ladder_steel"};

    static ResourceLocation id(String sheet, boolean trim) {
        return ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "block/large_tank/" + sheet + (trim ? "_trim" : "_panel"));
    }

    @Override
    public void run(ResourceManager resources, Output output) {
        for (int i = 0; i < ALL.length; i++) {
            String sheet = ALL[i];
            int kind = i;
            Resource source = resources.getResource(ResourceLocation.fromNamespaceAndPath("tfmg", "textures/block/" + sheet + ".png")).orElse(null);
            if (source == null) {
                TfmgPetro.LOG.warn("TFMG texture {} not found, large tanks cannot show dyes", sheet);
                continue;
            }
            for (boolean trim : new boolean[]{false, true}) {
                ResourceLocation id = id(sheet, trim);
                if (kind == 2 && trim) continue;
                output.add(id, loader -> make(id, source, kind, trim));
            }
        }
    }

    private static SpriteContents make(ResourceLocation id, Resource source, int kind, boolean trim) {
        try (InputStream in = source.open(); NativeImage from = NativeImage.read(in)) {
            int w = from.getWidth(), h = from.getHeight(), tile = w / 4;
            NativeImage to = new NativeImage(w, h, true);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int c = from.getPixelRGBA(x, y);
                if ((c >>> 24) < 128 || kind < 2 && isTrim(x / tile, y / tile, x % tile * 16 / tile, y % tile * 16 / tile, kind == 1) != trim) continue;
                float light = (0.3F * (c & 255) + 0.59F * (c >> 8 & 255) + 0.11F * (c >> 16 & 255)) / 150F;
                int v = Math.min(255, (int) (255 * Math.pow(light, 0.75)));
                to.setPixelRGBA(x, y, 0xFF000000 | v << 16 | v << 8 | v);
            }
            return new SpriteContents(id, new FrameSize(w, h), to, ResourceMetadata.EMPTY);
        } catch (IOException e) {
            TfmgPetro.LOG.error("Could not make {}", id, e);
            return null;
        }
    }

    /** The sheet has the lone column first, then left, middle, right; the rows are top, middle, bottom, lone. */
    private static boolean isTrim(int col, int row, int x, int y, boolean top) {
        boolean left = col < 2, right = col == 0 || col == 3, up = row == 0 || row == 3, down = row >= 2;
        if (top) return left && x < 3 || right && x > 12 || up && y < 3 || down && y > 12;
        return left && x < 3 || right && x > 12 || up && y < (row == 3 ? 3 : 7) || down && y > (row == 3 ? 11 : 8);
    }

    @Override
    public SpriteSourceType type() { return type; }
}
