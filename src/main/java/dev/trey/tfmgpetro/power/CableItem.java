package dev.trey.tfmgpetro.power;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

/** Click one pole or pylon, then the next: see {@link Strung}. Sneak and click to let go of the wire. */
public class CableItem extends Item {
    public CableItem(Properties p) { super(p); }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        BlockState s = c.getLevel().getBlockState(c.getClickedPos());
        if (!(s.getBlock() instanceof Strung k) || c.getPlayer() == null || !c.getPlayer().mayBuild()) return InteractionResult.PASS;
        BlockPos foot = k.footOf(s, c.getClickedPos());
        boolean ends = c.getPlayer().isSecondaryUseActive();
        if (c.getLevel() instanceof ServerLevel l) Strung.click(l, foot, k, c.getPlayer(), ends); else Strung.mine(c.getLevel(), foot, k, c.getPlayer(), ends);
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }
}
