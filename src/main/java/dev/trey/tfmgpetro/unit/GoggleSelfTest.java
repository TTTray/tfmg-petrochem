package dev.trey.tfmgpetro.unit;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import dev.trey.tfmgpetro.GoggleText;
import dev.trey.tfmgpetro.TfmgPetro;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** Exercise the same final pass as the HUD, including subclasses supplied by Power Grid. */
final class GoggleSelfTest {
    static List<Component> read(BlockEntity be) {
        List<Component> t = new ArrayList<>();
        if (be instanceof IHaveGoggleInformation g && g.addToGoggleTooltip(t, false)) GoggleText.display(be, t, false);
        return t;
    }

    static boolean fits(List<Component> t) {
        return !t.isEmpty() && t.size() <= 4 && t.stream().map(c -> c.getString().strip())
                .allMatch(s -> s.length() <= 45 && !s.contains("\n") && !s.contains(" SU"));
    }

    static void run(ServerLevel l, BlockPos o, BiConsumer<String, Boolean> check) {
        int tested = 0, most = 0, longest = 0;
        var bad = new ArrayList<String>();
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals(TfmgPetro.MODID) || !(block instanceof EntityBlock factory)) continue;
            // A post has a controller only at the bottom, a duct only at a node, etc.
            BlockEntity be = factory.newBlockEntity(o, block.defaultBlockState());
            if (be == null) for (var state : block.getStateDefinition().getPossibleStates()) {
                be = factory.newBlockEntity(o, state);
                if (be != null) break;
            }
            if (!(be instanceof IHaveGoggleInformation)) continue;
            // Bare kinetic shafts proxy to their parent. The inherited Create tooltip needs the client.
            if (be instanceof ShaftBlockEntity || block instanceof dev.trey.tfmgpetro.pump.BigPumpShaftBlock) continue;
            if (be instanceof dev.trey.tfmgpetro.tank.LargeTankBlockEntity) {
                var tag = new net.minecraft.nbt.CompoundTag();
                tag.putIntArray("Size", new int[]{3, 3, 3});
                be.loadWithComponents(tag, l.registryAccess());
            }
            be.setLevel(l);
            List<Component> lines = read(be);
            if (!fits(lines)) bad.add(id + " " + lines);
            tested++;
            most = Math.max(most, lines.size());
            for (var c : lines) longest = Math.max(longest, c.getString().strip().length());
        }
        check.accept("goggles: " + tested + " blocks, at most " + most + " lines of " + longest + " characters, no SU " + bad,
                tested >= UnitKind.values().length && bad.isEmpty());
        check.accept("goggles: the shaft guide defaults off", !dev.trey.tfmgpetro.ClientConfig.showShaftSpots());
        List<Component> label = new ArrayList<>(List.of(Component.literal("T".repeat(90)), Component.literal("long name ".repeat(15))));
        GoggleText.compact(label);
        check.accept("goggles: even a long custom name fits, sneak keeps the details", fits(label) && GoggleText.all(true));
    }

    private GoggleSelfTest() {}
}
