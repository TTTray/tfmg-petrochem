"""The ports nobody built: writes the structures as .nbt. Heights: see Commands.DECK and Commands.Ports.AIR_DECK."""
import gzip, struct, math
from pathlib import Path

DECK, AIR_DECK = 24, 4


def tag(v):
    """kind and bytes of a value: dict, list, str, int, or ('b', n) for a byte and ('f', x) for a double"""
    if isinstance(v, dict): return 10, b"".join(struct.pack(">BH", tag(x)[0], len(k)) + k.encode() + tag(x)[1] for k, x in v.items()) + b"\0"
    if isinstance(v, list): return 9, struct.pack(">Bi", tag(v[0])[0] if v else 0, len(v)) + b"".join(tag(x)[1] for x in v)
    if isinstance(v, str): return 8, struct.pack(">H", len(v.encode())) + v.encode()
    if isinstance(v, tuple): return (1, struct.pack(">b", v[1])) if v[0] == "b" else (6, struct.pack(">d", v[1]))
    return 3, struct.pack(">i", v)


class Build:
    def __init__(s): s.at = {}; s.nbt = {}
    def put(s, x, y, z, block, nbt=None):
        s.at[x, y, z] = block
        s.nbt.pop((x, y, z), None)
        if nbt: s.nbt[x, y, z] = nbt
    def box(s, a, b, block): [s.put(x, y, z, block) for x in range(a[0], b[0] + 1) for y in range(a[1], b[1] + 1) for z in range(a[2], b[2] + 1)]
    def save(s, path):
        lo = [min(p[i] for p in s.at) for i in range(3)]; assert lo == [0, 0, 0], lo
        size = [max(p[i] for p in s.at) + 1 for i in range(3)]; pal, blocks = [], []
        for p in sorted(s.at, key=lambda p: (p[1], p[2], p[0])):
            b = s.at[p]; name, _, props = b.partition("["); name = name if ":" in name else "minecraft:" + name
            e = {"Name": name, **({"Properties": dict(q.split("=") for q in props[:-1].split(","))} if props else {})}
            if e not in pal: pal.append(e)
            blocks.append({"pos": list(p), "state": pal.index(e), **({"nbt": s.nbt[p]} if p in s.nbt else {})})
        t = {"DataVersion": 3955, "size": size, "palette": pal, "blocks": blocks, "entities": []}
        path.parent.mkdir(parents=True, exist_ok=True)
        with open(path, "wb") as f: f.write(gzip.compress(b"\x0a\0\0" + tag(t)[1], mtime=0))
        print(path.name, size, len(blocks), "blocks")


def dock(b, x, y, z, kind): b.put(x, y, z, f"portsfreight:{kind}_dock[facing=north]", {"id": "portsfreight:dock", "Natural": ("b", 1)})
def loot(b, x, y, z, block): b.put(x, y, z, block, {"id": "minecraft:" + block.split("[")[0], "LootTable": "portsfreight:chests/port"})


