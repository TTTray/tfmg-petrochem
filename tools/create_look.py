"""The drilling rig, the parts of a frac skid, wellhead and casing in the look of Create: plain cuboids with Create's own textures, by name only. Called by gen_data.py.
The front looks south, shafts go along x. Sizes in pixels."""
import json

C = "create:block/"


def el(a, b, sides=None, rot=None, **faces):
    """a cuboid; sides is for all four, a face is (texture, uv) or a texture, which then lies on it by place. rot: degrees round the upright through the middle, 45 at most"""
    # what lies in the next block starts from its texture's edge again, or it would be one stretched pixel
    fit = lambda lo, hi: (lo % 16, lo % 16 + hi - lo) if (hi > 16 or lo < 0) and lo % 16 + hi - lo <= 16 else (0, hi - lo) if hi > 16 and hi - lo <= 16 and lo > 8 else (lo, hi)
    (x0, x1), (y0, y1), (z0, z1) = (fit(p, q) for p, q in zip(a, b))
    place = {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0], "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0], "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}
    out = {}
    for f in place:
        t = faces.get(f, sides if f not in ("up", "down") else faces.get("ends"))
        if t is None: continue
        t, uv = t if isinstance(t, tuple) else (t, place[f])
        out[f] = {"uv": [max(0, min(16, v)) for v in uv], "texture": t if ":" in t else C + t}
    return {"from": list(a), "to": list(b), "faces": out, **({"rotation": {"origin": [8, 8, 8], "axis": "y", "angle": rot}} if rot else {})}


def pipe(axis, at, lo, hi, r=4, flanges=()):
    """a round pipe along x, y or z (0, 1, 2) from lo to hi (16 pixels at most), one texel to a pixel: Create's banded pipe. at is where it runs, the other two places.
    flanges: places along it where a flange of two pixels begins"""
    others = [i for i in range(3) if i != axis]
    turn = {0: ("north", "south", "up", "down"), 1: (), 2: ("east", "west")}[axis]
    long_ = {0: ("north", "south", "up", "down"), 1: ("north", "south", "east", "west"), 2: ("east", "west", "up", "down")}[axis]
    ends = {0: ("west", "east"), 1: ("down", "up"), 2: ("north", "south")}[axis]
    def one(a0, a1, wide, tall, side, end):
        a, b = [0] * 3, [0] * 3
        a[axis], b[axis] = a0, a1
        for i, c, h in zip(others, at, (wide, tall)): a[i], b[i] = c - h, c + h
        faces = {}
        for f in long_:
            w = 2 * (wide if (f in ("north", "south") and others[0] == 0) or (f in ("up", "down") and others[0] == 0) else tall if f in ("north", "south", "up", "down") and axis == 0 else wide if f in ("up", "down") else tall)
            faces[f] = {"texture": C + "pipes", "uv": [round(v, 3) for v in side(w, a1 - a0)], **({"rotation": 90} if f in turn else {})}
        for f in ends: faces[f] = {"texture": C + end[0], "uv": end[1]}
        return {"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b], "faces": faces}
    body = lambda w, l: [6 - w / 4, 0, 6 + w / 4, l / 2]
    out = [one(lo, hi, x, y, body, RIM) for x, y in ((r, r * .45), (r * .45, r), (r * .75, r * .75))]
    edge = lambda w, l: [9.5, 11, 10.5, 16]
    for f in flanges: out += [one(f, f + 2, x, y, edge, RIM) for x, y in ((r + 1.2, r * .55), (r * .55, r + 1.2), (r + .3, r + .3))]
    return out


def model(elements, particle):
    elements, tex = json.loads(json.dumps(elements)), {}  # its own copy: a part may be used in several models
    for e in elements:
        for f in e["faces"].values(): k = tex.setdefault(f["texture"], "t%d" % len(tex)); f["texture"] = "#" + k
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {**{k: t for t, k in tex.items()}, "particle": C + particle}, "elements": elements}


PIPE = ("pipes", [0, 0, 4, 8])
RIM = ("pipes", [11, 11, 16, 16]); EDGE = ("pipes", [9.5, 11, 10.5, 16]); CASE = ("pipes", [1, 11, 6, 16])
IRON = "industrial_iron_block"


RED, BLUE, CLAY = "minecraft:block/red_concrete", "minecraft:block/blue_concrete", "minecraft:block/white_terracotta"


