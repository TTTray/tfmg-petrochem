package dev.trey.tfmgpetro.wire;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.base.IElectricEntity;
import org.patryk3211.powergrid.electricity.base.ITerminalPlacement;

/** A machine of ours with two terminals. The block entity says so itself, so its block needs to know nothing of Power Grid. */
interface OnWire extends IElectric, IElectricEntity {
    Plug plug();
    Studs studs();

    @Override default int terminalCount() { return 2; }
    @Override default boolean accepts(ItemStack wire) { return true; }
    @Override default ITerminalPlacement terminal(BlockState s, int i) { return s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? studs().at(s.getValue(BlockStateProperties.HORIZONTAL_FACING), i) : studs().at(Direction.SOUTH, i); }
}
