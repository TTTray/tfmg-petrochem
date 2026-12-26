package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.trey.tfmgpetro.unit.UnitBlockEntity;
import dev.trey.tfmgpetro.unit.UnitKind;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Draws every section of a unit. A lift only moves them, so nothing in the world has to be built anew. */
final class UnitRenderer implements BlockEntityRenderer<UnitBlockEntity>, Moving.Machine<UnitBlockEntity> {
    static final UnitRenderer IT = new UnitRenderer();
    static final Map<UnitKind, List<PartialModel>> PARTS = new EnumMap<>(UnitKind.class);
    private static final int WHITE = 0xFFFFFF;
    /** Most flanges of a size on one unit. Each has a ring behind it that shows by its colour what it is for. */
    private static final int SMALL = 11, BIG = 5;

    static {
        for (UnitKind k : UnitKind.values()) {
            if (k == UnitKind.COLUMN) { PARTS.put(k, List.of()); continue; } // stands there as blocks
            List<PartialModel> l = new ArrayList<>();
            String n = switch (k) { case COLUMN -> "column"; case QUENCH -> "quench"; case FURNACE -> "furnace"; case COOLING -> "cooling"; case TRAIN -> "train"; case EXCHANGER -> "exchanger"; case CHILLER -> "chiller"; default -> k.name().toLowerCase(java.util.Locale.ROOT); };
            if (k.tower) { // foundation, head, then two looks for every place a section can be
                l.add(part(n + "_base"));
                l.add(part(n + "_top"));
                for (int i = 0; i < k.most; i++) l.add(part(n + "_mid"));
                for (int i = 0; i < k.most; i++) l.add(part(n + "_plat"));
                if (k == UnitKind.QUENCH) for (int i = 0; i < k.most; i++) l.add(part(n + "_spray"));
            } else if (k.section == null) l.add(part(n));
            else { // both ends, the sections, then a fan for each cell or the stack
                l.add(part(n + "_left"));
                l.add(part(n + "_right"));
                for (int i = 0; i < k.most; i++) l.add(part(n + "_mid"));
                for (int i = 0; i < (k == UnitKind.COOLING ? k.most : k == UnitKind.TRAIN ? 0 : 1); i++) l.add(part(n + (k == UnitKind.COOLING ? "_fan" : "_stack")));
            }
            for (String s : new String[]{"small", "small_ring"}) for (int i = 0; i < SMALL; i++) l.add(part("nozzle_" + s));
            for (String s : new String[]{"big", "big_ring"}) for (int i = 0; i < BIG; i++) l.add(part("nozzle_" + s));
            for (int i = 0; i < BIG; i++) l.add(part("nozzle_blind"));
            PARTS.put(k, List.copyOf(l));
        }
    }

    private static PartialModel part(String n) { return Moving.part("unit_" + n); }

    @Override public void render(UnitBlockEntity u, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) { if (u instanceof dev.trey.tfmgpetro.unit.TowerBlockEntity t) TowerRenderer.draw(t, pose, buffers); else Moving.draw(u, partial, pose, buffers, this, PARTS.get(u.kind), PARTS.get(u.kind)); }
    @Override public int getViewDistance() { return 256; }
    @Override public boolean shouldRenderOffScreen(UnitBlockEntity u) { return true; }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(UnitBlockEntity u) { return u.getRenderBoundingBox(); }

    @Override
    public int light(UnitBlockEntity u) { return u.getLevel() == null ? 0xF000F0 : LevelRenderer.getLightColor(u.getLevel(), u.getBlockPos().relative(u.facing())); }

    @Override public boolean still(UnitBlockEntity u) { return u.shift == 0 && u.before == 0 && (u.kind != UnitKind.COOLING || u.getSpeed() == 0); }
    @Override public int version(UnitBlockEntity u) { return u.portsKey(); }

