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
        UnitBlockEntity unit = UnitIndex.of(level).get(clicked);
        UnitPort port = unit == null ? null : unit.port(clicked, face);
        if (MainBlock.is(s)) corner = MainBlock.corner(s, clicked).relative(face, 2);
        else if (port != null && port.big()) corner = unit.mainAt(port); // right onto the flange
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
            lay(level, corner, getBlock(), face.getAxis().isVertical() ? c.getHorizontalDirection() : face, MainBlock.is(s) && level.getBlockEntity(MainBlock.corner(s, clicked)) instanceof MainBlockEntity m ? m.color : 0);
            level.playSound(null, corner, net.minecraft.sounds.SoundEvents.COPPER_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1, 0.7F);
        }
        c.getItemInHand().consume(1, c.getPlayer());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    static void lay(Level level, BlockPos corner) { lay(level, corner, Units.MAIN.get(), Direction.NORTH, 0); }

    /** @param way which way it lies as long as it is joined to nothing
     *  @param color goes on in the colour of the piece it was put onto */
    static void lay(Level level, BlockPos corner, Block what, Direction way, int color) {
        BlockState s = what.defaultBlockState().setValue(MainBlock.PAINT, color > 0);
        for (Direction d : Direction.values()) s = s.setValue(MainBlock.ENDS.get(d), d.getAxis() == way.getAxis() ? MainBlock.End.RIM : MainBlock.End.NONE);
        level.setBlock(corner, s, Block.UPDATE_ALL);
        if (color > 0 && level.getBlockEntity(corner) instanceof MainBlockEntity m) m.color(color);
        for (int i = 1; i < 8; i++) level.setBlock(MainBlock.at(corner, i), Units.MAIN_REST.get().defaultBlockState().setValue(MainBlock.Rest.PART, i), Block.UPDATE_ALL);
        MainBlock.arms(level, corner);
        for (BlockPos q : Mains.touching(level, corner)) MainBlock.arms(level, q);
        Mains.loosen(level, corner);
    }
}
