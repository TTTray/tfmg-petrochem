package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.Config;

import javax.annotation.Nullable;

/**
 * What the machines of the gas field and the gas plant need besides their feed.
 * @param rate mB of feed per tick  @param fills what it is filled with once, null for nothing  @param fill how much of it
 * @param used mB of the filling it uses up for every bucket of feed  @param helper what goes in at the back, @param ratio how much of it for one of feed
 * @param back what comes back for it, null if it leaves with the product  @param stress SU per RPM; 0 needs no rotation
 */
public record Gear(int rate, @Nullable String fills, int fill, int used, @Nullable String helper, double ratio, @Nullable String back, double stress) {
    /** null for the older units, which have rules of their own */
    @Nullable
    public static Gear of(UnitKind k) {
        return switch (k) {
            case SEPARATOR -> new Gear(Config.gasRate() * 2, null, 0, 0, null, 0, null, 0);
            case AMINE -> new Gear(Config.gasRate(), "amine_solution", 4000, 0, "steam", 0.05, null, 0);
            case GLYCOL -> new Gear(Config.gasRate(), "ethylene_glycol", 4000, 0, "steam", 0.03, null, 0);
            case EXPANDER -> new Gear(Config.gasRate(), null, 0, 0, null, 0, null, 0);
            case COLDBOX -> new Gear(Config.lngRate(), "mixed_refrigerant", 8000, 0, "chilled_coolant", 1, "tfmg:cooling_fluid", Config.lngStress());
            case VAPORIZER -> new Gear(Math.max(1, Config.lngRate() / 5), null, 0, 0, "minecraft:water", 5, "minecraft:water", 0);
            case BLENDER -> new Gear(200, "ethylene_glycol", 4000, 5, null, 0, null, 16);
            case FRACPUMP -> new Gear(Config.fracPumpRate(), null, 0, 0, null, 0, null, Config.fracPumpStress());
            case TREATMENT -> new Gear(100, null, 0, 0, null, 0, null, 16);
            default -> null;
        };
    }
}
