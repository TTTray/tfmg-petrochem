"""
Builds the wiki: docs/wiki/*.md (links work on GitHub) and docs/wiki/index.html, one file with everything in it.
  python3 tools/gen_wiki.py
Pages in docs/wiki/pages are written by hand. The others are cut from tools/wiki_source.md, tools/content.py and Config.java, so they
cannot say something else than the mod does.
"""
import base64
import html
import json
import re
import sys
from pathlib import Path

import markdown

sys.path.insert(0, str(Path(__file__).parent))
import content as C  # noqa: E402
import recipe_costs  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
WIKI = ROOT / "docs/wiki"
README = (ROOT / "tools/wiki_source.md").read_text()
VERSION = re.search(r"mod_version=(\S+)", (ROOT / "gradle.properties").read_text()).group(1)
LANG = json.loads((ROOT / "src/main/resources/assets/tfmgpetro/lang/en_us.json").read_text())


def section(title, level=2):
    """A section of the README without its heading."""
    m = re.search(rf"^{'#' * level} {re.escape(title)}\n(.*?)(?=^#{{1,{level}}} |\Z)", README, re.S | re.M)
    if not m:
        raise SystemExit("wiki_source.md has no section " + title)
    return m.group(1).strip()


def pic(name, alt):
    if not (WIKI / "img" / f"{name}.webp").exists():
        raise SystemExit("no picture " + name)
    return f"![{alt}](img/{name}.webp)\n"


NAMES = {"#tfmgpetro:line_wires": "Aluminum or Copper Wire", "#tfmgpetro:coils": "Coil of TFMG or Power Grid", "#tfmgpetro:battery_cells": "Accumulator or Power Grid Battery", "create:shaft": "Shaft", "tfmg:screw": "Screw"}


def name(item):
    if item in NAMES:
        return NAMES[item]
    ns, path = item.lstrip("#").split(":")
    return LANG.get(f"block.{ns}.{path}") or LANG.get(f"item.{ns}.{path}") or path.replace("_", " ").replace("/", " ").title()


GROUPS = [
    ("Oil and gas wells", ["seismic_scanner", "drill_head", "drill_stem", "rotary_table", "wellhead", "frac_pump", "frac_interface", "water_treatment"]),
    ("Gas plant and LNG", ["gas_separator", "packing", "drying_packing", "turboexpander", "cold_box", "lng_vaporizer"]),
    ("Big units", ["tower_base", "tower_shell", "tower_hatch", "tower_outlet", "tower_tray", "tower_head", "spray_ring", "compressor", "drum", "industrial_fan", "burner", "control_panel", "tube_bundle", "cabin_furnace", "big_cabin_furnace", "cooling_tower", "chiller", "chiller_train", "heat_exchanger", "water_main", "steel_main"]),
    ("Tanks", ["large_steel_tank", "tank_level_gauge", "dyeable_steel_ladder", "steel_catwalk"]),
    ("Flares", ["flare_cap", "flare_base", "flare_stack", "flare_hull"]),
    ("Pumps and motors", ["utility_pump", "feed_pump", "big_pump", "large_pump", "small_motor", "medium_motor", "large_motor", "extra_large_motor", "high_voltage_kit"]),
    ("Pipelines", ["pipeline", "pipeline_terminal", "pipeline_tap", "sorting_valve", "pipe_bridge"]),
    ("Valves and instruments", ["control_valve", "metering_pump", "manifold", "flow_meter", "pressure_gauge", "pipe_label", "alarm_lamp"]),
    ("Control system", ["control_computer", "lcd_panel", "control_desk", "control_box", "control_tablet", "siren"]),
    ("Selling", ["metering_valve"]),
    ("Firefighting", ["fire_monitor", "fire_extinguisher"]),
    ("Roads, plastic and dressing", ["road", "road_slab", "caged_ladder", "catwalk_stairs", "pipe_rack", "safety_sign", "bulkhead_light", "striped_steel"]),
    ("Plant power", ["generator", "small_generator", "unit_transformer", "big_transformer", "line_transformer", "switchgear", "motor_cabinet", "high_pole", "service_pole", "pole_lamp", "power_duct", "cable_tray", "duct_terminal", "tray_terminal", "stator", "rotor", "transformer_core", "radiator", "bushings"]),
    ("Light and power", ["light_post", "solar_light_post", "battery_cabinet", "breaker_panel", "power_pylon", "power_cable", "feeder_breaker", "electrolyzer"]),
]


