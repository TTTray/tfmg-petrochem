package dev.trey.tfmgpetro.well;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.Near;
import dev.trey.tfmgpetro.arm.Ports;
import dev.trey.tfmgpetro.unit.Job;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Drills straight down, one block wide, and lines the hole with casing as it goes. How deep a hole is can be seen from its casing,
 * so another rig, or this one after a storm, goes on where the last one stopped.
 */
public class RigBlockEntity extends KineticBlockEntity {
    static final int GAP = 48, PER_PIPE = 8, MOST = 256;
    final FluidTank mud = new FluidTank(8000, f -> f.is(Job.of("drilling_mud", 1).getFluid())) { @Override protected void onContentsChanged() { setChanged(); } };
    ItemStack bit = ItemStack.EMPTY;
    int pipes, casing;
    private boolean on = true;
    /** The hole: its column, the highest block of it and the next one to go. */
    @Nullable private BlockPos mouth;
    private int next;
    private double done;
    private String why = "";
    private String with = "";
    /** Blocks from the rig down to the mouth, for the renderer; and how deep it is. */
    public float gap;
    public int depth;
    private boolean finished;

    /** Screenshot test only. */
    static final java.util.Set<RigBlockEntity> ALL = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public RigBlockEntity(BlockPos p, BlockState s) {
        super(Wells.RIG_ENTITY.get(), p, s);
        if (Boolean.getBoolean("tfmgpetro.shots")) ALL.add(this);
    }

    public boolean drills() { return why.equals("drills"); }
    public boolean on() { return on; }
    public int depth() { return depth; }

    /** Where the drill comes out below, in the world. */
    private Vec3 spot() {
        Vec3 ship = Ports.where(level, worldPosition);
        return ship == null ? worldPosition.getCenter() : ship;
    }

    // ---- hands and hoppers

    private int put(ItemStack s, boolean simulate) {
        int n;
        if (s.is(Wells.PIPE.get())) { n = Math.min(s.getCount(), MOST - pipes); if (!simulate) pipes += n; }
        else if (s.is(Wells.CASING_ITEM.get())) { n = Math.min(s.getCount(), 2 * MOST - casing); if (!simulate) casing += n; }
        else if (s.is(Wells.BIT.get()) && bit.isEmpty()) { n = 1; if (!simulate) bit = s.copyWithCount(1); }
        else return 0;
        if (!simulate && n > 0) { setChanged(); sendData(); }
        return n;
    }

    boolean take(ItemStack s, Player p) {
        if (!s.is(Wells.PIPE.get()) && !s.is(Wells.CASING_ITEM.get()) && !s.is(Wells.BIT.get())) return false;
        if (level.isClientSide) return true;
        s.consume(put(s, false), p);
        p.displayClientMessage(status(), true);
        return true;
    }

    void giveBack(Player p) {
        for (ItemStack s : contents()) p.getInventory().placeItemBackInInventory(s);
        clearOut();
    }

    void drop() {
        for (ItemStack s : contents()) Block.popResource(level, worldPosition, s);
        clearOut();
    }

    private void clearOut() {
        bit = ItemStack.EMPTY;
        pipes = casing = 0;
        setChanged();
        sendData();
    }

    private List<ItemStack> contents() {
        List<ItemStack> l = new java.util.ArrayList<>();
        if (!bit.isEmpty()) l.add(bit.copy());
        for (int n = pipes; n > 0; n -= 64) l.add(new ItemStack(Wells.PIPE.get(), Math.min(64, n)));
        for (int n = casing; n > 0; n -= 64) l.add(new ItemStack(Wells.CASING_ITEM.get(), Math.min(64, n)));
        return l;
    }

    void toggle(Player p) {
        if (finished) { finished = false; mouth = null; }
        else on = !on;
        changed();
        p.displayClientMessage(status(), true);
    }

    public void set(boolean on) { if (this.on != on) { this.on = on; changed(); } }

    private void changed() { setChanged(); sendData(); }

    final IItemHandler hatch = new IItemHandler() {
        @Override public int getSlots() { return 3; }
        @Override public ItemStack getStackInSlot(int i) { return i == 0 ? bit : i == 1 ? new ItemStack(Wells.PIPE.get(), Math.min(64, pipes)) : new ItemStack(Wells.CASING_ITEM.get(), Math.min(64, casing)); }
        @Override public ItemStack insertItem(int i, ItemStack s, boolean simulate) { return isItemValid(i, s) ? s.copyWithCount(s.getCount() - put(s, simulate)) : s; }
        @Override public ItemStack extractItem(int i, int n, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int i) { return i == 0 ? 1 : 64; }
        @Override public boolean isItemValid(int i, ItemStack s) { return s.is(i == 0 ? Wells.BIT.get() : i == 1 ? Wells.PIPE.get() : Wells.CASING_ITEM.get()); }
    };

    // ---- drilling

