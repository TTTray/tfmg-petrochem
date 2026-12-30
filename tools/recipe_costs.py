"""What each block of the mod really costs, down to ingots.  python3 tools/recipe_costs.py"""
import sys
from collections import Counter
from fractions import Fraction as F
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
import content as C  # noqa: E402

# TFMG 1.3.3a and Create 6: what the parts cost. Zinc, lead and nickel are counted as "other metal".
PARTS = {
    "minecraft:iron_trapdoor": {"iron": 4}, "minecraft:furnace": {"cobblestone": 8}, "create:iron_sheet": {"iron": 1}, "create:brass_sheet": {"brass": 1}, "minecraft:flint_and_steel": {"iron": 1, "flint": 1}, "create:copper_sheet": {"copper": 1}, "create:brass_nugget": {"brass": F(1, 9)},
    "create:whisk": {"iron": 2}, "create:portable_fluid_interface": {"copper": 7, "iron": 1, "wood": 1}, "create:copper_casing": {"copper": 1, "wood": 1},
    "create:turntable": {"wood": 2}, "create:mechanical_drill": {"iron": F(4, 3), "wood": 1}, "minecraft:diamond": {"diamond": 1}, "minecraft:wool": {"wool": 1}, "minecraft:iron_bars": {"iron": F(3, 8)}, "minecraft:charcoal": {"charcoal": 1},
    "tfmg:glass_insulator_segment": {"glass": 1, "steel": F(1, 9), "copper": F(1, 9)}, "tfmg:steel_truss": {"steel": F(7, 36)}, "tfmg:aluminum_wire": {"aluminum": F(1, 2)},
    "tfmg:heavy_plate": {"steel": 1}, "tfmg:steel_ingot": {"steel": 1}, "create:shaft": {"iron": F(1, 9)}, "create:cogwheel": {"iron": F(1, 9), "wood": 1},
    "tfmg:screw": {"steel": F(1, 4)}, "tfmg:steel_fluid_tank": {"steel": 1, "wood": 4}, "tfmg:steel_ladder": {"steel": F(1, 3)},
    "tfmg:steel_mechanism": {"steel": 3, "nickel": 2, "lead": 2, "wood": 2, "STEEL MECHANISM": 1}, "tfmg:steel_mechanical_pump": {"steel": 1, "wood": 1},
    "create:mechanical_pump": {"copper": 1, "wood": 1}, "tfmg:electromagnetic_coil": {"steel": F(3, 4), "nickel": F(1, 2), "copper": 2, "COIL": 1},
    "minecraft:hopper": {"iron": 5, "wood": 8}, "minecraft:red_dye": {"dye": 1}, "minecraft:redstone": {"redstone": 1}, "minecraft:redstone_torch": {"redstone": 1}, "minecraft:glass_pane": {"glass": F(3, 8)}, "minecraft:redstone_lamp": {"redstone": 4, "glowstone": 1},
    "minecraft:glowstone": {"glowstone": 1}, "minecraft:daylight_detector": {"quartz": 3, "glass": 3, "wood": 2}, "tfmg:accumulator": {"lead": 13, "aluminum": 1, "copper": 1, "ACCUMULATOR": 1},
    "powergrid:wire": {"copper": F(1, 4)}, "minecraft:copper_block": {"copper": 9}, "minecraft:copper_ingot": {"copper": 1}, "minecraft:lever": {"wood": 1}, "create:electron_tube": {"iron": 1, "quartz": 1, "redstone": 8}, "minecraft:note_block": {"wood": 8, "redstone": 1},
    "create:andesite_alloy": {"iron": F(2, 9), "andesite": 2}, "create:metal_girder": {"iron": F(11, 24), "andesite": F(3, 4)}, "minecraft:glowstone": {"glowstone": 1}, "minecraft:stone_button": {}, "minecraft:paper": {}, "tfmg:fireproof_bricks": {"brick": 4}, "create:propeller": {"iron": 5}, "create:brass_casing": {"brass": 1, "wood": 1}, "create:fluid_valve": {"iron": 2, "copper": 1}, "create:fluid_pipe": {"copper": 1},
    "create:brass_ingot": {"brass": 1}, "minecraft:gold_ingot": {"gold": 1}, "minecraft:ender_pearl": {"ender pearl": 1}, "minecraft:glowstone_dust": {"glowstone": F(1, 4)}, "tfmg:asphalt": {"asphalt": 1}, "minecraft:yellow_dye": {"dye": 1}, "minecraft:black_dye": {"dye": 1},
    "tfmgpetro:plastic": {"plastic": 1}, "tfmg:plastic_block": {"plastic": 1}, **{f"c:dyes/{c}": {"dye": 1} for c in C.DYES}, **{f"tfmgpetro:{c}_plastic": {"plastic": 1} for c in C.DYES}, "tfmg:flarestack": {"steel": 2, "iron": 3}, "create:blaze_burner": {"BLAZE": 1, "iron": 4},
}


# Tags that take the parts of more than one mod, counted as TFMG's.
EITHER = {"tfmgpetro:coils": "tfmg:electromagnetic_coil", "tfmgpetro:battery_cells": "tfmg:accumulator", "tfmgpetro:line_wires": "tfmg:aluminum_wire"}


def cost(item, depth=0):
    if item in PARTS:
        return Counter(PARTS[item])
    r = C.RECIPES["crafting/" + item.split(":")[1]]
    n = r["result"]["count"]
    total = Counter()
    things = [r["key"][c] for row in r["pattern"] for c in row if c != " "] if "pattern" in r else r["ingredients"]
    for i in things:
        for k, v in cost(i["item"] if "item" in i else EITHER.get(i["tag"], i["tag"])).items():
            total[k] += F(v) / n
    return total


if __name__ == "__main__":
    for k, r in C.RECIPES.items():
        if not k.startswith("crafting/") or not r["result"]["id"].startswith(C.P) or "_ladder" in k or "plastic" in k:
            continue
        c = cost(r["result"]["id"])
        print(f"{r['result']['id'].split(':')[1]:20} x{r['result']['count']:<3}", ", ".join(f"{float(v):.2g} {n}" for n, v in sorted(c.items(), key=lambda q: -q[1])))
