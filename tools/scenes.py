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
g[3, 1, 3] = P + "well_casing"; g[3, 2, 3] = P + "wellhead[facing=north]"
for x in range(4, 13):  # somebody's skid: a deck, a shaft with pump heads and a mixer on it, tanks and a barrel round them
    for z in range(6, 12): g[x, 3, z] = "spruce_planks"
for x in (5, 6, 7, 8): g[x, 4, 8] = P + "frac_pump[facing=north]"
g[9, 4, 8] = P + "frac_mixer[facing=north]"; g[10, 4, 8] = "create:shaft[axis=x,waterlogged=false]"; g[11, 4, 8] = "create:creative_motor[facing=west]"; g[4, 4, 8] = P + "hose_reel[facing=north]"
tank = lambda x, z, high: {(x, 4 + y, z): "create:fluid_tank[bottom=%s,light_level=0,shape=window,top=%s]" % (str(y == 0).lower(), str(y == high - 1).lower()) for y in range(high)}
g.update(tank(9, 9, 3)); g.update(tank(4, 9, 2)); g[9, 4, 7] = "barrel[facing=up,open=false]"; g[9, 5, 8] = "create:fluid_tank[bottom=true,light_level=0,shape=window,top=true]"
save("fracking", (15, 8), g)
save("gas_plant", (21, 14), {(18, 1, 9): P + "gas_separator[facing=north]", (11, 1, 9): P + "amine_tower[facing=north]", (5, 1, 9): P + "glycol_tower[facing=north]", (3, 1, 3): P + "turboexpander[facing=north]"})
save("lng", (19, 12), {(14, 1, 10): P + "cold_box[facing=north]", (5, 1, 9): P + "lng_tank[facing=north]", (11, 1, 3): P + "lng_vaporizer[facing=north]"})
