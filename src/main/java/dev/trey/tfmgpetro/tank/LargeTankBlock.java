package dev.trey.tfmgpetro.tank;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

/** An ordinary block of a large steel tank. Has no block entity and never ticks. */
public class LargeTankBlock extends Block implements IWrenchable, IProxyHoveringInformation {
    public LargeTankBlock(Properties properties) { super(properties); }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (level instanceof ServerLevel server && !LargeTanks.isTank(old)) {
            TankBuilder builder = TankBuilder.of(server);
            builder.placed(pos);
            if (state.is(LargeTanks.CONTROLLER.get())) builder.placedController(pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server) {
            TankBuilder builder = TankBuilder.of(server);
            if (!LargeTanks.isTank(next)) builder.removed(pos);
            else if (state.is(LargeTanks.CONTROLLER.get()) && !builder.swapping()) {
                // Someone else (a /fill, say) put a plain tank block over the controller. Rebuild, keeping the contents.
                builder.removed(pos);
                builder.placed(pos);
            }
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult special = special(stack, level, pos, player, hit.getDirection());
        if (special != null) return special;
        if (dye(stack, level, pos, player, false)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        if (FluidUtil.getFluidHandler(stack).isPresent()) {
            if (level.isClientSide || FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection()))
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Fire, labels and the fluid lock. Null if the item means nothing here. */
    private static ItemInteractionResult special(ItemStack stack, Level level, BlockPos pos, Player player, Direction side) {
        LargeTankBlockEntity tank = TankIndex.of(level).get(pos);
        if (tank == null || !player.mayBuild()) return null;
        ItemInteractionResult done = ItemInteractionResult.sidedSuccess(level.isClientSide);
        if (stack.is(Items.WATER_BUCKET) && tank.extras.fire() > 0) {
            if (!level.isClientSide) TankFire.extinguish(tank);
            return done;
        }
        if (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE)) {
            if (level.isClientSide) return TankFire.canBurn(tank.fluid) && dev.trey.tfmgpetro.Config.tankFires() != dev.trey.tfmgpetro.Config.TankFires.OFF ? done : null;
            return TankFire.ignite(tank) ? done : null;
        }
        if (stack.is(Items.HONEYCOMB)) {
            FluidStack lock = tank.extras.lock().isEmpty() ? tank.fluid : FluidStack.EMPTY;
            if (!level.isClientSide) {
                boolean nothing = lock.isEmpty() && tank.extras.lock().isEmpty();
                if (!nothing) tank.setExtras(tank.extras.withLock(lock));
                player.displayClientMessage(nothing ? Component.translatable("tfmgpetro.large_tank.lock_empty")
                        : lock.isEmpty() ? Component.translatable("tfmgpetro.large_tank.unlocked")
                        : Component.translatable("tfmgpetro.large_tank.locked", lock.getHoverName()), true);
                if (!nothing) level.playSound(null, pos, SoundEvents.HONEYCOMB_WAX_ON, SoundSource.BLOCKS, 1, 1);
            }
            return done;
        }
        boolean sign = stack.is(ItemTags.SIGNS), tag = stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME);
        if ((sign || tag) && side.getAxis().isHorizontal()) {
            String text = sign ? "" : stack.getHoverName().getString();
            int bit = 1 << side.get2DDataValue();
            boolean same = tank.extras.label().equals(text) && tank.extras.shows(side);
            if (!level.isClientSide) {
                tank.setExtras(tank.extras.withLabel(text, same ? tank.extras.sides() & ~bit : tank.extras.sides() | bit));
                level.playSound(null, pos, SoundEvents.WAXED_SIGN_INTERACT_FAIL, SoundSource.BLOCKS, 1, 1.4F);
            }
            return done;
        }
        return null;
    }

    /** A burning arrow or fire charge that hits a tank of fuel lights it. */
    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        if (level.isClientSide || !projectile.isOnFire()) return;
        LargeTankBlockEntity tank = TankIndex.of(level).get(hit.getBlockPos());
        if (tank != null) TankFire.ignite(tank);
    }

    /** Only cares about flarestacks set on or taken off the lid. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (level.isClientSide || from.getY() != pos.getY() + 1) return;
        if (!LargeTanks.isFlare(level.getBlockState(from)) && !LargeTanks.isFlare(block.defaultBlockState())) return;
        LargeTankBlockEntity tank = TankIndex.of(level).get(pos);
        if (tank != null) tank.flaresChanged();
    }

    /** One dye colours the whole tank. Click: the panels. Sneak-click: rims, hoops and frames. Wet sponge: back to steel. */
    static boolean dye(ItemStack stack, Level level, BlockPos pos, Player player, boolean accent) {
        boolean clean = stack.is(Items.WET_SPONGE);
        DyeColor color = clean ? null : DyeColor.getColor(stack);
        if (!clean && color == null) return false;
        LargeTankBlockEntity tank = TankIndex.of(level).get(pos);
        if (tank == null || !player.mayBuild()) return false;
        int body = clean ? -1 : accent ? tank.body : color.getId();
        int trim = clean ? -1 : accent ? color.getId() : tank.accent;
        if (body == tank.body && trim == tank.accent) return true;
        if (!level.isClientSide) {
            tank.setLook(body, trim, tank.windows);
            if (!clean) stack.consume(1, player);
            level.playSound(null, pos, clean ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        }
        return true;
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        LargeTankBlockEntity tank = TankIndex.of(level).get(pos);
        return tank == null ? 0 : tank.readByComparator(pos);
    }

    /** Wrench: windows on or off. */
    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        LargeTankBlockEntity tank = TankIndex.of(context.getLevel()).get(context.getClickedPos());
        if (tank == null) return InteractionResult.PASS;
        if (context.getLevel() instanceof ServerLevel server) {
            tank.setLook(tank.body, tank.accent, !tank.windows);
            TankBuilder.of(server).recheck(tank);
            IWrenchable.playRotateSound(server, context.getClickedPos());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    /** Sneak + wrench: picks up the whole layer on the clicked side, the reverse of how layers are placed. */
    @Override
    public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Player player = context.getPlayer();
        LargeTankBlockEntity tank = TankIndex.of(context.getLevel()).get(context.getClickedPos());
        if (player == null || tank == null) return IWrenchable.super.onSneakWrenched(state, context);
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        int taken = 0;
        for (BlockPos p : TankBuilder.list(tank.box.layerInside(context.getClickedFace()))) {
            BlockState s = level.getBlockState(p);
            if (!LargeTanks.isTank(s) || !level.mayInteract(player, p)) continue;
            if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, p, s, player)).isCanceled()) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            taken++;
        }
        for (; !player.isCreative() && taken > 0; taken -= 64) {
            player.getInventory().placeItemBackInInventory(new ItemStack(LargeTanks.TANK_ITEM.get(), Math.min(64, taken)));
        }
        IWrenchable.playRemoveSound(level, context.getClickedPos());
        return InteractionResult.SUCCESS;
    }

    /** Goggles look at any block, the numbers live in the controller. */
    @Override
    public BlockPos getInformationSource(Level level, BlockPos pos, BlockState state) {
        LargeTankBlockEntity tank = TankIndex.of(level).get(pos);
        return tank == null ? pos : tank.getBlockPos();
    }

    /** Lets daylight reach the inside, so windows are not black. */
    @Override
    protected boolean propagatesSkylightDown(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) { return true; }

    @Override
    protected boolean skipRendering(BlockState state, BlockState next, Direction side) {
        return LargeTanks.isTank(next);
    }
}
