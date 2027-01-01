"""
Single source of truth for TFMG: Petrochemical Works.

Everything the mod adds is declared here: fluids, items and every recipe. `gen_data.py` turns this into
Java (PetroContent.java), assets (lang, models, textures) and data (recipes, tags, engine fuels).

Units: fluid amounts are mB, processing times are ticks.

How TFMG's chemical vat decides whether a recipe can run (read from TFMG 1.3.3a):
  * heat_level  h > 0: the heat under the vat must be >= h. Heat is the sum of every Create boiler heater under the
                       vat (a kindled blaze burner = 1, superheated = 2; TFMG fireboxes count too), minus 1 for
                       each running freezer.
                h < 0: needs heat <= h, i.e. freezers.
  * pressure    p > 0: needs at least p compressors set to pressurize.  p < 0: needs |p| set to depressurize (vacuum).
  * machines:          the recipe's list must be a subset of the machines on the vat (extra machines are fine).
  * catalysts:         an item that is both an ingredient and a result is put back in the vat's INPUT, so it is
                       never used up and never leaves the vat. That is how every catalyst below works.

Because extra machines/heat never stop a recipe, no recipe here may have requirements that are a subset of another
recipe's (otherwise a vat could run the wrong one). The comments note the pairs that were checked.
"""

P = "tfmgpetro:"

# ---------------------------------------------------------------------------------------------------------------------
# Fluids: id, display name, colour (RGB), gas?, temperature (K), density, viscosity
# ---------------------------------------------------------------------------------------------------------------------
FLUIDS = [
    # gases
    ("methane",            "Methane",                 0xB8D8F0, True,  300),
    ("ethane",             "Ethane",                  0xC9E6C9, True,  300),
    ("associated_gas",     "Associated Gas",          0xD9D0B0, True,  300),
    ("tail_gas",           "Tail Gas",                0xC0C8D0, True,  300),
    ("steam",              "Steam",                   0xF2F2F2, True,  420),
    ("light_charge_gas",   "Light Charge Gas",        0xE8C8A0, True,  700),
    ("heavy_charge_gas",   "Heavy Charge Gas",        0xC89868, True,  700),
    ("butadiene",          "Butadiene",               0xE0E0A0, True,  300),
    ("hydrogen_sulfide",   "Hydrogen Sulfide",        0xD8D860, True,  300),
    ("nitrogen",           "Nitrogen",                0xA0B8FF, True,  300),
    ("oxygen",             "Oxygen",                  0xA0E0FF, True,  300),
    ("ammonia",            "Ammonia",                 0xD0F0F8, True,  300),
    ("c2_cut",             "Ethylene-Ethane Mix",     0xB4DCC4, True,  250),
    ("c3_cut",             "Propylene-Propane Mix",   0xE0C0D4, True,  280),
    ("syngas",             "Syngas",                  0xC8B8E0, True,  500),
    ("ethylene_oxide",     "Ethylene Oxide",          0xF0C8C0, True,  300),
    ("hot_light_charge_gas", "Hot Light Charge Gas",  0xFFB060, True,  1100),
    ("hot_heavy_charge_gas", "Hot Heavy Charge Gas",  0xE07A38, True,  1100),
    ("tempered_light_charge_gas", "Tempered Light Charge Gas", 0xF4BC84, True, 850),
    ("tempered_heavy_charge_gas", "Tempered Heavy Charge Gas", 0xD48A50, True, 850),
    ("raw_gas",            "Raw Gas",                 0xC8B890, True,  320),
    ("sour_gas",           "Sour Gas",                0xD8D090, True,  310),
    ("sweet_gas",          "Sweet Gas",               0xC8E0D0, True,  310),
    ("natural_gas",        "Natural Gas",             0xB8DCE8, True,  300),
    ("cold_gas",           "Cold Gas",                0x90C8F0, True,  190),
    ("natural_gas_liquids", "Natural Gas Liquids",    0xD8E0A0, False, 240),
    # liquids
    ("condensate",              "Condensate",                0xE8D890, False, 300, 700, 700),
    ("produced_water",          "Produced Water",            0x6E7A5A, False, 320, 1060, 1100),
    ("drilling_mud",            "Drilling Mud",              0x6B5640, False, 300, 1300, 3000),
    ("frac_fluid",              "Frac Fluid",                0xB8A878, False, 300, 1100, 2000),
    ("amine_solution",          "Amine Solution",            0xC8D870, False, 310, 1010, 1300),
    ("mixed_refrigerant",       "Mixed Refrigerant",         0xB0E0F8, False, 170, 550, 600),
    ("lng",                     "Liquefied Natural Gas",     0xD0F0FF, False, 111, 450, 500),
    ("ethylbenzene",            "Ethylbenzene",              0xEEE6CC, False, 300, 870, 750),
    ("hot_crude_oil",           "Hot Crude Oil",             0x4A2A14, False, 640, 780, 1500),
    ("stabilized_crude",        "Stabilized Crude Oil",      0x2A2018, False, 300, 900, 4000),
    ("pyrolysis_gasoline",      "Pyrolysis Gasoline",        0xE0A030, False, 300, 750, 900),
    ("pyrolysis_fuel_oil",      "Pyrolysis Fuel Oil",        0x1A1410, False, 300, 1050, 5000),
    ("vacuum_gas_oil",          "Vacuum Gas Oil",            0x6A4A20, False, 330, 920, 3500),
    ("vacuum_residue",          "Vacuum Residue",            0x0E0C0A, False, 420, 1100, 9000),
    ("reformate",               "Reformate",                 0xF0D070, False, 300, 780, 800),
    ("benzene",                 "Benzene",                   0xF4F0D8, False, 300, 880, 700),
    ("toluene",                 "Toluene",                   0xE8E4F0, False, 300, 870, 700),
    ("xylene",                  "Xylene",                    0xE0ECE0, False, 300, 860, 750),
    ("styrene",                 "Styrene",                   0xF0E0E8, False, 300, 910, 800),
    ("ethylene_glycol",         "Ethylene Glycol",           0x60D0A0, False, 300, 1110, 1600),
    ("methanol",                "Methanol",                  0xD8E8F8, False, 300, 790, 600),
    ("nitric_acid",             "Nitric Acid",               0xF0E070, False, 300, 1510, 900),
    ("ultra_low_sulfur_diesel", "Ultra-Low Sulfur Diesel",   0xE8D040, False, 300, 840, 1200),
    ("jet_fuel",                "Jet Fuel",                  0xD8E8A8, False, 300, 800, 1000),
    ("premium_gasoline",        "Premium Gasoline",          0xF08040, False, 300, 740, 700),
    ("warm_water",              "Warm Water",                0x5C8CB0, False, 320, 990, 900),
    ("fire_foam",               "Firefighting Foam",         0xF2F6F8, False, 300, 600, 2500),
    ("chilled_coolant",         "Chilled Coolant",           0x9CE8F4, False, 230, 1050, 1400),
    ("preheated_crude_oil",     "Preheated Crude Oil",       0x3A2418, False, 450, 840, 2800),
    ("preheated_stabilized_crude", "Preheated Stabilized Crude", 0x42301C, False, 450, 850, 2800),
    ("hot_stabilized_crude",    "Hot Stabilized Crude",      0x553318, False, 640, 790, 1500),
]

# Gas items are TFMG's own gas tank with this colour as its band (TFMG's tanks differ only in that band too).
TANK_BANDS = {
    "methane": 0x3F86C8, "ethane": 0x4FA85A, "associated_gas": 0x9A8240, "tail_gas": 0x5C6670,
    "steam": 0xB9D6E6, "light_charge_gas": 0xE08A3C, "heavy_charge_gas": 0x8A4A22, "butadiene": 0xC8C03A,
    "hydrogen_sulfide": 0xE6D81E, "nitrogen": 0x3A4FC0, "oxygen": 0x35C4E8, "ammonia": 0x2FA79A,
    "c2_cut": 0x1F7F6A, "c3_cut": 0xB0528C, "syngas": 0x7A4FB0, "ethylene_oxide": 0xD04848, "hot_light_charge_gas": 0xF06A1C, "hot_heavy_charge_gas": 0xB03A10,
    "raw_gas": 0x8A6A30, "sour_gas": 0xB8A818, "sweet_gas": 0x58A878, "natural_gas": 0x2890B0, "natural_gas_liquids": 0x8A9A30, "cold_gas": 0x2058D0,
    "tempered_light_charge_gas": 0xE88A50, "tempered_heavy_charge_gas": 0xA05028,
}

ITEMS = [
    ("petroleum_coke", "Petroleum Coke"),
    ("carbon_black",   "Carbon Black"),
    ("paraffin_wax",   "Paraffin Wax"),
]

# ---------------------------------------------------------------------------------------------------------------------
# Tags. Fluid ids without a namespace are ours. Every fluid also gets c:<id>.
# ---------------------------------------------------------------------------------------------------------------------
GASES = [f[0] for f in FLUIDS if f[3]]
FLUID_TAGS = {
    "tfmg:gas": GASES,
    "tfmg:flammable": ["natural_gas_liquids", "methane", "ethane", "associated_gas", "tail_gas", "light_charge_gas", "heavy_charge_gas",
                       "tempered_light_charge_gas", "tempered_heavy_charge_gas", "hot_light_charge_gas", "hot_heavy_charge_gas",
                       "butadiene", "hydrogen_sulfide", "ammonia", "c2_cut", "c3_cut", "syngas", "ethylene_oxide",
                       "ethylbenzene", "stabilized_crude", "hot_crude_oil", "preheated_crude_oil", "hot_stabilized_crude", "preheated_stabilized_crude", "pyrolysis_gasoline",
                       "pyrolysis_fuel_oil", "vacuum_gas_oil", "reformate", "benzene", "toluene", "xylene",
                       "raw_gas", "sour_gas", "sweet_gas", "natural_gas", "cold_gas", "condensate", "lng",
                       "styrene", "methanol", "ultra_low_sulfur_diesel", "jet_fuel", "premium_gasoline"],
    "c:fuel": ["natural_gas", "sweet_gas", "syngas", "methane", "ethane", "associated_gas", "tail_gas", "methanol", "ultra_low_sulfur_diesel",
                  "jet_fuel", "premium_gasoline", "reformate"],
    # Tail gas back into the fireboxes that heat the cracking vats closes the loop.
    "tfmg:firebox_fuel": ["natural_gas", "sweet_gas", "raw_gas", "sour_gas", "syngas", "methane", "ethane", "associated_gas", "tail_gas", "methanol", "ultra_low_sulfur_diesel",
                          "jet_fuel"],
    "tfmg:blast_stove_fuel": ["natural_gas", "methane", "tail_gas", "associated_gas"],
}

