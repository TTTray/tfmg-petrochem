package dev.trey.tfmgpetro.leak;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A leak as a client knows it. */
public final class Shown {
    /** Empty as long as nothing leaks close by; then neither the renderer nor the particles do anything. */
    public static final Map<Integer, Shown> ALL = new HashMap<>();
    public final Level level;
    public BlockPos core;
    public FluidStack of;
    public List<Spill.Hole> holes = List.of();
    public final List<Spill.Jet> jets = new ArrayList<>();
    public long[] from;
    public boolean burns, wild;
    public int area;
    /** Blocks it covers on the screen: runs after what the server says. */
    public float size;
    public Cells cells;
    public long looked;
    public final Flames flames = new Flames();
    public boolean refreshFire, low;
    /** Cached surface and visible block count. */
    public float[] mesh;
    public int meshFor = -1;

    private final int id;
    private Shown(Level level, int id) { this.level = level; this.id = id; }
    public int id() { return id; }

    static void take(Level l, Leaks.Show s) {
        if (!s.data().contains("Core")) { if (ALL.get(s.id()) instanceof Shown x) { x.area = 0; x.jets.clear(); x.holes = List.of(); x.burns = false; x.refreshFire = true; } return; } // the last bit dries up on the screen
        Shown x = ALL.computeIfAbsent(s.id(), i -> new Shown(l, i));
        if (x.level != l) ALL.put(s.id(), x = new Shown(l, s.id()));
        apply(x, s.data());
    }

    private static void apply(Shown x, CompoundTag t) {
        Level l = x.level;
        BlockPos core = BlockPos.of(t.getLong("Core"));
        if (!core.equals(x.core) || x.wild != t.getBoolean("Wild")) x.cells = null;
        x.core = core;
        FluidStack f = FluidStack.parseOptional(l.registryAccess(), t.getCompound("Of"));
        if (!f.isEmpty() || x.of == null) x.of = f;
        long[] from = t.getLongArray("From");
        if (x.from == null || !java.util.Arrays.equals(from, x.from) && from.length > 0) { x.from = from; x.cells = null; }
        x.wild = t.getBoolean("Wild");
        boolean burns = t.contains("GroundFire") ? t.getBoolean("GroundFire") : t.getInt("Burning") > 0;
        x.refreshFire |= burns != x.burns || t.contains("Jets");
        x.burns = burns;
        x.area = t.getInt("Area");
        if (t.contains("Holes")) x.holes = Spill.holes(t);
        if (!t.contains("Jets")) return;
        x.jets.clear();
        for (Tag j : t.getList("Jets", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) j;
            x.jets.add(new Spill.Jet(Spill.at(c), Spill.out(c), c.getFloat("Range"), c.getFloat("Fall"), c.getFloat("Wide"), FluidStack.parseOptional(l.registryAccess(), c.getCompound("Of")), c.getBoolean("Burns")));
        }
    }

    /** Self-test only. A new watcher gets everything, an area update leaves the lists alone. */
    public static boolean testSync(Spill s) {
        var r = s.level.registryAccess();
        Shown view = new Shown(s.level, s.id);
        apply(view, s.write(r, true));
        CompoundTag delta = s.update(r);
        apply(view, delta);
        return !delta.contains("Holes") && !delta.contains("Jets") && view.holes.equals(s.holes)
                && view.jets.size() == s.jets().size() && view.jets.getFirst().wide() == s.jets().getFirst().wide();
    }

    static boolean hole(Vec3 at) {
        for (Shown s : ALL.values()) for (Spill.Hole h : s.holes) if (h.at().distanceToSqr(at) < 1.5 * 1.5) return true;
        return false;
    }

    /** For the goggles: how many holes there are, and what to do about them. */
    public static void tell(List<Component> t, AABB machine) {
        if (ALL.isEmpty()) return;
        for (Shown s : ALL.values()) if (machine.contains(s.core.getCenter())) {
            if (s.area > 0 && !s.of.isEmpty()) t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.leak.spill", s.of.getHoverName()).withStyle(ChatFormatting.GRAY)));
            if (s.holes.isEmpty()) continue;
            t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.leak.holes", s.holes.size()).withStyle(ChatFormatting.RED)));
            t.add(Component.literal("    ").append(Component.translatable("tfmgpetro.leak.how").withStyle(ChatFormatting.GRAY)));
        }
    }
}
