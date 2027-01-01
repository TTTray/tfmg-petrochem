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
    /** Around the place where the shaft goes in. */
    static final net.minecraft.client.resources.model.ModelResourceLocation BEARING = BigPumpRenderer.model("shaft_bearing"), DRIVE = BigPumpRenderer.model("tower_drive");
    private static final PartialModel WHEEL = Moving.part("unit_furnace_wheel");
    static final Map<UnitKind, List<PartialModel>> PARTS = new EnumMap<>(UnitKind.class);
    /** Those tools/plant_models.py makes a plain one of, see PLAIN there. */
    private static final java.util.Set<String> SIMPLE = java.util.Set.of("big_motor", "furnace_mid", "furnace_left", "furnace_right", "furnace_stack", "big_furnace_mid", "big_furnace_left", "big_furnace_right", "big_furnace_stack", "cooling_mid", "cooling_left", "cooling_right", "cooling_fan", "cooling_ring", "cooling_open", "cooling_in", "train_mid", "train_drum", "train_left", "train_right", "chiller", "exchanger", "separator",
            "expander", "coldbox", "vaporizer", "treatment", "electrolyzer", "generator", "small_generator", "transformer", "big_transformer", "line_transformer", "nozzle_small", "nozzle_big", "nozzle_blind", "tw3_leaf-none_1", "tw3_leaf-up_1", "tw3_leaf-down_1");
    /** The same without bolts and small edges. */
    static final Map<UnitKind, List<PartialModel>> FAR = new EnumMap<>(UnitKind.class);
    private static final Map<PartialModel, PartialModel> PLAIN = new java.util.HashMap<>();
    private static final int WHITE = 0xFFFFFF;
    /** Most flanges of a size on one unit. Each has a ring behind it that shows by its colour what it is for. */
    private static final int SMALL = 11;

    /** Pieces of the door: for one block, the lower and the upper of two. The upper one has no bar. */
    private static final String[] DOOR = {"frame-none", "leaf-none", "bolted-none", "free-none", "frame-up", "leaf-up", "bolted-up", "free-up", "frame-down", "leaf-down"};
    private static final int NOZZLES = 2 * SMALL, DOORS = DOOR.length + 6;

    static {
        for (UnitKind k : UnitKind.values()) {
            if (k.walls()) { PARTS.put(k, List.of()); FAR.put(k, List.of()); continue; } // stands there as blocks
            List<PartialModel> l = new ArrayList<>();
            String n = k == UnitKind.TRAIN ? "train" : k.name().toLowerCase(java.util.Locale.ROOT);
            if (k.tower) { // foundation, head, then two looks for every place a section can be
                l.add(part(n + "_base"));
                l.add(part(n + "_top"));
                for (int i = 0; i < k.most; i++) l.add(part(n + "_mid"));
                for (int i = 0; i < k.most; i++) l.add(part(n + "_plat"));
            } else if (k.section == null) l.add(part(n));
            else { // both ends, the sections, then what stands upright and round: a stack, a drum for each section or a fan and its ring for each cell, whose insides come last
                l.add(part(n + "_left"));
                l.add(part(n + "_right"));
                for (int i = 0; i < k.most; i++) l.add(part(n + "_mid"));
                if (k.furnace()) { l.add(part(n + "_stack")); l.add(part(n + "_feed")); }
                else for (String s : k == UnitKind.TRAIN ? new String[]{"_drum"} : new String[]{"_fan", "_ring", "_in"}) for (int i = 0; i < k.most; i++) l.add(part(n + s));
                if (k == UnitKind.COOLING) l.add(part(n + "_open"));
            }
            var kit = dev.trey.tfmgpetro.unit.Site.kit(k); // of the section that is being built: the slices of its walls, its parts, and what it stands on
            for (int y = 0; y < kit.walls(); y++) l.add(part(n + "_l" + y));
            for (int i = 0; i < kit.parts().size(); i++) l.add(part(n + "_p" + i));
            l.add(part(kit.walls() > 0 ? "twloose_base" : n + "_skid"));
            for (String s : new String[]{"neck", "neck2", "tubes", "tubes2", "pass"}) l.add(part("door_" + s));
            for (String s : DOOR) l.add(part("tw3_" + s + "_1"));
            for (String s : new String[]{"small", "small_ring"}) for (int i = 0; i < SMALL; i++) l.add(part(s.equals("small") && k == UnitKind.COOLING ? "nozzle_stub" : s.equals("small") && k == UnitKind.EXCHANGER && i < 2 ? "nozzle_short" : "nozzle_" + s)); // one can go in there; at the ends of a round shell a long neck comes out below
            PARTS.put(k, List.copyOf(l));
            FAR.put(k, l.stream().map(x -> PLAIN.getOrDefault(x, x)).toList());
        }
    }

    /** The door where {@link dev.trey.tfmgpetro.unit.Site} has it, on a short neck out of the wall. */
    private static void door(UnitBlockEntity u, float partial, PoseStack pose, Moving.Out to) {
        var w = dev.trey.tfmgpetro.unit.Site.way(u.kind);
        if (w == null || u.door() == 0 || u.sections() == 0) return;
        int first = PARTS.get(u.kind).size() - NOZZLES - DOORS + 1;
        boolean two = w.tall() == 2, behind = w.face() == dev.trey.tfmgpetro.unit.UnitPort.Face.BEHIND;
        pose.pushPose();
        pose.translate(u.kind.left() + w.r() + 0.5 + w.right() / 16, w.u() + w.up() / 16, (behind ? -1 : 1) * (u.kind.deep - 1) / 2.0 + 0.5);
        if (!behind) pose.mulPose(Axis.YP.rotationDegrees(180)); // the door itself looks north
        pose.translate(0, 0, -(8 - w.inset() - 2.5 * w.size()) / 16);
        pose.scale((float) w.size(), (float) w.size(), (float) w.size());
        pose.translate(-0.5, 0, -0.5);
        boolean walk = u.kind == UnitKind.COOLING; // the others only show what is inside, right behind the door
        to.put(first + (walk ? 4 : two ? 1 : 0), WHITE, pose);
        if (u.insides() > 0 && !walk) to.put(first + (two ? 3 : 2), WHITE, pose);
        int d = first + 5 + (two ? 4 : 0);
        float swing = net.minecraft.util.Mth.lerp(partial, Math.max(0, u.swung), Math.max(0, u.swing));
        boolean bolted = u.door() == 2 && swing == 0; // the bar goes on once it is shut
        to.put(d, WHITE, pose);
        if (two) { pose.translate(0, 1, 0); to.put(first + 5 + 8, WHITE, pose); pose.translate(0, -1, 0); }
        if (bolted) to.put(d + 2, WHITE, pose);
        // round the hinges, which are where tools/plant_models.py has them
        pose.translate(0.5 + 6.6 / 16, 0, 0.5 - 6.0 / 16);
        pose.mulPose(Axis.YP.rotationDegrees(-105 * swing));
        pose.translate(-0.5 - 6.6 / 16, 0, -0.5 + 6.0 / 16);
        to.put(d + 1, WHITE, pose);
        if (!bolted) to.put(d + 3, WHITE, pose);
        if (two) { pose.translate(0, 1, 0); to.put(first + 5 + 9, WHITE, pose); }
        pose.popPose();
    }

    private static PartialModel part(String n) {
        PartialModel m = Moving.part("unit_" + n);
        if (SIMPLE.contains(n)) PLAIN.put(m, Moving.part("unit_" + n + "_far"));
        return m;
    }

    @Override public void render(UnitBlockEntity u, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (u instanceof dev.trey.tfmgpetro.unit.TowerBlockEntity t) TowerRenderer.draw(t, pose, buffers);
        boolean tower = u instanceof dev.trey.tfmgpetro.unit.TowerBlockEntity;
        if ((tower || u.sections() > 0) && u.kind.shaft()) {
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-u.drive().toYRot()));
            pose.translate(-0.5, 0, -0.5);
            int l = light(u);
            if (u.kind.furnace()) { // the wheel of its fan, behind the grille
                pose.translate(0.5, 0.5, 0.5);
                pose.mulPose(Axis.ZP.rotationDegrees((AnimationTickHolder.getRenderTime(u.getLevel()) * u.getSpeed() * 0.3F * (u.drive().getAxisDirection() == net.minecraft.core.Direction.AxisDirection.POSITIVE ? 1 : -1)) % 360));
                pose.translate(-0.5, -0.5, -0.5);
                Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(net.minecraft.client.renderer.RenderType.cutout()), null, WHEEL.get(), 1, 1, 1, l, overlay, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, net.minecraft.client.renderer.RenderType.cutout());
            } else BigPumpRenderer.draw(tower ? DRIVE : BEARING, pose, buffers, l, overlay);
            pose.popPose();
            RigRenderer.shaft(u, u.drive(), pose, buffers, l);
        }
        if (u instanceof dev.trey.tfmgpetro.unit.TowerBlockEntity) return;
        if (u instanceof dev.trey.tfmgpetro.unit.ElectricBlockEntity e && e.generator() && u.getLevel() != null && (u.getLevel() != Minecraft.getInstance().level || Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(u.getBlockPos().getCenter()) < 96 * 96)) for (var p : e.joints()) {
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-u.facing().toYRot()));
            pose.translate(u.kind.left() + p.r(), p.u(), -p.b());
            pose.mulPose(Axis.YP.rotationDegrees(switch (p.face()) { case RIGHT -> 90; case LEFT -> -90; case BEHIND -> 180; default -> 0; }));
            pose.translate(-0.5, 0, -0.5);
            BigPumpRenderer.draw(PylonRenderer.STUB_LONG, pose, buffers, light(u), overlay);
            pose.popPose();
        }
        if (!dev.engine_room.flywheel.api.visualization.VisualizationManager.supportsVisualization(u.getLevel())) Moving.draw(u, partial, pose, buffers, this, PARTS.get(u.kind), FAR.get(u.kind));
    }
    @Override public int getViewDistance() { return 256; }
    @Override public boolean shouldRenderOffScreen(UnitBlockEntity u) { return true; }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(UnitBlockEntity u) { return u.getRenderBoundingBox(); }

    @Override
    public int light(UnitBlockEntity u) { return u.getLevel() == null ? 0xF000F0 : LevelRenderer.getLightColor(u.getLevel(), u.getBlockPos().relative(u.drive())); }

    @Override public boolean still(UnitBlockEntity u) { return u.shift == 0 && u.before == 0 && u.swing == u.swung && (u.kind != UnitKind.COOLING || u.getSpeed() == 0); }
    @Override public int version(UnitBlockEntity u) { return u.portsKey(); }

    @Override
    public void place(UnitBlockEntity u, float partial, PoseStack pose, Moving.Out to) {
        if (u.kind.walls()) return;
        UnitKind k = u.kind;
        int n = u.sections();
        float shift = net.minecraft.util.Mth.lerp(partial, u.before, u.shift), slide = u.sliding ? Math.abs(shift) / k.high * 4 : 0;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-u.facing().toYRot())); // the models look south
        pose.translate(-0.5, 0, -0.5 - (k.deep - 1) / 2.0);
        if (shift == 0) { flanges(u, pose, to); door(u, partial, pose, to); }
        var kit = dev.trey.tfmgpetro.unit.Site.kit(k);
        int base = PARTS.get(k).size() - NOZZLES - DOORS, pieces = base - kit.parts().size(), slices = pieces - kit.walls();
        if (n == 0 && kit.walls() > 0 && u.layers() == 0) { // the foundation alone, until the rest of the first layer hides it
            pose.pushPose(); pose.translate(0, 0, (k.deep - 1) / 2.0); to.put(base, WHITE, pose); pose.popPose();
        }
        if (n < k.most && u.started()) {
            pose.pushPose();
            if (k.tower) pose.translate(0, n * k.high, 0); else pose.translate(k.section == null ? k.wide % 2 == 0 ? -0.5 : 0 : (k.wide - 1) / 2.0 + n * k.wide, 0, 0);
            for (int y = 0; y < Math.min(u.layers(), kit.walls()); y++) to.put(slices + y, WHITE, pose);
            for (int i = 0; i < kit.parts().size(); i++) if ((u.pieces() >> i & 1) != 0) to.put(pieces + i, WHITE, pose);
            if (kit.walls() == 0) to.put(base, WHITE, pose);
            pose.popPose();
        }
        if (n == 0) { pose.popPose(); return; }
        if (k.section == null) pose.translate(k.wide % 2 == 0 ? -0.5 : 0, 0, 0); // four wide, so its middle lies between two blocks
        else if (!k.tower) pose.translate(0.25, 0, 0); // a little room at both ends for the flanges
        if (k.tower) {
            to.put(0, WHITE, pose);
            boolean[] floors = floors(u);
            // Counted from the top: a new section comes in below and the others keep their platforms.
            for (int i = 0; i < n; i++) {
                boolean fresh = i == 0 && u.sliding;
                pose.pushPose();
                pose.translate(0, i * k.high + (fresh ? 0 : shift), fresh ? slide * 1.5 : 0);
                to.put(2 + i + (floors[i] ? k.most : 0), WHITE, pose);
                pose.popPose();
            }
            if (n > 0) {
                pose.translate(0, n * k.high + shift, 0);
                to.put(1, WHITE, pose);
            }
        } else if (k.section == null) to.put(0, WHITE, pose);
        else {
            double mid = (k.wide - 1) / 2.0;
            int shown = u.sliding ? n - 1 : n, extra = 2 + k.most;
            float squeeze = (n * k.wide - 0.5F) / (n * k.wide); // for that room the sections are a little shorter; ends, fans and stacks keep their shape
            boolean open = k == UnitKind.COOLING && u.door() > 0 && (u.door() == 3 || u.swing > 0);
            for (int i = 0; i < n; i++) {
                boolean fresh = i == n - 1 && u.sliding;
                pose.pushPose();
                pose.translate((mid + 0.5 + i * k.wide) * squeeze - 0.5, u.sliding ? 0 : shift, fresh ? slide : 0);
                if (k == UnitKind.COOLING) to.put(extra + k.most + i, WHITE, pose);
                if (k == UnitKind.TRAIN) { pose.pushPose(); pose.translate(27 / 16.0 * (squeeze - 1), 0, 0); to.put(extra + i, WHITE, pose); pose.popPose(); }
                pose.pushPose();
                pose.translate(0.5, 0, 0);
                pose.scale(squeeze, 1, 1);
                pose.translate(-0.5, 0, 0);
                to.put(open && i == 0 ? extra + 3 * k.most : 2 + i, WHITE, pose);
                if (open) to.put(extra + 2 * k.most + i, WHITE, pose);
                pose.popPose();
                if (k == UnitKind.COOLING) {
                    pose.translate(0.5, 0, 0.5);
                    pose.mulPose(Axis.YP.rotationDegrees((AnimationTickHolder.getRenderTime(u.getLevel()) * u.getSpeed() * 0.3F + i * 25) % 360));
                    pose.translate(-0.5, 0, -0.5);
                    to.put(extra + i, WHITE, pose);
                }
                pose.popPose();
            }
            pose.translate(-0.5, u.sliding ? 0 : shift, 0);
            to.put(0, WHITE, pose);
            pose.translate(shown * k.wide * squeeze, 0, 0);
            to.put(1, WHITE, pose);
            if (k.furnace()) {
                pose.translate(-shown * k.wide * squeeze / 2.0, 0, 0);
                to.put(extra, WHITE, pose);
            }
        }
        pose.popPose();
    }

    /** Whether a flange lies where this section has its walkway or its copper band. */
    private static boolean crossed(UnitBlockEntity u, int section) {
        double low = section * u.kind.high + 1, high = low + 1.4;
        for (var p : u.ports()) if (p.u() < high && p.u() + 1 > low) return true;
        return false;
    }

    /** Which sections have a walkway: every few, counted from the top; where a flange is in the way, the next free one. */
    private static boolean[] floors(UnitBlockEntity u) {
        int n = u.sections();
        boolean[] l = new boolean[n];
        for (int down = 1; down < n; down += 4) for (int off : new int[]{0, -1, 1}) {
            int i = n - 1 - down + off;
            if (i <= 0 || i >= n || crossed(u, i) || l[i] || l[i - 1] || i + 1 < n && l[i + 1]) continue;
            l[i] = true;
            break;
        }
        return l;
    }

    private static void flanges(UnitBlockEntity u, PoseStack pose, Moving.Out to) {
        UnitKind k = u.kind;
        int first = PARTS.get(k).size() - NOZZLES, n = 0;
        for (dev.trey.tfmgpetro.unit.UnitPort p : u.ports()) {
            if (k.furnace() && p.role() == dev.trey.tfmgpetro.unit.UnitPort.Role.FUEL) { turn(k, p, pose); to.put(3 + k.most, WHITE, pose); pose.popPose(); } // the pipe from that flange to the header
            if (n == SMALL) break;
            turn(k, p, pose);
            to.put(first + n, WHITE, pose);
            to.put(first + SMALL + n++, p.role().color, pose);
            pose.popPose();
        }
    }

    /** Pushes. */
    private static void turn(UnitKind k, dev.trey.tfmgpetro.unit.UnitPort p, PoseStack pose) {
            pose.pushPose();
            pose.translate(k.left() + p.r() + 0.5, p.u() + 0.5, (k.deep - 1) / 2.0 - p.b() + 0.5);
            pose.mulPose(switch (p.face()) { case FRONT -> Axis.YP.rotationDegrees(0); case BEHIND -> Axis.YP.rotationDegrees(180); case RIGHT -> Axis.YP.rotationDegrees(90); case LEFT -> Axis.YP.rotationDegrees(-90); case TOP -> Axis.XP.rotationDegrees(-90); });
            pose.translate(-0.5, -0.5, -0.5);
    }

    /** Where the next shells or parts go: those one holds, or with something else in hand all that a machine close by still lacks. */
    private static void next(UnitBlockEntity u) {
        var me = Minecraft.getInstance().player;
        if (me == null || u.sections() >= u.kind.most || u.getLevel() != me.level() || me.distanceToSqr(u.getBlockPos().getCenter()) > 20 * 20) return;
        var kit = dev.trey.tfmgpetro.unit.Site.kit(u.kind);
        var out = net.createmod.catnip.outliner.Outliner.getInstance();
        if (me.isHolding(s -> s.is(dev.trey.tfmgpetro.unit.Units.SHELL.get().asItem()))) {
            if (u.layers() < kit.walls()) out.showAABB(u, u.next().deflate(0.02)).colored(0xE8B23A).lineWidth(1 / 16F);
            return;
        }
        boolean mine = kit.parts().stream().anyMatch(p -> me.isHolding(p.item()));
        if (!mine && (!u.started() || me.distanceToSqr(u.getBlockPos().getCenter()) > 10 * 10)) return;
        for (int i : u.free(null)) {
            var p = kit.parts().get(i);
            boolean now = me.isHolding(p.item());
            if (mine && !now || p.after() > u.layers()) continue;
            out.showAABB(net.createmod.catnip.data.Pair.of(u, i), u.spot(i)).colored(now ? 0x4FBF5B : 0xE8B23A).lineWidth(now ? 1 / 16F : 1 / 32F);
        }
    }

    /** With a shaft or a cogwheel in the hand one sees where it goes. */
    private static void inlet(UnitBlockEntity u) {
        if (!dev.trey.tfmgpetro.ClientConfig.showShaftSpots()) return;
        var me = Minecraft.getInstance().player;
        boolean gen = u instanceof dev.trey.tfmgpetro.unit.ElectricBlockEntity e && e.generator();
        if (me == null || u.sections() == 0 && !u.kind.walls() || !u.kind.shaft() && !gen || u.getLevel() != me.level() || me.distanceToSqr(u.getBlockPos().getCenter()) > 16 * 16) return;
        if (!me.isHolding(s -> s.getItem() instanceof net.minecraft.world.item.BlockItem b && b.getBlock() instanceof com.simibubi.create.content.kinetics.base.IRotate)) return;
        var d = u.drive();
        net.minecraft.core.BlockPos p = u.getBlockPos().relative(d).above(gen ? u.kind.high / 2 : 0);
        var out = net.createmod.catnip.outliner.Outliner.getInstance();
        // small and thin, and gone as soon as something that turns sits there
        if (!UnitBlockEntity.driven(u.getLevel(), p, d)) out.showAABB(net.createmod.catnip.data.Pair.of(u, "in"), new net.minecraft.world.phys.AABB(p).deflate(0.3)).colored(0x4FBF5B).lineWidth(1 / 32F);
        net.minecraft.core.BlockPos end = p.relative(d, -u.kind.deep - 1);
        if (gen && !UnitBlockEntity.driven(u.getLevel(), end, d.getOpposite())) out.showAABB(net.createmod.catnip.data.Pair.of(u, "end"), new net.minecraft.world.phys.AABB(end).deflate(0.3)).colored(0x4FBF5B).lineWidth(1 / 32F);
    }

    /** Inside a cooling tower it goes on dripping from the sprays, for whoever has the door open and stands close. */
    private static void drip(UnitBlockEntity u) {
        var me = Minecraft.getInstance().player;
        if (u.kind != UnitKind.COOLING || u.door() != 3 || u.insides() == 0 || me == null || u.getLevel() != me.level() || me.distanceToSqr(u.getBlockPos().getCenter()) > 24 * 24) return;
        var r = me.level().random;
        Vec3 right = Vec3.atLowerCornerOf(u.facing().getCounterClockWise().getNormal()), behind = Vec3.atLowerCornerOf(u.facing().getOpposite().getNormal());
        Vec3 p = Vec3.atBottomCenterOf(u.getBlockPos()).add(behind.scale((u.kind.deep - 1) / 2.0 + (r.nextBoolean() ? 1.03 : -1.03))).add(right.scale(r.nextInt(u.sections() * 4))).add(0, 2.6, 0);
        me.level().addParticle(ParticleTypes.FALLING_WATER, p.x, p.y, p.z, 0, 0, 0);
    }

    private static long smoked;
    private static int puffs;

    /** Steam over the fans, smoke over the stack. */
    static { UnitBlockEntity.eye = () -> Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.BlockHitResult h ? h : null; }
    static void puff(UnitBlockEntity u) {
        if (u instanceof dev.trey.tfmgpetro.unit.TowerBlockEntity t) { TowerRenderer.gap(t); inlet(t); return; }
        next(u);
        inlet(u);
        drip(u);
        if (!u.runs() && !(u.kind.furnace() && u.heat() > 0.1F)) return;
        Minecraft mc = Minecraft.getInstance();
        var level = u.getLevel();
        if (mc.player == null || level != mc.level || u.kind != UnitKind.COOLING && !u.kind.furnace() || mc.player.distanceToSqr(u.getBlockPos().getCenter()) > 96 * 96) return;
        boolean low = dev.trey.tfmgpetro.ClientConfig.flames() == dev.trey.tfmgpetro.ClientConfig.FlareGraphics.LOW;
        var r = level.random;
        Vec3 right = Vec3.atLowerCornerOf(u.facing().getCounterClockWise().getNormal()), behind = Vec3.atLowerCornerOf(u.facing().getOpposite().getNormal());
        Vec3 o = Vec3.atBottomCenterOf(u.getBlockPos()).add(behind.scale((u.kind.deep - 1) / 2.0));
        if (u.kind.furnace()) {
            double much = dev.trey.tfmgpetro.ClientConfig.smokePerTick(dev.trey.tfmgpetro.ClientConfig.smoke(), mc.player.distanceToSqr(u.getBlockPos().getCenter().add(0, 16, 0)), low)
                    * switch (mc.options.particles().get()) { case ALL -> 1; case DECREASED -> 0.5; case MINIMAL -> 0.15; };
            if (smoked != level.getGameTime()) { smoked = level.getGameTime(); puffs = 0; }
            for (int i = (int) (much + r.nextDouble()); i > 0 && puffs < dev.trey.tfmgpetro.ClientConfig.smokeMost(dev.trey.tfmgpetro.ClientConfig.smoke()); i--, puffs++) { // a few a tick, however many stacks
                Vec3 p = o.add(right.scale((u.sections() * u.kind.wide - 1) / 2.0)).add(r.nextDouble() * 0.6 - 0.3, 20.1, r.nextDouble() * 0.6 - 0.3);
                level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, p.x, p.y, p.z, r.nextDouble() * 0.03 - 0.01, 0.07 + r.nextDouble() * 0.04, r.nextDouble() * 0.02 - 0.01);
            }
            return;
        }
        for (int i = 0; i < u.sections(); i++) if (r.nextInt(low ? 24 : 5) == 0) {
            Vec3 p = o.add(right.scale(1.5 + i * 4)).add(r.nextDouble() * 2 - 1, 7.8, r.nextDouble() * 2 - 1);
            level.addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, p.x, p.y, p.z, 0.02, 0.18 + r.nextDouble() * 0.1, 0.02);
        }
    }
}
