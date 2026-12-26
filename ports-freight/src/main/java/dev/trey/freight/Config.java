package dev.trey.freight;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Everything an admin can change, in the file or in the window that /freight admin opens. */
public final class Config {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    private static final java.util.function.Predicate<Object> LINE = x -> x instanceof String s && s.contains("=");

    static { B.comment("What people are paid with and pay with.").push("money"); }
    public static final ModConfigSpec.EnumValue<Money.Mode> MODE = B.comment("GOODS: orders and contracts pay in things from the list rewards, fees cost feeItem. ITEM: everything is paid in currencyItem. BANK: everybody has an account, nothing is carried around.").defineEnum("mode", Money.Mode.GOODS);
    public static final ModConfigSpec.ConfigValue<String> FEE_ITEM = B.comment("GOODS: what shipping, claiming a port and its shop cost.").define("feeItem", "minecraft:emerald"),
            CURRENCY = B.comment("ITEM: the item that is money.").define("currencyItem", "minecraft:gold_ingot"), CREDITS = B.comment("BANK: what the money is called.").define("bankName", "credits");
    public static final ModConfigSpec.DoubleValue WORTH = B.comment("How many points one feeItem, currencyItem or credit is worth. All prices are in points.").defineInRange("pointsEach", 1.0, 0.001, 100_000);
    public static final ModConfigSpec.IntValue START = B.comment("BANK: what a new account starts with.").defineInRange("bankStart", 0, 0, 1_000_000);

    static { B.pop().comment("Orders at a dock.").push("orders"); }
    public static final ModConfigSpec.IntValue RATE = B.comment("mB per tick a dock moves. Items go at one stack for every 1,000.").defineInRange("rate", 1000, 1, 16_000),
            ORDERS = B.comment("Orders each player has open at a time. All docks of a player share them. Every port has its own.").defineInRange("orders", 4, 1, 6),
            DAYS = B.comment("Days (of 20 minutes) before an order is taken back.").defineInRange("orderDays", 5, 1, 100),
            LEAST = B.comment("What the smallest order is worth in points, without bonus.").defineInRange("smallestOrder", 16, 1, 100_000),
            MOST = B.comment("And the largest.").defineInRange("largestOrder", 64, 1, 100_000),
            BONUS = B.comment("Percent on top when an order is filled completely.").defineInRange("fullOrderBonus", 25, 0, 1000),
            FAR = B.comment("Percent more for every 1,000 blocks between the dock and the world's spawn point.").defineInRange("farBonusPer1000", 10, 0, 1000),
            FAR_MOST = B.comment("At most this many percent.").defineInRange("farBonusMost", 100, 0, 10_000),
            HUGE = B.comment("GOODS: percent of new orders that are huge ones, one at a time. They ask for a lot of one fluid and pay with a single reward that is worth more than the largest order.").defineInRange("hugeOrderChance", 10, 0, 100);

    static { B.pop().comment("The ships that come to a dock. They are only drawn for players who are near; nothing of them is a block or an entity.").push("ships"); }
    public static final ModConfigSpec.BooleanValue VISITS = B.comment("Whether ships come. If not, docks take and give at once.").define("visits", true),
            BLOCKED = B.comment("Whether a dock without water in front of it, or without open sky above it, works all the same, only without a ship.").define("workWhenBlocked", true);
    public static final ModConfigSpec.IntValue TRIP = B.comment("Seconds a ship needs to come in, and to leave.").defineInRange("seconds", 10, 2, 60),
            WAIT = B.comment("Seconds it waits for more before it leaves.").defineInRange("patience", 15, 2, 600),
            HOLD = B.comment("Buckets that fit into a ship.").defineInRange("holdBuckets", 1000, 1, 1_000_000),
            STACKS = B.comment("Stacks of items that fit into a ship.").defineInRange("holdStacks", 54, 1, 256);

    static { B.pop().comment("Sending goods from one dock to another.").push("shipping"); }
    public static final ModConfigSpec.DoubleValue FEE = B.comment("Points every ship costs.").defineInRange("fee", 4.0, 0, 100_000), FEE_FAR = B.comment("Points more for every 1,000 blocks.").defineInRange("feePer1000", 2.0, 0, 100_000),
            AIR = B.comment("Airships cost this many times as much.").defineInRange("airFee", 2.0, 0, 100);
    public static final ModConfigSpec.IntValue SPEED = B.comment("Blocks a second a ship makes on its way. Airships are twice as fast.").defineInRange("speed", 16, 1, 1000);

    static { B.pop().comment("Contracts: hauling sealed cargo from port to port with a ship or train of your own.").push("contracts"); }
    public static final ModConfigSpec.IntValue OFFERS = B.comment("New contracts at every dock each morning. 0 = none.").defineInRange("offers", 3, 0, 5),
            ACTIVE = B.comment("Contracts a player can have at a time.").defineInRange("active", 3, 1, 20),
            NEAREST = B.comment("Blocks between the two docks at least.").defineInRange("nearest", 200, 0, 100_000),
            PAY = B.comment("Pay in percent.").defineInRange("pay", 100, 0, 10_000),
            LIMIT = B.comment("Days to deliver it.").defineInRange("days", 5, 1, 100),
            REACH = B.comment("How close a ship has to lie, in blocks from the dock to its hull.").defineInRange("reach", 16, 4, 64);