def stud(x, y, z, colour):
    """what a wire is hooked on: a clay insulator with a coloured nut. The same places as in wire/Studs.java"""
    return [el((x - 1.3, y, z - 1.3), (x + 1.3, y + 1, z + 1.3), CLAY, ends=CLAY), el((x - .8, y + 1, z - .8), (x + .8, y + 2, z + .8), colour, ends=colour)]


def turned(elements, quarter):
    """clockwise from above, as blockstates turn them"""
    out = []
    side = ["south", "west", "north", "east"]
    for e in elements:
        a, b, f = e["from"], e["to"], dict(e["faces"])
        for _ in range(quarter):
            a, b = [16 - b[2], a[1], a[0]], [16 - a[2], b[1], b[0]]
            f = {side[(side.index(k) + 1) % 4] if k in side else k: v for k, v in f.items()}
        out.append({"from": [round(v, 3) for v in a], "to": [round(v, 3) for v in b], "faces": {k: dict(v) for k, v in f.items()}})
    return out


def studs():
    """Terminals of machines whose own shape is not made here; the client adds them when Power Grid is there."""
    pair = lambda a, b, y, z: stud(a, y, z, RED) + stud(b, y, z, BLUE)
    all = {"light_post": pair(4.3, 11.7, 5, 8)}
    return {f"studs/{k}_{q}": model(turned(e, q), "andesite_casing") for k, e in all.items() for q in range(4)}


def feeder(state):
    """Feeder breaker, front to the south: wires in at the left, out at the right, a screen and a handle."""
    body = [el((0, 0, 0), (16, 11, 16), "andesite_casing", ends="andesite_casing", south="brass_casing"), el((0, 11, 0), (16, 13, 16), IRON, ends="industrial_iron_block_top"),
            el((1, 4.4, 15.9), (11.8, 10.8, 16.2), "minecraft:block/black_concrete", ends="minecraft:block/black_concrete"), el((12.4, 4.4, 15.9), (15, 10.8, 16.2), IRON, ends=IRON)]
    up = state == "on"
    y = 8 if up else 5.4
    body.append(el((12.8, y, 16.2), (14.4, y + 1.9, 17.6), RED if up else BLUE, ends=RED if up else BLUE))
    lamp = {"on": "minecraft:block/lime_concrete", "off": "minecraft:block/gray_concrete", "tripped": "minecraft:block/orange_concrete"}[state]
    body.append(el((7, 11.4, 15.9), (9, 12.6, 16.4), lamp, ends=lamp))
    for x in (3.5, 12.5): body += stud(x, 13, 4, RED) + stud(x, 13, 10, BLUE)
    return model(body, "andesite_casing")


