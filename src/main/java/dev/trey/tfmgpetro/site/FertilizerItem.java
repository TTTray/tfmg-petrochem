package dev.trey.tfmgpetro.site;

import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.NyliumBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Bone meal for a whole field: everything that grows in five by five blocks. */
public class FertilizerItem extends Item {
    public static final int REACH = 2;

    public FertilizerItem(Properties p) { super(p); }

    /** @return how many plants it helped */
    public static int spread(ServerLevel level, BlockPos at) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-REACH, -1, -REACH), at.offset(REACH, 1, REACH))) if (grow(level, p, false)) n++;
        // Straight onto grass it is plain bone meal.
        return n > 0 ? n : grow(level, at, true) || grow(level, at.below(), true) ? 1 : 0;
    }

    private static boolean grow(ServerLevel level, BlockPos p, boolean ground) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof BonemealableBlock b) || !ground && (s.getBlock() instanceof GrassBlock || s.getBlock() instanceof NyliumBlock) || !b.isValidBonemealTarget(level, p, s)) return false;
        if (b.isBonemealSuccess(level, level.random, p, s)) b.performBonemeal(level, level.random, p.immutable(), s);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, p.getX() + 0.5, p.getY() + 0.4, p.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0);
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        Level level = c.getLevel();
        if (!(level instanceof ServerLevel s)) return InteractionResult.SUCCESS;
        if (spread(s, c.getClickedPos()) == 0) return InteractionResult.PASS;
        level.playSound(null, c.getClickedPos(), net.minecraft.sounds.SoundEvents.BONE_MEAL_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.8F);
        if (c.getPlayer() == null || !c.getPlayer().hasInfiniteMaterials()) c.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }

    static final class FromDispenser extends OptionalDispenseItemBehavior {
        @Override
        protected ItemStack execute(BlockSource from, ItemStack stack) {
            setSuccess(spread(from.level(), from.pos().relative(from.state().getValue(DispenserBlock.FACING))) > 0);
            if (isSuccess()) stack.shrink(1);
            return stack;
        }
    }
}
