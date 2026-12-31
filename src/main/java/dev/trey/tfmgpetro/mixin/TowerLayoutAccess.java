package dev.trey.tfmgpetro.mixin;

import dev.trey.tfmgpetro.unit.TowerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.BitSet;

/** Use the tower's placement and product ordering on an unplaced preview. */
@Mixin(value = TowerBlockEntity.class, remap = false)
public interface TowerLayoutAccess {
    @Accessor("rings") void tfmgpetro$rings(int rings);
    @Accessor("trays") BitSet tfmgpetro$trays();
    @Invoker("spot") int tfmgpetro$spot(int index, int count);
    @Invoker("nth") int tfmgpetro$nth(int index, int count);
}
