package dev.trey.tfmgpetro.unit;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What a unit is made of, unseen: the foundation draws all of it. */
public class UnitPartBlock extends Block implements net.minecraft.world.level.block.EntityBlock, IWrenchable, IProxyHoveringInformation {
    /** Part of a flange. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty DOOR = net.minecraft.world.level.block.state.properties.BooleanProperty.create("door");

    /** Only the skid of a machine that is not finished. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty LOW = net.minecraft.world.level.block.state.properties.BooleanProperty.create("low");
    static final VoxelShape SKID = box(0, 0, 0, 16, 4, 16);

    /** The unit this block belongs to, null for none. */
    protected static UnitBlockEntity unit(Level l, BlockPos p) { return UnitIndex.of(l).get(p); }

    public UnitPartBlock(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(DOOR, false).setValue(LOW, false)); }

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(LOW) ? SKID : l instanceof Level w && UnitIndex.of(w).get(p) instanceof UnitBlockEntity u && u.sections() > 0 ? Hull.touch(u, p) : Shapes.block(); }
    @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        if (l instanceof net.minecraft.server.level.ServerLevel server && c instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ctx && ctx.getEntity() instanceof Player)
            PartChecks.touched(server, p);
        return s.getValue(LOW) ? SKID : l instanceof Level w && UnitIndex.of(w).get(p) instanceof UnitBlockEntity u && u.sections() > 0 ? Hull.of(u, p) : Shapes.block();
    }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return s.getValue(LOW) ? Shapes.empty() : super.getOcclusionShape(s, l, p); }

    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> b) { b.add(DOOR, LOW); }
    @Override public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(DOOR) ? new DoorBlockEntity(p, s) : null; }

    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Override protected VoxelShape getVisualShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (!moving && !now.is(this) && !level.isClientSide && UnitIndex.of(level).get(p) instanceof UnitBlockEntity u) u.fallApart();
        super.onRemove(s, level, p, now, moving);
    }

    @Override protected void attack(BlockState s, Level level, BlockPos p, Player player) { PartChecks.touched(level, p); }

    /** Takes longer to break than the pipes one is after. */
    static final float TOUGH = 0.55F;
    @Override
    public boolean onDestroyedByPlayer(BlockState s, Level level, BlockPos p, Player player, boolean harvest, net.minecraft.world.level.material.FluidState f) {
        PartChecks.touched(level, p);
        return (!(UnitIndex.of(level).get(p) instanceof UnitBlockEntity u) || u.broken(p, player)) && super.onDestroyedByPlayer(s, level, p, player, harvest, f);
    }
    @Override protected float getDestroyProgress(BlockState s, Player player, BlockGetter l, BlockPos p) { return super.getDestroyProgress(s, player, l, p) * TOUGH; }

    @Override public BlockPos getInformationSource(Level level, BlockPos p, BlockState s) {
        UnitBlockEntity u = UnitIndex.of(level).get(p);
        if (u != null) u.lookedAt = p;
        return u == null ? p : u.getBlockPos();
    }

    /** Whatever shows a name for what one looks at asks for this item. Finished it is the machine, before that its foundation. */
    static ItemStack named(UnitBlockEntity u) {
        ItemStack s = Units.of(u.kind).item().get().getDefaultInstance();
        if (u.sections() > 0) s.set(net.minecraft.core.component.DataComponents.ITEM_NAME, u.getBlockState().getBlock().getName());
        return s;
    }

    @Override public ItemStack getCloneItemStack(BlockState s, HitResult h, LevelReader level, BlockPos p, Player player) {
        return level instanceof Level l && UnitIndex.of(l).get(p) instanceof UnitBlockEntity u ? named(u) : ItemStack.EMPTY;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        PartChecks.touched(level, p);
        if (stack.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION; // on to the door
        return UnitIndex.of(level).get(p) instanceof UnitBlockEntity u && (u.take(stack, player) || u.pour(stack, player, hand, u.flange(hit))) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        PartChecks.touched(level, p);
        if (!(UnitIndex.of(level).get(p) instanceof UnitBlockEntity u)) return InteractionResult.PASS;
        if (dev.trey.tfmgpetro.Hands.busy(player) && !u.isDoor(p)) return InteractionResult.PASS;
        if (!level.isClientSide) if (u.isDoor(p)) u.knock(p, player); else u.ask(player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected void neighborChanged(BlockState s, Level level, BlockPos p, net.minecraft.world.level.block.Block who, BlockPos from, boolean moving) { super.neighborChanged(s, level, p, who, from, moving); PartChecks.touched(level, p); dev.trey.tfmgpetro.leak.Leaks.beside(level, p, from); }
    @Override
    protected void onProjectileHit(Level level, BlockState s, BlockHitResult hit, net.minecraft.world.entity.projectile.Projectile shot) {
        dev.trey.tfmgpetro.leak.Shots.hit(level, hit, shot);
    }

    /** The bar of the door goes on or off. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        if (!(UnitIndex.of(c.getLevel()).get(c.getClickedPos()) instanceof UnitBlockEntity u) || !u.isDoor(c.getClickedPos())) return InteractionResult.PASS;
        if (!c.getLevel().isClientSide) u.bolt(c.getClickedPos(), c.getPlayer());
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    /** Takes the last layer off again. */
    @Override
    public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) {
        if (!(UnitIndex.of(c.getLevel()).get(c.getClickedPos()) instanceof UnitBlockEntity u) || c.getPlayer() == null) return InteractionResult.PASS;
        if (!c.getLevel().isClientSide) u.giveBack(c.getPlayer());
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }
}
