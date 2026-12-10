package dev.trey.tfmgpetro;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/** A sealed gas canister: holds 1000 mB of a gas for spouts, tanks and item drains, but never places in the world. */
public class GasBucketItem extends BucketItem {
    public GasBucketItem(Fluid gas, Properties properties) {
        super(gas, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }
}
