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
    # liquids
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
]

# Gas items are TFMG's own gas tank with this colour as its band (TFMG's tanks differ only in that band too).
TANK_BANDS = {
    "methane": 0x3F86C8, "ethane": 0x4FA85A, "associated_gas": 0x9A8240, "tail_gas": 0x5C6670,
    "steam": 0xB9D6E6, "light_charge_gas": 0xE08A3C, "heavy_charge_gas": 0x8A4A22, "butadiene": 0xC8C03A,
    "hydrogen_sulfide": 0xE6D81E, "nitrogen": 0x3A4FC0, "oxygen": 0x35C4E8, "ammonia": 0x2FA79A,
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
    "tfmg:flammable": ["methane", "ethane", "associated_gas", "tail_gas", "light_charge_gas", "heavy_charge_gas",
                       "butadiene", "hydrogen_sulfide", "ammonia", "stabilized_crude", "pyrolysis_gasoline",
                       "pyrolysis_fuel_oil", "vacuum_gas_oil", "reformate", "benzene", "toluene", "xylene",
                       "styrene", "methanol", "ultra_low_sulfur_diesel", "jet_fuel", "premium_gasoline"],
    "c:fuel": ["methane", "ethane", "associated_gas", "tail_gas", "methanol", "ultra_low_sulfur_diesel",
                  "jet_fuel", "premium_gasoline", "reformate"],
    # Tail gas back into the fireboxes that heat the cracking vats closes the loop.
    "tfmg:firebox_fuel": ["methane", "ethane", "associated_gas", "tail_gas", "methanol", "ultra_low_sulfur_diesel",
                          "jet_fuel"],
    "tfmg:blast_stove_fuel": ["methane", "tail_gas", "associated_gas"],
}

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
    "methane":                 (4000, False),
    "associated_gas":          (4000, False),
    "methanol":                (4000, False),
    "tail_gas":                (3000, False),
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

def tower(path, fluid_in, amount, outs, time):
    assert 1 <= len(outs) <= 6, path
    assert sum(a for _, a in outs) == amount, f"{path}: tower recipes conserve volume"
    RECIPES["distillation/" + path] = {
        "type": "tfmg:distillation",
        "ingredients": [fin(fluid_in, amount)],
        "processing_time": time,
        "results": [fout(*o) for o in outs],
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
    heat=1, machines=["tfmg:centrifuge"], time=100)

tower("associated_gas", "associated_gas", 200,
      [("methane", 110), ("ethane", 50), ("tfmg:propane", 25), ("tfmg:butane", 15)], 400)
tower("associated_gas_short", "associated_gas", 200,
      [("methane", 115), ("ethane", 55), ("tfmg:lpg", 30)], 300)
tower("lpg", "#c:lpg", 200, [("tfmg:propane", 120), ("tfmg:butane", 80)], 300)

# Stabilized crude in the tower: like TFMG's crude recipes but with the LPG already taken out (slightly better yields).
tower("stabilized_crude", "stabilized_crude", 300,
      [("tfmg:heavy_oil", 115), ("tfmg:diesel", 65), ("tfmg:kerosene", 35), ("tfmg:naphtha", 20),
       ("tfmg:gasoline", 65)], 1000)
tower("stabilized_crude_light", "stabilized_crude", 200,
      [("tfmg:heavy_oil", 145), ("tfmg:diesel", 50), ("tfmg:gasoline", 5)], 600)

# ---------------------------------------------------------------------------------------------------------------------
# 2. Steam and hydrogen
# ---------------------------------------------------------------------------------------------------------------------
# 20 mB/t of steam = one boiler level when piped into a Create boiler (see SteamBoiler.java), so one vat on one
# burner feeds one level: the same as heating a boiler directly, no free energy.
# Water appears as an input ONLY here and in electrolysis (unheated), so no other heated recipe can be a superset.
vat("steam", fluids_in=[(WATER, 250)], fluids_out=[("steam", 500)], heat=1, time=25)

# CH4 + 2 H2O -> CO2 + 4 H2 on nickel.
vat("steam_methane_reforming", fluids_in=[("methane", 250), ("steam", 500)],
    fluids_out=[("tfmg:hydrogen", 750), ("tfmg:carbon_dioxide", 250)],
    catalyst=NICKEL, heat=2, machines=["tfmg:mixer"], time=100)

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
# 4. Charge gas fractionation in the stock TFMG distillation tower. Ethane goes back to the cracker; tail gas goes
#    to PSA or straight into the fireboxes. 4-output versions for smaller towers lose the ethane and C4 cuts.
# ---------------------------------------------------------------------------------------------------------------------
tower("light_charge_gas", "light_charge_gas", 300,
      [("tail_gas", 45), ("tfmg:ethylene", 150), ("ethane", 75), ("tfmg:propylene", 18), ("butadiene", 6),
       ("pyrolysis_gasoline", 6)], 600)
