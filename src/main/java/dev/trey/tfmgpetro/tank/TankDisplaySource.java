package dev.trey.tfmgpetro.tank;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import dev.trey.tfmgpetro.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;

import java.util.Comparator;
import java.util.List;

/** For Create's display boards: this tank, or every large tank around it, one line each with its fill level. */
final class TankDisplaySource extends DisplaySource {
    private final boolean list;

    TankDisplaySource(boolean list) { this.list = list; }

    @Override
    public List<MutableComponent> provideText(DisplayLinkContext context, DisplayTargetStats stats) {
        return lines(context.level(), context.getSourcePos(), list).stream().limit(stats.maxRows()).toList();
    }

    static List<MutableComponent> lines(Level level, BlockPos pos, boolean list) {
        TankIndex index = TankIndex.of(level);
        LargeTankBlockEntity here = index.get(pos);
        if (here == null && level.getBlockEntity(pos) instanceof TankGaugeBlockEntity gauge) here = gauge.tank();
        if (!list) return here == null ? EMPTY : List.of(line(here));
        double range = Config.tankListRange();
        return index.all().stream().filter(t -> t.box != null && t.box.aabb().distanceToSqr(pos.getCenter()) <= range * range)
                .sorted(Comparator.comparing((LargeTankBlockEntity t) -> t.displayName().getString()).thenComparing(LargeTankBlockEntity::getBlockPos))
                .map(TankDisplaySource::line).toList();
    }

    private static MutableComponent line(LargeTankBlockEntity t) {
        return Component.literal(String.format("%3d%% ", Math.round(t.fillFraction() * 100))).append(t.displayName());
    }

    @Override
    protected String getTranslationKey() { return list ? "tank_list" : "tank_level"; }
}
