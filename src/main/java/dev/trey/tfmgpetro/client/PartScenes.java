package dev.trey.tfmgpetro.client;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.arm.ArmBlockEntity;
import dev.trey.tfmgpetro.arm.Arms;
import dev.trey.tfmgpetro.dcs.ScreenBlockEntity;
import dev.trey.tfmgpetro.motor.MotorBlockEntity;
import dev.trey.tfmgpetro.plant.InstrumentBlockEntity;
import dev.trey.tfmgpetro.plant.LampBlock;
import dev.trey.tfmgpetro.power.BreakerBlock;
import dev.trey.tfmgpetro.power.PostBlock;
import dev.trey.tfmgpetro.steel.Dyeable;
import dev.trey.tfmgpetro.tank.LargeTankBlockEntity;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Hold W on the machines, instruments, the control system, power and the loading arm. Captions are read by tools/gen_data.py
 * like those in {@link PonderScenes}: the first text in say(...) and warn(...), in order.
 */
final class PartScenes {
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, path); }

    static void register(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(id("utility_pump"), id("feed_pump")).addStoryBoard("small_pumps", PartScenes::smallPumps);
        helper.forComponents(id("large_pump")).addStoryBoard("large_pump", PartScenes::largePump).addStoryBoard("pipeline", PonderScenes::pipeline);
        helper.forComponents(id("small_motor"), id("medium_motor"), id("large_motor")).addStoryBoard("motors", PartScenes::motors);
        helper.forComponents(id("flow_meter"), id("pressure_gauge"), id("pipe_label"), id("alarm_lamp")).addStoryBoard("instruments", PartScenes::instruments);
        helper.forComponents(id("pipeline_tap"), id("sorting_valve")).addStoryBoard("taps", PartScenes::taps);
        helper.forComponents(id("pipe_trestle"), id("pipe_bridge")).addStoryBoard("supports", PartScenes::supports);
        helper.forComponents(id("pipeline")).addStoryBoard("supports", PartScenes::supports).addStoryBoard("taps", PartScenes::taps);
        helper.forComponents(id("control_valve"), id("manifold")).addStoryBoard("valves", PartScenes::valves);
        helper.forComponents(id("control_computer"), id("control_box"), id("control_desk"), id("lcd_panel"), id("siren"))
                .addStoryBoard("dcs_link", PartScenes::dcsLink).addStoryBoard("dcs_screens", PartScenes::dcsScreens);
        helper.forComponents(id("loading_arm")).addStoryBoard("loading_arm", PartScenes::loadingArm);
        helper.forComponents(id("light_post"), id("solar_light_post"), id("battery_cabinet"), id("breaker_panel")).addStoryBoard("power", PartScenes::power);
        helper.forComponents(id("steel_catwalk"), id("dyeable_steel_ladder")).addStoryBoard("walkways", PartScenes::walkways);
    }

    // ---- small helpers, so a scene reads like its script ----

    private static CreateSceneBuilder open(SceneBuilder b, int plate, float scale, float down) {
        CreateSceneBuilder s = new CreateSceneBuilder(b);
        s.configureBasePlate(0, 0, plate);
        s.scaleSceneView(scale);
        s.setSceneOffsetY(-down);
        s.showBasePlate();
        s.idle(10);
        return s;
    }

    private static void show(CreateSceneBuilder s, Selection what, Direction from) {
        s.world().showSection(what, from);
        s.idle(10);
    }

    private static void words(CreateSceneBuilder s, String text, Vec3 at, PonderPalette color) {
        int time = Math.max(60, 30 + text.length());
        var t = s.overlay().showText(time).text(text).pointAt(at).placeNearTarget().attachKeyFrame();
        if (color != null) t.colored(color);
        s.idle(time + 10);
    }

    private static void say(CreateSceneBuilder s, String text, Vec3 at) { words(s, text, at, null); }
    private static void warn(CreateSceneBuilder s, String text, Vec3 at) { words(s, text, at, PonderPalette.RED); }

    private static void click(CreateSceneBuilder s, Vec3 at, ItemStack with) {
        var c = s.overlay().showControls(at, Pointing.DOWN, 50).rightClick();
        if (!with.isEmpty()) c.withItem(with);
        s.idle(7);
    }

    private static void sneakClick(CreateSceneBuilder s, Vec3 at) {
        s.overlay().showControls(at, Pointing.DOWN, 50).rightClick().whileSneaking();
        s.idle(7);
    }

    private static ItemStack wrench() { return BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:wrench")).getDefaultInstance(); }

    private static void tank(CreateSceneBuilder s, BlockPos corner, Selection all, String fluid, float level) {
        s.world().modifyBlockEntity(corner, LargeTankBlockEntity.class, t -> t.show(new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse(fluid)), 1000), level, -1, -1));
        s.world().modifyBlocks(all, x -> x, false);
    }

    private static void motor(CreateSceneBuilder s, BlockPos core, Selection turning, int rpm) {
        s.world().modifyBlockEntity(core, MotorBlockEntity.class, m -> m.show(rpm, rpm != 0));
        s.world().setKineticSpeed(turning, rpm);
    }

    private static void reading(CreateSceneBuilder s, BlockPos at, int flow, float pressure) {
        s.world().modifyBlockEntity(at, InstrumentBlockEntity.class, i -> i.show(flow, pressure));
    }

    private static CompoundTag view(int i) {
        try (var in = Minecraft.getInstance().getResourceManager().open(id("ponder/view" + i + ".nbt"))) {
            return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        } catch (java.io.IOException e) {
            return new CompoundTag();
        }
    }

    // ---- the scenes ----

    private static void smallPumps(SceneBuilder b, SceneBuildingUtil u) {
        b.title("small_pumps", "Utility Pumps and Boiler Feed Pumps");
        CreateSceneBuilder s = open(b, 9, 0.9F, 1);
        show(s, u.select().position(3, 1, 2), Direction.DOWN);
        say(s, "The Utility Pump moves three times as much as a Mechanical Pump and fits in one block", u.vector().topOf(3, 1, 2));
        show(s, u.select().fromTo(4, 1, 2, 6, 1, 2), Direction.WEST);
        s.world().setKineticSpeed(u.select().fromTo(3, 1, 2, 6, 1, 2), 64);
        say(s, "The shaft goes into one end", u.vector().centerOf(4, 1, 2));
        show(s, u.select().fromTo(0, 1, 2, 2, 1, 2), Direction.EAST);
        show(s, u.select().fromTo(3, 2, 2, 3, 3, 2), Direction.DOWN);
        say(s, "It draws from the flange on the other end and pumps upwards. A wrench turns it", u.vector().centerOf(3, 3, 2));
        show(s, u.select().fromTo(3, 1, 6, 5, 1, 6), Direction.DOWN);
        show(s, u.select().fromTo(6, 1, 6, 7, 1, 6), Direction.WEST);
        s.world().setKineticSpeed(u.select().fromTo(3, 1, 6, 7, 1, 6), 64);
        show(s, u.select().fromTo(0, 1, 6, 2, 1, 6), Direction.EAST);
        show(s, u.select().fromTo(4, 2, 6, 4, 3, 6), Direction.DOWN);
        say(s, "The Boiler Feed Pump works the same way. At 256 RPM one of them feeds three fully grown boilers for 3072 SU", u.vector().topOf(4, 1, 6));
        warn(s, "Neither of them can push a Pipeline. That takes a Between-Bearings Pump", u.vector().topOf(3, 1, 2));
        s.markAsFinished();
    }

    private static void largePump(SceneBuilder b, SceneBuildingUtil u) {
        b.title("large_pump", "The Large Between-Bearings Pump");
        CreateSceneBuilder s = open(b, 9, 0.85F, 1);
        show(s, u.select().fromTo(2, 1, 2, 6, 3, 6), Direction.DOWN);
        say(s, "It takes up 5 by 5 blocks and moves three times as much as the smaller one", u.vector().topOf(4, 3, 4));
        show(s, u.select().fromTo(4, 2, 0, 4, 2, 1), Direction.SOUTH);
        s.world().setKineticSpeed(u.select().fromTo(2, 1, 0, 6, 3, 6), 32);
        say(s, "The shaft goes in one block above the ground, on either side", u.vector().centerOf(4, 2, 1));
        show(s, u.select().fromTo(0, 1, 4, 1, 1, 4), Direction.EAST);
        show(s, u.select().fromTo(7, 1, 4, 8, 1, 4), Direction.WEST);
        say(s, "Pipes connect at the bottom, front and back. On a Pipeline one of these is enough for 1500 blocks", u.vector().centerOf(1, 1, 4));
        warn(s, "It needs 320 SU for every RPM. A Large Electric Motor can turn one at full speed", u.vector().centerOf(4, 2, 1));
        s.markAsFinished();
    }

    private static void motors(SceneBuilder b, SceneBuildingUtil u) {
        b.title("motors", "Turning power into rotation with Electric Motors");
        CreateSceneBuilder s = open(b, 9, 0.8F, 1);
        BlockPos small = u.grid().at(2, 1, 1), medium = u.grid().at(4, 1, 4), large = u.grid().at(5, 2, 7);
        Selection smallRow = u.select().fromTo(2, 1, 1, 4, 1, 1), mediumRow = u.select().fromTo(4, 1, 4, 6, 1, 4), largeRow = u.select().fromTo(5, 2, 7, 7, 2, 7);
        show(s, u.select().fromTo(2, 1, 1, 4, 1, 1), Direction.DOWN);
        show(s, u.select().fromTo(2, 1, 4, 6, 1, 4), Direction.DOWN);
        show(s, u.select().fromTo(3, 1, 6, 7, 3, 8), Direction.DOWN);
        say(s, "Three sizes: 4096, 40960 and 98304 SU at 256 RPM", u.vector().topOf(4, 3, 7));
        show(s, u.select().position(2, 1, 7), Direction.EAST);
        say(s, "They run on Forge Energy and take it on every block, from any cable", u.vector().centerOf(2, 1, 7));
        motor(s, small, smallRow, 64);
        motor(s, medium, mediumRow, 64);
        motor(s, large, largeRow, 64);
        say(s, "They only use what the load on the shaft needs, and a little when idling", u.vector().topOf(3, 1, 4));
        click(s, u.vector().topOf(medium), ItemStack.EMPTY);
        motor(s, medium, mediumRow, 128);
        say(s, "Click with an empty hand to set the speed, start or stop", u.vector().topOf(medium));
        click(s, u.vector().topOf(medium), wrench());
        s.world().setKineticSpeed(mediumRow, -128);
        say(s, "A wrench turns it the other way round", u.vector().topOf(medium));
        show(s, u.select().position(1, 1, 1), Direction.DOWN);
        s.world().modifyBlock(u.grid().at(1, 1, 1), x -> x.trySetValue(LeverBlock.POWERED, true), false);
        s.effects().indicateRedstone(u.grid().at(1, 1, 1));
        motor(s, small, smallRow, 0);
        say(s, "Redstone turns it down: signal 0 is the set speed, 15 stops it", u.vector().topOf(1, 1, 1));
        s.markAsFinished();
    }

    private static void instruments(SceneBuilder b, SceneBuildingUtil u) {
        b.title("instruments", "Reading pipes with gauges, meters and lamps");
        CreateSceneBuilder s = open(b, 9, 0.95F, 0);
        BlockPos gauge = u.grid().at(2, 2, 5), meter = u.grid().at(5, 2, 5), side = u.grid().at(7, 1, 4);
        reading(s, gauge, 0, 0);
        reading(s, meter, 0, 0);
        reading(s, side, 0, 0);
        show(s, u.select().fromTo(0, 1, 5, 8, 1, 5), Direction.DOWN);
        show(s, u.select().position(meter), Direction.DOWN);
        reading(s, meter, 512, 0);
        say(s, "A Flow Meter shows how much passes through a Pipeline or any Create pipe", u.vector().topOf(meter));
        show(s, u.select().position(gauge), Direction.DOWN);
        reading(s, gauge, 0, 0.7F);
        say(s, "Pressure is highest behind a pump and falls towards the next one, so a Pressure Gauge shows where a line is weak", u.vector().topOf(gauge));
        show(s, u.select().position(side), Direction.SOUTH);
        reading(s, side, 512, 0);
        BlockPos label = u.grid().at(3, 1, 4);
        s.world().modifyBlockEntity(label, InstrumentBlockEntity.class, i -> i.show(new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("tfmg:diesel")), 1), Direction.EAST));
        show(s, u.select().position(label), Direction.SOUTH);
        say(s, "A Pipe Label says what is inside and which way it flows", u.vector().centerOf(label));
        say(s, "All of them fit on top or at the side of a pipe. Meters and gauges also work with comparators and Display Links", u.vector().centerOf(side));
        show(s, u.select().fromTo(2, 1, 2, 3, 2, 2), Direction.DOWN);
        BlockPos onMotor = u.grid().at(2, 2, 2);
        motor(s, u.grid().at(2, 1, 2), u.select().fromTo(2, 1, 2, 3, 1, 2), 64);
        s.world().modifyBlock(onMotor, x -> x.trySetValue(LampBlock.LIGHT, LampBlock.Light.GREEN), false);
        say(s, "An Alarm Lamp on a motor, pump or terminal is green while that runs, and red when it stands still", u.vector().topOf(onMotor));
        show(s, u.select().fromTo(5, 1, 2, 6, 1, 2), Direction.DOWN);
        s.idle(15);
        s.world().modifyBlock(u.grid().at(5, 1, 2), x -> x.trySetValue(LeverBlock.POWERED, true), false);
        s.effects().indicateRedstone(u.grid().at(5, 1, 2));
        s.world().modifyBlock(u.grid().at(6, 1, 2), x -> x.trySetValue(LampBlock.LIGHT, LampBlock.Light.GREEN), false);
        say(s, "Anywhere else a redstone signal turns it green", u.vector().topOf(6, 1, 2));
        s.markAsFinished();
    }

    private static void taps(SceneBuilder b, SceneBuildingUtil u) {
        b.title("taps", "Branching off and sorting on a Pipeline");
        CreateSceneBuilder s = open(b, 13, 0.7F, 1);
        show(s, u.select().fromTo(0, 1, 9, 8, 1, 9), Direction.DOWN);
        show(s, u.select().position(4, 1, 8), Direction.SOUTH);
        say(s, "A Pipeline Tap goes on the side of any pipe of a finished line and takes a set amount of what passes", u.vector().topOf(4, 1, 8));
        show(s, u.select().fromTo(4, 1, 6, 4, 1, 7), Direction.SOUTH);
        Selection t = u.select().fromTo(3, 1, 3, 5, 3, 5);
        show(s, t, Direction.DOWN);
        tank(s, u.grid().at(3, 1, 3), t, "tfmg:diesel", 0.5F);
        click(s, u.vector().topOf(4, 1, 8), ItemStack.EMPTY);
        say(s, "Click it with an empty hand to set how much. Redstone turns it down, 15 shuts it", u.vector().topOf(4, 1, 8));
        show(s, u.select().position(9, 1, 9), Direction.WEST);
        say(s, "With a Sorting Valve at the receiving end the line may carry several fluids, one after the other", u.vector().topOf(9, 1, 9));
        show(s, u.select().position(9, 1, 8), Direction.SOUTH);
        show(s, u.select().position(9, 1, 10), Direction.NORTH);
        show(s, u.select().fromTo(10, 1, 9, 11, 1, 9), Direction.WEST);
        click(s, u.vector().topOf(9, 1, 9), BuiltInRegistries.ITEM.get(ResourceLocation.parse("tfmg:diesel_bucket")).getDefaultInstance());
        say(s, "Click each of its three sides with a bucket to choose what comes out there. Everything else leaves at the top", u.vector().topOf(9, 1, 9));
        warn(s, "A full outlet stops the line, so nothing ends up in the wrong tank", u.vector().topOf(11, 1, 9));
        s.markAsFinished();
    }

    private static void supports(SceneBuilder b, SceneBuildingUtil u) {
        b.title("supports", "Burying pipes and carrying them over gaps");
        CreateSceneBuilder s = open(b, 13, 0.7F, 2.5F);
        s.world().showSection(u.select().fromTo(0, 1, 3, 4, 1, 9), Direction.UP);
        s.idle(10);
        show(s, u.select().fromTo(5, 1, 6, 5, 4, 6), Direction.DOWN);
        say(s, "Click a pipe with grass, dirt, stone or concrete to bury it. A wrench digs it out again", u.vector().topOf(3, 1, 6));
        show(s, u.select().fromTo(6, 4, 6, 12, 4, 6), Direction.WEST);
        click(s, u.vector().centerOf(8, 4, 6), new ItemStack(BuiltInRegistries.ITEM.get(id("pipe_trestle"))));
        show(s, u.select().fromTo(8, 1, 6, 8, 3, 6), Direction.UP);
        say(s, "Click the underside of a pipe with a Pipe Trestle and it goes down to the ground by itself", u.vector().centerOf(8, 2, 6));
        show(s, u.select().fromTo(9, 3, 6, 12, 3, 6), Direction.WEST);
        say(s, "A Pipe Bridge runs along below the pipe across a gap. The pipe clamps to both", u.vector().centerOf(11, 3, 6));
        s.world().modifyBlocks(u.select().fromTo(8, 1, 6, 12, 3, 6), x -> x.trySetValue(Dyeable.COLOR, 5), false);
        click(s, u.vector().topOf(10, 4, 6), Items.YELLOW_DYE.getDefaultInstance());
        say(s, "One dye colours everything connected", u.vector().centerOf(10, 3, 6));
        s.markAsFinished();
    }

    private static void valves(SceneBuilder b, SceneBuildingUtil u) {
        b.title("valves", "Metering with a Control Valve, sharing with a Manifold");
        CreateSceneBuilder s = open(b, 9, 0.95F, 0);
        Selection t = u.select().fromTo(0, 1, 4, 1, 2, 5);
        show(s, t, Direction.DOWN);
        tank(s, u.grid().at(0, 1, 4), t, "tfmg:gasoline", 0.8F);
        show(s, u.select().fromTo(2, 1, 4, 3, 1, 4), Direction.WEST);
        say(s, "A Control Valve lets through exactly the amount you set, up to 3072 mB per tick", u.vector().topOf(2, 1, 4));
        click(s, u.vector().topOf(2, 1, 4), ItemStack.EMPTY);
        say(s, "Click to set it. Redstone turns it down, and a comparator reads the flow", u.vector().topOf(2, 1, 4));
        show(s, u.select().position(4, 1, 4), Direction.DOWN);
        show(s, u.select().fromTo(4, 1, 5, 4, 1, 6), Direction.NORTH);
        show(s, u.select().fromTo(4, 1, 2, 4, 1, 3), Direction.SOUTH);
        show(s, u.select().fromTo(5, 1, 4, 6, 1, 4), Direction.WEST);
        click(s, u.vector().topOf(4, 1, 4), wrench());
        say(s, "On a Manifold a wrench makes a side an inlet, with a green collar, or an outlet", u.vector().topOf(4, 1, 4));
        click(s, u.vector().topOf(4, 1, 4), ItemStack.EMPTY);
        say(s, "Click an outlet to set its share. What a full one cannot take goes to the others", u.vector().topOf(4, 1, 2));
        s.markAsFinished();
    }

    private static void dcsLink(SceneBuilder b, SceneBuildingUtil u) {
        b.title("dcs_link", "Linking a plant to a Control Computer");
        CreateSceneBuilder s = open(b, 9, 0.8F, 1);
        show(s, u.select().fromTo(1, 1, 6, 1, 2, 6), Direction.DOWN);
        say(s, "A Control Computer runs your plant. When you place it you get a four digit plant code", u.vector().centerOf(1, 2, 6));
        Selection t = u.select().fromTo(5, 1, 5, 7, 3, 7), m = u.select().fromTo(2, 1, 2, 4, 1, 2);
        show(s, t, Direction.DOWN);
        tank(s, u.grid().at(5, 1, 5), t, "tfmg:crude_oil", 0.6F);
        show(s, m, Direction.DOWN);
        sneakClick(s, u.vector().topOf(2, 1, 2));
        s.overlay().showOutline(PonderPalette.GREEN, "m", u.select().position(2, 1, 2), 110);
        s.overlay().showOutline(PonderPalette.GREEN, "p", u.select().position(4, 1, 2), 110);
        s.overlay().showOutline(PonderPalette.GREEN, "t", t, 110);
        say(s, "Sneak and click a motor, pump, tank, valve or gauge with empty hands, then type the code and a name such as TK-1", u.vector().topOf(2, 1, 2));
        say(s, "No cables or transmitters. It works at any distance, and shows the last value of what is not loaded", u.vector().topOf(6, 3, 6));
        show(s, u.select().fromTo(7, 1, 1, 7, 1, 2), Direction.DOWN);
        s.world().modifyBlock(u.grid().at(7, 1, 1), x -> x.trySetValue(RedstoneLampBlock.LIT, true), false);
        s.effects().indicateRedstone(u.grid().at(7, 1, 2));
        say(s, "A Control Redstone Box reads a redstone signal for the plant and gives one out, so it can run anything", u.vector().topOf(7, 1, 2));
        click(s, u.vector().centerOf(1, 2, 6), ItemStack.EMPTY);
        motor(s, u.grid().at(2, 1, 2), u.select().fromTo(2, 1, 2, 4, 1, 2), 128);
        say(s, "Click the computer to see the plant, start and stop things, and write its program with blocks or as text", u.vector().centerOf(1, 2, 6));
        s.markAsFinished();
    }

    private static void dcsScreens(SceneBuilder b, SceneBuildingUtil u) {
        b.title("dcs_screens", "Building a control room");
        CreateSceneBuilder s = open(b, 9, 0.8F, 2.5F);
        BlockPos main = u.grid().at(6, 4, 7);
        CompoundTag none = new CompoundTag();
        for (int x = 2; x <= 6; x++) for (int y = 2; y <= 4; y++) {
            boolean first = x == main.getX() && y == main.getY();
            s.world().modifyBlockEntity(u.grid().at(x, y, 7), ScreenBlockEntity.class, e -> e.show(none, 0, first ? 5 : 0, first ? 3 : 0));
        }
        for (int x = 3; x <= 5; x++) s.world().modifyBlockEntity(u.grid().at(x, 1, 4), ScreenBlockEntity.class, e -> e.show(none, 0, 1, 1));
        show(s, u.select().fromTo(0, 1, 7, 0, 2, 7), Direction.DOWN);
        show(s, u.select().fromTo(2, 1, 7, 6, 4, 7), Direction.DOWN);
        say(s, "LCD Panels join up to a wall of any size, up to 12 by 8", u.vector().centerOf(4, 3, 7));
        click(s, u.vector().centerOf(4, 3, 7), ItemStack.EMPTY);
        s.world().modifyBlockEntity(main, ScreenBlockEntity.class, e -> e.show(view(0), 0, 5, 3));
        say(s, "Click the wall and type the plant code", u.vector().centerOf(4, 3, 7));
        click(s, u.vector().centerOf(4, 3, 7), wrench());
        s.world().modifyBlockEntity(main, ScreenBlockEntity.class, e -> e.show(view(0), 3, 5, 3));
        say(s, "A wrench turns to the next page: plant, trends, alarms, overview", u.vector().centerOf(4, 3, 7));
        show(s, u.select().fromTo(3, 1, 4, 5, 1, 4), Direction.DOWN);
        for (int x = 3; x <= 5; x++) {
            int page = x == 3 ? 0 : x == 4 ? 1 : 2;
            s.world().modifyBlockEntity(u.grid().at(x, 1, 4), ScreenBlockEntity.class, e -> e.show(view(page == 0 ? 0 : 1), page, 1, 1));
        }
        say(s, "Control Desks show the same pages and open the full controls", u.vector().topOf(4, 1, 4));
        warn(s, "The red button on a desk is the emergency stop. It stays stopped until somebody resets it", u.vector().topOf(3, 1, 4));
        show(s, u.select().fromTo(8, 1, 6, 8, 2, 7), Direction.DOWN);
        say(s, "A Plant Siren sounds for alarms and speaks announcements. Link it like everything else", u.vector().centerOf(8, 2, 6));
        s.markAsFinished();
    }

    private static void loadingArm(SceneBuilder b, SceneBuildingUtil u) {
        b.title("loading_arm", "Filling trains and ships with a Loading Arm");
        CreateSceneBuilder s = open(b, 13, 0.68F, 3);
        BlockPos foot = u.grid().at(8, 1, 6);
        show(s, u.select().fromTo(8, 1, 6, 8, 3, 6), Direction.DOWN);
        show(s, u.select().fromTo(9, 1, 6, 9, 2, 6), Direction.WEST);
        s.world().setKineticSpeed(u.select().fromTo(8, 1, 6, 9, 2, 6), 64);
        say(s, "A Loading Arm needs rotation from a cogwheel beside its foot. It works at full rate from 64 RPM", u.vector().centerOf(9, 1, 6));
        Selection t = u.select().fromTo(8, 1, 7, 10, 2, 9);
        show(s, t, Direction.NORTH);
        tank(s, u.grid().at(8, 1, 7), t, "tfmg:diesel", 0.8F);
        say(s, "Tanks, pipes and a Pipeline Terminal connect to the foot", u.vector().topOf(9, 2, 8));
        var ship = s.world().showIndependentSection(u.select().fromTo(1, 1, 5, 4, 2, 7), Direction.EAST);
        s.idle(20);
        s.world().modifyBlockEntity(foot, ArmBlockEntity.class, a -> a.show(new Vec3(5.05, 2.5, 6.5), new Vec3(1, 0, 0)));
        s.idle(30);
        say(s, "When a train or a ship with a tank stands still within about five blocks, it swings over and connects by itself", u.vector().centerOf(4, 2, 6));
        say(s, "On a ship it looks for a port on the hull, such as a Portable Fluid Interface or a Docking Connector", u.vector().centerOf(4, 2, 6));
        click(s, u.vector().centerOf(8, 2, 6), ItemStack.EMPTY);
        say(s, "Click the arm to choose between filling and emptying. Redstone pauses it", u.vector().centerOf(8, 2, 6));
        s.world().modifyBlockEntity(foot, ArmBlockEntity.class, a -> a.show(null, new Vec3(0, 1, 0)));
        s.idle(10);
        s.world().moveSection(ship, new Vec3(-6, 0, 0), 60);
        s.idle(30);
        say(s, "It lets go the moment they set off", u.vector().centerOf(8, 3, 6));
        s.markAsFinished();
    }

    private static void power(SceneBuilder b, SceneBuildingUtil u) {
        b.title("power", "Light posts, batteries and breakers");
        CreateSceneBuilder s = open(b, 9, 0.75F, 2.5F);
        Selection posts = u.select().fromTo(1, 1, 2, 1, 6, 2).add(u.select().fromTo(7, 1, 2, 7, 5, 2));
        show(s, posts, Direction.DOWN);
        s.world().modifyBlocks(posts, x -> x.trySetValue(PostBlock.LIT, true), false);
        say(s, "Light Posts light a wide area, keep monsters from appearing there and keep their chunk loaded", u.vector().topOf(1, 6, 2));
        say(s, "The wired one takes Forge Energy at its foot. The solar one needs only open sky", u.vector().topOf(7, 5, 2));
        show(s, u.select().fromTo(3, 1, 6, 5, 2, 6), Direction.DOWN);
        say(s, "Battery Cabinets that touch work as one. Each stores 4 million FE", u.vector().topOf(4, 2, 6));
        show(s, u.select().position(4, 1, 5), Direction.SOUTH);
        show(s, u.select().fromTo(4, 2, 5, 5, 2, 5), Direction.DOWN);
        motor(s, u.grid().at(4, 2, 5), u.select().fromTo(4, 2, 5, 5, 2, 5), 64);
        say(s, "A Breaker Panel takes power at the back and gives it out at the top, left, right and bottom, in that order of importance", u.vector().centerOf(4, 1, 5));
        s.world().modifyBlock(u.grid().at(4, 1, 5), x -> x.trySetValue(BreakerBlock.ON[3], false).trySetValue(BreakerBlock.ON[2], false), false);
        warn(s, "When power runs short it drops the last ones first, and tries them again after 30 seconds", u.vector().centerOf(4, 1, 5));
        s.markAsFinished();
    }

    private static void walkways(SceneBuilder b, SceneBuildingUtil u) {
        b.title("walkways", "Ladders and catwalks");
        CreateSceneBuilder s = open(b, 9, 0.85F, 1.5F);
        show(s, u.select().fromTo(2, 1, 4, 6, 3, 7), Direction.DOWN);
        show(s, u.select().fromTo(2, 3, 3, 6, 3, 3), Direction.SOUTH);
        say(s, "Steel Catwalks put up their own railings. A wrench opens or closes one side", u.vector().topOf(5, 3, 3));
        show(s, u.select().fromTo(3, 1, 3, 3, 2, 3), Direction.SOUTH);
        s.world().modifyBlocks(u.select().fromTo(2, 1, 3, 6, 3, 3), x -> x.trySetValue(Dyeable.COLOR, 5), false);
        click(s, u.vector().topOf(4, 3, 3), Items.YELLOW_DYE.getDefaultInstance());
        say(s, "One dye colours everything connected, ladders too", u.vector().centerOf(3, 2, 3));
        s.markAsFinished();
    }

    private PartScenes() {}
}
