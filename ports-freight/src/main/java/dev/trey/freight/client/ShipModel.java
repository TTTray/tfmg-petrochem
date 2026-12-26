package dev.trey.freight.client;

import net.createmod.catnip.render.ShadedBlockSbbBuilder;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.HashMap;
import java.util.Map;

/** The ships that come to a dock, built out of blocks and then baked into one mesh each. The bow looks to +z, 0 is the waterline or the floor of the gondola. */
final class ShipModel {
    private static final SuperByteBuffer[] MADE = new SuperByteBuffer[4];

    static void forget() { java.util.Arrays.fill(MADE, null); }

    static SuperByteBuffer of(boolean air, boolean big) {
        int i = (air ? 2 : 0) + (big ? 1 : 0);
        if (MADE[i] == null) MADE[i] = new ShipModel(air, big).bake();
        return MADE[i];
    }

    private final Map<BlockPos, BlockState> at = new HashMap<>();

    private ShipModel(boolean air, boolean big) {
        if (air) { if (big) airship(); else blimp(); }
        else if (big) freighter(); else tug();
    }

    private void put(int x, int y, int z, BlockState s) { if (s.isAir()) at.remove(new BlockPos(x, y, z)); else at.put(new BlockPos(x, y, z), s); }
    private void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }
    private void box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) put(x, y, z, s); }
    private void box(int x0, int y0, int z0, int x1, int y1, int z1, Block b) { box(x0, y0, z0, x1, y1, z1, b.defaultBlockState()); }
    private static BlockState stairs(Block b, Direction to, boolean top) { return b.defaultBlockState().setValue(StairBlock.FACING, to).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM); }
    private static BlockState slab(Block b, boolean top) { return b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM); }
    private static BlockState along(Block b, Direction.Axis a) { return b.defaultBlockState().setValue(BlockStateProperties.AXIS, a); }
    private static BlockState fence(Block b, boolean z) { return z ? b.defaultBlockState().setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true) : b.defaultBlockState().setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true); }

    /** Half the width of the hull at z, getting narrow towards the bow and a little at the stern. */
    private static int beam(int z, int half, int side) { return Math.clamp(Math.min(half - z, z == -half ? side - 1 : side), 0, side); }

    /** A coaster of 25 by 7 blocks: red below, black sides, white house aft, containers in front of it. */
    private void freighter() {
        for (int z = -12; z <= 12; z++) {
            int w = beam(z, 12, 3);
            for (int x = -w; x <= w; x++) {
                boolean edge = Math.abs(x) == w || z == -12 || w < 3 && Math.abs(x) >= beam(z + 1, 12, 3);
                put(x, -1, z, Blocks.RED_TERRACOTTA);
                put(x, 0, z, edge ? Blocks.RED_TERRACOTTA.defaultBlockState() : Blocks.AIR.defaultBlockState());
                put(x, 1, z, edge ? Blocks.BLACK_CONCRETE : Blocks.SPRUCE_PLANKS);
                if (edge) put(x, 2, z, z > 8 ? Blocks.BLACK_CONCRETE.defaultBlockState() : slab(Blocks.POLISHED_BLACKSTONE_SLAB, false));
            }
        }
        box(-2, 2, 9, 2, 2, 9, Blocks.SPRUCE_PLANKS);
        put(0, 3, 12, Blocks.LANTERN);
        // the house, with a bridge that is wider than itself
        box(-2, 2, -11, 2, 5, -7, Blocks.QUARTZ_BRICKS);
        for (int x = -2; x <= 2; x += 2) put(x, 3, -7, Blocks.GLASS);
        box(-3, 6, -10, 3, 6, -6, Blocks.SMOOTH_QUARTZ);
        box(-2, 7, -10, 2, 7, -7, Blocks.QUARTZ_BRICKS);
        box(-2, 7, -7, 2, 7, -7, Blocks.GLASS);
        box(-3, 8, -10, 3, 8, -6, slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
        box(-1, 8, -10, 0, 10, -9, Blocks.ORANGE_TERRACOTTA);
        box(-1, 11, -10, 0, 11, -9, Blocks.BLACK_CONCRETE);
        put(2, 9, -8, Blocks.IRON_BARS);
        put(2, 10, -8, Blocks.IRON_BARS);
        put(2, 11, -8, Blocks.REDSTONE_LAMP.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        // cargo: containers of six blocks, and a tank
        Block[] c = {Blocks.BLUE_CONCRETE, Blocks.GREEN_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.RED_CONCRETE, Blocks.CYAN_TERRACOTTA, Blocks.YELLOW_TERRACOTTA};
        for (int i = 0; i < 6; i++) {
            int x = i % 2 == 0 ? -2 : 1, z = i < 4 ? 3 : -3, y = i < 2 ? 2 : i < 4 ? 4 : 2;
            box(x, y, z, x + 1, y + 1, z + 4, c[i]);
        }
        box(-2, 4, -3, -1, 5, 1, Blocks.LIGHT_GRAY_CONCRETE);
        for (int z = 3; z <= 7; z += 2) for (int x : new int[]{-2, 1}) put(x == -2 ? -1 : 1, 4, z, Blocks.IRON_BLOCK);
        // a mast with a boom between the hatches
        box(0, 2, 2, 0, 8, 2, along(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Y));
        box(0, 8, 3, 0, 8, 6, along(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Z));
        put(0, 7, 6, along(Blocks.CHAIN, Direction.Axis.Y));
    }

    /** A tug with a barge deck, 15 by 5. */
    private void tug() {
        for (int z = -7; z <= 7; z++) {
            int w = beam(z, 7, 2);
            for (int x = -w; x <= w; x++) {
                boolean edge = Math.abs(x) == w || z == -7 || w < 2;
                put(x, -1, z, Blocks.GREEN_TERRACOTTA);
                put(x, 0, z, edge ? Blocks.GREEN_TERRACOTTA : Blocks.SPRUCE_PLANKS);
                if (edge) put(x, 1, z, slab(Blocks.SPRUCE_SLAB, false));
            }
        }
        box(-1, 1, -4, 1, 2, -1, Blocks.QUARTZ_BRICKS);
        box(-1, 3, -3, 1, 3, -1, Blocks.GLASS);
        put(0, 3, -2, Blocks.QUARTZ_BRICKS);
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-3, -1}) put(x, 3, z, Blocks.QUARTZ_BRICKS);
        box(-1, 4, -3, 1, 4, -1, slab(Blocks.RED_NETHER_BRICK_SLAB, false));
        box(0, 3, -4, 0, 4, -4, Blocks.BLACK_CONCRETE);
        put(0, 5, -4, Blocks.ORANGE_TERRACOTTA);
        put(-1, 1, 2, Blocks.BARREL);
        put(1, 1, 2, Blocks.BARREL);
        put(1, 2, 2, Blocks.BARREL);
        put(0, 1, 3, Blocks.HAY_BLOCK);
        put(0, 1, 6, Blocks.LANTERN);
    }

    /** The bag: a body of rotation along z, in stripes. */
    private void bag(int y, int half, double r, Block a, Block b, Block nose) {
        int k = (int) Math.ceil(r);
        for (int z = -half; z <= half; z++) {
            double t = z / (half + 0.6), here = r * Math.sqrt(Math.max(0, 1 - Math.pow(Math.abs(t), z > 0 ? 3.2 : 2.4)));
            for (int x = -k; x <= k; x++) for (int v = -k; v <= k; v++) if (x * x + v * v <= here * here) put(x, y + v, z, Math.abs(z) >= half - 1 ? nose : (Math.floorMod((int) Math.round(Math.atan2(v, x) / (Math.PI / 4)), 2) == 0) ? a : b);
        }
    }

    /** 27 long, 11 wide: a red and white bag with a wooden gondola and copper engines. */
    private void airship() {
        bag(10, 13, 5.3, Blocks.WHITE_WOOL, Blocks.RED_WOOL, Blocks.WAXED_COPPER_BLOCK);
        // fins
        for (int z = -13; z <= -10; z++) {
            int k = z == -13 ? 5 : z == -10 ? 6 : 6;
            for (int v = 3; v <= k; v++) { put(0, 10 + v, z, Blocks.RED_WOOL); put(0, 10 - v, z, Blocks.RED_WOOL); put(v, 10, z, Blocks.RED_WOOL); put(-v, 10, z, Blocks.RED_WOOL); }
        }
        gondola(2, 6, 4);
        for (int s : new int[]{-1, 1}) {
            box(s * 3, 2, -1, s * 3, 2, 0, fence(Blocks.DARK_OAK_FENCE, false));
            box(s * 4, 2, -2, s * 4, 2, 1, Blocks.WAXED_CUT_COPPER);
            for (int v = -1; v <= 1; v++) put(s * 4, 2 + v, -3, v == 0 ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, Direction.NORTH));
        }
    }

    /** 15 long and 5 wide. */
    private void blimp() {
        bag(6, 7, 2.9, Blocks.YELLOW_WOOL, Blocks.WHITE_WOOL, Blocks.WAXED_COPPER_BLOCK);
        for (int z = -7; z <= -6; z++) for (int v = 2; v <= 3; v++) { put(0, 6 + v, z, Blocks.YELLOW_WOOL); put(v, 6, z, Blocks.YELLOW_WOOL); put(-v, 6, z, Blocks.YELLOW_WOOL); }
        gondola(1, 3, 3);
        put(0, 1, -4, Blocks.WAXED_CUT_COPPER);
        for (int v = -1; v <= 1; v++) put(v, 1, -5, v == 0 ? Blocks.IRON_BLOCK.defaultBlockState() : Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, Direction.NORTH));
    }

    private void gondola(int w, int l, int roof) {
        for (int z = -l; z <= l; z++) for (int x = -w; x <= w; x++) {
            boolean edge = Math.abs(x) == w || Math.abs(z) == l, corner = Math.abs(x) == w && Math.abs(z) == l;
            put(x, 0, z, Math.abs(z) == l ? stairs(Blocks.SPRUCE_STAIRS, z > 0 ? Direction.NORTH : Direction.SOUTH, true) : Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState());
            if (edge) put(x, 1, z, Blocks.SPRUCE_PLANKS);
            if (edge) for (int y = 2; y < roof; y++) put(x, y, z, corner || Math.floorMod(z, 3) == 2 && Math.abs(x) == w ? along(Blocks.STRIPPED_DARK_OAK_LOG, Direction.Axis.Y) : Blocks.GLASS.defaultBlockState());
            put(x, roof, z, Blocks.SPRUCE_PLANKS);
        }
        for (int z : new int[]{-l + 1, l - 1}) put(0, roof - 1, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        for (int z = -l + 1; z <= l - 1; z += 2) for (int x : new int[]{-w, w}) if (!at.containsKey(new BlockPos(x, roof + 1, z))) put(x, roof + 1, z, along(Blocks.CHAIN, Direction.Axis.Y));
    }

    private SuperByteBuffer bake() {
        Minecraft mc = Minecraft.getInstance();
        BlockAndTintGetter world = new World(at);
        ShadedBlockSbbBuilder b = ShadedBlockSbbBuilder.create();
        com.mojang.blaze3d.vertex.PoseStack pose = new com.mojang.blaze3d.vertex.PoseStack();
        RandomSource r = RandomSource.create();
        b.begin();
        at.forEach((p, s) -> {
            // Inside of the bag nobody sees anything.
            boolean hidden = true;
            for (Direction d : Direction.values()) if (!at.getOrDefault(p.relative(d), Blocks.AIR.defaultBlockState()).isSolidRender(world, p.relative(d))) { hidden = false; break; }
            if (hidden) return;
            pose.pushPose();
            pose.translate(p.getX() - 0.5, p.getY(), p.getZ() - 0.5);
            var model = mc.getBlockRenderer().getBlockModel(s);
            r.setSeed(s.getSeed(p));
            for (RenderType t : model.getRenderTypes(s, r, ModelData.EMPTY)) mc.getBlockRenderer().renderBatched(s, p, world, pose, b, true, r, ModelData.EMPTY, t);
            pose.popPose();
        });
        return b.end();
    }

    /** Nothing but the ship, in full light. */
    private record World(Map<BlockPos, BlockState> at) implements BlockAndTintGetter {
        @Override public float getShade(Direction d, boolean shade) { return Minecraft.getInstance().level.getShade(d, shade); }
        @Override public LevelLightEngine getLightEngine() { return Minecraft.getInstance().level.getLightEngine(); }
        @Override public int getBrightness(LightLayer l, BlockPos p) { return l == LightLayer.SKY ? 15 : 0; }
        @Override public int getRawBrightness(BlockPos p, int less) { return 15 - less; }
        @Override public int getBlockTint(BlockPos p, ColorResolver c) { return -1; }
        @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
        @Override public BlockState getBlockState(BlockPos p) { return at.getOrDefault(p, Blocks.AIR.defaultBlockState()); }
        @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
        @Override public int getHeight() { return 64; }
        @Override public int getMinBuildHeight() { return -16; }
    }
}