    static { B.pop().comment("Ports nobody built. They stand in the sea and in the sky of land that is new, or where an admin puts one with /freight place.").push("ports"); }
    public static final ModConfigSpec.BooleanValue NATURAL = B.comment("Whether new land has ports. Needs a restart.").define("generate", true), CLAIMS = B.comment("Whether players can claim them.").define("claims", true);
    public static final ModConfigSpec.IntValue CLAIM = B.comment("Points it costs to claim one.").defineInRange("claimCost", 64, 0, 1_000_000), CLAIM_MOST = B.comment("Ports one player can hold.").defineInRange("claimsPerPlayer", 2, 0, 100),
            SUPPLIES = B.comment("Supplies a claimed port uses up a day. What counts as supplies is in the item tag portsfreight:supplies.").defineInRange("suppliesPerDay", 16, 0, 1000),
            INCOME = B.comment("Points a day it earns its owner while it has supplies.").defineInRange("income", 8, 0, 100_000), CUT = B.comment("And percent of what others earn and spend there.").defineInRange("cut", 10, 0, 100);

    static { B.pop().comment("Price lists: id=points, for a bucket of a fluid or for one item. Lines for things that do not exist are skipped.").push("lists"); }
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PRICES = B.comment("What can be ordered.").defineList("prices", List.of("tfmg:diesel=0.2", "tfmg:kerosene=0.2", "tfmg:gasoline=0.25", "tfmg:lubrication_oil=0.35", "tfmg:ethylene=0.5", "tfmg:propylene=0.6", "tfmg:cooling_fluid=0.5",
                    "tfmgpetro:ultra_low_sulfur_diesel=0.3", "tfmgpetro:jet_fuel=0.4", "tfmgpetro:premium_gasoline=0.45", "tfmgpetro:lng=0.9", "tfmgpetro:condensate=0.2", "tfmgpetro:benzene=0.4", "tfmgpetro:xylene=0.4", "tfmgpetro:styrene=1.1", "tfmgpetro:butadiene=0.8",
                    "tfmgpetro:ethylene_glycol=0.8", "tfmgpetro:methanol=0.25", "tfmgpetro:ammonia=0.3", "tfmgpetro:nitric_acid=0.45", "tfmgpetro:fertilizer=0.1", "tfmg:plastic_sheet=0.12", "tfmg:rubber_sheet=0.15", "tfmgpetro:carbon_black=0.1", "tfmg:steel_ingot=0.2",
                    "create:honey=0.15", "create:chocolate=0.3", "create:brass_ingot=0.12", "create:iron_sheet=0.05", "create:precision_mechanism=1.2", "minecraft:brick=0.02", "minecraft:glass=0.03", "minecraft:bread=0.05", "minecraft:paper=0.03"), () -> "minecraft:bread=0.05", LINE),
            REWARDS = B.comment("GOODS: what orders and contracts are paid with. Things nobody can farm are a good choice. What is worth more than the largest order comes only as a huge order.").defineList("rewards", List.of("minecraft:ancient_debris=24", "minecraft:budding_amethyst=32", "minecraft:echo_shard=8", "minecraft:sculk_catalyst=12", "minecraft:sculk_shrieker=24", "minecraft:reinforced_deepslate=12",
                    "minecraft:heart_of_the_sea=40", "minecraft:gilded_blackstone=3", "minecraft:diamond_ore=12", "minecraft:emerald_ore=6", "minecraft:mycelium=2", "tfmg:lithium_ore=5", "tfmg:nickel_ore=4", "tfmg:lead_ore=4", "create:zinc_ore=3", "minecraft:sponge=500", "minecraft:heavy_core=2500"), () -> "minecraft:ancient_debris=24", LINE),
            STOCK = B.comment("What the shops of ports sell, a few of these every day.").defineList("stock", List.of("minecraft:name_tag=4", "minecraft:saddle=6", "minecraft:nautilus_shell=5", "minecraft:bell=12", "minecraft:lead=1", "minecraft:slime_ball=0.5", "minecraft:ender_pearl=1", "minecraft:prismarine_crystals=0.4", "minecraft:music_disc_otherside=40",
                    "create:andesite_alloy=0.1", "create:brass_ingot=0.5", "create:electron_tube=1", "create:cardboard=0.05", "minecraft:coal_block=0.5", "minecraft:honey_bottle=0.5", "minecraft:blue_ice=1", "minecraft:trident=60"), () -> "minecraft:name_tag=4", LINE);
    static { B.pop(); }

    public static final ModConfigSpec SPEC = B.build();

    /** Self-test only. */
    public static int testHuge = -1;
    static int huge() { return testHuge >= 0 ? testHuge : HUGE.get(); }

    private Config() {}
}
