package dev.trey.tfmgpetro.client;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.unit.UnitBlockEntity;
import dev.trey.tfmgpetro.wire.FeederBlock;
import dev.trey.tfmgpetro.wire.FeederBlockEntity;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import org.patryk3211.powergrid.ponder.base.ElectricInstructions;

import static dev.trey.tfmgpetro.client.PartScenes.*;

/** Hold W on what takes the wires of Power Grid; only touched when that mod is there. Captions are read by tools/gen_data.py. */
final class WireScenes {
    static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(id("feeder_breaker"), id("electrolyzer"), id("small_motor"), id("medium_motor"), id("large_motor"), id("battery_cabinet"), id("power_pylon")).addStoryBoard("wires", WireScenes::wires);
    }

    private static void pair(ElectricInstructions e, BlockPos a, int plus, BlockPos b, int in) {
        e.connect(a, plus, b, in, DyeColor.RED);
        e.connect(a, plus + 1, b, in + 1, DyeColor.BLUE);
    }

    private static void wires(SceneBuilder b, SceneBuildingUtil u) {
        b.title("wires", "Running a plant on Power Grid");
        CreateSceneBuilder s = open(b, 13, 0.6F, 0.5F);
        ElectricInstructions e = ElectricInstructions.of(b);
        BlockPos source = u.grid().at(11, 1, 3), feeder = u.grid().at(8, 1, 3), motor = u.grid().at(5, 1, 3), battery = u.grid().at(2, 1, 3), cell = u.grid().at(6, 1, 8);
        s.world().showSection(u.select().position(source), Direction.DOWN);
        s.idle(5);
        show(s, u.select().fromTo(5, 1, 2, 5, 1, 3), Direction.DOWN);
        say(s, "Motors, battery cabinets, pylons, light posts and the electrolyzer have terminals for the wires of Create: Power Grid. FE still works as well", u.vector().topOf(motor));
        show(s, u.select().position(feeder), Direction.DOWN);
        pair(e, source, 0, feeder, 0);
        s.idle(10);
        pair(e, feeder, 2, motor, 0);
        s.world().modifyBlockEntity(motor, MotorBlockEntity.class, m -> m.show(128, true));
        s.world().modifyBlockEntity(feeder, FeederBlockEntity.class, f -> f.show(240, 2.6));
        s.world().setKineticSpeed(u.select().fromTo(5, 1, 2, 5, 1, 3), 128);
        s.idle(20);
        say(s, "Hook red to plus and blue to minus. A motor takes the watts its load needs, at any voltage from 120 V up", u.vector().topOf(motor));
        say(s, "Twice the volts means half the amps, and thin wires stay cool. Below 120 V it gets less and less", u.vector().topOf(motor));
        say(s, "A Feeder Breaker goes between: wires in at the left, out at the right. It shows watts, volts and amps", u.vector().centerOf(feeder));
        say(s, "Click it to switch. Set the amps at its front: with more than that it trips. A redstone signal holds it open", u.vector().centerOf(feeder));
        s.world().modifyBlock(feeder, x -> x.setValue(FeederBlock.ON, false), false);
        s.world().modifyBlockEntity(feeder, FeederBlockEntity.class, f -> f.show(240, 0));
        s.world().modifyBlockEntity(motor, MotorBlockEntity.class, m -> m.show(128, false));
        s.world().setKineticSpeed(u.select().fromTo(5, 1, 2, 5, 1, 3), 0);
        say(s, "Sneak and click it with empty hands to link it to the control system, which can then read and switch it from anywhere", u.vector().centerOf(feeder));
        s.world().modifyBlock(feeder, x -> x.setValue(FeederBlock.ON, true), false);
        s.world().modifyBlockEntity(feeder, FeederBlockEntity.class, f -> f.show(240, 2.6));
        s.world().modifyBlockEntity(motor, MotorBlockEntity.class, m -> m.show(128, true));
        s.world().setKineticSpeed(u.select().fromTo(5, 1, 2, 5, 1, 3), 128);
        show(s, u.select().position(battery), Direction.DOWN);
        pair(e, motor, 0, battery, 0);
        s.idle(20);
        say(s, "A Battery Cabinet holds the voltage set at its front. It fills while the wires are above that and gives when they fall below", u.vector().topOf(battery));
        say(s, "So set it a little lower than your generator. A pylon that gives power out holds a voltage the same way", u.vector().topOf(battery));
        show(s, u.select().position(cell), Direction.DOWN);
        s.world().modifyBlockEntity(cell, UnitBlockEntity.class, x -> x.show(1, false, true, 0, 2));
        pair(e, motor, 0, cell, 0);
        s.idle(20);
        say(s, "An Electrolyzer makes hydrogen and oxygen out of water with nothing but this", u.vector().topOf(6, 3, 8));
        s.markAsFinished();
    }

    private WireScenes() {}
}
