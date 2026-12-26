"""The structures of the Ponder scenes of the oil field and the gas plant: python3 tools/scenes.py writes them into assets/tfmgpetro/ponder."""
import gzip, struct
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tfmgpetro/ponder"


def tag(v):
    if isinstance(v, dict): return 10, b"".join(struct.pack(">BH", tag(x)[0], len(k)) + k.encode() + tag(x)[1] for k, x in v.items()) + b"\0"
    if isinstance(v, list): return 9, struct.pack(">Bi", tag(v[0])[0] if v else 0, len(v)) + b"".join(tag(x)[1] for x in v)
    if isinstance(v, str): return 8, struct.pack(">H", len(v.encode())) + v.encode()
    return 3, struct.pack(">i", v)


def save(name, size, blocks):
    n, high = size; at = {(x, 0, z): "white_concrete" if (x + z) % 2 else "snow_block" for x in range(n) for z in range(n)}; at.update(blocks); pal, l = [], []
    for p in sorted(at, key=lambda p: (p[1], p[2], p[0])):
        b, _, props = at[p].partition("["); e = {"Name": b if ":" in b else "minecraft:" + b, **({"Properties": dict(q.split("=") for q in props[:-1].split(","))} if props else {})}
        if e not in pal: pal.append(e)
        l.append({"pos": list(p), "state": pal.index(e)})
    (OUT / f"{name}.nbt").write_bytes(gzip.compress(b"\x0a\0\0" + tag({"DataVersion": 3955, "size": [n, high, n], "palette": pal, "blocks": l, "entities": []})[1], mtime=0)); print(name, len(l))


P = "tfmgpetro:"
b = {(x, 1, z): "grass_block[snowy=false]" for x in range(9) for z in range(9)}
b[4, 1, 4] = P + "well_casing"; b[4, 2, 4] = P + "wellhead[facing=north]"
for x in range(1, 8):  # the deck of a ship with a derrick on it
    for z in range(2, 7):
        if (x, z) != (4, 4) and not (z == 4 and x > 4): b[x, 5, z] = "spruce_planks"
b[4, 5, 4] = P + "drilling_rig[facing=north]"; b[5, 5, 4] = b[6, 5, 4] = "create:shaft[axis=x,waterlogged=false]"; b[7, 5, 4] = "create:creative_motor[facing=west]"
for x in (3, 5):
    for z in (3, 5): b.update({(x, y, z): P + "pipe_trestle[axis=z]" for y in range(6, 11)})
b.update({(x, 11, z): "spruce_slab[type=bottom,waterlogged=false]" for x in range(3, 6) for z in range(3, 6)})
save("drilling", (9, 12), b)
g = {(x, 1, z): "grass_block[snowy=false]" for x in range(15) for z in range(15)}
g[6, 1, 7] = P + "well_casing"; g[6, 2, 7] = P + "wellhead[facing=north]"
for x in range(3, 12):  # somebody's skid: a deck, a shaft with pump heads and a mixer on it, tanks and a barrel round them, the interface in its floor
    for z in range(7, 12): g[x, 5, z] = "spruce_planks"
g[6, 5, 7] = P + "frac_interface[facing=down]"
for x in (4, 5, 6, 7): g[x, 6, 7] = P + "frac_pump[facing=north]"
g[8, 6, 7] = P + "frac_mixer[facing=north]"; g[9, 6, 7] = "create:shaft[axis=x,waterlogged=false]"; g[10, 6, 7] = "create:creative_motor[facing=west]"
tank = lambda x, z, high: {(x, 6 + y, z): "create:fluid_tank[bottom=%s,light_level=0,shape=window,top=%s]" % (str(y == 0).lower(), str(y == high - 1).lower()) for y in range(high)}
g.update(tank(8, 8, 3)); g[8, 7, 7] = "barrel[facing=up,open=false]"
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
                if x in (0, n - 1) or z in (0, n - 1): t[at(y)] = P + (f"tower_hatch[band={band},door=bolted,link={'up' if y == 1 else 'down'},{sz % (x, z)},tray={tray}]" if (x, z) == (w, 0) and y < 3 else f"tower_shell[band={band},look={'port' if (x, y, z) in ports else 'wall'},{sz % (x, z)},tray={tray}]")
                elif y in levels: t[at(y)] = P + f"{block}[{sz % (x, z)}]"
            t[at(top)] = P + f"tower_head[{sz % (x, z)}]"
    return t


save("gas_plant", (21, 14), {(18, 1, 9): P + "gas_separator[facing=north]", (3, 1, 3): P + "turboexpander[facing=north]", **tower(9, 1, 9, 4, 5, "packing", "amine_tower"), **tower(4, 1, 9, 3, 4, "drying_packing", "glycol_tower")})
save("unit_cracking", (21, 16), {(7, 1, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=true,down=false]", (10, 1, 6): "tfmgpetro:heat_exchanger[facing=north]", (13, 1, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=true,up=true,down=false]", (19, 1, 6): "tfmgpetro:cabin_furnace[facing=north]", (7, 2, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (13, 2, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=true,up=true,down=true]", (7, 3, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (13, 3, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (7, 4, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (13, 4, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=false,up=true,down=true]", (6, 5, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=true,up=false,down=false]", (7, 5, 7): "create:fluid_pipe[east=false,waterlogged=false,south=false,north=false,west=true,up=false,down=true]", (13, 5, 7): "create:fluid_pipe[east=true,waterlogged=false,south=false,north=false,west=false,up=false,down=true]", **tower(1, 1, 5, 5, 6, "spray_ring", "quench_tower", [(4, 4, 2)])})
save("lng", (19, 12), {(14, 1, 10): P + "cold_box[facing=north]", (5, 1, 9): P + "lng_tank[facing=north]", (11, 1, 3): P + "lng_vaporizer[facing=north]"})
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
                port = x == 0 and z == 2 and y in (4, 8, 12) or x == 3 and z == 2 and y == 6
                t[at(y)] = P + (f"tower_hatch[band={band},door=bolted,link={'up' if y == 3 else 'down'},{SZ % (x, z)},tray={str(tray).lower()}]" if x == 1 and z == 0 and y < 5 else f"tower_shell[band={band},look={'port' if port else 'wall'},{SZ % (x, z)},tray={str(tray).lower()}]")
            elif tray: t[at(y)] = P + f"tower_tray[{SZ % (x, z)}]"
        t[at(14)] = P + f"tower_head[{SZ % (x, z)}]"
for y in (4, 8, 12): t.update({(x, y, 5): "create:fluid_pipe[east=true,west=true,north=false,south=false,up=false,down=false,waterlogged=false]" for x in (1, 2)})
t.update({(x, 6, 5): "create:fluid_pipe[east=true,west=true,north=false,south=false,up=false,down=false,waterlogged=false]" for x in (7, 8)})
save("unit_column", (10, 16), t)
