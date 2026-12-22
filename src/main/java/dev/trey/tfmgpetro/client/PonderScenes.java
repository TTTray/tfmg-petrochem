package dev.trey.tfmgpetro.client;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import dev.trey.tfmgpetro.PetroRegistry;
import dev.trey.tfmgpetro.TfmgPetro;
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
        helper.forComponents(PetroRegistry.FLUID_MAP.get("steam").bucket.getId())
                .addStoryBoard("tank_steam", PonderScenes::tankSteam).addStoryBoard("cracking", PonderScenes::cracking);
        helper.forComponents(PetroRegistry.FLUID_MAP.get("light_charge_gas").bucket.getId(), PetroRegistry.FLUID_MAP.get("heavy_charge_gas").bucket.getId(),
                        PetroRegistry.FLUID_MAP.get("c2_cut").bucket.getId(), PetroRegistry.FLUID_MAP.get("c3_cut").bucket.getId())
                .addStoryBoard("cracking", PonderScenes::cracking).addStoryBoard("tall_towers", PonderScenes::chargeGas);
        helper.forComponents(ResourceLocation.fromNamespaceAndPath("tfmg", "ethylene_bucket"), ResourceLocation.fromNamespaceAndPath("tfmg", "propylene_bucket"))
                .addStoryBoard("tall_towers", PonderScenes::chargeGas).addStoryBoard("cracking", PonderScenes::cracking);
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
        scene.overlay().showText(70).text("One dye colours all its panels. Sneak to colour the rims instead")
                .pointAt(util.vector().blockSurface(util.grid().at(5, 3, 2), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(80);
        scene.world().showSection(util.select().position(4, 2, 1), Direction.SOUTH);
        scene.overlay().showText(80).text("A Level Gauge shows how full it is and gives redstone at a level you pick")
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
