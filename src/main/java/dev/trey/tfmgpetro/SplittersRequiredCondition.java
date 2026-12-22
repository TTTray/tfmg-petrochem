package dev.trey.tfmgpetro;

import com.mojang.serialization.MapCodec;
import net.neoforged.neoforge.common.conditions.ICondition;

/** True when charge gas only separates into mixed C2 and C3 cuts, which then need their own splitter towers. */
public final class SplittersRequiredCondition implements ICondition {
    public static final SplittersRequiredCondition INSTANCE = new SplittersRequiredCondition();
    public static final MapCodec<SplittersRequiredCondition> CODEC = MapCodec.unit(INSTANCE);

    private SplittersRequiredCondition() {}

    @Override
    public boolean test(IContext context) {
        return Config.requireSplitters();
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
