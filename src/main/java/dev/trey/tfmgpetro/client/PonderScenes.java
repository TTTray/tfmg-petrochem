package dev.trey.tfmgpetro.client;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.flare.FlareBaseBlock;
import dev.trey.tfmgpetro.flare.FlareCapBlock;
import dev.trey.tfmgpetro.flare.FlareCapBlockEntity;
import dev.trey.tfmgpetro.flare.Flares;
import dev.trey.tfmgpetro.pipeline.Pipelines;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumps;
import dev.trey.tfmgpetro.steel.Dyeable;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.tank.LargeTanks;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Hold W on an item to see these. Captions double as language entries: tools/gen_data.py reads the title and every
 * .text("...") of each scene from this file, in order, so keep them as plain string literals.
 */
final class PonderScenes implements PonderPlugin {
    @Override public String getModId() { return TfmgPetro.MODID; }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(LargeTanks.TANK_ITEM.getId(), LargeTanks.GAUGE_ITEM.getId()).addStoryBoard("large_tank", PonderScenes::largeTank);
        helper.forComponents(Flares.CAP_ITEM.getId(), Flares.BASE_ITEM.getId(), Flares.HULL_ITEM.getId(), Flares.STACK_ITEM.getId()).addStoryBoard("flare", PonderScenes::flare);
        helper.forComponents(Pipelines.PIPE_ITEM.getId(), Pipelines.TERMINAL_ITEM.getId()).addStoryBoard("pipeline", PonderScenes::pipeline)
                .addStoryBoard("big_pump", PonderScenes::bigPump);
        helper.forComponents(BigPumps.ITEM.getId()).addStoryBoard("big_pump", PonderScenes::bigPump).addStoryBoard("pipeline", PonderScenes::pipeline);
        helper.forComponents(PetroRegistry.FLUID_MAP.get("steam").bucket.getId())
                .addStoryBoard("tank_steam", PonderScenes::tankSteam).addStoryBoard("cracking", PonderScenes::cracking);
        helper.forComponents(PetroRegistry.FLUID_MAP.get("light_charge_gas").bucket.getId(), PetroRegistry.FLUID_MAP.get("heavy_charge_gas").bucket.getId(),
                        PetroRegistry.FLUID_MAP.get("c2_cut").bucket.getId(), PetroRegistry.FLUID_MAP.get("c3_cut").bucket.getId())
                .addStoryBoard("cracking", PonderScenes::cracking).addStoryBoard("tall_towers", PonderScenes::chargeGas);
        helper.forComponents(ResourceLocation.fromNamespaceAndPath("tfmg", "ethylene_bucket"), ResourceLocation.fromNamespaceAndPath("tfmg", "propylene_bucket"))
                .addStoryBoard("tall_towers", PonderScenes::chargeGas).addStoryBoard("cracking", PonderScenes::cracking);
        PartScenes.register(helper);
    }

    private static void largeTank(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("large_tank", "Storing fluids in Large Steel Tanks");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.8F);
        scene.showBasePlate();
        scene.idle(10);
        BlockPos corner = util.grid().at(2, 1, 2);
        Selection tank = util.select().fromTo(2, 1, 2, 6, 4, 6);
        for (int y = 1; y <= 4; y++) {
            scene.world().showSection(util.select().fromTo(2, y, 2, 6, y, 6), Direction.DOWN);
            scene.idle(5);
        }
        scene.idle(10);
        scene.overlay().showText(80).text("Large Steel Tanks hold as much per block as normal ones, but grow up to 48 x 48 x 48")
                .pointAt(util.vector().blockSurface(util.grid().at(2, 3, 4), Direction.WEST)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showControls(util.vector().topOf(4, 4, 4), Pointing.DOWN, 50).rightClick().withItem(LargeTanks.TANK_ITEM.toStack());
        scene.overlay().showText(70).text("Click any side with more tanks in hand to add a whole layer at once")
                .pointAt(util.vector().topOf(4, 4, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().fromTo(0, 1, 2, 1, 4, 6), Direction.EAST);
        scene.idle(10);
        fill(scene, corner, tank, "tfmg:crude_oil", 0.6F, -1, -1);
        scene.overlay().showText(80).text("Pipes and pumps connect to every block of it. Size does not make it lag")
                .pointAt(util.vector().blockSurface(util.grid().at(2, 2, 4), Direction.WEST)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        fill(scene, corner, tank, "tfmg:crude_oil", 0.6F, 14, -1);
        scene.overlay().showControls(util.vector().blockSurface(util.grid().at(5, 3, 2), Direction.NORTH), Pointing.RIGHT, 40).rightClick().withItem(Items.RED_DYE.getDefaultInstance());
        scene.idle(50);
        fill(scene, corner, tank, "tfmg:crude_oil", 0.6F, 14, 4);
        scene.overlay().showControls(util.vector().blockSurface(util.grid().at(5, 3, 2), Direction.NORTH), Pointing.RIGHT, 50).rightClick().whileSneaking().withItem(Items.YELLOW_DYE.getDefaultInstance());
        scene.overlay().showText(70).text("One dye colors all its panels. Sneak to color the rims instead")
                .pointAt(util.vector().blockSurface(util.grid().at(5, 3, 2), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().position(4, 2, 1), Direction.SOUTH);
        scene.overlay().showText(80).text("A Tank Transmitter shows how full it is, links it to a control system and gives redstone at a level you pick")
                .pointAt(util.vector().blockSurface(util.grid().at(4, 2, 1), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().position(4, 5, 4), Direction.DOWN);
        scene.idle(10);
        fill(scene, corner, tank, "tfmg:crude_oil", 0.97F, 14, 4);
        scene.effects().emitParticles(util.vector().topOf(4, 5, 4), scene.effects().simpleParticleEmitter(ParticleTypes.FLAME, new Vec3(0, 0.15, 0)), 4, 90);
        scene.overlay().showText(90).text("A Flarestack on the lid burns off what goes over 95 percent, so nothing backs up")
                .pointAt(util.vector().topOf(4, 5, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90).colored(PonderPalette.RED).text("Tanks of fuel can catch fire. Oils burn, gases and gasoline explode. A water bucket puts them out")
                .pointAt(util.vector().blockSurface(util.grid().at(2, 3, 4), Direction.WEST)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    /** Sets what the tank shows and redraws it. */
    private static void fill(SceneBuilder scene, BlockPos corner, Selection tank, String fluid, float level, int body, int accent) {
        scene.world().modifyBlockEntity(corner, LargeTankBlockEntity.class, t -> t.show(stack(fluid), level, body, accent));
        scene.world().modifyBlocks(tank, s -> s, false);
    }

    private static FluidStack stack(String fluid) {
        return new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(fluid)), 1000);
    }

    private static void flare(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("flare", "Burning off surplus with a Flare Cap");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.55F);
        scene.setSceneOffsetY(-4);
        scene.showBasePlate();
        scene.idle(10);
        BlockPos cap = util.grid().at(4, 8, 4);
        BlockState foot = Flares.BASE.get().defaultBlockState().setValue(FlareCapBlock.WIDE, true);
        scene.world().setBlocks(util.select().position(4, 1, 4), foot, false);
        for (int y = 1; y <= 7; y++) {
            scene.world().showSection(util.select().position(4, y, 4), Direction.DOWN);
            scene.idle(3);
        }
        scene.world().showSection(util.select().position(cap), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80).text("On a Flare Stack Hull a Flare Cap burns up to 4000 mB per tick. On a slim Flare Stack it is a small flare for 500")
                .pointAt(util.vector().topOf(cap)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(0, 1, 3, 3, 2, 5), Direction.EAST);
        scene.idle(10);
        burn(scene, cap, 4);
        scene.overlay().showText(80).text("Pump any burnable fluid into the Flare Base, on any side, or into any piece of the stack").pointAt(util.vector().centerOf(1, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().modifyBlock(util.grid().at(4, 1, 4), s -> s.trySetValue(FlareBaseBlock.POWERED, true), false);
        burn(scene, cap, 2);
        scene.overlay().showControls(util.vector().blockSurface(util.grid().at(4, 1, 3), Direction.NORTH), Pointing.RIGHT, 80).withItem(Items.REDSTONE.getDefaultInstance());
        scene.overlay().showText(90).text("Redstone at the control box turns it down. Signal 0 is full blast, 15 is shut, a wrench turns the box to another side").pointAt(util.vector().blockSurface(util.grid().at(4, 1, 3), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().modifyBlock(util.grid().at(4, 1, 4), s -> s.trySetValue(FlareBaseBlock.POWERED, false).trySetValue(FlareBaseBlock.FACING, Direction.EAST), false);
        burn(scene, cap, 4);
        scene.world().showSection(util.select().fromTo(4, 1, 0, 4, 1, 3), Direction.SOUTH);
        scene.idle(10);
        burn(scene, cap, 9);
        scene.idle(10);
        burn(scene, cap, 15);
        scene.overlay().showText(90).text("Several fluids can come in at once. The more it gets, the bigger, brighter and louder it burns")
                .pointAt(util.vector().centerOf(4, 1, 1)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(80).colored(PonderPalette.GREEN).text("At night it can be seen from thousands of blocks away").pointAt(util.vector().of(4.5, 12, 4.5)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().modifyBlocks(util.select().fromTo(4, 6, 4, 4, 7, 4), s -> s.trySetValue(Dyeable.COLOR, 15), false);
        scene.world().modifyBlocks(util.select().fromTo(4, 4, 4, 4, 5, 4), s -> s.trySetValue(Dyeable.COLOR, 1), false);
        scene.overlay().showControls(util.vector().blockSurface(util.grid().at(4, 6, 3), Direction.NORTH), Pointing.RIGHT, 60).rightClick().whileSneaking().withItem(Items.RED_DYE.getDefaultInstance());
        scene.overlay().showText(80).text("Dye colors the whole stack. Sneak to dye one piece, for red and white bands")
                .pointAt(util.vector().blockSurface(util.grid().at(4, 6, 3), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(90).text("On the lid of a Large Steel Tank it only burns what goes over a limit, so it does not empty the tank").pointAt(util.vector().topOf(cap)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(util.vector().blockSurface(util.grid().at(4, 2, 3), Direction.NORTH), Pointing.RIGHT, 80).rightClick();
        scene.overlay().showText(90).text("Click the stack or cap with an empty hand to set that limit, the burn rate, flame size and redstone, or to see why it is not lit")
                .pointAt(util.vector().blockSurface(util.grid().at(4, 2, 3), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    private static void burn(SceneBuilder scene, BlockPos cap, int intensity) {
        scene.world().modifyBlockEntity(cap, FlareCapBlockEntity.class, c -> c.show(intensity));
    }

    private static void bigPump(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("big_pump", "Moving a lot with a Between-Bearings Pump");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.9F);
        scene.showBasePlate();
        scene.idle(10);
        Selection pump = util.select().fromTo(3, 1, 3, 5, 2, 5);
        scene.world().showSection(pump, Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80).text("This pump moves 8 times as much as a Mechanical Pump at the same speed. It takes up 3 by 3 blocks")
                .pointAt(util.vector().topOf(4, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(0, 1, 4, 2, 1, 4), Direction.EAST);
        scene.world().showSection(util.select().fromTo(6, 1, 4, 8, 1, 4), Direction.WEST);
        scene.idle(10);
        scene.world().setKineticSpeed(util.select().fromTo(0, 1, 4, 8, 1, 4), 32);
        scene.overlay().showText(80).text("The shaft goes in from the side. Either side works").pointAt(util.vector().centerOf(1, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).colored(PonderPalette.RED).text("It needs 128 SU for every RPM, so bring a serious power plant or an electric motor")
                .pointAt(util.vector().centerOf(2, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(4, 1, 0, 4, 1, 2), Direction.SOUTH);
        scene.world().showSection(util.select().fromTo(4, 1, 6, 4, 1, 8), Direction.NORTH);
        scene.idle(10);
        scene.overlay().showText(90).text("Pipes connect front and back. It pumps the way the arrows point and reaches 128 pipes both ways")
                .pointAt(util.vector().centerOf(4, 1, 1)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showControls(util.vector().topOf(4, 2, 4), Pointing.DOWN, 60).rightClick().withItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")).getDefaultInstance());
        scene.idle(7);
        scene.world().modifyBlocks(util.select().position(4, 1, 4), s -> s.trySetValue(BigPumpBlock.OPEN, true), false);
        scene.overlay().showText(70).text("A wrench on the casing swaps the steel for glass, and back").pointAt(util.vector().topOf(4, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.overlay().showControls(util.vector().topOf(4, 1, 3), Pointing.DOWN, 60).rightClick().withItem(BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")).getDefaultInstance());
        scene.idle(7);
        scene.world().modifyBlocks(util.select().position(4, 1, 4), s -> s.trySetValue(BigPumpBlock.FACING, Direction.NORTH), false);
        scene.overlay().showText(80).text("A wrench on a pipe end turns the flow around. On a finished pipeline it reverses the whole line").pointAt(util.vector().topOf(4, 1, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().modifyBlocks(util.select().position(4, 1, 4), s -> s.trySetValue(Dyeable.COLOR, 2), false);
        scene.overlay().showControls(util.vector().topOf(4, 2, 4), Pointing.DOWN, 50).rightClick().withItem(Items.ORANGE_DYE.getDefaultInstance());
        scene.overlay().showText(60).text("Its casing takes dye").pointAt(util.vector().topOf(4, 1, 4)).placeNearTarget().attachKeyFrame();
        scene.idle(70);
        scene.markAsFinished();
    }

    static void pipeline(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("pipeline", "Sending oil across the map by Pipeline");
        scene.configureBasePlate(0, 0, 13);
        scene.scaleSceneView(0.68F);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 5, 0, 3, 7), Direction.DOWN);
        fill(scene, util.grid().at(0, 1, 5), util.select().fromTo(0, 1, 5, 0, 3, 7), "tfmg:crude_oil", 0.9F, 14, -1);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 6, 2, 1, 6), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(1, 1, 6), 32);
        scene.idle(10);
        scene.overlay().showText(90).text("A booster pump brings the oil from the tank to the Pipeline Terminal. Any pump does. Put it at most 5 pipes from the tank and no higher")
                .pointAt(util.vector().centerOf(1, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().fromTo(3, 1, 6, 4, 1, 6), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showControls(util.vector().centerOf(4, 1, 6), Pointing.DOWN, 60).rightClick().withItem(Pipelines.PIPE_ITEM.toStack());
        scene.overlay().showText(80).text("Pipeline places like any pipe. Sneak and click the line to add a few to its end at once, hold the button to keep going").pointAt(util.vector().centerOf(4, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(5, 1, 5, 7, 2, 7), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(6, 1, 0, 6, 1, 4), Direction.SOUTH);
        scene.idle(10);
        scene.world().setKineticSpeed(util.select().fromTo(6, 1, 0, 6, 1, 7), 32);
        scene.overlay().showText(90).text("Click the line with a Between-Bearings Pump to put it on the end, and power it. Add one every 500 blocks, or a large one every 1500")
                .pointAt(util.vector().topOf(6, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.world().showSection(util.select().fromTo(8, 1, 6, 9, 1, 6), Direction.DOWN);
        scene.idle(5);
        scene.world().showSection(util.select().position(10, 1, 6), Direction.DOWN);
        scene.world().showSection(util.select().fromTo(11, 1, 5, 11, 3, 7), Direction.DOWN);
        scene.idle(10);
        fill(scene, util.grid().at(11, 1, 5), util.select().fromTo(11, 1, 5, 11, 3, 7), "tfmg:crude_oil", 0.4F, 11, -1);
        scene.overlay().showText(80).text("Click the line with a second terminal to finish it, at the tank at home or up to 16 pipes from it. No pump is needed there").pointAt(util.vector().centerOf(10, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showOutline(PonderPalette.GREEN, "unloaded", util.select().fromTo(8, 1, 6, 9, 1, 6), 100);
        scene.overlay().showText(100).colored(PonderPalette.GREEN).text("It keeps running while the chunks in between are unloaded, at any length and without lag")
                .pointAt(util.vector().centerOf(8, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(100).text("The terminal at the start keeps 3 by 3 chunks loaded, so the oil field works while you are away. A pumpjack right beside it needs no booster pump")
                .pointAt(util.vector().centerOf(2, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showControls(util.vector().centerOf(10, 1, 6), Pointing.DOWN, 60).rightClick();
        scene.overlay().showText(80).text("Click a terminal with an empty hand to read the flow, or what is wrong").pointAt(util.vector().centerOf(10, 1, 6)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }

    private static void tankSteam(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("tank_steam", "Running boilers on piped steam");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.85F);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(4, 1, 3, 5, 3, 4), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(6, 1, 2, 6, 3, 5), Direction.WEST);
        scene.idle(10);
        scene.overlay().showText(70).text("A boiler normally needs water and heat").pointAt(util.vector().blockSurface(util.grid().at(4, 2, 3), Direction.NORTH))
                .placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().fromTo(0, 1, 3, 2, 3, 5), Direction.DOWN);
        fill(scene, util.grid().at(0, 1, 3), util.select().fromTo(0, 1, 3, 2, 3, 5), "tfmgpetro:steam", 0.8F, -1, -1);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(3, 1, 2, 3, 3, 5), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(80).text("Pump steam into it instead, and it runs with no burners and no water").pointAt(util.vector().centerOf(3, 2, 4))
                .placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(80).colored(PonderPalette.GREEN).text("Every 20 mB of steam per tick is one boiler level, as far as the tank's size allows")
                .pointAt(util.vector().blockSurface(util.grid().at(5, 3, 3), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.overlay().showText(90).text("With Create: Massive Turbines, a Steam Export Pipe on the same tank feeds the turbines")
                .pointAt(util.vector().topOf(5, 3, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    private static void cracking(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("cracking", "Steam cracking in a Chemical Vat");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().modifyBlocks(util.select().fromTo(2, 1, 2, 4, 1, 4), s -> s.trySetValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED), false);
        scene.world().showSection(util.select().fromTo(2, 1, 2, 4, 1, 4), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(2, 2, 2, 4, 3, 4), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(80).text("Cracking needs a Fireproof Vat and heat 2, such as two burning Blaze Burners or one superheated")
                .pointAt(util.vector().blockSurface(util.grid().at(3, 1, 2), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 1, 3, 6), Direction.EAST);
        scene.idle(10);
        scene.overlay().showText(90).text("Pipe in a feed plus half as much steam. Ethane, propane, butane, LPG, naphtha or diesel all work")
                .pointAt(util.vector().centerOf(1, 2, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(80).colored(PonderPalette.RED).text("Leave the Industrial Mixer off this vat, or it turns ethylene into plastic")
                .pointAt(util.vector().topOf(3, 3, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.world().showSection(util.select().fromTo(5, 1, 0, 6, 3, 6), Direction.WEST);
        scene.idle(10);
        scene.overlay().showText(90).colored(PonderPalette.OUTPUT).text("Charge gas comes out. Light feeds give light charge gas, which holds more ethylene")
                .pointAt(util.vector().centerOf(5, 2, 3)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.markAsFinished();
    }

    private static void chargeGas(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("charge_gas", "Splitting charge gas in tall towers");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.21F);
        scene.setSceneOffsetY(-12);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 4, 2, 23, 6), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(90).text("Gases that boil close together need a tall tower. Charge gas takes 22 blocks, with 4 Industrial Pipes between outputs")
                .pointAt(util.vector().blockSurface(util.grid().at(1, 10, 4), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(110).colored(PonderPalette.OUTPUT).text("From the bottom up it gives pyrolysis gasoline, butadiene, a propylene mix, an ethylene mix, and tail gas at the top")
                .pointAt(util.vector().blockSurface(util.grid().at(1, 23, 4), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(120);
        scene.world().showSection(util.select().fromTo(6, 1, 4, 6, 29, 5), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showText(100).text("Ethylene and ethane are only 15 degrees apart, so the mix gets its own splitter, 28 blocks tall and one wide")
                .pointAt(util.vector().blockSurface(util.grid().at(6, 16, 4), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(90).colored(PonderPalette.OUTPUT).text("Pure ethylene leaves at the top. Pipe the ethane at the bottom back to the cracker")
                .pointAt(util.vector().blockSurface(util.grid().at(6, 29, 4), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(90).text("Propylene and propane are closer still. Their splitter is 32 blocks, as tall as a tower can be")
                .pointAt(util.vector().blockSurface(util.grid().at(6, 3, 4), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        scene.overlay().showText(80).colored(PonderPalette.GREEN).text("Goggles on the controller tell you if a tower is tall enough")
                .pointAt(util.vector().blockSurface(util.grid().at(1, 2, 4), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(90);
        scene.markAsFinished();
    }
}
