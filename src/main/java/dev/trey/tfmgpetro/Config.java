package dev.trey.tfmgpetro;

import net.neoforged.neoforge.common.ModConfigSpec;

/** COMMON config: loaded during mod loading, so it is ready before datapacks (and recipe conditions) load. */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue FORCE_CRACKING_ROUTE = B
            .comment("Removes TFMG's shortcut recipe that turns naphtha straight into ethylene + propylene in a",
                    "heated vat. With this on, ethylene and propylene only come from cracking feeds into charge gas",
                    "and fractionating it in a distillation tower. Takes effect on /reload or world load.")
            .define("forceCrackingRoute", true);

    private static final ModConfigSpec.BooleanValue FAST_STEEL = B
            .comment("Lets TFMG's own steel tanks do the same with much less work: fluid going in or out no longer visits every block of the tank,",
                    "and blocks that only stand there are not asked to draw. Turn it off if another mod changes those tanks too.")
            .define("fasterSteelTanks", true);

    private static final ModConfigSpec.IntValue MAX_TANK_WIDTH = B
            .comment("Longest side of a large steel tank's footprint, in blocks. Size does not affect pumping lag.",
                    "Must be the same on server and clients.")
            .defineInRange("maxLargeTankWidth", 48, 1, 64);
    private static final ModConfigSpec.IntValue MAX_TANK_HEIGHT = B
            .comment("Tallest large steel tank, in blocks.")
            .defineInRange("maxLargeTankHeight", 48, 1, 64);

    public static int maxTankWidth() { return MAX_TANK_WIDTH.get(); }
    public static int maxTankHeight() { return MAX_TANK_HEIGHT.get(); }

    private static final ModConfigSpec.IntValue FLARE_OVERFLOW = B
            .comment("A TFMG flarestack standing on a large steel tank burns off what goes over this fill percentage.",
                    "0 turns that off.")
            .defineInRange("flareOverflowPercent", 95, 0, 100);
    private static final ModConfigSpec.IntValue TANK_LIST_RANGE = B
            .comment("How far (in blocks) a display link on a large tank looks for other large tanks to list.")
            .defineInRange("displayBoardTankRange", 96, 0, 512);

    /** OFF: nothing ever burns. SAFE: flames, noise and lost fuel on the tank itself. LEAKS: also holes, spills and burning puddles, but no block is ever broken. FULL: the real thing. */
    public enum TankFires { OFF, SAFE, LEAKS, FULL }

    static { B.comment("Fires, explosions and firefighting. All of it is off unless mode is SAFE, LEAKS or FULL; use /reload afterwards for the recipes of the firefighting gear.",
            "Large steel tanks and big units holding fuel can catch fire: from an explosion, lightning, a real fire beside them, a player's burning arrow, or flint and steel. Mobs never light anything.",
            "Oils and diesels only burn. Gases and light fuels like gasoline go up with a bang.").push("tankFires"); }
    private static final ModConfigSpec.EnumValue<TankFires> FIRES = B
            .comment("OFF = nothing ever burns. SAFE = fire and bangs, hurts whoever stands close, never breaks or ignites blocks.",
                    "LEAKS = also: player arrows and bullets punch holes, fuel runs out and burns on the ground. Still no block is ever broken.",
                    "FULL = all of that, and explosions break blocks and fire spreads. A tank of gasoline that goes off is gone.")
            .defineEnum("mode", TankFires.OFF);
    private static final ModConfigSpec.BooleanValue EXPLOSIONS = B
            .comment("Let gases and light fuels explode. If false they only burn, like oil.").define("explosions", true);
    private static final ModConfigSpec.BooleanValue IGNITE_BY_EXPLOSION = B
            .comment("Explosions (TNT, shells) that hit a tank set it on fire. Those of creepers and other mobs never do.").define("explosionsIgniteTanks", true);
    private static final ModConfigSpec.IntValue BURN_SECONDS = B
            .comment("How long something burns before the fire dies by itself. A water bucket puts it out at once.")
            .defineInRange("burnSeconds", 120, 1, 3600);
    private static final ModConfigSpec.IntValue FUSE = B.comment("Seconds until gases and light fuels go off. Water or foam that comes down on them holds that up.").defineInRange("fuseSeconds", 5, 1, 600);
    private static final ModConfigSpec.BooleanValue LIGHTNING = B.comment("Lightning lights what it hits. A lightning rod close by draws it away.").define("lightningIgnites", true),
            SPREAD = B.comment("A fire that nobody fights goes over to tanks and units within 4 blocks after ten seconds.").define("spreadToNeighbours", true),
            UNITS_BURN = B.comment("Columns, furnaces, quench towers and exchangers can burn too. They stand still while they do and are never damaged by it.").define("bigUnitsBurn", true);
    private static final ModConfigSpec.IntValue MONITOR_RATE = B.comment("mB of water or foam a fire monitor uses per tick while it sprays.").defineInRange("monitorRate", 200, 1, 1600),
            MONITOR_RANGE = B.comment("How far away a fire monitor sees a fire, in blocks.").defineInRange("monitorRange", 48, 4, 128);
    private static final ModConfigSpec.DoubleValue BURN_RATE = B
            .comment("Percent of the tank's capacity a fire uses up per second.").defineInRange("burnPercentPerSecond", 0.25, 0, 100);
    private static final ModConfigSpec.DoubleValue MAX_POWER = B
            .comment("Strongest explosion a full tank can make. TNT is 4, a charged creeper 6.").defineInRange("maxExplosionPower", 8.0, 0, 64);
    private static final ModConfigSpec.DoubleValue MAX_BLAST = B
            .comment("Strongest explosion when a tank bursts in FULL. It grows with what is in it: a full 5 x 5 x 9 tank makes 10.").defineInRange("maxTankBlast", 14.0, 0, 64);
    private static final ModConfigSpec.BooleanValue GUNS = B
            .comment("Player bullets and cannon shots punch holes in LEAKS and FULL. For NTGL, Create Gunsmithing and Create Big Cannons.").define("gunsAndCannons", true);
    public static final ModConfigSpec.DoubleValue HOT_IGNITION = B
            .comment("Chance a burning arrow or incendiary shot ignites fuel when it makes a new tank hole. 0 never, 1 always.")
            .defineInRange("burningProjectileIgnitionChance", 1.0, 0, 1),
            BULLET_IGNITION = B.comment("Chance an ordinary bullet or cannon shot ignites fuel when it makes a new tank hole. 0 never, 1 always.")
                    .defineInRange("bulletIgnitionChance", 0.15, 0, 1);
    /** The old key was holesPerMachine, 6 by itself. What somebody chose there, also none at all, stays. */
    public static int holesByDefault(@javax.annotation.Nullable String file) {
        var m = java.util.regex.Pattern.compile("(?m)^\\s*holesPerMachine\\s*=\\s*(\\d{1,3})").matcher(file == null ? "" : file);
        int was = m.find() ? Integer.parseInt(m.group(1)) : 6;
        return was == 6 ? 64 : Math.min(256, was);
    }
    public static final ModConfigSpec.IntValue HOLES = B.comment("At this limit the oldest holes merge to make room for the next shot. Set to 0 to disable holes.").defineInRange("maxPuncturesPerMachine", holesByDefault(fileAsItWas()), 0, 256);
    private static final ModConfigSpec.IntValue HOLE_RATE = B.comment("mB per second out of a hole with one block of fluid above it. Four blocks make it twice that.").defineInRange("holeRate", 250, 1, 10_000),
            PUDDLE = B.comment("Most blocks of ground one puddle covers.").defineInRange("largestPuddle", 300, 10, 1000);
    private static final ModConfigSpec.IntValue EXPLOSION_LOSS = B
            .comment("Percent of its contents a tank loses when it explodes.").defineInRange("explosionFluidLossPercent", 20, 0, 100);
    static { B.pop(); }

    public static int flareOverflowPercent() { return FLARE_OVERFLOW.get(); }
    public static int tankListRange() { return TANK_LIST_RANGE.get(); }
    public static TankFires tankFires() { return FIRES.get(); }
    /** Holes, spills and burning puddles. */
    public static boolean leaks() { return FIRES.get().ordinal() >= TankFires.LEAKS.ordinal(); }
    public static double maxTankBlast() { return MAX_BLAST.get(); }
    public static boolean gunsPuncture() { return GUNS.get(); }
    public static int holesPerMachine() { return HOLES.get(); }
    public static int holeRate() { return HOLE_RATE.get(); }
    public static int largestPuddle() { return PUDDLE.get(); }
    public static boolean firesOn() { return FIRES.get() != TankFires.OFF; }
    public static int fuseSeconds() { return FUSE.get(); }
    public static boolean lightningIgnites() { return LIGHTNING.get(); }
    public static boolean firesSpread() { return SPREAD.get(); }
    public static boolean unitsBurn() { return UNITS_BURN.get(); }
    public static int monitorRate() { return MONITOR_RATE.get(); }
    public static int monitorRange() { return MONITOR_RANGE.get(); }
    public static boolean tankExplosions() { return EXPLOSIONS.get(); }
    public static boolean explosionsIgniteTanks() { return IGNITE_BY_EXPLOSION.get(); }
    public static int burnSeconds() { return BURN_SECONDS.get(); }
    public static double burnPercentPerSecond() { return BURN_RATE.get(); }
    public static double maxExplosionPower() { return MAX_POWER.get(); }
    public static int explosionLossPercent() { return EXPLOSION_LOSS.get(); }
    /** Self-test only. */
    public static void setTankFires(TankFires mode) { FIRES.set(mode); }

    static { B.comment("Distillation tower heights. TFMG only ever needs one industrial pipe between outputs.").push("towers"); }
    private static final ModConfigSpec.BooleanValue TALL_TOWERS = B
            .comment("Fluids that are hard to separate need more industrial pipes between the outputs, so a taller tower.",
                    "Off = every tower works with one pipe between outputs, like stock TFMG.")
            .define("tallTowers", true);
    private static final ModConfigSpec.BooleanValue SPLITTERS = B
            .comment("Charge gas gives ethylene-ethane and propylene-propane mixes that need their own splitter towers.",
                    "Off = the charge gas tower gives pure ethylene and propylene. Takes effect on /reload or world load.")
            .define("requireSplitters", true);
    private static final java.util.Map<String, ModConfigSpec.IntValue> SPACING = new java.util.HashMap<>();

    static {
        B.comment("Industrial pipes needed between two outputs. Height = 1 + outputs + pipes x (outputs - 1), at most 32.").push("pipesBetweenOutputs");
        for (PetroContent.Spacing s : PetroContent.TOWER_SPACING) {
            if (!SPACING.containsKey(s.key())) SPACING.put(s.key(), B.comment(s.why()).defineInRange(s.key(), s.pipes(), 1, 29));
        }
        B.pop(2);
    }

    public static boolean requireSplitters() {
        try {
            return SPLITTERS.get();
        } catch (IllegalStateException notLoadedYet) {
            return SPLITTERS.getDefault();
        }
    }

    /** Industrial pipes a tower needs between outputs for this fluid. */
    public static int towerSpacing(String fluid) {
        if (TALL_TOWERS.get()) for (PetroContent.Spacing s : PetroContent.TOWER_SPACING) if (s.fluid().equals(fluid)) return SPACING.get(s.key()).get();
        return 1;
    }

    static { B.comment("Light posts, batteries, breakers, sirens and power lines. FE is meant to come back at about 80% of the rotation that made it.").push("power"); }
    private static final ModConfigSpec.IntValue POST_USE = B.comment("FE per tick of the wired light post with everything on.").defineInRange("lightPostUse", 40, 1, 10_000),
            SOLAR_USE = B.comment("The same for the solar one. Its panel gives up to five times this at noon.").defineInRange("solarPostUse", 20, 1, 10_000),
            POST_RADIUS = B.comment("Blocks around the wired post that are lit and free of new monsters.").defineInRange("lightPostRadius", 32, 8, 64),
            SOLAR_RADIUS = B.comment("The same for the solar one.").defineInRange("solarPostRadius", 24, 8, 64),
            POST_CHUNKS = B.comment("Chunks a wired post keeps loaded: 0 its own, 1 three by three, -1 none, for solar ones neither.").defineInRange("lightPostChunks", 0, -1, 1),
            POSTS_MOST = B.comment("Posts that may keep chunks loaded, in each dimension.").defineInRange("lightPostsLoading", 16, 0, 1000),
            BATTERY_ROOM = B.comment("FE one battery cabinet holds.").defineInRange("batteryCapacity", 4_000_000, 1000, 100_000_000),
            BATTERY_RATE = B.comment("FE per tick each cabinet takes and gives.").defineInRange("batteryRate", 4000, 1, 1_000_000),
            BREAKER_RATE = B.comment("FE per tick a breaker panel can hand on.").defineInRange("breakerRate", 16_000, 1, 1_000_000),
            LINE_SPAN = B.comment("Blocks a wire between two pylons may be long.").defineInRange("pylonSpan", 128, 8, 512),
            LINE_RATE = B.comment("FE per tick a power line carries, all of its pylons together.").defineInRange("powerLineRate", 32_000, 1, 10_000_000),
            LINE_LOSS = B.comment("Percent lost on every 1,000 blocks of wire.").defineInRange("powerLineLoss", 2, 0, 50),
            PYLONS_KEEP = B.comment("Pylons that may keep 3 x 3 chunks loaded, in each dimension. A wrench switches that for one pylon.").defineInRange("pylonsLoading", 8, 0, 1000),
            SIREN_RANGE = B.comment("How far sirens and announcements reach, in blocks. 0 for silence.").defineInRange("sirenRange", 64, 0, 256);
    public static int postUse() { return POST_USE.get(); }
    public static int solarUse() { return SOLAR_USE.get(); }
    public static int postRadius() { return POST_RADIUS.get(); }
    public static int solarRadius() { return SOLAR_RADIUS.get(); }
    public static int postChunks() { return POST_CHUNKS.get(); }
    public static int postsMost() { return POSTS_MOST.get(); }
    public static int batteryCapacity() { return BATTERY_ROOM.get(); }
    public static int batteryRate() { return BATTERY_RATE.get(); }
    public static int lineSpan() { return LINE_SPAN.get(); }
    public static int lineRate() { return LINE_RATE.get(); }
    public static int lineLoss() { return LINE_LOSS.get(); }
    public static int pylonsKeep() { return PYLONS_KEEP.get(); }
    public static int breakerRate() { return BREAKER_RATE.get(); }
    public static int sirenRange() { return SIREN_RANGE.get(); }
    static { B.pop(); }

    static { B.comment("The big units: columns, quench tower, cabin furnace, cooling tower, chiller.").push("units"); }
    private static final ModConfigSpec.DoubleValue TALLNESS = B.comment("Height of columns: 1 makes the ethylene splitter 60 and the propylene splitter 72 blocks, 0.5 half of that.").defineInRange("columnTallness", 1.0, 0.2, 2);
    private static final ModConfigSpec.IntValue COLUMN_RATE = B.comment("mB of feed a cooled column splits per tick. Without cooling two fifths of it.").defineInRange("columnRate", 40, 1, 10_000),
            FURNACE_RATE = B.comment("mB of feed one furnace section cracks per tick.").defineInRange("furnaceRate", 10, 1, 10_000),
            FURNACE_FUEL = B.comment("mB of fuel one furnace section burns per tick.").defineInRange("furnaceFuel", 5, 0, 10_000),
            QUENCH_RATE = B.comment("mB of hot gas a quench tower cools per tick.").defineInRange("quenchRate", 120, 1, 10_000),
            COOLING_RATE = B.comment("mB of warm water one cooling cell cools per tick at 256 RPM.").defineInRange("coolingRate", 100, 1, 10_000),
            CHILLER_RATE = B.comment("mB of cooling fluid a chiller chills per tick at 256 RPM.").defineInRange("chillerRate", 40, 1, 10_000),
            TRAIN_RATE = B.comment("The same for each section of a chiller train.").defineInRange("trainRate", 100, 1, 10_000),
            PIPE_RATE = B.comment("mB per tick a line of big pipes passes at most.").defineInRange("bigPipeRate", 16_000, 100, 1_000_000),
            UNIT_REACH = B.comment("How far a unit on a ship may be off its foundation, in blocks, to be lowered onto it.").defineInRange("shipReach", 4, 0, 32);
    private static final ModConfigSpec.DoubleValue CHILLER_STRESS = B.comment("Stress a chiller skid needs, in SU per RPM.").defineInRange("chillerLoad", 384.0, 0, 65536),
            TRAIN_STRESS = B.comment("Stress each section of a chiller train needs, in SU per RPM. These are the big compressors of a plant.").defineInRange("trainLoad", 768.0, 0, 65536),
            COOLING_STRESS = B.comment("Stress the fan of each cooling tower cell needs, in SU per RPM.").defineInRange("coolingLoad", 128.0, 0, 65536),
            FURNACE_STRESS = B.comment("Stress the fans of each furnace section need, in SU per RPM. A section of the big one is worth three.").defineInRange("furnaceLoad", 256.0, 0, 65536),
            TOWER_STRESS = B.comment("Stress the pumps of a tower need, in SU per RPM, before the trays.").defineInRange("towerLoad", 48.0, 0, 65536),
            TRAY_STRESS = B.comment("And for each layer inside. A tower 3 wide with 14 trays is the work of one large motor; 4 wide half more, 5 wide twice as much.").defineInRange("trayLoad", 24.0, 0, 65536),
            LOAD = B.comment("All of these together, and the cold box: 2 = a plant needs twice the power, 0.5 = half.").defineInRange("load", 1.0, 0, 100),
            IDLE = B.comment("What part of its full rate a tower or furnace does without any rotation.").defineInRange("withoutRotation", 0.25, 0, 1);
    private static final ModConfigSpec.BooleanValue PUSH = B.comment("Machines and towers push their products into big pipes by themselves while they turn. Off: every outlet needs a pump.").define("machinesPumpThemselves", false);
    private static final ModConfigSpec.BooleanValue CROWNS = B.comment("Let cooling towers take the hot water of the mod CROWNS. Its blocks are never touched, only the water.").define("crownsHotWater", false);
    private static final ModConfigSpec.IntValue EXCHANGER_RATE = B.comment("mB of hot gas a heat exchanger takes per tick.").defineInRange("exchangerRate", 120, 1, 10_000),
            STARTUP = B.comment("Seconds a column, quench tower, exchanger or chiller needs from standing still to its full rate. It does that by itself. 0 = always at once.").defineInRange("startupSeconds", 0, 0, 3600);
    private static final ModConfigSpec.BooleanValue TRIPS = B.comment("A unit that loses its cooling water while it works shuts itself down and sends its gas to a flare close by.",
            "A click or the control room starts it again. Off = it only waits for water.").define("trips", false);
    private static final ModConfigSpec.IntValue TRIP_SECONDS = B.comment("Seconds without cooling before that happens.").defineInRange("tripSeconds", 10, 1, 3600),
            FLARE_REACH = B.comment("How far away that flare may be, in blocks.").defineInRange("tripFlareReach", 96, 0, 256);
    static { B.pop(); }
    public static double columnTallness() { return TALLNESS.get(); }
    public static int unitColumnRate() { return COLUMN_RATE.get(); }
    public static int unitFurnaceRate() { return FURNACE_RATE.get(); }
    public static int unitFurnaceFuel() { return FURNACE_FUEL.get(); }
    public static int unitQuenchRate() { return QUENCH_RATE.get(); }
    public static int unitCoolingRate() { return COOLING_RATE.get(); }
    public static int unitChillerRate() { return CHILLER_RATE.get(); }
    public static int unitTrainRate() { return TRAIN_RATE.get(); }
    public static double unitChillerStress() { return CHILLER_STRESS.get() * LOAD.get(); }
    public static double unitTrainStress() { return TRAIN_STRESS.get() * LOAD.get(); }
    public static double unitCoolingStress() { return COOLING_STRESS.get() * LOAD.get(); }
    public static double unitFurnaceStress() { return FURNACE_STRESS.get() * LOAD.get(); }
    public static double unitTowerStress(int trays) { return (TOWER_STRESS.get() + TRAY_STRESS.get() * trays) * LOAD.get(); }
    public static double unitIdle() { return IDLE.get(); }
    public static int bigPipeRate() { return PIPE_RATE.get(); }
    public static int unitReach() { return UNIT_REACH.get(); }
    public static int unitExchangerRate() { return EXCHANGER_RATE.get(); }
    public static int unitStartup() { return testStartup >= 0 ? testStartup : STARTUP.get(); }
    public static boolean unitTrips() { return testTrips || TRIPS.get(); }
    public static int unitTripSeconds() { return TRIP_SECONDS.get(); }
    public static int unitFlareReach() { return FLARE_REACH.get(); }
    /** Self-test only. */
    public static int testStartup = -1;
    public static boolean testTrips;
    public static boolean testCrowns;
    public static boolean unitPumps() { return PUSH.get(); }
    public static boolean unitCrowns() { return testCrowns || CROWNS.get(); }

    static { B.comment("The gas plant and liquid gas.").push("gas"); }
    private static final ModConfigSpec.IntValue GAS_RATE = B.comment("mB of gas an amine tower, a glycol tower or a turboexpander takes per tick. A separator takes twice as much.").defineInRange("gasRate", 120, 1, 10_000),
            LNG_RATE = B.comment("mB of methane a cold box turns into a tenth as much liquid per tick at 256 RPM.").defineInRange("lngRate", 100, 1, 10_000);
    private static final ModConfigSpec.DoubleValue LNG_STRESS = B.comment("Stress a cold box needs, in SU per RPM.").defineInRange("coldBoxLoad", 1152.0, 0, 65536),
            EXPANDER_POWER = B.comment("SU a turboexpander gives while it works.").defineInRange("expanderSu", 8192.0, 0, 1_000_000);
    static { B.pop(); }
    public static int gasRate() { return GAS_RATE.get(); }
    public static int lngRate() { return LNG_RATE.get(); }
    public static double lngStress() { return LNG_STRESS.get() * LOAD.get(); }
    public static double expanderPower() { return EXPANDER_POWER.get(); }

    static { B.comment("Drilling, wells and fracking. What is in the ground is worked out from the seed of the world; nothing is generated.").push("wells"); }
    private static final ModConfigSpec.DoubleValue DRILL_SPEED = B.comment("Blocks a drill string cuts per second through stone at 256 RPM with mud. Without mud half.").defineInRange("drillSpeed", 2.0, 0.01, 100), DRILL_STRESS = B.comment("Stress a drilling rig needs, in SU per RPM.").defineInRange("drillSuPerRpm", 48.0, 0, 65536),
            DECLINE = B.comment("Hours of flowing in which a well loses most of its first pressure. It then goes on with what is left for good. 0 = wells never weaken.").defineInRange("declineHours", 3.0, 0, 10_000),
            FLOOR = B.comment("What part of its first flow is left then.").defineInRange("declineTo", 0.3, 0, 1), FRAC_STRESS = B.comment("Stress a pump head needs, in SU per RPM.").defineInRange("fracPumpSuPerRpm", 32.0, 0, 65536);
    private static final ModConfigSpec.IntValue WELL_OIL = B.comment("mB of crude per tick from the richest oil.").defineInRange("oilRate", 60, 0, 100_000), WELL_GAS = B.comment("mB of raw gas per tick from the richest gas.").defineInRange("gasRate", 160, 0, 100_000),
            WELL_NEAR = B.comment("Wells closer than this to each other share what is there.").defineInRange("spacing", 24, 0, 1000), FRAC_VOLUME = B.comment("Buckets of pressurized fluid one frack takes.").defineInRange("fracBuckets", 400, 1, 1_000_000),
            FRAC_LEAST = B.comment("mB per tick it takes to crack the rock. With less most of it only leaks away.").defineInRange("fracRate", 150, 1, 100_000), FRAC_PUMP = B.comment("mB a pump head moves per tick at 256 RPM.").defineInRange("fracPumpRate", 50, 1, 100_000),
            FRAC_MIXER = B.comment("mB a frac mixer mixes per tick at 256 RPM.").defineInRange("fracMixerRate", 200, 1, 100_000), INTERFACE = B.comment("How far a frac interface reaches out to a wellhead, in blocks.").defineInRange("interfaceReach", 8, 2, 32),
            AREA = B.comment("Size of oil and gas fields, in blocks. Changing it moves all of them.").defineInRange("fieldSize", 220, 32, 10_000), WELL_MUD = B.comment("mB of drilling mud for every block.").defineInRange("mudPerBlock", 50, 0, 10_000);
    static { B.pop(); }
    public static double drillSpeed() { return DRILL_SPEED.get(); }
    public static double drillStress() { return DRILL_STRESS.get(); }
    public static double declineHours() { return DECLINE.get(); }
    public static double declineTo() { return FLOOR.get(); }
    public static double fracPumpStress() { return FRAC_STRESS.get(); }
    public static int wellOil() { return WELL_OIL.get(); }
    public static int wellGas() { return WELL_GAS.get(); }
    public static int wellSpacing() { return WELL_NEAR.get(); }
    public static int fracBuckets() { return FRAC_VOLUME.get(); }
    public static int fracRate() { return FRAC_LEAST.get(); }
    public static int fracPumpRate() { return FRAC_PUMP.get(); }
    public static int fracMixerRate() { return FRAC_MIXER.get(); }
    public static int interfaceReach() { return INTERFACE.get(); }
    public static int fieldSize() { return AREA.get(); }
    public static int mudPerBlock() { return WELL_MUD.get(); }

    static { B.comment("The metering valve.").push("trade"); }
    private static final ModConfigSpec.IntValue METER_RATE = B.comment("mB per tick a metering valve lets through.").defineInRange("meterRate", 500, 1, 16_000);
    static { B.pop(); }
    public static int meterRate() { return METER_RATE.get(); }

    static { B.comment("The loading arm.").push("loadingArm"); }
    private static final ModConfigSpec.IntValue ARM_RATE = B.comment("mB per tick it moves at 64 RPM and more.").defineInRange("rate", 1000, 1, 16_000);
    private static final ModConfigSpec.DoubleValue ARM_STRESS = B.comment("Stress it needs, in SU per RPM. It works at full rate from 64 RPM on, slower below that, and swings faster the faster it turns.").defineInRange("stress", 8.0, 0, 1024);
    public static int armRate() { return ARM_RATE.get(); }
    public static double armStress() { return ARM_STRESS.get(); }
    static { B.pop(); }

    static { B.comment("The control system.").push("control"); }
    private static final ModConfigSpec.IntValue DCS_DEVICES = B.comment("Devices one control system can have.").defineInRange("devices", 200, 1, 1000);
    private static final ModConfigSpec.IntValue TABLET = B.comment("How far from its computer a tablet works, in blocks. 0 = everywhere, in every dimension.").defineInRange("tabletRange", 0, 0, 1_000_000);
    public static int tabletRange() { return TABLET.get(); }
    public static int dcsDevices() { return DCS_DEVICES.get(); }
    static { B.pop(); }

    static { B.comment("The between-bearings pump.").push("bigPump"); }
    private static final ModConfigSpec.IntValue PUMP_FLOW = B
            .comment("How many times the flow of a mechanical pump at the same speed. A mechanical pump moves half its RPM in mB per tick.")
            .defineInRange("flow", 8, 1, 64);
    private static final ModConfigSpec.DoubleValue PUMP_STRESS = B
            .comment("Stress impact in SU per RPM. A mechanical pump is 4.").defineInRange("suPerRpm", 128.0, 0.0, 65536.0);
    private static final ModConfigSpec.IntValue PUMP_RANGE = B
            .comment("How many pipes it reaches on either side. A mechanical pump reaches 16.").defineInRange("range", 128, 1, 256);
    static { B.pop().comment("The large between-bearings pump. Reaches as far as the other one.").push("largePump"); }
    private static final ModConfigSpec.IntValue LARGE_FLOW = B.comment("Times the flow of a mechanical pump.").defineInRange("flow", 24, 1, 128);
    private static final ModConfigSpec.DoubleValue LARGE_STRESS = B.comment("Stress impact in SU per RPM.").defineInRange("suPerRpm", 320.0, 0.0, 65536.0);
    private static final ModConfigSpec.IntValue LARGE_BLOCKS = B.comment("Blocks of pipeline one of these can push through.").defineInRange("pipelineBlocks", 1500, 16, 1_000_000);
    static { B.pop().comment("The boiler feed pump. A fully grown boiler drinks 180 mB per tick, so 5 times is enough for three.").push("feedPump"); }
    private static final ModConfigSpec.IntValue FEED_FLOW = B.comment("Times the flow of a mechanical pump.").defineInRange("flow", 5, 1, 64);
    private static final ModConfigSpec.DoubleValue FEED_STRESS = B.comment("Stress impact in SU per RPM.").defineInRange("suPerRpm", 12.0, 0.0, 65536.0);
    static { B.pop().comment("The one block utility pump.").push("utilityPump"); }
    private static final ModConfigSpec.IntValue UTIL_FLOW = B.comment("Times the flow of a mechanical pump.").defineInRange("flow", 3, 1, 64);
    private static final ModConfigSpec.DoubleValue UTIL_STRESS = B.comment("Stress impact in SU per RPM.").defineInRange("suPerRpm", 8.0, 0.0, 65536.0);
    static { B.pop(); }

    static { B.comment("Electric motors. All of them take Forge Energy.").push("motors"); }
    private static final java.util.Map<dev.trey.tfmgpetro.motor.MotorKind, ModConfigSpec.DoubleValue> MOTORS = new java.util.EnumMap<>(dev.trey.tfmgpetro.motor.MotorKind.class);
    static {
        double[] su = {16, 160, 384, 1536};
        for (var k : dev.trey.tfmgpetro.motor.MotorKind.values()) MOTORS.put(k, B.comment("Stress capacity in SU per RPM.").defineInRange(k.name().toLowerCase(java.util.Locale.ROOT) + "SuPerRpm", su[k.ordinal()], 1, 65536));
    }
    private static final java.util.Map<dev.trey.tfmgpetro.motor.MotorKind, ModConfigSpec.DoubleValue> MOTOR_IDLE = new java.util.EnumMap<>(dev.trey.tfmgpetro.motor.MotorKind.class);
    static { for (var k : dev.trey.tfmgpetro.motor.MotorKind.values()) MOTOR_IDLE.put(k, B.comment("Percent of its full power it takes with nothing to do, on wires or a power duct. The load comes on top, up to 100.").defineInRange(k.name().toLowerCase(java.util.Locale.ROOT) + "Idle", 25.0, 0, 100)); }
    private static final ModConfigSpec.DoubleValue MOTOR_IDLE_FE = B.comment("The same for motors that get only FE, from cables or trays.").defineInRange("idleOnFe", 5.0, 0, 100);
    public static double motorIdle(dev.trey.tfmgpetro.motor.MotorKind k) { return MOTOR_IDLE.get(k).get() / 100; }
    public static double motorIdleFe() { return MOTOR_IDLE_FE.get() / 100; }
    private static final ModConfigSpec.DoubleValue SU_PER_FE = B.comment("SU one FE per tick is good for. The motors of Crafts & Additions and New Age give 34.1, their generators turn 34.1 to 45.5 SU back into one.")
            .defineInRange("suPerFe", 30.72, 0.01, 65536);
    static { B.pop(); }

    public static double motorStress(dev.trey.tfmgpetro.motor.MotorKind k) { return MOTORS.get(k).get(); }
    public static double motorSuPerFe() { return SU_PER_FE.get(); }
    public static int largePumpFlow() { return LARGE_FLOW.get(); }
    public static double largePumpStress() { return LARGE_STRESS.get(); }
    public static int pipelineBlocksPerLargePump() { return LARGE_BLOCKS.get(); }
    public static int feedPumpFlow() { return FEED_FLOW.get(); }
    public static double feedPumpStress() { return FEED_STRESS.get(); }
    public static int utilityPumpFlow() { return UTIL_FLOW.get(); }
    public static double utilityPumpStress() { return UTIL_STRESS.get(); }

    public static int bigPumpFlow() { return PUMP_FLOW.get(); }
    public static double bigPumpStress() { return PUMP_STRESS.get(); }
    public static int bigPumpRange() { return PUMP_RANGE.get(); }

    static { B.comment("The wires of Create: Power Grid. Motors, light posts, batteries, pylons and the electrolyzer have terminals for them when that mod is there.").push("powerGrid"); }
    private static final ModConfigSpec.IntValue LEAST_VOLTS = B.comment("Volts from which our machines run at full power. Below they get less, above they need fewer amps.").defineInRange("leastVolts", 120, 1, 10_000),
            VOLTS = B.comment("Volts a new battery cabinet or pylon gives. Each can be set at its front.").defineInRange("volts", 240, 10, 2000);
    private static final ModConfigSpec.DoubleValue WIRE_PART = B.comment("How much rotation our motors make of what they take from wires, compared to Power Grid's own motors.").defineInRange("motorEfficiency", 0.9, 0.01, 100);
    static { B.pop(); }
    static { B.comment("Generators, power duct, cable tray and transformers.").push("plantPower"); }
    private static final ModConfigSpec.DoubleValue GEN_FE = B.comment("FE a generator makes of one SU for one tick. With 30.72 SU for one FE in our motors, 0.026 gives back 80%. Never makes more than the motors take.").defineInRange("fePerSu", 0.026, 0.0001, 10),
            TR_LOSS = B.comment("Percent a transformer loses.").defineInRange("transformerLoss", 1.0, 0, 50);
    private static final ModConfigSpec.IntValue GEN_SU = B.comment("SU per RPM a generator takes at full load: 34560 is all a 5 x 5 turbine of Massive Turbines gives.").defineInRange("generatorStress", 34_560, 1, 1_000_000),
            GEN_SMALL = B.comment("The same for the small one: a 3 x 3 turbine.").defineInRange("smallGeneratorStress", 13_686, 1, 1_000_000),
            DUCT = B.comment("FE per tick a power duct carries, all of it together.").defineInRange("ductRate", 200_000, 100, 100_000_000), TRAY = B.comment("FE per tick a cable tray carries.").defineInRange("trayRate", 25_000, 100, 100_000_000),
            TR_SMALL = B.comment("FE per tick a unit transformer passes on.").defineInRange("transformerRate", 5_000, 1, 100_000_000), TR_BIG = B.comment("FE per tick a big transformer passes on.").defineInRange("bigTransformerRate", 25_000, 1, 100_000_000),
            HIGH_LINE = B.comment("FE per tick a line of power pylons carries with a Line Transformer at both ends, 69,000 volts.").defineInRange("highLineRate", 200_000, 100, 100_000_000),
            HIGH = B.comment("Volts between a power duct and the wires of Power Grid.").defineInRange("highVolts", 13_800, 10, 100_000), LOW = B.comment("Volts between a cable tray and the wires of Power Grid.").defineInRange("lowVolts", 480, 10, 100_000);
    static { B.pop(); }
    /** Whatever is set there: rotation never comes back whole. */
    public static double generatorFePerSu() { return Math.min(GEN_FE.get(), 0.95 / motorSuPerFe()); }
    public static double transformerLoss() { return TR_LOSS.get(); }
    public static int generatorStress() { return GEN_SU.get(); }
    public static int smallGeneratorStress() { return GEN_SMALL.get(); }
    public static int ductRate() { return DUCT.get(); }
    public static int trayRate() { return TRAY.get(); }
    public static int transformerRate() { return TR_SMALL.get(); }
    public static int bigTransformerRate() { return TR_BIG.get(); }
    public static int highLineRate() { return HIGH_LINE.get(); }
    public static int highVolts() { return HIGH.get(); }
    public static int lowVolts() { return LOW.get(); }
    static { B.comment("Splits water with electricity, from wires or as FE.").push("electrolyzer"); }
    private static final ModConfigSpec.IntValue EL_RATE = B.comment("mB of water per tick.").defineInRange("water", 10, 1, 1000), EL_POWER = B.comment("FE per tick at that rate.").defineInRange("power", 400, 1, 1_000_000);
    static { B.pop(); }
    public static int electrolyzerRate() { return EL_RATE.get(); }
    public static int electrolyzerPower() { return EL_POWER.get(); }
    public static int wireLeastVolts() { return LEAST_VOLTS.get(); }
    public static int wireVolts() { return VOLTS.get(); }
    public static double wireEfficiency() { return WIRE_PART.get(); }

    static { B.comment("Overland pipelines. The oil is only numbers, so length and unloaded chunks cost nothing.").push("pipeline"); }
    private static final ModConfigSpec.IntValue PIPES_PER_CLICK = B
            .comment("How many pipes one click adds to the end of a line. Hold the button to keep going, sneak to place one.").defineInRange("pipesPerClick", 3, 1, 32);
    private static final ModConfigSpec.IntValue PL_PER_PUMP = B
            .comment("Blocks of pipeline one Between-Bearings Pump is good for. Longer lines need more pumps along the way.")
            .defineInRange("blocksPerPump", 500, 16, 1_000_000);
    /** What is there already keeps running as it did: a file that knows pipelines but not this key is from before 0.8.61, and gets it switched off. */
    public static boolean lossesByDefault(@javax.annotation.Nullable String file) {
        return file == null || !java.util.regex.Pattern.compile("(?m)^\\s*blocksPerPump\\s*=").matcher(file).find() || java.util.regex.Pattern.compile("(?m)^\\s*flowFallsWithLength\\s*=\\s*true").matcher(file).find();
    }
    /** Read before NeoForge does, because that fills in what is missing. */
    @javax.annotation.Nullable
    private static String fileAsItWas() {
        try {
            var f = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(TfmgPetro.MODID + "-common.toml");
            return java.nio.file.Files.exists(f) ? java.nio.file.Files.readString(f) : null;
        } catch (java.io.IOException | RuntimeException e) {
            return "blocksPerPump="; // there is one, but it cannot be read: rather change nothing
        }
    }
    private static final ModConfigSpec.BooleanValue PL_LOSSES = B
            .comment("true = the longer a pipeline is for its pumps, the less it moves: all of it up to a tenth of what the pumps are good for, half at two fifths,",
                    "a third at the very end, and beyond that ever less. More pumps share the length, so each one helps.",
                    "false = the full flow up to blocksPerPump for every pump, and nothing at all beyond.",
                    "A new config file starts with true. A file from before this setting existed gets false, so that pipelines which are there already run on as they did;",
                    "set it to true to switch it on.")
            .define("flowFallsWithLength", lossesByDefault(fileAsItWas()));
    private static final ModConfigSpec.IntValue PL_INPUT_RANGE = B
            .comment("How many blocks of ordinary pipe a sending Pipeline Terminal reaches to a tank, which it then draws from without a pump.")
            .defineInRange("inputRange", 16, 0, 64);
    private static final ModConfigSpec.IntValue PL_INPUT_RATE = B
            .comment("mB per tick a terminal draws by itself. A faster pump pushing into it, or pumps on the line, move more.")
            .defineInRange("inputRate", 1024, 1, 4096);
    private static final ModConfigSpec.IntValue PL_SPEED = B
            .comment("How fast the oil travels, in blocks per second.").defineInRange("blocksPerSecond", 40, 1, 10_000);
    private static final ModConfigSpec.BooleanValue PL_KEEP = B
            .comment("Let pipelines keep the chunks at their start loaded. Off = no pipeline ever does; the oil field then only works while someone is near.",
                    "A single line can be switched in game: sneak and click its terminal with empty hands.").define("keepLoaded", true);
    private static final ModConfigSpec.IntValue PL_RADIUS = B
            .comment("The sending terminal keeps its surroundings loaded so the pumpjack there keeps working: 0 = its own chunk,",
                    "1 = 3 x 3 chunks, 2 = 5 x 5. This is the only part of a pipeline that costs anything. -1 = never.")
            .defineInRange("keepLoadedRadius", 1, -1, 4);
    private static final ModConfigSpec.IntValue PL_LIMIT = B
            .comment("At most this many pipelines per dimension keep their start loaded. The rest only work with what is in their tank.")
            .defineInRange("keepLoadedLimit", 8, 0, 1000);
    static { B.pop(); }

    public static int pipesPerClick() { return PIPES_PER_CLICK.get(); }
    public static int pipelineBlocksPerPump() { return PL_PER_PUMP.get(); }
    private static Boolean losses;
    public static boolean pipelineLosses() { return losses != null ? losses : PL_LOSSES.get(); }
    /** Self-test only; null for what the file says. */
    public static void pipelineLosses(@javax.annotation.Nullable Boolean on) { losses = on; }
    /** Self-test only. */
    public static void pipelineBlocksPerPump(int n) { PL_PER_PUMP.set(n); }
    public static int pipelineInputRange() { return PL_INPUT_RANGE.get(); }
    public static int pipelineInputRate() { return testInputRate > 0 ? testInputRate : PL_INPUT_RATE.get(); }
    public static int testInputRate;
    public static int pipelineSpeed() { return PL_SPEED.get(); }
    public static int pipelineKeepRadius() { return PL_KEEP.get() ? PL_RADIUS.get() : -1; }
    public static int pipelineKeepLimit() { return PL_LIMIT.get(); }

    static { B.comment("The big flare: a Flare Cap on a flare stack.").push("flare"); }
    private static final ModConfigSpec.IntValue FLARE_RATE = B
            .comment("Most mB per tick a wide flare cap (on a Flare Stack Hull) burns, all fluids together. A TFMG flarestack burns 100.")
            .defineInRange("maxPerTick", 4000, 1, 1000000);
    private static final ModConfigSpec.IntValue SMALL_FLARE_RATE = B
            .comment("The same for a small flare cap: on a slim Flare Stack, a pipe or straight on a tank.").defineInRange("smallMaxPerTick", 500, 1, 1000000);
    private static final ModConfigSpec.IntValue SMALL_FLARE_START = B
            .comment("How full (in percent) a large tank has to be before a small flare on it lights. A wide one uses flareOverflowPercent.",
                    "Every flare can be set by itself: click it with an empty hand.").defineInRange("smallOverflowPercent", 80, 5, 100);
    private static final ModConfigSpec.DoubleValue FLARE_TALL = B
            .comment("Flame height in blocks of a wide flare at full burn.").defineInRange("flameHeight", 20.0, 1.0, 100.0);
    private static final ModConfigSpec.DoubleValue SMALL_FLARE_TALL = B
            .comment("Flame height in blocks of a small flare at full burn.").defineInRange("smallFlameHeight", 4.0, 0.5, 100.0);
    private static final ModConfigSpec.IntValue FLARE_VIEW = B
            .comment("From how many blocks away a burning flare can be seen, even past the render distance.")
            .defineInRange("visibleDistance", 8000, 64, 100000);
    private static final ModConfigSpec.DoubleValue FLARE_SIZE = B
            .comment("Flame and glow size of all flares together, on top of the heights above.").defineInRange("flameSize", 1.0, 0.1, 5.0);
    private static final ModConfigSpec.BooleanValue FLARE_HURTS = B
            .comment("Standing in the flame sets you on fire.").define("flameHurts", true);
    private static final ModConfigSpec.DoubleValue FLARE_GLOW = B
            .comment("How strong the glow around the flame is. 0 = flame only.").defineInRange("glowStrength", 1.0, 0.0, 3.0);
    private static final ModConfigSpec.BooleanValue FLARE_SOUND = B
            .comment("Roar while burning and whoomp when lighting up.").define("sound", true);
    private static final ModConfigSpec.DoubleValue FLARE_ROAR = B
            .comment("Loudness of the roar at full burn. It gets quieter and higher with a smaller flame.").defineInRange("roarVolume", 0.8, 0.0, 1.0);
    private static final ModConfigSpec.DoubleValue FLARE_WHOOMP = B
            .comment("Loudness of the ignition whoomp.").defineInRange("igniteVolume", 1.0, 0.0, 1.0);
    private static final ModConfigSpec.IntValue FLARE_HEAR = B
            .comment("From how many blocks away a flare at full burn can be heard. Smaller flames carry less far.")
            .defineInRange("soundDistance", 200, 8, 2000);
    static { B.pop(); }

    public static int flareMaxPerTick() { return FLARE_RATE.get(); }
    public static int smallFlareMaxPerTick() { return SMALL_FLARE_RATE.get(); }
    public static int smallFlareOverflowPercent() { return SMALL_FLARE_START.get(); }
    public static float flareHeight() { return FLARE_TALL.get().floatValue(); }
    public static float smallFlareHeight() { return SMALL_FLARE_TALL.get().floatValue(); }
    public static int flareVisibleDistance() { return FLARE_VIEW.get(); }
    public static float flareSize() { return FLARE_SIZE.get().floatValue(); }
    public static float flareGlow() { return FLARE_GLOW.get().floatValue(); }
    public static boolean flareSound() { return FLARE_SOUND.get(); }
    public static float flareRoarVolume() { return FLARE_ROAR.get().floatValue(); }
    public static float flareIgniteVolume() { return FLARE_WHOOMP.get().floatValue(); }
    public static int flareSoundDistance() { return FLARE_HEAR.get(); }
    public static boolean flareHurts() { return FLARE_HURTS.get(); }

    public static final ModConfigSpec SPEC = B.build();

    private Config() {}

    /** Safe to call before the config file is read: falls back to the default. */
    public static boolean fasterSteelTanks() { return fastSteel; }
    /** Asked very often, so it is kept here. */
    private static boolean fastSteel;
    static void loaded(net.neoforged.fml.event.config.ModConfigEvent e) { if (e.getConfig().getSpec() == SPEC && !(e instanceof net.neoforged.fml.event.config.ModConfigEvent.Unloading)) fastSteel = FAST_STEEL.get(); }
    /** Self-test only. */
    public static void fasterSteelTanks(boolean on) { fastSteel = on; }
    public static boolean forceCrackingRoute() {
        try {
            return FORCE_CRACKING_ROUTE.get();
        } catch (IllegalStateException notLoadedYet) {
            return FORCE_CRACKING_ROUTE.getDefault();
        }
    }
}