    @Override
    public void place(UnitBlockEntity u, float partial, PoseStack pose, Moving.Out to) {
        if (u.kind == UnitKind.COLUMN) return;
        UnitKind k = u.kind;
        int n = u.sections();
        float shift = net.minecraft.util.Mth.lerp(partial, u.before, u.shift), slide = u.sliding ? Math.abs(shift) / k.high * 4 : 0;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-u.facing().toYRot())); // the models look south
        pose.translate(-0.5, 0, -0.5 - (k.deep - 1) / 2.0);
        if (shift == 0) flanges(u, pose, to);
        if (k.section == null) pose.translate(k.wide % 2 == 0 ? -0.5 : 0, 0, 0); // four wide, so its middle lies between two blocks
        else if (!k.tower) { // a little room at both ends for the flanges
            float l = n * k.wide;
            pose.translate(0.25, 0, 0);
            pose.scale((l - 0.5F) / l, 1, 1);
        }
        if (k.tower) {
            to.put(0, WHITE, pose);
            boolean[] floors = floors(u);
            // Counted from the top: a new section comes in below and the others keep their platforms.
            for (int i = 0; i < n; i++) {
                boolean fresh = i == 0 && u.sliding;
                pose.pushPose();
                pose.translate(0, i * k.high + (fresh ? 0 : shift), fresh ? slide * 1.5 : 0);
                int look = floors[i] ? 1 : k == UnitKind.QUENCH && !crossed(u, i) ? 2 : 0;
                to.put(2 + i + look * k.most, WHITE, pose);
                pose.popPose();
            }
            if (n > 0) {
                pose.translate(0, n * k.high + shift, 0);
                to.put(1, WHITE, pose);
            }
        } else if (k.section == null) to.put(0, WHITE, pose);
        else {
            double mid = (k.wide - 1) / 2.0;
            for (int i = 0; i < n; i++) {
                boolean fresh = i == n - 1 && u.sliding;
                pose.pushPose();
                pose.translate(mid + i * k.wide, u.sliding ? 0 : shift, fresh ? slide : 0);
                to.put(2 + i, WHITE, pose);
                if (k == UnitKind.COOLING) {
                    pose.translate(0.5, 0, 0.5);
                    pose.mulPose(Axis.YP.rotationDegrees((AnimationTickHolder.getRenderTime(u.getLevel()) * u.getSpeed() * 0.3F + i * 25) % 360));
                    pose.translate(-0.5, 0, -0.5);
                    to.put(2 + k.most + i, WHITE, pose);
                }
                pose.popPose();
            }
            pose.translate(0, u.sliding ? 0 : shift, 0);
            int shown = u.sliding ? n - 1 : n;
            pose.pushPose();
            pose.translate(-0.5, 0, 0);
            to.put(0, WHITE, pose);
            pose.translate(shown * k.wide, 0, 0);
            to.put(1, WHITE, pose);
            pose.popPose();
            if (k == UnitKind.FURNACE) {
                pose.translate((shown * k.wide - 1) / 2.0, 0, 0);
                to.put(2 + k.most, WHITE, pose);
            }
        }
        pose.popPose();
    }

    /** Whether a flange lies where this section has its walkway or its copper band. */
    private static boolean crossed(UnitBlockEntity u, int section) {
        double low = section * u.kind.high + 1, high = low + 1.4;
        for (var p : u.ports()) if (p.u() < high && p.u() + (p.big() ? 2 : 1) > low) return true;
        return false;
    }

    /** Which sections have a walkway: every few, counted from the top; where a flange is in the way, the next free one. */
    private static boolean[] floors(UnitBlockEntity u) {
        int n = u.sections();
        boolean[] l = new boolean[n];
        boolean quench = u.kind == UnitKind.QUENCH;
        for (int down = quench ? 0 : 1; down < n; down += quench ? 3 : 4) for (int off : new int[]{0, -1, 1}) {
            int i = n - 1 - down + off;
            if (i <= 0 || i >= n || crossed(u, i) || l[i] || l[i - 1] || i + 1 < n && l[i + 1]) continue;
            l[i] = true;
            break;
        }
        return l;
    }

    private static void flanges(UnitBlockEntity u, PoseStack pose, Moving.Out to) {
        UnitKind k = u.kind;
        int first = PARTS.get(k).size() - 2 * SMALL - 3 * BIG, small = 0, big = 0;
        for (dev.trey.tfmgpetro.unit.UnitPort p : u.ports()) {
            if (p.big() ? big == BIG : small == SMALL) continue;
            boolean side = p.face() == dev.trey.tfmgpetro.unit.UnitPort.Face.LEFT || p.face() == dev.trey.tfmgpetro.unit.UnitPort.Face.RIGHT;
            double h = p.big() ? 0.5 : 0;
            boolean blind = false;
            if (p.big()) for (int c = 0; c < 4; c++) if (u.smallPipe(big, c) && small < SMALL) {
                blind = true;
                turn(k, p, side, side ? 0 : c % 2, c / 2, side ? c % 2 : 0, pose);
                to.put(first + small++, WHITE, pose);
                pose.popPose();
            }
            turn(k, p, side, side ? 0 : h, h, side ? h : 0, pose);
            int i = first + (p.big() ? 2 * SMALL + big + (blind ? 2 * BIG : 0) : small);
            to.put(i, WHITE, pose);
            to.put(first + (p.big() ? 2 * SMALL + BIG + big++ : SMALL + small++), p.role().color, pose);
            pose.popPose();
        }
    }

    /** Pushes. */
    private static void turn(UnitKind k, dev.trey.tfmgpetro.unit.UnitPort p, boolean side, double r, double h, double b, PoseStack pose) {
            pose.pushPose();
            pose.translate(k.left() + p.r() + r + 0.5, p.u() + h + 0.5, (k.deep - 1) / 2.0 - p.b() - b + 0.5);
            pose.mulPose(switch (p.face()) { case FRONT -> Axis.YP.rotationDegrees(0); case BEHIND -> Axis.YP.rotationDegrees(180); case RIGHT -> Axis.YP.rotationDegrees(90); case LEFT -> Axis.YP.rotationDegrees(-90); case TOP -> Axis.XP.rotationDegrees(-90); });
            pose.translate(-0.5, -0.5, -0.5);
    }

    /** Steam over the fans, thin smoke over the stack. */
    static void puff(UnitBlockEntity u) {
        if (u instanceof dev.trey.tfmgpetro.unit.TowerBlockEntity t) { TowerRenderer.gap(t); return; }
        if (!u.runs() && !(u.kind == UnitKind.FURNACE && u.heat() > 0.1F)) return;
        Minecraft mc = Minecraft.getInstance();
        var level = u.getLevel();
        if (mc.player == null || level != mc.level || u.kind != UnitKind.COOLING && u.kind != UnitKind.FURNACE || mc.player.distanceToSqr(u.getBlockPos().getCenter()) > 96 * 96) return;
        boolean low = dev.trey.tfmgpetro.ClientConfig.flames() == dev.trey.tfmgpetro.ClientConfig.FlareGraphics.LOW;
        var r = level.random;
        Vec3 right = Vec3.atLowerCornerOf(u.facing().getCounterClockWise().getNormal()), behind = Vec3.atLowerCornerOf(u.facing().getOpposite().getNormal());
        Vec3 o = Vec3.atBottomCenterOf(u.getBlockPos()).add(behind.scale((u.kind.deep - 1) / 2.0));
        if (u.kind == UnitKind.FURNACE) {
            if (r.nextInt(low ? 20 : 6) == 0) {
                Vec3 p = o.add(right.scale((u.sections() * u.kind.wide - 1) / 2.0)).add(0, 20, 0);
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, p.x, p.y, p.z, 0.01, 0.08, 0.01);
            }
            return;
        }
        for (int i = 0; i < u.sections(); i++) if (r.nextInt(low ? 24 : 5) == 0) {
            Vec3 p = o.add(right.scale(1.5 + i * 4)).add(r.nextDouble() * 2 - 1, 7.8, r.nextDouble() * 2 - 1);
            level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, p.x, p.y, p.z, 0.02, 0.18 + r.nextDouble() * 0.1, 0.02);
        }
    }
}
