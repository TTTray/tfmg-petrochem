package dev.trey.tfmgpetro.client;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.tfmgpetro.unit.UnitBlockEntity;
import dev.trey.tfmgpetro.well.RigBlockEntity;
import dev.trey.tfmgpetro.well.Wells;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import static dev.trey.tfmgpetro.client.PartScenes.*;

/** Hold W on the oil field and the gas plant. Structures are written by tools/scenes.py; captions are read by tools/gen_data.py. */
final class WellScenes {
    static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(id("drilling_rig"), id("drill_bit"), id("drill_pipe"), id("well_casing"), id("seismic_scanner")).addStoryBoard("drilling", WellScenes::drilling).addStoryBoard("fracking", WellScenes::fracking);
        helper.forComponents(id("frac_pump"), id("frac_blender"), id("water_treatment")).addStoryBoard("fracking", WellScenes::fracking).addStoryBoard("drilling", WellScenes::drilling);
        helper.forComponents(id("gas_separator"), id("amine_tower"), id("glycol_tower"), id("turboexpander")).addStoryBoard("gas_plant", WellScenes::gas).addStoryBoard("lng", WellScenes::lng);
        helper.forComponents(id("cold_box"), id("lng_tank"), id("lng_tank_section"), id("lng_vaporizer")).addStoryBoard("lng", WellScenes::lng).addStoryBoard("gas_plant", WellScenes::gas);
    }

    private static void unit(CreateSceneBuilder s, BlockPos at, int n, boolean works) { s.world().modifyBlockEntity(at, UnitBlockEntity.class, u -> u.show(n, false, works, 0, 3)); }

    private static void drilling(SceneBuilder b, SceneBuildingUtil u) {
        b.title("drilling", "Drilling a well");
        CreateSceneBuilder s = open(b, 9, 0.62F, 2.5F);
        BlockPos rig = u.grid().at(4, 5, 4);
        Selection derrick = u.select().fromTo(1, 5, 2, 7, 11, 6);
        s.world().showSection(u.select().fromTo(0, 1, 0, 8, 1, 8), Direction.UP);
        s.idle(10);
        say(s, "A Seismic Scanner shows where oil, gas and shale lie. It works in old land too, nothing is generated", u.vector().topOf(4, 1, 4));
        var ship = s.world().showIndependentSection(derrick, Direction.DOWN);
        s.idle(20);
        say(s, "A Drilling Rig drills straight down from where it stands. Build a derrick round it on the ground, or put it on a ship and hover over the spot", u.vector().centerOf(4, 6, 4));
        s.world().setKineticSpeed(u.select().fromTo(5, 5, 4, 7, 5, 4), 128);
        s.world().setKineticSpeed(u.select().position(rig), 128);
        click(s, u.vector().centerOf(rig), new ItemStack(Wells.BIT.get()));
        s.idle(50);
        say(s, "It needs rotation from the side, a Drill Bit, a Drill Pipe for every 8 blocks and a Well Casing for every block, by hand or hopper", u.vector().centerOf(rig));
        s.world().modifyBlockEntity(rig, RigBlockEntity.class, r -> r.show("drills", 2.5F, 12));
        say(s, "Pipe in Drilling Mud as well, water and clay from a mixer. Without it the rig is four times slower", u.vector().centerOf(rig));
        warn(s, "It goes through stone, water and at last the bedrock, but stops at anything somebody has built", u.vector().topOf(4, 1, 4));
        s.world().modifyBlockEntity(rig, RigBlockEntity.class, r -> r.show("finished", 2.5F, 0));
        s.world().showSection(u.select().position(4, 2, 4), Direction.UP);
        s.idle(15);
        s.world().moveSection(ship, new Vec3(0, 7, 0), 60);
        s.idle(30);
        s.world().hideIndependentSection(ship, Direction.UP);
        s.idle(20);
        say(s, "At the bottom it taps what is there and leaves a Wellhead. Take the rig away, it can drill the next one", u.vector().topOf(4, 2, 4));
        say(s, "Raw Gas comes out at the front, oil at the back. A well weakens in time but never runs dry", u.vector().centerOf(4, 2, 4));
        say(s, "Rotation from above pumps it and brings more. You can also take the Wellhead off and set a pumpjack of TFMG on the casing", u.vector().topOf(4, 2, 4));
        s.markAsFinished();
    }

    private static void fracking(SceneBuilder b, SceneBuildingUtil u) {
        b.title("fracking", "Fracking a well in shale");
        CreateSceneBuilder s = open(b, 17, 0.44F, -1.5F);
        BlockPos blender = u.grid().at(3, 1, 13);
        BlockPos[] pumps = {u.grid().at(11, 1, 14), u.grid().at(11, 1, 11), u.grid().at(11, 1, 8)};
        show(s, u.select().position(4, 1, 3), Direction.DOWN);
        say(s, "Shale is wide and has gas nearly everywhere, but a well in it gives nothing until the rock is cracked", u.vector().topOf(4, 1, 3));
        unit(s, blender, 1, true);
        show(s, u.select().fromTo(0, 1, 13, 6, 4, 16), Direction.DOWN);
        say(s, "A Frac Blender mixes water, sand and a little Ethylene Glycol. A block of sand and 5 mB of glycol for every bucket", u.vector().centerOf(3, 2, 14));
        for (BlockPos p : pumps) {
            unit(s, p, 1, true);
            show(s, u.select().fromTo(p.offset(-2, 0, 0), p.offset(2, 2, 1)), Direction.DOWN);
        }
        say(s, "Frac Pumps put it under pressure. Each moves 50 mB per tick, and the rock only cracks from 150 on: three or more, side by side", u.vector().centerOf(11, 2, 11));
        warn(s, "With less most of it leaks away. They need a lot of power, 24,576 SU each, but only for a few minutes", u.vector().centerOf(11, 2, 11));
        say(s, "Pipe it into the right side of the Wellhead, seen from its front. A frack takes 400 buckets", u.vector().centerOf(4, 1, 3));
        say(s, "Then the gas flows. Two fifths of the water come back dirty on the left, a Water Treatment Skid cleans it for the next frack", u.vector().topOf(4, 1, 3));
        s.markAsFinished();
    }

    private static void gas(SceneBuilder b, SceneBuildingUtil u) {
        b.title("gas_plant", "From raw gas to natural gas");
        CreateSceneBuilder s = open(b, 21, 0.33F, 0);
        BlockPos sep = u.grid().at(18, 1, 9), am = u.grid().at(11, 1, 9), gl = u.grid().at(5, 1, 9), ex = u.grid().at(3, 1, 3);
        unit(s, sep, 1, true);
        show(s, u.select().fromTo(16, 1, 9, 20, 4, 11), Direction.DOWN);
        say(s, "Raw Gas from a well goes into a Gas Separator first. It takes out light oil and water", u.vector().centerOf(18, 3, 10));
        unit(s, am, 1, true);
        show(s, u.select().fromTo(9, 1, 9, 13, 12, 11), Direction.DOWN);
        say(s, "Sour Gas still has hydrogen sulfide in it. An Amine Tower washes it out. Fill in Amine Solution once and give it a little steam", u.vector().centerOf(11, 7, 10));
        unit(s, gl, 1, true);
        show(s, u.select().fromTo(4, 1, 9, 6, 9, 11), Direction.DOWN);
        say(s, "A Glycol Tower dries it, or it would freeze up everything behind it. Now it is Natural Gas: burn it, or go on", u.vector().centerOf(5, 6, 10));
        unit(s, ex, 1, true);
        show(s, u.select().fromTo(1, 1, 3, 4, 3, 4), Direction.DOWN);
        say(s, "A Turboexpander lets it expand until it is very cold and gives rotation while it does", u.vector().centerOf(3, 2, 3));
        say(s, "A tall Distillation Column with Chilled Coolant then takes methane, ethane, propane and butane out of the Cold Gas", u.vector().centerOf(3, 3, 3));
        say(s, "The hydrogen sulfide becomes sulfur in a vat. On a small scale vats can do every one of these steps", u.vector().centerOf(11, 2, 10));
        s.markAsFinished();
    }

    private static void lng(SceneBuilder b, SceneBuildingUtil u) {
        b.title("lng", "Liquid gas");
        CreateSceneBuilder s = open(b, 19, 0.36F, 0);
        BlockPos box = u.grid().at(14, 1, 10), tank = u.grid().at(5, 1, 9), vap = u.grid().at(11, 1, 3);
        unit(s, box, 1, true);
        show(s, u.select().fromTo(12, 1, 10, 16, 8, 14), Direction.DOWN);
        say(s, "A Cold Box turns methane into LNG at minus 162 degrees. Ten buckets of gas become one of liquid", u.vector().centerOf(14, 5, 12));
        say(s, "The cold is made in two steps: a chiller gives it Chilled Coolant, and the Mixed Refrigerant inside does the rest. Fill in 8,000 mB of that once", u.vector().centerOf(14, 3, 12));
        unit(s, tank, 3, false);
        show(s, u.select().fromTo(2, 1, 9, 8, 10, 15), Direction.DOWN);
        say(s, "An LNG Tank grows by sections like a column, up to 8. Each keeps 4,000 buckets, as much gas as 40,000", u.vector().centerOf(5, 6, 12));
        say(s, "A little boils off all the time and comes out at the back as methane. It waits there, nothing is lost", u.vector().centerOf(5, 2, 12));
        unit(s, vap, 1, true);
        show(s, u.select().fromTo(9, 1, 3, 12, 3, 4), Direction.DOWN);
        say(s, "An LNG Vaporizer makes gas of it again with the warmth of water. Give it Warm Water and it cools your plant for free", u.vector().centerOf(11, 2, 3));
        s.markAsFinished();
    }
}
