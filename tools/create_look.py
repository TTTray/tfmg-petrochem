"""The drilling rig, the parts of a frac skid, wellhead and casing in the look of Create: plain cuboids with Create's own textures, by name only. Called by gen_data.py.
The front looks south, shafts go along x. Sizes in pixels."""

C = "create:block/"


def el(a, b, sides=None, **faces):
    """a cuboid; sides is for all four, a face is (texture, uv) or a texture, which then lies on it by place"""
    (x0, y0, z0), (x1, y1, z1) = a, b
    place = {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0], "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}
    out = {}
    for f in place:
        t = faces.get(f, sides if f not in ("up", "down") else faces.get("ends"))
        if t is None: continue
        t, uv = t if isinstance(t, tuple) else (t, place[f])
        out[f] = {"uv": [max(0, min(16, v)) for v in uv], "texture": t if ":" in t else C + t}
    return {"from": list(a), "to": list(b), "faces": out}


def model(elements, particle):
    tex = {}
    for e in elements:
        for f in e["faces"].values(): k = tex.setdefault(f["texture"], "t%d" % len(tex)); f["texture"] = "#" + k
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {**{k: t for t, k in tex.items()}, "particle": C + particle}, "elements": elements}


PIPE = ("pipes", [0, 0, 4, 8])
RIM = ("pipes", [11, 11, 16, 16]); EDGE = ("pipes", [9.5, 11, 10.5, 16]); CASE = ("pipes", [1, 11, 6, 16])
IRON = "industrial_iron_block"


def models():
    m = {}
    # The table of the rig: a casing like a press, with a hole right through for the drill string.
    m["drilling_rig"] = model([el((0, 0, 0), (16, 16, 16), "mechanical_press_side", east="gearbox", west="gearbox", up="machine_base_top", down="machine_base_top")], "andesite_casing")
    m["drilling_table"] = model([el((3, 16, 3), (13, 18, 13), IRON, ends="industrial_iron_block_top"), el((5, 18, 5), (11, 20, 11), "andesite_casing_very_short", ends=("axis_top", [6, 6, 10, 10]))], "industrial_iron_block")
    m["drill_string"] = model([el((6, 0, 6), (10, 16, 10), "axis", ends="axis_top"), el((5.4, 6.5, 5.4), (10.6, 9.5, 10.6), IRON, ends=IRON)], "axis")
    m["drill_tip"] = {"parent": C + "mechanical_drill/head"}
    # Pump head: gearbox sides, copper at the front, three plungers that go up and down.
    sleeves = [el((x, 12, 3), (x + 4, 14, 7), IRON, ends=IRON) for x in (1, 6, 11)]
    caps = [el((x, 11, 12), (x + 4, 14, 16), ("engine", [10, 0.5, 14, 3.5]), ends=("engine", [9.5, 0.5, 13.5, 5])) for x in (1, 6, 11)]
    m["frac_pump"] = model([el((0, 0, 0), (16, 12, 11), "andesite_casing", north="andesite_casing", east=("gearbox", [5, 4, 16, 16]), west=("gearbox", [0, 4, 11, 16]), up="gearbox_top", down="gearbox_top"),
                            el((0, 0, 11), (16, 11, 16), "copper_casing", south=("copper_casing", [0, 5, 16, 16]), up="copper_underside", down="copper_underside"),
                            el((0, 3, 10.9), (0.1, 13, 11), None)] + sleeves + caps, "andesite_casing")
    m["frac_pump"]["elements"] = [e for e in m["frac_pump"]["elements"] if e["faces"]]
    m["frac_plunger"] = model([el((0.8, 9, 3.8), (3.2, 17, 6.2), ("mechanical_press_pole", [6.8, 6, 9.2, 14]), up=("mechanical_press_pole", [11, 1, 15, 5])), el((0, 15.4, 3), (4, 17.2, 7), IRON, ends=IRON)], "industrial_iron_block")
    # Mixer: a basin with sand in it on top of a gearbox.
    side = ("basin", [0, 0, 8, 2.5])
    m["frac_mixer"] = model([el((0, 0, 0), (16, 11, 16), "andesite_casing", east="gearbox", west="gearbox", down="gearbox_top"), el((0, 11, 0), (16, 16, 2), side, up="basin", ends=None), el((0, 11, 14), (16, 16, 16), side), el((0, 11, 2), (2, 16, 14), side), el((14, 11, 2), (16, 16, 14), side),
                             el((2, 11, 2), (14, 13, 14), None, up="minecraft:block/sand")], "andesite_casing")
    for e, uv in zip(m["frac_mixer"]["elements"][1:5], ([0, 8, 8, 9], [0, 15, 8, 16], [0, 9, 1, 15], [7, 9, 8, 15])): e["faces"]["up"] = {"uv": uv, "texture": e["faces"]["north"]["texture"]}
    # The interface: a copper socket on an iron foot. Create's own interface head comes out of it.
    m["frac_interface"] = model([el((0, 0, 0), (16, 5, 16), IRON, ends="industrial_iron_block_top"), el((1, 5, 1), (15, 14, 15), ("portable_fluid_interface", [0.5, 9, 7.5, 13.5]), up=("portable_fluid_interface", [8.5, 0.5, 15.5, 7.5]))], "copper_casing")
    m["frac_arm_wide"] = model([el((4, 0, 4), (12, 16, 12), PIPE, ends=RIM), el((3, 0, 3), (13, 2, 13), ("pipes", [9.5, 11, 10.5, 16]), ends=RIM)], "copper_casing")
    m["frac_arm"] = model([el((5, 0, 5), (11, 16, 11), ("pipes", [0.5, 0, 3.5, 8]), ends=RIM)], "copper_casing")
    # Wellhead: a cross of copper pipes on an iron foot.
    cross = [el((1, 0, 1), (15, 3, 15), IRON, ends="industrial_iron_block_top"), el((3, 3, 3), (13, 13, 13), CASE, ends=CASE), el((3, 14, 3), (13, 16, 13), ("pipes", [11, 14.9, 16, 15.9]), ends=RIM), el((4, 13, 4), (12, 14, 12), ("pipes", [0, 0, 4, .5]))]
    for a, b, f, along in (((3, 3, 0), (13, 13, 2), "north", "ew"), ((3, 3, 14), (13, 13, 16), "south", "ew"), ((0, 3, 3), (2, 13, 13), "west", "ns"), ((14, 3, 3), (16, 13, 13), "east", "ns")):
        k = {f: RIM, {"north": "south", "south": "north", "west": "east", "east": "west"}[f]: RIM, "up": ("pipes", [11, 11, 16, 12]) if along == "ew" else EDGE, "down": ("pipes", [11, 11, 16, 12]) if along == "ew" else EDGE}
        for s in (("east", "west") if along == "ew" else ("north", "south")): k[s] = EDGE
        cross.append(el(a, b, None, **k))
    for x, z in ((3, 3), (11, 3), (3, 11), (11, 11)): cross.append(el((x, 13, z), (x + 2, 14.4, z + 2), "minecraft:block/red_concrete", up="minecraft:block/red_concrete"))
    m["wellhead"] = model(cross, "copper_casing")
    m["well_casing"] = model([el((4, 0, 4), (12, 16, 12), "girder_pole_side", ends=IRON), el((3, 13, 3), (13, 16, 13), IRON, ends="industrial_iron_block_top")], "industrial_iron_block")
    return m
