package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.TankBox;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.DyeColor;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Vector3f;

/**
 * Draws fluid just behind each window, plus the surface where you can look down on it. Never the whole body of fluid, so
 * a full tank costs a few strips whatever its volume.
 */
final class LargeTankRenderer implements BlockEntityRenderer<LargeTankBlockEntity> {
    private static final int VIEW = 128;
    private static final float CAP = 4 / 16F, DEPTH = 1 / 16F + 1 / 128F;
    private static final int SURFACE_VIEW = 48, SURFACE_DEPTH = 6;

    @Override
    public void render(LargeTankBlockEntity tank, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        TankBox box = tank.box();
        if (box == null || tank.getLevel() == null) return;
        float target = tank.fillFraction();
        float step = Math.min(1, 0.12F * Minecraft.getInstance().getTimer().getRealtimeDeltaTicks());
        tank.shownFill = tank.shownFill < 0 ? target : Mth.lerp(step, tank.shownFill, target);
        if (tank.extras().sides() != 0) label(tank, box, pose, buffers);
        float targetFire = tank.extras().fire() > 0 ? 1 : 0;
        tank.shownFire += Mth.clamp(targetFire - tank.shownFire, -step, step);
        if (tank.shownFire > 0) flames(tank, box, partial, pose, buffers);
        FluidStack fluid = tank.fluid();
        if (!tank.hasWindows() || fluid.isEmpty()) return;

        IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid.getFluid());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(look.getStillTexture(fluid));
        int color = look.getTintColor(fluid) | 0xFF000000;
        boolean gas = fluid.getFluid().getFluidType().isLighterThanAir();
        int glow = fluid.getFluid().getFluidType().getLightLevel(fluid);
        float room = box.h() - 2 * CAP, filled = Math.min(room, Math.max(room * tank.shownFill, 1 / 32F));
        float from = gas ? box.h() - CAP - filled : CAP, to = from + filled;

