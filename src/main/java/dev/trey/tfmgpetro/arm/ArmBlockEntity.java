package dev.trey.tfmgpetro.arm;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.fluids.FluidPropagator;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** Finds a tank on a train or any other contraption that stands still, or a fuel port on a ship, swings over and fills or empties it. */
public class ArmBlockEntity extends KineticBlockEntity {
    /** Lengths of the two booms and the pipe that hangs down, in blocks; the shoulder over the foot. See tools/plant_models.py. */
    public static final double L1 = 2.5, L2 = 49 / 16.0, DROP = 22 / 16.0, SHOULDER = 43 / 16.0;
    /** Ticks it has to stand still, and the arm needs to get there at 64 RPM. */
    private static final int STILL = 20, SWING = 40;

    private final FluidTank tank = new FluidTank(16_000) { @Override protected void onContentsChanged() { setChanged(); } };
    private boolean empties, on = true, powered;
    @Nullable private AbstractContraptionEntity found;
    private BlockPos local = BlockPos.ZERO;
    /** Where the nozzle goes; null when it rests. */
    @Nullable private Vec3 target;
    private int still, moved, flow;
    private boolean joined;
    private float swung;
    /** A port on a Sable ship, where that keeps its blocks; and the way the port looks. The nozzle comes from there, and follows while the ship drifts. */
    @Nullable private BlockPos port;
    private Vec3 out = UP;
    private boolean dry;
    private java.util.List<IFluidHandler> feeds = java.util.List.of();
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** Blocks per tick: slow enough to set off, and too fast to hold on. */
    private static final double CALM = 0.03, TORN = 0.15;
    /** Where the wrist is drawn, seen from the shoulder. Client only. */
    @Nullable public Vec3 shown, before;
    public Vec3 aim = UP, aimed = UP;

    public ArmBlockEntity(BlockPos p, BlockState s) { super(Arms.ENTITY.get(), p, s); }

    public boolean on() { return on; }
    public boolean joined() { return joined; }
    /** mB per tick over the last second. */
    public int flow() { return flow; }
    boolean empties() { return empties; }

    public void set(boolean on) {
        if (this.on == on) return;
        this.on = on;
        changed();
    }

    void turn() {
        empties = !empties;
        changed();
    }

    /** Ponder scenes only: where the nozzle goes and which way the port looks, null to fold it. */
    public void show(@Nullable Vec3 at, Vec3 out) {
        target = at;
        this.out = out;
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public Vec3 shoulder() { return Vec3.atBottomCenterOf(worldPosition).add(0, SHOULDER, 0); }

    /** Whether the wrist can get there, and not through the column. */
    static boolean reaches(Vec3 wrist) {
        double d = wrist.length();
        return d < L1 + L2 - 0.1 && d > L2 - L1 + 0.3 && Math.hypot(wrist.x, wrist.z) > 0.9;
    }

    /** Folded, over the side it faces. */
    public Vec3 rest() {
        Direction f = getBlockState().getValue(ArmBlock.FACING);
        return new Vec3(f.getStepX() * 1.7, 0.9, f.getStepZ() * 1.7);
    }

    /** How fast it works: 1 at 64 RPM, 0 without rotation. */
    float pace() { return Math.abs(getSpeed()) / 64; }

    /** What it moves in a tick. */
    private int rate() { return Math.round(Config.armRate() * Math.min(1, pace())); }

    /** Round its own column, not through it. */
    private static Vec3 turn(Vec3 from, Vec3 to, double by) {
        double a = Math.atan2(from.z, from.x), turn = Math.IEEEremainder(Math.atan2(to.z, to.x) - a, Math.PI * 2);
        double d = net.minecraft.util.Mth.lerp(by, Math.hypot(from.x, from.z), Math.hypot(to.x, to.z));
        return new Vec3(Math.cos(a + turn * by) * d, net.minecraft.util.Mth.lerp(by, from.y, to.y), Math.sin(a + turn * by) * d);
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) {
            if (port != null && target != null && Ports.spot(level, port) instanceof Ports.Spot s) {
                target = s.tip();
                out = s.out();
            }
            Vec3 to = target == null ? rest() : wrist(target, out);
            if (shown == null) shown = to;
            before = shown;
            aimed = aim;
            double step = 1 - Math.pow(0.88, pace());
            shown = turn(shown, to, joined ? 0.5 : step);
            aim = aim.lerp(target == null ? UP : out, joined ? 0.5 : step).normalize();
            return;
        }
        long t = level.getGameTime() + worldPosition.hashCode();
        if (t % 5 == 0) neighbours();
        if (port != null) ship();
        else if (found == null) {
            if (t % 20 == 0 && on && !powered && getSpeed() != 0) search();
        } else if (!found.isAlive() || !on || powered || target == null || !(spot(found, local) instanceof Vec3 v) || v.distanceToSqr(target) > 0.0025) {
            letGo();
        } else {
            swing();
            if (joined) {
                IFluidHandler there = found.getContraption().getStorage().getFluids();
                if (there != null) moved += empties ? move(there, tank, rate()) : move(tank, there, rate());
            }
        }
        if (t % 20 == 0) {
            int now = moved / 20;
            moved = 0;
            if (now != flow) {
                flow = now;
                changed();
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
            boolean p = level.hasNeighborSignal(worldPosition);
            if (p != powered) {
                powered = p;
                changed();
            }
        }
    }

    private void letGo() {
        if (still > STILL) level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_OPEN, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 0.7F);
        found = null;
        port = null;
        target = null;
        out = UP;
        joined = dry = false;
        feeds = java.util.List.of();
        still = 0;
        swung = 0;
        changed();
    }