    @Override
    public void tick() {
        super.tick();
        if (level.isClientSide) { if (drills()) dust(); return; }
        if (drills()) turn();
        if ((level.getGameTime() + worldPosition.hashCode()) % 20 != 0) return;
        String was = why;
        look();
        if (!was.equals(why) || Near.anybody(level, worldPosition) || drills()) sendData();
    }

    private void say(String s) { say(s, ""); }
    private void say(String s, String with) { why = s; this.with = with; }

    /** Once a second: is everything there, and is the hole still below? */
    void look() {
        if (finished) { say("finished"); return; }
        if (!on) { say("held"); return; }
        Vec3 v = spot();
        if (mouth != null && Math.hypot(v.x - mouth.getX() - 0.5, v.z - mouth.getZ() - 0.5) > 1.6) { mouth = null; done = 0; }
        if (mouth == null && !find(v)) return;
        gap = (float) Math.max(0, v.y - 0.5 - mouth.getY() - 1);
        BlockPos p = mouth.atY(next);
        if (!level.isLoaded(p)) { say("waits"); return; }
        depth = mouth.getY() - next;
        BlockState s = level.getBlockState(p);
        if (getSpeed() == 0) say("no_rotation");
        else if (bit.isEmpty()) say("no_bit");
        else if (casing == 0) say("no_casing");
        else if (pipes * PER_PIPE < depth + 1) say("no_pipe", String.valueOf(depth / PER_PIPE + 1));
        else if (next > level.getMinBuildHeight() && !natural(s, p)) say("in_the_way", s.getBlock().getName().getString() + " at " + p.toShortString());
        else say("drills");
    }

    /** The first thing below, and how far down it is lined already. */
    private boolean find(Vec3 v) {
        BlockPos p = BlockPos.containing(v.x, v.y - 1, v.z), top = p;
        if (!level.isLoaded(p)) { say("waits"); return false; }
        for (int i = 0; i < GAP && level.getBlockState(top).canBeReplaced() && level.getFluidState(top).isEmpty(); i++) top = top.below();
        if (level.getBlockState(top).canBeReplaced() && level.getFluidState(top).isEmpty()) { say("too_high"); return false; }
        if (level.getBlockState(top).is(Wells.WELLHEAD.get())) { say("is_well"); return false; }
        int y = top.getY();
        while (y > level.getMinBuildHeight() && level.getBlockState(top.atY(y)).is(Wells.CASING.get())) y--;
        if (y == level.getMinBuildHeight() && Wells.isDeposit(level.getBlockState(top.atY(y))) && y < top.getY()) { mouth = top; next = y; head(); say("finished"); finished = true; return false; }
        mouth = top.immutable();
        next = y;
        done = 0;
        return true;
    }

    /** Nothing that somebody has built, and nothing with something in it. */
    private boolean natural(BlockState s, BlockPos p) {
        if (Wells.isDeposit(s) || s.is(Blocks.BEDROCK)) return true;
        return level.getBlockEntity(p) == null && (s.isAir() || s.canBeReplaced() || !level.getFluidState(p).isEmpty() && s.getCollisionShape(level, p).isEmpty() || s.is(Wells.DRILLABLE) && s.getDestroySpeed(level, p) >= 0);
    }

    private void turn() {
        BlockPos p = mouth.atY(next);
        if (!level.isLoaded(p)) return;
        BlockState s = level.getBlockState(p);
        boolean bed = s.is(Blocks.BEDROCK);
        // Stone is 1.5; soft ground goes faster, deepslate and bedrock take their time.
        double hard = bed ? 8 : Math.clamp(s.getDestroySpeed(level, p) / 1.5, 0.3, 4);
        done += Config.drillSpeed() / 20 * Math.min(1, Math.abs(getSpeed()) / 256) * (mud.getFluidAmount() >= Config.mudPerBlock() ? 1 : 0.25) / hard;
        for (int i = 0; i < 8 && done >= 1 && drills(); i++) { done -= 1; step(); }
    }