def crafting():
    out = ["# Crafting\n", "Every block of the mod, in a normal crafting table. **Cost** is what one block takes, counted back to raw metal, "
           "so you can plan ahead. Parts marked **\\*** need a small production line of their own; see [the harder parts](Getting-started).\n"]
    seen = set()
    for title, items in GROUPS:
        out.append(f"## {title}\n")
        for i in items:
            seen.add(i)
            r = C.RECIPES["crafting/" + i]
            n = r["result"]["count"]
            out.append(f"### {name(C.P + i)}" + (f" (makes {n})" if n > 1 else "") + "\n")
            if "pattern" in r:
                hard = {"tfmg:steel_mechanism", "tfmg:electromagnetic_coil", "tfmg:accumulator"}
                cell = lambda c: " " if c == " " else (lambda q: name(q) + (" \\*" if q in hard else ""))(r["key"][c].get("item") or "#" + r["key"][c]["tag"])
                big = "mechanical" in r["type"]; w = len(r["pattern"][0]) if big else 3
                if big: out.append(f"In {sum(c != ' ' for row in r['pattern'] for c in row)} Mechanical Crafters:\n")
                rows = [[cell(c) for c in row.ljust(w)] for row in r["pattern"]]
                out.append("| " * w + "|\n" + "|---" * w + "|\n" + "\n".join("| " + " | ".join(row) + " |" for row in rows) + "\n")
            else:
                out.append("Shapeless: " + ", ".join(name(q["item"]) for q in r["ingredients"]) + ".\n")
            c = {k: float(v) for k, v in recipe_costs.cost(C.P + i).items() if not k.isupper()}
            out.append("Cost: " + ", ".join(f"{v:.2g} {k}" for k, v in sorted(c.items(), key=lambda q: -q[1]) if v >= .1) + "\n")
    ours = {r["result"]["id"].split(":")[1] for k, r in C.RECIPES.items() if k.startswith("crafting/") and r["result"]["id"].startswith(C.P)}
    ours = {i for i in ours if "_plastic" not in i}  # sixteen times the same, described on their own page
    if ours - seen:
        raise SystemExit(f"not on the crafting page: {ours - seen}")
    return "\n".join(out)


def settings():
    """Every setting with its default and comment, read from Config.java."""
    src = (ROOT / "src/main/java/dev/trey/tfmgpetro/Config.java").read_text()
    text = lambda s: " ".join(re.findall(r'"((?:[^"\\]|\\.)*)"', s))
    out, path, table = [], [], []
    token = re.compile(r'\.?push\("(\w+)"\)|\.pop\((\d?)\)|\.comment\(((?:\s*"(?:[^"\\]|\\.)*"\s*[,+]?)+)\)|\.define(?:InRange|Enum)?\("(\w+)",\s*([^,)]+)')
    comment = ""
    for m in token.finditer(src):
        if m[1]:
            path.append(m[1]); comment = ""
        elif m[0].startswith(".pop("):
            del path[-int(m[2] or 1):]
        elif m[3]:
            comment = text(m[3])
        else:
            table.append((".".join(path), m[4], m[5].strip().replace("TankFires.", "").replace("_", "" if m[5].strip()[0] != '"' else "_"), comment)); comment = ""
    # these three are named in a loop
    for i, (k, su) in enumerate((("small", 16), ("medium", 160), ("large", 384))):
        table.insert(next(n for n, t in enumerate(table) if t[0] == "motors") + i, ("motors", k + "SuPerRpm", str(su), "Stress capacity in SU per RPM."))
    if len(table) != len(re.findall(r'\.define(?:InRange|Enum)?\("', src)) + 3 or path:
        raise SystemExit(f"{len(table)} settings read, path left over {path}")
    last = None
    for p, key, default, why in table:
        if "holesByDefault" in default: default = "64"
        if p != last:
            out.append(f"\n### {'[' + p + ']' if p else 'General'}\n\n| Setting | Default | |\n|---|---|---|")
            last = p
        out.append(f"| `{key}` | {default} | {why} |")
    return "\n".join(out), len(table)


