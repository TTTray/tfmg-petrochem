package dev.trey.tfmgpetro;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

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

    /**
     * The server throws a click away that lands more than one block from the middle of the block it is meant for. Wide
     * flares and the screen of a desk are larger than that, so such a click is moved to the closest place that counts.
     */
    public static BlockHitResult reach(BlockHitResult h) {
        Vec3 m = h.getBlockPos().getCenter(), v = h.getLocation(), to = new Vec3(Math.clamp(v.x, m.x - 1, m.x + 1), Math.clamp(v.y, m.y - 1, m.y + 1), Math.clamp(v.z, m.z - 1, m.z + 1));
        return to.equals(v) ? h : new BlockHitResult(to, h.getDirection(), h.getBlockPos(), h.isInside());
    }

    private Hands() {}
}
