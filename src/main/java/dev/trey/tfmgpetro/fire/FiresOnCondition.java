package dev.trey.tfmgpetro.fire;

import com.mojang.serialization.MapCodec;
import dev.trey.tfmgpetro.Config;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Nobody needs a fire brigade where nothing burns: its recipes are only there while fires are switched on. */
public final class FiresOnCondition implements ICondition {
    public static final MapCodec<FiresOnCondition> CODEC = MapCodec.unit(new FiresOnCondition());
    private FiresOnCondition() {}
    @Override public boolean test(IContext context) { return Config.firesOn(); }
    @Override public MapCodec<? extends ICondition> codec() { return CODEC; }
}