def servers():
    table, n = settings()
    return f"""# Servers and config

The settings are in `config/tfmgpetro-common.toml`. What only you see, such as simpler flames for a weak PC, is in `config/tfmgpetro-client.toml` and in the
game under Mods > TFMG: Petrochemical Works > Config.

**Server and players need the same version of the mod.**

## What it costs

- A large tank is one block with data, however big it is. The rest are plain blocks.
- A pipeline is a few numbers saved with the world. A 3,000 block line takes about 4 microseconds per second.
- A whole refinery (4 pipelines, 12 tanks, 12 motors, 20 meters, lights and a big flare) adds about 0.2 to 0.35 ms to a server tick of 50 ms, and about
  0.13 ms to a frame on a fast graphics card.
- With a shader pack, or with Flywheel switched off, glass pumps cost more, because the processor draws them.
- Flares are drawn by the players' own computers. The server only counts the fuel.
- Chunk loading is limited: 8 pipelines and 16 light posts per dimension by default. Both can be switched off.

## Commands

For operators, about the [control system](Control-system):

| Command | Does |
|---|---|
| `/tfmgpetro dcs list` | Lists every plant and its code |
| `/tfmgpetro dcs export <code>` | Writes its program to `<world>/tfmgpetro/dcs/<code>.txt` |
| `/tfmgpetro dcs import <code>` | Reads it back in. A file with a mistake changes nothing. |
| `/tfmgpetro dcs reload` | Reads all of them |

## Every setting

The spacing of each tall tower is under `[towers.pipesBetweenOutputs]`, one line per fluid.
{table}
"""


def refining():
    chain = section("The chain")
    fuels = chain.index("### Fuels")
    body = chain[:fuels].replace("\n#### ", "\n### ").replace("\n### ", "\n## ")
    body = "## " + body[4:] if body.startswith("### ") else body
    return ("# Refining in TFMG's vats and tower\n\n**This is the small way.** The big units do the same jobs by the hundred mB: see [Build the refinery](Getting-started) and [Big units](Big-units).\n\nAll amounts are in mB for one round. A vat runs a recipe as soon as heat, pressure, machines and catalyst fit. Extra ones do no harm, except the mixer "
            "where it says so.\n\n" + pic("towers", "Tall splitter towers") + "\n## How the vat rules work\n\n" + section("How the vat rules work") + "\n\n" + body), chain[fuels + len("### Fuels"):].strip()


