package dev.trey.tfmgpetro.motor;

import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** The rated volts, at the front beside the shaft of the large one, else on both sides. */
final class RatedDial extends ScrollValueBehaviour {
    private final MotorBlockEntity motor;
    RatedDial(MotorBlockEntity m) {
        super(Component.translatable("tfmgpetro.motor.dial"), m, new CenteredSideValueBoxTransform((s, d) -> front(m) ? d == s.getValue(MotorBlock.FACING) : d.getAxis() == s.getValue(MotorBlock.FACING).getClockWise().getAxis()) {
            @Override protected Vec3 getSouthLocation() { return front(m) ? new Vec3(0.5, 14 / 16.0, 14.5 / 16) : new Vec3(0.5, 7 / 16.0, (m.kind == MotorKind.SMALL ? 14 : 15) / 16.0); }
        });
        motor = m;
        withFormatter(i -> MotorBlockEntity.show(steps()[Math.clamp(i, 0, steps().length - 1)]).replace(" ", ""));
        withCallback(i -> m.rate(steps()[Math.clamp(i, 0, steps().length - 1)]));
        between(0, 2); // made before the motor knows its size; it calls show() once it does
    }
    private int[] steps() { return motor.steps(); }
    /** The big ones have no side of their own there. */
    private static boolean front(MotorBlockEntity m) { return m.kind == MotorKind.LARGE || m.kind == MotorKind.EXTRA; }
    void show() {
        between(0, steps().length - 1);
        for (int i = 0; i < steps().length; i++) if (steps()[i] == motor.rated()) value = i;
    }
    /** The motor keeps it. */
    @Override public void read(CompoundTag t, HolderLookup.Provider r, boolean client) { super.read(t, r, client); show(); }
}
