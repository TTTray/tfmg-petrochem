"""The structures of the Ponder scenes of the oil field and the gas plant: python3 tools/scenes.py writes them into assets/tfmgpetro/ponder."""
import gzip, struct
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tfmgpetro/ponder"


def tag(v):
    if isinstance(v, dict): return 10, b"".join(struct.pack(">BH", tag(x)[0], len(k)) + k.encode() + tag(x)[1] for k, x in v.items()) + b"\0"
    if isinstance(v, list): return 9, struct.pack(">Bi", tag(v[0])[0] if v else 0, len(v)) + b"".join(tag(x)[1] for x in v)
    if isinstance(v, str): return 8, struct.pack(">H", len(v.encode())) + v.encode()
    if isinstance(v, tuple): return 11, struct.pack(">i", len(v)) + b"".join(struct.pack(">i", x) for x in v)
    return 3, struct.pack(">i", v)


NBT = {}  # block entities: (block, place) -> data


def save(name, size, blocks):
    n, high = size; at = {(x, 0, z): "white_concrete" if (x + z) % 2 else "snow_block" for x in range(n) for z in range(n)}; at.update(blocks); pal, l = [], []
    for p in sorted(at, key=lambda p: (p[1], p[2], p[0])):
        b, _, props = at[p].partition("["); e = {"Name": b if ":" in b else "minecraft:" + b, **({"Properties": dict(q.split("=") for q in props[:-1].split(","))} if props else {})}
        if e not in pal: pal.append(e)
        l.append({"pos": list(p), "state": pal.index(e), **({"nbt": NBT[b, p]} if (b, p) in NBT else {})})
    (OUT / f"{name}.nbt").write_bytes(gzip.compress(b"\x0a\0\0" + tag({"DataVersion": 3955, "size": [n, high, n], "palette": pal, "blocks": l, "entities": []})[1], mtime=0)); print(name, len(l))


P = "tfmgpetro:"
b = {(x, y, z): ("bedrock" if y == 1 else "grass_block[snowy=false]" if y == 5 else "dirt" if y == 4 else "stone") for x in range(9) for y in range(1, 6) for z in range(4, 9)}  # cut open in front
b[4, 0, 4] = P + "tapped_reservoir"
b[4, 6, 4] = P + "drill_head"; b[4, 7, 4] = b[4, 8, 4] = P + "drill_stem"
b[3, 7, 4] = P + "rotary_table[facing=east]"; b[2, 7, 4] = "create:creative_motor[facing=east]"; b[3, 6, 4] = b[2, 6, 4] = "spruce_planks"
b[4, 9, 4] = "create:mechanical_piston[axis_along_first=false,facing=down,state=retracted]"
b.update({(4, y, 4): "create:piston_extension_pole[facing=up,waterlogged=false]" for y in range(10, 15)})
b[4, 9, 5] = "create:creative_motor[facing=north]"; b[4, 6, 6] = b[4, 7, 6] = b[4, 8, 6] = b[4, 9, 6] = "create:metal_girder[axis=y,bottom=true,top=true,waterlogged=false,x=false,z=false]"
b[0, 9, 0] = P + "wellhead[facing=north]"
b.update({(8, y, 0): P + "drill_stem" for y in range(9, 12)})
save("drilling", (9, 15), b)
g = {(x, 1, z): "grass_block[snowy=false]" for x in range(15) for z in range(15)}
g[6, 1, 7] = P + "well_casing"; g[6, 2, 7] = P + "wellhead[facing=north]"
for x in range(3, 12):  # somebody's skid: a deck, a shaft with pump heads and a mixer on it, tanks and a barrel round them, the interface in its floor
    for z in range(7, 12): g[x, 5, z] = "spruce_planks"