# What a fire does to a large tank of it. Entries starting with # are tags, a trailing ? means "if it exists".
FLUID_TAGS["tfmgpetro:burns"] = [
    "tfmg:crude_oil", "tfmg:heavy_oil", "tfmg:diesel", "tfmg:kerosene", "tfmg:creosote", "tfmg:lubrication_oil",
    "stabilized_crude", "hot_crude_oil", "preheated_crude_oil", "hot_stabilized_crude", "preheated_stabilized_crude", "pyrolysis_fuel_oil", "vacuum_gas_oil", "vacuum_residue", "ultra_low_sulfur_diesel", "jet_fuel",
    "toluene", "xylene", "styrene", "ethylbenzene", "#c:diesel?", "#c:biodiesel?", "#c:plantoil?"]
FLUID_TAGS["tfmgpetro:explosive"] = [
    "tfmg:gasoline", "tfmg:naphtha", "tfmg:lpg", "tfmg:butane", "tfmg:propane", "tfmg:hydrogen", "tfmg:ethylene",
    "tfmg:propylene", "tfmg:furnace_gas", "methane", "ethane", "associated_gas", "tail_gas", "light_charge_gas",
    "heavy_charge_gas", "hot_light_charge_gas", "hot_heavy_charge_gas", "tempered_light_charge_gas", "tempered_heavy_charge_gas", "c2_cut", "c3_cut", "syngas", "ethylene_oxide", "butadiene", "hydrogen_sulfide",
    "pyrolysis_gasoline", "reformate", "benzene", "methanol", "raw_gas", "sour_gas", "sweet_gas", "natural_gas", "cold_gas", "condensate", "lng", "mixed_refrigerant",
    "premium_gasoline", "#c:gasoline?", "#c:ethanol?"]

ITEM_TAGS = {
    "tfmg:blast_furnace_fuel": ["petroleum_coke"],
    "c:coal_coke": ["petroleum_coke"],
    "c:dusts/carbon_black": ["carbon_black"],
    "c:dusts": ["carbon_black"],
    "c:waxes": ["paraffin_wax"],
}

FURNACE_FUEL = {"petroleum_coke": 3200, "paraffin_wax": 400}

# TFMG engine fuel types (datapack registry tfmg:fuel_type/engine). Diesel is efficiency .8 / speed .8 / torque 1.4;
# kerosene speed .7 / torque 1.4; gasoline uses the defaults.
ENGINE_FUELS = {
    "ultra_low_sulfur_diesel": {"efficiency": 1.0, "speed": 0.9, "torque": 1.6},
    "jet_fuel":                {"efficiency": 0.9, "speed": 0.9, "torque": 1.6},
    "premium_gasoline":        {"efficiency": 1.2, "speed": 1.25, "torque": 1.1},
    "methanol":                {"efficiency": 0.6, "speed": 1.1, "torque": 0.8},
}
# Large engines only accept fuel types listed in these TFMG tags.
LARGE_ENGINE_FUELS = ["ultra_low_sulfur_diesel", "jet_fuel"]

# ---------------------------------------------------------------------------------------------------------------------
# Create Crafts & Additions "Blaze Burner with Straw" (createaddition:liquid_burning).
# fluid -> (ticks per 1000 mB, superheats?). Everything is balanced against lava: ordinary fuels last twice as long,
# jet fuel three times. Lava itself is halved to 10000 (8.3 min) below so that no bucket lasts absurdly long.
# ---------------------------------------------------------------------------------------------------------------------
BURNER_FUELS = {
    "jet_fuel":                (30000, True),
    "premium_gasoline":        (25000, True),
    "ultra_low_sulfur_diesel": (20000, True),   # same as diesel on purpose
    "#c:kerosene":             (20000, True),
    # intermediates: plain heat, worth refining further
    "reformate":               (10000, False),
    "stabilized_crude":        (9600, False),   # same as Crafts & Additions' crude oil
    "#c:naphtha":              (8000, False),
    "pyrolysis_gasoline":      (8000, False),
    "vacuum_gas_oil":          (7000, False),
    "#c:lpg":                  (7000, False),
    "#c:propane":              (7000, False),
    "#c:butane":               (7000, False),
    "pyrolysis_fuel_oil":      (6000, False),
    "ethane":                  (5000, False),
    "natural_gas":             (4400, False),
    "condensate":              (8000, False),
    "lng":                     (40000, True),    # ten buckets of methane
    "methane":                 (4000, False),
    "associated_gas":          (4000, False),
    "methanol":                (4000, False),
    "tail_gas":                (3000, False),
    "syngas":                  (3000, False),
}
# Replace Crafts & Additions' own files of the same name: name -> (fluid tag, ticks, superheats?)
BURNER_OVERRIDES = {
    "lava":      ("#minecraft:lava", 10000, False),  # was 20000
    "gasoline":  ("#c:gasoline", 20000, False),      # was 24000
    "diesel":    ("#c:diesel", 20000, True),         # was 24000, no superheat
    "biodiesel": ("#c:biodiesel", 20000, True),      # was 24000, no superheat
}

# Create: Propulsion thrusters and liquid burner: (thrust multiplier, consumption multiplier).
# Its liquid burner runs 20 * thrust / consumption ticks per 2 mB. In game (its config overrides
# its data files) TFMG diesel is (1.1, 1.0), kerosene (1.05, 0.9), gasoline (1.2, 0.8).
THRUSTER_FUELS = {
    "jet_fuel":                (1.30, 0.65),
    "premium_gasoline":        (1.25, 0.70),
    "ultra_low_sulfur_diesel": (1.10, 1.00),
    "lng":                     (1.35, 0.60),
    "methanol":                (0.85, 1.10),
}

# Create: Flight Control smart vector thrusters: mB per minute at full thrust. That mod hardcodes its list
# (lava 1000, diesel/biodiesel/kerosene 500, gasoline 250), so FlightControlFuelsMixin adds ours.
FLIGHT_CONTROL_FUELS = {
    "jet_fuel": 200,
    "premium_gasoline": 225,
    "ultra_low_sulfur_diesel": 500,
}

# ---------------------------------------------------------------------------------------------------------------------
# Recipe helpers
# ---------------------------------------------------------------------------------------------------------------------
def fid(x):
    """our fluid id unless namespaced/tag"""
    return x if (":" in x or x.startswith("#")) else P + x

def fin(x, amount):
    x = fid(x)
    if x.startswith("#"):
        return {"type": "neoforge:tag", "tag": x[1:], "amount": amount}
    return {"type": "neoforge:single", "fluid": x, "amount": amount}

def fout(x, amount):
    return {"id": fid(x), "amount": amount}

def iin(x):
    if x.startswith("#"):
        return {"tag": x[1:]}
    return {"item": x if ":" in x else P + x}

def iout(x, count=1, chance=None):
    r = {"id": x if ":" in x else P + x}
    if count != 1:
        r["count"] = count
    if chance is not None:
        r["chance"] = chance
    return r

WATER = "minecraft:water"
AIR = "#c:air"

# Catalysts: existing items, put back in the vat after every craft (never consumed).
NICKEL = "tfmg:nickel_ingot"        # steam reforming, hydrotreating (NiMo)
LAPIS = "minecraft:lapis_lazuli"    # zeolite stand-in: hydrocracking, PSA adsorbent, toluene disproportionation
GOLD = "minecraft:gold_ingot"       # noble-metal stand-in for platinum: reforming, Ostwald gauze
ALUMINA = "tfmg:bauxite_powder"     # activated alumina: Claus
IRON = "minecraft:iron_ingot"       # Haber-Bosch, styrene dehydrogenation
COPPER = "minecraft:copper_ingot"   # Cu/ZnO methanol synthesis

STEEL_VAT = ["tfmg:steel"]
HOT_VAT = ["tfmg:fireproof"]
ACID_VAT = ["tfmg:steel", "tfmg:fireproof"]

RECIPES = {}  # path -> json

def vat(path, fluids_in=(), fluids_out=(), items_in=(), items_out=(), catalyst=None, heat=0, pressure=0,
        machines=(), time=100, vat_types=None):
    ingredients = [iin(i) for i in items_in]
    results = [iout(*i) if isinstance(i, tuple) else iout(i) for i in items_out]
    if catalyst:
        ingredients.append(iin(catalyst))
        results.append(iout(catalyst))
    ingredients += [fin(*f) for f in fluids_in]
    results += [fout(*f) for f in fluids_out]
    assert len([i for i in ingredients if "amount" not in i]) <= 4 and len(fluids_in) <= 4, path
    assert len(results) - len(fluids_out) <= 4 and len(fluids_out) <= 4, path
    r = {"type": "tfmg:vat", "ingredients": ingredients, "results": results, "processing_time": time}
    if heat:
        r["heat_level"] = heat
    if pressure:
        r["pressure"] = pressure
    if machines:
        r["machines"] = list(machines)
    if vat_types:
        r["allowed_vat_types"] = vat_types
    RECIPES["vat/" + path] = r

