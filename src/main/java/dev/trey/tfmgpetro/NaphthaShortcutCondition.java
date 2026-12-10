package dev.trey.tfmgpetro;

import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * True when TFMG's naphtha -> ethylene/propylene vat shortcut is allowed. Our copy of
 * data/tfmg/recipe/vat/naphtha.json carries this condition, so the recipe only exists when
 * forceCrackingRoute is off.
 */
public final class NaphthaShortcutCondition implements ICondition {
    public static final NaphthaShortcutCondition INSTANCE = new NaphthaShortcutCondition();
    public static final MapCodec<NaphthaShortcutCondition> CODEC = MapCodec.unit(INSTANCE);

    private NaphthaShortcutCondition() {}

    @Override
    public boolean test(IContext context) {
        return !Config.forceCrackingRoute();
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