g[6, 5, 7] = P + "frac_interface[facing=down]"
for x in (4, 5, 6, 7): g[x, 6, 7] = P + "frac_pump[facing=north]"
g[8, 6, 7] = "create:shaft[axis=x,waterlogged=false]"; g[9, 6, 7] = "create:shaft[axis=x,waterlogged=false]"; g[10, 6, 7] = "create:creative_motor[facing=west]"
tank = lambda x, z, high: {(x, 6 + y, z): "create:fluid_tank[bottom=%s,light_level=0,shape=window,top=%s]" % (str(y == 0).lower(), str(y == high - 1).lower()) for y in range(high)}
g.update(tank(7, 8, 2))
g[10, 6, 9] = "create:basin[facing=down]"; g[10, 8, 9] = "create:mechanical_mixer"
save("fracking", (15, 10), g)
def tower(x0, y0, z0, n, inside, block, core, ports=(), every=2):
    """A finished tower with so many layers inside; its corner stands at the north west."""
    t, sz = {}, "size=%s,x=%%d,z=%%d" % {3: "three", 4: "four", 5: "five"}[n]; levels = [2 + i * every for i in range(inside)]; top = levels[-1] + 2; w = 1 if n < 5 else 2
    for x in range(n):
        for z in range(n):
            at = lambda y: (x0 + x, y0 + y, z0 + z)
            t[at(0)] = P + (f"{core}[facing=south,size={sz[5:].split(',')[0]}]" if x + z == 0 else f"tower_base[{sz % (x, z)}]")
            for y in range(1, top):
                c = (y - 1) % 3; band = "low" if c == 0 else "high" if c == 2 else "mid"; tray = str(y in levels).lower()
                if x in (0, n - 1) or z in (0, n - 1): t[at(y)] = P + (f"tower_hatch[door=bolted,link={'up' if y == 1 else 'down'},{sz % (x, z)},tray={tray}]" if (x, z) == (w, 0) and y < 3 else f"tower_shell[band={band},look={'port' if (x, y, z) in ports else 'wall'},{sz % (x, z)},tray={tray}]")
                elif y in levels: t[at(y)] = P + f"{block}[{sz % (x, z)}]"
            t[at(top)] = P + f"tower_head[{sz % (x, z)}]"
    return t


save("gas_plant", (21, 14), {(18, 1, 9): P + "gas_separator[facing=north]", (3, 1, 3): P + "turboexpander[facing=north]", **tower(9, 1, 9, 4, 5, "packing", "amine_tower"), **tower(4, 1, 9, 3, 4, "drying_packing", "glycol_tower")})
save("unit_cracking", (21, 16), {**{(19, 1, z): "create:shaft[axis=z,waterlogged=false]" for z in (4, 5)}, (7, 1, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=true,down=false]", (10, 1, 6): "tfmgpetro:heat_exchanger[facing=north]", (13, 1, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=true,up=true,down=false]", (19, 1, 6): "tfmgpetro:cabin_furnace[facing=north]", (7, 2, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (13, 2, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=true,up=true,down=true]", (7, 3, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (13, 3, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (7, 4, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (13, 4, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (6, 5, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=true,up=false,down=false]", (7, 5, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=true,up=false,down=true]", (13, 5, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=false,down=true]", **tower(1, 1, 5, 5, 6, "spray_ring", "quench_tower", [(4, 4, 2)])})
NBT["tfmgpetro:large_steel_tank_controller", (3, 1, 10)] = {"Size": (5, 4, 5), "Accent": -1, "Body": -1, "Fluid": {}, "Windows": 1, "id": "tfmgpetro:large_steel_tank"}
save("lng", (19, 12), {(14, 1, 10): P + "cold_box[facing=north]", **{(x, y, z): P + "large_steel_tank" for x in range(3, 8) for y in range(1, 5) for z in range(10, 15)}, (3, 1, 10): P + "large_steel_tank_controller", (11, 1, 3): P + "lng_vaporizer[facing=north]"})
def arms(kind, cells, ends={}):
    """a duct or a tray over these places; ends: arms to something else"""
    D = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}; o = {}
    for c in cells:
        on = {d for d, v in D.items() if tuple(a + b for a, b in zip(c, v)) in cells or d in ends.get(c, "").split()}
        node = on not in ({"north", "south"}, {"east", "west"}, {"up", "down"})
        o[c] = P + kind + "[" + ",".join(f"{d}={str(d in on).lower()}" for d in ("down", "east")) + f",node={str(node).lower()}," + ",".join(f"{d}={str(d in on).lower()}" for d in ("north", "south", "up", "west")) + "]"
    return o