def tower(path, fluid_in, amount, outs, time, splitters=None):
    """Outputs go bottom to top, so list the heaviest first. splitters: only with that setting of requireSplitters."""
    assert 1 <= len(outs) <= 6, path
    assert sum(a for _, a in outs) == amount, f"{path}: tower recipes conserve volume"
    r = {"type": "tfmg:distillation", "ingredients": [fin(fluid_in, amount)], "processing_time": time,
         "results": [fout(*o) for o in outs]}
    if splitters is not None:
        cond = {"type": "tfmgpetro:splitters_required"}
        r = {"neoforge:conditions": [cond if splitters else {"type": "neoforge:not", "value": cond}], **r}
    RECIPES["distillation/" + path] = r

# Close boiling points need a taller tower: at least this many industrial pipes between two outputs. Stock recipes need 1.
# input fluid -> (config key, pipes, why). A column is controller + outputs + pipes, and steel tanks stop at 32 blocks.
TOWER_SPACING = {
    "light_charge_gas": ("chargeGas", 4, "Charge gas: gases that boil far below zero"),
    "heavy_charge_gas": ("chargeGas", 4, "Charge gas: gases that boil far below zero"),
    "c2_cut": ("c2Splitter", 25, "Ethylene from ethane: 15 degrees apart"),
    "c3_cut": ("c3Splitter", 29, "Propylene from propane: 6 degrees apart, the tallest tower in any refinery"),
    "associated_gas": ("gasPlant", 2, "Methane, ethane, propane and butane from associated gas"),
    "natural_gas_liquids": ("deethanizer", 5, "Ethane from LPG"),
    "cold_gas": ("coldPlant", 4, "Methane from ethane in gas from a turboexpander: far below zero"),
    "tfmg:lpg": ("lpgSplitter", 9, "Propane from butane"),
    "reformate": ("aromatics", 3, "Benzene, toluene and xylene"),
}

def mixing(path, fluids_in=(), items_in=(), fluids_out=(), items_out=(), heat=None, time=None):
    r = {"type": "create:mixing",
         "ingredients": [iin(i) for i in items_in] + [fin(*f) for f in fluids_in],
         "results": [iout(*i) if isinstance(i, tuple) else iout(i) for i in items_out] + [fout(*f) for f in fluids_out]}
    if heat:
        r["heat_requirement"] = heat
    if time:
        r["processing_time"] = time
    RECIPES["mixing/" + path] = r

# ---------------------------------------------------------------------------------------------------------------------
# 1. Gas plant: stabilize crude, split associated gas and LPG. Gives TFMG's propane & butane a source at last.
# ---------------------------------------------------------------------------------------------------------------------
# Centrifuge flashes the dissolved gas out of raw crude. Stabilized crude is NOT in #c:crude_oil, so it cannot loop.
vat("crude_stabilization", fluids_in=[("#c:crude_oil", 1000)],
    fluids_out=[("stabilized_crude", 900), ("associated_gas", 300)],
    heat=1, machines=["tfmg:centrifuge"], time=60)

tower("associated_gas", "associated_gas", 200,
      [("tfmg:butane", 15), ("tfmg:propane", 25), ("ethane", 50), ("methane", 110)], 400)
tower("associated_gas_short", "associated_gas", 200,
      [("tfmg:lpg", 30), ("ethane", 55), ("methane", 115)], 300)
tower("lpg", "#c:lpg", 200, [("tfmg:butane", 80), ("tfmg:propane", 120)], 300)

# Stabilized crude in the tower: like TFMG's crude recipes but with the LPG already taken out (slightly better yields).
tower("stabilized_crude", "stabilized_crude", 300,
      [("tfmg:heavy_oil", 115), ("tfmg:diesel", 65), ("tfmg:kerosene", 35), ("tfmg:naphtha", 20),
       ("tfmg:gasoline", 65)], 1000)
tower("stabilized_crude_light", "stabilized_crude", 200,
      [("tfmg:heavy_oil", 145), ("tfmg:diesel", 50), ("tfmg:gasoline", 5)], 600)

# ---------------------------------------------------------------------------------------------------------------------
# 1b. Gas from the ground. The machines in unit/Job.java do this by the hundred mB; these are the small ways, in a vat, with a little less.
# ---------------------------------------------------------------------------------------------------------------------
vat("raw_gas_separation", fluids_in=[("raw_gas", 500)], fluids_out=[("sour_gas", 430), ("condensate", 25), ("produced_water", 30)], machines=["tfmg:centrifuge"], time=60)
vat("gas_sweetening", fluids_in=[("sour_gas", 500), ("amine_solution", 10)], fluids_out=[("sweet_gas", 440), ("hydrogen_sulfide", 25), ("tfmg:carbon_dioxide", 15)], heat=1, time=60)
vat("gas_drying", fluids_in=[("sweet_gas", 500), ("ethylene_glycol", 5)], fluids_out=[("natural_gas", 490)], heat=1, time=60)
vat("produced_water_cleaning", fluids_in=[("produced_water", 500)], fluids_out=[(WATER, 400)], heat=1, time=60)
vat("amine_solution", fluids_in=[("ethylene_oxide", 100), ("ammonia", 100), (WATER, 800)], fluids_out=[("amine_solution", 1000)], machines=["tfmg:mixer"], time=80)
vat("mixed_refrigerant", fluids_in=[("nitrogen", 100), ("methane", 250), ("ethane", 350), ("#c:propane", 300)], fluids_out=[("mixed_refrigerant", 1000)], pressure=1, machines=["tfmg:mixer"], time=80)
# Without a turboexpander a tower gets less out of the gas; with the cold of one, nearly all of it.
tower("natural_gas", "natural_gas", 200, [("tfmg:lpg", 12), ("ethane", 14), ("methane", 174)], 300)
tower("cold_gas", "cold_gas", 200, [("tfmg:butane", 8), ("tfmg:propane", 14), ("ethane", 26), ("methane", 152)], 300)
# the same in small towers, one after the other: demethanizer, deethanizer, and the LPG tower for propane and butane
tower("natural_gas_demethanizer", "natural_gas", 200, [("natural_gas_liquids", 26), ("methane", 174)], 300)
tower("cold_gas_demethanizer", "cold_gas", 200, [("natural_gas_liquids", 48), ("methane", 152)], 300)
tower("associated_gas_demethanizer", "associated_gas", 200, [("natural_gas_liquids", 90), ("methane", 110)], 300)
tower("deethanizer", "natural_gas_liquids", 200, [("tfmg:lpg", 92), ("ethane", 108)], 300)
tower("condensate", "condensate", 200, [("tfmg:naphtha", 120), ("tfmg:gasoline", 50), ("tfmg:lpg", 30)], 300)

# ---------------------------------------------------------------------------------------------------------------------
# 2. Steam and hydrogen
# ---------------------------------------------------------------------------------------------------------------------
# 20 mB/t of steam = one boiler level when piped into a Create boiler (see SteamBoiler.java), so one vat on one
# burner feeds one level: the same as heating a boiler directly, no free energy.
# Water appears as an input ONLY here and in electrolysis (unheated), so no other heated recipe can be a superset.
vat("steam", fluids_in=[(WATER, 250)], fluids_out=[("steam", 500)], heat=1, time=25)

# Reforming: CH4 + H2O -> CO + 3 H2 (syngas) on nickel.
vat("steam_methane_reforming", fluids_in=[("methane", 250), ("steam", 250)], fluids_out=[("syngas", 1000)],
    catalyst=NICKEL, heat=2, machines=["tfmg:mixer"], time=100)

# Coke gasification: C + H2O / O2 -> CO + H2. Turns the coker's leftovers into hydrogen or methanol.
vat("coke_gasification", fluids_in=[("steam", 250), ("oxygen", 125)], items_in=["petroleum_coke"],
    fluids_out=[("syngas", 500)], heat=3, time=80, vat_types=HOT_VAT)

# Water-gas shift: CO + H2O -> CO2 + H2 on iron oxide.
vat("water_gas_shift", fluids_in=[("syngas", 500), ("steam", 125)],
    fluids_out=[("tfmg:hydrogen", 500), ("tfmg:carbon_dioxide", 125)], catalyst=IRON, heat=1, time=60)

vat("water_electrolysis", fluids_in=[(WATER, 250)], fluids_out=[("tfmg:hydrogen", 250), ("oxygen", 125)],
    machines=["tfmg:electrode", "tfmg:electrode"], time=100)

# Pressure-swing adsorption: zeolite (lapis) holds the methane back under pressure.
vat("pressure_swing_adsorption", fluids_in=[("tail_gas", 500)],
    fluids_out=[("tfmg:hydrogen", 300), ("methane", 200)], catalyst=LAPIS, pressure=1, time=60)

# ---------------------------------------------------------------------------------------------------------------------
# 3. Steam cracking: feed + dilution steam in a hot fireproof vat -> charge gas. No mixer (a mixer on a vat holding
#    ethylene at heat 2 would let TFMG's own polymerization run). Lighter feeds give ethylene-rich light charge gas.
# ---------------------------------------------------------------------------------------------------------------------
def crack(name, feed, outs, coke=None):
    vat("cracking/" + name, fluids_in=[(feed, 250), ("steam", 125)], fluids_out=outs,
        items_out=[("petroleum_coke", 1, coke)] if coke else (), heat=2, time=60, vat_types=HOT_VAT)

