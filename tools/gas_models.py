"""Shapes of the oil field and the gas plant: separator, amine and glycol towers, turboexpander, cold box, LNG tank, vaporizer, blender, frac pump, water treatment, and the
drilling rig, wellhead and casing. Units as in unit_models.py (y up from the ground, front to +z); the last ones are blocks, measured from their middle. Called by plant_models.py."""
import math


def add(out, P):
    Part, V, cyl, fl, ring, loft, ng, hub, beam, tube, wheel = P.Part, P.V, P.cyl, P.fl, P.ring, P.loft, P.ng, P.hub, P.beam, P.tube, P.wheel
    PIPE = "steel_pipes"

    def tube(p, pts, r, mat):
        """round pipe from point to point, one direction after the other"""
        for a, b in zip(pts, pts[1:]):
            at = list(a)
            for k in sorted(range(3), key=lambda k: -abs(b[k] - a[k])):
                if abs(b[k] - at[k]) < .01: continue
                lo, hi = sorted((at[k], b[k])); c = {0: (at[2], at[1]), 1: (at[0], at[2]), 2: (at[0], at[1])}[k]
                cyl(p, "xyz"[k], lo - r * .8, hi + r * .8, r, c, mat, 8); at[k] = b[k]

    def skid(p, w, d):
        p.box((-w, 0, -d), (w, 4, d), "andesite", "frame")

    def upright(p, x, z, r, y0, y1, bands=()):
        """a tower with a round head and rings where its shells meet"""
        P.shell(p, ng(8, r + 1.6, (x, z)), y0, ng(8, r, (x, z)), y0 + 12); P.shell(p, ng(8, r, (x, z)), y0 + 12, ng(8, r, (x, z)), y1)
        P.shell(p, ng(8, r, (x, z)), y1, ng(8, r * .72, (x, z)), y1 + 5); P.shell(p, ng(8, r * .72, (x, z)), y1 + 5, ng(8, r * .25, (x, z)), y1 + 8); P.face(p, ng(8, r * .25, (x, z)), "y", y1 + 8, "rim", 1)
        for y in bands: fl(p, "y", y, y + 2.4, r + 1.6, (x, z), 8, 8)

    def drum(p, y, z, r, x0, x1, legs=()):
        """a lying vessel with dished ends"""
        P.shell(p, ng(8, r, (z, y)), x0 + 4, ng(8, r, (z, y)), x1 - 4, "x")
        for a, b in ((x0 + 4, x0), (x1 - 4, x1)): loft(p, ng(8, r, (z, y)), a, ng(8, r * .7, (z, y)), b, "x", "rim")
        for x in (x0 + 4, x1 - 6.4): fl(p, "x", x, x + 2.4, r + 1.4, (z, y), 8, 8)
        for x in legs: beam(p, (x - 3, 4, z - r * .8), (x + 3, y - r * .7, z + r * .8), PIPE, 2, 4)

    def board(p, x, y, z, w=9, h=11):
        p.box((x - w / 2, y, z - 2), (x + w / 2, y + h, z + 1), "brass", "frame"); p.box((x - w / 2 + 1, y + 3, z + 1), (x + w / 2 - 1, y + h - 1, z + 1.3), "lcd", "flat"); p.box((x - 2, y + 1, z + 1), (x - .6, y + 2.2, z + 1.5), "green", "flat"); p.box((x + .6, y + 1, z + 1), (x + 2, y + 2.2, z + 1.5), "red", "flat")

    def ladder(p, x, z, y0, y1):
        for o in (-3.2, 3.2): p.box((x + o - .5, y0, z), (x + o + .5, y1, z + 1), "yellow", "worn")
        for y in range(int(y0) + 4, int(y1), 8): p.box((x - 2.8, y, z + .1), (x + 2.8, y + .8, z + .9), "yellow", "worn")

    def deck(p, x, z, y, ri, ro):
        a, b = ng(8, ri, (x, z)), ng(8, ro, (x, z))
        for i in range(8):
            q = [V((c[0], y, c[1])) for c in (a[i], a[(i + 1) % 8], b[(i + 1) % 8], b[i])]; P.quad(p, P.tex("iron", "grate", max(4, round(math.dist(b[i], b[(i + 1) % 8]))), max(4, round(ro - ri))), q, V((0, 1, 0))); P.quad(p, P.tex("iron", "grate", max(4, round(math.dist(b[i], b[(i + 1) % 8]))), max(4, round(ro - ri))), q[::-1], V((0, -1, 0)))
        for h in (0, 6, 12): ring(p, "y", y + h - .4, y + h + .5, ro - .6, ro + .4, "yellow" if h else "rim", (x, z), n=8)
        for i in range(8): c = b[i]; p.box((c[0] - .5, y, c[1] - .5), (c[0] + .5, y + 12.4, c[1] + .5), "yellow", "worn")

    # ---- separator, 5 x 3 x 4
    p = out["unit_separator"] = Part(); skid(p, 38, 20); drum(p, 26, 0, 15, -38, 38, (-22, 22))
    cyl(p, "y", 38, 50, 5, (18, 0), "rim", 8); tube(p, [(18, 50, 0), (18, 56, 0), (30, 56, 0)], 3.6, "steel" if False else "copper"); fl(p, "y", 44, 46, 6.4, (18, 0), 8, 6)
    cyl(p, "y", 38, 46, 3, (-18, 0), "brass", 8); wheel(p, (-18, 48, 0), 5)
    p.box((-9, 16, 14), (-6, 38, 16.6), "brass", "frame"); p.box((-8.4, 18, 16.6), (-6.6, 30, 16.8), "amber", "flat"); p.box((-8.4, 30, 16.6), (-6.6, 36, 16.8), "white", "flat")  # level glass
    board(p, 6, 18, 18); tube(p, [(16, 14, -4), (16, 9, -4), (16, 9, -12)], 3, "copper"); tube(p, [(26, 14, 0), (30, 20, 0)], 3, "copper")

    # ---- amine tower, 5 x 3 x 12: the tall one takes the acid out of the gas, the other boils it out of the amine again
    p = out["unit_amine"] = Part(); skid(p, 39, 23); upright(p, -20, 0, 13, 4, 172, (52, 100, 148)); upright(p, 20, 0, 11, 4, 124, (46, 90))
    ladder(p, -20, 14.2, 6, 176); deck(p, -20, 0, 150, 13, 20); ladder(p, 20, 12.2, 6, 104); deck(p, 20, 0, 102, 11, 18)
    tube(p, [(-20, 180, 0), (-20, 186, 0), (-34, 186, -6), (-34, 186, -17), (-34, 24, -17), (-32, 24, -14)], 3, "copper"); tube(p, [(20, 132, 0), (20, 138, 0), (36, 138, 0), (36, 28, 0), (32, 24, 8)], 3, "copper"); tube(p, [(36, 40, 0), (36, 24, -10), (32, 24, -14)], 3, "copper")
    tube(p, [(-8, 14, 0), (0, 14, 0), (0, 108, 0), (10, 108, 0)], 2.4, "copper"); tube(p, [(10, 18, 6), (2, 18, 8), (2, 140, 8), (-10, 140, 4)], 2.4, "copper")
    drum(p, 14, 15, 7, -4, 22); cyl(p, "z", -22, -8, 4, (0, 14), "rim", 8); board(p, -4, 24, 20); p.box((-36, 16, 12), (-28, 30, 22), "rim", "coat")

    # ---- glycol tower, 3 x 3 x 9
    p = out["unit_glycol"] = Part(); skid(p, 23, 23); upright(p, 0, 0, 14, 4, 122, (46, 90)); ladder(p, 0, 15.2, 6, 104); deck(p, 0, 0, 100, 14, 21)
    tube(p, [(0, 130, 0), (0, 136, 0), (19, 136, 0), (19, 24, 0)], 3, "copper"); drum(p, 13, -16, 6, -20, 20); tube(p, [(12, 18, -16), (12, 70, -16), (8, 70, -10)], 2.4, "copper"); board(p, 13, 20, 19, 8, 10); p.box((-20, 14, 8), (-12, 32, 21), "rim", "coat")

    # ---- turboexpander, 4 x 2 x 3: two wheels on one shaft
    p = out["unit_expander"] = Part(); skid(p, 30, 15)
    for x, s in ((-14, -1), (14, 1)):
        ring(p, "x", x - 6, x + 6, 0.1, 13, "rim", (0, 24), n=12); fl(p, "x", x - 7, x - 5, 14.4, (0, 24), 12, 12); fl(p, "x", x + 5, x + 7, 14.4, (0, 24), 12, 12); loft(p, ng(8, 9, (0, 24)), x + s * 6, ng(8, 5, (0, 24)), x + s * 14, "x", "copper")
        cyl(p, "y", 34, 42, 5, (x, -4), "rim", 8); fl(p, "y", 41, 43, 6.6, (x, -4), 8, 6); beam(p, (x - 4, 4, -9), (x + 4, 13, 9), PIPE, 2, 4)
    tube(p, [(-14, 43, -4), (-14, 47, -4), (14, 47, -4), (14, 43, -4)], 3, "copper"); cyl(p, "x", -8, 8, 6, (0, 24), "brass", 12); cyl(p, "z", 4, 16, 3, (8, 8), "iron", 8); p.box((2, 4, 4), (14, 15, 13), "iron", "frame"); board(p, -10, 5, 13, 8, 10)

    # ---- cold box, 5 x 5 x 8: a tall insulated box full of coils
    p = out["unit_coldbox"] = Part(); p.box((-39, 0, -39), (39, 4, 39), "andesite", "frame"); p.box((-34, 4, -34), (34, 118, 34), "white", "coat")
    for x in (-34, 34):
        for z in (-34, 34): beam(p, (x - 2, 4, z - 2), (x + 2, 120, z + 2), PIPE, 1, 4)
    for y in (4, 40, 78, 116):
        for s in (-34, 34): beam(p, (-34, y, s - 2), (34, y + 4, s + 2), PIPE, 0, 4); beam(p, (s - 2, y, -34), (s + 2, y + 4, 34), PIPE, 2, 4)
    for y in (12, 50, 88):
        for x in (-18, 0, 18): p.box((x - 7, y, 34), (x + 7, y + 22, 34.8), "blue" if x == 0 and y == 50 else "white", "bolt")
    for s in (-1, 1):
        for z in (-18, 18): cyl(p, "x", *sorted((s * 34, s * 38)), 7, (z, 60), "rim", 8); fl(p, "x", *sorted((s * 37, s * 39)), 8.4, (z, 60), 8, 8); tube(p, [(s * 38, 60, z), (s * 38, 30, z), (s * 34, 24, 0)], 2.6, "copper")
    ladder(p, 26, 35, 6, 128); beam(p, (-34, 120, -34), (34, 122, 34), PIPE, 0, 4); [cyl(p, "y", 122, 126 + i * 2, 5, (-18 + 18 * i, -8), "rim", 8) for i in range(3)]; tube(p, [(-18, 126, -8), (-18, 127.4, 10), (18, 127.4, 10), (18, 127, -8)], 1.8, "copper")
    for h in (6, 12):
        for s in (-33.5, 33.5): p.box((-34, 122 + h * .45, s - .4), (34, 122.7 + h * .45, s + .4), "yellow", "worn"); p.box((s - .4, 122 + h * .45, -34), (s + .4, 122.7 + h * .45, 34), "yellow", "worn")
    p.box((-12, 4, 34), (12, 15, 39), "iron", "frame"); cyl(p, "z", 38, 40, 3, (0, 8), "iron", 8); board(p, -26, 14, 37, 10, 13)

    # ---- LNG tank, 7 x 7, sections of three: white, round, on a thick floor
    n, r = 16, 51; wall = lambda p, y0, y1, r0=r, r1=r: P.shell(p, ng(n, r0), y0, ng(n, r1), y1)
    for nm in ("mid", "plat"):
        p = out["unit_lngtank_" + nm] = Part(); q0 = ng(n, r); loft(p, q0, 0, q0, 48, "y", "white", ends=False)
        for y in (0, 45.6): ring(p, "y", y, y + 2.4, r, r + 1.4, "rim", n=n)
        ladder(p, 0, r + 1.2, 0, 48)
        for i in range(0, n, 4): c = ng(n, r + 1.5)[i]; p.box((c[0] - 1, 0, c[1] - 1), (c[0] + 1, 48, c[1] + 1), "rim", "worn")
        if nm == "plat": ring(p, "y", 22, 25, r, r + 1.2, "blue", n=n)
    p = out["unit_lngtank_base"] = Part(); p.box((-55, 0, -55), (55, 5, 55), "andesite", "frame"); ring(p, "y", 5, 9, r - 4, r + 3, "andesite", n=n)
    for x in (-1, 1):
        for z in (-1, 1): p.box((x * 51 - 3, 5, z * 51 - 3), (x * 51 + 3, 22, z * 51 + 3), "yellow", "worn")
    p = out["unit_lngtank_top"] = Part(); q = ng(n, r); loft(p, q, 0, ng(n, r * .86), 9, "y", "white", ends=False); loft(p, ng(n, r * .86), 9, ng(n, r * .5), 19, "y", "white", ends=False); loft(p, ng(n, r * .5), 19, ng(n, 6), 23, "y", "white", ends=False); cyl(p, "y", 22, 30, 6, (0, 0), "rim", 8); fl(p, "y", 29, 31, 8, (0, 0), 8, 8)
    for h in (6, 12): ring(p, "y", h, h + .8, r, r + .9, "yellow", n=n)
    for c in ng(n, r + .4): p.box((c[0] - .5, 0, c[1] - .5), (c[0] + .5, 12.8, c[1] + .5), "yellow", "worn")
    tube(p, [(0, 28, 0), (0, 28, -50), (0, 0, -54)], 2.6, "copper"); [cyl(p, "y", 14, 24, 2.4, (x, 20), "red", 8) for x in (-8, 8)]

    # ---- vaporizer, 4 x 2 x 3: panels of finned tubes the water runs down on
    p = out["unit_vaporizer"] = Part(); skid(p, 30, 15); p.box((-26, 4, -12), (26, 10, 12), "blue", "coat")
    for z in (-6, 6):
        for i in range(9): x = -22 + i * 5.5; cyl(p, "y", 10, 38, 1.6, (x, z), "white", 6); p.box((x - .3, 11, z - 3), (x + .3, 37, z + 3), "white", "flat")
        cyl(p, "x", -26, 26, 3, (z, 11), "rim", 8); cyl(p, "x", -26, 26, 3, (z, 40), "rim", 8)
    for x in (-26, 26): beam(p, (x - 2, 4, -9), (x + 2, 43, -5), PIPE, 1, 4); beam(p, (x - 2, 4, 5), (x + 2, 43, 9), PIPE, 1, 4); tube(p, [(x, 11 if x < 0 else 40, 6), (x, 24, 0)], 2.4, "copper")
    p.box((-20, 42, -8), (20, 45, 8), "blue", "coat"); board(p, 0, 14, 13, 9, 10)

    # ---- blender, 4 x 2 x 3: sand goes up a screw into a tub of water
    p = out["unit_blender"] = Part(); skid(p, 30, 15)
    sq = lambda w, d, x=0, z=0: [(x - w, z - d), (x + w, z - d), (x + w, z + d), (x - w, z + d)]
    loft(p, sq(4, 4, -18), 10, sq(11, 12, -18), 30, "y", "yellow", ends=False, inside="dark"); loft(p, sq(11, 12, -18), 30, sq(11, 12, -18), 36, "y", "yellow", ends=False, inside="dark"); P.face(p, sq(10.6, 11.6, -18), "y", 31, "sand" if "sand" in P.RAMP else "wood", 1)
    for x in (-27, -9):
        for z in (-10, 10): p.box((x - 1, 4, z - 1), (x + 1, 32, z + 1), "iron", "worn")
    ring(p, "y", 4, 26, 10, 12, "rim", (14, 0), n=12); P.face(p, ng(12, 10, (14, 0)), "y", 20, "blue", 1); cyl(p, "y", 20, 40, 1.4, (14, 0), "iron", 8); p.box((8, 38, -5), (20, 46, 5), "brass", "frame")
    for s in (0,):  # the screw
        loft(p, ng(8, 3.4, (0, 9)), -18, ng(8, 3.4, (0, 34)), 10, "x", "copper")
    p.box((-4, 26, -4), (4, 27, 4), "iron", "flat") if False else None
    beam(p, (24, 4, -2), (28, 40, 2), PIPE, 1, 4); beam(p, (18, 38, -2), (28, 42, 2), PIPE, 0, 4); board(p, -2, 5, 13, 8, 10); p.box((2, 4, 6), (12, 13, 14), "iron", "frame"); cyl(p, "z", 13, 16, 3, (8, 8), "iron", 8)

    # ---- frac pump, 5 x 2 x 3: a trailer with an engine and a three-cylinder pump
    p = out["unit_fracpump"] = Part(); p.box((-38, 9, -11), (38, 13, 11), "iron", "frame")
    for x in (-26, -14, 26):
        for z in (-1, 1): cyl(p, "z", *sorted((z * 8, z * 13.5)), 7, (x, 7), "dark", 12); cyl(p, "z", *sorted((z * 13.5, z * 14.2)), 3.4, (x, 7), "iron", 8)
    p.box((-37, 13, -10), (-8, 34, 10), "red", "coat"); [p.box((-34 + i * 5, 17, 10), (-31 + i * 5, 30, 10.6), "dark", "flat") for i in range(5)]; p.box((-36, 34, -8), (-10, 37, 8), "iron", "frame"); cyl(p, "y", 37, 45, 2, (-30, -4), "iron", 8); cyl(p, "y", 37, 45, 2, (-24, -4), "iron", 8)
    ring(p, "x", -8, -3, 0.1, 10, "yellow", (0, 24), n=12); cyl(p, "x", -3, 4, 3, (0, 22), "iron", 8); p.box((4, 13, -9), (18, 32, 9), "yellow", "frame")
    for z in (-6, 0, 6): cyl(p, "x", 18, 26, 2.6, (z, 22), "brass", 8); p.box((26, 14, z - 2.6), (34, 30, z + 2.6), "rim", "bolt"); cyl(p, "y", 30, 34, 1.8, (30, z), "brass", 6)
    cyl(p, "z", -11, 11, 3, (30, 35), "rim", 8); tube(p, [(30, 35, 8), (37, 35, 6), (37, 10, 0)], 2.4, "copper"); tube(p, [(-38, 8, 0), (-10, 8, 0), (28, 8, 0), (28, 14, 0)], 2.4, "copper"); board(p, 11, 32, 6, 9, 10); p.box((-6, 4, 6), (6, 12, 14), "iron", "frame"); cyl(p, "z", 13, 16, 3, (0, 8), "iron", 8)

    # ---- water treatment, 4 x 2 x 3: two filters and a settling tank
    p = out["unit_treatment"] = Part(); skid(p, 30, 15)
    for x in (4, 20): upright(p, x, 0, 7.4, 4, 34, (14, 28)); tube(p, [(x, 42, 0), (x, 45, 0), (x + 8 if x < 10 else 28, 45, 0)], 2, "copper")
    ring(p, "y", 4, 30, 10.5, 12.5, "rim", (-16, 0), n=12); P.face(p, ng(12, 10.6, (-16, 0)), "y", 25, "blue", 1); ring(p, "y", 28, 30.6, 12, 13.4, "yellow", (-16, 0), n=12); p.box((-28, 30, -2), (-4, 32, 2), "iron", "frame"); cyl(p, "y", 24, 40, 1.4, (-16, 0), "iron", 8); p.box((-20, 38, -4), (-12, 44, 4), "brass", "frame")
    tube(p, [(28, 45, 0), (28, 24, 0)], 2, "copper"); tube(p, [(-5, 12, 0), (0, 12, 0)], 2.4, "copper"); board(p, 12, 5, 13, 8, 10); p.box((2, 4, 6), (7, 13, 14), "iron", "frame"); cyl(p, "z", 13, 16, 3, (8, 8), "iron", 8)

    # ---- blocks: rotary table of the rig, its string and bit; wellhead; casing
    p = out["drilling_rig"] = Part(); p.box((-8, -8, -8), (8, -5, 8), "iron", "frame")
    for x in (-1, 1):
        for z in (-1, 1): p.box((x * 6.6 - 1.4, -5, z * 6.6 - 1.4), (x * 6.6 + 1.4, 4, z * 6.6 + 1.4), "yellow", "worn")
    p.box((-8, 4, -8), (8, 6, 8), "iron", "frame"); p.box((-5, -5, -8), (5, 3, -4), "brass", "frame"); p.box((-5, -5, 4), (5, 3, 8), "brass", "frame"); p.box((-3.4, -3, 8), (3.4, 2, 8.3), "lcd", "flat")
    p = out["drilling_table"] = Part(); cyl(p, "y", 5.8, 7.4, 6.4, (0, 0), "red", 12); p.box((-2.6, 7.4, -2.6), (2.6, 9, 2.6), "brass", "frame"); [p.box((x * 4.6 - .8, 7.3, z * 4.6 - .8), (x * 4.6 + .8, 8, z * 4.6 + .8), "yellow", "flat") for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1))]
    p = out["drill_string"] = Part(); cyl(p, "y", -8, 8, 1.8, (0, 0), "iron", 8); cyl(p, "y", -1.6, 1.6, 2.6, (0, 0), "brass", 8)
    p = out["drill_tip"] = Part(); cyl(p, "y", -1, 5, 2.6, (0, 0), "iron", 8); [cyl(p, "y", -5, 0, 1.7, (1.9 * math.cos(a), 1.9 * math.sin(a)), "brass", 6) for a in (0, 2.09, 4.19)]
    p = out["well_casing"] = Part(); cyl(p, "y", -8, 8, 3.6, (0, 0), "rim", 8); fl(p, "y", 6, 8, 4.8, (0, 0), 8, 6)
    p = out["wellhead"] = Part(); fl(p, "y", -8, -6, 6.4, k=8); cyl(p, "y", -6, 6, 3.4, mat="rim"); fl(p, "y", 4, 6.4, 5.4, k=6)
    for a, m in (("x", "rim"), ("z", "rim")):
        cyl(p, a, -6.6, 6.6, 2.6, mat=m); [fl(p, a, *sorted((s * 6.4, s * 8)), 4, k=6) for s in (-1, 1)]; [P.face(p, ng(12, 2.2), a, s * 8.05, "dark", s) for s in (-1, 1)]
    for s, a in ((-1, "x"), (1, "x")): cyl(p, "y", 2, 5, 1, (s * 5, 0), "brass", 6)
    wheel(p, (0, 0, 5), 0.1) if False else None
    for s in (-1, 1): cyl(p, "y", 4.6, 5.6, 2.6, (s * 5, 0), "red", 8); cyl(p, "y", 2, 4.6, .7, (0, s * 5), "brass", 6); cyl(p, "y", 4.6, 5.6, 2.6, (0, s * 5), "red", 8)
    cyl(p, "y", 6.4, 8, 2, mat="iron")
