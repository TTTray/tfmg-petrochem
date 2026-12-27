package dev.trey.tfmgpetro.code;

import dan200.computercraft.api.peripheral.PeripheralCapability;
import dev.trey.tfmgpetro.dcs.ComputerBlock;
import dev.trey.tfmgpetro.dcs.Dcs;
import dev.trey.tfmgpetro.dcs.ScreenBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** The control room as a peripheral of CC: Tweaked. Only loaded when that is there. */
public final class Computers {
    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlock(PeripheralCapability.get(), (level, pos, state, be, side) -> {
            var at = state.getBlock() instanceof ComputerBlock && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            // The cabinet takes orders. Desks and walls only tell: anybody can put one up who knows the code.
            return level.getBlockEntity(at) instanceof ScreenBlockEntity s ? new ControlRoom(s, state.getBlock() instanceof ComputerBlock) : null;
        }, Dcs.COMPUTER.get(), Dcs.DESK.get(), Dcs.LCD.get()));
    }

    private Computers() {}
}
