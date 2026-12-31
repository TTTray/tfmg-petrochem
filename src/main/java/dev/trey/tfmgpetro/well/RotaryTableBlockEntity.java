package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.arm.Ports;
import dev.trey.tfmgpetro.unit.Job;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.List;

/** Turns the drill string beside it, flushes the hole with mud and knows how far down the head is. */
public class RotaryTableBlockEntity extends KineticBlockEntity {
    final FluidTank mud = new FluidTank(8000, f -> f.is(Job.of("drilling_mud", 1).getFluid())) { @Override protected void onContentsChanged() { setChanged(); } };
    private boolean on = true;
    private int depth, mouth = Integer.MIN_VALUE;
    private String why = "ready", with = "";
    private long told = -1000, seen = -1000;
    /** Only on a ship: what holds it over the hole. */
    @javax.annotation.Nullable private dev.trey.tfmgpetro.arm.Mooring mooring;
    private boolean holds;

    public RotaryTableBlockEntity(BlockPos p, BlockState s) { super(Wells.TABLE_ENTITY.get(), p, s); }

    public boolean on() { return on; }
    public void set(boolean on) { if (this.on != on) { this.on = on; news(); } }
    public int depth() { return depth; }
    public boolean drills() { return why.equals("drills"); }
    public boolean finished() { return why.equals("finished"); }
    /** 0 to 1: full speed is 256 RPM with mud, without it half. */
    double power() { return on ? Math.min(1, Math.abs(getSpeed()) / 256) * (mud.getFluidAmount() >= Config.mudPerBlock() ? 1 : 0.5) : 0; }
    Direction front() { return getBlockState().getValue(RotaryTableBlock.HORIZONTAL_FACING); }

    private void news() { setChanged(); sendData(); }

    /** How deep a block is below the first one the head cut, or below the table if it has cut none yet. */
    int mouth(BlockPos p) {
        if (p.getY() > mouth || finished() && p.getY() > mouth - depth) mouth = p.getY(); // a new hole
        return mouth - p.getY();
    }

