package dev.trey.tfmgpetro.client;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.tfmgpetro.fire.FireGear;
import dev.trey.tfmgpetro.fire.FireMonitorBlockEntity;
import dev.trey.tfmgpetro.site.RoadBlock;
import dev.trey.tfmgpetro.steel.Dyeable;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import dev.trey.tfmgpetro.trade.MeterBlockEntity;
import dev.trey.tfmgpetro.unit.UnitBlockEntity;
import dev.trey.tfmgpetro.unit.UnitKind;
import dev.trey.tfmgpetro.unit.Units;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static dev.trey.tfmgpetro.client.PartScenes.*;

/** Hold W on the big units, on what sells and on the dressing. Captions are read by tools/gen_data.py like those of the others. */
final class UnitScenes {
    static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(id("distillation_column"), id("column_section")).addStoryBoard("unit_column", UnitScenes::column);
        helper.forComponents(id("cabin_furnace"), id("furnace_section"), id("quench_tower"), id("quench_section"), id("heat_exchanger")).addStoryBoard("unit_cracking", UnitScenes::cracking).addStoryBoard("unit_column", UnitScenes::column);
        helper.forComponents(id("cooling_tower"), id("cooling_cell"), id("chiller"), id("chiller_train"), id("chiller_section")).addStoryBoard("unit_cooling", UnitScenes::cooling);
        helper.forComponents(id("water_main"), id("steel_main")).addStoryBoard("unit_cooling", UnitScenes::cooling).addStoryBoard("unit_cracking", UnitScenes::cracking);
        helper.forComponents(id("metering_valve")).addStoryBoard("trade_meter", UnitScenes::meter).addStoryBoard("trade_dock", UnitScenes::dock);
        helper.forComponents(id("export_dock")).addStoryBoard("trade_dock", UnitScenes::dock).addStoryBoard("trade_meter", UnitScenes::meter);
        helper.forComponents(id("fire_monitor"), id("fire_extinguisher")).addStoryBoard("firefighting", UnitScenes::firefighting);
        helper.forComponents(id("road"), id("road_slab"), id("pipe_rack"), id("catwalk_stairs"), id("caged_ladder"), id("safety_sign"), id("bulkhead_light")).addStoryBoard("dressing", UnitScenes::dressing);
    }

    private static void unit(CreateSceneBuilder s, BlockPos at, int n, boolean fresh, boolean works, float heat, int products) {
        s.world().modifyBlockEntity(at, UnitBlockEntity.class, u -> u.show(n, fresh, works, heat, products));
    }

    private static void column(SceneBuilder b, SceneBuildingUtil u) {
        b.title("unit_column", "Raising a Distillation Column");
        CreateSceneBuilder s = open(b, 9, 0.62F, 4);
        BlockPos at = u.grid().at(4, 1, 3);
        Selection all = u.select().fromTo(3, 1, 3, 5, 12, 5);
        unit(s, at, 0, false, false, 0, 1);
        show(s, all, Direction.DOWN);
        say(s, "The Distillation Column is a foundation of 3 by 3 blocks. It runs every distillation recipe", u.vector().topOf(4, 1, 4));
        show(s, u.select().fromTo(4, 1, 0, 4, 1, 2), Direction.SOUTH);
        s.world().setKineticSpeed(u.select().fromTo(4, 1, 0, 4, 1, 3), 128);
        click(s, u.vector().topOf(4, 1, 3), new ItemStack(Units.of(UnitKind.COLUMN).section().get()));
        for (int i = 1; i <= 4; i++) {
            unit(s, at, i, true, false, 0, 1);
            s.idle(30);
        }
        say(s, "Click it with Column Sections, or bring them by belt. With rotation at the front its jacks lift the tower and the next section slides in below", u.vector().centerOf(4, 4, 3));
        unit(s, at, 4, false, true, 0, 3);
        say(s, "Pipe the feed in on the left. The products leave on the right at their own height, the heaviest at the bottom", u.vector().centerOf(3, 6, 4));
        say(s, "Close boiling points need a tall tower: 60 blocks for ethylene and 72 for propylene. Goggles tell how tall", u.vector().centerOf(4, 11, 3));
        say(s, "Cooling water at the back makes it two and a half times as fast. The cold ones want Chilled Coolant", u.vector().centerOf(4, 3, 5));
        sneakClick(s, u.vector().centerOf(4, 5, 3));
        say(s, "Sneak and click with a wrench to take a section off. Sneak and click with empty hands to link it to a control system", u.vector().centerOf(4, 5, 3));
        s.markAsFinished();
    }

    private static void cracking(SceneBuilder b, SceneBuildingUtil u) {
        b.title("unit_cracking", "Cracking with the big units");
        CreateSceneBuilder s = open(b, 21, 0.36F, 9);
        BlockPos furnace = u.grid().at(19, 1, 6), hx = u.grid().at(10, 1, 6), quench = u.grid().at(3, 1, 5);
        unit(s, furnace, 2, false, false, 0, 2);
        show(s, u.select().fromTo(14, 1, 6, 19, 11, 8), Direction.DOWN);
        say(s, "The Cabin Furnace cracks ethane, propane, LPG, butane, naphtha or diesel. Feed and water go in on its left", u.vector().centerOf(19, 9, 7));
        unit(s, furnace, 2, false, true, 1, 2);
        say(s, "It burns a lot of firebox fuel, piped in at the back, and needs a minute to get hot. Furnace Sections make it longer and faster", u.vector().centerOf(17, 5, 6));
        unit(s, quench, 8, false, true, 0, 2);
        show(s, u.select().fromTo(1, 1, 5, 5, 24, 9), Direction.DOWN);
        say(s, "The hot gas has to go through a Quench Tower, which cools it with a lot of water", u.vector().centerOf(3, 6, 5));
        say(s, "Put 2,000 mB of Pyrolysis Fuel Oil into it once as quench oil, or a fifth of the gas is lost", u.vector().centerOf(2, 2, 5));
        unit(s, hx, 1, false, true, 0, 2);
        show(s, u.select().fromTo(8, 1, 6, 12, 3, 8), Direction.DOWN);
        show(s, u.select().fromTo(13, 1, 7, 13, 5, 7).add(u.select().fromTo(6, 1, 7, 7, 5, 7)), Direction.DOWN);
        say(s, "If you like, put a Heat Exchanger between the two. It boils water with the heat of the gas", u.vector().topOf(10, 3, 7));
        say(s, "The Quench Tower then needs half the water, and a furnace that gets the steam in place of water burns a fifth less fuel", u.vector().topOf(8, 3, 7));
        s.markAsFinished();
    }

    private static void cooling(SceneBuilder b, SceneBuildingUtil u) {
        b.title("unit_cooling", "Cooling water, chillers and big pipes");
        CreateSceneBuilder s = open(b, 19, 0.45F, 4);
        BlockPos cool = u.grid().at(16, 1, 12), train = u.grid().at(12, 1, 4);
        unit(s, cool, 2, false, false, 0, 1);
        show(s, u.select().fromTo(9, 1, 12, 16, 7, 16), Direction.DOWN);
        s.world().modifyBlockEntity(cool, UnitBlockEntity.class, x -> x.setSpeed(96));
        say(s, "A Cooling Tower turns Warm Water back into cold water. It needs rotation at the front and grows by Cooling Cells", u.vector().topOf(13, 7, 14));
        unit(s, train, 1, false, true, 0, 1);
        show(s, u.select().fromTo(8, 1, 4, 12, 5, 8), Direction.DOWN);
        say(s, "A Chiller makes Chilled Coolant out of Cooling Fluid for the ethylene columns. The small one is a skid, the large one a row of up to three", u.vector().topOf(10, 5, 6));
        say(s, "Fill in the refrigerant once, from the top: propane to start with, propylene later", u.vector().topOf(10, 5, 6));
        show(s, u.select().fromTo(0, 1, 0, 18, 6, 18).substract(u.select().fromTo(9, 1, 12, 16, 7, 16)).substract(u.select().fromTo(8, 1, 4, 12, 5, 8)), Direction.DOWN);
        say(s, "Big pipes go on the big flanges. The water goes round: cold out of the tower, warm back into it", u.vector().centerOf(17, 2, 10));
        say(s, "All joined pieces are one tank, so a long line costs nothing. Small pipes can be put on any side of it", u.vector().centerOf(17, 2, 10));
        s.markAsFinished();
    }

    private static void meter(SceneBuilder b, SceneBuildingUtil u) {
        b.title("trade_meter", "Measuring out with a Metering Valve");
        CreateSceneBuilder s = open(b, 9, 1, 0);
        BlockPos at = u.grid().at(4, 1, 4);
        Selection t = u.select().fromTo(5, 1, 3, 7, 2, 5);
        show(s, t, Direction.DOWN);
        tank(s, u.grid().at(5, 1, 3), t, "tfmgpetro:jet_fuel", 0.8F);
        s.world().modifyBlockEntity(at, MeterBlockEntity.class, m -> m.show(ItemStack.EMPTY, 4000, 0));
        show(s, u.select().position(at), Direction.EAST);
        show(s, u.select().fromTo(1, 1, 4, 3, 1, 4), Direction.EAST);
        say(s, "A Metering Valve sits in the pipe and stays shut. Click it to set how many buckets it should let through", u.vector().topOf(at));
        s.world().modifyBlockEntity(at, MeterBlockEntity.class, m -> m.show(ItemStack.EMPTY, 4000, 4000));
        say(s, "Give it a redstone pulse, and it lets through exactly that much and shuts again. The next pulse does it once more", u.vector().topOf(at));
        s.world().modifyBlockEntity(at, MeterBlockEntity.class, m -> m.show(ItemStack.EMPTY, 4000, 0));
        say(s, "A comparator gives a signal for as long as it runs. A Create pipe behind it needs its own pump", u.vector().topOf(at));
        click(s, u.vector().topOf(at), new ItemStack(Items.GOLD_INGOT, 2));
        s.world().modifyBlockEntity(at, MeterBlockEntity.class, m -> m.show(new ItemStack(Items.GOLD_INGOT, 2), 4000, 0));
        say(s, "It can also sell: switch that on in its window and hold what it should cost. Then it opens for whoever pays", u.vector().topOf(at));
        s.markAsFinished();
    }

    private static void dock(SceneBuilder b, SceneBuildingUtil u) {
        b.title("trade_dock", "Filling orders at an Export Dock");
        CreateSceneBuilder s = open(b, 9, 0.95F, 0);
        Vec3 top = u.vector().topOf(4, 1, 3);
        show(s, u.select().position(4, 1, 3), Direction.DOWN);
        click(s, top, ItemStack.EMPTY);
        say(s, "Click an Export Dock to see who wants what and what they give for it: things you cannot farm. New orders come in every morning", top);
        show(s, u.select().fromTo(4, 1, 4, 4, 1, 5), Direction.NORTH);
        Selection t = u.select().fromTo(3, 1, 6, 5, 2, 8);
        show(s, t, Direction.DOWN);
        tank(s, u.grid().at(3, 1, 6), t, "tfmg:diesel", 0.7F);
        say(s, "Pipe in what was ordered, or let a Loading Arm take it off a ship. It pays as it comes in, and more when an order is complete", u.vector().centerOf(4, 1, 4));
        show(s, u.select().fromTo(5, 1, 3, 5, 2, 3), Direction.DOWN);
        say(s, "Plastic, rubber, fertilizer and other goods go in from belts and hoppers", u.vector().topOf(5, 2, 3));
        say(s, "Now and then somebody wants a huge amount and gives a Sponge or a Heavy Core for it. Once you have begun, such an order waits for you", top);
        say(s, "All your docks share the same orders. The further a dock is from spawn, the better it pays", top);
        s.markAsFinished();
    }

    private static void firefighting(SceneBuilder b, SceneBuildingUtil u) {
        b.title("firefighting", "Fires and how to fight them");
        CreateSceneBuilder s = open(b, 15, 0.52F, -1.5F);
        Selection t = u.select().fromTo(8, 1, 6, 12, 3, 10);
        BlockPos corner = u.grid().at(8, 1, 6), gun = u.grid().at(2, 1, 4);
        show(s, t, Direction.DOWN);
        tank(s, corner, t, "tfmg:diesel", 0.8F);
        say(s, "Fires are off unless the config switches them on. Then lightning, explosions and burning arrows light tanks and big units with fuel in them", u.vector().topOf(10, 3, 8));
        s.world().modifyBlockEntity(corner, LargeTankBlockEntity.class, x -> x.showFire(true));
        s.idle(20);
        warn(s, "Oils burn. Gases and light fuels go off after a few seconds. A fire that nobody fights goes over to its neighbours", u.vector().topOf(10, 3, 8));
        show(s, u.select().position(2, 1, 4), Direction.DOWN);
        show(s, u.select().fromTo(0, 1, 5, 2, 2, 8), Direction.NORTH);
        Vec3 roof = new Vec3(9.5, 4, 7.5);
        s.world().modifyBlockEntity(gun, FireMonitorBlockEntity.class, m -> m.show(roof, false));
        say(s, "Pipe water into a Fire Monitor. It sees a fire within 48 blocks by itself, and under its jet nothing explodes or spreads", u.vector().topOf(2, 1, 4));
        s.world().modifyBlockEntity(gun, FireMonitorBlockEntity.class, m -> m.show(roof, true));
        say(s, "Firefighting Foam, mixed from water and a little ethylene glycol, does four times as much", u.vector().topOf(2, 1, 4));
        s.world().modifyBlockEntity(corner, LargeTankBlockEntity.class, x -> x.showFire(false));
        s.idle(20);
        s.world().modifyBlockEntity(gun, FireMonitorBlockEntity.class, m -> m.show(null, false));
        say(s, "A comparator on it gives a signal while something burns. With a redstone signal it sprays where it points", u.vector().topOf(2, 1, 4));
        s.overlay().showControls(u.vector().topOf(10, 3, 8), net.createmod.catnip.math.Pointing.DOWN, 60).rightClick().withItem(FireGear.EXTINGUISHER.get().getDefaultInstance());
        say(s, "For small fires there is the Fire Extinguisher. Fill it with foam and hold right click. A water bucket works too", u.vector().topOf(10, 3, 8));
        s.markAsFinished();
    }

    private static void dressing(SceneBuilder b, SceneBuildingUtil u) {
        b.title("dressing", "Roads and steelwork");
        CreateSceneBuilder s = open(b, 9, 0.85F, 1.5F);
        show(s, u.select().fromTo(0, 1, 0, 8, 1, 2), Direction.DOWN);
        say(s, "Road is made of asphalt and is a fifth faster to walk on", u.vector().topOf(4, 1, 1));
        click(s, u.vector().topOf(4, 1, 1), Items.YELLOW_DYE.getDefaultInstance());
        s.world().modifyBlocks(u.select().fromTo(0, 1, 1, 8, 1, 1), x -> x.trySetValue(RoadBlock.MARK, 2).trySetValue(RoadBlock.YELLOW, true), false);
        say(s, "White or yellow dye paints a line, again for the next kind. New blocks go on with the line of the one before", u.vector().topOf(4, 1, 1));
        show(s, u.select().fromTo(0, 1, 6, 4, 3, 6).add(u.select().fromTo(0, 3, 5, 4, 3, 7)), Direction.DOWN);
        say(s, "Pipe Racks join up to one frame as wide and as tall as you like", u.vector().topOf(2, 2, 6));
        show(s, u.select().fromTo(6, 1, 4, 8, 4, 8), Direction.DOWN);
        say(s, "Catwalk Stairs and Caged Ladders lead up to the walkways", u.vector().centerOf(6, 2, 5));
        s.world().modifyBlocks(u.select().fromTo(6, 1, 4, 8, 4, 8), x -> x.trySetValue(Dyeable.COLOR, 5), false);
        say(s, "Dye colours everything that is connected. Click a Safety Sign for the next picture", u.vector().centerOf(7, 2, 5));
        s.markAsFinished();
    }

    private UnitScenes() {}
}