crack("ethane", "ethane", [("light_charge_gas", 250)])
crack("propane", "#c:propane", [("light_charge_gas", 150), ("heavy_charge_gas", 100)])
crack("lpg", "#c:lpg", [("light_charge_gas", 100), ("heavy_charge_gas", 150)])
crack("butane", "#c:butane", [("heavy_charge_gas", 250)], coke=0.02)
crack("naphtha", "#c:naphtha", [("heavy_charge_gas", 300), ("pyrolysis_fuel_oil", 25)], coke=0.05)
crack("gas_oil", "#c:diesel", [("heavy_charge_gas", 200), ("pyrolysis_fuel_oil", 75)], coke=0.10)

# ---------------------------------------------------------------------------------------------------------------------
# 4. Charge gas fractionation. The first tower only gets as far as cuts: C5+ (pygas), C4 (butadiene), C3, C2, and the
#    tail gas that never condenses. Ethylene/ethane and propylene/propane boil so close together that each pair gets its
#    own very tall splitter. Ethane and propane go back to the cracker.
#    With requireSplitters off, the first tower gives the pure products directly.
# ---------------------------------------------------------------------------------------------------------------------
tower("light_charge_gas", "light_charge_gas", 300,
      [("pyrolysis_gasoline", 6), ("butadiene", 6), ("c3_cut", 24), ("c2_cut", 225), ("tail_gas", 39)], 600, splitters=True)
tower("light_charge_gas_short", "light_charge_gas", 300,
      [("pyrolysis_gasoline", 12), ("c3_cut", 24), ("c2_cut", 225), ("tail_gas", 39)], 500, splitters=True)
tower("heavy_charge_gas", "heavy_charge_gas", 300,
      [("pyrolysis_gasoline", 66), ("butadiene", 30), ("c3_cut", 66), ("c2_cut", 105), ("tail_gas", 33)], 600, splitters=True)
tower("heavy_charge_gas_short", "heavy_charge_gas", 300,
      [("pyrolysis_gasoline", 90), ("c3_cut", 66), ("c2_cut", 111), ("tail_gas", 33)], 500, splitters=True)
tower("c2_splitter", "c2_cut", 200, [("ethane", 50), ("tfmg:ethylene", 150)], 300)
tower("c3_splitter", "c3_cut", 200, [("tfmg:propane", 30), ("tfmg:propylene", 170)], 300)

tower("simple/light_charge_gas", "light_charge_gas", 300,
      [("pyrolysis_gasoline", 6), ("butadiene", 6), ("tfmg:propylene", 18), ("ethane", 75), ("tfmg:ethylene", 150),
       ("tail_gas", 45)], 600, splitters=False)
tower("simple/light_charge_gas_short", "light_charge_gas", 300,
      [("tfmg:propylene", 10), ("ethane", 75), ("tfmg:ethylene", 160), ("tail_gas", 55)], 500, splitters=False)
tower("simple/heavy_charge_gas", "heavy_charge_gas", 300,
      [("pyrolysis_gasoline", 66), ("butadiene", 30), ("tfmg:propylene", 54), ("ethane", 15), ("tfmg:ethylene", 90),
       ("tail_gas", 45)], 600, splitters=False)
tower("simple/heavy_charge_gas_short", "heavy_charge_gas", 300,
      [("pyrolysis_gasoline", 90), ("tfmg:propylene", 60), ("tfmg:ethylene", 100), ("tail_gas", 50)], 500, splitters=False)

# ---------------------------------------------------------------------------------------------------------------------
# 5. Pyrolysis products
# ---------------------------------------------------------------------------------------------------------------------
vat("pygas_hydrotreating", fluids_in=[("pyrolysis_gasoline", 500), ("tfmg:hydrogen", 100)],
    fluids_out=[("benzene", 175), ("toluene", 125), ("xylene", 75), ("tfmg:gasoline", 125)],
    catalyst=NICKEL, heat=1, pressure=1, time=100)

# Furnace-black process: burn heavy aromatic oil in too little air.
vat("carbon_black", fluids_in=[("pyrolysis_fuel_oil", 250), (AIR, 250)],
    fluids_out=[("tfmg:carbon_dioxide", 200)], items_out=[("carbon_black", 2)],
    heat=3, time=80, vat_types=HOT_VAT)

vat("toluene_disproportionation", fluids_in=[("toluene", 200)], fluids_out=[("benzene", 100), ("xylene", 100)],
    catalyst=LAPIS, heat=2, time=80)

# ---------------------------------------------------------------------------------------------------------------------
# 6. Heavy end: vacuum flash, hydrocracking, hydrotreating, coking, asphalt, lube dewaxing
# ---------------------------------------------------------------------------------------------------------------------
# Vacuum (a depressurizing compressor) lets heavy oil be split without cracking it. Needs pressure <= -1, so TFMG's
# rubber recipe (heavy oil + sulfur, heat 2) and hydrocracking (pressure >= 2) can never share a vat with it.
vat("vacuum_distillation", fluids_in=[("#c:heavy_oil", 1000)],
    fluids_out=[("vacuum_gas_oil", 600), ("vacuum_residue", 400)], heat=2, pressure=-1, time=150)

vat("hydrocracking_vgo", fluids_in=[("vacuum_gas_oil", 500), ("tfmg:hydrogen", 150)],
    fluids_out=[("tfmg:diesel", 200), ("tfmg:kerosene", 150), ("tfmg:naphtha", 100), ("tfmg:lpg", 50)],
    catalyst=LAPIS, heat=2, pressure=2, time=120, vat_types=STEEL_VAT)
vat("hydrocracking_heavy_oil", fluids_in=[("#c:heavy_oil", 500), ("tfmg:hydrogen", 200)],
    fluids_out=[("tfmg:diesel", 175), ("tfmg:kerosene", 125), ("tfmg:naphtha", 100), ("tfmg:lpg", 50)],
    catalyst=LAPIS, heat=2, pressure=2, time=140, vat_types=STEEL_VAT)

# Fluid catalytic cracking, the heart of a gasoline refinery: vacuum gas oil on hot zeolite, no hydrogen needed. Gives
# gasoline and propylene where hydrocracking gives diesel and kerosene. Fireproof vat, so it never meets hydrocracking.
vat("catalytic_cracking", fluids_in=[("vacuum_gas_oil", 500), ("steam", 50)],
    fluids_out=[("tfmg:gasoline", 250), ("c3_cut", 75), ("tfmg:lpg", 75), ("tfmg:diesel", 75)],
    items_out=[("petroleum_coke", 1, 0.15)], catalyst=LAPIS, heat=2, time=80, vat_types=HOT_VAT)

# Hydrodesulfurization: the sulfur leaves as H2S, which the Claus vat turns into sulfur dust.
vat("hydrotreating_diesel", fluids_in=[("#c:diesel", 500), ("tfmg:hydrogen", 50)],
    fluids_out=[("ultra_low_sulfur_diesel", 500), ("hydrogen_sulfide", 50)],
    catalyst=NICKEL, heat=1, pressure=1, time=80)
vat("hydrotreating_kerosene", fluids_in=[("#c:kerosene", 500), ("tfmg:hydrogen", 50)],
    fluids_out=[("jet_fuel", 500), ("hydrogen_sulfide", 50)],
    catalyst=NICKEL, heat=1, pressure=1, time=80)

vat("delayed_coking", fluids_in=[("vacuum_residue", 1000)],
    fluids_out=[("tfmg:diesel", 250), ("tfmg:naphtha", 150), ("associated_gas", 200)],
    items_out=[("petroleum_coke", 3), ("tfmg:bitumen", 1, 0.5)], heat=3, time=400, vat_types=HOT_VAT)

# Air-blowing residue gives asphalt binder (TFMG bitumen). Heat 1 only: a hotter vat would coke it instead.
vat("asphalt_blowing", fluids_in=[("vacuum_residue", 500), (AIR, 250)], items_out=[("tfmg:bitumen", 3)],
    heat=1, machines=["tfmg:mixer"], time=100)

# Chilling vacuum gas oil drops the wax out and leaves lube base oil.
vat("dewaxing", fluids_in=[("vacuum_gas_oil", 500)],
    fluids_out=[("tfmg:lubrication_oil", 350), ("tfmg:diesel", 100)], items_out=[("paraffin_wax", 2)],
    heat=-1, machines=["tfmg:freezer"], time=120)

# ---------------------------------------------------------------------------------------------------------------------
# 7. Catalytic reforming and BTX
# ---------------------------------------------------------------------------------------------------------------------
vat("catalytic_reforming", fluids_in=[("#c:naphtha", 500)],
    fluids_out=[("reformate", 400), ("tfmg:hydrogen", 150), ("tfmg:lpg", 50)],
    catalyst=GOLD, heat=2, pressure=1, time=100)

tower("reformate", "reformate", 400,
      [("tfmg:gasoline", 140), ("xylene", 100), ("toluene", 100), ("benzene", 60)], 600)

mixing("premium_gasoline", fluids_in=[("#c:gasoline", 500), ("reformate", 500)],
       fluids_out=[("premium_gasoline", 1000)])

# ---------------------------------------------------------------------------------------------------------------------
# 8. Sulfur recovery (Claus): 2 H2S + O2 -> 2 S + 2 H2O on activated alumina. Sulfur with no mining.
# ---------------------------------------------------------------------------------------------------------------------
vat("claus_process", fluids_in=[("hydrogen_sulfide", 300), (AIR, 300)],
    fluids_out=[(WATER, 100)], items_out=[("tfmg:sulfur_dust", 1)], catalyst=ALUMINA, heat=1, time=60)

# ---------------------------------------------------------------------------------------------------------------------
# 9. Air separation, ammonia, nitric acid, nitrates. Saltpeter (TFMG nitrate dust) with no mining.
# ---------------------------------------------------------------------------------------------------------------------
vat("air_separation", fluids_in=[(AIR, 1000)],
    fluids_out=[("nitrogen", 780), ("oxygen", 210), ("tfmg:neon", 2)],
    heat=-2, pressure=1, machines=["tfmg:freezer", "tfmg:freezer"], time=18)