def models():
    m = {**studs(), **{f"feeder_breaker_{s}": feeder(s) for s in ("on", "off", "tripped")}}
    # The table of the rig: a casing like a press, with a hole right through for the drill string.
    m["drilling_rig"] = model([el((0, 0, 0), (16, 16, 16), ("mechanical_press_side", [0, 0, 16, 14]), east="gearbox", west="gearbox", up="machine_base_top", down="machine_base_top")], "andesite_casing")
    m["drilling_table"] = model([el((3, 16, 3), (13, 18, 13), IRON, ends="industrial_iron_block_top"), el((5, 18, 5), (11, 20, 11), "andesite_casing_very_short", ends=("axis_top", [6, 6, 10, 10]))], "industrial_iron_block")
    m["drill_string"] = model([el((6, 0, 6), (10, 16, 10), "axis", ends="axis_top"), el((5.4, 6.5, 5.4), (10.6, 9.5, 10.6), IRON, ends=IRON)], "axis")
    # the string as blocks: a stem with a tool joint, and the ring that turns it, one block in front of its gearbox
    # Create's shaft is only four pixels of its texture wide, the rest is clear: those four go all the way round the thicker stem
    m["drill_stem"] = model([el((5, 3, 5), (11, 13, 11), ("axis", [6, 0, 10, 16])), el((4, 0, 4), (12, 3, 12), IRON, ends="industrial_iron_block_top"), el((4, 13, 4), (12, 16, 12), IRON, ends="industrial_iron_block_top")], "industrial_iron_block")
    TOP = "industrial_iron_block_top"; port = lambda a, b, f: el(a, b, ("pipes", [11, 11, 16, 11.5]), ends=("pipes", [11, 11, 16, 11.5]), **{f: RIM})
    bolt = lambda x, y, z, r=.8: el((x - r, y, z - r), (x + r, y + .7, z + r), "axis_top", ends=("axis_top", [6, 6, 10, 10]))
    for_bolt = lambda *p: {**bolt(*p), "faces": {k: {**f, "uv": [6, 6, 10, 10]} for k, f in bolt(*p)["faces"].items()}}
    # its gearbox, with the mud's way in on top as high as the block, so a pump or pipe above meets it, and one on either side; the shaft has the back
    body = [el((0, 0, 0), (16, 12, 16), "andesite_casing", north="gearbox", ends="gearbox_top"), el((1, 12, 1), (15, 13, 15), IRON, ends=TOP),
            el((4, 13, 4), (12, 14.4, 12), ("pipes", [0, 0, 4, .7])), el((3, 14.4, 3), (13, 16, 13), ("pipes", [11, 14.9, 16, 15.7]), ends=RIM), port((-.3, 2, 3), (0, 12, 13), "west"), port((16, 2, 3), (16.3, 12, 13), "east")]
    # A flush mud collar around the rear drive, leaving the shaft center clear.
    body.append(port((3, 3, -.3), (13, 13, 0), "north"))
    # the frame in front that reaches round the string: a channel of steel with a lip above and below, bolted together at the corners
    frame = []
    for (x0, z0), (x1, z1) in (((0, 16), (2, 32)), ((14, 16), (16, 32)), ((2, 30), (14, 32))):
        frame.append(el((x0, 2.8, z0), (x1, 7.2, z1), IRON, ends=TOP))
        g = [.4 if x0 == 0 else 0, .4 if x1 == 16 else 0]
        for y in (2, 7.2): frame.append(el((x0 - g[0], y, z0), (x1 + g[1], y + .8, z1), TOP, ends=TOP))
    for x in (1, 15):
        for z in (19, 25, 31): frame.append(for_bolt(x, 8, z))
    for x in (5, 11): frame.append(for_bolt(x, 8, 31))
    frame += [el((-.4, 4.2, z), (0, 5.8, z + 1.6), ("axis_top", [6, 6, 10, 10])) for z in (18.2, 24.2, 30)] + [el((16, 4.2, z), (16.4, 5.8, z + 1.6), ("axis_top", [6, 6, 10, 10])) for z in (18.2, 24.2, 30)]
    m["rotary_table"] = model(body + frame, "andesite_casing")
    # the ring in it turns with the string: eight pieces make it round, with a steel edge on top and a bolt on every other one
    ring = []
    for r in (0, 45):
        for turn_ in range(4):
            lo, hi = 2.5, 4.1  # from the middle of the block: 5.5 outside, 3.9 inside
            box = [((5.72, lo), (10.28, hi)), ((16 - hi, 5.72), (16 - lo, 10.28)), ((5.72, 16 - hi), (10.28, 16 - lo)), ((lo, 5.72), (hi, 10.28))][turn_]
            (x0, z0), (x1, z1) = box
            low = .06 if r else 0  # where two pieces overlap one lies lower, or they flicker
            ring.append(el((x0, 4 + low, z0), (x1, 8.6, z1), "brass_block", rot=r, ends="brass_block")); ring.append(el((x0, 8.6, z0), (x1, 9.4 - low, z1), IRON, rot=r, ends=TOP))
            if r == 0: ring.append(for_bolt((x0 + x1) / 2, 9.4, (z0 + z1) / 2, .6))
    m["rotary_ring"] = model(ring, "brass_casing")
    # power duct: a square steel duct with a copper band, a flange at every joint; cable tray: rails, rungs and three cables
    DUCT, BAND = "tfmgpetro:block/duct", "tfmgpetro:block/duct_band"  # painted by gen_data.py
    m["power_duct_core"] = model([el((4, 4, 4), (12, 12, 12), DUCT, ends=DUCT)], "industrial_iron_block")
    m["power_duct_node"] = model([el((3, 3, 3), (13, 13, 13), "industrial_iron_block", ends="industrial_iron_block")], "industrial_iron_block")
    m["power_duct_arm"] = model([el((4, 4, 1), (12, 12, 4), DUCT, ends=DUCT), el((3, 3, 0), (13, 13, 1), "industrial_iron_block", ends="industrial_iron_block"), el((3.6, 3.6, 2.4), (12.4, 12.4, 3.6), BAND, ends=BAND)], "industrial_iron_block")
    m["power_duct_item"] = model([el((4, 4, 0), (12, 12, 16), DUCT, ends=DUCT)] + [el((3, 3, z), (13, 13, z + 1), "industrial_iron_block", ends="industrial_iron_block") for z in (0, 15)] + [el((3.6, 3.6, z), (12.4, 12.4, z + 1.2), BAND, ends=BAND) for z in (2.4, 12.4)], "industrial_iron_block")
    cable = [(4.5, BAND), (7, "minecraft:block/black_concrete"), (9.5, RED)]
    LOW = "minecraft:block/gray_concrete"  # lies on the ground
    m["cable_tray_core"] = model([el((3, 0, 3), (13, .8, 13), IRON, ends=LOW)] + [el((x, .8, 3), (x + 2, 2, 13), t, ends=t) for x, t in cable], "industrial_iron_block")
    m["cable_tray_arm"] = model([el((3, 0, 0), (4, 3, 4), IRON, ends=LOW), el((12, 0, 0), (13, 3, 4), IRON, ends=LOW), el((4, 0, 1), (12, .8, 2), IRON, ends=LOW)] + [el((x, .8, 0), (x + 2, 2, 3), t, ends=t) for x, t in cable], "industrial_iron_block")
    m["cable_tray_rail"] = model([el((3, 0, 3), (13, 3, 4), IRON, ends=LOW)], "industrial_iron_block")
    m["cable_tray_up"] = model([el((5 + 2 * i, 2, 7), (7 + 2 * i, 16, 9), t, ends=t) for i, (_, t) in enumerate(cable)] + [el((4.5, y, 6.5), (11.5, y + 1.5, 9.5), IRON, ends=LOW) for y in (5, 12)], "industrial_iron_block")
    m["cable_tray_down"] = model([el((4.5, 0, 6.5), (11.5, 1, 9.5), IRON, ends=LOW)], "industrial_iron_block")
    m["cable_tray_item"] = model([el((3, 5, 0), (4, 8, 16), IRON, ends=IRON), el((12, 5, 0), (13, 8, 16), IRON, ends=IRON)] + [el((4, 5, z), (12, 5.8, z + 1), IRON, ends=IRON) for z in (1, 5, 9, 13)] + [el((x, 5.8, 0), (x + 2, 7, 16), t, ends=t) for x, t in cable], "industrial_iron_block")
    # terminals: two bushings on a box; the lamp in front says which way
    for n, w, hood in (("duct", "copper_casing", 11), ("tray", "brass_casing", 9)):
        for way, lamp in (("out", RED), ("in", BLUE)):
            m[f"{n}_terminal_{way}"] = model([el((2, 0, 2), (14, 2, 14), IRON, ends="industrial_iron_block_top"), el((3, 2, 3), (13, hood, 13), "andesite_casing", south=w, ends=w), el((6.5, 4, 12.9), (9.5, 6, 13.6), lamp, ends=lamp)]
                                             + [e for x, c in ((4.6, RED), (11.4, BLUE)) for e in (el((x - 1.3, hood, 6.7), (x + 1.3, 14, 9.3), CLAY, ends=CLAY), el((x - .8, 14, 7.2), (x + .8, 15.4, 8.8), c, ends=c))], "andesite_casing")
    # cabinets, two blocks high: the front is painted, with a screen, a handle and a lamp that says how the breaker stands
    BLACK = "minecraft:block/black_concrete"
    for n, door in (("switchgear", DUCT), ("motor_cabinet", IRON)):
        low = lambda dy=0: [el((0, dy, 0), (16, dy + 16, 16), "industrial_iron_block", ends="industrial_iron_block"), el((1, dy + 1.5, 16), (15, dy + 15.5, 16.4), door, ends=door), el((3, dy + 3, 16.4), (13, dy + 7, 16.7), BLACK, ends=BLACK), el((5.5, dy + 8.4, 16.4), (10.5, dy + 11.6, 16.6), "brass_casing", ends="brass_casing")]
        def up(lamp, dy=0, shut=True): return [el((0, dy, 0), (16, dy + 16, 16), "industrial_iron_block", ends="industrial_iron_block"), el((1, dy + .5, 16), (15, dy + 14.5, 16.4), door, ends=door), el((1.6, dy + 7, 16.4), (14.4, dy + 14, 16.6), "brass_casing", ends="brass_casing"), el((2.2, dy + 7.6, 16.6), (13.8, dy + 13.4, 16.7), BLACK, ends=BLACK),
                                                    el((3, dy + 1.4, 16.4), (8, dy + 5.6, 16.7), BLACK, ends=BLACK), el((4.6, dy + (3.4 if shut else 1.6), 16.7), (6.4, dy + (5.4 if shut else 3.6), 18.4), RED, ends=RED), el((10.4, dy + 2.4, 16.4), (12.8, dy + 4.8, 17), lamp, ends=lamp)]
        G, Y = "minecraft:block/lime_concrete", "minecraft:block/orange_concrete"
        m[n + "_lower"] = model(low(), "industrial_iron_block"); m[n + "_on"] = model(up(G), "industrial_iron_block"); m[n + "_off"] = model(up(RED, 0, False), "industrial_iron_block"); m[n + "_trip"] = model(up(Y, 0, False), "industrial_iron_block"); m[n + "_item"] = model(low() + up(G, 16), "industrial_iron_block")
    # what a duct ends at where it goes into a machine, looking south; the long one reaches the box of a generator
    for n, z in (("duct_stub", 12), ("duct_stub_long", -6)): m[n] = model([el((4, 4, z), (12, 12, 15), DUCT, ends=DUCT), el((3, 3, 15), (13, 13, 16), "industrial_iron_block", ends="industrial_iron_block"), el((3.6, 3.6, 12.6), (12.4, 12.4, 13.8), BAND, ends=BAND)], "industrial_iron_block")
    # poles: six blocks; the crossarm goes to the left and right of its front, the cables up its back. The foot is a box with a place for a duct, or a tray, on every side
    TURN = lambda a, b, d: {"north": (a, b), "south": ((a[0], a[1], 16 - b[2]), (b[0], b[1], 16 - a[2])), "west": ((a[2], a[1], a[0]), (b[2], b[1], b[0])), "east": ((16 - b[2], a[1], a[0]), (16 - a[2], b[1], b[0]))}[d]
    SIDES = ("north", "south", "west", "east")
    for n, wires in (("high_pole", [BLACK] * 3), ("service_pole", [BAND, BLACK, RED])):
        up = lambda y0, y1: [el((6.2 + 1.3 * i, y0, 5), (7.2 + 1.3 * i, y1, 6), t, ends=t) for i, t in enumerate(wires)]
        if n == "high_pole":
            foot = [el((1, 0, 1), (15, 13, 15), "industrial_iron_block", ends="industrial_iron_block"), el((3, 13, 3), (13, 14, 13), IRON, ends=IRON)]
            for d in SIDES: foot += [el(*TURN((3, 3, 0), (13, 13, 1), d), IRON, ends=IRON)]
        else:
            foot = [el((1, 0, 1), (15, 7, 15), "industrial_iron_block", ends="industrial_iron_block"), el((3, 7, 3), (13, 8, 13), IRON, ends=IRON)]
            for d in SIDES: foot += [el(*TURN(a_, b_, d), t, ends=t) for a_, b_, t in [((2, 3.2, 0), (14, 6.4, 1), IRON), ((1.6, 0, 0), (2.9, 3.2, 1), IRON), ((13.1, 0, 0), (14.4, 3.2, 1), IRON)] + [((x, .8, 0), (x + 2, 2, 1), t) for x, t in cable]]
        m[n + "_foot"] = model(foot + [el((6, 7, 6), (10, 16, 10), "axis", ends="axis_top")] + up(7, 16), "industrial_iron_block")
        m[n + "_stem"] = model([el((6, 0, 6), (10, 16, 10), "axis", ends="axis_top"), el((5.6, 7, 4.6), (10.4, 9, 10.4), IRON, ends=IRON)] + up(0, 16), "industrial_iron_block")
    for n, body, n_, wires in (("high_pole", CLAY, 3, [BLACK] * 3), ("service_pole", "minecraft:block/brown_terracotta", 2, [BAND, BLACK, RED])):
        at_ = lambda xs: [e for x in xs for i in range(n_) for e in (el((x - 1.3, (13 if x == 8 else 9) + i * 1.6, 6.7), (x + 1.3, (13 if x == 8 else 9) + i * 1.6 + 1, 9.3), body, ends=body), el((x - .8, (13 if x == 8 else 9) + i * 1.6 + 1, 7.2), (x + .8, (13 if x == 8 else 9) + i * 1.6 + 1.6, 8.8), body, ends=body))]
        arm, h = el((0, 6, 7), (16, 9, 9), IRON, ends=IRON), 9 + n_ * 1.6
        # up to the arm, along it, and up to the wires that hang there
        run = [el((6.2 + 1.3 * i, 0, 5), (7.2 + 1.3 * i, (7, h + 3.4, 7)[i], 6), t, ends=t) for i, t in enumerate(wires)] + [el((.8, 7, 5.6), (7.2, 8, 6.6), wires[0], ends=wires[0]), el((8.8, 7, 5.6), (15.2, 8, 6.6), wires[2], ends=wires[2]), el((.8, 8, 5.8), (1.8, h, 6.8), wires[0], ends=wires[0]), el((14.2, 8, 5.8), (15.2, h, 6.8), wires[2], ends=wires[2])]
        m[n + "_top"] = model([el((6, 0, 6), (10, 13, 10), "axis", ends="axis_top"), arm] + at_((1.3, 8, 14.7)) + run, "industrial_iron_block")
        m[n + "_cross"] = model([arm] + at_((1.3, 14.7)), "industrial_iron_block")  # the second arm of a corner
    for w, glow in (("on", "minecraft:block/glowstone"), ("off", "minecraft:block/white_concrete")): m["pole_lamp_" + w] = model([el((7.2, 3, 9), (8.8, 4.4, 17), IRON, ends=IRON), el((5.5, 1.6, 15), (10.5, 4.6, 24), IRON, ends=IRON), el((6, 1, 15.6), (10, 1.6, 23.4), glow, ends=glow)], "industrial_iron_block")
    m["drill_tip"] = {"parent": C + "mechanical_drill/head"}
    m["drill_collar"] = model([el((4, 4, 0), (12, 12, 3), IRON, ends=IRON, north="industrial_iron_block_top", south=IRON), el((3, 3, 3), (13, 13, 9), IRON, ends=IRON, north="industrial_iron_block_top", south="industrial_iron_block_top")], "industrial_iron_block")
    # Pump head: a triplex pump as on a frac skid, to be read from above and from the front: at the back the steel crank case the shaft goes through, then three bright
    # plungers over an open gap, in front the copper fluid end with a bolted brass valve cover for each. Suction header under it and discharge header over it, both run on into the next pump of the row.
    I, IT, CU, BR, ZN = IRON, "industrial_iron_block_top", "copper_underside", "brass_block", "zinc_block"
    def disc(x, y, z0, z1, r, t): return [el((x - a, y - b, z0), (x + a, y + b, z1), t, ends=t) for a, b in ((r, r * .5), (r * .5, r), (r * .8, r * .8))]
    rails = [el((x, 0, 0), (x + 2, 2, 16), I, ends=IT) for x in (1.5, 12.5)]
    case = [el((2.6, y0, z0), (13.4, y1, z1), I, ends=IT) for y0, y1, z0, z1 in ((2, 12, 1.5, 6), (3.5, 10.5, 0.2, 7.3), (3, 11.2, 0.8, 6.8))]
    bearings = [el((x, 5, 5), (x + 1.6, 11, 11), "gearbox", ends=I) for x in (1, 13.4)] + [el((x, 2, 6), (x + 1.6, 5, 10), I, ends=IT) for x in (1, 13.4)]
    lid = [el((4.5, 12, 1.5), (11.5, 13, 5.5), BR, ends=BR)]
    guides = [e for x in (4, 8, 12) for e in disc(x, 7.8, 7.2, 8.2, 1.9, BR)]
    deck = [el((2, 2, 7), (14, 3.4, 11), I, ends=IT)]  # the floor of the gap, so the plungers stand out against it
    end = [el((1.4, 3.4, 11), (14.6, 10.6, 14.2), CU, ends=CU)]
    stuffing = [e for x in (4, 8, 12) for e in disc(x, 7.8, 10, 11, 1.9, BR)]
    covers = [e for x in (4, 8, 12) for e in disc(x, 7, 14.2, 15.2, 1.9, I) + disc(x, 7, 15.2, 16, 1.0, BR)]
    suction = pipe(0, (1.8, 13), 0, 16, 1.4, flanges=(0, 14))
    discharge = pipe(0, (12.6, 13.4), 0, 16, 1.4, flanges=(0, 14))
    necks = [e for x in (4, 8, 12) for y0, y1 in ((10.6, 11.6), (3, 3.4)) for e in pipe(1, (x, 13.4) if y0 > 5 else (x, 13), y0, y1, 1.1)]
    top = pipe(1, (8, 13.4), 13.6, 16, 1.6, flanges=(14,))  # a pipe from above goes on here
    m["frac_pump"] = model(rails + case + bearings + lid + guides + deck + end + stuffing + covers + suction + discharge + necks + top, "copper_casing")
    m["frac_plunger"] = model([el((0.9, 6.7, 6.6), (3.1, 8.9, 11.6), ZN, ends=ZN), el((0.4, 6.2, 8.6), (3.6, 9.4, 9.4), I, ends=IT)], "industrial_iron_block")
    # Metering pump, pumps to the south: a casing with a copper pipe right through, a brass head with a dial and two plungers' caps on top.
    m["metering_pump"] = model([el((0, 0, 0), (16, 3, 16), IRON, ends="industrial_iron_block_top"), el((1, 3, 2), (15, 11, 14), "andesite_casing", east="gearbox", west="gearbox", ends="gearbox_top"),
                                el((4, 4, 13.9), (12, 12, 16), ("pipes", [11, 11, 16, 12]), south=RIM, north=RIM, ends=("pipes", [11, 11, 16, 12])), el((4, 4, 0), (12, 12, 2.1), ("pipes", [11, 11, 16, 12]), south=RIM, north=RIM, ends=("pipes", [11, 11, 16, 12])),
                                el((3, 11, 4), (13, 14, 12), "brass_casing", ends="brass_casing"), el((4.5, 14, 6), (7.5, 15, 10), IRON, ends=IRON), el((8.5, 14, 6), (11.5, 15, 10), IRON, ends=IRON),
                                el((7, 13.95, 10.6), (9, 14.2, 13.4), RED, ends=RED)], "andesite_casing")
    # Crude heater: an iron foot, a casing with a coil one can see, copper pipes in at the back and out in front (south).
    port = lambda z0, z1: [el((3, 5, z0), (13, 15, z1), ("pipes", [11, 11, 16, 12]), south=RIM, north=RIM, ends=("pipes", [11, 11, 16, 12]))]
    coil = [el((x0, y, 2.4), (x1, y + 2, 13.6), ("pipes", [0.5, 0, 3.5, 8]), ends=("pipes", [0.5, 0, 3.5, 8])) for y in (5, 8.5, 12) for x0, x1 in ((.6, 1.6), (14.4, 15.4))]
    # the inside of the creative pump: a purple block with a white arrow on every side, up is the way it pumps
    arrow = [(7, 4.4, 9, 8), (5, 8, 11, 9.2), (6, 9.2, 10, 10.4), (7, 10.4, 9, 11.6)]; WHITE = "minecraft:block/white_concrete"
    m["creative_pump_motor"] = model([el((3, 3, 3), (13, 13, 13), "creative_casing", ends="creative_casing")] + [el((a, y0, 2.7), (b, y1, 13.3), WHITE, ends=WHITE) for a, y0, b, y1 in arrow] + [el((2.7, y0, a), (13.3, y1, b), WHITE, ends=WHITE) for a, y0, b, y1 in arrow], "creative_casing")
    # Mixer: a basin with sand in it on top of a gearbox.
    side = ("basin", [0, 0, 8, 2.5])
    m["frac_mixer"] = model([el((0, 0, 0), (16, 11, 16), "andesite_casing", east="gearbox", west="gearbox", down="gearbox_top"), el((0, 11, 0), (16, 16, 2), side, up="basin", ends=None), el((0, 11, 14), (16, 16, 16), side), el((0, 11, 2), (2, 16, 14), side), el((14, 11, 2), (16, 16, 14), side),
                             el((2, 11, 2), (14, 13, 14), None, up="minecraft:block/sand"), el((3.5, 13, 3.5), (12.5, 14.2, 12.5), "minecraft:block/sand", ends="minecraft:block/sand"), el((5.5, 14.2, 5.5), (10.5, 15.2, 10.5), "minecraft:block/sand", ends="minecraft:block/sand")]
                             + [el(a, b, "brass_casing", ends="brass_casing") for a, b in (((0, 15, 0), (16, 16.2, 1.5)), ((0, 15, 14.5), (16, 16.2, 16)), ((0, 15, 1.5), (1.5, 16.2, 14.5)), ((14.5, 15, 1.5), (16, 16.2, 14.5)))]
                             + pipe(2, (8, 5), 14, 16, 3, flanges=(14,)), "andesite_casing")
    for e, uv in zip(m["frac_mixer"]["elements"][1:5], ([0, 8, 8, 9], [0, 15, 8, 16], [0, 9, 1, 15], [7, 9, 8, 15])): e["faces"]["up"] = {"uv": uv, "texture": e["faces"]["north"]["texture"]}
    # The interface: a copper socket on an iron foot. Create's own interface head comes out of it.
    m["frac_interface"] = model([el((0, 0, 0), (16, 5, 16), IRON, ends="industrial_iron_block_top"), el((1, 5, 1), (15, 14, 15), ("portable_fluid_interface", [0.5, 9, 7.5, 13.5]), up=("portable_fluid_interface", [8.5, 0.5, 15.5, 7.5]))], "copper_casing")
    m["frac_arm"] = model(pipe(1, (8, 8), 0, 16, 4, flanges=(0,)), "copper_casing")
    # Wellhead: a cross of copper pipes on an iron foot.
    cross = [el((1, 0, 1), (15, 3, 15), IRON, ends="industrial_iron_block_top"), el((3, 3, 3), (13, 13, 13), CASE, ends=CASE), el((3, 14, 3), (13, 16, 13), ("pipes", [11, 14.9, 16, 15.9]), ends=RIM), el((4, 13, 4), (12, 14, 12), ("pipes", [0, 0, 4, .5]))]
    for a, b, f, along in (((3, 3, 0), (13, 13, 2), "north", "ew"), ((3, 3, 14), (13, 13, 16), "south", "ew"), ((0, 3, 3), (2, 13, 13), "west", "ns"), ((14, 3, 3), (16, 13, 13), "east", "ns")):
        k = {f: RIM, {"north": "south", "south": "north", "west": "east", "east": "west"}[f]: RIM, "up": ("pipes", [11, 11, 16, 12]) if along == "ew" else EDGE, "down": ("pipes", [11, 11, 16, 12]) if along == "ew" else EDGE}
        for s in (("east", "west") if along == "ew" else ("north", "south")): k[s] = EDGE
        cross.append(el(a, b, None, **k))
    for x, z in ((3, 3), (11, 3), (3, 11), (11, 11)): cross.append(el((x, 13, z), (x + 2, 14.4, z + 2), "minecraft:block/red_concrete", up="minecraft:block/red_concrete"))
    # where the shaft goes into a machine: a brass frame with a dark hole, at the front of its foundation
    _drive = [el((1, 0, 0), (15, 3, 15), "industrial_iron_block", ends="industrial_iron_block"), el((2, 3, 1), (14, 14, 14.6), "andesite_casing", ends="andesite_casing")]
    m["shaft_bearing"] = model([el(a, b, "brass_casing", ends="brass_casing") for a, b in (((2.5, 2.5, 14.6), (13.5, 5, 16.6)), ((2.5, 11, 14.6), (13.5, 13.5, 16.6)), ((2.5, 5, 14.6), (5, 11, 16.6)), ((11, 5, 14.6), (13.5, 11, 16.6)))] + [el((5, 5, 14.4), (11, 11, 15.2), "minecraft:block/black_concrete", ends="minecraft:block/black_concrete")], "brass_casing")
    m["tower_drive"] = model(_drive + [el(a, b, "brass_casing", ends="brass_casing") for a, b in (((2.5, 2.5, 14.6), (13.5, 5, 16.6)), ((2.5, 11, 14.6), (13.5, 13.5, 16.6)), ((2.5, 5, 14.6), (5, 11, 16.6)), ((11, 5, 14.6), (13.5, 11, 16.6)))] + [el((5, 5, 14.4), (11, 11, 15.2), "minecraft:block/black_concrete", ends="minecraft:block/black_concrete")], "brass_casing")
    m["wellhead"] = model(cross, "copper_casing")
    m["well_casing"] = model([el((4, 0, 4), (12, 16, 12), "girder_pole_side", ends=IRON), el((3, 13, 3), (13, 16, 13), IRON, ends="industrial_iron_block_top")], "industrial_iron_block")
    return m