def pages():
    ref, fuels = refining()
    hand = lambda f: (WIKI / "pages" / f"{f}.md").read_text()
    pumps = section("Pumps").split("Config: ")[0].strip()
    rows = [
        ("Start", "Home", "Overview", hand("Home")),
        ("Start", "Getting-started", "Build the refinery", hand("Getting-started")),
        ("Start", "Flow-charts", "Flow charts", hand("Flow-charts")),
        ("Start", "Crafting", "Crafting", crafting()),
        ("Start", "Troubleshooting", "Troubleshooting", hand("Troubleshooting")),
        ("Refinery", "Refining", "Refining", ref + "\n\n## How many vats?\n\n" + section("How many vats?")),
        ("Refinery", "Big-units", "Big units", "# Big units\n\n" + pic("tower_steps", "A tower from the base to the pipes") + "\n" + pic("tower_door", "Two hatches make a door, bolted") + "\n" + pic("tower_spill", "Opened at work: it pours out and stops") + "\n" + pic("tower_inside", "Inside: trays, rungs and windows") + "\n" + pic("tower_pipes", "Outputs on the wall, one for each product") + "\n" + pic("units", "3, 4 and 5 blocks wide, the tall one splits propylene") + "\n" + section("Big units") + "\n\n## Pictures\n\n" + pic("tower_ponder", "The Ponder scene, hold W on any piece of a tower")
         + "\n" + pic("unit_towers", "Quench, amine, glycol and distillation tower: only what is inside differs") + "\n" + pic("unit_inside", "Spray rings in a quench tower") + "\n" + pic("unit_foundation", "The foundation of a heat exchanger in Mechanical Crafters, in JEI") + "\n" + pic("unit_build", "Holding a drum: green outlines show its places on a chiller train") + "\n" + pic("unit_build_ponder", "Building a chiller train, from the Ponder scene") + "\n" + pic("unit_ship", "A tower at work on a flying ship") + "\n" + pic("unit_exchanger", "The optional heat exchanger") + "\n" + pic("unit_nozzle", "Small pipes on big flanges get small nozzles") + "\n" + pic("unit_jei", "What a quench tower does, in JEI") + "\n" + pic("unit_furnace", "Cabin furnace with its gas line") + "\n" + pic("unit_train", "Chiller train of three sections") + "\n" + pic("unit_branch", "Ordinary pipes and pumps branch off the main lines to the columns") + "\n" + pic("unit_pipes", "Dyed big pipe, and an ordinary pipe on a steel one") + "\n" + pic("unit_cooling", "Cooling row on a water main")),
        ("Refinery", "Steam", "Steam", "# Steam\n\n" + re.search(r"#### Steam power\n(.*?)(?=^#{1,4} )", README, re.S | re.M)[1].strip()),
        ("Oil and gas", "Wells", "Wells and fracking", "# Oil and gas wells\n\n" + pic("well_rig", "A rig on a ship drills through the bedrock from above") + "\n" + section("Oil and gas wells") + "\n\n## Pictures\n\n" + pic("well_scan", "The map of the Seismic Scanner: orange is oil, blue is gas, striped is shale") + "\n" + pic("well_rig_near", "The rig itself, with a shaft from the motor and mud from the tank") + "\n" + pic("well_frac", "A frac skid on a ship, locked on to a well") + "\n" + pic("well_frac_near", "Pump heads in a row. The Frac Fluid comes from a Basin under a Mechanical Mixer, everything else is ordinary Create")),
        ("Oil and gas", "Gas-plant", "Gas plant and LNG", "# Gas plant and LNG\n\n" + pic("gas_plant", "Separator, amine tower, glycol tower, turboexpander, cold box, a tank for LNG and vaporizer") + "\n" + section("Gas plant and LNG") + "\n\n## Pictures\n\n" + pic("gas_lng", "Cold box and a tank for LNG, from the Ponder scene")),
        ("Refinery", "Fuels", "Fuels", "# Fuels\n\n" + fuels),
        ("Refinery", "Tanks", "Tanks", "# Large steel tanks\n\n" + pic("tank", "A dyed tank with a transmitter") + "\n" + section("Large steel tank") + "\n\n## TFMG's own steel tanks\n\n" + section("TFMG's own steel tanks")),
        ("Refinery", "Flares", "Flares", "# Flares\n\n" + pic("flare_night", "A big flare at full blast, at night, from close up") + "\n" + pic("flare_far", "The same flare beside a whole plant, from 150 blocks away") + "\n" + pic("flare", "A flare by day on a red and white stack") + "\n" + section("The big flare").split("The fire is made of")[0].strip()),
        ("Moving things", "Pumps-and-motors", "Pumps and motors", "# Pumps and motors\n\n## Pumps\n\n" + pic("pumps", "A Utility Pump and a Boiler Feed Pump") + "\n" + pic("large_pump", "The Large Between-Bearings Pump")
         + "\n" + pumps + "\n\n## Electric motors\n\n" + pic("motors", "Small, medium and large motor") + "\n" + section("Electric motors")),
        ("Moving things", "Pipelines", "Pipelines", "# Pipelines\n\n" + pic("pipeline", "A pipeline between two tanks") + "\n" + section("Overland pipeline").replace(" Models are made by `tools/plant_models.py`.", "")
         + "\n\n## Buried pipes and bridges\n\n" + pic("supports", "A pipe on a post of girders and a bridge") + "\n" + section("Buried pipes and bridges")),
        ("Moving things", "Valves-and-instruments", "Valves and instruments", "# Valves and instruments\n\n## Control valve and manifold\n\n" + pic("valves", "A manifold sharing out one fluid") + "\n" + section("Control valve and manifold") + "\n\n## Metering valve\n\n" + pic("meter_batch", "Set the buckets, then every redstone pulse lets that much through") + "\n" + section("Metering valve")
         + "\n\n## Instruments\n\n" + pic("instruments", "Flow meter, pressure gauge and alarm lamp") + "\n" + pic("labels", "Pipe labels on a pipeline and a Create pipe") + "\n" + section("Instruments")),
        ("Moving things", "Selling", "Selling", "# Selling\n\n" + pic("trade", "A metering valve in a pipe") + "\n" + section("Selling") + "\n\n## Pictures\n\n" + pic("trade_meter", "The window of a metering valve, as its owner sees it")),
        ("Moving things", "Roads-and-dressing", "Roads and dressing", "# Fertilizer, roads, plastic and dressing\n\n" + pic("road", "A road with painted lines") + "\n" + section("Fertilizer, roads and plastic") + "\n\n" + pic("plastic", "Colored plastic") + "\n## Plant dressing\n\n" + section("Plant dressing") + "\n\n" + pic("dressing", "Signs, lights, a caged ladder, stairs and a pipe rack")),
        ("Running it", "Control-system", "Control system", "# Control system (DCS)\n\n" + pic("plant", "The plant page") + "\n" + section("Control system (DCS)").split("The pipe is steel with")[0].strip()
         + "\n\n## Big units on the screen\n\n" + pic("dcs_start", "The start page of a new plant") + "\n" + pic("dcs_units", "A cracking plant: furnace, exchanger, quench tower, columns, cooling tower and chiller") + "\n" + pic("dcs_writer", "A program from the button Write it for me, as blocks") + "\n\n## The program window\n\n" + pic("sequences", "Sequences as buttons, with the step they are at") + "\n" + pic("blocks", "The program as blocks") + "\n" + pic("script", "The same program as text")),
        ("Running it", "Tank-farm", "Tank farm and low power", "# Tank farm and low power\n\n## Tank farm and pipelines\n\n" + pic("dcs_farm", "Two products on one line. Each far tank is filled in turn") + "\n" + pic("ponder_tank_farm", "How it is built, from the Ponder scene of the Sorting Valve") + "\n" + section("Tank farm and pipelines") + "\n\n## When power is short\n\n" + pic("dcs_power", "The supply is gone, the motor is being slowed down") + "\n" + section("When power is short")),
        ("Running it", "Power", "Light and power", "# Light and power\n\n" + pic("power", "Light posts, battery cabinets and a breaker panel") + "\n" + pic("pylons", "A power line on pylons") + "\n" + pic("ponder_pylons", "Power in at one end, out at the other, from the Ponder scene of the pylon") + "\n" + section("Light and power")),
        ("Running it", "Plant-Power", "Power for a plant", "# Power for the whole plant\n\n" + section("Power for the whole plant")),
        ("Running it", "Power-Grid", "Power Grid", "# Power Grid\n\n" + pic("power_map", "The Power Map in JEI") + "\n" + pic("power_machines", "The numbers of every machine") + "\n" + pic("wires", "Feeder breaker, battery, motors, electrolyzer and a light post on the wires of Power Grid") + "\n" + pic("wires_motor", "Wires go on the red and blue terminals") + "\n" + pic("feeder", "The Feeder Breaker shows what goes through it") + "\n" + pic("wires_dcs", "The POWER page: one breaker closed, one tripped, one open, and the motors behind them") + "\n" + pic("wires_ship", "Wires on a Sable ship and from the ship to the ground") + "\n" + pic("ponder_wires", "The Ponder scene, hold W on any of these machines") + "\n" + section("Power Grid")),
        ("Running it", "Fires", "Fires and firefighting", "# Fires and firefighting\n\n" + pic("fire", "Two monitors on a burning tank, one with water and one with foam") + "\n" + section("Fires and firefighting") + "\n\n" + pic("ponder_fire", "The Ponder scene of the Fire Monitor")),
        ("Running it", "Servers", "Servers and config", servers()),
        ("Small way in TFMG's vats", "Starting-small", "Starting small", hand("Starting-small")),
    ]
    # Our own plant first, TFMG's vats last.
    groups = {"The big plant": ["Big-units", "Steam", "Wells", "Gas-plant", "Plant-Power", "Control-system"], "Tanks, pipes and pumps": ["Tanks", "Pipelines", "Pumps-and-motors", "Valves-and-instruments", "Tank-farm", "Flares"],
              "Power and safety": ["Power", "Power-Grid", "Fires", "Servers"], "Extras": ["Selling", "Roads-and-dressing"], "Small way in TFMG's vats": ["Starting-small", "Refining", "Fuels"]}
    order = ["Home", "Getting-started", "Flow-charts", "Crafting", "Troubleshooting"] + [p for g in groups.values() for p in g]
    where = {p: g for g, l in groups.items() for p in l}
    assert sorted(order) == sorted(r[1] for r in rows), "a page is in no group"
    return [(where.get(r[1], "Start"), *r[1:]) for r in sorted(rows, key=lambda r: order.index(r[1]))]