vat("haber_bosch", fluids_in=[("nitrogen", 250), ("tfmg:hydrogen", 750)], fluids_out=[("ammonia", 500)],
    catalyst=IRON, heat=2, pressure=2, time=35, vat_types=STEEL_VAT)

# Ostwald: ammonia burnt on a noble-metal gauze, absorbed in steam/water.
vat("ostwald_process", fluids_in=[("ammonia", 250), ("oxygen", 500), ("steam", 250)],
    fluids_out=[("nitric_acid", 250)], catalyst=GOLD, heat=2, time=35, vat_types=ACID_VAT)

vat("ammonium_nitrate", fluids_in=[("nitric_acid", 250), ("ammonia", 250)], items_out=[("tfmg:nitrate_dust", 3)],
    machines=["tfmg:mixer"], time=35, vat_types=ACID_VAT)

# Fertilizer, two ways: urea straight from ammonia and carbon dioxide, or nitrate and sulfur blended with bone meal for the phosphate.
vat("urea", fluids_in=[("ammonia", 250), ("#c:carbon_dioxide", 125)], items_out=[("fertilizer", 2)], heat=1, pressure=2, time=40, vat_types=STEEL_VAT)
mixing("fertilizer", items_in=["tfmg:nitrate_dust", "tfmg:nitrate_dust", "#c:dusts/sulfur", "minecraft:bone_meal"], items_out=[("fertilizer", 8)])

# ---------------------------------------------------------------------------------------------------------------------
# 10. Methanol on copper: CO + 2 H2 -> CH3OH from syngas, the usual way (some hydrogen is left over), or
#     CO2 + 3 H2 -> CH3OH + H2O, which uses up the CO2 every other unit makes.
# ---------------------------------------------------------------------------------------------------------------------
vat("methanol_from_syngas", fluids_in=[("syngas", 1000)], fluids_out=[("methanol", 250), ("tfmg:hydrogen", 250)],
    catalyst=COPPER, heat=2, pressure=2, time=40, vat_types=STEEL_VAT)
vat("methanol_synthesis", fluids_in=[("#c:carbon_dioxide", 250), ("tfmg:hydrogen", 750)],
    fluids_out=[("methanol", 250), (WATER, 250)], catalyst=COPPER, heat=2, pressure=2, time=50,
    vat_types=STEEL_VAT)

# ---------------------------------------------------------------------------------------------------------------------
# 11. Monomers, plastics, rubber, coolant
# ---------------------------------------------------------------------------------------------------------------------
# Alkylation on zeolite, then dehydrogenation in steam on iron oxide. No mixer on the first one: TFMG's ethylene
# polymerization could run in a hot vat with a mixer.
vat("ethylbenzene", fluids_in=[("benzene", 250), ("#c:ethylene", 250)], fluids_out=[("ethylbenzene", 250)],
    catalyst=LAPIS, heat=1, pressure=1, time=30)
vat("styrene", fluids_in=[("ethylbenzene", 250), ("steam", 250)],
    fluids_out=[("styrene", 250), ("tfmg:hydrogen", 250)], catalyst=IRON, heat=2, time=30)

# SBR: heat 1 exactly; polystyrene below needs heat 2, so an SBR vat at heat 1 never polymerizes its styrene.
vat("styrene_butadiene_rubber", fluids_in=[("butadiene", 300), ("styrene", 100)],
    items_in=["carbon_black"], items_out=[("tfmg:rubber_sheet", 4)], heat=1, machines=["tfmg:mixer"], time=80)

vat("polystyrene", fluids_in=[("styrene", 250)], fluids_out=[("tfmg:molten_plastic", 250)],
    heat=2, machines=["tfmg:mixer"], time=30)

vat("pet_plastic", fluids_in=[("xylene", 250), ("ethylene_glycol", 250), ("oxygen", 250)],
    fluids_out=[("tfmg:molten_plastic", 500)], heat=2, machines=["tfmg:mixer"], time=30)

# Epoxidation on a noble metal (silver in real life), then hydration.
vat("ethylene_oxide", fluids_in=[("#c:ethylene", 250), ("oxygen", 125)], fluids_out=[("ethylene_oxide", 250)],
    catalyst=GOLD, heat=1, pressure=1, time=30)
vat("ethylene_glycol", fluids_in=[("ethylene_oxide", 250), ("steam", 250)], fluids_out=[("ethylene_glycol", 250)],
    heat=1, time=30)

# Firefighting: only there while fires are switched on in the config.
mixing("fire_foam", fluids_in=[("ethylene_glycol", 50), (WATER, 950)], fluids_out=[("fire_foam", 1000)])

# Much better than TFMG's 1000 ethylene + 250 water -> 250 coolant.
mixing("cooling_fluid_from_glycol", fluids_in=[("ethylene_glycol", 250), (WATER, 250)],
       fluids_out=[("tfmg:cooling_fluid", 500)])

# ---------------------------------------------------------------------------------------------------------------------
# 12. Item uses
# ---------------------------------------------------------------------------------------------------------------------
RECIPES["crushing/petroleum_coke"] = {
    "type": "create:crushing", "ingredients": [iin("petroleum_coke")], "processing_time": 150,
    "results": [iout("tfmg:coal_coke_dust"), iout("tfmg:coal_coke_dust", 1, 0.5)]}
RECIPES["crafting/black_dye_from_carbon_black"] = {
    "type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [iin("carbon_black")],
    "result": {"id": "minecraft:black_dye", "count": 2}}
RECIPES["crafting/candle_from_paraffin"] = {
    "type": "minecraft:crafting_shapeless", "category": "misc",
    "ingredients": [iin("minecraft:string"), iin("paraffin_wax")],
    "result": {"id": "minecraft:candle", "count": 2}}

# Gunpowder from the refinery. TFMG's own recipe is 3 saltpeter + 2 charcoal + 1 sulfur -> 3, and its saltpeter is a 5%
# chance from crushing dirt: about 20 dirt per gunpowder. Ammonium nitrate and Claus sulfur make it a proper product line.
# Carbon black is the better grade: finer carbon, more powder. The carbon differs in each recipe, so basins never mix them up.
mixing("gunpowder_from_carbon_black", items_in=["#c:dusts/saltpeter"] * 2 + ["#c:dusts/sulfur", "carbon_black"],
       items_out=[("minecraft:gunpowder", 6)])
mixing("gunpowder_from_coke", items_in=["#c:dusts/saltpeter"] * 2 + ["#c:dusts/sulfur", "#c:dusts/coal_coke"],
       items_out=[("minecraft:gunpowder", 4)])

# How hard things are, on purpose: what you place by the dozen (tanks, pipe, trestles, panels, valves, gauges) takes plates and ingots only.
# The steel mechanism is the key part, and only one goes into what you build once or twice: the big pumps, the large motor, the control
# computer, the loading arm and the flare cap. A battery cabinet takes one accumulator, a motor two coils.
# Large steel tank: the premium one. Steel only, built from TFMG's own steel tanks.
RECIPES["crafting/large_steel_tank"] = {
    "type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["TPT", "PMP", "TPT"],
    "key": {"T": iin("tfmg:steel_fluid_tank"), "P": iin("tfmg:heavy_plate"), "M": iin("tfmg:screw")},
    "result": {"id": P + "large_steel_tank", "count": 8}}

RECIPES["crafting/tank_level_gauge"] = {
    "type": "minecraft:crafting_shaped", "category": "redstone", "pattern": [" G ", "PRP", " P "],
    "key": {"G": {"item": "minecraft:glass_pane"}, "P": iin("tfmg:heavy_plate"), "R": iin("minecraft:redstone_torch")},
    "result": {"id": P + "tank_level_gauge", "count": 2}}
RECIPES["crafting/dyeable_steel_ladder"] = {
    "type": "minecraft:crafting_shapeless", "category": "building", "ingredients": [iin("tfmg:steel_ladder")],
    "result": {"id": P + "dyeable_steel_ladder", "count": 1}}
RECIPES["crafting/steel_ladder_back"] = {
    "type": "minecraft:crafting_shapeless", "category": "building", "ingredients": [iin("dyeable_steel_ladder")],
    "result": {"id": "tfmg:steel_ladder", "count": 1}}
RECIPES["crafting/steel_catwalk"] = {
    "type": "minecraft:crafting_shaped", "category": "building", "pattern": ["S S", "SSS"],
    "key": {"S": iin("tfmg:steel_ingot")}, "result": {"id": P + "steel_catwalk", "count": 8}}

RECIPES["crafting/big_pump"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["PCP", "PUM", "PCP"],
    "key": {"P": iin("tfmg:heavy_plate"), "C": iin("create:shaft"), "M": iin("tfmg:steel_mechanism"), "U": iin("tfmg:steel_mechanical_pump")},
    "result": {"id": P + "big_pump", "count": 1}}
RECIPES["crafting/utility_pump"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" P ", "SUP", " P "],
    "key": {"P": iin("tfmg:heavy_plate"), "S": iin("create:shaft"), "U": iin("create:mechanical_pump")},
    "result": {"id": P + "utility_pump", "count": 1}}
RECIPES["crafting/feed_pump"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["PPP", "SUU", "PPP"],
    "key": {"P": iin("tfmg:heavy_plate"), "S": iin("create:shaft"), "U": iin("utility_pump")},
    "result": {"id": P + "feed_pump", "count": 1}}
RECIPES["crafting/large_pump"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["PMP", "SBS", "PPP"],
    "key": {"P": iin("tfmg:heavy_plate"), "M": iin("tfmg:steel_mechanism"), "B": iin("big_pump"), "S": iin("create:shaft")},
    "result": {"id": P + "large_pump", "count": 1}}
