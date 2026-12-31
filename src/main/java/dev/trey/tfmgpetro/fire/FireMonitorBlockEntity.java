package dev.trey.tfmgpetro.fire;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

/** Looks for a fire twice a second, and only if there is one anywhere. */
public class FireMonitorBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    private static final int EVERY = 10;
    final FluidTank tank = new FluidTank(16_000, f -> f.is(FluidTags.WATER) || FireGear.foam(f)) { @Override protected void onContentsChanged() { setChanged(); } };
    /** Where the water comes down, null while it is shut. */
    @Nullable private Vec3 aim;
    private boolean foam, sees, off;
    private int flow;
    /** For the renderer: where the barrel points now. */
    public float yaw = Float.NaN, pitch;

    public FireMonitorBlockEntity(BlockPos p, BlockState s) { super(FireGear.MONITOR_ENTITY.get(), p, s); }

    @Nullable public Vec3 aim() { return aim; }
    public boolean foam() { return foam; }
    public boolean sees() { return sees; }
    public int flow() { return flow; }
    public boolean on() { return !off; }
    public double level() { return tank.getFluidAmount() * 100.0 / tank.getCapacity(); }
    public void set(boolean on) { off = !on; setChanged(); }
    public Vec3 muzzle() { return Vec3.atLowerCornerOf(worldPosition).add(0.5, 0.78, 0.5); }

    /** Ponder scenes only. */
    public void show(@Nullable Vec3 aim, boolean foam) { this.aim = aim; this.foam = foam; }

    void tick() {
        if (level.isClientSide) { splash(); return; }
        if ((level.getGameTime() + worldPosition.hashCode()) % EVERY == 0) step((ServerLevel) level);
    }

    /** Self-test only. */
    public void testStep(ServerLevel l) { step(l); }
    public int water() { return tank.getFluidAmount(); }

    void step(ServerLevel l) {
        Fires.Burning b = Fires.nearest(l, muzzle(), Config.monitorRange());
        boolean saw = sees;
        sees = b != null;
        Vec3 to = null;
        int n = 0;
        boolean had = foam;
        if (!off && !tank.isEmpty()) {
            if (b != null) {
                AABB a = b.hot();
                double x = Math.min(1.5, a.getXsize() / 2), z = Math.min(1.5, a.getZsize() / 2);
                to = new Vec3(Mth.clamp(muzzle().x, a.minX + x, a.maxX - x), a.maxY, Mth.clamp(muzzle().z, a.minZ + z, a.maxZ - z));
            } else if (l.hasNeighborSignal(worldPosition)) to = ahead(l);
            if (to != null) {
                foam = FireGear.foam(tank.getFluid());
                n = tank.drain(Config.monitorRate() * EVERY, FluidAction.EXECUTE).getAmount();
                if (b != null) Fires.hose(l, b, n, foam);
                Fires.douse(l, BlockPos.containing(to), 3);
                l.playSound(null, worldPosition, SoundEvents.WEATHER_RAIN, SoundSource.BLOCKS, 0.7F, 1.4F);
            }
        }
        flow = n / EVERY;
        if (saw != sees) l.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        if (saw != sees || had != foam || !java.util.Objects.equals(to, aim)) {
            aim = to;
            l.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** With a redstone signal it sprays the ground it points at. */
    private Vec3 ahead(ServerLevel l) {
        Direction d = getBlockState().getValue(FireMonitorBlock.FACING);
        Vec3 far = muzzle().add(d.getStepX() * 14, 0, d.getStepZ() * 14);
        Vec3 wall = l.clip(new ClipContext(muzzle().add(d.getStepX() * 0.8, 0, d.getStepZ() * 0.8), far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation();
        Vec3 over = wall.subtract(d.getStepX() * 0.3, 0, d.getStepZ() * 0.3);
        return l.clip(new ClipContext(over, over.subtract(0, 12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty())).getLocation();
    }

    /** How high above the straight line the jet goes. */
    public static double arc(Vec3 from, Vec3 to) { return 0.6 + Math.hypot(to.x - from.x, to.z - from.z) * 0.14; }

    private void splash() {
        if (aim == null) return;
        var r = level.random;
        for (int i = 0; i < 4; i++) level.addParticle(foam ? ParticleTypes.CLOUD : ParticleTypes.SPLASH, aim.x + r.nextGaussian() * 0.9, aim.y + 0.2, aim.z + r.nextGaussian() * 0.9, r.nextGaussian() * 0.04, 0.05, r.nextGaussian() * 0.04);
        if (sees && r.nextInt(3) == 0) level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, aim.x + r.nextGaussian(), aim.y + 0.5, aim.z + r.nextGaussian(), 0, 0.09, 0);
    }

    MutableComponent status() {
        if (off) return Component.translatable("tfmgpetro.monitor.off").withStyle(ChatFormatting.RED);
        if (tank.isEmpty()) return Component.translatable("tfmgpetro.monitor.empty").withStyle(ChatFormatting.YELLOW);
        if (aim != null) return Component.translatable(sees ? "tfmgpetro.monitor.fights" : "tfmgpetro.monitor.sprays").withStyle(ChatFormatting.AQUA);
        return Component.translatable(Config.firesOn() ? "tfmgpetro.monitor.ready" : "tfmgpetro.monitor.no_fires", Config.monitorRange()).withStyle(ChatFormatting.GREEN);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) return dev.trey.tfmgpetro.GoggleText.brief(t, status());
        t.add(Component.literal("    ").append(status()));
        if (!tank.isEmpty()) t.add(Component.literal("    ").append(tank.getFluid().getHoverName()).append(String.format(" %,d / %,d mB", tank.getFluidAmount(), tank.getCapacity())).withStyle(ChatFormatting.GRAY));
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        tank.writeToNBT(r, t);
        t.putBoolean("Off", off);
    }

    @Override
    protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        tank.readFromNBT(r, t);
        off = t.getBoolean("Off");
        foam = t.getBoolean("Foam");
        sees = t.getBoolean("Sees");
        aim = t.contains("AimX") ? new Vec3(t.getDouble("AimX"), t.getDouble("AimY"), t.getDouble("AimZ")) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider r) {
        CompoundTag t = saveWithoutMetadata(r);
        t.putBoolean("Foam", foam);
        t.putBoolean("Sees", sees);
        if (aim != null) { t.putDouble("AimX", aim.x); t.putDouble("AimY", aim.y); t.putDouble("AimZ", aim.z); }
        return t;
    }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
