package dev.trey.tfmgpetro.unit;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.EnumMap;
import java.util.Map;

/** A piece of big pipe: two by two by two blocks. This one is the corner with the lowest numbers and draws all of it, {@link Rest} are the others. */
public class MainBlock extends Block implements EntityBlock, IWrenchable {
    /** NONE: closed. ARM: goes on. RIM: ends in a flange. FOOT: closed, and stands on a saddle. */
    public enum End implements StringRepresentable {
        NONE, ARM, RIM, FOOT;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
        boolean open() { return this == ARM || this == RIM; }
    }

    public static final Map<Direction, EnumProperty<End>> ENDS = new EnumMap<>(Direction.class);
    static { for (Direction d : Direction.values()) ENDS.put(d, d == Direction.DOWN ? EnumProperty.create("down", End.class) : EnumProperty.create(d.getName(), End.class, End.NONE, End.ARM, End.RIM)); }
    public static final BooleanProperty PAINT = BooleanProperty.create("paint");

    public MainBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(PAINT, false);
        for (var e : ENDS.values()) s = s.setValue(e, End.NONE);
        registerDefaultState(s.setValue(ENDS.get(Direction.NORTH), End.RIM).setValue(ENDS.get(Direction.SOUTH), End.RIM));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PAINT); ENDS.values().forEach(b::add); }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
    @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return shape(s, 0); }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new MainBlockEntity(p, s); }

    // ---- where its blocks are

    static boolean is(BlockState s) { return s.getBlock() instanceof MainBlock || s.getBlock() instanceof Rest; }
    static BlockPos corner(BlockState s, BlockPos p) { int i = s.getBlock() instanceof Rest ? s.getValue(Rest.PART) : 0; return p.offset(-(i & 1), -(i >> 1 & 1), -(i >> 2 & 1)); }
    static BlockPos at(BlockPos corner, int i) { return corner.offset(i & 1, i >> 1 & 1, i >> 2 & 1); }

    /** The four blocks in front of one end. */
    static BlockPos[] before(BlockPos corner, Direction d) {
        int bit = d.getAxis().ordinal();
        BlockPos[] l = new BlockPos[4];
        for (int i = 0, n = 0; i < 8; i++) if ((i >> bit & 1) == (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)) l[n++] = at(corner, i).relative(d);
        return l;
    }

    private static final VoxelShape[][] SHAPES = new VoxelShape[128][8];

    /** What one of its eight blocks has of the pipe. */
    private static VoxelShape shape(BlockState s, int part) {
        int key = 0;
        for (Direction d : Direction.values()) if (s.getValue(ENDS.get(d)).open()) key |= 1 << d.ordinal();
        if (s.getValue(ENDS.get(Direction.DOWN)) == End.FOOT) key |= 64;
        if (SHAPES[key][part] == null) {
            VoxelShape all = Shapes.box(0.5, 0.5, 0.5, 1.5, 1.5, 1.5);
            for (Direction d : Direction.values()) if ((key >> d.ordinal() & 1) == 1)
                all = Shapes.or(all, Shapes.box(d == Direction.WEST ? 0 : 0.5, d == Direction.DOWN ? 0 : 0.5, d == Direction.NORTH ? 0 : 0.5, d == Direction.EAST ? 2 : 1.5, d == Direction.UP ? 2 : 1.5, d == Direction.SOUTH ? 2 : 1.5));
            if (key >= 64) all = Shapes.or(all, Shapes.box(0.5, 0, 0.5, 1.5, 0.5, 1.5));
            SHAPES[key][part] = Shapes.join(all.move(-(part & 1), -(part >> 1 & 1), -(part >> 2 & 1)), Shapes.block(), net.minecraft.world.phys.shapes.BooleanOp.AND);
        }
        return SHAPES[key][part];
    }

    // ---- what it is joined to

    /** Whether something with a fluid in it lies in front of this block of an end. */
    private static End end(Level level, BlockState me, BlockPos corner, Direction d) {
        for (BlockPos q : before(corner, d)) {
            if (!level.isLoaded(q)) return me.getValue(ENDS.get(d)).open() ? me.getValue(ENDS.get(d)) : End.NONE;
            BlockState o = level.getBlockState(q);
            if (o.isAir()) continue;
            if (is(o)) return corner(o, q).equals(corner.relative(d, 2)) && level.getBlockState(corner(o, q)).is(me.getBlock()) ? End.ARM : End.RIM;
            FluidTransportBehaviour pipe = BlockEntityBehaviour.get(level, q, FluidTransportBehaviour.TYPE);
            if (pipe != null ? pipe.canHaveFlowToward(o, d.getOpposite()) : level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite()) != null) return End.RIM;
        }
        return End.NONE;
    }

    /** Looks around and shows what it finds: goes straight on, a flange at every bend, end and machine. */
    static void arms(Level level, BlockPos corner) {
        BlockState s = level.getBlockState(corner);
        if (level.isClientSide || !(s.getBlock() instanceof MainBlock)) return;
        End[] e = new End[6];
        int n = 0;
        Direction one = null;
        for (Direction d : Direction.values()) if ((e[d.ordinal()] = end(level, s, corner, d)).open()) { n++; one = d; }
        if (n == 0) { // alone: keeps the way it was laid
            for (Direction d : Direction.values()) if (s.getValue(ENDS.get(d)).open()) one = d;
            if (one == null) one = Direction.NORTH;
            e[one.ordinal()] = End.RIM;
        }
        if (n <= 1) e[one.getOpposite().ordinal()] = End.RIM;
        boolean straight = n <= 2 && e[one.getOpposite().ordinal()].open();
        for (int i = 0; i < 6; i++) if (!straight && e[i] == End.ARM) e[i] = End.RIM;
        if (e[0] == End.NONE) for (int i : new int[]{0, 1, 4, 5}) {
            BlockPos q = at(corner, i).below();
            if (level.isLoaded(q) && level.getBlockState(q).isFaceSturdy(level, q, Direction.UP)) e[0] = End.FOOT;
        }
        BlockState now = s;
        for (Direction d : Direction.values()) now = now.setValue(ENDS.get(d), e[d.ordinal()]);
        if (now != s) level.setBlock(corner, now, Block.UPDATE_CLIENTS);
    }

    /** A machine has come to this side of it. */
    static void greet(Level level, BlockPos p, Direction d) {
        BlockPos c = corner(level.getBlockState(p), p);
        BlockState s = level.getBlockState(c);
        if (s.getBlock() instanceof MainBlock && s.getValue(ENDS.get(d)) != End.RIM) arms(level, c);
    }

    static void paint(MainBlockEntity m, int color) {
        BlockState s = m.getBlockState();
        if (s.getValue(PAINT) != color > 0) m.getLevel().setBlock(m.getBlockPos(), s.setValue(PAINT, color > 0), Block.UPDATE_CLIENTS);
        m.color(color);
    }

    // ---- as a block

    @Override protected void neighborChanged(BlockState s, Level level, BlockPos p, Block b, BlockPos from, boolean moving) { super.neighborChanged(s, level, p, b, from, moving); if (!moving) arms(level, p); }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
        if (now.is(this) || level.isClientSide || moving) { super.onRemove(s, level, p, now, moving); return; }
        var ends = Mains.touching(level, p);
        Mains.loosen(level, p);
        super.onRemove(s, level, p, now, false);
        popResource(level, p, asItem().getDefaultInstance());
        for (int i = 1; i < 8; i++) if (level.getBlockState(at(p, i)).getBlock() instanceof Rest && level.getBlockState(at(p, i)).getValue(Rest.PART) == i) level.setBlock(at(p, i), Blocks.AIR.defaultBlockState(), UPDATE_ALL);
        for (BlockPos q : ends) arms(level, q);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        return Mains.paint(level, p, stack, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
    }

    @Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) { return tell(level, p, player); }

    private static InteractionResult tell(Level level, BlockPos p, Player player) {
        if (!level.isClientSide && Mains.at(level, p) instanceof Mains.Net n) player.displayClientMessage(n.isEmpty() ? Component.translatable("tfmgpetro.main.empty", n.size())
                : Component.translatable("tfmgpetro.main.holds", n.getFluidInTank(0).getHoverName(), n.getFluidInTank(0).getAmount(), n.getTankCapacity(0), n.size()), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The seven other blocks of a piece, unseen. */
    public static class Rest extends Block implements EntityBlock, IWrenchable {
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new DoorBlockEntity(p, s); }
        public static final IntegerProperty PART = IntegerProperty.create("part", 1, 7);

        public Rest(Properties p) { super(p); registerDefaultState(defaultBlockState().setValue(PART, 1)); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART); }
        @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
        @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }
        @Override protected float getShadeBrightness(BlockState s, BlockGetter l, BlockPos p) { return 1; }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            BlockState m = l.getBlockState(corner(s, p));
            return m.getBlock() instanceof MainBlock ? shape(m, s.getValue(PART)) : Shapes.block();
        }

        @Override protected void neighborChanged(BlockState s, Level level, BlockPos p, Block b, BlockPos from, boolean moving) { super.neighborChanged(s, level, p, b, from, moving); if (!moving) arms(level, corner(s, p)); }

        @Override
        protected void onRemove(BlockState s, Level level, BlockPos p, BlockState now, boolean moving) {
            super.onRemove(s, level, p, now, moving);
            BlockPos c = corner(s, p);
            if (!moving && !level.isClientSide && !now.is(this) && level.getBlockState(c).getBlock() instanceof MainBlock) level.setBlock(c, Blocks.AIR.defaultBlockState(), UPDATE_ALL);
        }

        @Override public ItemStack getCloneItemStack(BlockState s, HitResult h, LevelReader level, BlockPos p, Player player) { return level.getBlockState(corner(s, p)).getBlock().asItem().getDefaultInstance(); }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            return Mains.paint(level, p, stack, player) ? ItemInteractionResult.sidedSuccess(level.isClientSide) : super.useItemOn(stack, s, level, p, player, hand, hit);
        }

        @Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos p, Player player, BlockHitResult hit) { return tell(level, p, player); }
    }
}