        // In a Ponder scene the player's own eyes are somewhere else.
        boolean scene = tank.getLevel() != Minecraft.getInstance().level;
        Vec3 cam = scene ? box.aabb().getCenter().add(0, box.h(), 0) : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        VertexConsumer out = buffers.getBuffer(Sheets.translucentCullBlockSheet());
        for (Direction side : Direction.Plane.HORIZONTAL) {
            boolean alongX = side.getAxis() == Direction.Axis.Z;
            float plane = switch (side) {
                case NORTH, WEST -> DEPTH;
                case SOUTH -> box.d() - DEPTH;
                default -> box.w() - DEPTH;
            };
            // Skip sides facing away.
            double ahead = alongX ? (cam.z - box.z() - plane) * side.getStepZ() : (cam.x - box.x() - plane) * side.getStepX();
            if (ahead <= 0 && !scene) continue;
            int size = alongX ? box.w() : box.d();
            for (int col = 0; col < size; col++) {
                int window = TankBox.window(size, col);
                if (window == TankBox.WINDOW) strip(tank, box, side, alongX, plane, col, size, col, from, to, sprite, color, glow, pose, out);
                else if (window == TankBox.WINDOW_LOW) strip(tank, box, side, alongX, plane, col + 0.5F, size, col, from, to, sprite, color, glow, pose, out);
            }
        }
        surface(tank, box, cam, gas ? from : to, gas, sprite, color, glow, pose, out);
    }

    /** The tank's name in letters as big as fit, outlined so it reads on any colour. */
    private static void label(LargeTankBlockEntity tank, TankBox box, PoseStack pose, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        FormattedCharSequence text = Component.literal(tank.displayName().getString().toUpperCase(java.util.Locale.ROOT)).getVisualOrderText();
        int width = Math.max(1, font.width(text));
        int color = tank.accentColor() >= 0 ? DyeColor.byId(tank.accentColor()).getTextColor() : 0xFFFFFF;
        int bright = (color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255);
        int outline = bright < 900 ? 0xE8ECEE : 0x101417; // dark letters get a light edge
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!tank.extras().shows(side)) continue;
            boolean alongX = side.getAxis() == Direction.Axis.Z;
            double face = alongX ? (side == Direction.SOUTH ? box.d() : 0) : side == Direction.EAST ? box.w() : 0;
            double ahead = alongX ? (cam.z - box.z() - face) * side.getStepZ() : (cam.x - box.x() - face) * side.getStepX();
            if (ahead <= 0) continue;
            int length = alongX ? box.w() : box.d();
            float scale = Math.min(length * 0.85F / width, Math.max(0.6F, box.h() * 0.22F) / 9F);
            float y = box.h() * 0.66F;
            pose.pushPose();
            pose.translate(alongX ? length / 2F : face + side.getStepX() * 0.03, y, alongX ? face + side.getStepZ() * 0.03 : length / 2F);
            pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
            pose.scale(scale, -scale, scale);
            BlockPos outside = new BlockPos(box.x() + (alongX ? length / 2 : side == Direction.WEST ? -1 : box.w()), box.y() + (int) y,
                    box.z() + (alongX ? (side == Direction.NORTH ? -1 : box.d()) : length / 2));
            font.drawInBatch8xOutline(text, -width / 2F, -4.5F, color, outline, pose.last().pose(), buffers, light(tank, outside, 0));
            pose.popPose();
        }
    }

    /** The flare's fire, up to nine of them over the lid, however big the tank. */
    private static void flames(LargeTankBlockEntity tank, TankBox box, float partial, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer out = buffers.getBuffer(VoxelFire.Type.CUBES);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int nx = Mth.clamp(Math.round(box.w() / 3F), 1, 3), nz = Mth.clamp(Math.round(box.d() / 3F), 1, 3);
        float cellX = (float) box.w() / nx, cellZ = (float) box.d() / nz, cell = Math.max(cellX, cellZ);
        float ticks = tank.getLevel().getGameTime() % 1_000_000 + partial;
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) {
            float seed = i * 2.7F + k * 5.1F + 1, x = (i + 0.5F) * cellX, z = (k + 0.5F) * cellZ, tall = tank.shownFire * cell * (1.35F + 0.3F * Mth.sin(seed * 3));
            pose.pushPose();
            pose.translate(x, box.h() - 0.05F * tall, z);
            VoxelFire.flame(pose.last(), out, true, 1, tall * 5, tall, ticks, seed * 3, cam.x - box.x() - x, cam.y - box.y() - box.h(), cam.z - box.z() - z);
            pose.popPose();
        }
    }

    /** One block wide, centred on the window: wide enough that you never see past it. */
    private static void strip(LargeTankBlockEntity tank, TankBox box, Direction side, boolean alongX, float plane, float start, int size, int col,
                              float from, float to, TextureAtlasSprite sprite, int color, int glow, PoseStack pose, VertexConsumer out) {
        Vector3f r = LargeTankModel.right(side).step();
        boolean flip = r.x + r.z < 0; // right points towards the negative axis
        float lowEnd = Math.max(start, DEPTH), highEnd = Math.min(start + 1, size - DEPTH);
        float a = flip ? highEnd : lowEnd, b = flip ? lowEnd : highEnd;
        float u0 = sprite.getU(0), u1 = sprite.getU(1);
        int light = 0;
        for (int y = Mth.floor(from); y < to; y++) {
            if (y == Mth.floor(from) || (y & 3) == 0) {
                light = light(tank, new BlockPos(box.x() + (alongX ? col : side == Direction.WEST ? -1 : box.w()), box.y() + y,
                        box.z() + (alongX ? (side == Direction.NORTH ? -1 : box.d()) : col)), glow);
            }
            float lo = Math.max(from, y), hi = Math.min(to, y + 1);
            float v0 = sprite.getV(1 - (hi - y)), v1 = sprite.getV(1 - (lo - y));
            vertex(out, pose, alongX, plane, a, hi, u0, v0, color, light, side);
            vertex(out, pose, alongX, plane, a, lo, u0, v1, color, light, side);
            vertex(out, pose, alongX, plane, b, lo, u1, v1, color, light, side);
            vertex(out, pose, alongX, plane, b, hi, u1, v0, color, light, side);
        }
    }

    /** Top of a liquid (or underside of a gas). In big tanks only the part near the walls, which is all a window shows. */
    private static void surface(LargeTankBlockEntity tank, TankBox box, Vec3 cam, float y, boolean under, TextureAtlasSprite sprite, int color,
                                int glow, PoseStack pose, VertexConsumer out) {
        if (y <= CAP + 0.001F || y >= box.h() - CAP - 0.001F) return;
        if (under ? cam.y >= box.y() + y : cam.y <= box.y() + y) return;
        if (box.aabb().distanceToSqr(cam) > SURFACE_VIEW * SURFACE_VIEW) return;
        int light = light(tank, new BlockPos(box.x() - 1, box.y() + Mth.floor(y), box.z() + box.d() / 2), glow);
        PoseStack.Pose last = pose.last();
        float ny = under ? -1 : 1;
        for (int x = 0; x < box.w(); x++) for (int z = 0; z < box.d(); z++) {
            int in = Math.min(Math.min(x, box.w() - 1 - x), Math.min(z, box.d() - 1 - z));
            if (in >= SURFACE_DEPTH) continue;
            float x0 = Math.max(x, DEPTH), x1 = Math.min(x + 1, box.w() - DEPTH), z0 = Math.max(z, DEPTH), z1 = Math.min(z + 1, box.d() - DEPTH);
            float u0 = sprite.getU(x0 - x), u1 = sprite.getU(x1 - x), v0 = sprite.getV(z0 - z), v1 = sprite.getV(z1 - z);
            float za = under ? z1 : z0, zb = under ? z0 : z1, va = under ? v1 : v0, vb = under ? v0 : v1;
            out.addVertex(last, x0, y, za).setColor(color).setUv(u0, va).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, ny, 0);
            out.addVertex(last, x0, y, zb).setColor(color).setUv(u0, vb).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, ny, 0);
            out.addVertex(last, x1, y, zb).setColor(color).setUv(u1, vb).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, ny, 0);
            out.addVertex(last, x1, y, za).setColor(color).setUv(u1, va).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0, ny, 0);
        }
    }

    private static int light(LargeTankBlockEntity tank, BlockPos outside, int glow) {
        int light = LevelRenderer.getLightColor(tank.getLevel(), outside);
        return LightTexture.pack(Math.max(LightTexture.block(light), glow), LightTexture.sky(light));
    }

    private static void vertex(VertexConsumer out, PoseStack pose, boolean alongX, float plane, float along, float y, float u, float v,
                               int color, int light, Direction side) {
        out.addVertex(pose.last(), alongX ? along : plane, y, alongX ? plane : along).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), side.getStepX(), 0, side.getStepZ());
    }

    @Override public int getViewDistance() { return VIEW; }

    /** The controller may be out of sight while the rest of the tank is not. */
    @Override public boolean shouldRenderOffScreen(LargeTankBlockEntity tank) { return true; }

    @Override
    public boolean shouldRender(LargeTankBlockEntity tank, Vec3 camera) {
        return tank.box() != null && tank.box().aabb().distanceToSqr(camera) < VIEW * VIEW;
    }

    @Override
    public AABB getRenderBoundingBox(LargeTankBlockEntity tank) {
        return tank.box() == null ? new AABB(tank.getBlockPos()) : tank.box().aabb().expandTowards(0, tank.extras().fire() > 0 || tank.shownFire > 0 ? 2 + Math.max(tank.box().w(), tank.box().d()) : 0, 0);
    }
}
