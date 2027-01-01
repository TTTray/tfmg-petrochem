package dev.trey.tfmgpetro.unit;

import com.simibubi.create.api.equipment.goggles.IProxyHoveringInformation;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/** What a tower is built from by hand. Every block knows its slice of the circle once the ring it is in is whole; it does nothing by itself, the corner of the base thinks for all. */
public abstract class TowerBlock extends Block implements IWrenchable, IProxyHoveringInformation, EntityBlock {
    TowerBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(Round.SIZE, Round.Size.LOOSE).setValue(Round.X, 0).setValue(Round.Z, 0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(Round.SIZE, Round.X, Round.Z); }

    static int size(BlockState s) { return s.hasProperty(Round.SIZE) ? s.getValue(Round.SIZE).n : 0; }
    /** As a slice of a tower, or as a loose block again with 0. */
    BlockState cut(BlockState s, int n, int x, int z) { return s.setValue(Round.SIZE, Round.Size.of(n)).setValue(Round.X, n == 0 ? 0 : x).setValue(Round.Z, n == 0 ? 0 : z); }
    abstract VoxelShape round(BlockState s, int n, int x, int z);

    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return size(s) == 0 ? loose() : round(s, size(s), s.getValue(Round.X), s.getValue(Round.Z)); }
    VoxelShape loose() { return Shapes.block(); }
    @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return null; }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos p, BlockState old, boolean moving) {
        super.onPlace(s, level, p, old, moving);
        if (!level.isClientSide && !old.is(this)) changed(level, p);
    }
    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        super.onRemove(s, level, p, now, moving);
        if (!level.isClientSide && !now.is(this)) changed(level, p);
    }
    void changed(Level level, BlockPos p) {
        TowerBlockEntity t = TowerBlockEntity.around(level, p);
        if (t != null) t.look = true;
        else if (this instanceof Shell && UnitBlockEntity.waiting(level, p) instanceof UnitBlockEntity u) u.look = true;
    }

    /** The yellow rungs outside, from the ground up: whoever leans on them goes up, whoever sneaks holds on. */
    static void climb(BlockState s, BlockPos p, net.minecraft.world.entity.Entity e) {
        if (size(s) == 0 || !Round.ladder(size(s), s.getValue(Round.X), s.getValue(Round.Z)) || !(e instanceof Player who) || who.isSpectator() || who.getAbilities().flying || who.getX() > p.getX() + 0.1) return;
        var v = who.getDeltaMovement();
        boolean up = who.horizontalCollision && who.zza > 0;
        who.setDeltaMovement(v.x, up ? 0.2 : who.isShiftKeyDown() ? Math.max(v.y, 0) : Math.max(v.y, -0.15), v.z);
        who.resetFallDistance();
    }

    @Override public BlockPos getInformationSource(Level level, BlockPos p, BlockState s) {
        TowerBlockEntity t = TowerBlockEntity.around(level, p);
        if (t != null) t.lookedAt = p;
        return t == null ? p : t.getBlockPos();
    }

    /** Shell, tray, head and hatch on any part of a tower go where they belong. Sneak to place them like any other block. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        TowerBlockEntity t = TowerBlockEntity.around(level, p);
        if (t == null) return size(s) == 0 && !player.isShiftKeyDown() && stack.is(Units.SHELL.get().asItem()) && UnitBlockEntity.waiting(level, p) instanceof UnitBlockEntity u && u.take(stack, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
        if (t.take(stack, player)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        if (player.isShiftKeyDown() || !player.mayBuild()) return super.useItemOn(stack, s, level, p, player, hand, hit);
        if (stack.getItem() instanceof BlockItem b && t.build(b.getBlock(), stack, player, p)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        if (t.pour(stack, player, hand, p)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        // The wall only answers an empty hand, or a wrench and whatever else would never get their turn. A door opens for everybody.
        return stack.isEmpty() || this instanceof Hatch && !(stack.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem) ? super.useItemOn(stack, s, level, p, player, hand, hit) : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }
    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
        TowerBlockEntity t = TowerBlockEntity.around(level, p);
        if (t == null || size(s) == 0) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!t.tripped() && Shell.look(s) == Shell.Look.PORT) player.displayClientMessage(t.intake(p), true); // what may go in here
        else t.ask(player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected void neighborChanged(BlockState s, Level level, BlockPos p, net.minecraft.world.level.block.Block who, BlockPos from, boolean moving) { super.neighborChanged(s, level, p, who, from, moving); dev.trey.tfmgpetro.leak.Leaks.beside(level, p, from); }
    @Override protected void onProjectileHit(Level level, BlockState s, BlockHitResult hit, net.minecraft.world.entity.projectile.Projectile shot) { dev.trey.tfmgpetro.leak.Shots.hit(level, hit, shot); }
    @Override public InteractionResult onWrenched(BlockState s, UseOnContext c) { return InteractionResult.PASS; }

    /** The floor. Nine, sixteen or twenty-five of them in a square close to a round foundation, and one of them becomes the brain. */
    public static final class Base extends TowerBlock {
        Base(Properties p) { super(p); }
        @Override VoxelShape round(BlockState s, int n, int x, int z) { return Round.base(n, x, z); }
        @Override protected void entityInside(BlockState s, Level level, BlockPos p, net.minecraft.world.entity.Entity e) { climb(s, p, e); }
        @Override void changed(Level level, BlockPos p) {
            super.changed(level, p);
            if (level.getBlockState(p).is(this)) level.scheduleTick(p, this, 2);
        }
        @Override protected void tick(BlockState s, ServerLevel level, BlockPos p, RandomSource r) { TowerBlockEntity.found(level, p); }

        /** A pipe or a pump against the concrete does not go in: says so once, and shows the block one higher. */
        static void higher(ServerLevel level, BlockPos pipe, Player player) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.tower.one_higher").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
            if (!(player instanceof net.minecraft.server.level.ServerPlayer who)) return;
            var green = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.3F, 0.75F, 0.36F), 1.2F);
            BlockPos at = pipe.above();
            for (double a = 0; a <= 1; a += 0.25) for (double[] e : new double[][]{{a, 0, 0}, {a, 1, 0}, {a, 0, 1}, {a, 1, 1}, {0, a, 0}, {1, a, 0}, {0, a, 1}, {1, a, 1}, {0, 0, a}, {1, 0, a}, {0, 1, a}, {1, 1, a}})
                level.sendParticles(who, green, true, at.getX() + e[0], at.getY() + e[1], at.getZ() + e[2], 1, 0, 0, 0, 0);
        }
        /** A foundation that is put against a pipe: the square of base blocks is looked round, whole or not yet closed. */
        static void against(ServerLevel level, BlockPos p, Player who) {
            java.util.Set<BlockPos> all = new java.util.HashSet<>(java.util.Set.of(p));
            java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>(all);
            BlockPos pipe = null;
            while (!next.isEmpty() && all.size() <= 25) {
                BlockPos q = next.poll();
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos r = q.relative(d);
                    if (!level.isLoaded(r)) continue;
                    BlockState s = level.getBlockState(r);
                    if (s.getBlock() instanceof Base || s.getBlock() instanceof Core) { if (all.add(r)) next.add(r); }
                    else if (pipe == null && Shell.pipe(s.getBlock())) pipe = r;
                }
            }
            if (pipe != null && all.size() >= 9) higher(level, pipe, who);
        }

        /** Two opposite corners are enough, the rest of the square comes out of the stack. Sneak for single blocks. */
        @Override
        public void setPlacedBy(Level level, BlockPos p, BlockState s, @Nullable LivingEntity who, ItemStack stack) {
            super.setPlacedBy(level, p, s, who, stack);
            if (level.isClientSide || !(who instanceof Player player) || player.isShiftKeyDown() || !player.mayBuild() || !stack.is(asItem())) return;
            for (int n = 5; n >= 3; n--) for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
                if (!loose(level, p.offset(sx * (n - 1), 0, sz * (n - 1)))) continue;
                java.util.List<BlockPos> open = new java.util.ArrayList<>();
                boolean fits = true;
                for (int x = 0; x < n && fits; x++) for (int z = 0; z < n && fits; z++) {
                    BlockPos q = p.offset(sx * x, 0, sz * z);
                    if (!level.isLoaded(q)) { fits = false; break; }
                    if (loose(level, q)) continue;
                    if (level.mayInteract(player, q) && level.getBlockState(q).canBeReplaced() && level.getFluidState(q).isEmpty() && level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(q)).isEmpty()) open.add(q); else fits = false;
                }
                // The one in the hand is still counted: the game takes it off after this.
                if (!fits || open.isEmpty() || !player.isCreative() && stack.getCount() - 1 < open.size()) continue;
                for (BlockPos q : open) if (level.setBlock(q, defaultBlockState(), UPDATE_ALL)) stack.consume(1, player);
                return;
            }
        }
        private boolean loose(Level level, BlockPos p) { return level.isLoaded(p) && level.getBlockState(p).is(this) && size(level.getBlockState(p)) == 0; }

        /** Shells, trays and the rest on a square that is not whole would only pile up as loose blocks. */
        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            if (size(s) == 0 && !player.isShiftKeyDown() && stack.getItem() instanceof BlockItem b && b.getBlock() instanceof TowerBlock t && t != this) {
                if (!level.isClientSide) player.displayClientMessage(unfinished(level, p).withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return super.useItemOn(stack, s, level, p, player, hand, hit);
        }
        /** How many are missing to the square these will most likely be. */
        net.minecraft.network.chat.MutableComponent unfinished(Level level, BlockPos p) {
            java.util.Set<BlockPos> all = new java.util.HashSet<>(java.util.Set.of(p));
            java.util.ArrayDeque<BlockPos> next = new java.util.ArrayDeque<>(all);
            int x0 = p.getX(), x1 = x0, z0 = p.getZ(), z1 = z0;
            while (!next.isEmpty() && all.size() <= 25) {
                BlockPos q = next.poll();
                x0 = Math.min(x0, q.getX()); x1 = Math.max(x1, q.getX()); z0 = Math.min(z0, q.getZ()); z1 = Math.max(z1, q.getZ());
                for (Direction d : Direction.Plane.HORIZONTAL) if (loose(level, q.relative(d)) && all.add(q.relative(d))) next.add(q.relative(d));
            }
            int n = Math.max(3, Math.max(x1 - x0, z1 - z0) + 1);
            return n > 5 || all.size() >= n * n ? net.minecraft.network.chat.Component.translatable("tfmgpetro.tower.base_shape") : net.minecraft.network.chat.Component.translatable("tfmgpetro.tower.base_first", n, n, n * n - all.size());
        }
    }

    /** The wall. */
    public static class Shell extends TowerBlock {
        public enum Look implements StringRepresentable { WALL, WINDOW, PORT; @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); } }
        /** Where in a section of three rings it is, for the flanges between them, and whether there is a walkway. */
        public enum Band implements StringRepresentable {
            LOW, MID, HIGH, /* walkway; the same without its railing, beside a bay; and one that goes out round a pipe */ DECK, EDGE, BAY;
            @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
            /** @param y ring, from 1 */
            static Band at(int y) { int c = (y - 1) % 3; return c == 0 ? LOW : c == 2 ? HIGH : MID; }
        }
        public static final EnumProperty<Band> BAND = EnumProperty.create("band", Band.class);
        public static final EnumProperty<Look> LOOK = EnumProperty.create("look", Look.class);
        /** Whether there is a tray at this height, which reaches into this block. */
        public static final BooleanProperty TRAY = BooleanProperty.create("tray");

        Shell(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(TRAY, false));
            if (getClass() == Shell.class) registerDefaultState(defaultBlockState().setValue(BAND, Band.LOW));
            if (getClass() == Shell.class) registerDefaultState(defaultBlockState().setValue(LOOK, Look.WALL));
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(TRAY);
            if (getClass() == Shell.class) b.add(BAND);
            if (getClass() == Shell.class) b.add(LOOK);
        }
        static Look look(BlockState s) { return s.hasProperty(LOOK) ? s.getValue(LOOK) : Look.WALL; }
        @Override BlockState cut(BlockState s, int n, int x, int z) {
            s = super.cut(s, n, x, z);
            if (n == 0) { s = s.setValue(TRAY, false); if (s.hasProperty(BAND)) s = s.setValue(BAND, Band.LOW); }
            return look(s) == Look.PORT && (n == 0 || Round.out(n, x, z) == null) ? s.setValue(LOOK, Look.WALL) : s;
        }
        @Override VoxelShape round(BlockState s, int n, int x, int z) { return Round.wall(n, x, z, s.getValue(TRAY), walk(s)); }
        /** 0 no walkway, 1 the walkway, 2 the one that goes out round something. */
        static int walk(BlockState s) {
            if (s.hasProperty(BAND)) return s.getValue(BAND).ordinal() < Band.DECK.ordinal() ? 0 : s.getValue(BAND) == Band.BAY ? 2 : 1;
            if (!s.hasProperty(Outlet.WALK)) return 0;
            return s.getValue(Outlet.WALK) == Outlet.Walk.NONE ? 0 : s.getValue(Outlet.WALK) == Outlet.Walk.BAY ? 2 : 1;
        }
        static boolean decked(BlockState s) { return walk(s) > 0; }
        /** Where the walkway passes the rungs it only holds who comes from above: one climbs up through it, and sneaks to climb down. */
        @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            VoxelShape w = getShape(s, l, p, c);
            if (size(s) == 0 || !decked(s) || !Round.ladder(size(s), s.getValue(Round.X), s.getValue(Round.Z))) return w;
            VoxelShape floor = Round.ledge(size(s), s.getValue(Round.X), s.getValue(Round.Z));
            return c.isAbove(floor, p, true) && !c.isDescending() ? Shapes.or(w, floor) : w;
        }
        @Override protected void entityInside(BlockState s, Level level, BlockPos p, net.minecraft.world.entity.Entity e) { climb(s, p, e); }
        @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return look(s) == Look.PORT ? new DoorBlockEntity(p, s) : null; }
        @Override public boolean isLadder(BlockState s, LevelReader level, BlockPos p, LivingEntity e) { return size(s) > 0 && Round.ladder(size(s), s.getValue(Round.X), s.getValue(Round.Z)); }
        @Nullable static Direction out(BlockState s) { return size(s) == 0 ? null : Round.out(size(s), s.getValue(Round.X), s.getValue(Round.Z)); }

        /** A big pipe against the wall wants flanges too. */
        @Override
        protected void neighborChanged(BlockState s, Level level, BlockPos p, Block who, BlockPos from, boolean moving) {
            super.neighborChanged(s, level, p, who, from, moving);
            Direction o = level.isClientSide ? null : out(s);
            if (o != null && from.equals(p.relative(o))) {
                if (!level.isLoaded(from)) return;
                boolean air = level.getBlockState(from).isAir();
                if (air && look(s) == Look.PORT) { look(level, p, s, Look.WALL); return; } // what was on it is gone: no blind flange stays behind
                // what stands in front decides where a walkway goes out round it
                if (TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t && (t.walkway(p.getY() - t.getBlockPos().getY()) || t.walkway(p.getY() - t.getBlockPos().getY() - 1) || t.walkway(p.getY() - t.getBlockPos().getY() - 2))) t.look = true;
            }
            if (!level.isClientSide && look(s) != Look.PORT && s.hasProperty(LOOK) && out(s) != null && from.equals(p.relative(out(s))) && meets(level, from, out(s).getOpposite())) look(level, p, s, Look.PORT);
        }
        /** A pipe put right on the wall gets a flange to hold on to: the way in for everything the tower takes. */
        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            if (stack.is(dev.trey.tfmgpetro.tank.LargeTanks.CATWALK.get().asItem()) && s.hasProperty(LOOK) && TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t && size(s) > 0 && player.mayBuild() && !player.isShiftKeyDown()) {
                if (!level.isClientSide) player.displayClientMessage(t.deck(p.getY() - t.getBlockPos().getY()), true);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (stack.getItem() instanceof BlockItem b && pipe(b.getBlock()) && look(s) != Look.PORT && s.hasProperty(LOOK) && hit.getDirection() == out(s) && player.mayBuild()) {
                if (!level.isClientSide) look(level, p, s, Look.PORT);
                else level.setBlock(p, s.setValue(LOOK, Look.PORT), UPDATE_IMMEDIATE);
                return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION; // on to the pipe
            }
            return super.useItemOn(stack, s, level, p, player, hand, hit);
        }
        /** Whether what stands there ends at the wall: a big pipe with its arm this way, or a pump that points at it or away from it. */
        static boolean meets(Level level, BlockPos p, Direction to) {
            if (!level.isLoaded(p)) return false;
            BlockState o = level.getBlockState(p);
            if (Steamed.pipe(o.getBlock())) return Steamed.arm(o, to);
            return BigPipeBlock.is(o) ? o.getValue(BigPipeBlock.ARM.get(to)) : o.getBlock() instanceof PumpBlock && o.getValue(PumpBlock.FACING).getAxis() == to.getAxis();
        }
        static boolean pipe(Block b) { return b instanceof FluidPipeBlock || b instanceof PumpBlock || b instanceof com.simibubi.create.content.fluids.pipes.AxisPipeBlock || b instanceof com.simibubi.create.content.fluids.pipes.SmartFluidPipeBlock || b instanceof com.simibubi.create.content.fluids.pipes.valve.FluidValveBlock; }
        static void look(Level level, BlockPos p, BlockState s, Look to) {
            if (look(s) == Look.PORT) level.removeBlockEntity(p);
            level.setBlock(p, s.setValue(LOOK, to), UPDATE_ALL);
            level.invalidateCapabilities(p);
            if (TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t) t.look = true;
        }

        /** Wall, window and back; a flange that is not wanted any more. */
        @Override
        public InteractionResult onWrenched(BlockState s, UseOnContext c) {
            if (size(s) == 0 || !s.hasProperty(LOOK)) return InteractionResult.PASS;
            if (!c.getLevel().isClientSide) {
                look(c.getLevel(), c.getClickedPos(), s, look(s) == Look.WALL ? Look.WINDOW : Look.WALL);
                IWrenchable.playRotateSound(c.getLevel(), c.getClickedPos());
            }
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
    }

    /** Where one product leaves. How many there are picks the split, the order from below what each of them gives. */
    public static final class Outlet extends Shell {
        /** The lamp on it: red while the tower cannot work with the outputs it has. */
        public static final BooleanProperty WRONG = BooleanProperty.create("wrong");
        /** The walkway goes on in front of it. */
        public enum Walk implements StringRepresentable { NONE, DECK, EDGE, BAY; @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); } }
        public static final EnumProperty<Walk> WALK = EnumProperty.create("walk", Walk.class);
        Outlet(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(WRONG, false).setValue(WALK, Walk.NONE)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(WRONG, WALK); }
        @Override BlockState cut(BlockState s, int n, int x, int z) { s = super.cut(s, n, x, z); return n == 0 ? s.setValue(WALK, Walk.NONE) : s; }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new DoorBlockEntity(p, s); }
        /** One of them put down like a block helps nobody. */
        @Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
            if (!(TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t) || size(s) == 0) return InteractionResult.PASS;
            if (!level.isClientSide) player.displayClientMessage(t.what(p), true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        /** Create's way to take something off; it would stay where it is otherwise. */
        @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) { return onWrenched(s, c); }
        @Override
        public InteractionResult onWrenched(BlockState s, UseOnContext c) {
            if (size(s) == 0) return InteractionResult.PASS;
            if (!c.getLevel().isClientSide) {
                off(c.getLevel(), c.getClickedPos(), c.getPlayer());
                IWrenchable.playRemoveSound(c.getLevel(), c.getClickedPos());
            }
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
        /** The wall it took the place of comes back. */
        static void off(Level level, BlockPos p, @Nullable Player who) {
            level.removeBlockEntity(p);
            level.setBlock(p, Units.SHELL.get().defaultBlockState(), UPDATE_ALL);
            level.invalidateCapabilities(p);
            if (TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t) t.look = true;
            if (who == null || who.isCreative()) return;
            who.getInventory().placeItemBackInInventory(Units.OUTLET.toStack());
            who.getInventory().clearOrCountMatchingItems(x -> x.is(Units.SHELL.get().asItem()), 1, who.inventoryMenu.getCraftSlots());
        }
    }

    /** A piece of wall that swings open. Those above each other are one door. A wrench bolts it; only an unbolted one opens. */
    public static final class Hatch extends Shell {
        public enum Door implements StringRepresentable { SHUT, BOLTED, OPEN, /* on the way, for a few ticks */ OPENING, CLOSING; @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); } }
        /** Where there is more of the same door. */
        public enum Link implements StringRepresentable {
            NONE, UP, DOWN, BOTH;
            @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
            static Link of(boolean up, boolean down) { return values()[(up ? 1 : 0) + (down ? 2 : 0)]; }
        }
        public static final EnumProperty<Door> DOOR = EnumProperty.create("door", Door.class);
        public static final EnumProperty<Link> LINK = EnumProperty.create("link", Link.class);
        Hatch(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(DOOR, Door.SHUT).setValue(LINK, Link.NONE)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(DOOR, LINK); }
        @Override BlockState cut(BlockState s, int n, int x, int z) { return n == 0 ? super.cut(s, n, x, z).setValue(DOOR, Door.SHUT).setValue(LINK, Link.NONE) : super.cut(s, n, x, z); }
        @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return s.getValue(DOOR) != Door.SHUT && s.getValue(DOOR) != Door.BOLTED ? Round.rim(size(s), s.getValue(Round.X), s.getValue(Round.Z), s.getValue(TRAY)) : getShape(s, l, p, c); }
        /** The whole door at once. */
        void all(Level level, BlockPos p, Door to) {
            BlockPos low = p;
            while (level.getBlockState(low.below()).is(this)) low = low.below();
            boolean swings = to != Door.BOLTED && !UnitBlockEntity.testing;
            for (BlockPos q = low; level.getBlockState(q).is(this); q = q.above()) {
                BlockState s = level.getBlockState(q);
                level.setBlock(q, s.setValue(DOOR, swings && s.getValue(DOOR) != to ? to == Door.OPEN ? Door.OPENING : Door.CLOSING : to), UPDATE_ALL);
                if (swings) level.scheduleTick(q, this, 3);
            }
            if (TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t) t.look = true;
        }
        @Override
        protected void tick(BlockState s, ServerLevel level, BlockPos p, RandomSource r) {
            Door d = s.getValue(DOOR), to = d == Door.OPENING ? Door.OPEN : d == Door.CLOSING ? Door.SHUT : d;
            if (d == to) { super.tick(s, level, p, r); return; }
            level.setBlock(p, s.setValue(DOOR, to), UPDATE_ALL);
            if (TowerBlockEntity.around(level, p) instanceof TowerBlockEntity t) t.look = true;
        }
        private static void sound(Level level, BlockPos p, net.minecraft.sounds.SoundEvent e, float pitch) { level.playSound(null, p, e, net.minecraft.sounds.SoundSource.BLOCKS, 1, pitch); }
        /** Nobody is locked in: from inside the bar gives way to a bare hand. */
        private static boolean inside(BlockState s, BlockPos p, Player who) {
            BlockPos o = p.offset(-s.getValue(Round.X), 0, -s.getValue(Round.Z));
            return who.getX() > o.getX() && who.getZ() > o.getZ() && who.getX() < o.getX() + size(s) && who.getZ() < o.getZ() + size(s);
        }
        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) {
            if (size(s) == 0) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (s.getValue(DOOR) == Door.BOLTED && !inside(s, p, player)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.tower.is_bolted").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                sound(level, p, net.minecraft.sounds.SoundEvents.CHAIN_HIT, 0.7F);
                return InteractionResult.CONSUME;
            }
            boolean open = s.getValue(DOOR) != Door.OPEN && s.getValue(DOOR) != Door.OPENING;
            all(level, p, open ? Door.OPEN : Door.SHUT);
            sound(level, p, open ? net.minecraft.sounds.SoundEvents.IRON_DOOR_OPEN : net.minecraft.sounds.SoundEvents.IRON_DOOR_CLOSE, 0.8F);
            return InteractionResult.CONSUME;
        }
        /** The bar goes on or off. An open door is shut with it. */
        @Override
        public InteractionResult onWrenched(BlockState s, UseOnContext c) {
            if (size(s) == 0) return InteractionResult.PASS;
            if (c.getLevel().isClientSide) return InteractionResult.SUCCESS;
            boolean bolt = s.getValue(DOOR) != Door.BOLTED;
            if (s.getValue(DOOR) == Door.OPEN) sound(c.getLevel(), c.getClickedPos(), net.minecraft.sounds.SoundEvents.IRON_DOOR_CLOSE, 0.8F);
            all(c.getLevel(), c.getClickedPos(), bolt ? Door.BOLTED : Door.SHUT);
            sound(c.getLevel(), c.getClickedPos(), net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, bolt ? 0.6F : 0.9F);
            if (c.getPlayer() != null) c.getPlayer().displayClientMessage(net.minecraft.network.chat.Component.translatable("tfmgpetro.tower." + (bolt ? "bolted" : "unbolted")).withStyle(bolt ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }
    }

    /** A shelf with holes. It fills the whole tower at its height but for the hole one climbs through. */
    public static final class Tray extends TowerBlock {
        private static final VoxelShape PLATE = Shapes.or(box(0, 0, 0, 16, 3, 16), box(2.4, 3, 2.4, 13.6, 5, 13.6)), FLOOR = box(0, 0, 0, 16, 3, 16), NOTCH = box(4, 0, 0, 16, 3, 16);
        private static boolean notch(BlockState s) { return size(s) > 0 && Round.notch(size(s), s.getValue(Round.X), s.getValue(Round.Z)); }
        /** What a tower is that has these inside. */
        final UnitKind makes;
        Tray(UnitKind makes, Properties p) { super(p); this.makes = makes; }
        @Override VoxelShape loose() { return PLATE; }
        @Override VoxelShape round(BlockState s, int n, int x, int z) { return notch(s) ? NOTCH : PLATE; }
        @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return notch(s) ? NOTCH : FLOOR; }
    }

    /** The dome. One goes over the whole top. */
    public static final class Head extends TowerBlock {
        /** An output sits on it. */
        public static final BooleanProperty TAP = BooleanProperty.create("tap");
        Head(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(TAP, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(TAP); }
        @Override
        public InteractionResult onWrenched(BlockState s, UseOnContext c) {
            if (!(TowerBlockEntity.around(c.getLevel(), c.getClickedPos()) instanceof TowerBlockEntity t) || t.dome() == null) return InteractionResult.PASS;
            if (!c.getLevel().isClientSide) {
                t.dome(false);
                if (c.getPlayer() != null && !c.getPlayer().isCreative()) c.getPlayer().getInventory().placeItemBackInInventory(Units.OUTLET.toStack());
                IWrenchable.playRemoveSound(c.getLevel(), c.getClickedPos());
            }
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
        @Override VoxelShape round(BlockState s, int n, int x, int z) { return Round.head(n, x, z); }
        static boolean middle(BlockState s) { return size(s) > 0 && s.getValue(Round.X) == size(s) / 2 && s.getValue(Round.Z) == size(s) / 2; }
        @Nullable @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return middle(s) ? new DoorBlockEntity(p, s) : null; }
        /** All of it comes off at once. */
        @Override
        protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
            if (!level.isClientSide && !moving && !now.is(this) && size(s) > 0) {
                BlockPos o = p.offset(-s.getValue(Round.X), 0, -s.getValue(Round.Z));
                for (int x = 0; x < size(s); x++) for (int z = 0; z < size(s); z++) {
                    BlockPos q = o.offset(x, 0, z);
                    BlockState t = level.getBlockState(q);
                    if ((q.equals(p) ? s : t).is(this) && (q.equals(p) ? s : t).getValue(TAP)) popResource(level, q, Units.OUTLET.toStack());
                    if (!q.equals(p) && t.is(this) && size(t) == size(s)) { level.setBlock(q, defaultBlockState(), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE); level.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), UPDATE_ALL); }
                }
            }
            super.onRemove(s, level, p, now, moving);
        }
    }

    /** The corner of a finished foundation: looks like the others and holds everything the tower knows. */
    public static final class Core extends UnitBlock {
        /** The gearbox in the corner, for the shaft from the north. */
        private static final VoxelShape DRIVE = Shapes.or(Block.box(1, 0, 1, 15, 3, 16), Block.box(2, 3, 0, 14, 14, 15));
        Core(UnitKind k, Properties p) { super(k, p); registerDefaultState(defaultBlockState().setValue(Round.SIZE, Round.Size.THREE).setValue(FACING, Direction.SOUTH)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(Round.SIZE); }
        @Override protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState s) { return net.minecraft.world.level.block.RenderShape.MODEL; }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.or(Round.base(Math.max(3, size(s)), 0, 0), DRIVE); }
        @Override protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return getShape(s, l, p, c); }
        @Override protected VoxelShape getOcclusionShape(BlockState s, BlockGetter l, BlockPos p) { return Shapes.empty(); }
        @Override public boolean hasShaftTowards(LevelReader level, BlockPos p, BlockState s, Direction face) { return face == Direction.NORTH; }
        @Override protected java.util.List<ItemStack> getDrops(BlockState s, net.minecraft.world.level.storage.loot.LootParams.Builder b) { return java.util.List.of(Units.BASE.toStack()); }
        @Override public ItemStack getCloneItemStack(BlockState s, net.minecraft.world.phys.HitResult h, LevelReader level, BlockPos p, Player player) { return Units.BASE.toStack(); }
        @Override public InteractionResult onSneakWrenched(BlockState s, UseOnContext c) {
            if (!c.getLevel().isClientSide) { c.getLevel().destroyBlock(c.getClickedPos(), false); if (c.getPlayer() != null && !c.getPlayer().isCreative()) c.getPlayer().getInventory().placeItemBackInInventory(Units.BASE.toStack()); IWrenchable.playRemoveSound(c.getLevel(), c.getClickedPos()); }
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!player.isShiftKeyDown() && player.mayBuild() && stack.getItem() instanceof BlockItem b && level.getBlockEntity(p) instanceof TowerBlockEntity t && t.build(b.getBlock(), stack, player, p)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
            if (!player.isShiftKeyDown() && level.getBlockEntity(p) instanceof TowerBlockEntity t && t.pour(stack, player, hand, p)) return ItemInteractionResult.sidedSuccess(level.isClientSide);
            return stack.isEmpty() ? super.useItemOn(stack, s, level, p, player, hand, hit) : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
    }
}