    /** One block further. */
    void step() {
        ServerLevel l = (ServerLevel) level;
        BlockPos p = mouth.atY(next);
        BlockState s = l.getBlockState(p);
        if (next > l.getMinBuildHeight() && !natural(s, p)) { look(); return; }
        boolean bed = s.is(Blocks.BEDROCK), deposit = Wells.isDeposit(s);
        mud.drain(Config.mudPerBlock(), IFluidHandler.FluidAction.EXECUTE);
        bit.hurtAndBreak(bed ? 10 : 1, l, null, x -> l.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1, 0.8F));
        if (next <= l.getMinBuildHeight() || deposit) {
            if (!deposit) {
                Field f = Field.at(l, p.getX(), p.getZ());
                l.setBlock(p, (f.oil() > 0 && !f.tight() && Wells.deposit() != Blocks.AIR ? Wells.deposit() : Wells.TAPPED.get()).defaultBlockState(), Block.UPDATE_ALL);
            }
            head();
            finished = true;
            say("finished");
            l.playSound(null, mouth, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2, 0.5F);
            changed();
            return;
        }
        l.setBlock(p, Wells.CASING.get().defaultBlockState(), Block.UPDATE_ALL);
        casing--;
        next--;
        depth++;
        setChanged();
        if (bit.isEmpty() || casing == 0 || pipes * PER_PIPE < depth + 1) look();
    }

    /** Above the ground if there is room below the rig, else on top of the casing in the ground. */
    private void head() {
        BlockPos up = mouth.above(), at = level.getBlockState(up).canBeReplaced() && level.getFluidState(up).isEmpty() ? up : mouth;
        if (level.getBlockState(at).is(Wells.WELLHEAD.get())) return;
        level.setBlock(at, Wells.WELLHEAD.get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof WellheadBlockEntity w) w.bottom(next);
    }

    /** What comes up at the mouth. */
    private void dust() {
        if (level.random.nextInt(4) != 0) return;
        Vec3 v = spot();
        BlockPos p = BlockPos.containing(v.x, v.y - gap - 1.2, v.z);
        BlockState s = level.getBlockState(p);
        if (s.isAir()) return;
        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CLAY.defaultBlockState()), v.x + level.random.nextDouble() - 0.5, p.getY() + 1.1, v.z + level.random.nextDouble() - 0.5, 0, 0.15, 0);
        if (level.random.nextInt(5) == 0) level.playLocalSound(v.x, v.y - gap, v.z, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.35F, 0.5F, false);
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).expandTowards(0, -GAP - 1, 0); }

    // ---- what it says

    public Component status() {
        ChatFormatting c = drills() ? ChatFormatting.GREEN : finished ? ChatFormatting.AQUA : ChatFormatting.YELLOW;
        return (why.equals("drills") ? Component.translatable("tfmgpetro.rig.drills", depth, mouth == null ? 0 : mouth.getY() - level.getMinBuildHeight()) : Component.translatable("tfmgpetro.rig." + (why.isEmpty() ? "waits" : why), with)).withStyle(c);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        t.add(Component.literal("    ").append(getBlockState().getBlock().getName()));
        if (!dev.trey.tfmgpetro.GoggleText.all(sneaking)) {
            dev.trey.tfmgpetro.GoggleText.line(t, dev.trey.tfmgpetro.GoggleText.action(status()));
            if (getSpeed() == 0) dev.trey.tfmgpetro.GoggleText.shaft(t, this, "side");
            dev.trey.tfmgpetro.GoggleText.compact(t);
            return true;
        }
        t.add(Component.literal("     ").append(status()));
        t.add(Component.literal("     ").append(Component.translatable("tfmgpetro.rig.has", pipes, casing, bit.isEmpty() ? 0 : 100 * (bit.getMaxDamage() - bit.getDamageValue()) / bit.getMaxDamage()).withStyle(ChatFormatting.GRAY)));
        t.add(Component.literal("     ").append(mud.getFluidAmount() < Config.mudPerBlock() ? Component.translatable("tfmgpetro.rig.no_mud").withStyle(ChatFormatting.YELLOW) : Component.translatable("tfmgpetro.rig.mud", mud.getFluidAmount()).withStyle(ChatFormatting.GRAY)));
        super.addToGoggleTooltip(t, sneaking);
        return true;
    }

    @Override
    protected void write(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.write(t, r, client);
        t.put("Mud", mud.writeToNBT(r, new CompoundTag()));
        t.put("Bit", bit.saveOptional(r));
        t.putInt("Pipes", pipes);
        t.putInt("Casing", casing);
        t.putBoolean("On", on);
        t.putBoolean("Finished", finished);
        if (mouth != null) t.putLong("Mouth", mouth.asLong());
        if (!client) return;
        t.putString("Why", why);
        t.putString("With", with);
        t.putFloat("Gap", gap);
        t.putInt("Depth", finished ? 0 : depth); // then the string is up again
    }

    @Override
    protected void read(CompoundTag t, HolderLookup.Provider r, boolean client) {
        super.read(t, r, client);
        mud.readFromNBT(r, t.getCompound("Mud"));
        bit = ItemStack.parseOptional(r, t.getCompound("Bit"));
        pipes = t.getInt("Pipes");
        casing = t.getInt("Casing");
        on = !t.contains("On") || t.getBoolean("On");
        finished = t.getBoolean("Finished");
        if (!client) return; // the hole is found again by its casing
        mouth = t.contains("Mouth") ? BlockPos.of(t.getLong("Mouth")) : null;
        why = t.getString("Why");
        with = t.getString("With");
        gap = t.getFloat("Gap");
        depth = t.getInt("Depth");
    }

    /** Ponder and tests. */
    public void show(String why, float gap, int depth) { this.why = why; this.gap = gap; this.depth = depth; }
    String why() { return why + " " + with; }
    @Nullable BlockPos mouth() { return mouth; }
}
