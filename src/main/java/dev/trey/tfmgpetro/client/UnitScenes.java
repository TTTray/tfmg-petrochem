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
        helper.forComponents(id("tower_base"), id("tower_shell"), id("tower_hatch"), id("tower_outlet"), id("tower_tray"), id("tower_head")).addStoryBoard("unit_column", UnitScenes::column);
        helper.forComponents(id("cabin_furnace"), id("spray_ring"), id("tube_bundle"), id("heat_exchanger")).addStoryBoard("unit_cooling", UnitScenes::building).addStoryBoard("unit_cracking", UnitScenes::cracking).addStoryBoard("unit_column", UnitScenes::column);
        helper.forComponents(id("cooling_tower"), id("chiller"), id("chiller_train")).addStoryBoard("unit_cooling", UnitScenes::building).addStoryBoard("unit_cooling", UnitScenes::cooling);
        helper.forComponents(id("water_main"), id("steel_main")).addStoryBoard("unit_cooling", UnitScenes::cooling).addStoryBoard("unit_cracking", UnitScenes::cracking);
        helper.forComponents(id("metering_valve")).addStoryBoard("trade_meter", UnitScenes::meter);
        helper.forComponents(id("fire_monitor"), id("fire_extinguisher")).addStoryBoard("firefighting", UnitScenes::firefighting);
        helper.forComponents(id("road"), id("road_slab"), id("pipe_rack"), id("catwalk_stairs"), id("caged_ladder"), id("safety_sign"), id("bulkhead_light")).addStoryBoard("dressing", UnitScenes::dressing);
    }

    private static void unit(CreateSceneBuilder s, BlockPos at, int n, int layers, boolean works, float heat, int products) {
        s.world().modifyBlockEntity(at, UnitBlockEntity.class, u -> u.show(n, layers, works, heat, products));
    }

    private static void cut(CreateSceneBuilder s, Selection what, dev.trey.tfmgpetro.unit.Round.Size size, boolean dust) {
        s.world().modifyBlocks(what, b -> b.hasProperty(dev.trey.tfmgpetro.unit.Round.SIZE) && !(b.getBlock() instanceof dev.trey.tfmgpetro.unit.TowerBlock.Core) ? b.setValue(dev.trey.tfmgpetro.unit.Round.SIZE, size) : b, dust);
    }
    private static void column(SceneBuilder b, SceneBuildingUtil u) {
        b.title("unit_column", "Building a Distillation Tower");
        CreateSceneBuilder s = open(b, 10, 0.56F, 5);
        var loose = dev.trey.tfmgpetro.unit.Round.Size.LOOSE;
        var four = dev.trey.tfmgpetro.unit.Round.Size.FOUR;
        BlockPos at = u.grid().at(3, 2, 3);
        Selection base = u.select().fromTo(3, 2, 3, 6, 2, 6);
        // seen from the north west: that side stays open until the trays are in
        java.util.function.IntFunction<Selection> behind = y -> u.select().fromTo(6, y, 3, 6, y, 6).add(u.select().fromTo(4, y, 6, 5, y, 6)), front = y -> u.select().fromTo(3, y, 3, 3, y, 6).add(u.select().fromTo(4, y, 3, 5, y, 3));
        show(s, u.select().fromTo(4, 1, 4, 5, 1, 5), Direction.DOWN);
        cut(s, u.select().fromTo(3, 2, 3, 6, 14, 6), loose, false);
        show(s, base, Direction.DOWN);
        cut(s, base, four, true);
        say(s, "Lay Tower Base in a square of 3 by 3, 4 by 4 or 5 by 5. It closes to a round foundation. Blaze burners under it give the heat", u.vector().topOf(4, 2, 3));
        for (int y = 3; y <= 5; y++) {
            show(s, behind.apply(y).add(front.apply(y)), Direction.DOWN);
            cut(s, u.select().fromTo(3, y, 3, 6, y, 6), four, true);
            s.idle(8);
        }
        click(s, u.vector().topOf(4, 5, 3), new ItemStack(Units.SHELL.get()));
        say(s, "Put Tower Shell around the edge. A full ring snaps round. Click the top of the wall with a stack for the whole next ring", u.vector().topOf(4, 5, 3));
        for (int y = 3; y <= 5; y++) s.world().hideSection(front.apply(y), Direction.UP);
        for (int y = 6; y <= 13; y++) { cut(s, u.select().fromTo(3, y, 3, 6, y, 6), four, false); s.world().showSection(behind.apply(y), Direction.DOWN); s.idle(3); }
        s.idle(15);
        for (int y : new int[]{5, 7, 9, 11}) { cut(s, u.select().fromTo(4, y, 4, 5, y, 5), four, false); s.world().showSection(u.select().fromTo(4, y, 4, 5, y, 5), Direction.DOWN); s.idle(10); }
        say(s, "Go in through two Tower Hatches and put in Tower Trays where you want them: click the wall at that height. A wrench bolts the door", u.vector().topOf(4, 7, 4));
        say(s, "The more trays, the harder the feed it can split: 20 for ethylene, 24 for propylene. Goggles tell how many are missing", u.vector().topOf(4, 11, 4));
        for (int y = 3; y <= 13; y++) { s.world().showSection(front.apply(y), Direction.SOUTH); s.idle(2); }
        cut(s, u.select().fromTo(3, 14, 3, 6, 14, 6), four, false);
        show(s, u.select().fromTo(3, 14, 3, 6, 14, 6), Direction.DOWN);
        say(s, "One Tower Head closes the top", u.vector().topOf(4, 14, 4));
        show(s, u.select().fromTo(3, 2, 1, 3, 2, 2), Direction.SOUTH);
        s.world().setKineticSpeed(u.select().fromTo(3, 2, 1, 3, 2, 3), 64);
        say(s, "A motor or a shaft goes into the brass bearing at the corner of the base. Without it the tower does a quarter of its rate. Put a pump at every output", u.vector().centerOf(3, 2, 2));
        show(s, u.select().fromTo(1, 4, 5, 2, 12, 5).add(u.select().fromTo(7, 6, 5, 8, 6, 5)), Direction.EAST);
        say(s, "Click the wall with Distillation Outputs, one for each product: heavy at the bottom, light at the top, a tray between two of them. How many there are picks what the tower makes", u.vector().centerOf(2, 8, 5));
        s.overlay().showControls(u.vector().centerOf(3, 8, 5), net.createmod.catnip.math.Pointing.DOWN, 40).rightClick();
        say(s, "Hold an output and green boxes show good places for it. If they do not fit the feed, the tower stands still and tells why. For what goes in, put a pipe or pump anywhere else on the wall", u.vector().centerOf(3, 8, 5));
        s.markAsFinished();
    }
    private static void building(SceneBuilder b, SceneBuildingUtil u) {
        b.title("unit_building", "Building the big units");
        CreateSceneBuilder s = open(b, 19, 0.45F, -1);
        BlockPos at = u.grid().at(12, 1, 4);
        var kit = dev.trey.tfmgpetro.unit.Site.kit(dev.trey.tfmgpetro.unit.UnitKind.TRAIN).parts();
        unit(s, at, 0, 0, false, 0, 1);
        show(s, u.select().fromTo(8, 1, 4, 12, 5, 8), Direction.DOWN);
        say(s, "Every big unit starts with its foundation, made in Mechanical Crafters. This one is for a Chiller Train", u.vector().topOf(10, 1, 5));
        say(s, "Click it with the parts it is made of, in any order. Outlines show where each one goes, green for what you hold", u.vector().topOf(10, 1, 5));
        for (int i = 0; i < kit.size(); i++) {
            click(s, u.vector().topOf(10, 3, 5), new ItemStack(kit.get(i).item()));
            if (i < kit.size() - 1) unit(s, at, 0, i + 1, false, 0, 1); else { unit(s, at, 1, 0, false, 0, 1); s.world().modifyBlockEntity(at, UnitBlockEntity.class, x -> x.door(0)); }
            s.idle(12);
        }
        say(s, "Furnaces, cooling towers and cold boxes have walls as well: click them with stacks of Tower Shell, a layer each time", u.vector().topOf(9, 4, 6));
        say(s, "Some want Tube Bundles or Packing inside: click them with it, goggles tell how many. Furnaces, cooling towers and cold boxes have a door for that, a Tower Hatch. A wrench bolts it", u.vector().topOf(9, 4, 6));
        say(s, "Sneak with goggles on to see what goes in or out of a flange. Put a pump at every outlet", u.vector().topOf(9, 4, 6));
        unit(s, at, 1, 3, false, 0, 1);
        say(s, "Some can be made longer: go on with the same parts. Sneak and wrench takes the last one off", u.vector().topOf(5, 3, 5));
        unit(s, at, 2, 0, false, 0, 1);
        s.idle(20);
        s.markAsFinished();
    }

    private static void cracking(SceneBuilder b, SceneBuildingUtil u) {
        b.title("unit_cracking", "Cracking with the big units");
        CreateSceneBuilder s = open(b, 21, 0.28F, 3);
        BlockPos furnace = u.grid().at(19, 1, 6), hx = u.grid().at(10, 1, 6);
        unit(s, furnace, 2, 0, false, 0, 2);
        show(s, u.select().fromTo(14, 1, 6, 19, 11, 8), Direction.DOWN);
        say(s, "The Cabin Furnace cracks ethane, propane, LPG, butane, naphtha or diesel. Feed and water go in on its left", u.vector().centerOf(19, 9, 7));
        unit(s, furnace, 2, 0, true, 1, 2);
        show(s, u.select().fromTo(19, 1, 4, 19, 1, 5), Direction.SOUTH);
        s.world().setKineticSpeed(u.select().fromTo(19, 1, 4, 19, 1, 6), 128);
        say(s, "Its fans want rotation: a motor or a shaft goes into the brass bearing at the front. Without it the furnace does a quarter of its rate", u.vector().centerOf(19, 1, 5));
        say(s, "It burns a lot of firebox fuel, piped in at the back, and needs a minute to get hot. More sections make it longer and faster", u.vector().centerOf(17, 5, 6));
        show(s, u.select().fromTo(1, 1, 5, 5, 15, 9), Direction.DOWN);
        say(s, "The hot gas has to go through a Quench Tower, a tower with Spray Rings inside, which cools it with a lot of water", u.vector().centerOf(3, 13, 5));
        say(s, "Put 2,000 mB of Pyrolysis Fuel Oil into it once as quench oil, or a fifth of the gas is lost", u.vector().centerOf(3, 13, 5));
        unit(s, hx, 1, 0, true, 0, 2);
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
        unit(s, cool, 2, 0, false, 0, 1);
        show(s, u.select().fromTo(9, 1, 12, 16, 7, 16), Direction.DOWN);
        s.world().modifyBlockEntity(cool, UnitBlockEntity.class, x -> x.setSpeed(96));
        say(s, "A Cooling Tower turns Warm Water back into cold water. It needs rotation at the front and grows by whole cells", u.vector().topOf(13, 7, 14));
        unit(s, train, 1, 0, true, 0, 1);
        show(s, u.select().fromTo(8, 1, 4, 12, 5, 8), Direction.DOWN);
        say(s, "A Chiller makes Chilled Coolant out of Cooling Fluid for the ethylene columns. The small one is a skid, the large one a row of up to three", u.vector().topOf(10, 5, 6));
        say(s, "Run LPG through a second Distillation Tower to get Propane and Butane. Fill the chiller once from above with Propane. Use Propylene later for full power", u.vector().topOf(10, 5, 6));
        show(s, u.select().fromTo(0, 1, 0, 18, 6, 18).substract(u.select().fromTo(9, 1, 12, 16, 7, 16)).substract(u.select().fromTo(8, 1, 4, 12, 5, 8)), Direction.DOWN);
        say(s, "Big pipes go on the big flanges. The water goes around: cold out of the tower, warm back into it", u.vector().centerOf(17, 2, 10));
        say(s, "They work like Create pipes: a pump moves what is in them, small pipes join on any side, and a wrench gives a piece a window or takes a side off", u.vector().centerOf(17, 2, 10));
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
        say(s, "A comparator gives a signal for as long as it runs. It has no force of its own: a pump before it or behind it moves the fluid", u.vector().topOf(at));
        click(s, u.vector().topOf(at), new ItemStack(Items.GOLD_INGOT, 2));
        s.world().modifyBlockEntity(at, MeterBlockEntity.class, m -> m.show(new ItemStack(Items.GOLD_INGOT, 2), 4000, 0));
        say(s, "It can also sell: switch that on in its window and hold what it should cost. Then it opens for whoever pays", u.vector().topOf(at));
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
        say(s, "Dye colors everything that is connected. Click a Safety Sign for the next picture", u.vector().centerOf(7, 2, 5));
        s.markAsFinished();
    }

    private UnitScenes() {}
}
