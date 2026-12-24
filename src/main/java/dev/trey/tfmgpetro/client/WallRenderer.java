package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.dcs.ComputerBlock;
import dev.trey.tfmgpetro.dcs.ScreenBlock;
import dev.trey.tfmgpetro.dcs.ScreenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

/** The pictures on LCD walls and desk monitors, 64 pixels a block. */
final class WallRenderer implements BlockEntityRenderer<ScreenBlockEntity> {
    private static final int BRASS = 0xFFB98A45, BRASS_LIGHT = 0xFFE0B66A, BRASS_DARK = 0xFF6E4E26;

    /** A finished picture. Working it out takes much longer than drawing it, and it only changes once a second at most. */
    private static final class Picture implements Lcd.Canvas {
        private record Word(String s, int x, int y, int color) {}
        final CompoundTag view;
        final int page, wide, high;
        final boolean blink;
        /** Five numbers for each area: two corners and the colour. */
        int[] areas = new int[640];
        int n, dx, dy;
        final List<Word> words = new ArrayList<>();

        Picture(CompoundTag view, int page, int wide, int high, boolean blink) {
            this.view = view;
            this.page = page;
            this.wide = wide;
            this.high = high;
            this.blink = blink;
        }

        @Override
        public void rect(int x0, int y0, int x1, int y1, int color) {
            if (n + 5 > areas.length) areas = java.util.Arrays.copyOf(areas, areas.length * 2);
            areas[n++] = x0 + dx;
            areas[n++] = y0 + dy;
            areas[n++] = x1 + dx;
            areas[n++] = y1 + dy;
            areas[n++] = color;
        }

        @Override public void text(String s, int x, int y, int color) { words.add(new Word(s, x + dx, y + dy, color)); }
        @Override public int width(String s) { return Minecraft.getInstance().font.width(s); }
    }

    /** Further away than this nobody can read a letter. */
    private static final int READ = 28;

    private static Picture picture(ScreenBlockEntity at, int w, int h) {
        boolean blink = Lcd.blink();
        if (at.picture instanceof Picture p && p.view == at.view && p.page == at.page() && p.wide == w && p.high == h && p.blink == blink) return p;
        Picture p = new Picture(at.view, at.page(), w, h, blink);
        if (!at.desk()) {
            frame(p, w, h);
            p.dx = p.dy = 4;
            w -= 8;
            h -= 8;
        }
        Lcd.page(p, w, h, at.view, at.page());
        at.picture = p;
        return p;
    }

    @Override
    public void render(ScreenBlockEntity at, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(at.getBlockState().getBlock() instanceof ScreenBlock) || at.wide() == 0) return;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-at.getBlockState().getValue(ComputerBlock.FACING).toYRot())); // the models look south
        int w, h;
        float s;
        if (at.desk()) {
            w = 128;
            h = 95;
            s = 13.8F / 16 / w;
            pose.translate(-6.9F / 16, 20.5F / 16, -0.86F / 16);
        } else {
            w = at.wide() * 64;
            h = at.high() * 64;
            s = 1 / 64F;
            pose.translate(-0.5F, 0.5F, -2.36F / 16);
        }
        pose.scale(s, -s, s);
        Picture p = picture(at, w, h);
        VertexConsumer out = buffers.getBuffer(RenderType.textBackground());
        Matrix4f m = pose.last().pose();
        float z = 0;
        int[] a = p.areas;
        for (int i = 0; i < p.n; i += 5) {
            z += 0.004F; // later ones lie on top, a hair at a time
            out.addVertex(m, a[i], a[i + 1], z).setColor(a[i + 4]).setLight(LightTexture.FULL_BRIGHT);
            out.addVertex(m, a[i], a[i + 3], z).setColor(a[i + 4]).setLight(LightTexture.FULL_BRIGHT);
            out.addVertex(m, a[i + 2], a[i + 3], z).setColor(a[i + 4]).setLight(LightTexture.FULL_BRIGHT);
            out.addVertex(m, a[i + 2], a[i + 1], z).setColor(a[i + 4]).setLight(LightTexture.FULL_BRIGHT);
        }
        Minecraft mc = Minecraft.getInstance();
        if (at.getLevel() != mc.level || at.getBlockPos().getCenter().distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < (READ + at.wide()) * (READ + at.wide())) {
            pose.translate(0, 0, z + 0.1F);
            for (Picture.Word t : p.words) mc.font.drawInBatch(t.s, t.x, t.y, t.color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    private static void frame(Lcd.Canvas c, int w, int h) {
        c.rect(0, 0, w, h, BRASS);
        c.rect(0, 0, w, 1, BRASS_LIGHT);
        c.rect(0, 0, 1, h, BRASS_LIGHT);
        c.rect(0, h - 1, w, h, BRASS_DARK);
        c.rect(w - 1, 0, w, h, BRASS_DARK);
        c.rect(3, 3, w - 3, h - 3, BRASS_DARK);
    }

    @Override
    public AABB getRenderBoundingBox(ScreenBlockEntity at) { return new AABB(at.getBlockPos()).inflate(at.wide(), at.desk() ? 1 : at.high(), at.wide()); }

    @Override public int getViewDistance() { return 48; }
}
