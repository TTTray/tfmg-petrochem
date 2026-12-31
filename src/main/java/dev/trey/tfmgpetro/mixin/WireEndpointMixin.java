package dev.trey.tfmgpetro.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Power Grid 0.6.2 cannot load a world again whose long wires hang in chunks that are kept loaded: while the first of these chunks comes up it
 * looks at the other end of every saved line. hasChunk already says yes for a chunk that is only on its way, asking for a block there then
 * throws "Chunk not there when requested", and the server stops before anybody can join. An end that is not there yet is what Power Grid has a
 * placeholder for, so it only has to be told the truth. Found by tools/playtest/whole.py; it happens without a single block of ours.
 */
@Mixin(targets = {"org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint", "org.patryk3211.powergrid.electricity.wire.powercord.AutoCordEndpoint", "org.patryk3211.powergrid.electricity.wire.powercord.SocketEndpoint"}, remap = false)
public abstract class WireEndpointMixin {
    @Redirect(method = {"getElectricBlock", "getSocketBlock", "getElectricBehaviour", "isValid"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;hasChunk(II)Z"), require = 0)
    private boolean tfmgpetro$reallyThere(Level level, int x, int z) {
        return level instanceof ServerLevel s ? s.getChunkSource().getChunkNow(x, z) != null : level.hasChunk(x, z);
    }
}
