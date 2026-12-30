package dev.trey.tfmgpetro.client;

import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.TankBox;
import dev.trey.tfmgpetro.tank.TankIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * TFMG's steel tank at any size: the same sprites, connected the same way, with the same one pixel thick walls and glass.
 * Every block picks its part from where it sits in the tank. Quads are shared, so big tanks cost no extra memory.
 */
final class LargeTankModel extends BakedModelWrapper<BakedModel> {
    private static final int UP = 1, DOWN = 2, LEFT = 4, RIGHT = 8; // outer edges of the tank
    private static final int WINDOW_SHIFT = 4, INSIDE = 64, PANEL_DYED = 128, TRIM_DYED = 256, INNER = 2048;
    private static final int WHOLE = 1, HOLE_RIGHT = 2, HOLE_LEFT = 3;
    private record Spot(TankBox box, BlockPos pos, boolean windows, boolean panelDyed, boolean trimDyed) {}
    private static final ModelProperty<Spot> SPOT = new ModelProperty<>();
    private static final ChunkRenderTypeSet CUTOUT = ChunkRenderTypeSet.of(RenderType.cutout());

    /** A connected texture and its two dye layers. */
    private record Sheet(TextureAtlasSprite steel, TextureAtlasSprite panel, TextureAtlasSprite trim) {}

    private final Sheet side, top, inner;
    private final TextureAtlasSprite glass, glassSingle;
    private final Map<Integer, List<BakedQuad>> cache = new ConcurrentHashMap<>();

    LargeTankModel(BakedModel original, Function<Material, TextureAtlasSprite> textures) {
        super(original);
        Function<ResourceLocation, TextureAtlasSprite> get = id -> textures.apply(new Material(TextureAtlas.LOCATION_BLOCKS, id));
        side = sheet(get, DyeableTankSprites.SHEETS[0]);
        top = sheet(get, DyeableTankSprites.SHEETS[1]);
        inner = new Sheet(get.apply(tfmg("steel_fluid_tank_inner_connected")), null, null);
        glass = get.apply(tfmg("steel_fluid_tank_window"));
        glassSingle = get.apply(tfmg("steel_fluid_tank_window_single"));
    }

    private static Sheet sheet(Function<ResourceLocation, TextureAtlasSprite> get, String name) {
        return new Sheet(get.apply(tfmg(name)), get.apply(DyeableTankSprites.id(name, false)), get.apply(DyeableTankSprites.id(name, true)));
    }

    private static ResourceLocation tfmg(String name) { return ResourceLocation.fromNamespaceAndPath("tfmg", "block/" + name); }

    @Nullable
    static LargeTankBlockEntity tankAt(BlockPos pos) {
        Level level = Minecraft.getInstance().level;
        return level == null || pos == null ? null : TankIndex.of(level).get(pos);
    }