for _name, _pattern, _middle in (("small_motor", ["PPP", "CSC", "PPP"], "small_motor"), ("medium_motor", ["PCP", "SMC", "PPP"], "small_motor"), ("large_motor", ["PCP", "CMK", "PSP"], "medium_motor")):
    _key = {"P": iin("tfmg:heavy_plate"), "C": iin("#tfmgpetro:coils"), "S": iin("create:shaft"), "M": iin(_middle), "K": iin("tfmg:steel_mechanism")}
    RECIPES["crafting/" + _name] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": _pattern,
                                    "key": {k: v for k, v in _key.items() if any(k in row for row in _pattern)}, "result": {"id": P + _name, "count": 1}}
for _name, _pattern in (("flow_meter", ["PGP", "PRP", " S "]), ("pressure_gauge", [" G ", "PRP", " S "]), ("alarm_lamp", [" G ", " L ", " P "])):
    _key = {"P": iin("tfmg:heavy_plate"), "G": iin("minecraft:glass_pane"), "R": iin("minecraft:redstone"), "S": iin("tfmg:steel_ingot"), "L": iin("minecraft:redstone_lamp")}
    RECIPES["crafting/" + _name] = {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": _pattern,
                                    "key": {k: v for k, v in _key.items() if any(k in row for row in _pattern)}, "result": {"id": P + _name, "count": 2}}
_S, _I, _PL = iin("tfmg:steel_ingot"), iin("tfmg:steel_mechanism"), iin("tfmg:heavy_plate")
for _name, _pattern, _key, _count in (
        ("tower_base", ["PPP", "SPS"], {}, 9), ("tower_shell", ["PPP", "P P", "PPP"], {}, 32), ("tower_hatch", ["T", "H"], {"T": iin("tower_shell"), "H": iin("minecraft:iron_trapdoor")}, 1), ("tower_outlet", ["B", "T", "P"], {"B": iin("create:brass_sheet"), "T": iin("tower_shell"), "P": iin("create:fluid_pipe")}, 1),
        ("tower_tray", ["BCB", "CCC"], {"C": iin("create:copper_sheet"), "B": iin("create:brass_nugget")}, 4), ("tower_head", [" F ", "PMP", "SSS"], {"F": iin("create:fluid_pipe"), "M": _I}, 1), ("water_main", ["CCC", "C C", "CCC"], {"C": iin("minecraft:copper_ingot")}, 16), ("steel_main", ["CCC", "C C", "CCC"], {"C": iin("tfmg:steel_ingot")}, 16)):
    _all = {"P": _PL, "S": _S, **_key}
    RECIPES["crafting/" + _name] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": _pattern, "key": {k: v for k, v in _all.items() if any(k in row for row in _pattern)}, "result": {"id": P + _name, "count": _count}}
# Selling, roads, plastic, plant dressing. What you place by the dozen stays cheap.
_shaped = lambda name, pattern, key, count=1, cat="misc": RECIPES.__setitem__("crafting/" + name, {"type": "minecraft:crafting_shaped", "category": cat, "pattern": pattern, "key": {k: v for k, v in {"P": _PL, "S": _S, "M": _I, **key}.items() if any(k in r for r in pattern)}, "result": {"id": P + name, "count": count}})
_shaped("metering_pump", [" E ", "PCP", " S "], {"E": iin("create:electron_tube"), "P": iin("create:fluid_pipe"), "C": iin("create:mechanical_pump"), "S": iin("tfmg:heavy_plate")})
_shaped("metering_valve", [" G ", "BVB", " E "], {"G": iin("minecraft:gold_ingot"), "B": iin("create:brass_ingot"), "V": iin("control_valve"), "E": iin("create:electron_tube")})
_shaped("control_tablet", ["BLB", "RER", "BAB"], {"B": iin("create:brass_ingot"), "L": iin("lcd_panel"), "R": iin("minecraft:redstone"), "E": iin("create:electron_tube"), "A": iin("minecraft:ender_pearl")})
_shaped("road", ["AAA", "AAA"], {"A": iin("tfmg:asphalt")}, 8, "building")
_shaped("road_slab", ["AAA"], {"A": iin("road")}, 6, "building")
_shaped("caged_ladder", ["SLS", "SLS"], {"L": iin("dyeable_steel_ladder")}, 2, "building")
_shaped("catwalk_stairs", ["C  ", "CC ", "CCC"], {"C": iin("steel_catwalk")}, 6, "building")
_shaped("pipe_rack", ["SSS", "S S"], {}, 8, "building")
_shaped("safety_sign", ["YB", "SS"], {"Y": iin("minecraft:yellow_dye"), "B": iin("minecraft:black_dye")}, 8, "building")
_shaped("bulkhead_light", ["SGS", " L "], {"G": iin("minecraft:glass_pane"), "L": iin("minecraft:glowstone_dust")}, 4, "building")
_shaped("striped_steel", ["SYS", "BSB", "SYS"], {"Y": iin("minecraft:yellow_dye"), "B": iin("minecraft:black_dye")}, 8, "building")
# The oil field. A well takes some 130 stems and one head, and both stay down there.
_shaped("seismic_scanner", [" L ", "RNR", "PEP"], {"L": iin("lcd_panel"), "R": iin("minecraft:redstone"), "N": iin("minecraft:note_block"), "E": iin("create:electron_tube")})
_shaped("drill_stem", ["S", "S", "S"], {}, 12)
_shaped("drill_head", ["SSS", "DTD", " D "], {"T": iin("create:mechanical_drill"), "D": iin("minecraft:diamond")})
_shaped("rotary_table", ["PRP", "SMS", "PCP"], {"C": iin("create:cogwheel"), "R": iin("create:turntable")})
_shaped("wellhead", [" F ", "FVF", "PSP"], {"F": iin("create:fluid_pipe"), "V": iin("create:fluid_valve")})
_T, _F, _SH = iin("tfmg:steel_fluid_tank"), iin("create:fluid_pipe"), iin("create:shaft")
_shaped("frac_pump", ["PFP", "CUC", "SSS"], {"F": _F, "C": _SH, "U": iin("create:mechanical_pump")}, 2)
_shaped("frac_interface", [" F ", "PRP", "SCS"], {"F": _F, "R": iin("create:portable_fluid_interface"), "C": iin("create:copper_casing")})
# the parts the machines are put together from; the foundations themselves are cheap
_shaped("compressor", ["PCP", "RMR", "PPP"], {"C": _SH, "R": iin("create:propeller")})
_shaped("drum", ["PPP", "T T", "PPP"], {"T": iin("tfmg:steel_ingot")}, 2)
_shaped("industrial_fan", [" S ", "SRS", " C "], {"R": iin("create:propeller"), "C": _SH})
_shaped("burner", ["F", "B", "T"], {"F": iin("minecraft:flint_and_steel"), "B": iin("tfmg:fireproof_bricks"), "T": iin("create:fluid_pipe")}, 3)
_shaped("control_panel", ["GRG", "PEP"], {"G": iin("minecraft:glass_pane"), "R": iin("minecraft:redstone"), "E": iin("create:electron_tube")}, 2)
_COIL, _INS = iin("#tfmgpetro:coils"), iin("tfmg:glass_insulator_segment")
_shaped("stator", ["PCP", "C C", "PCP"], {"C": _COIL})
_shaped("rotor", [" C ", "SSS", " C "], {"C": _COIL, "S": _SH})
_shaped("transformer_core", ["PCP", "PCP", "PCP"], {"C": _COIL})
_shaped("radiator", ["PFP", "PFP"], {"F": iin("create:fluid_pipe")}, 2)
_shaped("bushings", ["III", "PPP"], {"I": _INS})
_shaped("high_voltage_kit", ["III", "PCP", "PSP"], {"I": _INS, "C": _COIL})
_shaped("power_duct", ["PPP", "CCC", "PPP"], {"C": iin("create:copper_sheet")}, 16)
_LV, _TU = iin("minecraft:lever"), iin("create:electron_tube")
_shaped("switchgear", ["PEP", "DLD", "PPP"], {"E": _TU, "L": _LV, "D": iin("power_duct")})
_shaped("motor_cabinet", ["PEP", "DLD", "PPP"], {"E": _TU, "L": _LV, "D": iin("cable_tray")}, 2)
_shaped("high_pole", ["IPI", " P ", " P "], {"I": _INS, "P": iin("create:metal_girder")}, 2)
_shaped("service_pole", ["ISI", " P ", " P "], {"I": iin("create:andesite_alloy"), "S": iin("create:metal_girder"), "P": iin("create:metal_girder")}, 4)
_shaped("pole_lamp", ["PPP", " L "], {"L": iin("minecraft:glowstone")}, 2)
_shaped("cable_tray", ["I I", "CCC"], {"I": iin("create:iron_sheet"), "C": iin("create:copper_sheet")}, 12)
# For Mechanical Crafters: every foundation in the outline of its machine, seen from the front. The shape alone tells them apart, so nothing is in there that the machine would not be built of.
_KEY = {"W": iin("minecraft:copper_block"), "T": iin("tfmg:steel_truss"), "P": _PL, "S": _S, "C": _SH, "F": iin("create:fluid_pipe")}
FOUNDATIONS = {
    "chiller": ["FPPPF", "PPCPP", "TTTTT"],                                            # two drums on a skid, the drive in front
    "chiller_train": ["  FPF  ", "FPPPPPF", "CPPPPPP", "TTTTTTT"],                     # the long one, with its shaft at the end
    "heat_exchanger": [" FPPPF ", "PPPPPPP", " T   T "],                               # lies on two saddles
    "gas_separator": ["   F ", "PPPPP", "PPPPP", " T T "],                             # a drum on legs, the gas leaves at the top
    "water_treatment": ["P P P", "P P P", "PFPFP", "TTCTT"],                           # three vessels in a row
    "turboexpander": ["PFFFP", "PCCCP", "P   P", "TTTTT"],                             # two wheels on one shaft
    "electrolyzer": ["PSPSPF", "PSPSPF", "TTTTTT"],                                    # a stack of plates, the gas pipes beside it
    "lng_vaporizer": ["PPPPP", "TFFFT", "TFFFT", "TPPPT"],                             # tubes in a frame
    "cabin_furnace": [" P ", " P ", "PPP", "PFP", "PFP", "T T"],                       # stack, box and legs
    "big_cabin_furnace": ["  P  ", "  P  ", " PPP ", "PFPFP", "PFPFP", "PFPFP", "T   T"],   # the same, wider
    "cooling_tower": [" SCS ", "PPPPP", "TFFFT", "TFFFT", "PPPPP"],                    # the fan on top
    "cold_box": ["PPPP", "PFFP", "PFFP", "PFFP", "PFFP", "TCPT"],                      # a tall box full of coils
    "generator": ["  PPP  ", " PWSWP ", "PWSCSWP", " PWSWP ", "TTTTTTT"],                    # round, with the shaft in the middle
    "small_generator": [" PPP ", "PWCWP", " PWP ", "TTTTT"],
    "extra_large_motor": [" PPPPP ", "PWSWSWP", "PWSCSWP", " PPPPP ", "TT   TT"],                  # longer than high, on legs
    "unit_transformer": ["S S", "PWP", "PWP", "TTT"],                                      # a box with two bushings
    "big_transformer": ["S S S", "PWPWP", "PWPWP", "TTTTT"],
    "line_transformer": ["S S S", "S S S", "PWPWP", "PWPWP", "TTTTT"]}                    # the same with tall ones                # a dome over nothing
