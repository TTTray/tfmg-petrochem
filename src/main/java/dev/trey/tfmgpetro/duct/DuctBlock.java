package dev.trey.tfmgpetro.duct;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.trey.tfmgpetro.Hands;
import dev.trey.tfmgpetro.unit.ElectricBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.Map;

/** Power Duct (high) and Cable Tray: laid like a pipe, they join up with their own kind and with what they fit. The numbers are in {@link DuctNet}. */
public class DuctBlock extends Block implements IWrenchable, net.minecraft.world.level.block.EntityBlock {
    public static final Map<Direction, BooleanProperty> ARM = PipeBlock.PROPERTY_BY_DIRECTION;
    /** Not just straight on: drawn as a box. */
    public static final BooleanProperty NODE = BooleanProperty.create("node");
    public final boolean high;
    private final VoxelShape[] shapes = new VoxelShape[64];

    public DuctBlock(Properties p, boolean high) {
        super(p);
        this.high = high;
        BlockState s = defaultBlockState().setValue(NODE, true);
        for (var a : ARM.values()) s = s.setValue(a, false);
        registerDefaultState(s);
        for (int i = 0; i < 64; i++) {
            VoxelShape v = high ? box(3.5, 3.5, 3.5, 12.5, 12.5, 12.5) : box(3, 0, 3, 13, 3, 13);
            for (Direction d : Direction.values()) if ((i >> d.ordinal() & 1) != 0) v = Shapes.or(v, arm(d));
            shapes[i] = v.optimize();
        }
    }

    private VoxelShape arm(Direction d) {
        double a = high ? 4 : 3, b = 16 - a, lo = high ? 4 : 0, hi = high ? 12 : 3;
        return switch (d) {
            case DOWN -> high ? box(a, 0, a, b, a, b) : box(4, 0, 6, 12, 1, 10);
            case UP -> high ? box(a, b, a, b, 16, b) : box(4, 0, 6, 12, 16, 10);
            case NORTH -> box(a, lo, 0, b, hi, a);
            case SOUTH -> box(a, lo, b, b, hi, 16);
            case WEST -> box(0, lo, a, a, hi, b);
            case EAST -> box(b, lo, a, 16, hi, b);
        };
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(NODE); for (var a : ARM.values()) b.add(a); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { int i = 0; for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) i |= 1 << d.ordinal(); return shapes[i]; }
    @Override protected boolean propagatesSkylightDown(BlockState s, BlockGetter l, BlockPos p) { return true; }

    static BlockState fix(BlockState s) {
        int n = 0;
        boolean straight = false;
        for (Direction d : Direction.values()) if (s.getValue(ARM.get(d))) { n++; straight |= s.getValue(ARM.get(d.getOpposite())); }
        return s.setValue(NODE, !(n == 2 && straight));
    }

    /** Whether something other than its own kind stands there that it goes to. */
    private boolean fits(Level l, BlockPos p, Direction d) {
        BlockPos q = p.relative(d);
        if (!l.isLoaded(q)) return false;
        BlockState s = l.getBlockState(q);
        if (s.isAir() || s.getBlock() instanceof DuctBlock) return false;
        if (s.getBlock() instanceof Plugged t) { if (t.high() == high || t.either()) return t.fits(s, d.getOpposite()); if (!t.takesFe() || high) return false; }
        if (dev.trey.tfmgpetro.motor.MotorPartBlock.plug(l, q, d.getOpposite())) return high;
        int port = ElectricBlockEntity.portAt(l, q, d.getOpposite());
        if (port != 0) return port == (high ? 1 : 2);
        if (high || ElectricBlockEntity.is(l, q)) return false;
        var e = l.getCapability(Capabilities.EnergyStorage.BLOCK, q, d.getOpposite());
        return e != null && (e.canReceive() || e.canExtract());
    }
    /** Something of ours that a duct or tray can end at. */
    public interface Plugged { boolean high(); boolean fits(BlockState s, Direction side); /** both a duct and a tray join it */ default boolean either() { return false; } /** a tray may go there as well */ default boolean takesFe() { return false; } }

