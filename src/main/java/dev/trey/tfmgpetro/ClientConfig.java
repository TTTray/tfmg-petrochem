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
    private static final ModConfigSpec.IntValue SMOKE = B
            .comment("How much smoke comes out of furnace stacks. 0 = none, 2 = normal, 5 = very thick.", "You can also type /petro smoke 0 to 5 in the game.")
            .defineInRange("smokeAmount", 2, 0, 5); // a new name, so the old file's 1 does not keep it thin
    static { B.pop(); B.comment("How much of towers and machines is drawn. All of it is only on your screen.").push("detail"); }
    private static final ModConfigSpec.BooleanValue HIDE = B
            .comment("Leave out the inside of a tower while nobody can see it: no window, the door shut and you outside.")
            .define("hideClosedInsides", true);
    private static final ModConfigSpec.IntValue FAR = B
            .comment("From this many blocks away towers and machines are drawn without their bolts and small edges. 0 = never.")
            .defineInRange("simplerFromBlocks", 64, 0, 512);
    private static final ModConfigSpec.BooleanValue LOW = B
            .comment("Towers and machines without bolts and small edges, also close by. For computers without a graphics card.")
            .define("lowDetail", false);
    private static final ModConfigSpec.BooleanValue SHAFT_SPOTS = B
            .comment("Outline free shaft connections while holding a rotating part.")
            .define("showShaftSpots", false);
    public static boolean showShaftSpots() { return SPEC.isLoaded() && SHAFT_SPOTS.get(); }
    private static final ModConfigSpec.BooleanValue GOGGLES = B
            .comment("Goggles always tell everything about a machine. Off = what it does or lacks right now, and the rest while you sneak.")
            .define("fullGoggles", false);
    static { B.pop(); }
    public static final ModConfigSpec SPEC = B.build();

    public static FlareGraphics flames() { return SPEC.isLoaded() ? FLAMES.get() : FlareGraphics.FULL; }

    public static int smoke() { return SPEC.isLoaded() ? SMOKE.get() : 2; }
    public static void setSmoke(int to) {
        SMOKE.set(to);
        SMOKE.save();
    }
    /** Puffs a tick from one stack at most, at this setting. */
    public static int smokeMost(int amount) { return amount >= 4 ? 12 : amount == 3 ? 6 : 4; }
    /** Puffs a tick from one stack: fewer from 48 blocks away and on weak computers. */
    public static double smokePerTick(int amount, double distanceSqr, boolean low) {
        return new double[]{0, 0.4, 0.8, 1.6, 3, 5}[Math.max(0, Math.min(5, amount))] * (distanceSqr > 48 * 48 ? 0.35 : 1) * (low ? 0.35 : 1);
    }

    public static boolean hideInsides() { return !SPEC.isLoaded() || HIDE.get(); }
    public static int simplerFrom() { return SPEC.isLoaded() ? FAR.get() : 64; }
    public static boolean fullGoggles() { return SPEC.isLoaded() && GOGGLES.get(); }
    public static boolean lowDetail() { return SPEC.isLoaded() && LOW.get(); }
    /** Pictures and measuring only. */
    public static void detail(boolean hide, int far, boolean low) { HIDE.set(hide); FAR.set(far); LOW.set(low); SPEC.save(); }

    public static void setFlames(FlareGraphics to) {
        FLAMES.set(to);
        FLAMES.save();
    }

    private ClientConfig() {}
}
