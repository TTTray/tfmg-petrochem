package dev.trey.tfmgpetro;

import net.neoforged.neoforge.common.ModConfigSpec;

/** What only you see. Every player has their own. */
public final class ClientConfig {
    public enum FlareGraphics { FULL, LOW }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    static { B.comment("How burning flares look on your screen.").push("flareVisuals"); }
    private static final ModConfigSpec.EnumValue<FlareGraphics> FLAMES = B
            .comment("FULL = modelled fire with a big glow. LOW = plain Minecraft fire without the glow,", "for computers without a graphics card.")
            .defineEnum("flameGraphics", FlareGraphics.FULL);
    static { B.pop(); }
    public static final ModConfigSpec SPEC = B.build();

    public static FlareGraphics flames() { return SPEC.isLoaded() ? FLAMES.get() : FlareGraphics.FULL; }

    public static void setFlames(FlareGraphics to) {
        FLAMES.set(to);
        FLAMES.save();
    }

    private ClientConfig() {}
}
