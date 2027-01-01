package dev.trey.tfmgpetro.unit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Where the steam pipes of Create: Massive Turbines fit on our machines. */
public final class Steamed {
    private Steamed() {}

    private static Block pipe;
    /** Their steam pipe; a Create pipe turns into one beside another. */
    static boolean pipe(Block b) {
        if (pipe == null) pipe = BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create_massive_turbines", "steam_pipe")).orElse(net.minecraft.world.level.block.Blocks.AIR);
        return b == pipe && b != net.minecraft.world.level.block.Blocks.AIR;
    }
    static boolean arm(BlockState s, Direction d) { var a = net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d); return s.hasProperty(a) && s.getValue(a); }

    public static boolean ours(BlockState s) { return s.getBlock() instanceof UnitBlock || s.getBlock() instanceof UnitPartBlock || s.getBlock() instanceof TowerBlock.Shell; }

    /** @return null if it is none of our machines */
    public static Boolean takes(Level l, BlockPos p, BlockState s, Direction side) {
        if (!ours(s)) return null;
        if (!(UnitIndex.of(l).get(p) instanceof UnitBlockEntity u)) return false;
        if (u instanceof TowerBlockEntity t) // anywhere on a flat piece of its wall, like every way in; an output is none
            return (t.kind == UnitKind.AMINE || t.kind == UnitKind.GLYCOL) && s.getBlock() instanceof TowerBlock.Shell && !(s.getBlock() instanceof TowerBlock.Outlet) && TowerBlock.Shell.out(s) == side;
        return (u.kind.furnace() || u.kind == UnitKind.EXCHANGER) && u.port(p, side) instanceof UnitPort x && x.role() == UnitPort.Role.COOL;
    }
}
