package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Lays a whole piece, in line with the one that was clicked. */
public class MainItem extends BlockItem {
    public MainItem(Block b, Properties p) { super(b, p); }

    @Override
    public InteractionResult place(BlockPlaceContext c) {
        Level level = c.getLevel();
        Direction face = c.getClickedFace();
        BlockPos clicked = c.getClickedPos().relative(face, -1);
        BlockState s = level.getBlockState(clicked);
        BlockPos corner;
        if (s.getBlock() instanceof MainBlock) corner = MainBlock.corner(s, clicked).relative(face, 2);
        else {
            // On the ground: away from the player, so it does not end up where they stand.
            corner = c.getClickedPos();
            Direction look = c.getHorizontalDirection();
            if (look == Direction.WEST) corner = corner.west();
            if (look == Direction.NORTH) corner = corner.north();
            if (face == Direction.WEST && look != Direction.WEST) corner = corner.west();
            if (face == Direction.NORTH && look != Direction.NORTH) corner = corner.north();
            if (face == Direction.DOWN) corner = corner.below();
        }
        for (int i = 0; i < 8; i++) {
            BlockPos p = MainBlock.at(corner, i);
            if (!level.isInWorldBounds(p) || !level.getBlockState(p).canBeReplaced() || !level.isUnobstructed(getBlock().defaultBlockState(), p, net.minecraft.world.phys.shapes.CollisionContext.empty())) return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            lay(level, corner);
            level.playSound(null, corner, net.minecraft.sounds.SoundEvents.COPPER_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.7F);
        }
        c.getItemInHand().consume(1, c.getPlayer());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static void lay(Level level, BlockPos corner) {
        for (int i = 0; i < 8; i++) level.setBlock(MainBlock.at(corner, i), Units.MAIN.get().defaultBlockState().setValue(MainBlock.PART, i), Block.UPDATE_ALL);
        MainBlock.arms(level, corner);
        for (Direction d : Direction.values()) MainBlock.arms(level, corner.relative(d, 2));
        Mains.loosen(level, corner);
    }
}