tower("light_charge_gas_short", "light_charge_gas", 300,
      [("tail_gas", 55), ("tfmg:ethylene", 160), ("ethane", 75), ("tfmg:propylene", 10)], 500)
tower("heavy_charge_gas", "heavy_charge_gas", 300,
      [("tail_gas", 45), ("tfmg:ethylene", 90), ("ethane", 15), ("tfmg:propylene", 54), ("butadiene", 30),
       ("pyrolysis_gasoline", 66)], 600)
tower("heavy_charge_gas_short", "heavy_charge_gas", 300,
      [("tail_gas", 50), ("tfmg:ethylene", 100), ("tfmg:propylene", 60), ("pyrolysis_gasoline", 90)], 500)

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
    fluids_out=[("vacuum_gas_oil", 600), ("vacuum_residue", 400)], heat=2, pressure=-1, time=200)

vat("hydrocracking_vgo", fluids_in=[("vacuum_gas_oil", 500), ("tfmg:hydrogen", 150)],
    fluids_out=[("tfmg:diesel", 200), ("tfmg:kerosene", 150), ("tfmg:naphtha", 100), ("tfmg:lpg", 50)],
    catalyst=LAPIS, heat=2, pressure=2, time=120, vat_types=STEEL_VAT)
vat("hydrocracking_heavy_oil", fluids_in=[("#c:heavy_oil", 500), ("tfmg:hydrogen", 200)],
    fluids_out=[("tfmg:diesel", 175), ("tfmg:kerosene", 125), ("tfmg:naphtha", 100), ("tfmg:lpg", 50)],
    catalyst=LAPIS, heat=2, pressure=2, time=140, vat_types=STEEL_VAT)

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
      [("benzene", 60), ("toluene", 100), ("xylene", 100), ("tfmg:gasoline", 140)], 600)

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
    heat=-2, pressure=1, machines=["tfmg:freezer", "tfmg:freezer"], time=100)

vat("haber_bosch", fluids_in=[("nitrogen", 250), ("tfmg:hydrogen", 750)], fluids_out=[("ammonia", 500)],
    catalyst=IRON, heat=2, pressure=2, time=100, vat_types=STEEL_VAT)

# Ostwald: ammonia burnt on a noble-metal gauze, absorbed in steam/water.
vat("ostwald_process", fluids_in=[("ammonia", 250), ("oxygen", 500), ("steam", 250)],
    fluids_out=[("nitric_acid", 250)], catalyst=GOLD, heat=2, time=100, vat_types=ACID_VAT)

vat("ammonium_nitrate", fluids_in=[("nitric_acid", 250), ("ammonia", 250)], items_out=[("tfmg:nitrate_dust", 3)],
    machines=["tfmg:mixer"], time=60, vat_types=ACID_VAT)

# ---------------------------------------------------------------------------------------------------------------------
# 10. Methanol: CO2 + 3 H2 -> CH3OH + H2O on copper. Uses up the CO2 every other unit makes.
# ---------------------------------------------------------------------------------------------------------------------
vat("methanol_synthesis", fluids_in=[("#c:carbon_dioxide", 250), ("tfmg:hydrogen", 750)],
    fluids_out=[("methanol", 250), (WATER, 250)], catalyst=COPPER, heat=2, pressure=2, time=100,
    vat_types=STEEL_VAT)

# ---------------------------------------------------------------------------------------------------------------------
# 11. Monomers, plastics, rubber, coolant
# ---------------------------------------------------------------------------------------------------------------------
# Ethylbenzene + dehydrogenation in one step. No mixer: with one, TFMG's ethylene polymerization could run here.
vat("styrene", fluids_in=[("benzene", 250), ("#c:ethylene", 250)],
    fluids_out=[("styrene", 250), ("tfmg:hydrogen", 250)], catalyst=IRON, heat=2, time=100)

# SBR: heat 1 exactly; polystyrene below needs heat 2, so an SBR vat at heat 1 never polymerizes its styrene.
vat("styrene_butadiene_rubber", fluids_in=[("butadiene", 300), ("styrene", 100)],
    items_in=["carbon_black"], items_out=[("tfmg:rubber_sheet", 4)], heat=1, machines=["tfmg:mixer"], time=80)

vat("polystyrene", fluids_in=[("styrene", 250)], fluids_out=[("tfmg:molten_plastic", 250)],
    heat=2, machines=["tfmg:mixer"], time=30)

vat("pet_plastic", fluids_in=[("xylene", 250), ("ethylene_glycol", 250), ("oxygen", 250)],
    fluids_out=[("tfmg:molten_plastic", 500)], heat=2, machines=["tfmg:mixer"], time=60)

# Ethylene oxide + hydration in one step. No mixer, for the same reason as styrene.
vat("ethylene_glycol", fluids_in=[("#c:ethylene", 250), ("oxygen", 125), ("steam", 250)],
    fluids_out=[("ethylene_glycol", 250)], heat=1, time=80)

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
