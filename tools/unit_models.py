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
        p.box((x - w / 2 - 1, y - 1, z - 1), (x + w / 2 + 1, y + h + 1, z + 1.2), "brass", "frame"); p.box((x - w / 2, y, z + 1.2), (x + w / 2, y + h * .45, z + 1.25), "yellow", "flat"); p.box((x - w / 2, y + h * .45, z + 1.2), (x + w / 2, y + h, z + 1.25), "amber", "flat")
        for i in (-1, 0, 1): p.box((x + i * w / 4 - .4, y, z + 1.2), (x + i * w / 4 + .4, y + h, z + 1.8), "dark", "flat")

    def rail(p, a, b, y):
        for h in (6, 12): p.box((min(a[0], b[0]) - .4, y + h, min(a[1], b[1]) - .4), (max(a[0], b[0]) + .4, y + h + .8, max(a[1], b[1]) + .4), "yellow", "flat")
        n = max(1, round(max(abs(a[0] - b[0]), abs(a[1] - b[1])) / 16))
        for i in range(n + 1): x, z = a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n; p.box((x - .5, y, z - .5), (x + .5, y + 12.8, z + .5), "yellow", "flat")

    # ---- column (3 x 3) and quench tower (5 x 5): sections of three blocks
    for name, r, n in (("column", 21, 12), ("quench", 36, 16)):
        def shell(plat):
            p = Part()
            for y in (0, 16, 32): cyl(p, "y", y, y + 16, r, (0, 0), "rim", n, ends=False)
            fl(p, "y", 0, 2.4, r + 2, (0, 0), n, n); fl(p, "y", 45.6, 48, r + 2, (0, 0), n, n)
            for o in (-3.2, 3.2): p.box((o - .5, 0, r + 1.6), (o + .5, 48, r + 2.6), "yellow", "flat")
            for y in range(4, 48, 8): p.box((-2.8, y, r + 1.7), (2.8, y + .8, r + 2.5), "yellow", "flat")
            cyl(p, "y", 0, 48, 3.4, (0, -r - 1), "rim", 8); fl(p, "y", 22, 25, 5.2, (0, -r - 1), 8, 6)
            if plat:
                ring(p, "y", 20, 21.4, r, r + 9, "rim", n=n); [ring(p, "y", 20 + h, 20.8 + h, r + 8, r + 9, "yellow", n=n) for h in (7, 13)]
                for i in range(n): a = math.radians(360 / n * i); x, z = (r + 8.4) * math.cos(a), (r + 8.4) * math.sin(a); p.box((x - .5, 21, z - .5), (x + .5, 34, z + .5), "yellow", "flat")
                hub(p, "x", r - 2, r + 4, 6, (28, 0) if False else (0, 33), 8)
            return p
        out[f"unit_{name}_mid"], out[f"unit_{name}_plat"] = shell(False), shell(True)
        if name == "quench":
            cyl(out["unit_quench_plat"], "y", 0, 48, 2.4, (-r - 5, 0), "copper", 8)
            p = out["unit_quench_spray"] = shell(False); ring(p, "y", 20, 25, r + 1, r + 5, "copper", n=n); cyl(p, "y", 0, 48, 2.4, (-r - 5, 0), "copper", 8)
        p = out[f"unit_{name}_base"] = Part(); half = r + 3 if r < 30 else r + 4; slab(p, (-half, 0, -half), (half, 4, half), "andesite"); loft(p, ng(n, r + 2.6), 4, ng(n, r + .4), 26, "y", "rim", ends=False)
        for x in (-1, 1):
            for z in (-1, 1): p.box((x * (half - 4) - 3, 4, z * (half - 4) - 3), (x * (half - 4) + 3, 20, z * (half - 4) + 3), "yellow", "frame"); p.box((x * (half - 4) - 1.4, 20, z * (half - 4) - 1.4), (x * (half - 4) + 1.4, 23, z * (half - 4) + 1.4), "white", "flat")
        p = out[f"unit_{name}_top"] = Part(); loft(p, ng(n, r), 0, ng(n, r * .82), 8, "y", "rim", ends=False); loft(p, ng(n, r * .82), 8, ng(n, r * .34), 13, "y", "rim")
        cyl(p, "y", 13, 20, 3.4, (0, 0), "rim", 8); p.box((-3.4, 18, -r - 4.4), (3.4, 24.8, 3.4), "iron", "flat"); cyl(p, "y", 0, 18, 3.4, (0, -r - 1), "rim", 8); p.box((-1, 24.8, -1), (1, 28, 1), "iron", "flat"); p.box((-1.8, 28, -1.8), (1.8, 32, 1.8), "red", "flat")

    # ---- cabin furnace: sections of three blocks along x, three deep, eleven high, burners under the floor
    W, H = 23, 16
    p = out["unit_furnace_mid"] = Part()
    for x in (-18, 18):
        for z in (-W + 4, W - 4): p.box((x - 3.5, 0, z - 3.5), (x + 3.5, 3, z + 3.5), "andesite", "flat"); beam(p, (x - 2, 3, z - 2), (x + 2, 30, z + 2), PIPE, 1, 4)
    slab(p, (-24, 30, -W), (24, 34, W)); slab(p, (-24, 34, -W + 1), (24, 100, W - 1))
    for x in (-14, 0, 14): cyl(p, "y", 16, 30, 4.4, (x, 0), "iron", 8); cyl(p, "y", 14, 17, 5.2, (x, 0), "brass", 8)
    for z in (-9, 9): cyl(p, "x", -24, 24, 2, (z, 11), "copper", 8)
    for x in (-24, 0):
        for z in (-W, W): beam(p, (x - 1.6, 30, z - 1.6), (x + 1.6, 102, z + 1.6), PIPE, 1, 4)
    for y in (54, 78, 99):
        for z in (-W, W): beam(p, (-24, y, z - 1.4), (24, y + 3, z + 1.4), PIPE, 0, 4)
    for x in (-12, 12): glow(p, x, 39, W - 1, 11, 10); glow(p, x, 64, W - 1, 4, 5); glow(p, x, 39, -W - .2, 0.1, .1) if False else None
    a = 13
    for s in (-1, 1): P.quad(p, P.skin("steel", 48, 16, "coat"), [V((-24, 101, s * (W - 1))), V((24, 101, s * (W - 1))), V((24, 126, s * a)), V((-24, 126, s * a))], V((0, 1, s * 2)))
    for x in (-24, -12, 0, 12):
        for s in (-1, 1):
            for k in range(5): t = k / 5 + .1; z = s * (W - 1 + (a - W + 1) * t); y = 101 + 25 * t; p.box((x - 1.2, y - 3, z - 1.8), (x + 1.2, y + 3, z + 1.8), "iron", "flat")
    slab(p, (-24, 126, -a), (24, 172, a)); slab(p, (-24, 172, -a - 1.5), (24, 176, a + 1.5))
    for x in (-24, -8, 8): beam(p, (x - 1.4, 126, a - 1), (x + 1.4, 173, a + 1.5), PIPE, 1, 4)
    slab(p, (-24, 100, W), (24, 101.6, W + 10)); rail(p, (-23.5, W + 9.4), (23.5, W + 9.4), 101.6)
    for s, nm in ((-1, "left"), (1, "right")):  # the walls at the ends; what goes in on the left comes out on the right
        p = out[f"unit_furnace_{nm}"] = Part(); q = lambda x: [V((x, 34, -W + 1)), V((x, 34, W - 1)), V((x, 100, W - 1)), V((x, 126, a)), V((x, 126, -a)), V((x, 100, -W + 1))]
        x = s * .2; P.quad(p, P.skin("steel", 24, 24, "coat"), [q(x)[2], q(x)[3], q(x)[4], q(x)[5]], V((s, 0, 0)))
        for z in (-W, W): beam(p, (s * 1.4 - 1.6, 30, z - 1.6), (s * 1.4 + 1.6, 102, z + 1.6), PIPE, 1, 4)
        for y in (54, 78, 99): beam(p, (s * 1.2 - 1.2, y, -W), (s * 1.2 + 1.2, y + 3, W), PIPE, 2, 4)
        for y in (134, 142, 150, 158, 166):
            for z in (-7, 0, 7): cyl(p, "x", *sorted((0, s * 5)), 2, (z, y), "copper", 8)
        if s > 0: cyl(p, "x", 0, 12, 7, (0, 66), "rim", 12); fl(p, "x", 9, 12, 9.4, (0, 66), 12, 10); tube(p, [(0, 146, 12), (8, 146, 12), (8, 84, 12), (0, 84, 12)], 2.2)
        else: cyl(p, "x", -13, -5, 4.4, (0, 150), "rim", 8); fl(p, "x", -13, -10.6, 6.4, (0, 150), 8, 8)
    p = out["unit_furnace_stack"] = Part(); sq = lambda w, d: [(-w, -d), (w, -d), (w, d), (-w, d)]; loft(p, sq(22, a), 176, sq(9, 9), 192, "y", "rim"); 
    for y in range(192, 320, 16): cyl(p, "y", y, y + 16, 9, (0, 0), "rim", 12, ends=False)
    for y in (192, 224, 256, 288): fl(p, "y", y, y + 2, 11, (0, 0), 12, 8)
    ring(p, "y", 316, 320, 7, 11, "rim"); face(p, ng(12, 8), 317, "dark")

    # ---- cooling tower: cells of 4 x 5 blocks, 7 high, with a fan on each
    C, D = 32, 39
    p = out["unit_cooling_mid"] = Part(); slab(p, (-C, 0, -D - 1), (C, 9, D + 1), "andesite"); face(p, [(-C, -D), (C, -D), (C, D), (-C, D)], 9.05, "blue"); slab(p, (-C, 9, -D + 8), (C, 74, D - 8), "dark")
    for z in (-D, D): beam(p, (-C - 2, 6, z - 2), (-C + 2, 100, z + 2), PIPE, 1, 4)
    for s in (-1, 1):
        for y in range(16, 74, 9):
            q = [V((-C + 2, y, s * (D - 6))), V((C, y, s * (D - 6))), V((C, y + 8, s * D)), V((-C + 2, y + 8, s * D))]
            P.quad(p, P.skin("andesite", 60, 8, "coat"), q, V((0, -s, s))); P.quad(p, P.skin("andesite", 60, 8, "coat"), [q[1], q[0], q[3], q[2]], V((0, s, -s)))
        for i in range(9): x = -C + 5 + i * 6.6; p.box((x, 10, s * (D - 8.6) - .3), (x + 1, 72, s * (D - 8.6) + .3), "blue", "flat")
        slab(p, (-C, 76, s * D - .6 if s > 0 else -D - .6), (C, 97, D + .6 if s > 0 else -D + .6)); beam(p, (-C, 85, s * (D + .8) - .8), (C, 87, s * (D + .8) + .8), PIPE, 0, 4); rail(p, (-C + .5, s * (D - .6)), (C - .5, s * (D - .6)), 100)
    slab(p, (-C, 97, -D - 1), (C, 100, D + 1)); q = lambda r: ng(16, r); loft(p, q(28), 100, q(24), 108, "y", "rim", ends=False, inside="dark"); loft(p, q(24), 108, q(28), 124, "y", "rim", ends=False, inside="dark"); ring(p, "y", 123, 125, 26.5, 29, "yellow", n=16); face(p, q(24.4), 103, "dark")
    cyl(p, "y", 9, 92, 4, (8, D + 5), "rim", 8); fl(p, "y", 46, 49, 6, (8, D + 5), 8, 8); p.box((4, 86, D), (12, 94, D + 9), "iron", "frame"); cyl(p, "x", -C, C, 4.4, (D + 5, 12), "rim", 8)
    for s, nm in ((-1, "left"), (1, "right")):
        p = out[f"unit_cooling_{nm}"] = Part(); slab(p, *((lambda x: ((min(x), 9, -D), (max(x), 97, D)))((0, s * 1.4)))); rail(p, (s * .8, -D + .6), (s * .8, D - .6), 100)
        for z in (-D, D): beam(p, (s * 1.6 - 2, 6, z - 2), (s * 1.6 + 2, 100, z + 2), PIPE, 1, 4)
        fl(p, "x", *sorted((0, s * 3)), 7, (D + 5, 12), 8, 8)
    p = out["unit_cooling_fan"] = Part(); cyl(p, "y", 108, 119, 4.4, (0, 0), "yellow", 8)
    for b in range(6):
        t = math.radians(60 * b); u = V((math.cos(t), 0, math.sin(t))); w = V((-math.sin(t), 0, math.cos(t))); c = V((0, 114, 0)); q = [c + u * 4 + w * -3 + V((0, 2, 0)), c + u * 23 + w * -3.6 + V((0, 2, 0)), c + u * 23 + w * 3.2 - V((0, 1.6, 0)), c + u * 4 + w * 3 - V((0, 1.6, 0))]
        P.quad(p, P.skin("oldbrass", 19, 7, "coat"), q, V((0, 1, 0))); P.quad(p, P.skin("oldbrass", 19, 7, "coat"), [q[1], q[0], q[3], q[2]], V((0, -1, 0)))

    # ---- chiller: 3 wide, 2 deep, 2 high: compressor, two drums, a gauge board
    p = out["unit_chiller"] = Part(); slab(p, (-23, 0, -15), (23, 4, 15), "andesite")
    cyl(p, "x", -22, 22, 7, (-7, 12), "rim", 12); [fl(p, "x", x, x + 2.4, 9, (-7, 12), 12, 10) for x in (-22, 19.6)]; cyl(p, "x", -20, 20, 5, (-7, 26), "rim", 12); [fl(p, "x", x, x + 2.4, 7, (-7, 26), 12, 8) for x in (-20, 17.6)]
    p.box((-12, 4, 2), (12, 8, 14), "iron", "frame"); cyl(p, "z", 1, 13, 8, (0, 16), "rim", 12); cyl(p, "z", 13, 16, 3, (0, 8), "iron", 8); tube(p, [(6, 22, 8), (12, 22, 8), (12, 26, -2)], 2); tube(p, [(-6, 20, 8), (-14, 20, 8), (-14, 14, 0)], 2)
    p.box((15, 4, 8), (22, 26, 13), "brass", "frame"); p.box((16, 15, 13), (21, 24, 13.3), "lcd", "flat"); p.box((16.5, 9, 13), (18, 11, 13.6), "green", "flat"); p.box((19, 9, 13), (20.5, 11, 13.6), "red", "flat")
