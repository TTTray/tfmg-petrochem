package dev.trey.tfmgpetro.unit;

import dev.trey.tfmgpetro.motor.MotorBlock;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.motor.MotorKind;
import dev.trey.tfmgpetro.motor.Motors;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.List;

/** The Extra Large Motor: put together on a foundation like a generator. Once it stands, the block with its shaft is a motor like the others and does all the work; this only brings it the power. */
public class BigMotorBlockEntity extends ElectricBlockEntity {
    public BigMotorBlockEntity(BlockPos p, BlockState s) { super(p, s); }

    static boolean core(BlockState s) { return s.is(Motors.of(MotorKind.EXTRA).core().get()); }
    BlockState cellAt(BlockPos p, boolean whole) { return whole && p.equals(shaftAt()) ? Motors.of(MotorKind.EXTRA).core().get().defaultBlockState().setValue(MotorBlock.FACING, facing()) : Units.PART.get().defaultBlockState(); }

    /** The motor in it, null while it is being built. */
    @Nullable public MotorBlockEntity motor() { return level != null && sections() > 0 && level.isLoaded(shaftAt()) && level.getBlockEntity(shaftAt()) instanceof MotorBlockEntity m ? m : null; }
    /** Volts on wires of Power Grid, 0 without. */
    public double wireVolts() { return 0; }
    /** The supply on them gives way under the load. */
    public boolean wireSags() { return false; }
    /** Screws with a wire on them, below zero without Power Grid; and what goes over them, for goggles. */
    public int hooked() { return -1; }
    public void wireLines(List<Component> t) {}

    /** The one a core belongs to. */
    @Nullable public static BigMotorBlockEntity of(@Nullable Level l, BlockPos core) { return l != null && UnitIndex.of(l).get(core) instanceof BigMotorBlockEntity m ? m : null; }
    public static VoxelShape shape(BlockGetter l, BlockPos p) { return l instanceof Level w && of(w, p) instanceof BigMotorBlockEntity m && m.sections() > 0 ? Hull.of(m, p) : Shapes.block(); }
    /** Its core was broken. */
    public static void broken(Level l, BlockPos p) { if (of(l, p) instanceof BigMotorBlockEntity m) m.fallApart(); }
    public static void lessOf(Level l, BlockPos p, Player player) { if (of(l, p) instanceof BigMotorBlockEntity m) m.giveBack(player); }
    public static ItemStack named(Level l, BlockPos p) { return of(l, p) instanceof BigMotorBlockEntity m ? UnitPartBlock.named(m) : ItemStack.EMPTY; }

    @Override boolean works() {
        super.works();
        return motor() instanceof MotorBlockEntity m && m.running();
    }
    @Override void ask(Player player) { if (motor() instanceof MotorBlockEntity m) MotorBlock.ask(level, m, player); else super.ask(player); }
    @Override public MutableComponent status() { return motor() instanceof MotorBlockEntity m ? m.status().copy() : super.status(); }
    @Override public int load() { return motor() instanceof MotorBlockEntity m ? Math.round(m.load() * 100) : 0; }

    @Override
    public boolean addToGoggleTooltip(List<Component> t, boolean sneaking) {
        if (!(motor() instanceof MotorBlockEntity m)) return super.addToGoggleTooltip(t, sneaking);
        return m.addToGoggleTooltip(t, sneaking);
    }
}