    /** Ends, corners and branches tell in goggles what goes on; straight pieces are only blocks. */
    @javax.annotation.Nullable @Override public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(NODE) ? new DuctEndBlockEntity(p, s) : null; }
    @javax.annotation.Nullable @Override public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level l, BlockState s, net.minecraft.world.level.block.entity.BlockEntityType<T> t) {
        return l.isClientSide ? null : (w, p, x, b) -> { if ((w.getGameTime() + p.hashCode()) % 20 == 0 && b instanceof DuctEndBlockEntity e) e.second(); };
    }
    static int arms(BlockState s) { int n = 0; for (var a : ARM.values()) if (s.getValue(a)) n++; return n; }

    /** Why the end of a line does not join what stands beside it, as a key for the texts; empty if nothing does. */
    String misses(Level l, BlockPos p, BlockState s) {
        String no = "";
        for (Direction d : Direction.values()) {
            BlockPos q = p.relative(d);
            if (s.getValue(ARM.get(d)) || !l.isLoaded(q)) continue;
            BlockState o = l.getBlockState(q);
            if (o.isAir()) continue;
            if (o.getBlock() instanceof DuctBlock b) no = b.high == high ? no.isEmpty() ? "apart" : no : high ? "tray" : "duct";
            else if (fits(l, p, d)) no = "apart";
            else if (o.getBlock() instanceof dev.trey.tfmgpetro.power.Strung t && !t.footOf(o, q).equals(q)) return "foot";
            else if (o.getBlock() instanceof CabinetBlock c && c.high == high) return CabinetBlock.lower(o) ? "front" : "top";
            else if (o.getBlock() instanceof Plugged t) { if (t.high() != high && !t.either()) return high ? "tray" : "duct"; }
            else if (ElectricBlockEntity.is(l, q)) { int port = ElectricBlockEntity.portAt(l, q, d.getOpposite()); return port == 1 ? "duct" : port == 2 ? "tray" : "flange"; }
            else if (high && l.getCapability(Capabilities.EnergyStorage.BLOCK, q, d.getOpposite()) != null) return "fe";
        }
        return no;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return laid(c.getLevel(), c.getClickedPos(), c.getClickedFace().getOpposite());
    }

    /** @param on the side of the block that was clicked: that one it joins in any case */
    BlockState laid(Level l, BlockPos p, Direction on) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) s = s.setValue(ARM.get(d), l.getBlockState(p.relative(d)).is(this) ? d == on || !beside(l, p, d) : fits(l, p, d));
        return fix(s);
    }

    /** Two lines that run side by side, such as the feeders over a row of cabinets, stay two. */
    private boolean beside(Level l, BlockPos p, Direction d) {
        BlockState n = l.getBlockState(p.relative(d));
        if (l.getBlockState(p.relative(d, -1)).is(this)) return false;
        for (Direction a : Direction.values()) if (a.getAxis() != d.getAxis() && (l.getBlockState(p.relative(a)).is(this) || fits(l, p, a)) && (n.getValue(ARM.get(a)) || n.getValue(ARM.get(a.getOpposite())))) return true;
        return false;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState n, LevelAccessor l, BlockPos p, BlockPos q) {
        if (n.is(this)) return fix(s.setValue(ARM.get(d), n.getValue(ARM.get(d.getOpposite())))); // both ends of a joint say the same
        if (!(l instanceof Level w)) return s;
        return w.isClientSide ? s : fix(s.setValue(ARM.get(d), fits(w, p, d)));
    }

    /** Something with a place for it was put up next to it. */
    public static void greet(Level l, BlockPos p, Direction to) {
        BlockState s = l.getBlockState(p);
        if (s.getBlock() instanceof DuctBlock b && !s.getValue(ARM.get(to)) && b.fits(l, p, to)) l.setBlock(p, fix(s.setValue(ARM.get(to), true)), UPDATE_ALL);
    }

    /** What stood there does not take one any more. */
    public static void leave(Level l, BlockPos p, Direction to) {
        BlockState s = l.getBlockState(p);
        if (s.getBlock() instanceof DuctBlock b && s.getValue(ARM.get(to)) && !l.getBlockState(p.relative(to)).is(b) && !b.fits(l, p, to)) l.setBlock(p, fix(s.setValue(ARM.get(to), false)), UPDATE_ALL);
    }

    @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) { super.onPlace(s, l, p, old, moving); if (!l.isClientSide && s != old) { DuctNet.touch(l, p); l.invalidateCapabilities(p); } }
    @Override protected void onRemove(BlockState s, Level l, BlockPos p, BlockState now, boolean moving) {
        if (!l.isClientSide) { DuctNet.touch(l, p); if (!now.is(this)) DuctNet.gone(l, p); }
        super.onRemove(s, l, p, now, moving);
    }

    /** Takes one arm off, or puts it on again: two lines side by side need not be one. */
    @Override
    public InteractionResult onWrenched(BlockState s, UseOnContext c) {
        Level l = c.getLevel();
        BlockPos p = c.getClickedPos();
        Direction d = side(s, c.getClickLocation().subtract(p.getCenter()), c.getClickedFace());
        BlockState n = l.getBlockState(p.relative(d));
        boolean own = n.is(this), now = s.getValue(ARM.get(d));
        if (!now && !own && !fits(l, p, d)) return InteractionResult.PASS;
        if (l.isClientSide) return InteractionResult.SUCCESS;
        l.setBlock(p, fix(s.setValue(ARM.get(d), !now)), UPDATE_ALL);
        if (own && l.getBlockState(p.relative(d)).getValue(ARM.get(d.getOpposite())) == now) l.setBlock(p.relative(d), fix(n.setValue(ARM.get(d.getOpposite()), !now)), UPDATE_ALL);
        IWrenchable.playRotateSound(l, p);
        return InteractionResult.SUCCESS;
    }

    /** The arm that was hit, or the side of the middle. */
    private static Direction side(BlockState s, Vec3 v, Direction face) {
        double most = 0.27;
        Direction hit = null;
        for (Direction d : Direction.values()) {
            double x = v.x * d.getStepX() + v.y * d.getStepY() + v.z * d.getStepZ();
            if (s.getValue(ARM.get(d)) && x > most) { most = x; hit = d; }
        }
        return hit == null ? face : hit;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p, Player player, BlockHitResult hit) {
        if (Hands.busy(player)) return InteractionResult.PASS;
        if (DuctNet.at(l, p) instanceof DuctNet n) player.displayClientMessage(status(n), true);
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    public static Component status(DuctNet n) {
        return Component.translatable(n.lacks() ? "tfmgpetro.duct.lacks" : "tfmgpetro.duct.now", DuctNet.show(n.volts(), "V"), DuctNet.show(DuctNet.watts(n.flow()), "W"), String.format("%,d", Math.round(n.flow())), String.format("%,d", Math.round(n.rate())), Math.round(n.fill() * 100), n.size())
                .withStyle(n.lacks() ? ChatFormatting.YELLOW : ChatFormatting.AQUA);
    }
}