for _name, _pattern in FOUNDATIONS.items():
    _at = {(x, y) for y, r in enumerate(_pattern) for x, c in enumerate(r) if c != " "}; _seen, _todo = set(), [min(_at)]
    while _todo: _q = _todo.pop(); _seen.add(_q); _todo += [n for n in ((_q[0] + 1, _q[1]), (_q[0] - 1, _q[1]), (_q[0], _q[1] + 1), (_q[0], _q[1] - 1)) if n in _at - _seen]
    assert _seen == _at and len({len(r) for r in _pattern}) == 1, _name  # crafters pass things on to their neighbours, so all of them have to touch
    RECIPES["crafting/" + _name] = {"type": "create:mechanical_crafting", "accept_mirrored": True, "category": "misc", "key": {k: v for k, v in _KEY.items() if any(k in r for r in _pattern)}, "pattern": _pattern,
                                    "result": {"id": P + _name, "count": 1}, "show_notification": False}
# what goes inside and makes a tower what it is, or a machine complete
_CU, _IR = iin("create:copper_sheet"), iin("create:iron_sheet")
_shaped("spray_ring", ["CFC", " C "], {"C": _CU, "F": _F}, 4)
_shaped("packing", ["III", "I I", "III"], {"I": _IR}, 12)
_shaped("drying_packing", ["AIA", "IAI", "AIA"], {"A": iin("packing"), "I": _IR}, 5)  # the same, packed closer
_shaped("tube_bundle", ["CCC", "PFP", "CCC"], {"C": _CU, "F": _F}, 2)
mixing("drilling_mud", fluids_in=[(WATER, 1000)], items_in=["minecraft:clay_ball", "minecraft:clay_ball"], fluids_out=[("drilling_mud", 1000)])
mixing("frac_fluid", fluids_in=[(WATER, 1000), ("ethylene_glycol", 5)], items_in=["#minecraft:sand"], fluids_out=[("frac_fluid", 1000)], time=10)  # short: a skid drinks fast
# Straight from the mixer, like a road crew does it.
mixing("road", fluids_in=[("tfmg:liquid_asphalt", 1000)], items_in=["minecraft:gravel"], items_out=[("road", 2)])
DYES = ["white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"]
for _c in DYES:
    _b = _c + "_plastic"
    # One dye colours a whole batch of melt; a block takes an eighth of it.
    mixing("plastic/" + _c, fluids_in=[("tfmg:molten_plastic", 1000)], items_in=[f"#c:dyes/{_c}"], items_out=[(_b, 8)])
    RECIPES["crafting/plastic/" + _b + "_dyed"] = {"type": "minecraft:crafting_shaped", "category": "building", "pattern": ["PPP", "PDP", "PPP"], "key": {"P": iin("#tfmgpetro:plastic"), "D": iin(f"#c:dyes/{_c}")}, "result": {"id": P + _b, "count": 8}}
    RECIPES["crafting/plastic/" + _b + "_slab"] = {"type": "minecraft:crafting_shaped", "category": "building", "pattern": ["PPP"], "key": {"P": iin(_b)}, "result": {"id": P + _b + "_slab", "count": 6}}
    RECIPES["crafting/plastic/" + _b + "_stairs"] = {"type": "minecraft:crafting_shaped", "category": "building", "pattern": ["P  ", "PP ", "PPP"], "key": {"P": iin(_b)}, "result": {"id": P + _b + "_stairs", "count": 4}}
    for _x, _n in (("_slab", 2), ("_stairs", 1)): RECIPES["stonecutting/" + _b + _x] = {"type": "minecraft:stonecutting", "ingredient": iin(_b), "result": {"id": P + _b + _x, "count": _n}}
RECIPES["crafting/pipe_label"] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["P", "H"], "key": {"P": iin("minecraft:paper"), "H": iin("tfmg:heavy_plate")}, "result": {"id": P + "pipe_label", "count": 8}}
for _name, _pattern in (("light_post", ["LSL", " S ", "PRP"]), ("solar_light_post", ["GDG", "LSL", "PRP"]), ("battery_cabinet", ["PCP", "CAC", "PCP"]), ("breaker_panel", ["PVP", "VEV", "PVP"]), ("siren", [" P ", "PNR", " P "])):
    _key = {"P": iin("tfmg:heavy_plate"), "S": iin("tfmg:steel_ingot"), "R": iin("minecraft:redstone"), "L": iin("minecraft:glowstone"), "D": iin("minecraft:daylight_detector"), "A": iin("#tfmgpetro:battery_cells"), "C": iin("minecraft:copper_ingot"),
            "V": iin("minecraft:lever"), "E": iin("create:electron_tube"), "N": iin("minecraft:note_block"), "G": iin("minecraft:glass_pane")}
    RECIPES["crafting/" + _name] = {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": _pattern,
                                    "key": {k: v for k, v in _key.items() if any(k in row for row in _pattern)}, "result": {"id": P + _name, "count": 1}}
RECIPES["crafting/power_pylon"] = {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": ["GSG", "STS", "PRP"], "key": {"G": iin("tfmg:glass_insulator_segment"), "S": iin("tfmg:steel_ingot"), "T": iin("tfmg:steel_truss"), "P": iin("tfmg:heavy_plate"), "R": iin("minecraft:redstone")}, "result": {"id": P + "power_pylon", "count": 2}}
RECIPES["crafting/power_cable"] = {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": ["AAA", "ASA", "AAA"], "key": {"A": iin("#tfmgpetro:line_wires"), "S": iin("tfmg:steel_ingot")}, "result": {"id": P + "power_cable", "count": 16}}
for _name, _pattern, _count in (("control_computer", ["PGP", "RMR", "PEP"], 1), ("lcd_panel", ["PGP", "GRG", "PEP"], 6), ("control_desk", ["GLB", "PEP", "P P"], 1), ("control_box", [" R ", "PEP", " R "], 1)):
    _key = {"P": iin("tfmg:heavy_plate"), "G": iin("minecraft:glass_pane"), "R": iin("minecraft:redstone"), "M": iin("tfmg:steel_mechanism"), "E": iin("create:electron_tube"), "L": iin("lcd_panel"), "B": iin("minecraft:stone_button")}
    RECIPES["crafting/" + _name] = {"type": "minecraft:crafting_shaped", "category": "redstone", "pattern": _pattern,
                                    "key": {k: v for k, v in _key.items() if any(k in row for row in _pattern)}, "result": {"id": P + _name, "count": _count}}
RECIPES["crafting/fire_monitor"] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" PN", " V ", "SES"], "key": {"P": iin("create:fluid_pipe"), "N": iin("minecraft:hopper"), "V": iin("create:fluid_valve"), "S": iin("tfmg:steel_ingot"), "E": iin("create:electron_tube")}, "result": {"id": P + "fire_monitor", "count": 1}}
RECIPES["crafting/fire_extinguisher"] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" L", "SR", "S "], "key": {"L": iin("minecraft:lever"), "S": iin("tfmg:steel_ingot"), "R": iin("minecraft:red_dye")}, "result": {"id": P + "fire_extinguisher", "count": 1}}
_shaped("feeder_breaker", ["WVW", "PEP", "SSS"], {"W": iin("powergrid:wire"), "V": iin("minecraft:lever"), "E": iin("create:electron_tube")}, 1, "redstone")
for _n, _d in (("duct_terminal", "power_duct"), ("tray_terminal", "cable_tray")):
    _shaped(_n, ["I I", "PDP"], {"I": iin("tfmg:glass_insulator_segment"), "D": iin(_d)}, 1, "redstone")
    RECIPES["crafting/" + _n] = {"neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "powergrid"}], **RECIPES["crafting/" + _n]}
RECIPES["crafting/feeder_breaker"] = {"neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "powergrid"}], **RECIPES["crafting/feeder_breaker"]}
for _r in ("mixing/fire_foam", "crafting/fire_monitor", "crafting/fire_extinguisher"): RECIPES[_r] = {"neoforge:conditions": [{"type": "tfmgpetro:fires_on"}], **RECIPES[_r]}
RECIPES["crafting/control_valve"] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" M ", "PVP"], "key": {"P": iin("create:fluid_pipe"), "V": iin("create:fluid_valve"), "M": iin("create:electron_tube")}, "result": {"id": P + "control_valve", "count": 1}}
RECIPES["crafting/manifold"] = {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" P ", "PHP", " P "], "key": {"P": iin("create:fluid_pipe"), "H": iin("tfmg:heavy_plate")}, "result": {"id": P + "manifold", "count": 1}}
for _b, _pat in (("pipe_bridge", ["SSS", " S ", "SSS"]),):
    RECIPES["crafting/" + _b] = {"type": "minecraft:crafting_shaped", "category": "building", "pattern": _pat, "key": {"S": iin("tfmg:steel_ingot")}, "result": {"id": P + _b, "count": 16}}
