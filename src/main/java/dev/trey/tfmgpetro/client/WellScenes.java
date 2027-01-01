package dev.trey.tfmgpetro.client;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.tfmgpetro.unit.UnitBlockEntity;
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
        helper.forComponents(id("drill_head"), id("drill_stem"), id("rotary_table"), id("wellhead"), id("seismic_scanner")).addStoryBoard("drilling", WellScenes::drilling).addStoryBoard("fracking", WellScenes::fracking);
        helper.forComponents(id("frac_pump"), id("frac_interface"), id("water_treatment")).addStoryBoard("fracking", WellScenes::fracking).addStoryBoard("drilling", WellScenes::drilling);
        helper.forComponents(id("gas_separator"), id("packing"), id("drying_packing"), id("turboexpander")).addStoryBoard("gas_plant", WellScenes::gas).addStoryBoard("lng", WellScenes::lng);
        helper.forComponents(id("cold_box"), id("lng_vaporizer")).addStoryBoard("lng", WellScenes::lng).addStoryBoard("gas_plant", WellScenes::gas);
    }

    private static void unit(CreateSceneBuilder s, BlockPos at, int n, boolean works) { s.world().modifyBlockEntity(at, UnitBlockEntity.class, u -> u.show(n, 0, works, 0, 3)); }

    private static void drilling(SceneBuilder b, SceneBuildingUtil u) {
        b.title("drilling", "Drilling a well");
        CreateSceneBuilder s = open(b, 9, 0.6F, 3);
        BlockPos table = u.grid().at(3, 7, 4);
        s.world().showSection(u.select().position(4, 0, 4), Direction.UP);
        s.world().showSection(u.select().fromTo(0, 1, 4, 8, 5, 8), Direction.UP);
        s.idle(15);
        say(s, "A Seismic Scanner shows where oil, gas and shale lie. It works in old land too, nothing is generated", u.vector().topOf(4, 5, 4));
        var string = s.world().showIndependentSection(u.select().fromTo(4, 6, 4, 4, 8, 4), Direction.DOWN);
        s.idle(15);
        say(s, "Stack Drill Stems on a Drill Head over the spot. They hang together as one string", u.vector().centerOf(4, 7, 4));
        s.world().setKineticSpeed(u.select().fromTo(2, 7, 4, 3, 7, 4), 64);
        show(s, u.select().fromTo(2, 6, 4, 3, 7, 4), Direction.EAST);
        say(s, "A Rotary Table beside the string turns it, with a shaft from behind. A string that does not turn does not cut", u.vector().centerOf(table));
        s.world().showSectionAndMerge(u.select().fromTo(4, 10, 4, 4, 14, 4), Direction.DOWN, string);
        show(s, u.select().fromTo(4, 6, 5, 4, 9, 6).add(u.select().position(4, 9, 4)), Direction.DOWN);
        say(s, "Something has to push it down: a Mechanical Piston with poles, a rope pulley, or anything else that moves blocks", u.vector().centerOf(4, 9, 4));
        s.world().setKineticSpeed(u.select().fromTo(4, 9, 4, 4, 9, 5), 64);
        s.world().configureCenterOfRotation(string, u.vector().centerOf(4, 7, 4));
        for (int i = 0; i < 3; i++) {
            s.world().rotateSection(string, 0, 360, 0, 30);
            s.idle(30);
            s.world().destroyBlock(u.grid().at(4, 5 - i, 4));
            s.world().rotateSection(string, 0, 120, 0, 10);
            s.world().moveSection(string, new Vec3(0, -1, 0), 10);
            s.idle(10);
        }
        say(s, "At the end of a stroke pull the piston back, put more stems on and push again", u.vector().centerOf(4, 6, 4));
        say(s, "Pipe Drilling Mud into the table, water and clay from a mixer, and it goes twice as fast. What is cut goes into a chest or hopper beside it", u.vector().centerOf(table));
        warn(s, "It goes through stone and at last through bedrock, but stops at anything somebody has built", u.vector().centerOf(4, 2, 4));
        for (int i = 3; i < 5; i++) {
            s.world().rotateSection(string, 0, 360, 0, 30);
            s.idle(30);
            s.world().destroyBlock(u.grid().at(4, 5 - i, 4));
            s.world().rotateSection(string, 0, 120, 0, 10);
            s.world().moveSection(string, new Vec3(0, -1, 0), 10);
            s.idle(10);
        }
        s.effects().emitParticles(u.vector().topOf(4, 5, 4), s.effects().simpleParticleEmitter(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, new Vec3(0, 0.15, 0)), 2, 20);
        s.idle(20);
        s.world().hideSection(u.select().fromTo(2, 6, 4, 3, 7, 4).add(u.select().fromTo(4, 6, 5, 4, 9, 6)).add(u.select().position(4, 9, 4)), Direction.UP);
        s.world().hideIndependentSection(string, Direction.UP);
        s.idle(20);
        // the string that stays: stems of the plate's corner, and the wellhead on them
        for (int i = 0; i < 2; i++) { var rest = s.world().showIndependentSectionImmediately(u.select().fromTo(8, 9, 0, 8, i == 0 ? 11 : 10, 0)); s.world().moveSection(rest, new Vec3(-4, i == 0 ? -8 : -5, 4), 0); }
        var head = s.world().showIndependentSection(u.select().position(0, 9, 0), Direction.DOWN);
        s.world().moveSection(head, new Vec3(4, -3, 4), 0);
        s.idle(20);
        say(s, "Through! The string stays down there as the pipe of the well. Click it with a Wellhead, which goes on at the ground and gives the stems above back: raw gas comes out at the front, oil at the back", u.vector().centerOf(4, 6, 4));
        say(s, "A shaft from above brings more. Or put a pumpjack of TFMG on the string instead, it takes our stem for its industrial pipe", u.vector().topOf(4, 6, 4));
        say(s, "On a Sable ship the table holds the ship still over the hole. Set the piston a stroke higher there: the string falls off when it touches neither table nor hull", u.vector().centerOf(4, 6, 4));
        s.markAsFinished();
    }

    private static void fracking(SceneBuilder b, SceneBuildingUtil u) {
        b.title("fracking", "Building a frac skid");
        CreateSceneBuilder s = open(b, 15, 0.46F, 1);
        BlockPos arm = u.grid().at(6, 5, 7);
        s.world().showSection(u.select().fromTo(0, 1, 0, 14, 1, 14), Direction.UP);
        s.idle(10);
        show(s, u.select().position(6, 2, 7), Direction.DOWN);
        say(s, "Shale is wide and has gas nearly everywhere, but a well in it gives nothing until the rock is cracked", u.vector().topOf(6, 2, 7));
        var deck = s.world().showIndependentSection(u.select().fromTo(3, 5, 7, 11, 5, 11).substract(u.select().position(arm)), Direction.DOWN);
        s.world().moveSection(deck, new Vec3(3, 0, 3), 0);
        s.idle(15);
        say(s, "Build a skid for that, on a ship, a truck or on the ground. How it looks is up to you", u.vector().topOf(10, 5, 11));
        s.world().showSectionAndMerge(u.select().fromTo(4, 6, 7, 7, 6, 7), Direction.DOWN, deck);
        s.idle(15);
        say(s, "Line up Frac Pump Heads on one shaft. Each moves 50 mB per tick, and rock cracks from 150 on: three or more", u.vector().topOf(8, 6, 10));
        s.world().showSectionAndMerge(u.select().fromTo(7, 6, 8, 7, 7, 8), Direction.DOWN, deck);
        s.world().showSectionAndMerge(u.select().position(10, 6, 9).add(u.select().position(10, 8, 9)), Direction.DOWN, deck);
        s.idle(15);
        say(s, "Mix Frac Fluid in a Basin under a Mechanical Mixer: water, sand, Ethylene Glycol. Pump it into a tank ahead of time", u.vector().centerOf(13, 7, 12));
        say(s, "The pump heads take it from a tank or Basin that touches one of them, or from a pipe into one", u.vector().centerOf(10, 7, 11));
        s.world().showSectionAndMerge(u.select().position(arm), Direction.UP, deck);
        s.world().showSectionAndMerge(u.select().fromTo(8, 6, 7, 10, 6, 7), Direction.DOWN, deck);
        s.world().setKineticSpeed(u.select().fromTo(4, 6, 7, 10, 6, 7), 128);
        s.idle(15);
        say(s, "A Frac Interface against the row runs it all. It works like a Portable Fluid Interface and has to look at the well, here out of the bottom", u.vector().centerOf(9, 5, 10));
        s.world().moveSection(deck, new Vec3(-3, 0, -3), 40);
        s.idle(50);
        s.world().modifyBlockEntity(arm, dev.trey.tfmgpetro.well.InterfaceBlockEntity.class, h -> h.shown = new Vec3(0, -3, 0));
        s.idle(30);
        say(s, "Fill it at home and haul it to the well. Hold still with the wellhead within 8 blocks, and it reaches out and locks on by itself", u.vector().centerOf(6, 3, 7));
        say(s, "A frack takes 400 buckets. The well remembers how far it is, so a small skid can come more than once", u.vector().topOf(6, 2, 7));
        say(s, "Two fifths of the water come back dirty. An empty tank against the interface takes it, a Water Treatment Skid cleans it at home", u.vector().centerOf(6, 5, 7));
        s.world().modifyBlockEntity(arm, dev.trey.tfmgpetro.well.InterfaceBlockEntity.class, h -> h.shown = null);
        s.idle(20);
        s.markAsFinished();
    }

    private static void gas(SceneBuilder b, SceneBuildingUtil u) {
        b.title("gas_plant", "From raw gas to natural gas");
        CreateSceneBuilder s = open(b, 21, 0.33F, 0);
        BlockPos sep = u.grid().at(18, 1, 9), ex = u.grid().at(3, 1, 3);
        unit(s, sep, 1, true);
        show(s, u.select().fromTo(16, 1, 9, 20, 4, 11), Direction.DOWN);
        say(s, "Raw Gas from a well goes into a Gas Separator first. It takes out light oil and water", u.vector().centerOf(18, 3, 10));
        show(s, u.select().fromTo(9, 1, 9, 12, 13, 12), Direction.DOWN);
        say(s, "Sour Gas still has hydrogen sulfide in it. A tower with Packing inside, an Amine Tower, washes it out. Fill in Amine Solution once and give it a little steam", u.vector().centerOf(11, 7, 10));
        show(s, u.select().fromTo(4, 1, 9, 6, 11, 11), Direction.DOWN);
        say(s, "One with Drying Packing, a Glycol Tower, dries it, or it would freeze up everything behind it. Now it is Natural Gas: burn it, or go on", u.vector().centerOf(5, 6, 10));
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
        BlockPos box = u.grid().at(14, 1, 10), tank = u.grid().at(3, 1, 10), vap = u.grid().at(11, 1, 3);
        unit(s, box, 1, true);
        show(s, u.select().fromTo(12, 1, 10, 16, 8, 14), Direction.DOWN);
        say(s, "A Cold Box turns methane into LNG at minus 162 degrees. Ten buckets of gas become one of liquid", u.vector().centerOf(14, 5, 12));
        say(s, "The cold is made in two steps: a chiller gives it Chilled Coolant, and the Mixed Refrigerant inside does the rest. Fill in 8,000 mB of that once", u.vector().centerOf(14, 3, 12));
        show(s, u.select().fromTo(3, 1, 10, 7, 4, 14), Direction.DOWN);
        s.world().modifyBlockEntity(tank, dev.trey.tfmgpetro.tank.LargeTankBlockEntity.class, t -> t.show(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.core.registries.BuiltInRegistries.FLUID.get(id("lng")), 1000), 0.7F, -1, -1));
        s.world().modifyBlocks(u.select().fromTo(3, 1, 10, 7, 4, 14), x -> x, false);
        say(s, "LNG goes into a normal Large Steel Tank, like everything else. It takes a tenth of the room the gas would need, and nothing is lost", u.vector().centerOf(5, 3, 12));
        unit(s, vap, 1, true);
        show(s, u.select().fromTo(9, 1, 3, 12, 3, 4), Direction.DOWN);
        say(s, "An LNG Vaporizer makes gas of it again with the warmth of water. Give it Warm Water and it cools your plant for free", u.vector().centerOf(11, 2, 3));
        s.markAsFinished();
    }
}