    private void swing() {
        still++;
        if (still == STILL) changed(); // now the arm sets off
        if (joined || still <= STILL) return;
        swung += pace();
        if (swung >= SWING) {
            joined = true;
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 0.7F);
            changed();
        }
    }

    /** A ship never stands quite still: go along with it, and let go when it leaves. */
    private void ship() {
        Ports.Spot s = on && !powered ? Ports.spot(level, port) : null;
        double step = s == null ? 0 : s.tip().distanceTo(target);
        if (s == null || !fits(s) || step > TORN) {
            letGo();
            return;
        }
        target = s.tip();
        out = s.out();
        if (still < STILL && step > CALM) still = 0;
        swing();
        if (!joined) return;
        if (feeds.isEmpty() || still % 20 == 0) {
            if (feeds.isEmpty() && still % 20 != 0 && dry) return;
            feeds = Ports.tanks(level, port, tank.getFluid());
            boolean none = feeds.isEmpty();
            if (none != dry) {
                dry = none;
                changed();
            }
        }
        int left = rate();
        for (IFluidHandler h : feeds) {
            if (left <= 0) break;
            int n = empties ? move(h, tank, left) : move(tank, h, left);
            left -= n;
            moved += n;
        }
    }

    private Vec3 wrist(Vec3 tip, Vec3 out) { return tip.add(out.scale(DROP)).subtract(shoulder()); }

    /** The arm cannot push its nozzle up from below. */
    private boolean fits(Ports.Spot s) { return s.out().y > -0.5 && reaches(wrist(s.tip(), s.out())); }

    /** Only what really fits is taken out. */
    public static int move(IFluidHandler from, IFluidHandler to, int most) {
        for (int i = 0; i < from.getTanks(); i++) {
            FluidStack in = from.getFluidInTank(i);
            if (in.isEmpty()) continue;
            FluidStack may = from.drain(in.copyWithAmount(Math.min(most, in.getAmount())), FluidAction.SIMULATE);
            int fits = may.isEmpty() ? 0 : to.fill(may.copy(), FluidAction.SIMULATE);
            if (fits <= 0) continue;
            FluidStack out = from.drain(may.copyWithAmount(fits), FluidAction.EXECUTE);
            int in2 = to.fill(out.copy(), FluidAction.EXECUTE);
            if (in2 < out.getAmount()) from.fill(out.copyWithAmount(out.getAmount() - in2), FluidAction.EXECUTE);
            return in2;
        }
        return 0;
    }

    private void search() {
        Vec3 s = shoulder();
        double best = Double.MAX_VALUE;
        for (AbstractContraptionEntity e : level.getEntitiesOfClass(AbstractContraptionEntity.class, new AABB(s, s).inflate(6))) {
            if (e.getContraption() == null || e.getContraption().getStorage() == null) continue;
            var fluids = e.getContraption().getStorage().getFluids();
            if (fluids == null) continue;
            for (BlockPos p : fluids.storages.keySet()) {
                Vec3 v = spot(e, p);
                if (v == null || !reaches(v.add(0, DROP, 0).subtract(s)) || v.distanceToSqr(s) >= best) continue;
                best = v.distanceToSqr(s);
                found = e;
                local = p;
                target = v;
            }
        }
        if (Ports.ship(level, worldPosition) == null) for (BlockPos p : Ports.around(level, s, 7)) {
            Ports.Spot at = Ports.spot(level, p);
            if (at == null || !fits(at) || at.tip().distanceToSqr(s) >= best) continue;
            best = at.tip().distanceToSqr(s);
            found = null;
            port = p;
            target = at.tip();
            out = at.out();
        }
        still = 0;
    }

    /** Middle of the top of a tank, in the world. */
    @Nullable
    private static Vec3 spot(AbstractContraptionEntity e, BlockPos p) {
        var c = e.getContraption();
        if (c == null || !c.getBlocks().containsKey(p)) return null;
        Block b = c.getBlocks().get(p).state().getBlock();
        BlockPos top = p;
        while (c.getBlocks().containsKey(top.above()) && c.getBlocks().get(top.above()).state().is(b)) top = top.above();
        return e.toGlobalVector(top.getCenter().add(0, 0.5, 0), 1);
    }

    /** Tanks and terminals that touch the foot. Create pipes have pumps of their own. */
    private void neighbours() {
        for (Direction d : Direction.values()) {
            BlockPos q = worldPosition.relative(d);
            if (d == Direction.UP || !level.isLoaded(q) || level.getBlockState(q).isAir() || FluidPropagator.getPipe(level, q) != null) continue;
            IFluidHandler h = level.getCapability(Capabilities.FluidHandler.BLOCK, q, d.getOpposite());
            if (h == null) continue;
            if (empties) move(tank, h, Config.armRate() * 5); else move(h, tank, Config.armRate() * 5);
        }
    }

    /** In when it fills wagons, out when it empties them. */
    IFluidHandler pipes(@Nullable Direction side) {
        return side == Direction.UP ? null : new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int i) { return tank.getFluid(); }
            @Override public int getTankCapacity(int i) { return tank.getCapacity(); }
            @Override public boolean isFluidValid(int i, FluidStack f) { return !empties; }
            @Override public int fill(FluidStack f, FluidAction a) { return empties ? 0 : tank.fill(f, a); }
            @Override public FluidStack drain(FluidStack f, FluidAction a) { return empties ? tank.drain(f, a) : FluidStack.EMPTY; }
            @Override public FluidStack drain(int n, FluidAction a) { return empties ? tank.drain(n, a) : FluidStack.EMPTY; }
        };
    }

    Component mode() { return Component.translatable(empties ? "tfmgpetro.arm.empties" : "tfmgpetro.arm.fills").withStyle(ChatFormatting.AQUA); }

    public Component status() {
        if (!on) return Component.translatable("tfmgpetro.dcs.held").withStyle(ChatFormatting.RED);
        if (powered) return Component.translatable("tfmgpetro.arm.redstone").withStyle(ChatFormatting.RED);
        if (getSpeed() == 0) return Component.translatable("tfmgpetro.arm.no_rotation").withStyle(ChatFormatting.RED);
        if (joined && dry) return Component.translatable("tfmgpetro.arm.no_tank").withStyle(ChatFormatting.RED);
        if (joined) return Component.translatable("tfmgpetro.arm.joined", flow, tank.isEmpty() ? "" : tank.getFluid().getHoverName()).withStyle(flow > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
        return Component.translatable(target == null ? "tfmgpetro.arm.waits" : "tfmgpetro.arm.swings").withStyle(ChatFormatting.YELLOW);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(tooltip, status());
        tooltip.add(Component.literal("    ").append(mode()));
        tooltip.add(Component.literal("    ").append(status()));
        super.addToGoggleTooltip(tooltip, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        super.write(tag, r, client);
        tag.put("Tank", tank.writeToNBT(r, new CompoundTag()));
        tag.putBoolean("Empties", empties);
        tag.putBoolean("On", on);
        tag.putBoolean("Powered", powered);
        if (!client) return;
        tag.putBoolean("Joined", joined);
        tag.putInt("Flow", flow);
        tag.putBoolean("Dry", dry);
        if (target != null && still >= STILL) {
            if (port != null) tag.putLong("Port", port.asLong());
            tag.putDouble("Tx", target.x);
            tag.putDouble("Ty", target.y);
            tag.putDouble("Tz", target.z);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider r, boolean client) {
        super.read(tag, r, client);
        tank.readFromNBT(r, tag.getCompound("Tank"));
        empties = tag.getBoolean("Empties");
        on = !tag.contains("On") || tag.getBoolean("On");
        powered = tag.getBoolean("Powered");
        if (!client) return;
        joined = tag.getBoolean("Joined");
        flow = tag.getInt("Flow");
        dry = tag.getBoolean("Dry");
        port = tag.contains("Port") ? BlockPos.of(tag.getLong("Port")) : null;
        target = tag.contains("Tx") ? new Vec3(tag.getDouble("Tx"), tag.getDouble("Ty"), tag.getDouble("Tz")) : null;
        if (target == null) out = UP;
    }
}
