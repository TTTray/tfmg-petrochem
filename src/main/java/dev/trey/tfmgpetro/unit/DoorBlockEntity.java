package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds nothing and never ticks. Create's pipes and pumps only join blocks that have a block entity, so flanges and big pipes have this one. */
public class DoorBlockEntity extends BlockEntity {
    public DoorBlockEntity(BlockPos p, BlockState s) { super(Units.DOOR_ENTITY.get(), p, s); }
}
