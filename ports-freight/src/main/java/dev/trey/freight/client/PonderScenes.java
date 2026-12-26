package dev.trey.freight.client;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.freight.DockBlockEntity;
import dev.trey.freight.DockBlockEntity.Phase;
import dev.trey.freight.Freight;
import dev.trey.freight.Lane;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Hold W on a dock. Captions are read by tools/gen.py: the title and the first text of every say(...), in order. */
final class PonderScenes implements PonderPlugin {
    @Override public String getModId() { return Freight.MODID; }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> h) {
        h.forComponents(Freight.BOAT_ITEM.getId()).addStoryBoard("boat", PonderScenes::orders).addStoryBoard("shipping", PonderScenes::shipping).addStoryBoard("contracts", PonderScenes::contracts);
        h.forComponents(Freight.AIR_ITEM.getId()).addStoryBoard("air", PonderScenes::air).addStoryBoard("shipping", PonderScenes::shipping).addStoryBoard("contracts", PonderScenes::contracts);
        h.forComponents(Freight.CRATE.getId()).addStoryBoard("contracts", PonderScenes::contracts);
    }

    private static CreateSceneBuilder open(SceneBuilder b, int plate, float scale) {
        CreateSceneBuilder s = new CreateSceneBuilder(b);
        s.configureBasePlate(0, 0, plate);
        s.scaleSceneView(scale);
        s.showBasePlate();
        s.idle(5);
        return s;
    }

    private static void say(CreateSceneBuilder s, String text, Vec3 at) {
        int time = Math.max(60, 30 + text.length());
        s.overlay().showText(time).text(text).pointAt(at).placeNearTarget().attachKeyFrame();
        s.idle(time + 10);
    }

    private static void ship(CreateSceneBuilder s, BlockPos dock, Phase p, boolean air) {
        Lane l = new Lane(air, false, Direction.NORTH, Direction.EAST, 18, 18, air ? 5 : 3, air ? dock.getY() + 1 : dock.getY() - 0.11);
        s.world().modifyBlockEntity(dock, DockBlockEntity.class, d -> d.show(p, (long) DockRenderer.time(d.getLevel(), 0), l));
        if (p == Phase.COMING || p == Phase.LEAVING) s.idle(200);
    }

    private static void orders(SceneBuilder b, SceneBuildingUtil u) {
        b.title("boat", "Selling at a Boat Dock");
        CreateSceneBuilder s = open(b, 15, 0.6F);
        BlockPos dock = u.grid().at(7, 2, 6);
        s.world().showSection(u.select().fromTo(0, 1, 0, 14, 1, 14), Direction.UP);
        s.idle(15);
        s.world().showSection(u.select().position(dock), Direction.DOWN);
        s.idle(15);
        say(s, "Place a Boat Dock at the edge of the water and look at the water while you do it", u.vector().topOf(dock));
        s.overlay().showControls(u.vector().topOf(dock), Pointing.DOWN, 50).rightClick();
        s.idle(60);
        say(s, "Click it to see who wants what and what they give for it. New orders come in every morning", u.vector().topOf(dock));
        s.world().showSection(u.select().fromTo(5, 2, 7, 9, 4, 11), Direction.DOWN);
        s.idle(15);
        say(s, "Bring it what was ordered by pipe, belt or hopper. The goods wait until the buyer's ship is there", u.vector().centerOf(7, 2, 8));
        ship(s, dock, Phase.COMING, false);
        ship(s, dock, Phase.MOORED, false);
        say(s, "It loads as fast as you can deliver and pays as it does. A complete order pays a quarter more", u.vector().centerOf(7, 3, 3));
        say(s, "Hoppers may take the pay out if you allow it in the window", u.vector().topOf(dock));
        ship(s, dock, Phase.LEAVING, false);
        ship(s, dock, Phase.NONE, false);
        say(s, "Ships need a strip of open water: 32 blocks by 7 for a big one, 22 by 5 for a small one. The window tells what is in the way", u.vector().topOf(3, 1, 3));
        s.markAsFinished();
    }

    private static void air(SceneBuilder b, SceneBuildingUtil u) {
        b.title("air", "Selling at an Air Dock");
        CreateSceneBuilder s = open(b, 15, 0.6F);
        BlockPos dock = u.grid().at(7, 1, 10);
        s.world().showSection(u.select().position(dock), Direction.DOWN);
        s.idle(15);
        say(s, "An Air Dock needs no water, only open sky in front of it", u.vector().topOf(dock));
        s.world().showSection(u.select().fromTo(6, 1, 11, 8, 3, 14), Direction.DOWN);
        s.idle(15);
        ship(s, dock, Phase.COMING, true);
        ship(s, dock, Phase.MOORED, true);
        say(s, "Airships fetch orders like ships do. Between docks they are twice as fast and cost twice as much", u.vector().centerOf(7, 4, 5));
        ship(s, dock, Phase.LEAVING, true);
        ship(s, dock, Phase.NONE, true);
        s.markAsFinished();
    }

    private static void shipping(SceneBuilder b, SceneBuildingUtil u) {
        b.title("shipping", "Sending goods from dock to dock");
        CreateSceneBuilder s = open(b, 15, 0.6F);
        BlockPos dock = u.grid().at(7, 2, 6);
        s.world().showSection(u.select().fromTo(0, 1, 0, 14, 1, 14), Direction.UP);
        s.idle(15);
        s.world().showSection(u.select().position(dock).add(u.select().fromTo(5, 2, 7, 9, 4, 11)), Direction.DOWN);
        s.idle(15);
        s.overlay().showControls(u.vector().topOf(dock), Pointing.DOWN, 50).rightClick();
        s.idle(60);
        say(s, "Under Shipping you can tell a dock to send goods in place of filling orders. Choose where they should go", u.vector().topOf(dock));
        say(s, "Pay in the fee there. It depends on how far it is", u.vector().topOf(dock));
        ship(s, dock, Phase.COMING, false);
        ship(s, dock, Phase.MOORED, false);
        say(s, "A freighter comes and takes one fluid and any items. It sails when it is full, or when nothing more comes", u.vector().centerOf(7, 3, 3));
        ship(s, dock, Phase.LEAVING, false);
        ship(s, dock, Phase.NONE, false);
        say(s, "After a while it arrives at the other dock. Pipes and hoppers get the goods out there. They wait if nobody is around", u.vector().topOf(dock));
        s.markAsFinished();
    }

    private static void contracts(SceneBuilder b, SceneBuildingUtil u) {
        b.title("contracts", "Hauling cargo with your own ship");
        CreateSceneBuilder s = open(b, 15, 0.6F);
        BlockPos dock = u.grid().at(7, 2, 6);
        s.world().showSection(u.select().fromTo(0, 1, 0, 14, 1, 14), Direction.UP);
        s.idle(15);
        s.world().showSection(u.select().position(dock), Direction.DOWN);
        s.idle(15);
        say(s, "Every dock offers contracts: sealed cargo for another dock or port. Accept one in the window", u.vector().topOf(dock));
        var ship = s.world().showIndependentSection(u.select().fromTo(3, 2, 1, 12, 5, 4), Direction.DOWN);
        s.world().moveSection(ship, new Vec3(0, -0.6, 0), 0);
        s.idle(20);
        say(s, "Bring a ship with an Item Vault or a shipping container and let it lie still beside the dock. A train does as well", u.vector().centerOf(7, 3, 3));
        s.overlay().showControls(u.vector().topOf(dock), Pointing.DOWN, 50).rightClick();
        s.idle(60);
        say(s, "Press Load my ship. The dock puts the crates into the vault by itself", u.vector().centerOf(7, 3, 3));
        s.world().moveSection(ship, new Vec3(14, 0, 0), 80);
        s.idle(60);
        s.world().hideIndependentSection(ship, Direction.EAST);
        s.idle(20);
        say(s, "Go there and lie still beside the dock. It takes the crates off and pays you. They only count on the ship they were loaded on", u.vector().topOf(dock));
        s.markAsFinished();
    }
}