def hut(b, x0, z0, y, w, d, wall, post, roof):
    """Door to the north, gable along x."""
    x1, z1 = x0 + w - 1, z0 + d - 1
    b.box((x0, y, z0), (x1, y + 2, z1), wall); b.box((x0 + 1, y, z0 + 1), (x1 - 1, y + 2, z1 - 1), "air")
    for x in (x0, x1):
        for z in (z0, z1): b.box((x, y, z), (x, y + 2, z), post + "[axis=y]")
    m = (x0 + x1) // 2
    b.put(m, y, z0, "spruce_door[facing=south,half=lower,hinge=left,open=false,powered=false]"); b.put(m, y + 1, z0, "spruce_door[facing=south,half=upper,hinge=left,open=false,powered=false]")
    pane = "glass_pane[%s,waterlogged=false]"
    for x in (x0 + 1, x1 - 1): b.put(x, y + 1, z0, pane % "east=true,north=false,south=false,west=true")
    for x in (x0, x1): b.put(x, y + 1, (z0 + z1) // 2, pane % "east=false,north=true,south=true,west=false")
    # Eaves over the long sides, a ridge in the middle.
    lo, hi, h = z0 - 1, z1 + 1, y + 3
    while lo < hi:
        for x in range(x0 - 1, x1 + 2):
            b.put(x, h, lo, roof + "_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]"); b.put(x, h, hi, roof + "_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]")
        for x in (x0, x1):
            for z in range(lo + 1, hi): b.put(x, h, z, wall)
        lo, hi, h = lo + 1, hi - 1, h + 1
    if lo == hi: b.box((x0 - 1, h, lo), (x1 + 1, h, lo), roof + "_slab[type=bottom,waterlogged=false]")
    b.put(m, y + 2, (z0 + z1) // 2, "lantern[hanging=true,waterlogged=false]"); b.put(m, y + 3, (z0 + z1) // 2, wall)
    b.put(x0 + 1, y, z1 - 1, "red_bed[facing=west,occupied=false,part=head]"); b.put(x0 + 2, y, z1 - 1, "red_bed[facing=west,occupied=false,part=foot]")
    loot(b, x1 - 1, y, z1 - 1, "chest[facing=north,type=single,waterlogged=false]"); b.put(x1 - 1, y, z0 + 1, "cartography_table")
    return h


def port():
    b, D = Build(), DECK; n = 17
    for x in (0, 5, 11, 16):
        for z in (0, 5, 11, 16): b.box((x, 0, z), (x, D - 1, z), "spruce_log[axis=y]")
    for k in (0, 16): b.box((1, D - 1, k), (15, D - 1, k), "stripped_spruce_log[axis=x]"); b.box((k, D - 1, 1), (k, D - 1, 15), "stripped_spruce_log[axis=z]")
    for k in (0, 5, 11, 16): b.box((k, D - 1, 0), (k, D - 1, 16), "spruce_log[axis=y]") if False else None
    b.box((0, D, 0), (16, D, 16), "spruce_planks")
    b.box((0, D, 0), (16, D, 0), "stripped_dark_oak_log[axis=x]"); b.box((0, D, 1), (16, D, 1), "stripped_dark_oak_log[axis=x]")
    dock(b, 8, D + 1, 0, "boat")
    for x in (3, 13): b.put(x, D + 1, 0, "polished_blackstone_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]")
    for x, z in ((0, 0), (16, 0), (0, 16), (16, 16)): b.put(x, D + 1, z, "dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]"); b.put(x, D + 2, z, "dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]"); b.put(x, D + 3, z, "lantern[hanging=false,waterlogged=false]")
    top = hut(b, 1, 9, D + 1, 7, 6, "white_terracotta", "stripped_spruce_log", "deepslate_tile")
    for y in range(top, top + 5): b.put(1, y, 11, "spruce_fence[east=false,north=false,south=false,waterlogged=false,west=false]")
    for i in range(3): b.put(1, top + 4, 12 + i, ("red", "white", "red")[i] + "_wool"); b.put(1, top + 3, 12 + i, ("red", "white", "red")[i] + "_wool")
    # A crane with a crate on its hook.
    b.box((12, D + 1, 8), (12, D + 8, 8), "stripped_dark_oak_log[axis=y]"); b.box((12, D + 9, 1), (12, D + 9, 11), "stripped_dark_oak_log[axis=z]"); b.box((11, D + 1, 7), (13, D + 1, 9), "polished_andesite"); b.put(12, D + 1, 8, "stripped_dark_oak_log[axis=y]")
    b.box((12, D + 8, 10), (12, D + 8, 11), "iron_block"); b.box((12, D + 6, 2), (12, D + 8, 2), "chain[axis=y,waterlogged=false]"); b.put(12, D + 5, 2, "barrel[facing=up,open=false]")
    # Cargo, some of it worth a look.
    for x, y, z, c in ((14, 1, 12, "barrel[facing=up,open=false]"), (15, 1, 12, "barrel[facing=north,open=false]"), (14, 2, 12, "barrel[facing=north,open=false]"), (14, 1, 13, "hay_block[axis=y]"), (15, 1, 14, "hay_block[axis=x]"), (11, 1, 14, "barrel[facing=up,open=false]")): b.put(x, D + y, z, c)
    loot(b, 15, D + 1, 13, "barrel[facing=up,open=false]")
    # Down to the water, on the side away from ships.
    b.put(8, D, 16, "spruce_trapdoor[facing=north,half=top,open=true,powered=false,waterlogged=false]"); [b.put(8, y, 16, "ladder[facing=south,waterlogged=false]") for y in range(D - 4, D)]; [b.put(8, y, 15, "spruce_log[axis=y]") for y in range(D - 4, D)]
    return b


def airport():
    b, D = Build(), AIR_DECK; c = 8
    disc = lambda y, r, block: [b.put(x, y, z, block) for x in range(17) for z in range(17) if math.hypot(x - c, z - c) <= r]
    for y, r in ((0, 2.3), (1, 4.3), (2, 6), (3, 7.4)): disc(y, r, "spruce_planks" if y % 2 else "stripped_spruce_log[axis=x]")
    for x in range(17):
        for z in range(17):
            if abs(x - c) + abs(z - c) <= 13: b.put(x, D, z, "stripped_dark_oak_log[axis=x]" if abs(x - c) + abs(z - c) >= 12 or max(abs(x - c), abs(z - c)) == 8 else "oak_planks")
    dock(b, 8, D + 1, 0, "air")
    fence = "dark_oak_fence[east=%s,north=%s,south=%s,waterlogged=false,west=%s]"
    on = lambda x, z: (x, D, z) in b.at
    rim = [(x, z) for x in range(17) for z in range(17) if on(x, z) and not all(on(x + i, z + j) for i in (-1, 0, 1) for j in (-1, 0, 1)) and z > 0]
    for x, z in rim: b.put(x, D + 1, z, fence % tuple(str((x + i, z + j) in rim).lower() for i, j in ((1, 0), (0, -1), (0, 1), (-1, 0))))
    for x in (3, 13): b.put(x, D + 1, 0, fence % (("false",) * 4)); b.put(x, D + 2, 0, "lantern[hanging=false,waterlogged=false]")
    hut(b, 5, 9, D + 1, 7, 5, "white_terracotta", "stripped_dark_oak_log", "dark_oak")
    # Four balloons hold it up.
    for i, (x, z) in enumerate(((2, 5), (14, 5), (2, 12), (14, 12))):
        y0 = D + 11
        [b.put(x, y, z, "chain[axis=y,waterlogged=false]") for y in range(D + 2, y0 - 3)]; b.put(x, D + 1, z, "iron_block")
        for dx in range(-3, 4):
            for dy in range(-3, 5):
                for dz in range(-3, 4):
                    if dx * dx + dy * dy * (.8 if dy < 0 else .62) + dz * dz <= 8.2 and z + dz > 1 and x + dx in range(17): b.put(x + dx, y0 + dy, z + dz, ("red", "white")[(math.floor((math.atan2(dz, dx) + math.pi) / (math.pi / 4) + .5) % 2)] + "_wool")
    loot(b, 11, D + 1, 5, "barrel[facing=up,open=false]"); b.put(12, D + 1, 5, "barrel[facing=north,open=false]"); b.put(5, D + 1, 4, "hay_block[axis=y]")
    return b


def scenes(folder):
    """What the Ponder scenes are built of."""
    def plate(b, n):
        for x in range(n):
            for z in range(n): b.put(x, 0, z, "white_concrete" if (x + z) % 2 else "snow_block")
    def quay(b):
        plate(b, 15); b.box((0, 1, 0), (14, 1, 5), "water[level=0]"); b.box((0, 1, 6), (14, 1, 14), "spruce_planks"); b.box((0, 1, 6), (14, 1, 6), "stripped_dark_oak_log[axis=x]"); b.put(7, 2, 6, "portsfreight:boat_dock[facing=north]", {"id": "portsfreight:dock"})
    pipe = lambda *on: "create:fluid_pipe[" + ",".join(f"{d}={str(d in on).lower()}" for d in ("down", "east", "north", "south", "up", "waterlogged", "west")) + "]"
    def goods(b, y, z):
        b.put(7, y, z, pipe("north", "south")); b.put(7, y, z + 1, pipe("north", "south"))
        for k in range(3): b.put(7, y + k, z + 2, "create:fluid_tank[bottom=%s,light_level=0,shape=window,top=%s]" % (str(k == 0).lower(), str(k == 2).lower()))
    for n in ("boat", "shipping", "contracts"):
        b = Build(); quay(b)
        if n != "contracts": goods(b, 2, 7); b.put(5, 2, 8, "barrel[facing=up,open=false]"); b.put(9, 2, 9, "barrel[facing=up,open=false]"); b.put(9, 3, 9, "barrel[facing=up,open=false]")
        else:
            b.box((3, 2, 1), (11, 2, 4), "spruce_planks"); b.put(12, 2, 2, "spruce_planks"); b.put(12, 2, 3, "spruce_planks")
            for x in range(3, 12):
                for z, f in ((1, "north"), (4, "south")): b.put(x, 3, z, f"spruce_trapdoor[facing={f},half=bottom,open=true,powered=false,waterlogged=false]")
            b.box((7, 3, 2), (9, 4, 3), "create:item_vault[axis=x,large=false]"); b.box((4, 3, 2), (5, 4, 3), "white_terracotta"); b.put(5, 4, 2, "glass"); b.put(5, 4, 3, "glass"); b.box((3, 5, 2), (5, 5, 3), "spruce_slab[type=bottom,waterlogged=false]")
        b.save(folder / f"{n}.nbt")
    b = Build(); plate(b, 15); b.put(7, 1, 10, "portsfreight:air_dock[facing=north]", {"id": "portsfreight:dock"}); goods(b, 1, 11); b.save(folder / "air.nbt")


def write(folder):
    port().save(folder / "port.nbt"); airport().save(folder / "airport.nbt")