    /** Works out the box by looking around. Only for the small tanks in ponder scenes, which have no index. */
    static TankBox scan(BlockAndTintGetter level, BlockPos pos) {
        int[] ends = new int[6];
        for (Direction d : Direction.values()) {
            int n = 0;
            while (n < 16 && dev.trey.tfmgpetro.tank.LargeTanks.isTank(level.getBlockState(pos.relative(d, n + 1)))) n++;
            ends[d.ordinal()] = n; // down up north south west east
        }
        return new TankBox(pos.getX() - ends[4], pos.getY() - ends[0], pos.getZ() - ends[2], ends[4] + ends[5] + 1, ends[0] + ends[1] + 1, ends[2] + ends[3] + 1);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        LargeTankBlockEntity tank = tankAt(pos);
        if (level instanceof Level other && other != Minecraft.getInstance().level) { // a ponder scene
            TankBox box = scan(other, pos);
            boolean known = other.getBlockEntity(box.corner()) instanceof LargeTankBlockEntity t && t.bodyColor() >= 0;
            boolean trim = other.getBlockEntity(box.corner()) instanceof LargeTankBlockEntity t && t.accentColor() >= 0;
            return data.derive().with(SPOT, new Spot(box, pos.immutable(), true, known, trim)).build();
        }
        TankBox box = tank == null ? null : tank.box();
        return box == null ? data : data.derive().with(SPOT, new Spot(box, pos.immutable(), tank.hasWindows(),
                tank.bodyColor() >= 0, tank.accentColor() >= 0)).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) { return CUTOUT; }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
                                    @Nullable RenderType type) {
        if (state == null) return super.getQuads(null, side, rand, data, type);
        Spot spot = data.get(SPOT);
        if (side == null) { // the inner walls belong to no side: the game leaves a side out where a block covers it, like the ground under the floor
            if (spot == null || !spot.windows) return List.of();
            List<BakedQuad> all = null;
            for (Direction d : Direction.values()) if (edge(spot.box, spot.pos, d)) {
                int look = look(spot, d);
                List<BakedQuad> part = cache.computeIfAbsent(d.ordinal() << 12 | INNER | look, k -> bake(d, look, true));
                if (all == null) all = part;
                else (all = new ArrayList<>(all)).addAll(part);
            }
            return all == null ? List.of() : all;
        }
        int look = spot == null ? 0 : look(spot, side);
        return cache.computeIfAbsent(side.ordinal() << 12 | look, k -> bake(side, look, false));
    }

    private static int look(Spot s, Direction face) {
        TankBox b = s.box;
        Direction up = up(face), right = right(face);
        int m = (edge(b, s.pos, up) ? UP : 0) | (edge(b, s.pos, up.getOpposite()) ? DOWN : 0)
                | (edge(b, s.pos, right.getOpposite()) ? LEFT : 0) | (edge(b, s.pos, right) ? RIGHT : 0);
        if (s.panelDyed) m |= PANEL_DYED;
        if (s.trimDyed) m |= TRIM_DYED;
        if (!s.windows) return m;
        m |= INSIDE;
        if (face.getAxis() == Direction.Axis.Y) return m;
        boolean alongX = face.getAxis() == Direction.Axis.Z;
        int w = TankBox.window(alongX ? b.w() : b.d(), alongX ? s.pos.getX() - b.x() : s.pos.getZ() - b.z());
        if (w == TankBox.NO_WINDOW) return m;
        boolean lowIsLeft = right.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        int kind = w == TankBox.WINDOW ? WHOLE : (w == TankBox.WINDOW_LOW) == lowIsLeft ? HOLE_RIGHT : HOLE_LEFT;
        return m | kind << WINDOW_SHIFT;
    }

    private static boolean edge(TankBox b, BlockPos p, Direction d) {
        return !b.contains(p.getX() + d.getStepX(), p.getY() + d.getStepY(), p.getZ() + d.getStepZ());
    }

    /** Which way is up and right on a face, as seen from outside. */
    static Direction up(Direction face) {
        return face == Direction.UP ? Direction.NORTH : face == Direction.DOWN ? Direction.SOUTH : Direction.UP;
    }

    static Direction right(Direction face) {
        return face.getAxis() == Direction.Axis.Y ? Direction.EAST : face.getCounterClockWise();
    }

    /** @param inside what one sees from in the tank, else what one sees from out of it */
    private List<BakedQuad> bake(Direction face, int look, boolean inside) {
        Painter p = new Painter(face, look);
        if (face.getAxis() == Direction.Axis.Y) {
            if (!inside) p.wall(top, 0, 0, 16, 16, 0, false);
            else p.wall(inner, 0, 0, 16, 16, 4, true);
            return p.out;
        }
        int window = look >> WINDOW_SHIFT & 3;
        if (window == 0) {
            p.wall(side, 0, 0, 16, 16, inside ? 1 : 0, inside);
            return p.out;
        }
        boolean atTop = (look & UP) != 0, atBottom = (look & DOWN) != 0;
        int x0 = window == HOLE_RIGHT ? 12 : window == HOLE_LEFT ? 0 : 4, x1 = window == HOLE_RIGHT ? 16 : window == HOLE_LEFT ? 4 : 12;
        int y0 = atTop ? 4 : 0, y1 = atBottom ? 12 : 16;
        int depth = inside ? 1 : 0;
        p.wall(side, 0, 0, x0, 16, depth, inside);
        p.wall(side, x1, 0, 16, 16, depth, inside);
        p.wall(side, x0, 0, x1, y0, depth, inside);
        p.wall(side, x0, y1, x1, 16, depth, inside);
        // the one pixel of wall you see around the opening
        if (!inside && x0 > 0) p.jamb(side, x0, y0, x0, y1, true);
        if (!inside && x1 < 16) p.jamb(side, x1, y1, x1, y0, false);
        if (!inside && y0 > 0) p.jamb(side, x1, y0, x0, y0, true);
        if (!inside && y1 < 16) p.jamb(side, x0, y1, x1, y1, false);
        // glass: the ends of the pane are rounded, a one block tall tank has its own small pane
        boolean single = atTop && atBottom;
        int u = (window == HOLE_LEFT ? 4 : 0) + (atTop || atBottom ? 0 : 8), v = single ? 0 : atBottom ? 4 : 0;
        p.quad(single ? glassSingle : glass, x0, y0, x1, y1, u, v, u + x1 - x0, v + y1 - y0, 16, 1, inside, -1, false);
        return p.out;
    }

    /** Places quads on one face. Coordinates are pixels from the face's top left corner, depth is pixels into the block. */
    private final class Painter {
        final List<BakedQuad> out = new ArrayList<>();
        final Direction face;
        final Vector3f n, u, r;
        final int tileX, tileY, look;

        Painter(Direction face, int look) {
            this.face = face;
            this.look = look;
            n = face.step();
            u = up(face).step();
            r = right(face).step();
            boolean l = (look & LEFT) == 0, ri = (look & RIGHT) == 0, up = (look & UP) == 0, down = (look & DOWN) == 0;
            tileX = l && ri ? 2 : l ? 3 : ri ? 1 : 0;
            tileY = up && down ? 1 : up ? 2 : down ? 0 : 3;
        }

        void wall(Sheet sheet, int x0, int y0, int x1, int y1, int depth, boolean inward) {
            if (x0 >= x1 || y0 >= y1) return;
            // TFMG's tanks are always square, so its lids have no pieces for a tank one block wide: put them together from two halves.
            if (sheet != side && tileX == 0 && tileY != 3) {
                piece(sheet, x0, y0, Math.min(x1, 8), y1, depth, inward, 1, tileY);
                piece(sheet, Math.max(x0, 8), y0, x1, y1, depth, inward, 3, tileY);
            } else if (sheet != side && tileY == 3 && tileX != 0) {
                piece(sheet, x0, y0, x1, Math.min(y1, 8), depth, inward, tileX, 0);
                piece(sheet, x0, Math.max(y0, 8), x1, y1, depth, inward, tileX, 2);
            } else piece(sheet, x0, y0, x1, y1, depth, inward, tileX, tileY);
        }

        private void piece(Sheet sheet, int x0, int y0, int x1, int y1, int depth, boolean inward, int col, int row) {
            float tx = col * 16, ty = row * 16;
            quad(sheet.steel, x0, y0, x1, y1, tx + x0, ty + y0, tx + x1, ty + y1, 64, depth, inward, -1, !inward);
            if (sheet.panel == null) return;
            if ((look & PANEL_DYED) != 0) quad(sheet.panel, x0, y0, x1, y1, tx + x0, ty + y0, tx + x1, ty + y1, 64, depth, inward, 0, !inward);
            if ((look & TRIM_DYED) != 0) quad(sheet.trim, x0, y0, x1, y1, tx + x0, ty + y0, tx + x1, ty + y1, 64, depth, inward, 1, !inward);
        }

        void quad(TextureAtlasSprite s, float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1, float size,
                  float depth, boolean inward, int tint, boolean ao) {
            float[][] c = {{x0, y0, u0, v0}, {x0, y1, u0, v1}, {x1, y1, u1, v1}, {x1, y0, u1, v0}};
            if (inward) c = new float[][]{c[3], c[2], c[1], c[0]};
            Direction dir = inward ? face.getOpposite() : face;
            QuadBakingVertexConsumer q = begin(s, dir, tint, ao);
            for (float[] p : c) vertex(q, s, at(p[0], p[1], depth), p[2] / size, p[3] / size, dir.step());
            out.add(q.bakeQuad());
        }

        /** Edge of the opening between two points, one pixel deep. */
        void jamb(Sheet sheet, int ax, int ay, int bx, int by, boolean before) {
            boolean vertical = ax == bx;
            // Sample the last pixel of wall next to the opening.
            float s0 = before ? -1 : 0, s1 = before ? 0 : 1;
            float tx = tileX * 16, ty = tileY * 16;
            float[][] c = {{ax, ay, 1}, {bx, by, 1}, {bx, by, 0}, {ax, ay, 0}};
            // Wind so that the visible side faces into the opening.
            Vector3f e1 = at(bx, by, 1).sub(at(ax, ay, 1)), e2 = at(bx, by, 0).sub(at(bx, by, 1));
            Vector3f middle = opening(before, vertical);
            if (e1.cross(e2).dot(middle) < 0) c = new float[][]{c[3], c[2], c[1], c[0]};
            Direction dir = Direction.getNearest(middle.x, middle.y, middle.z);
            for (int layer = 0; layer < 3; layer++) {
                TextureAtlasSprite s = layer == 0 ? sheet.steel : layer == 1 ? sheet.panel : sheet.trim;
                if (layer == 1 && (look & PANEL_DYED) == 0 || layer == 2 && (look & TRIM_DYED) == 0) continue;
                QuadBakingVertexConsumer q = begin(s, dir, layer - 1, false);
                for (float[] p : c) {
                    float off = p[2] == 0 ? s1 : s0;
                    float pu = tx + p[0] + (vertical ? off : 0), pv = ty + p[1] + (vertical ? 0 : off);
                    vertex(q, s, at(p[0], p[1], p[2]), pu / 64, pv / 64, dir.step());
                }
                out.add(q.bakeQuad());
            }
        }

        private Vector3f opening(boolean before, boolean vertical) {
            Vector3f d = new Vector3f(vertical ? r : u);
            boolean positive = vertical == before; // left jamb looks right, right jamb left, top jamb down, bottom jamb up
            return positive ? d : d.negate();
        }

        private Vector3f at(float x, float y, float depth) {
            return new Vector3f(0.5F).fma(0.5F - depth / 16, n).fma(x / 16 - 0.5F, r).fma(0.5F - y / 16, u);
        }

        private static QuadBakingVertexConsumer begin(TextureAtlasSprite s, Direction dir, int tint, boolean ao) {
            QuadBakingVertexConsumer q = new QuadBakingVertexConsumer();
            q.setSprite(s);
            q.setDirection(dir);
            q.setTintIndex(tint);
            q.setShade(true);
            q.setHasAmbientOcclusion(ao);
            return q;
        }

        private static void vertex(QuadBakingVertexConsumer q, TextureAtlasSprite s, Vector3f p, float u, float v, Vector3f n) {
            q.addVertex(p.x, p.y, p.z).setColor(-1).setUv(s.getU(u), s.getV(v)).setUv2(0, 0).setNormal(n.x, n.y, n.z);
        }
    }
}