save("plant_power", (17, 9), {(4, 1, 2): P + "small_generator[facing=north]", (4, 3, 1): "create:creative_motor[facing=south]", (11, 1, 13): P + "unit_transformer[facing=south]",
                              **arms("power_duct", {(4, 2, 8), (4, 2, 9), (4, 2, 10)} | {(x, 2, 10) for x in range(5, 12)}, {(4, 2, 8): "north", (11, 2, 10): "south"}),
                              **arms("cable_tray", {(x, 1, 12) for x in range(13, 16)}, {(13, 1, 12): "west", (14, 1, 12): "north", (15, 1, 12): "south"}),
                              (14, 1, 11): P + "battery_cabinet[charge=3,color=0,facing=north]", (15, 1, 13): P + "small_motor[color=0,facing=south]"})
_cab = {(x, 1 + h, 4): P + f"switchgear[facing=north,half={'upper' if h else 'lower'},on=true,tripped=false]" for x in (4, 5, 6) for h in (0, 1)}
_pole = {(x, 1 + i, 12): P + f"high_pole[color=0,facing=east,lamp=false,lit=false,part={i}]" for x in (3, 14) for i in range(6)}
save("power_lines", (17, 8), {**_cab, **_pole, **arms("power_duct", {(x, 1, 4) for x in (1, 2, 3)}, {(3, 1, 4): "east"}), **{k: v for x in (4, 5, 6) for k, v in arms("power_duct", {(x, 3, 4), (x, 4, 4)}, {(x, 3, 4): "down"}).items()},
                              **{k: v for x in (3, 14) for k, v in arms("power_duct", {(x, 1, z) for z in (9, 10, 11)}, {(x, 1, 11): "south"}).items()}})
save("wires", (13, 6), {(11, 1, 3): "powergrid:creative_voltage_source[facing=north]", (8, 1, 3): P + "feeder_breaker[facing=north,on=true,tripped=false]", (5, 1, 3): P + "small_motor[color=0,facing=north]", (5, 1, 2): "create:cogwheel[axis=z,waterlogged=false]",
                        (2, 1, 3): P + "battery_cabinet[charge=3,color=0,facing=north]", (6, 1, 8): P + "electrolyzer[facing=north]"})

t = {}  # a tower of 4 x 4 as it is when finished; the scene lays it down block by block
SZ = "size=four,x=%d,z=%d"
for x in range(4):
    for z in range(4):
        ring = x in (0, 3) or z in (0, 3); at = lambda y: (x + 3, y, z + 3)
        if not ring: t[at(1)] = "create:blaze_burner[blaze=kindled,facing=north,waterlogged=false]"
        t[at(2)] = P + ("distillation_column[facing=south,size=four]" if x + z == 0 else f"tower_base[{SZ % (x, z)}]")
        for y in range(3, 14):
            c = (y - 3) % 3; band = "low" if c == 0 else "high" if c == 2 else "deck" if (y - 3) // 3 % 4 == 2 else "mid"
            tray = y in (5, 7, 9, 11)
            if ring:
                port = x == 3 and z == 2 and y == 6; out = x == 0 and z == 2 and y in (4, 8, 12)
                t[at(y)] = P + (f"tower_hatch[door=bolted,link={'up' if y == 3 else 'down'},{SZ % (x, z)},tray={str(tray).lower()}]" if x == 1 and z == 0 and y < 5 else f"tower_outlet[wrong=false,{SZ % (x, z)},tray={str(tray).lower()}]" if out else f"tower_shell[band={band},look={'port' if port else 'wall'},{SZ % (x, z)},tray={str(tray).lower()}]")
            elif tray: t[at(y)] = P + f"tower_tray[{SZ % (x, z)}]"
        t[at(14)] = P + f"tower_head[{SZ % (x, z)}]"
for y in (4, 8, 12): t.update({(x, y, 5): "create:fluid_pipe[east=true,west=true,north=false,south=false,up=false,down=false,waterlogged=false]" for x in (1, 2)})
t.update({(x, 6, 5): "create:fluid_pipe[east=true,west=true,north=false,south=false,up=false,down=false,waterlogged=false]" for x in (7, 8)})
t.update({(3, 2, z): "create:shaft[axis=z,waterlogged=false]" for z in (1, 2)})
save("unit_column", (10, 16), t)