RECIPES["crafting/sorting_valve"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" F ", "LVL", " P "],
    "key": {"P": iin("tfmg:heavy_plate"), "L": iin("pipeline"), "V": iin("create:fluid_valve"), "F": iin("create:brass_ingot")}, "result": {"id": P + "sorting_valve", "count": 1}}
RECIPES["crafting/pipeline_tap"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" P ", "LVP", " P "],
    "key": {"P": iin("tfmg:heavy_plate"), "L": iin("pipeline"), "V": iin("create:fluid_valve")}, "result": {"id": P + "pipeline_tap", "count": 1}}
RECIPES["crafting/pipeline"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["SSS", "   ", "SSS"],
    "key": {"S": iin("tfmg:steel_ingot")}, "result": {"id": P + "pipeline", "count": 32}}
RECIPES["crafting/pipeline_terminal"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": [" M ", "LTL", "PPP"],
    "key": {"P": iin("tfmg:heavy_plate"), "M": iin("create:fluid_valve"), "L": iin("pipeline"), "T": iin("tfmg:steel_fluid_tank")},
    "result": {"id": P + "pipeline_terminal", "count": 1}}
RECIPES["crafting/flare_stack"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["P", "P", "P"],
    "key": {"P": iin("tfmg:heavy_plate")}, "result": {"id": P + "flare_stack", "count": 6}}
RECIPES["crafting/flare_base"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["PVP", "ISI", "PIP"],
    "key": {"P": iin("tfmg:heavy_plate"), "V": iin("create:fluid_valve"), "I": iin("create:fluid_pipe"), "S": iin("flare_stack")}, "result": {"id": P + "flare_base", "count": 1}}
RECIPES["crafting/flare_hull"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["PSP", "PSP", "PSP"],
    "key": {"P": iin("tfmg:heavy_plate"), "S": iin("flare_stack")}, "result": {"id": P + "flare_hull", "count": 6}}
RECIPES["crafting/flare_cap"] = {
    "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["FBF", "PMP", "PPP"],
    "key": {"F": iin("tfmg:flarestack"), "B": {"item": "create:blaze_burner"}, "P": iin("tfmg:heavy_plate"), "M": iin("tfmg:steel_mechanism")},
    "result": {"id": P + "flare_cap", "count": 1}}

# ---------------------------------------------------------------------------------------------------------------------
# Advancements: id, parent, icon, title, description, item that earns it
# ---------------------------------------------------------------------------------------------------------------------
ADVANCEMENTS = [
    ("root", None, "light_charge_gas_bucket", "Petrochemical Works", "Get your hands on some crude oil", "tfmg:crude_oil_bucket"),
    ("gas", "root", "associated_gas_bucket", "More Than Oil", "Stabilize crude in a vat and catch the gas that comes off", "associated_gas_bucket"),
    ("scanner", "root", "seismic_scanner", "Down to Earth", "Build a seismic scanner and see what is under you", "seismic_scanner"),
    ("rig", "scanner", "drill_head", "Drill, Baby", "Build a drill head for a drill string", "drill_head"),
    ("raw_gas", "rig", "raw_gas_bucket", "Struck Gas", "Get raw gas out of the ground", "raw_gas_bucket"),
    ("natural_gas", "raw_gas", "natural_gas_bucket", "Pipeline Quality", "Clean and dry raw gas", "natural_gas_bucket"),
    ("lng", "natural_gas", "lng_bucket", "Minus One Hundred and Sixty-Two", "Turn methane into liquid", "lng_bucket"),
    ("frack", "rig", "frac_pump", "Under Pressure, Too", "Build a pump head for a frac skid", "frac_pump"),
    ("steam", "gas", "steam_bucket", "Under Pressure", "Boil water into steam. It cracks, reforms and runs turbines", "steam_bucket"),
    ("cracking", "steam", "heavy_charge_gas_bucket", "Cracked It", "Crack a feed with steam in a fireproof vat into charge gas",
     ["light_charge_gas_bucket", "heavy_charge_gas_bucket"]),
    ("charge_gas", "cracking", "c2_cut_bucket", "First Cut", "Split charge gas in a tall tower. The ethylene still has ethane in it", "c2_cut_bucket"),
    ("ethylene", "charge_gas", "tfmg:ethylene_bucket", "Fifteen Degrees Apart", "Build a C2 splitter, 28 blocks tall, for pure ethylene", "tfmg:ethylene_bucket"),
    ("propylene", "charge_gas", "tfmg:propylene_bucket", "Tallest Thing Around", "Build a C3 splitter, as tall as a tower can be, for pure propylene", "tfmg:propylene_bucket"),
    ("syngas", "hydrogen", "syngas_bucket", "Synthesis", "Reform methane or gasify coke into syngas", "syngas_bucket"),
    ("rubber", "ethylene", "tfmg:rubber_sheet", "Synthetic", "Make styrene, the start of rubber and plastic without a tree in sight", "styrene_bucket"),
    ("hydrogen", "gas", "tfmg:hydrogen_bucket", "Lightweight", "Make hydrogen from tail gas, syngas or water", "tfmg:hydrogen_bucket"),
    ("ammonia", "hydrogen", "ammonia_bucket", "Bread From Air", "Press nitrogen and hydrogen into ammonia", "ammonia_bucket"),
    ("vacuum", "gas", "vacuum_gas_oil_bucket", "Bottom of the Barrel", "Split heavy oil under vacuum", "vacuum_gas_oil_bucket"),
    ("diesel", "hydrogen", "ultra_low_sulfur_diesel_bucket", "Terrible Stuff", "Make ultra-low sulfur diesel anyway", "ultra_low_sulfur_diesel_bucket"),
    ("premium", "hydrogen", "premium_gasoline_bucket", "Fill It With Premium", "Blend reformate into gasoline", "premium_gasoline_bucket"),
    ("jet_fuel", "diesel", "jet_fuel_bucket", "Cleared for Takeoff", "Make jet fuel, the best thing in the refinery", "jet_fuel_bucket"),
    ("tank", "root", "large_steel_tank", "Tank Farm", "Build a large steel tank", "large_steel_tank"),
    ("flare", "tank", "flare_cap", "Visible From Space", "Build a flare cap and light up the sky", "flare_cap"),
    ("pipeline", "tank", "pipeline_terminal", "Over the Hills", "Build a pipeline terminal and send oil across the map", "pipeline_terminal"),
    ("motor", "pipeline", "large_motor", "Plugged In", "Build an electric motor to drive your pumps", ["small_motor", "medium_motor", "large_motor"]),
    ("sorting", "pipeline", "sorting_valve", "One Pipe, Many Things", "Build a sorting valve and send different fluids down the same line", "sorting_valve"),
    ("bridge", "pipeline", "pipe_bridge", "Over Troubled Water", "Build a bridge for your pipeline", "pipe_bridge"),
    ("control_room", "tank", "control_computer", "Nobody Touch Anything", "Build a control computer and run the plant from a chair", "control_computer"),
    ("night_shift", "control_room", "light_post", "Night Shift", "Light up the plant. Nothing spawns on your watch", ["light_post", "solar_light_post"]),
    ("battery", "control_room", "battery_cabinet", "Rainy Day Fund", "Put some power aside in a battery cabinet", "battery_cabinet"),
    ("pylon", "battery", "power_pylon", "High Voltage", "Put up a power pylon and send power across the map", "power_pylon"),
    ("exchanger", "cracking", "heat_exchanger", "Waste Not", "Build a heat exchanger and get your steam for nothing", "heat_exchanger"),
    ("farmer", "ammonia", "fertilizer", "Feed the World", "Make fertilizer from ammonia", "fertilizer"),
    ("road", "vacuum", "road", "Road to Nowhere", "Lay some road made from the bottom of the barrel", "road"),
    ("plastic", "ethylene", "red_plastic", "Life in Plastic", "Dye some plastic", ["%s_plastic" % c for c in ("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black")]),
    ("tablet", "control_room", "control_tablet", "Working From Home", "Take the control room with you", "control_tablet"),
    ("gauge", "tank", "tank_level_gauge", "On the Level", "Get a gauge for your tank", "tank_level_gauge"),
]

# Fill / empty buckets of our fluids with Create spouts and item drains is automatic (fluid item capability).

# ---------------------------------------------------------------------------------------------------------------------
# TFMG's naphtha -> ethylene + propylene shortcut, copied verbatim with our config condition added. Shipped at the
# same path as TFMG's file; our mod loads after TFMG, so this copy wins.
# ---------------------------------------------------------------------------------------------------------------------
NAPHTHA_OVERRIDE = {
    "neoforge:conditions": [{"type": "tfmgpetro:naphtha_shortcut_enabled"}],
    "type": "tfmg:vat",
    "heat_level": 2,
    "ingredients": [{"type": "neoforge:tag", "amount": 500, "tag": "c:naphtha"}],
    "machines": ["tfmg:mixer"],
    "min_size": 1,
    "processing_time": 20,
    "results": [{"amount": 250, "id": "tfmg:ethylene"}, {"amount": 250, "id": "tfmg:propylene"}],
}
