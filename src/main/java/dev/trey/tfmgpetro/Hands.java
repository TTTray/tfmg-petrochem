package dev.trey.tfmgpetro;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.InteractionHand;

/** Who gets a click on a machine: the window of the machine, or what is in the hand. */
public final class Hands {
    private static final ClassValue<Boolean> USABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            try {
                return c.getMethod("useOn", UseOnContext.class).getDeclaringClass() != Item.class || c.getMethod("use", Level.class, Player.class, InteractionHand.class).getDeclaringClass() != Item.class;
            } catch (ReflectiveOperationException | LinkageError e) {
                return true;
            }
        }
    };

    /** A pipe, a cable, a wrench, a bucket: something that wants the click for itself. A sword or an ingot does not. */
    public static boolean busy(Player p) {
        ItemStack s = p.getMainHandItem();
        return !s.isEmpty() && !(s.getItem() instanceof TieredItem) && USABLE.get(s.getItem().getClass());
    }

    private Hands() {}
}
