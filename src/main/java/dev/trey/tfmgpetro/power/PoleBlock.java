package dev.trey.tfmgpetro.power;

import dev.trey.tfmgpetro.duct.DuctBlock;
import dev.trey.tfmgpetro.duct.DuctNet;
import dev.trey.tfmgpetro.duct.Ducts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A pole that carries a duct (high) or a tray over the ground: electrically it is a piece of that line. The next one a player sets up is strung
 * to it by itself. With a lamp on its arm it is a light post as well.
 */
public class PoleBlock extends PostBlock implements DuctBlock.Plugged {
    public static final BooleanProperty LAMP = BooleanProperty.create("lamp");
    private static final VoxelShape STEM = box(6, 0, 6, 10, 16, 10), BASE = net.minecraft.world.phys.shapes.Shapes.or(box(4, 0, 4, 12, 4, 12), STEM), X = net.minecraft.world.phys.shapes.Shapes.or(box(0, 6, 7, 16, 9, 9), STEM), Z = net.minecraft.world.phys.shapes.Shapes.or(box(7, 6, 0, 9, 9, 16), STEM);
    public final boolean high;
    /** The pole a player set up or clicked last. */
    private static final Map<UUID, net.minecraft.core.GlobalPos> LAST = new HashMap<>();

    public PoleBlock(Properties p, boolean high) {
        super(false, p);
        this.high = high;
        registerDefaultState(defaultBlockState().setValue(LAMP, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(LAMP); }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(PART) == 0 ? BASE : s.getValue(PART) == 5 ? s.getValue(FACING).getAxis() == Direction.Axis.Z ? X : Z : STEM; }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return getShape(s, l, p, c); }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(PART) == 0 ? new PoleBlockEntity(p, s) : null; }
    @Override public boolean high() { return high; }
    @Override public boolean fits(BlockState s, Direction side) { return s.getValue(PART) == 0 && side != Direction.UP; }
    public int span() { return high ? 48 : 32; }

    @Override
    public void setPlacedBy(Level l, BlockPos p, BlockState s, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(l, p, s, by, stack);
        if (l.isClientSide || !(by instanceof Player pl)) return;
        for (Direction d : Direction.values()) if (d != Direction.UP) DuctBlock.greet(l, p.relative(d), d.getOpposite());
        if (!pl.isSecondaryUseActive()) join(l, p, pl, true);
        LAST.put(pl.getUUID(), net.minecraft.core.GlobalPos.of(l.dimension(), p.immutable()));
    }

    /** @param quiet says nothing if there was none to join */
    private void join(Level l, BlockPos p, Player pl, boolean quiet) {
        var last = LAST.get(pl.getUUID());
        String no = last == null || !last.dimension().equals(l.dimension()) || last.pos().equals(p) || !l.isLoaded(last.pos()) || !l.getBlockState(last.pos()).is(this) ? "none" : last.pos().distSqr(p) > span() * span() ? "far" : null;
        if (no == null && l.getBlockEntity(last.pos()) instanceof PoleBlockEntity a && l.getBlockEntity(p) instanceof PoleBlockEntity b) {
            if (!a.link(b)) { if (!a.wires().contains(p)) pl.displayClientMessage(Component.translatable("tfmgpetro.pole.many").withStyle(ChatFormatting.YELLOW), true); }
            else l.playSound(null, p, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1, 1);
        } else if (!quiet || "far".equals(no)) pl.displayClientMessage(Component.translatable("tfmgpetro.pole." + no, span()).withStyle(ChatFormatting.YELLOW), true);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l, BlockPos p, Player pl, InteractionHand hand, BlockHitResult hit) {
        BlockPos f = foot(s, p);
        if (!(l.getBlockEntity(f) instanceof PoleBlockEntity b) || !pl.mayBuild()) return super.useItemOn(stack, s, l, p, pl, hand, hit);
        if (stack.is(Ducts.LAMP_ITEM.get())) {
            if (s.getValue(LAMP)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!l.isClientSide) { lamp(l, f, true); b.set(true, b.loads()); stack.consume(1, pl); l.playSound(null, p, SoundEvents.LANTERN_PLACE, SoundSource.BLOCKS, 1, 1); }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        if (stack.is(Power.CABLE.get())) { // two poles that were not set up one after the other
            if (!l.isClientSide) {
                var was = LAST.get(pl.getUUID());
                boolean second = was != null && pl.getPersistentData().getBoolean("tfmgpetroPole") && !was.pos().equals(f);
                if (second) join(l, f, pl, false);
                LAST.put(pl.getUUID(), net.minecraft.core.GlobalPos.of(l.dimension(), f.immutable()));
                pl.getPersistentData().putBoolean("tfmgpetroPole", !second);
                if (!second) pl.displayClientMessage(Component.translatable("tfmgpetro.pole.next").withStyle(ChatFormatting.AQUA), true);
            }
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        if (stack.is(Items.SHEARS)) {
            if (!l.isClientSide && b.cut()) l.playSound(null, p, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        return super.useItemOn(stack, s, l, p, pl, hand, hit);
    }

    private static void lamp(Level l, BlockPos f, boolean on) { for (int i = 0; i <= 5; i++) if (l.getBlockState(f.above(i)).getBlock() instanceof PoleBlock) l.setBlock(f.above(i), l.getBlockState(f.above(i)).setValue(LAMP, on), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE); }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player pl, BlockHitResult hit) {
        if (s.getValue(LAMP)) return super.useWithoutItem(s, l, p, pl, hit);
        if (!l.isClientSide && DuctNet.at(l, foot(s, p)) instanceof DuctNet n) pl.displayClientMessage(DuctBlock.status(n), true);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @Override
    public InteractionResult onSneakWrenched(BlockState s, net.minecraft.world.item.context.UseOnContext c) {
        BlockPos f = foot(s, c.getClickedPos());
        if (!s.getValue(LAMP)) return super.onSneakWrenched(l(c, f), at(c, f));
        if (!c.getLevel().isClientSide && c.getLevel().getBlockEntity(f) instanceof PoleBlockEntity b) { b.unlit(); lamp(c.getLevel(), f, false); if (c.getPlayer() != null && !c.getPlayer().isCreative()) c.getPlayer().getInventory().placeItemBackInInventory(Ducts.LAMP_ITEM.toStack()); }
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }
    private static BlockState l(net.minecraft.world.item.context.UseOnContext c, BlockPos f) { return c.getLevel().getBlockState(f); }
    private static net.minecraft.world.item.context.UseOnContext at(net.minecraft.world.item.context.UseOnContext c, BlockPos f) { return new net.minecraft.world.item.context.UseOnContext(c.getLevel(), c.getPlayer(), c.getHand(), c.getItemInHand(), new BlockHitResult(f.getCenter(), c.getClickedFace(), f, false)); }

    /** Self-test only. */
    public static void testLink(Level l, BlockPos a, BlockPos b) { if (l.getBlockEntity(a) instanceof PoleBlockEntity x && l.getBlockEntity(b) instanceof PoleBlockEntity y) x.link(y); }
    public static void testLamp(Level l, BlockPos p) { lamp(l, p, true); if (l.getBlockEntity(p) instanceof PoleBlockEntity b) b.set(true, false); }

    @Override
    protected void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
        if (!next.is(this) && s.getValue(PART) == 0 && !l.isClientSide) {
            if (l.getBlockEntity(p) instanceof PoleBlockEntity b) b.cut();
            DuctNet.touch(l, p);
            DuctNet.gone(l, p);
        }
        super.onRemove(s, l, p, next, moving);
    }
}