CSS = """
:root{--canvas:#1A4B8C;--panel:rgba(16,52,102,.55);--nav:rgba(20,62,118,.94);--ink:#fff;--line:rgba(255,255,255,.85);--rule:rgba(255,255,255,.6);--text2:#E3ECF8;--text3:#CFE0F5;
--sans:'Inter',-apple-system,system-ui,sans-serif;--mono:'JetBrains Mono',ui-monospace,monospace}
*{box-sizing:border-box}html{scroll-padding-top:76px;color-scheme:dark}
body{margin:0;color:var(--ink);font:400 16px/1.55 var(--sans);letter-spacing:-.01em;background-color:var(--canvas);
background-image:linear-gradient(rgba(255,255,255,.22) 1px,transparent 1px),linear-gradient(90deg,rgba(255,255,255,.22) 1px,transparent 1px),linear-gradient(rgba(255,255,255,.08) 1px,transparent 1px),linear-gradient(90deg,rgba(255,255,255,.08) 1px,transparent 1px);
background-size:120px 120px,120px 120px,24px 24px,24px 24px}
header{position:sticky;top:0;z-index:5;height:52px;display:flex;align-items:center;gap:16px;padding:0 24px;background:var(--nav);border-bottom:1px solid rgba(255,255,255,.35)}
header b{font-weight:600;font-size:14px;white-space:nowrap}.tag{font:400 12px var(--mono);color:var(--text3);letter-spacing:.08em;white-space:nowrap}
header input{margin-left:auto;width:260px;min-width:0;height:34px;padding:0 10px;background:transparent;color:#fff;border:1px solid var(--line);border-radius:0;font:400 14px var(--sans)}
header input::placeholder{color:var(--text3)}:focus-visible{outline:2px solid #fff;outline-offset:2px}
#menu{display:none;height:34px;padding:0 12px;background:#fff;color:var(--canvas);border:0;font:600 14px var(--sans)}
.wrap{display:grid;grid-template-columns:220px minmax(0,1fr);gap:48px;max-width:1180px;margin:0 auto;padding:36px 24px 72px}
nav{position:sticky;top:88px;align-self:start;max-height:calc(100vh - 100px);overflow:auto}
nav p{margin:20px 0 6px;font:500 12px var(--mono);letter-spacing:.12em;text-transform:uppercase;color:var(--text3)}nav p:first-child{margin-top:0}
nav a{display:block;padding:6px 10px;color:#fff;text-decoration:none;border-left:1px solid var(--rule);font-size:15px}nav a:hover{background:var(--panel)}nav a[aria-current]{background:#fff;color:var(--canvas);font-weight:600}
main{min-width:0;border:1px solid var(--line);background:rgba(16,52,102,.82);padding:40px 48px 56px}
article{display:none}article.on{display:block}
h1{margin:0 0 20px;font-size:44px;line-height:1.08;letter-spacing:-.03em;text-wrap:balance}h2{margin:48px 0 14px;padding-top:20px;border-top:1px solid var(--rule);font-size:28px;line-height:1.15;letter-spacing:-.025em}
h3{margin:32px 0 10px;font-size:19px;font-weight:600;letter-spacing:-.02em}p,li{color:var(--text2);max-width:74ch}strong{color:#fff;font-weight:600}li{margin:5px 0}
a{color:#fff;text-underline-offset:3px}a:hover{color:var(--text3)}
code{font:400 .87em var(--mono);color:#fff;background:rgba(255,255,255,.1);padding:1px 5px}pre{overflow:auto;padding:18px 20px;border:1px solid var(--rule);background:rgba(10,36,74,.7)}pre code{background:none;padding:0;line-height:1.6}
.t{overflow-x:auto;margin:16px 0 22px}table{border-collapse:collapse;width:100%;font-size:15px}th{font-weight:600;text-align:left}th,td{padding:9px 14px 9px 0;border-bottom:1px solid var(--rule);vertical-align:top;color:var(--text2)}th{color:#fff}thead:has(th:empty):not(:has(th:not(:empty))){display:none}
table.grid{width:auto;margin:4px 0}table.grid td{width:128px;height:58px;padding:6px 8px;border:1px solid var(--line);text-align:center;vertical-align:middle;font-size:13px;line-height:1.25;background:rgba(10,36,74,.5)}
blockquote{margin:18px 0;padding:4px 18px;border-left:3px solid #fff}img{display:block;width:100%;max-width:820px;height:auto;margin:18px 0;border:1px solid #fff}
#hits a{display:block;padding:14px 0;border-top:1px solid var(--rule);text-decoration:none}#hits span{display:block;color:var(--text2);font-size:15px}
@media(max-width:820px){.wrap{display:block;padding:16px 12px 48px}#menu{display:block}nav{display:none;position:static;max-height:none;margin-bottom:16px;padding:16px;border:1px solid var(--line);background:rgba(16,52,102,.82)}nav.open{display:block}
main{padding:24px 18px 36px}h1{font-size:33px}header{padding:0 12px;gap:10px}header .tag,header b{display:none}header input{flex:1;margin:0;font-size:16px}table.grid{width:100%}table.grid td{width:33%}}
"""
JS = """
const arts=[...document.querySelectorAll('article')],links=[...document.querySelectorAll('nav a')],q=document.querySelector('#q'),nav=document.querySelector('nav'),hits=document.querySelector('#hits');
function go(){const[id,sub]=decodeURIComponent(location.hash.slice(1)).split('/');const a=arts.find(x=>x.id==='p-'+id)||arts[0];arts.forEach(x=>x.classList.toggle('on',x===a));hits.classList.remove('on');
links.forEach(l=>l.getAttribute('href')==='#'+a.id.slice(2)?l.setAttribute('aria-current','page'):l.removeAttribute('aria-current'));nav.classList.remove('open');
const t=sub&&document.getElementById('s-'+a.id.slice(2)+'-'+sub);t?t.scrollIntoView():scrollTo(0,0);document.title=a.querySelector('h1').textContent+' - Petrochemical Works wiki'}
addEventListener('hashchange',()=>{q.value='';go()});go();document.querySelector('#menu').onclick=()=>nav.classList.toggle('open');
const parts=[];arts.forEach(a=>{let cur=null;for(const e of a.children){if(/^H[123]$/.test(e.tagName)){cur={page:a.id.slice(2),title:e.textContent,sub:e.tagName==='H1'?'':e.dataset.k,where:a.querySelector('h1').textContent,text:''};parts.push(cur)}else if(cur)cur.text+=' '+e.textContent.replace(/\\s+/g,' ')}});
q.oninput=()=>{const w=q.value.toLowerCase().trim().split(/\\s+/).filter(Boolean);if(!w.length)return go();
const r=parts.map(p=>{const T=p.title.toLowerCase(),X=p.text.toLowerCase();return{p,s:w.every(x=>T.includes(x)||X.includes(x))?w.reduce((n,x)=>n+(T.includes(x)?10:1),0):0}}).filter(x=>x.s).sort((a,b)=>b.s-a.s).slice(0,30);
arts.forEach(x=>x.classList.remove('on'));hits.classList.add('on');hits.replaceChildren(Object.assign(document.createElement('h1'),{textContent:r.length?'Search results':'Nothing found'}));
for(const{p}of r){const a=document.createElement('a');a.href='#'+p.page+(p.sub?'/'+p.sub:'');const i=Math.max(0,p.text.toLowerCase().indexOf(w[0])-50);a.append(Object.assign(document.createElement('strong'),{textContent:p.title+(p.title===p.where?'':' ('+p.where+')')}),Object.assign(document.createElement('span'),{textContent:p.text.slice(i,i+170).trim()}));a.onclick=()=>{q.value='';if(a.hash===location.hash)go()};hits.append(a)}};
"""


