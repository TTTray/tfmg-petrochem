package dev.trey.tfmgpetro.flare;

import dev.trey.tfmgpetro.Config;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;

/**
 * Burns whatever arrives the moment it arrives. Nothing is stored, so any number of different fluids can come in through
 * different pipes at once. The more it gets, the bigger the flame.
 */
public class FlareCapBlockEntity extends BlockEntity implements IFluidHandler {
    private static final int WINDOW = 10, STAY_LIT = 100;
    static final int MAX_STACK = 256;
    private static final List<TagKey<Fluid>> FUEL = List.of(tag("tfmg", "flammable"), tag("c", "fuel"), tag(TfmgPetro.MODID, "burns"),
            tag(TfmgPetro.MODID, "explosive"));
    private long window;
    private int burnt;
    private int sinceFed = STAY_LIT;
    private int intensity;

    public FlareCapBlockEntity(BlockPos pos, BlockState state) { super(Flares.CAP_ENTITY.get(), pos, state); }

    private static TagKey<Fluid> tag(String ns, String path) { return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath(ns, path)); }

    static boolean burns(FluidStack f) { return !f.isEmpty() && FUEL.stream().anyMatch(f::is); }

    public int intensity() { return intensity; }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int i) { return FluidStack.EMPTY; }
    @Override public int getTankCapacity(int i) { return Config.flareMaxPerTick() * WINDOW; }
    @Override public boolean isFluidValid(int i, FluidStack f) { return burns(f); }
    @Override public FluidStack drain(FluidStack f, FluidAction a) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(int n, FluidAction a) { return FluidStack.EMPTY; }

    /** The limit counts over half a second, so sources that deliver in gulps get the full rate too. */
    @Override
    public int fill(FluidStack f, FluidAction action) {
        if (level == null || !burns(f)) return 0;
        long now = level.getGameTime() / WINDOW;
        int used = now == window ? burnt : 0;
        int taken = Math.min(f.getAmount(), Math.max(0, getTankCapacity(0) - used));
        if (action.execute() && taken > 0) {
            window = now;
            burnt = used + taken;
        }
        return taken;
    }

    /** 1 for a pilot light, 15 at full burn. */
    static int intensityOf(int perWindow) {
        return perWindow <= 0 ? 0 : (int) Math.clamp(Math.round(1 + 14 * Math.sqrt((double) perWindow / WINDOW / Config.flareMaxPerTick())), 1, 15);
    }

    void serverTick() {
        long time = level.getGameTime();
        if (time % WINDOW != 0 || !(level instanceof ServerLevel server)) return;
        update(server, window == time / WINDOW - 1 ? burnt : 0);
    }

    void update(ServerLevel server, int fed) {
        int next = intensityOf(fed);
        sinceFed = fed > 0 ? 0 : Math.min(STAY_LIT, sinceFed + WINDOW);
        // Die down slowly: pumps deliver unevenly, and relighting a tall stack is the only costly thing here.
        if (next < intensity) next = sinceFed >= STAY_LIT ? 0 : Math.max(1, Math.max(next, intensity - 1));
        if (next != intensity) {
            intensity = next;
            setChanged();
            FlareLights.of(server).set(worldPosition, intensity, getBlockState().getValue(FlareCapBlock.WIDE));
            int glow = FlareStackBlock.glowOf(next);
            if (getBlockState().getValue(FlareStackBlock.GLOW) != glow) {
                level.setBlock(worldPosition, getBlockState().setValue(FlareStackBlock.GLOW, glow), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                lightColumn(server, worldPosition, glow);
            }
        }
        if (intensity == 0) return;
        if (Config.flareHurts()) {
            double r = 0.5 + intensity / 8.0;
            AABB flame = new AABB(worldPosition.above()).inflate(r, 0, r).expandTowards(0, intensity, 0);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, flame)) e.igniteForSeconds(5);
        }
    }

    static void lightColumn(ServerLevel level, BlockPos cap, int glow) {
        BlockPos.MutableBlockPos p = cap.mutable();
        for (int i = 0; i < MAX_STACK; i++) {
            BlockState s = level.getBlockState(p.move(0, -1, 0));
            if (!(s.getBlock() instanceof FlareStackBlock)) return;
            if (s.getValue(FlareStackBlock.GLOW) != glow) level.setBlock(p, s.setValue(FlareStackBlock.GLOW, glow), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider r) {
        super.saveAdditional(tag, r);
        tag.putInt("Intensity", intensity);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider r) {
        super.loadAdditional(tag, r);
        intensity = Math.clamp(tag.getInt("Intensity"), 0, 15);
        sinceFed = 0;
    }
}