    /** From the head, every tick while it works. */
    void report(int depth, String why, String with) {
        told = seen = level.getGameTime();
        moor();
        boolean other = !why.equals(this.why) || depth != this.depth, end = finished() != why.equals("finished");
        this.depth = depth;
        this.why = why;
        this.with = with;
        if (other) news();
        if (end) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    /** From the head whenever it moves at all: here is where it is. */
    void passes(BlockPos p) {
        seen = level.getGameTime();
        if (p.getY() <= mouth) moor();
    }

    private void moor() {
        if (mooring != null && mooring.holds() || !(level instanceof net.minecraft.server.level.ServerLevel l) || !(Ports.where(level, worldPosition.relative(front())) instanceof Vec3 v)) return;
        // in the middle of its column and not between two blocks, or the string would not end up on whole blocks
        Vec3 to = BlockPos.containing(v).getCenter();
        mooring = dev.trey.tfmgpetro.arm.Mooring.hold(l, worldPosition.relative(front()), to);
        if (holds != (mooring != null)) { holds = mooring != null; news(); }
    }

    private void unmoor() {
        if (mooring != null) mooring.release();
        mooring = null;
        if (holds) { holds = false; news(); }
    }

    /** Whether some of the string that belongs to the ship is in the ground. */
    private boolean inHole() {
        if (mouth == Integer.MIN_VALUE) return false;
        BlockPos p = worldPosition.relative(front());
        for (int gap = 0; gap < 32; p = p.below()) {
            if (!DrillStringBlock.is(level.getBlockState(p))) { gap++; continue; }
            gap = 0;
            if (Ports.where(level, p) instanceof Vec3 v && v.y < mouth + 1) return true;
        }
        return false;
    }

    @Override public void remove() { if (mooring != null) mooring.release(); mooring = null; super.remove(); }
    @Override public void onChunkUnloaded() { super.onChunkUnloaded(); if (mooring != null) mooring.release(); mooring = null; }

    /** A block is through: the mud carries it up. */
    void cut(List<ItemStack> drops) {
        mud.drain(Config.mudPerBlock(), IFluidHandler.FluidAction.EXECUTE);
        for (ItemStack s : drops) {
            // into a chest, vault or hopper that touches the table, otherwise on the ground
            for (Direction d : Direction.values()) {
                if (s.isEmpty() || d == front()) continue;
                var h = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, worldPosition.relative(d), d.getOpposite());
                if (h != null) s = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(h, s, false);
            }
            if (!s.isEmpty()) Block.popResource(level, worldPosition.above(), s);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide || (level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        boolean string = DrillStringBlock.is(level.getBlockState(worldPosition.relative(front())));
        if (Ports.where(level, worldPosition) != null) {
            if (inHole()) { seen = level.getGameTime(); moor(); }
            else if (level.getGameTime() - seen > 200) unmoor();
        }
        if (level.getGameTime() - told < 30) return;
        if (finished()) { // stays so until a head starts another hole
            if (Ports.where(level, worldPosition) != null) leave();
            return;
        }
        String now = !string ? "ready" : depth > 0 && pressed() ? "stroke" : "push";
        if (why.equals(now) || why.equals("in_the_way")) return;
        why = now;
        news();
    }

    /** A piston head rests on the string: it has come as far as it goes, or was stopped on the way. */
    private boolean pressed() {
        BlockPos p = worldPosition.relative(front());
        for (int i = 0; i < 96 && DrillStringBlock.is(level.getBlockState(p)); i++) p = p.above();
        return level.getBlockState(p).getBlock() instanceof com.simibubi.create.content.contraptions.piston.MechanicalPistonHeadBlock;
    }

    /** A ship cannot fly on with its string in the ground: what is below the mouth stays there, as blocks of the world. */
    private void leave() {
        BlockPos p = worldPosition.relative(front());
        for (int gap = 0; gap < 64; p = p.below()) {
            if (!level.isLoaded(p)) return;
            BlockState s = level.getBlockState(p);
            if (!DrillStringBlock.is(s)) { gap++; continue; }
            gap = 0;
            if (!(Ports.where(level, p) instanceof Vec3 v)) return;
            BlockPos q = BlockPos.containing(v);
            if (q.getY() > mouth || !level.getBlockState(q).canBeReplaced()) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(q, s, Block.UPDATE_ALL);
        }
    }

    /** What comes up at the string. */
    void dust(Vec3 head) {
        if (level.random.nextInt(4) != 0) return;
        Vec3 v = Ports.world(level, worldPosition.relative(front()).getBottomCenter());
        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CLAY.defaultBlockState()), v.x + level.random.nextDouble() - 0.5, v.y + 0.2, v.z + level.random.nextDouble() - 0.5, 0, 0.1, 0);
        if (level.random.nextInt(5) == 0) level.playLocalSound(v.x, v.y, v.z, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.35F, 0.5F, false);
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(1); }

    /** Ponder and tests. */
    public void show(String why, int depth) { this.why = why; this.depth = depth; }
    String why() { return why + " " + with; }

    public Component status() {
        ChatFormatting c = drills() ? ChatFormatting.GREEN : finished() ? ChatFormatting.AQUA : ChatFormatting.YELLOW;
        return Component.translatable("tfmgpetro.table." + why, why.equals("in_the_way") ? with : depth).withStyle(c);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            dev.trey.tfmgpetro.GoggleText.line(t, dev.trey.tfmgpetro.GoggleText.action(status()));
            if (getSpeed() == 0) dev.trey.tfmgpetro.GoggleText.shaft(t, this, "back");
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        t.add(Component.literal("     ").append(status()));
        if (holds) t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.table.holds").withStyle(ChatFormatting.AQUA)));
        t.add(Component.literal("     ").append(mud.getFluidAmount() < Config.mudPerBlock() ? Component.translatable("tfmgpetro.table.no_mud").withStyle(ChatFormatting.GRAY) : Component.translatable("tfmgpetro.rig.mud", mud.getFluidAmount()).withStyle(ChatFormatting.GRAY)));
        super.addToGoggleTooltip(t, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.put("Mud", mud.writeToNBT(r, new CompoundTag()));
        t.putBoolean("On", on);
        t.putInt("Depth", depth);
        if (mouth != Integer.MIN_VALUE) t.putInt("Mouth", mouth);
        t.putString("Why", why);
        t.putString("With", with);
        if (client) t.putBoolean("Holds", holds);
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        mud.readFromNBT(r, t.getCompound("Mud"));
        on = !t.contains("On") || t.getBoolean("On");
        depth = t.getInt("Depth");
        mouth = t.contains("Mouth") ? t.getInt("Mouth") : Integer.MIN_VALUE;
        if (t.contains("Why")) why = t.getString("Why");
        with = t.getString("With");
        if (client) holds = t.getBoolean("Holds");
    }
}
