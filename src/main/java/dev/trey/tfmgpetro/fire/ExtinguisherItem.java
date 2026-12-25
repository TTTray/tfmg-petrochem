package dev.trey.tfmgpetro.fire;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

import java.util.List;

/** Foam in a bottle. Filled by spout or from any tank. */
public class ExtinguisherItem extends Item {
    static final int ROOM = 4000, USE = 50, EVERY = 5;

    static final class Bottle extends FluidHandlerItemStack {
        Bottle(ItemStack s) { super(FireGear.CONTENT, s, ROOM); }
        @Override public boolean canFillFluidType(FluidStack f) { return FireGear.foam(f); }
    }

    public ExtinguisherItem(Properties p) { super(p); }

    static int left(ItemStack s) { return s.getOrDefault(FireGear.CONTENT, SimpleFluidContent.EMPTY).getAmount(); }

    @Override public int getUseDuration(ItemStack s, LivingEntity e) { return 72_000; }
    @Override public boolean isBarVisible(ItemStack s) { return true; }
    @Override public int getBarWidth(ItemStack s) { return Math.round(13F * left(s) / ROOM); }
    @Override public int getBarColor(ItemStack s) { return 0xE8F0F4; }
    @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> t, TooltipFlag f) { t.add(Component.translatable("tfmgpetro.extinguisher.left", left(s), ROOM).withStyle(ChatFormatting.AQUA)); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (left(s) < USE && !p.hasInfiniteMaterials()) {
            if (!l.isClientSide) p.displayClientMessage(Component.translatable("tfmgpetro.extinguisher.empty").withStyle(ChatFormatting.YELLOW), true);
            return InteractionResultHolder.fail(s);
        }
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public void onUseTick(Level l, LivingEntity who, ItemStack s, int remaining) {
        Vec3 look = who.getLookAngle();
        if (l.isClientSide) {
            Vec3 from = who.getEyePosition().add(look.scale(0.7)).subtract(0, 0.35, 0);
            for (int i = 0; i < 3; i++) l.addParticle(ParticleTypes.CLOUD, from.x, from.y, from.z, look.x * 0.55 + l.random.nextGaussian() * 0.05, look.y * 0.55 + l.random.nextGaussian() * 0.05, look.z * 0.55 + l.random.nextGaussian() * 0.05);
            return;
        }
        if (remaining % EVERY != 0) return;
        if (!(who instanceof Player p && p.hasInfiniteMaterials()) && new Bottle(s).drain(USE, FluidAction.EXECUTE).getAmount() < USE) { who.stopUsingItem(); return; }
        l.playSound(null, who.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4F, 1.6F);
        spray((ServerLevel) l, who, look);
    }

    /** The first burning thing within nine blocks. */
    static void spray(ServerLevel l, LivingEntity who, Vec3 look) {
        for (double d = 0.5; d <= 9; d += 0.5) {
            Vec3 at = who.getEyePosition().add(look.scale(d));
            BlockPos p = BlockPos.containing(at);
            Fires.Burning b = Fires.at(l, at);
            if (b != null) { Fires.hose(l, b, USE, true); return; }
            if (l.getBlockState(p).getBlock() instanceof BaseFireBlock) { Fires.douse(l, p, 1); return; }
            for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new AABB(p).inflate(0.4), LivingEntity::isOnFire)) if (e != who || d < 1) { e.clearFire(); return; }
            if (l.getBlockState(p).isCollisionShapeFullBlock(l, p)) { Fires.douse(l, p.above(), 1); return; }
        }
    }
}
