"""Everything in src/main/resources: models, texts, recipes, tags, structures. Run it after changing anything here or a Ponder caption.

  python3 tools/gen.py
"""
import json, re, shutil
from pathlib import Path
from PIL import Image
import ports

ROOT = Path(__file__).resolve().parent.parent; NS = "portsfreight"
RES = ROOT / "src/main/resources"; A, D = RES / "assets" / NS, RES / "data" / NS


def out(path, v):
    path.parent.mkdir(parents=True, exist_ok=True); path.write_text(json.dumps(v, indent=2, ensure_ascii=False) + "\n")


def box(a, b, tex, rot=None, **faces):
    """Faces take the part of the texture they lie on; what sticks out of the block takes it from the corner."""
    x0, y0, z0 = a; x1, y1, z1 = b; clip = lambda u, v: [max(0, min(16, u)), max(0, min(16, v))]
    def uv(u0, v0, u1, v1):
        if min(u0, v0) < 0 or max(u1, v1) > 16: w, h = min(16, u1 - u0), min(16, v1 - v0); return [0, 0, w, h]
        return [u0, v0, u1, v1]
    f = {"north": uv(16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": uv(x0, 16 - y1, x1, 16 - y0), "west": uv(z0, 16 - y1, z1, 16 - y0), "east": uv(16 - z1, 16 - y1, 16 - z0, 16 - y0), "up": uv(x0, z0, x1, z1), "down": uv(x0, 16 - z1, x1, 16 - z0)}
    e = {"from": a, "to": b, "faces": {k: {"uv": v, "texture": "#" + faces.get(k, tex)} for k, v in f.items() if faces.get(k, tex)}}
    if rot: e["rotation"] = rot
    return e


# The clerk stands at z = 16 and looks north, over the counter at the ship. The hoses are on the north side.
def counter(main, trim):
    return [box([0, 0, 1], [16, 2, 15], "iron"), box([1, 2, 2], [15, 11, 14], main), box([0, 2, 1], [2, 11, 3], trim), box([14, 2, 1], [16, 11, 3], trim), box([0, 2, 13], [2, 11, 15], trim), box([14, 2, 13], [16, 11, 15], trim),
            box([0, 11, 0], [16, 13, 16], "top"), box([4, 3, 0], [12, 10, 2], "copper"), box([6, 4.5, -.5], [10, 8.5, 0], "dark"),
            box([3, 13, 3], [13, 14, 7], "iron"), box([2, 14, 3.5], [14, 23, 6], trim), box([3, 15, 6], [13, 22, 6.2], "lcd", north=None, up=None, down=None, east=None, west=None), box([4, 15, 3], [12, 22, 3.5], "iron"),
            box([2, 13, 9], [7, 13.25, 14], "paper"), box([12, 13, 11], [14, 16, 13], "red")]


def models():
    tex = {"iron": "create:block/industrial_iron_block", "top": "minecraft:block/spruce_planks", "copper": "create:block/copper_casing", "dark": "minecraft:block/black_concrete", "lcd": f"{NS}:block/screen", "paper": f"{NS}:block/paper", "red": "minecraft:block/red_concrete", "particle": "minecraft:block/spruce_planks"}
    pole = lambda x: [box([x - .75, 13, 1], [x + .75, 32, 2.5], "iron")]
    sock = [box([13.4, 27, 2.5], [16.6, 31, 6.5], "red"), box([13.6, 27.2, 6.5], [16.4, 30.8, 10], "white"), box([13.9, 27.5, 10], [16.1, 30.5, 13.5], "red"), box([14.2, 27.8, 13.5], [15.8, 30.2, 16], "white")]
    bollard = [box([11, 13, 1], [15, 14, 4], "iron"), box([12, 14, 1.5], [14, 17, 3.5], "dark"), box([11.25, 17, .75], [14.75, 18.5, 4.25], "dark")]
    rope = [box([11.5, 14.2, 1], [14.5, 15.4, 4], "rope")]
    for n, main, trim, more in (("boat_dock", "main", "trim", bollard + rope), ("air_dock", "main", "trim", pole(15) + sock)):
        t = {**tex, "main": "create:block/andesite_casing" if n == "boat_dock" else "create:block/railway_casing", "trim": "create:block/brass_casing", "white": "minecraft:block/white_wool", "red": "minecraft:block/red_wool" if n == "air_dock" else tex["red"], "rope": f"{NS}:block/rope"}
        out(A / f"models/block/{n}.json", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": t, "elements": counter(main, trim) + more})
        out(A / f"models/item/{n}.json", {"parent": f"{NS}:block/{n}", "display": {"gui": {"rotation": [30, 225 if n == "boat_dock" else 45, 0], "translation": [0, -2 if n == "boat_dock" else -4.5, 0], "scale": [.52] * 3 if n == "boat_dock" else [.36] * 3}}})
        out(A / f"blockstates/{n}.json", {"variants": {f"facing={f}": {"model": f"{NS}:block/{n}", **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    out(A / "models/item/sealed_crate.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{NS}:block/crate"}})


def textures():
    T = A / "textures/block"; T.mkdir(parents=True, exist_ok=True)
    def draw(name, f):
        im = Image.new("RGB", (16, 16)); im.putdata([f(x, y) for y in range(16) for x in range(16)]); im.save(T / f"{name}.png", optimize=True)
    noise = lambda x, y, k=7: ((x * 73856093 ^ y * 19349663 ^ k * 83492791) >> 5) % 5 - 2
    shade = lambda c, n: tuple(max(0, min(255, v + n)) for v in c)
    # An lcd with the shape of a coast, a ship on it and lines of text.
    ship = {(6, 6), (7, 6), (8, 6), (9, 6), (10, 6), (7, 7), (8, 7), (9, 7), (8, 5), (8, 4), (9, 5)}
    draw("screen", lambda x, y: (230, 190, 70) if (x, y) in ship else (40, 96, 110) if y in (8,) and x % 3 else (86, 200, 140) if y in (10, 12) and 3 <= x <= 12 - y % 4 else (16, 34, 40) if (x + y) % 2 else (18, 38, 45))
    draw("paper", lambda x, y: (110, 104, 96) if y % 3 == 1 and 2 <= x <= 13 - y % 4 else shade((226, 218, 196), noise(x, y) * 3))
    draw("rope", lambda x, y: shade((168, 132, 84), 22 if (x + y) % 4 == 0 else -24 if (x + y) % 4 == 2 else 0))
    def crate(x, y):
        e = min(x, y, 15 - x, 15 - y)
        if e == 0 or (min(x, 15 - x) < 4 and min(y, 15 - y) < 4 and e < 2): return shade((92, 98, 104), 26 if y == 0 or x == 0 else noise(x, y) * 4 - 8)  # steel corners
        if 5 <= x <= 10 and 5 <= y <= 10 and not (x in (5, 10) and y in (5, 10)): return shade((176, 40, 36), 34 if (x, y) in ((6, 6), (7, 6), (6, 7)) else -18 if x == 10 or y == 10 else 0)  # the seal
        if y in (7, 8) or x in (7, 8): return shade((206, 186, 140), noise(x, y) * 3)  # the band
        return shade((150, 108, 62), -34 if y % 4 == 0 else noise(x, y, 3) * 5)
    draw("crate", crate)


def lang():
    t = {"itemGroup.portsfreight": "Ports & Freight", f"block.{NS}.boat_dock": "Boat Dock", f"block.{NS}.air_dock": "Air Dock", f"item.{NS}.sealed_crate": "Sealed Crate", f"{NS}.crate": "%s for %s", f"{NS}.dock.open": "%s orders open", f"{NS}.dock.flow": "Moves %s mB per tick",
         f"{NS}.jei.dock": "Orders at a dock", f"{NS}.jei.crate": "Cargo of a contract. Take one at any dock, load the crates into a vault or shipping container on your ship or train, and take them to the port they are for. They only count if they come on the ship they were loaded on.",
         f"tooltip.{NS}.boat_dock.1": "Place it facing the water. Buyers' ships fetch what they ordered, freighters take goods to your other docks", f"tooltip.{NS}.boat_dock.2": "Needs a strip of open water in front of it, 32 blocks long and 7 wide, or 22 by 5 for a small ship",
         f"tooltip.{NS}.air_dock.1": "The same with airships. They are twice as fast on the way and cost twice as much", f"tooltip.{NS}.air_dock.2": "Needs open sky in front of it, 34 blocks by 11, or 22 by 7 for a small one",
         f"tag.item.{NS}.supplies": "Port supplies"}
    # Captions of the Ponder scenes: the first text of say(...) in order, titles from title(...).
    p = ROOT / "src/main/java/dev/trey/freight/client/PonderScenes.java"
    if p.exists():
        scene, n = None, 0
        for m in re.finditer(r'\.title\("(\w+)", "([^"]*)"\)|\bsay\(s, "([^"]*)"', p.read_text()):
            if m[1]: scene, n = m[1], 0; t[f"{NS}.ponder.{scene}.header"] = m[2]
            else:
                n += 1; t[f"{NS}.ponder.{scene}.text_{n}"] = m[3]
                if "%" in m[3]: raise SystemExit("a % breaks a caption: " + m[3])
        t[f"{NS}.ponder.tag.{NS}"] = "Ports & Freight"
    out(A / "lang/en_us.json", dict(sorted(t.items())))


def data():
    item = lambda i: {"tag": i[1:]} if i[0] == "#" else {"item": i}
    def shaped(name, rows, key): out(D / f"recipe/{name}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": rows, "key": {k: item(v) for k, v in key.items()}, "result": {"id": f"{NS}:{name}", "count": 1}})
    common = {"T": "create:electron_tube", "L": "minecraft:lantern", "I": "create:iron_sheet", "B": "minecraft:barrel"}
    shaped("boat_dock", ["TLT", "PBP", "ICI"], {**common, "P": "#minecraft:planks", "C": "create:andesite_casing"})
    shaped("air_dock", ["TLT", "WBW", "ICI"], {**common, "W": "#minecraft:wool", "C": "create:andesite_casing"})
    for n in ("boat_dock", "air_dock"):
        out(D / f"loot_table/blocks/{n}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{NS}:{n}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
        out(D / f"advancement/recipes/{n}.json", {"parent": "minecraft:recipes/root", "criteria": {"has": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "create:electron_tube"}]}}}, "rewards": {"recipes": [f"{NS}:{n}"]}})
    out(RES / "data/minecraft/tags/block/mineable/pickaxe.json", {"values": [f"{NS}:boat_dock", f"{NS}:air_dock"]})
    opt = lambda *l: [{"id": i, "required": False} for i in l]
    # Create's vaults and everything built on them, such as shipping containers, need no tag.
    out(D / "tags/block/ship_storage.json", {"values": opt("create_connected:item_silo", "createthrusters:smart_vault")})
    out(D / "tags/block/ship_tanks.json", {"values": opt("tfmgpetro:large_steel_tank", "tfmgpetro:large_steel_tank_controller", "create_connected:fluid_vessel")})
    out(D / "tags/item/supplies.json", {"values": ["minecraft:bread", "minecraft:baked_potato", "minecraft:dried_kelp", "minecraft:coal", "minecraft:charcoal", "minecraft:torch", "#minecraft:planks"] + opt("create:sweet_roll", "create:honeyed_apple")})
    e = lambda i, w, lo, hi: {"type": "minecraft:item", "name": i, "weight": w, "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}
    out(D / "loot_table/chests/port.json", {"type": "minecraft:chest", "pools": [{"rolls": {"type": "minecraft:uniform", "min": 4, "max": 7}, "entries": [e("minecraft:bread", 8, 2, 6), e("minecraft:coal", 8, 3, 9), e("minecraft:emerald", 6, 1, 5), e("minecraft:paper", 4, 2, 8), e("minecraft:lead", 3, 1, 2), e("minecraft:name_tag", 2, 1, 1), e("create:brass_ingot", 4, 1, 4), e("create:andesite_alloy", 6, 2, 8), e("minecraft:compass", 2, 1, 1), e("minecraft:nautilus_shell", 2, 1, 2), e("minecraft:sugar", 3, 2, 6)]}]})
    # Ports in shallow sea, airports over open country.
    biomes = lambda n, l: out(D / f"tags/worldgen/biome/has_{n}.json", {"values": ["minecraft:" + i for i in l]})
    biomes("port", ["ocean", "cold_ocean", "lukewarm_ocean", "warm_ocean"])
    biomes("airport", ["plains", "sunflower_plains", "savanna", "desert", "forest", "birch_forest", "flower_forest", "taiga", "swamp", "snowy_plains", "badlands", "beach", "ocean", "deep_ocean", "lukewarm_ocean", "cold_ocean"])
    for n, low, high, space, apart, salt in (("port", 64 - ports.DECK, None, 40, 16, 71190341), ("airport", 140, 165, 56, 24, 71190342)):
        out(D / f"worldgen/template_pool/{n}.json", {"fallback": "minecraft:empty", "elements": [{"weight": 1, "element": {"element_type": "minecraft:single_pool_element", "location": f"{NS}:{n}", "projection": "rigid", "processors": "minecraft:empty"}}]})
        height = {"absolute": low} if high is None else {"type": "minecraft:uniform", "min_inclusive": {"absolute": low}, "max_inclusive": {"absolute": high}}
        out(D / f"worldgen/structure/{n}.json", {"type": "minecraft:jigsaw", "biomes": f"#{NS}:has_{n}", "step": "surface_structures", "spawn_overrides": {}, "terrain_adaptation": "none", "start_pool": f"{NS}:{n}", "size": 1, "start_height": height, "max_distance_from_center": 80, "use_expansion_hack": False})
        out(D / f"worldgen/structure_set/{n}s.json", {"neoforge:conditions": [{"type": f"{NS}:ports_generate"}], "structures": [{"structure": f"{NS}:{n}", "weight": 1}], "placement": {"type": "minecraft:random_spread", "spacing": space, "separation": apart, "salt": salt}})
    ports.write(D / "structure")


if __name__ == "__main__":
    for d in (A, RES / "data"): shutil.rmtree(d, ignore_errors=True)
    textures(); models(); lang(); data(); ports.scenes(A / "ponder")
    print("written")