def build():
    ps = pages()
    ids = {p[1] for p in ps}
    side, last = ["**[Home](Home)**"], None
    for group, pid, title, _ in pages():
        if pid == "Home":
            continue
        if group != last:
            side.append(f"\n**{group}**\n")
            last = group
        side.append(f"- [{title}]({pid})")
    for old in WIKI.glob("*.md"):
        old.unlink()
    (WIKI / "_Sidebar.md").write_text("\n".join(side) + "\n")
    body, menu, group = [], [], None
    for g, pid, title, md in ps:
        for target in re.findall(r"\]\(([A-Z][\w-]*)\)", md):
            if target not in ids:
                raise SystemExit(f"{pid} links to {target}, which is not there")
        (WIKI / f"{pid}.md").write_text(re.sub(r"\]\(([A-Z][\w-]*)\)", r"](\1.md)", md).strip() + "\n")
        if g != group:
            menu.append(f"<p>{g}</p>"); group = g
        menu.append(f'<a href="#{pid}">{html.escape(title)}</a>')
        # a list or table right under a paragraph is fine on GitHub, this parser wants an empty line
        md = re.sub(r"(?m)^((?![-*|>\d#`\s]).+)\n(?=- |\d\. |\|)", r"\1\n\n", md)
        h = markdown.markdown(md, extensions=["tables", "fenced_code"])
        h = re.sub(r'href="([A-Z][\w-]*)"', r'href="#\1"', h)
        h = re.sub(r'src="img/(\w+)\.webp"', lambda m: 'src="data:image/webp;base64,' + base64.b64encode((WIKI / "img" / (m[1] + ".webp")).read_bytes()).decode() + '"', h)
        used = {}
        def head(m):
            k = re.sub(r"[^a-z0-9]+", "-", re.sub(r"<[^>]+>", "", m[2]).lower()).strip("-")
            used[k] = used.get(k, 0) + 1
            k += f"-{used[k]}" if used[k] > 1 else ""
            return f'<h{m[1]} id="s-{pid}-{k}" data-k="{k}">{m[2]}</h{m[1]}>'
        h = re.sub(r"<h([23])>(.*?)</h\1>", head, h)
        h = re.sub(r"<table>(?=\s*<thead>\s*<tr>\s*<th></th>\s*<th></th>\s*<th></th>)", '<table class="grid">', h)
        h = h.replace("<table", '<div class="t"><table').replace("</table>", "</table></div>")
        body.append(f'<article id="p-{pid}">{h}</article>')
    page = f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Petrochemical Works wiki</title>
<link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;600;700&family=JetBrains+Mono:wght@400;500&display=swap" rel="stylesheet"><style>{CSS}</style></head><body>
<header><button id="menu" type="button">Pages</button><b>TFMG: Petrochemical Works</b><span class="tag">REV {VERSION}</span><input id="q" type="search" placeholder="Search the wiki" aria-label="Search the wiki"></header>
<div class="wrap"><nav aria-label="Pages">{''.join(menu)}</nav><main>{''.join(body)}<article id="hits"></article></main></div><script>{JS}</script></body></html>"""
    (WIKI / "index.html").write_text(page)
    print(len(ps), "pages,", len(page) // 1024, "KB")


if __name__ == "__main__":
    build()
