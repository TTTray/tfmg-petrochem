"""Shapes of the big units (column, quench tower, cabin furnace, cooling cell, chiller), one part for each section. Called by plant_models.py.
x is to the right, y up from the ground, z towards the front, in pixels; a section is centred on x and z."""
import math


def add(out, P):
    Part, V, cyl, fl, ring, loft, ng, hub, beam, tube = P.Part, P.V, P.cyl, P.fl, P.ring, P.loft, P.ng, P.hub, P.beam, P.tube
    PIPE = "steel_pipes"
    slab = lambda p, a, b, mat="rim": p.box(a, b, mat, "flat")
    face = lambda p, q, y, mat: P.face(p, q, "y", y, mat, 1)

    def glow(p, x, y, z, w, h):
        """a window with the fire behind bars"""
        p.box((x - w / 2 - 1, y - 1, z - 1), (x + w / 2 + 1, y + h + 1, z + 1.2), "brass", "frame"); p.box((x - w / 2, y, z + 1.2), (x + w / 2, y + h * .45, z + 1.25), "yellow", "worn"); p.box((x - w / 2, y + h * .45, z + 1.2), (x + w / 2, y + h, z + 1.25), "amber", "flat")
        for i in (-1, 0, 1): p.box((x + i * w / 4 - .4, y, z + 1.2), (x + i * w / 4 + .4, y + h, z + 1.8), "dark", "flat")

    def deck(p, y, ri, ro, n):
        a, b = ng(n, ri), ng(n, ro)
        for i in range(n): q = [V((*z[:1], y, z[1])) for z in (a[i], a[(i + 1) % n], b[(i + 1) % n], b[i])]; P.quad(p, P.tex("iron", "grate", max(4, round(math.dist(b[i], b[(i + 1) % n]))), round(ro - ri)), q, V((0, 1, 0)))

    def band(p, y0, y1, r, n):
        """copper pipe round a vessel, held by clamps"""
        ring(p, "y", y0, y1, r + .6, r + 3.4, "copper", n=n)
        for a in range(4): p.box((-2, y0 - .8, r - 1), (2, y1 + .8, r + 4), "iron", "worn", rot=(1, 90 * a + 45, (0, 0, 0)))

    def rail(p, a, b, y):
        for h in (6, 12): p.box((min(a[0], b[0]) - .4, y + h, min(a[1], b[1]) - .4), (max(a[0], b[0]) + .4, y + h + .8, max(a[1], b[1]) + .4), "yellow", "worn")
        n = max(1, round(max(abs(a[0] - b[0]), abs(a[1] - b[1])) / 16))
        for i in range(n + 1): x, z = a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n; p.box((x - .5, y, z - .5), (x + .5, y + 12.8, z + .5), "yellow", "worn")

    # ---- column (3 x 3) and quench tower (5 x 5): sections of three blocks, eight-sided
    for name, r, n, down in (("column", 21, 8, -.6), ("quench", 36, 8, .4)):
        def shell(plat):
            p = Part()
            P.shell(p, ng(n, r), 0, ng(n, r), 48)
            fl(p, "y", 0, 2.4, r + 2, (0, 0), n, n); fl(p, "y", 45.6, 48, r + 2, (0, 0), n, n)
            for o in (-3.2, 3.2): p.box((o - .5, 0, r + 1.6), (o + .5, 48, r + 2.6), "yellow", "worn")
            for y in range(4, 48, 8): p.box((-2.8, y, r + 1.7), (2.8, y + .8, r + 2.5), "yellow", "worn")
            cyl(p, "y", 0, 48, 3.4, (0, -r - down), "rim", 8); fl(p, "y", 22, 25, 4.6, (0, -r - down), 8, 6)
            if plat:
                ring(p, "y", 20, 21.4, r, r + 9, "rim", n=n); deck(p, 21.5, r, r + 8, n); [ring(p, "y", 20 + h, 20.8 + h, r + 8, r + 9, "yellow", n=n) for h in (7, 13)]
                for i in range(n): a = math.radians(360 / n * (i + .5)); k = (r + 8.4) / math.cos(math.pi / n); x, z = k * math.cos(a), k * math.sin(a); p.box((x - .5, 21, z - .5), (x + .5, 34, z + .5), "yellow", "worn")
                hub(p, "x", r - 2, r + 4, 6, (28, 0) if False else (0, 33), 8)
            return p
        out[f"unit_{name}_mid"], out[f"unit_{name}_plat"] = shell(False), shell(True)
        if name == "quench":
            [cyl(out["unit_quench_" + z], "y", 0, 48, 3, (28, 28), "copper", 8) for z in ("mid", "plat")]
            p = out["unit_quench_spray"] = shell(False); band(p, 20, 25, r, n); cyl(p, "y", 0, 48, 3, (28, 28), "copper", 8); fl(p, "y", 21, 24, 5, (28, 28), 8, 6)
        p = out[f"unit_{name}_base"] = Part(); half = r + 3 if r < 30 else r + 4; p.box((-half, 0, -half), (half, 4, half), "andesite", "frame"); P.shell(p, ng(n, r + 2.6), 4, ng(n, r + .4), 26)
        for x in (-1, 1):
            for z in (-1, 1): p.box((x * (half - 2.6) - 2.4, 4, z * (half - 2.6) - 2.4), (x * (half - 2.6) + 2.4, 20, z * (half - 2.6) + 2.4), "yellow", "worn"); p.box((x * (half - 2.6) - 1.4, 20, z * (half - 2.6) - 1.4), (x * (half - 2.6) + 1.4, 23, z * (half - 2.6) + 1.4), "white", "worn")
        p = out[f"unit_{name}_top"] = Part(); P.shell(p, ng(n, r), 0, ng(n, r * .82), 8); P.shell(p, ng(n, r * .82), 8, ng(n, r * .34), 13)
        cyl(p, "y", 13, 20, 3.4, (0, 0), "rim", 8); beam(p, (-3.4, 18, -r - down - 3.4), (3.4, 24.8, 3.4), PIPE, 2, 4); cyl(p, "y", 0, 18, 3.4, (0, -r - down), "rim", 8); p.box((-1, 24.8, -1), (1, 28, 1), "iron", "worn"); p.box((-1.8, 28, -1.8), (1.8, 32, 1.8), "red", "flat")

    # ---- the tower built by hand: the same plates, flanges, walkways and posts, for 3, 4 and 5 blocks. Whole rings; plant_models.py cuts them into blocks
    for w in (3, 4, 5):
        r, n = w * 8 - 2.5, 8; q = ng(n, r); t = f"unit_tw{w}_"
        def flange(p, a, b): ring(p, "y", a, b, r - .5, r + 2, "rim", n=n); P.bolts(p, "y", a - .6, b + .6, r + .9, (0, 0), n)  # open in the middle, one looks down there
        for c in range(3):  # three rings make a section
            p = out[t + f"plate{c}"] = Part(); P.shell(p, q, -16 * c, q, 48 - 16 * c)
        p = out[t + "low"] = Part(); flange(p, 0, 2.4)
        p = out[t + "high"] = Part(); flange(p, 13.6, 16)
        p = out[t + "deck"] = Part(); ring(p, "y", 4, 5.4, r, r + 9, "rim", n=n); deck(p, 5.5, r, r + 8, n); [ring(p, "y", 4 + h, 4.8 + h, r + 8, r + 9, "yellow", n=n) for h in (7, 13)]
        for i in range(n): a = math.radians(360 / n * (i + .5)); k = (r + 8.4) / math.cos(math.pi / n); x, z = k * math.cos(a), k * math.sin(a); p.box((x - .5, 5, z - .5), (x + .5, 18, z + .5), "yellow", "worn")
        # rungs outside, on the north side where the cutter wants them
        x = {3: 0, 4: 8, 5: 0}[w]; p = out[t + "rungs"] = Part()
        for o in (-3.2, 3.2): p.box((x + o - .5, 0, -r - 2.4), (x + o + .5, 16, -r - 1.4), "yellow", "worn")
        for y in (4, 12): p.box((x - 2.8, y, -r - 2.3), (x + 2.8, y + .8, -r - 1.5), "yellow", "worn")
        d = r + 3.6  # the line from the top; made on the north side and turned to a corner by the cutter
        p = out[t + "riser"] = Part(); cyl(p, "y", 0, 16, 3, (0, -d), "rim", 8)
        p = out[t + "clamp"] = Part(); fl(p, "y", 6, 9, 4.2, (0, -d), 8, 6)
        p = out[t + "elbow"] = Part(); cyl(p, "y", 0, 6, 3, (0, -d), "rim", 8); beam(p, (-3, 5, -d - 3), (3, 11, -r * .5), PIPE, 2, 4)
        h = w * 8; p = out[t + "base"] = Part(); p.box((-h, 0, -h), (h, 4, h), "andesite", "frame"); P.shell(p, ng(n, r + 2.2), 4, ng(n, r + .4), 16)
        for a in (-1, 1):
            for b in (-1, 1): p.box((a * (h - 2.6) - 2.4, 4, b * (h - 2.6) - 2.4), (a * (h - 2.6) + 2.4, 20, b * (h - 2.6) + 2.4), "yellow", "worn"); p.box((a * (h - 2.6) - 1.4, 20, b * (h - 2.6) - 1.4), (a * (h - 2.6) + 1.4, 23, b * (h - 2.6) + 1.4), "white", "worn")
        p = out[t + "top"] = Part(); flange(p, 0, 2.4); P.shell(p, q, 0, ng(n, r * .82), 8); P.shell(p, ng(n, r * .82), 8, ng(n, r * .34), 13); face(p, ng(n, r * .34), 13, "iron")
        # the door, for every flat place a block has it: frame, leaf with its handwheel, and the bar that locks it. Doors above each other are one
        for x, a, b in {3: [(1, -8, 8)], 4: [(1, -12, 0), (2, 0, 12)], 5: [(2, -8, 8)]}[w]:
            z, c = -r, (a + b) / 2
            for link in ("none", "up", "down", "both"):
                up, down = link in ("up", "both"), link in ("down", "both"); y0, y1 = 0 if down else 1.4, 16 if up else 14.6
                p = out[f"{t}frame-{link}_{x}"] = Part()
                for u in (a, b - 1.4): p.box((u, 0, z - 1.4), (u + 1.4, 16, z + 3), "yellow", "worn")
                if not up: p.box((a, 14.6, z - 1.4), (b, 16, z + 3), "yellow", "worn")
                if not down: p.box((a, 0, z - 1.4), (b, 1.4, z + 3), "yellow", "worn")
                p = out[f"{t}leaf-{link}_{x}"] = Part(); p.box((a + 1.4, y0, z - .5), (b - 1.4, y1, z + 2.5), "iron", "worn")
                for u in (a + 1.9, b - 3.1): p.box((u, y0, z - 1), (u + 1.2, y1, z - .5), "steel", "worn")  # stiffeners
                for v, on in ((y0, not down), (y1 - 1.2, not up)):
                    if on: p.box((a + 1.9, v, z - 1), (b - 1.9, v + 1.2, z - .5), "steel", "worn")
                for v in (3, 11.4): p.box((b - 2.6, v, z - 2.2), (b - .4, v + 1.8, z - .9), "dark", "worn")  # hinges
                if not up:
                    v = 5 if down else 10.6; ring(p, "z", z - 3.4, z - 2.5, 1.7, 2.7, "brass", c=(c, v), n=8); p.box((c - .5, v - .5, z - 3), (c + .5, v + .5, z - .5), "dark", "worn"); p.box((c - 2, v - .35, z - 3.1), (c + 2, v + .35, z - 2.7), "brass", "worn"); p.box((c - .35, v - 2, z - 3.1), (c + .35, v + 2, z - 2.7), "brass", "worn")
                if down and not up: p.box((c - 2.2, 9.4, z - 1.1), (c + 2.2, 12.6, z - .5), "dark", "worn"); p.box((c - 1.6, 10, z - 1.3), (c + 1.6, 12, z - 1.1), "glass", "flat") if "glass" in P.RAMP else None
                if not down:
                    v = 10 if up else 4.2
                    for u in (a - .2, b - 1.6): p.box((u, v - 1.6, z - 3), (u + 1.8, v + 1.6, z - 1.4), "dark", "worn")
                    p = out[f"{t}bolted-{link}_{x}"] = Part(); p.box((a - .8, v - .9, z - 2.8), (b + .8, v + .9, z - 1.6), "red", "worn")
                    p = out[f"{t}free-{link}_{x}"] = Part(); p.box((a + 1.8, v - .9, z - 2.4), (a + 3.4, v + 5.2, z - 1.2), "red", "worn")
        p = out[t + "lamp"] = Part(); m = round(-r * .3); p.box((m - 1, 9, -m - 1), (m + 1, 14, -m + 1), "iron", "worn"); p.box((m - 1.8, 14, -m - 1.8), (m + 1.8, 18, -m + 1.8), "red", "flat")

    # what the base looks like before it is part of a tower, and the door
    p = out["unit_twloose_base"] = Part(); p.box((-8, 0, -8), (8, 4, 8), "andesite", "frame"); p.box((-7, 4, -7), (7, 15, 7), "rim", "flat"); p.box((-8, 15, -8), (8, 16, 8), "rim", "flat")
    for a in (-1, 1):
        for b in (-1, 1): p.box((a * 7 - 1, 4, b * 7 - 1), (a * 7 + 1, 15, b * 7 + 1), "yellow", "worn")

    # what a door stands out on where the wall is no part of a tower, and what one sees behind it; it looks north like the doors
    for nm, h in (("neck", 16), ("neck2", 32)):
        p = out["unit_door_" + nm] = Part(); p.box((-7.4, .8, -2.4), (7.4, h - .8, 9), "steel", "worn"); p.box((-6.6, 1.4, -2.7), (6.6, h - 1.4, -2.4), "dark", "flat")
        p = out["unit_door_tubes" + nm[4:]] = Part()
        for i in range(3):
            for j in range(3 if h == 16 else 6): p.box((-5 + i * 4, 3 + j * 4.2, -2.95), (-3 + i * 4, 5 + j * 4.2, -2.7), "copper", "flat")

    # ---- cabin furnace: sections of three blocks along x, three deep, eleven high, burners under the floor
    for nm_, W, X, a, fires in (("furnace", 20, 24, 13, (-14, 0, 14)), ("big_furnace", 36, 40, 22, (-30, -15, 0, 15, 30))):
        p = out[f"unit_{nm_}_mid"] = Part()
        for x in (6 - X, X - 6):
            for z in (-W + 4, W - 4): p.box((x - 3.5, 0, z - 3.5), (x + 3.5, 3, z + 3.5), "andesite", "frame"); beam(p, (x - 2, 3, z - 2), (x + 2, 30, z + 2), PIPE, 1, 4)
        slab(p, (-X, 30, -W), (X, 34, W)); slab(p, (-X, 34, -W + 1), (X, 100, W - 1))
        for i, x in enumerate(fires): p.at(f"p{i}"); cyl(p, "y", 16, 30, 4.4, (x, 0), "iron", 8); cyl(p, "y", 14, 17, 5.2, (x, 0), "brass", 8)
        p.at()
        for z in (-9, 9): cyl(p, "x", -X, X, 2, (z, 11), "copper", 8)
        for x in range(-X, X, 24 if X == 24 else 20):
            for z in (-W, W): beam(p, (x - 1.6, 30, z - 1.6), (x + 1.6, 102, z + 1.6), PIPE, 1, 4)
        for y in (54, 78, 99):
            for z in (-W, W): beam(p, (-X, y, z - 1.4), (X, y + 3, z + 1.4), PIPE, 0, 4)
        for x in ((-12, 12) if X == 24 else (-28, 28)): glow(p, x, 39, W - 1, 11, 10); glow(p, x, 64, W - 1, 4, 5); glow(p, x, 39, -W - .2, 0.1, .1) if False else None
        for s in (-1, 1): P.quad(p, P.skin("steel", 2 * X, 16, "coat"), [V((-X, 101, s * (W - 1))), V((X, 101, s * (W - 1))), V((X, 126, s * a)), V((-X, 126, s * a))], V((0, 1, s * 2)))
        for x in range(-X, X, 12 if X == 24 else 16):
            for s in (-1, 1):
                for k in range(5): t = k / 5 + .1; z = s * (W - 1 + (a - W + 1) * t); y = 101 + 25 * t; p.box((x - 1.2, y - 3, z - 1.8), (x + 1.2, y + 3, z + 1.8), "iron", "worn")
        slab(p, (-X, 126, -a), (X, 172, a)); slab(p, (-X, 172, -a - 1.5), (X, 176, a + 1.5))
        for x in range(-X, X, 16): beam(p, (x - 1.4, 126, a - 1), (x + 1.4, 173, a + 1.5), PIPE, 1, 4)
        slab(p, (-X, 100, W), (X, 101.6, W + 10)); rail(p, (.5 - X, W + 9.4), (X - .5, W + 9.4), 101.6)
        for s, nm in ((-1, "left"), (1, "right")):  # the walls at the ends; what goes in on the left comes out on the right
            p = out[f"unit_{nm_}_{nm}"] = Part(); q = lambda x: [V((x, 34, -W + 1)), V((x, 34, W - 1)), V((x, 100, W - 1)), V((x, 126, a)), V((x, 126, -a)), V((x, 100, -W + 1))]
            x = s * .2; P.quad(p, P.skin("steel", 24, 24, "coat"), [q(x)[2], q(x)[3], q(x)[4], q(x)[5]], V((s, 0, 0)))
            for z in (-W, W): beam(p, (s * 1.4 - 1.6, 30, z - 1.6), (s * 1.4 + 1.6, 102, z + 1.6), PIPE, 1, 4)
            for y in (54, 78, 99): beam(p, (s * 1.2 - 1.2, y, -W), (s * 1.2 + 1.2, y + 3, W), PIPE, 2, 4)
            for y in (134, 142, 162, 168):
                for z in (-7, 0, 7): cyl(p, "x", *sorted((0, s * 3)), 2, (z, y), "copper", 8)
            if s > 0: pass
        p = out[f"unit_{nm_}_stack"] = Part(); sq = lambda w, d: [(-w, -d), (w, -d), (w, d), (-w, d)]; loft(p, sq(X - 2, a), 176, sq(9, 9), 192, "y", "rim"); 
        for y in range(192, 320, 16): cyl(p, "y", y, y + 16, 9, (0, 0), "rim", 12, ends=False)
        for y in (192, 224, 256, 288): fl(p, "y", y, y + 2, 11, (0, 0), 12, 8)
        ring(p, "y", 316, 320, 7, 11, "rim"); face(p, ng(12, 8), 317, "dark")
    H = 16

    # ---- cooling tower: cells of 4 x 5 blocks, 7 high, with a fan on each
    C, D = 32, 36
    p = out["unit_cooling_mid"] = Part(); slab(p, (-C, 0, -D - 1), (C, 9, D + 1), "andesite"); face(p, [(-C, -D), (C, -D), (C, D), (-C, D)], 9.05, "blue"); p.box((-C, 9, -D + 8), (C, 74, D - 8), "dark", "flat", skip=("east", "west", "down", "up"))
    # its inside, for whoever goes in: the walls from behind, a ceiling, and the packs of fill the water runs down on, over the head
    for s in (-1, 1): z = s * (D - 9.5); P.quad(p, P.skin("dark", 64, 48, "coat"), [V((-C, 9, z)), V((C, 9, z)), V((C, 74, z)), V((-C, 74, z))], V((0, 0, -s)))
    P.quad(p, P.skin("dark", 64, 48, "coat"), [V((-C, 73, -D + 9)), V((C, 73, -D + 9)), V((C, 73, D - 9)), V((-C, 73, D - 9))], V((0, -1, 0)))
    for x in range(-C + 3, C, 8): p.box((x, 52, -D + 10), (x + 2, 70, D - 10), "blue", "flat")
    for z in (-18, 0, 18): cyl(p, "x", -C, C, 1.6, (z, 48), "copper", 8)
    for z in (-D, D): beam(p, (-C - 2, 6, z - 2), (-C + 2, 100, z + 2), PIPE, 1, 4)
    for s in (-1, 1):
        for y in range(25, 74, 9):
            q = [V((-C + 2, y, s * (D - 6))), V((C, y, s * (D - 6))), V((C, y + 8, s * D)), V((-C + 2, y + 8, s * D))]
            P.quad(p, P.skin("andesite", 60, 8, "coat"), q, V((0, -s, s))); P.quad(p, P.skin("andesite", 60, 8, "coat"), [q[1], q[0], q[3], q[2]], V((0, s, -s)))
        for i in range(9): x = -C + 5 + i * 6.6; p.box((x, 10, s * (D - 8.6) - .3), (x + 1, 72, s * (D - 8.6) + .3), "blue", "flat")
        slab(p, (-C, 76, s * D - .6 if s > 0 else -D - .6), (C, 97, D + .6 if s > 0 else -D + .6)); beam(p, (-C, 85, s * (D + .8) - .8), (C, 87, s * (D + .8) + .8), PIPE, 0, 4); rail(p, (-C + .5, s * (D - .6)), (C - .5, s * (D - .6)), 100)
    slab(p, (-C, 97, -D - 1), (C, 100, D + 1)); q = lambda r: ng(16, r); loft(p, q(28), 100, q(24), 108, "y", "rim", ends=False, inside="dark"); loft(p, q(24), 108, q(28), 124, "y", "rim", ends=False, inside="dark"); ring(p, "y", 123, 125, 26.5, 29, "yellow", n=16); face(p, q(24.4), 103, "dark")
    cyl(p, "y", 16, 92, 3.4, (-8, D), "rim", 8); fl(p, "y", 46, 49, 5, (-8, D), 8, 8); p.box((-12, 86, D - 4), (-4, 94, D + 4), "iron", "frame"); cyl(p, "x", -C, C, 5, (D - 3, 16), "rim", 8)
    for s, nm in ((-1, "left"), (1, "right")):
        p = out[f"unit_cooling_{nm}"] = Part(); slab(p, *((lambda x: ((min(x), 9, -D), (max(x), 97, D)))((0, s * 1.4)))); rail(p, (s * .8, -D + .6), (s * .8, D - .6), 100)
        for z in (-D, D): beam(p, (s * 1.6 - 2, 6, z - 2), (s * 1.6 + 2, 100, z + 2), PIPE, 1, 4)
        fl(p, "x", *sorted((0, s * 3)), 7, (D - 3, 16), 8, 8)
    p = out["unit_cooling_fan"] = Part(); cyl(p, "y", 108, 119, 4.4, (0, 0), "yellow", 8)
    for b in range(6):
        t = math.radians(60 * b); u = V((math.cos(t), 0, math.sin(t))); w = V((-math.sin(t), 0, math.cos(t))); c = V((0, 114, 0)); q = [c + u * 4 + w * -3 + V((0, 2, 0)), c + u * 23 + w * -3.6 + V((0, 2, 0)), c + u * 23 + w * 3.2 - V((0, 1.6, 0)), c + u * 4 + w * 3 - V((0, 1.6, 0))]
        P.quad(p, P.skin("oldbrass", 19, 7, "coat"), q, V((0, 1, 0))); P.quad(p, P.skin("oldbrass", 19, 7, "coat"), [q[1], q[0], q[3], q[2]], V((0, -1, 0)))

    # ---- chiller: 4 wide, 2 deep, 2 high: compressor, two drums, a gauge board
    p = out["unit_chiller"] = Part(); p.box((-28, 0, -15), (28, 4, 15), "andesite", "frame")
    for r, y, w in ((7.5, 12, 27), (5, 25, 24)):
        p.at("p0" if w == 27 else "p1")
        P.shell(p, ng(8, r, (-5, y)), -w, ng(8, r, (-5, y)), w, "x"); [fl(p, "x", x, x + 2.4, r + 1.6, (-5, y), 8, 8) for x in (-w, w - 2.4)]
    p.at("p2"); p.box((-4, 4, 3), (20, 8, 14), "iron", "frame"); cyl(p, "z", 2, 13, 7, (8, 14), "rim", 8); fl(p, "z", 9, 11, 8.4, (8, 14), 8, 8); cyl(p, "z", 13, 14.3, 3, (8, 8), "iron", 8)
    tube(p, [(12, 20, 8), (18, 20, 8), (18, 25, -2)], 2, "copper"); tube(p, [(4, 19, 8), (-6, 19, 8), (-6, 13, 0)], 2, "copper")
    p.at("p3"); p.box((18, 4, 8), (27, 28, 13), "brass", "frame"); p.box((19, 17, 13), (26, 26, 13.3), "lcd", "flat"); p.box((19.5, 10, 13), (21.5, 13, 13.7), "green", "flat"); p.box((23.5, 10, 13), (25.5, 13, 13.7), "red", "flat")

    # ---- chiller train: sections of 5 x 5 x 5: chilling vessel at the back, condenser in front, both right through; compressor between and above, a separator drum
    W = 40
    p = out["unit_train_mid"] = Part(); p.box((-W, 0, -39), (W, 4, 39), "andesite", "frame")
    for z in (-24, 24):
        p.at("p0" if z < 0 else "p1"); P.shell(p, ng(8, 12, (z, 16)), -W, ng(8, 12, (z, 16)), W, "x")
        for x in (-W, W - 3): fl(p, "x", x, x + 3, 13.6, (z, 16), 8, 8)
        for x in (-24, 20): beam(p, (x - 3, 4, z - 10), (x + 3, 9, z + 10), PIPE, 2, 4)
    p.at("p3")
    for x in (-30, 8):   # frame that carries the compressor
        for z in (-9, 9): beam(p, (x - 2, 4, z - 2), (x + 2, 34, z + 2), PIPE, 1, 4)
        beam(p, (x - 2, 31, -12), (x + 2, 35, 12), PIPE, 2, 4)
    for z in (-9, 9): beam(p, (-36, 34, z - 2), (14, 38, z + 2), PIPE, 0, 4)
    P.shell(p, ng(8, 14, (0, 52)), -28, ng(8, 14, (0, 52)), 6, "x"); [fl(p, "x", x, x + 3, 16, (0, 52), 8, 8) for x in (-28, -12.5, 3)]
    loft(p, ng(8, 14, (0, 52)), -28, ng(8, 7, (0, 52)), -34, "x", "rim"); loft(p, ng(8, 14, (0, 52)), 6, ng(8, 7, (0, 52)), 12, "x", "rim")
    cyl(p, "x", -W, W, 2.4, (0, 52), "iron", 8); cyl(p, "x", -39, -34, 5, (0, 52), "brass", 12)  # one shaft for all sections, coupling
    p.at("p2"); P.shell(p, ng(8, 10, (27, 0)), 8, ng(8, 10, (27, 0)), 70); P.shell(p, ng(8, 10, (27, 0)), 70, ng(8, 4, (27, 0)), 76); face(p, ng(8, 4, (27, 0)), 76, "rim")
    for y in (8, 66): fl(p, "y", y, y + 2.4, 11.6, (27, 0), 8, 8)
    for a in (45, 135, 225, 315): x, z = 27 + 8 * math.cos(math.radians(a)), 8 * math.sin(math.radians(a)); p.box((x - 1.4, 4, z - 1.4), (x + 1.4, 9, z + 1.4), "iron", "worn")
    tube(p, [(27, 26, -24), (27, 40, -24), (27, 40, -8)], 4, "copper"); fl(p, "y", 27, 30, 6, (27, -24), 8, 6)          # cold gas up into the drum
    p.at("p3"); tube(p, [(27, 60, 6), (27, 60, 20), (-4, 60, 20), (-4, 60, 10)], 3.4, "copper")                                      # and to the compressor
    tube(p, [(-20, 52, 12), (-20, 52, 24), (-20, 26, 24)], 4, "copper"); fl(p, "y", 28, 31, 6, (-20, 24), 8, 6)          # hot gas down into the condenser
    p.at("p4"); p.box((25, 28, 25), (36, 44, 30), "brass", "frame"); p.box((26, 35, 30), (35, 42.6, 30.3), "lcd", "flat"); p.box((27, 30, 30), (29, 33, 30.8), "green", "flat"); p.box((32, 30, 30), (34, 33, 30.8), "red", "flat"); beam(p, (29, 26, 26), (32, 28, 29), PIPE, 1, 4)
    for s, nm in ((-1, "left"), (1, "right")):
        p = out[f"unit_train_{nm}"] = Part(); face(p, [(-1, -1), (1, -1), (1, 1), (-1, 1)], 0, "dark") if False else None
        for z in (-24, 24): loft(p, ng(8, 12, (z, 16)), 0, ng(8, 9.5, (z, 16)), s * 3, "x", "rim")
        if s < 0:   # from the shaft at the front up to the compressor
            p.box((2, 4, 28), (14, 14, 39), "iron", "frame"); cyl(p, "z", 38, 40, 3, (8, 8), "iron", 8); p.box((3, 14, 36.4), (13, 57, 39.4), "yellow", "worn"); p.box((3, 47, 0), (13, 57, 36.4), "yellow", "worn")
        else: cyl(p, "x", 0, 2, 5, (0, 52), "brass", 12)

    # ---- heat exchanger, 5 x 3 x 3: hot gas straight through the shell, a steam drum on top of it
    p = out["unit_exchanger"] = Part(); c = (8, 16)
    for x in (-24, 24): p.box((x - 6, 0, -14), (x + 6, 3, 23), "andesite", "frame"); beam(p, (x - 4, 3, -4), (x + 4, 9, 20), PIPE, 2, 4)
    p.at("p0"); P.shell(p, ng(8, 14, c), -34, ng(8, 14, c), 34, "x")
    for x in (-34, -24, 21, 31): fl(p, "x", x, x + 3, 15.6, c, 8, 8)
    for s in (-1, 1): loft(p, ng(8, 14, c), s * 34, ng(8, 11, c), s * 39.6, "x", "rim")
    p.at("p1"); P.shell(p, ng(8, 8, (0, 38)), -26, ng(8, 8, (0, 38)), 26, "x")
    for s in (-1, 1): loft(p, ng(8, 8, (0, 38)), s * 26, ng(8, 4, (0, 38)), s * 30, "x", "rim"); fl(p, "x", *sorted((s * 23, s * 26)), 9.4, (0, 38), 8, 8)
    for x in (-14, 0, 14): tube(p, [(x, 27, 4), (x, 33, 2)], 2.6, "copper"); tube(p, [(x + 6, 38, -7), (x + 6, 38, -13), (x + 6, 14, -13), (x + 6, 14, -5)], 2, "copper")
    cyl(p, "y", 44, 47.4, 4, (16, 0), "rim", 8); cyl(p, "z", -23, -4, 4, (-16, 8), "rim", 8); fl(p, "z", -14, -12, 5.4, (-16, 8), 8, 6)
    p.box((-6, 40, 7), (4, 47, 10), "brass", "frame"); p.box((-5, 41, 10), (3, 46, 10.3), "lcd", "flat"); p.box((-23, 45, -2), (-19, 47.6, 2), "red", "flat"); cyl(p, "y", 45, 46, 1.4, (-21, 0), "brass", 8)

    # ---- the cover on a big flange that small pipes end at; it lies back so the small flange stands out from it
    p = out["unit_nozzle_blind"] = Part(); p.box((-8, 0, -8), (8, 16, 1), "rim", "flat"); p.box((-13, -5, 1), (13, 21, 5), "rim", "flat")
    for a in (-10.6, 10.6):
        for b in (-10.6, 0, 10.6): P.hexa(p, "z", 5, 6, a, 8 + b, 1.3); b and P.hexa(p, "z", 5, 6, 0, 8 + b, 1.3)

    # ---- flanges, looking towards +z, the outer face at 8, the middle at height 8: the same rim as on the pipes that go there
    for nm, k in (("small", 1), ("big", 2)):
        p = out[f"unit_nozzle_{nm}"] = Part(); f, r, t = (5, 4, 2) if k == 1 else (13, 8, 4); tq, tf = P.tq, P.tf; c = V((0, 8, 0)); pt = lambda x, y, z: V((x, 8 + y, z))
        for z, s in ((8, 1), (8 - t, -1)): tq(p, tf(22, 22, 10, 10), [pt(-f, f, z), pt(f, f, z), pt(f, -f, z), pt(-f, -f, z)], V((0, 0, s)))
        for i in range(4):
            co, si = ((1, 0), (0, 1), (-1, 0), (0, -1))[i]; at = lambda a, b, z: pt(a * co - b * si, a * si + b * co, z); o = V((-si, co, 0))
            tq(p, tf(19, 22, 2, 10), [at(-f, f, 8 - t), at(-f, f, 8), at(f, f, 8), at(f, f, 8 - t)], o)
            tq(p, tf(0, 0, 8, 12), [at(-r, r, 8 - t), at(r, r, 8 - t), at(r, r, -8 - 8 * k), at(-r, r, -8 - 8 * k)], o)
            for a in (-1, 1):
                b = f - (1.2 if k == 1 else 2.4); x, y, _ = at(a * b, b, 0) if a > 0 else (0, 0, 0)
                if a > 0: P.hexa(p, "z", 8 - t - .6 * k, 8 + .3 * k, x, y, .7 * k)
        p = out[f"unit_nozzle_{nm}_ring"] = Part(); g = r + (.6 if k == 1 else 1)
        p.box((-g, 8 - g, 8 - t - 3 * k), (g, 8 + g, 8 - t - k), "ring", "worn")
