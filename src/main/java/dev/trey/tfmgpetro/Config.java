package dev.trey.tfmgpetro;

import net.neoforged.neoforge.common.ModConfigSpec;

/** COMMON config: loaded during mod loading, so it is ready before datapacks (and recipe conditions) load. */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue FORCE_CRACKING_ROUTE = B
            .comment("Removes TFMG's shortcut recipe that turns naphtha straight into ethylene + propylene in a",
                    "heated vat. With this on, ethylene and propylene only come from cracking feeds into charge gas",
                    "and fractionating it in a distillation tower. Takes effect on /reload or world load.")
            .define("forceCrackingRoute", true);

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}

    /** Safe to call before the config file is read: falls back to the default. */
    public static boolean forceCrackingRoute() {
        try {
            return FORCE_CRACKING_ROUTE.get();
        } catch (IllegalStateException notLoadedYet) {
            return FORCE_CRACKING_ROUTE.getDefault();
        }
    }
}
