package dev.trey.tfmgpetro.steel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Ladder and catwalk colour: 0 is bare steel, otherwise dye id + 1. One dye does everything connected of the same colour. */
public final class Dyeable {
    public static final IntegerProperty COLOR = IntegerProperty.create("color", 0, 16);
    private static final int MAX = 1024;

    public static boolean dye(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) { return dye(stack, state, level, pos, player, MAX); }

    public static boolean dyeOne(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) { return dye(stack, state, level, pos, player, 1); }

    private static boolean dye(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, int max) {
        boolean clean = stack.is(Items.WET_SPONGE);
        DyeColor dye = clean ? null : DyeColor.getColor(stack);
        if (!clean && dye == null || !player.mayBuild()) return false;
        int from = state.getValue(COLOR), to = clean ? 0 : dye.getId() + 1;
        if (from == to) return true;
        if (level.isClientSide) return true;
        Set<BlockPos> seen = new HashSet<>(Set.of(pos));
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            BlockState s = level.getBlockState(p);
            if (!s.is(state.getBlock()) || s.getValue(COLOR) != from) continue;
            level.setBlock(p, s.setValue(COLOR, to), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (seen.size() < max && level.isLoaded(n) && seen.add(n)) todo.add(n);
            }
        }
        if (!clean) stack.consume(1, player);
        level.playSound(null, pos, clean ? SoundEvents.SPONGE_ABSORB : SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        return true;
    }

    private Dyeable() {}
}
