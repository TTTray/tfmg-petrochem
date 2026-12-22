package dev.trey.tfmgpetro.pump;

import com.simibubi.create.content.fluids.pump.PumpBlockEntity;
import dev.trey.tfmgpetro.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** Create turns a pump's speed into pipe pressure, so more pressure is all it takes to move more. */
public class BigPumpBlockEntity extends PumpBlockEntity {
    /** Set while this pump looks for pipe ends; read by a mixin in place of Create's pump range. */
    public static int reach;
    /** True once any big pump was loaded. Until then Create's own pipe updates stay exactly as they are. */
    public static boolean used;

    public BigPumpBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        used = true;
    }

    /** Everything that asks a pump for getSpeed() wants pressure. The shaft itself uses getTheoreticalSpeed(). */
    @Override public float getSpeed() { return super.getSpeed() * Config.bigPumpFlow(); }

    /** For drawing the rotor. */
    public float shaftSpeed() { return super.getSpeed(); }

    @Override
    protected void distributePressureTo(Direction side) {
        reach = Config.bigPumpRange();
        try {
            super.distributePressureTo(side);
        } finally {
            reach = 0;
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        super.addToGoggleTooltip(tooltip, sneaking);
        tooltip.add(Component.literal("    ").append(Component.translatable("tfmgpetro.big_pump.flow", (int) (Math.abs(getSpeed()) / 2)).withStyle(ChatFormatting.AQUA)));
        return true;
    }

    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(1, 1, 1); }
}
