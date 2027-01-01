"""Shapes of the big units (column, quench tower, cabin furnace, cooling cell, chiller), one part for each section. Called by plant_models.py.
x is to the right, y up from the ground, z towards the front, in pixels; a section is centred on x and z."""
import math


NEW = True
# where doors are, for looking at pictures without the game; the game has it in unit/Site.java: block to the right, up, side, blocks tall, inset, pixels to the right
WAYS = {"coldbox": (3, 0, "F", 2, 4, 3), "cooling": (2, 0, "B", 2, 7, 0)}


def bent(P, p, pts, r, mat, R=None, seg=2, n=8):
    """round pipe from point to point with round bends. Its ends are open: they have to go into something or get a flange"""
    V = P.V; pts = [V(q) for q in pts]; R = R or r * 1.8; path = []
    unit = lambda v: v / v.length
    for i, q in enumerate(pts):
        if i in (0, len(pts) - 1): d = unit(pts[1] - pts[0]) if i == 0 else unit(pts[-1] - pts[-2]); path.append((q, d)); continue
        a, b = pts[i - 1] - q, pts[i + 1] - q; k = min(R, a.length * (.5 if i > 1 else .98), b.length * (.5 if i < len(pts) - 2 else .98)); a, b = q + unit(a) * k, q + unit(b) * k
        for j in range(seg + 1): t = j / seg; path.append((a * (1 - t) ** 2 + q * (2 * t * (1 - t) * 1.17) + q * (-.17 * 2 * t * (1 - t)) + b * t ** 2, unit((q - a) * (1 - t) + (b - q) * t)))
    u = V((0, 1, 0)) if abs(path[0][1][1]) < .7 else V((1, 0, 0)); old = None
    for q, d in path:
        u = unit(u - d * float(u.dot(d))); w = d.cross(u); now = [q + u * x + w * y for x, y in P.ng(n, r)]
        if old and (q - old[0]).length > .05:
            c = (q + old[0]) / 2; L = max(1, round((q - old[0]).length))
            for i in range(n): f = [old[1][i], old[1][(i + 1) % n], now[(i + 1) % n], now[i]]; P.quad(p, P.skin(mat, max(1, round(r * .83)), L, "coat"), f, sum(f, V((0, 0, 0))) / 4 - c)
        old = (q, now)
    return p


def split(all_, P):
    """what is drawn by itself: the inside of the cooling tower, and round things that stand upright, which must not be squeezed with their section"""
    for name, marks in {"cooling": {"in": "in", "round": "ring"}, "train": {"p2": "drum"}}.items():
        mid = all_[f"unit_{name}_mid"]; gone = []
        for m, n in marks.items(): all_[f"unit_{name}_{n}"] = p = mid.piece(m); gone += [id(f) for f in p.f]
        rest = all_[f"unit_{name}_mid"] = P.Part(); rest.f = [f for f in mid.f if id(f) not in gone]


def opened(p, P):
    """the first section of a cooling tower with a hole in the back where the door is"""
    out = P.Part(); gap = [((1, 0, 0), 0), ((-1, 0, 0), -16)]
    for planes in ([((-1, 0, 0), 0)], [((1, 0, 0), 16)], [*gap, ((0, 1, 0), 36)], [*gap, ((0, -1, 0), -1.6), ((0, 0, -1), 20)], [*gap, ((0, 0, 1), -20), ((0, -1, 0), -36)]): out.f += P.clip(p, planes).f
    return out


def add(out, P):
    Part, V, cyl, fl, ring, loft, ng, hub, beam, tube = P.Part, P.V, P.cyl, P.fl, P.ring, P.loft, P.ng, P.hub, P.beam, P.tube
    PIPE = "steel_pipes"; pipe = lambda p, pts, r, mat="copper", **k: bent(P, p, pts, r, mat, **k)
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
        p = out[t + "deck"] = Part(); ring(p, "y", 4.06, 5.4, r, r + 9, "rim", n=n); deck(p, 5.5, r, r + 8, n)  # not on the pipes' own height, or the two flicker
        # its railing is a part of its own: it stops where the walkway goes out round a pipe
        p = out[t + "rail"] = Part(); [ring(p, "y", 4 + h, 4.8 + h, r + 8, r + 9, "yellow", n=n) for h in (7, 13)]
        for i in range(n): a = math.radians(360 / n * (i + .5)); k = (r + 8.4) / math.cos(math.pi / n); x, z = k * math.cos(a), k * math.sin(a); p.box((x - .5, 5, z - .5), (x + .5, 18, z + .5), "yellow", "worn")
        for x in {3: (1,), 4: (1, 2), 5: (1, 2, 3)}[w]:  # the bay: the walkway carried on to a block out, in front of this block and of the ones beside it
            h = w * 8; a = x * 16 - h; far, lift = -h - 16, x * .02  # two of them side by side do not flicker
            p = out[f"{t}bay-cell_{x}"] = Part()
            edge = lambda u: -min(r + 9, (r + 9) * math.sqrt(2) - abs(u)); turn = (r + 9) * (math.sqrt(2) - 1)  # where the walkway beside it runs
            for x0, x1 in ((a - 16, a), (a, a + 16), (a + 16, a + 32)):
                cuts = [x0, *[c for c in (-turn, turn) if x0 < c < x1], x1]
                for u, v in zip(cuts, cuts[1:]):
                    near = (edge(u), edge(v))
                    for y, up in ((5.5 + lift, 1), (4.06 + lift, -1)): P.quad(p, P.tex("iron", "grate", max(4, round(v - u)), 16), [V((u, y, far)), V((v, y, far)), V((v, y, near[1])), V((u, y, near[0]))], V((0, up, 0)))
                p.box((x0, 4.06 + lift, far), (x1, 5.4 + lift, far + 1.2), "rim", "flat")
            for u in (a - 16, a + 30.8): p.box((u, 4.06 + lift, far), (u + 1.2, 5.4 + lift, edge(u + .6)), "rim", "flat")
            for y in (11, 17):
                p.box((a - 16, y, far), (a + 32, y + .8, far + 1), "yellow", "worn")
                for u in (a - 16, a + 31): p.box((u, y, far), (u + 1, y + .8, edge(u + .5) + 1), "yellow", "worn")
            for u, v in ((a - 15.5, far + .5), (a + .5, far + .5), (a + 15.5, far + .5), (a + 31.5, far + .5), (a - 15.5, edge(a - 15.5) + .5), (a + 31.5, edge(a + 31.5) + .5)): p.box((u - .5, 5, v - .5), (u + .5, 18, v + .5), "yellow", "worn")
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

    # the same for a machine one can walk into: only the sides, a sill and a collar against the wall
    p = out["unit_door_pass"] = Part()
    for x in (-8, 6.6): p.box((x, 0, -2.4), (x + 1.4, 36, 9), "steel", "worn")
    p.box((-6.6, 34.6, -2.4), (6.6, 36, 9), "steel", "worn"); p.box((-6.6, 32, -2.4), (6.6, 34.6, -1), "steel", "worn"); p.box((-6.6, 0, -2.4), (6.6, 4, 9), "andesite", "worn")
    for x in (-10, 8): p.box((x, 4, .6), (x + 2, 38, 2.4), "yellow", "worn")
    p.box((-8, 36, .6), (8, 38, 2.4), "yellow", "worn")

    def blower(p, W, big):
        """the forced-draft fan under the floor at the left end: a big snail housing that reaches back under the burners, its duct up into the air box.
        The shaft still goes in at (4, 8), where the wheel turns behind the grille. It takes the place of the front left leg"""
        cx, cy, z0, z1, n, eye, wide = 4, 8, 16 if big else 5.6, W + 1.6, 16, 7.8, 1.35 if big else 1
        wx = lambda x: cx + (x - cx) * (wide if x > cx else 1)  # a big furnace has a wider one, all of it under the floor
        shape = [(wx(x), y) for x, y in ((-5, 8), (-4.4, 13), (-1.5, 17), (4, 19.4), (11, 19.8), (18, 18.4), (23, 15.6), (26.2, 11.4), (26.8, 7), (25, 3), (20.5, .5), (15, .2), (-1, .2), (-4.4, 3.5))]
        def edge(a):
            """where a line from the shaft leaves the outline"""
            dx, dy = math.cos(a), math.sin(a); best = 0
            for (ax, ay), (bx, by) in zip(shape, shape[1:] + shape[:1]):
                ex, ey = bx - ax, by - ay; den = dx * ey - dy * ex
                if abs(den) < 1e-9: continue
                t, u = ((ax - cx) * ey - (ay - cy) * ex) / den, ((ax - cx) * dy - (ay - cy) * dx) / den
                if t > 0 and -1e-6 <= u <= 1 + 1e-6: best = max(best, t)
            return (cx + dx * best, cy + dy * best)
        angles = [math.radians(-90 - 360 * i / n) for i in range(n)]
        out_, inn = [edge(a) for a in angles], [(cx + eye * math.cos(a), max(.6, cy + eye * math.sin(a))) for a in angles]
        quad = lambda pts, mat, o, sty="coat": P.quad(p, P.skin(mat, 6, 16 if mat == "rim" else 4, sty), [V(q) for q in pts], V(o))
        grow = lambda q, k: ((q[0] - cx) * k + cx, max(0, (q[1] - cy) * k + cy))
        for i in range(n):
            a, b, c, d = out_[i], out_[(i + 1) % n], inn[i], inn[(i + 1) % n]; m = ((a[0] + b[0]) / 2 - cx, (a[1] + b[1]) / 2 - cy, 0)
            quad([(*a, z0), (*b, z0), (*b, z1), (*a, z1)], "rim", m)
            for z, s in ((z1, 1), (z0, -1)): quad([(*a, z), (*b, z), (*d, z), (*c, z)], "rim", (0, 0, s))
            quad([(*c, z1 - 5), (*d, z1 - 5), (*d, z1), (*c, z1)], "dark", (cx - c[0], cy - c[1], 0))
            for z in (z0 - .5, (z0 + z1) / 2 - .6, z1 - .7):  # the folded seams round it
                quad([(*grow(a, 1.05), z), (*grow(b, 1.05), z), (*grow(b, 1.05), z + 1.2), (*grow(a, 1.05), z + 1.2)], "iron", m)
                for zz, s in ((z, -1), (z + 1.2, 1)): quad([(*grow(a, 1.05), zz), (*grow(b, 1.05), zz), (*b, zz), (*a, zz)], "iron", (0, 0, s))
        p.poly(P.skin("dark", 1, 1, "l1"), [V((*q, z1 - 4.9)) for q in inn], [(.5, .5)] * n, V((0, 0, 1)))
        p.poly(P.skin("dark", 1, 1, "l1"), [V((*q, z0)) for q in inn], [(.5, .5)] * n, V((0, 0, -1)))
        ring(p, "z", z1 - .2, z1 + .8, eye - .2, eye + 1.1, "brass", (cx, cy), n=16)
        for t in (0, 45, 90, 135): p.box((cx - eye + .2, cy - .3, z1 + .2), (cx + eye - .2, cy + .3, z1 + .7), "brass", "worn", rot=(2, t, (cx, cy, 0))) if t % 90 else p.box((cx - (.3 if t else eye), cy - (min(eye, 7.6) if t else .3), z1 + .2), (cx + (.3 if t else eye), cy + (eye if t else .3), z1 + .7), "brass", "worn")
        cyl(p, "z", z0 - 2, z0, 4.4, (cx, cy), "iron", 10); cyl(p, "z", z0 - 3, z0 - 2, 2, (cx, cy), "steel", 8)  # the far bearing
        # the duct: a hood out of the scroll that widens into the air box along under all the burners, with a bolted flange at both ends
        a, b, c, d, y0, y1, za, zb = wx(12), wx(24), wx(8), wx(33), 16, 20.4, 8.4, min(17.6, z1 - .6)
        for z, s_ in ((za, -1), (zb, 1)): quad([(a, y0, z), (b, y0, z), (d, y1, z), (c, y1, z)], "rim", (0, 0, s_))
        quad([(a, y0, za), (a, y0, zb), (c, y1, zb), (c, y1, za)], "rim", (-1, 0, 0)); quad([(b, y0, za), (b, y0, zb), (d, y1, zb), (d, y1, za)], "rim", (1, 0, 0))
        p.box((c - .8, y1 - .4, 7.8), (d + .8, 21.6, zb + .8), "iron", "worn")
        for i in range(5):
            x = c + .8 + (d - c - 1.6) * i / 4; P.hexa(p, "z", zb + .8, zb + 1.5, x, 20.8, .65); P.hexa(p, "z", 7.1, 7.8, x, 20.8, .65)
        a, b = wx(16), wx(24)  # a bolted hatch to get at the wheel
        p.box((a, 4.5, z1 - .3), (b, 12, z1 + .5), "iron", "frame")
        for x in (a + 1.2, b - 1.2):
            for y in (5.7, 10.8): P.hexa(p, "z", z1 + .5, z1 + 1.1, x, y, .6)
        # its frame on the ground, and a post from its back to the corner of the floor, in place of a leg
        for x in (-3, wx(18)): p.box((x, 0, z0 - 1.4), (x + 5, 1.2, z1 - .8), "andesite", "frame")
        p.box((3, 18.4, W - 7), (9, 19.8, W - 1), "iron", "worn"); beam(p, (4, 19.8, W - 6), (8, 30, W - 2), PIPE, 1, 4)

    # ---- cabin furnace: sections of three blocks along x, three deep, eleven high, burners under the floor
    for nm_, W, X, a, fires in (("furnace", 20, 24, 13, (-14, 0, 14)), ("big_furnace", 36, 40, 22, (-30, -15, 0, 15, 30))):
        p = out[f"unit_{nm_}_mid"] = Part()
        for x in (6 - X, X - 6):
            for z in (-W + 4, W - 4) if x > 0 else (-W + 4,): p.box((x - 3.5, 0, z - 3.5), (x + 3.5, 3, z + 3.5), "andesite", "frame"); beam(p, (x - 2, 3, z - 2), (x + 2, 30, z + 2), PIPE, 1, 4)
        slab(p, (-X, 30, -W), (X, 34, W)); slab(p, (-X, 34, -W + 1), (X, 100, W - 1))
        for i, x in enumerate(fires): p.at(f"p{i}"); cyl(p, "y", 16, 30, 4.4, (x, 0), "iron", 8); cyl(p, "y", 14, 17, 5.2, (x, 0), "brass", 8)
        p.at()
        cyl(p, "x", -X, X, 2.6, (0, 8), "copper", 10, ends=False)  # the fuel header, fed from the flange at the back
        for x in fires:  # a short riser with a union into every burner
            cyl(p, "y", 10, 14.4, 1.7, (x, 0), "copper", 8, ends=False); cyl(p, "y", 11, 13, 2.5, (x, 0), "brass", 8); cyl(p, "x", x - 2.6, x + 2.6, 3.2, (0, 8), "brass", 10)
        for x in (6 - X, X - 6):  # carried by a cross bar from leg to leg, held with a strap
            beam(p, (x - 1.4, 2.8, -W + 4), (x + 1.4, 5.4, W - 4 if x > 0 else 3), PIPE, 2, 4)
            p.box((x - 1.2, 5.2, -4), (x + 1.2, 6.4, 4), "iron", "worn"); p.box((x - 1.2, 8.6, -3.4), (x + 1.2, 11.4, 3.4), "iron", "worn")
        p.box((-X, 21.6, 10), (X, 27.6, 16), "rim", "flat", skip=("east", "west"))  # the air from the fan, to every burner
        for i, x in enumerate(fires): p.box((x - 2, 22.4, 3.6), (x + 2, 26.8, 10), "rim", "flat", skip=("north", "south"))
        for x in range(-X, X, 24 if X == 24 else 20):
            for z in (-W, W): beam(p, (x - 1.6, 30, z - 1.6), (x + 1.6, 101.7, z + 1.6), PIPE, 1, 4)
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
            for y in (131, 159): p.box((min(0, s * 3), y, -a + 2), (max(0, s * 3), y + 14, a - 2), "iron", "frame"); [P.hexa(p, "x", *sorted((s * 3, s * 3.6)), z, y + h, .9) for z in (4 - a, a - 4) for h in (2, 12)]  # the tubes turn round in these
            cyl(p, "x", *sorted((0, s * 1.6)), 2.6, (0, 8), "copper", 10, ends=False); fl(p, "x", *sorted((s * 1.2, s * 3.2)), 4.2, (0, 8), 8, 6)  # the header ends in a blind flange
            slab(p, (min(0, s * 1.2), 21, 9.4), (max(0, s * 1.2), 28.2, 16.6))
            if s < 0: blower(p, W, W > 20)
        p = out[f"unit_{nm_}_feed"] = Part(); d = 16 * (W // 16)  # from the fuel flange at the back (+z here) to the header; drawn at that flange
        cyl(p, "z", -d, 7, 2.6, (0, 8), "copper", 10, ends=False); cyl(p, "z", -d - 3.2, -d + 3.2, 3.4, (0, 8), "brass", 10); fl(p, "z", 2.4, 4.2, 4.2, (0, 8), 8, 6)
        p = out[f"unit_{nm_}_stack"] = Part(); sq = lambda w, d: [(-w, -d), (w, -d), (w, d), (-w, d)]; loft(p, sq(X - 6, a), 176, sq(9, 9), 192, "y", "rim", ends=False)
        for y in range(192, 320, 16): cyl(p, "y", y, y + 16, 9, (0, 0), "rim", 12, ends=False)
        for y in (192, 224, 256, 288): fl(p, "y", y, y + 2, 11, (0, 0), 12, 8)
        ring(p, "y", 316, 320, 7, 11, "rim")
        for i in range(12):  # sooty inside, right up to the rim
            u, v = ng(12, 7)[i], ng(12, 7)[(i + 1) % 12]; q = [V((x, y, z)) for (x, z), y in ((u, 292), (v, 292), (v, 320), (u, 320))]; P.quad(p, P.skin("dark", 4, 28, "coat"), q, V((-u[0], 0, -u[1])))
        p.poly(P.skin("dark", 1, 1, "l0"), [V((x, 292, z)) for x, z in ng(12, 7)], [(.5, .5)] * 12, V((0, 1, 0)))
    p = out["unit_furnace_wheel"] = Part(); c = V((0, 8, 4.6))  # turns behind the grille
    cyl(p, "z", 3.6, 5.6, 2.6, (0, 8), "iron", 8)
    for b in range(8):
        t = math.radians(45 * b); u = V((math.cos(t), math.sin(t), 0)); w = V((-math.sin(t), math.cos(t), 0)); q = [c + u * 2 - w * 1.4 + V((0, 0, .7)), c + u * 8.2 - w * 2.4 + V((0, 0, .7)), c + u * 8.2 + w * 1.8 - V((0, 0, .7)), c + u * 2 + w * 1.2 - V((0, 0, .7))]
        P.quad(p, P.skin("oldbrass", 4, 4, "coat"), q, V((0, 0, 1)))

    # ---- cooling tower: cells of 4 x 5 blocks, 7 high, with a fan on each. "in" is what one sees through the open door, "round" what may not be squeezed with the rest (UnitRenderer)
    C, D, B = 32, 32, 37
    p = out["unit_cooling_mid"] = Part(); p.box((-C, 0, -B), (C, 1.6, B), "andesite", "frame", skip=("east", "west")); face(p, [(-C, -B + 3), (C, -B + 3), (C, B - 3), (-C, B - 3)], 2.6, "blue")
    for s in (-1, 1):
        p.box((-C, 1.6, min(s * B, s * (B - 3))), (C, 9, max(s * B, s * (B - 3))), "andesite", "frame", skip=("east", "west", "down"))
        P.quad(p, P.skin("dark", 64, 64, "coat"), [V((-C, 2, s * (D - 7.4))), V((C, 2, s * (D - 7.4))), V((C, 76, s * (D - 7.4))), V((-C, 76, s * (D - 7.4)))], V((0, 0, s)))
        beam(p, (-C - 2, 6, s * D - 2), (-C + 2, 100, s * D + 2), PIPE, 1, 4)
        for y in range(25, 74, 9):
            q = [V((-C + 2, y, s * (D - 6))), V((C, y, s * (D - 6))), V((C, y + 8, s * D)), V((-C + 2, y + 8, s * D))]
            P.quad(p, P.skin("andesite", 60, 8, "coat"), q, V((0, -s, s))); P.quad(p, P.skin("andesite", 60, 8, "coat"), [q[1], q[0], q[3], q[2]], V((0, s, -s)))
        for i in range(9): x = -C + 5 + i * 6.6; p.box((x, 10, s * (D - 7.2) - .3), (x + 1, 72, s * (D - 7.2) + .3), "blue", "flat")
        slab(p, (-C, 76, min(s * (D - 9), s * (D + .6))), (C, 97, max(s * (D - 9), s * (D + .6)))); beam(p, (-C, 85, s * (D + .8) - .8), (C, 87, s * (D + .8) + .8), PIPE, 0, 4); rail(p, (-C + .5, s * (D - .6)), (C - .5, s * (D - .6)), 100)
    p.box((-C, 97, -D - 1), (C, 100, D + 1), "rim", "flat", skip=("down",))
    # the warm water comes in low, runs along in front of the wall on brackets and goes up to the sprays
    for x in (-22, 22): p.box((x - 1.2, 9, D + 2), (x + 1.2, 19.4, D + 8), "iron", "worn"); p.box((x - 1.6, 19, D + 1.6), (x + 1.6, 25.4, D + 2.6), "iron", "worn"); p.box((x - 1.6, 24.8, D + 1.6), (x + 1.6, 25.8, D + 8.2), "iron", "worn")
    cyl(p, "x", -C, C, 3, (D + 5, 22), "rim", 8, ends=False); cyl(p, "y", 9, 21, 3, (8, D + 5), "rim", 8, ends=False); fl(p, "y", 13, 15, 4.6, (8, D + 5), 8, 6)
    pipe(p, [(-8, 22, D + 5), (-8, 91, D + 5), (-8, 91, D - 2)], 3, "rim", R=6); fl(p, "y", 26, 28, 4.4, (-8, D + 5), 8, 6); fl(p, "y", 56, 58, 4.4, (-8, D + 5), 8, 6); fl(p, "z", D + .6, D + 2, 5, (-8, 91), 8, 6)
    p.at("in")  # basin with a grating to walk on, steel walls, fill on both sides of the shaft of the fan, sprays under it
    P.quad(p, P.tex("iron", "grate", 64, 46), [V((-C, 4, 23)), V((C, 4, 23)), V((C, 4, -23)), V((-C, 4, -23))], V((0, 1, 0)))
    for z in (-15, 0, 15): beam(p, (-C, 2.4, z - 1), (C, 3.9, z + 1), PIPE, 0, 4)
    for s in (-1, 1):
        z = s * (D - 7.8)  # both sides of the wall within one row of blocks, so that nothing invisible is left where the door is
        P.quad(p, P.skin("rim", 64, 66, "coat"), [V((-C, 2, z)), V((C, 2, z)), V((C, 73, z)), V((-C, 73, z))], V((0, 0, -s)))
        for x in (-C + 1.5, -4, C - 1.5): p.box((x - 1.5, 2, min(z, z - s * 1.6)), (x + 1.5, 50, max(z, z - s * 1.6)), "iron", "worn", skip=("down", "up"))
        z0, z1 = sorted((s * 10, s * 23.4)); p.box((-C, 52, z0), (C, 72, z1), "blue", "ph", skip=("east", "west", "up", "south" if s > 0 else "north"))
        for x in range(-C + 2, C, 6): p.box((x, 49.6, z0), (x + 1.6, 52, z1), "white" if (x // 6) % 2 else "blue", "worn", skip=("up", "north" if s < 0 else "south"))
        for y in (56, 62, 68): p.box((-C, y, s * 10 - .5), (C, y + 1.4, s * 10 + .5), "white", "worn", skip=("east", "west"))
        cyl(p, "x", -C, C, 1.6, (s * 16.5, 47), "copper", 8, ends=False)
        for x in (-24, -8, 8, 24): p.box((x - 1.1, 43.4, s * 16.5 - 1.1), (x + 1.1, 46, s * 16.5 + 1.1), "brass", "flat"); p.box((x - 1.9, 42.6, s * 16.5 - 1.9), (x + 1.9, 43.4, s * 16.5 + 1.9), "brass", "flat")
    # the ceiling with the round opening to the fan
    n = 16; q = ng(n, 21); sqr = lambda x, z: (lambda k: (x * C / k if abs(x) / C >= abs(z) / 24 else x * 24 / abs(z), z * C / abs(x) if abs(x) / C >= abs(z) / 24 else 24 * (1 if z > 0 else -1)))(max(1e-6, abs(x)))
    for i in range(n):
        u, v = q[i], q[(i + 1) % n]; a_, b_ = sqr(*u), sqr(*v); P.quad(p, P.skin("rim", 12, 12, "coat"), [V((*z[:1], 73, z[1])) for z in (u, v, b_, a_)], V((0, -1, 0)))
        P.quad(p, P.skin("dark", 8, 28, "coat"), [V((u[0], 73, u[1])), V((v[0], 73, v[1])), V((v[0], 101, v[1])), V((u[0], 101, u[1]))], V((-u[0], 0, -u[1])))
    p.at("round"); q = lambda r: ng(16, r); loft(p, q(28), 100, q(24), 108, "y", "rim", ends=False, inside="dark"); loft(p, q(24), 108, q(28), 124, "y", "rim", ends=False, inside="dark"); ring(p, "y", 123, 125, 26.5, 29, "yellow", n=16); face(p, q(24.4), 103, "dark")
    p.at()
    for s, nm in ((-1, "left"), (1, "right")):
        p = out[f"unit_cooling_{nm}"] = Part(); slab(p, (min(0, s * 1.4), 9, -D), (max(0, s * 1.4), 97, D)); p.box((min(-s * 2, s * 1.4), 0, -B), (max(-s * 2, s * 1.4), 9, B), "andesite", "frame"); rail(p, (s * .8, -D + .6), (s * .8, D - .6), 100)
        for z in (-D, D): beam(p, (s * 1.6 - 2, 6, z - 2), (s * 1.6 + 2, 100, z + 2), PIPE, 1, 4)
        cyl(p, "x", *sorted((0, s * 2.2)), 3, (D + 5, 22), "rim", 8, ends=False); fl(p, "x", *sorted((s * 1.4, s * 3.4)), 4.8, (D + 5, 22), 8, 6)
        if s < 0: p.box((-2.4, 2, D - 6), (10.4, 14, D + 6.8), "andesite", "frame"); p.box((-1, 14, D - 6), (9, 16, D + 4), "iron", "worn")  # the gearbox the shaft goes into
    p = out["unit_cooling_fan"] = Part(); cyl(p, "y", 108, 119, 4.4, (0, 0), "yellow", 8)
    for b in range(6):
        t = math.radians(60 * b); u = V((math.cos(t), 0, math.sin(t))); w = V((-math.sin(t), 0, math.cos(t))); c = V((0, 114, 0)); q = [c + u * 4 + w * -3 + V((0, 2, 0)), c + u * 23 + w * -3.6 + V((0, 2, 0)), c + u * 23 + w * 3.2 - V((0, 1.6, 0)), c + u * 4 + w * 3 - V((0, 1.6, 0))]
        P.quad(p, P.skin("oldbrass", 19, 7, "coat"), q, V((0, 1, 0))); P.quad(p, P.skin("oldbrass", 19, 7, "coat"), [q[1], q[0], q[3], q[2]], V((0, -1, 0)))

    # ---- chiller: 4 wide, 2 deep, 2 high: compressor, two drums, a gauge board
    p = out["unit_chiller"] = Part(); p.box((-28, 0, -15), (28, 4, 15), "andesite", "frame")
    for r, y, w in ((7.5, 12, 27), (5, 25, 24)):
        p.at("p0" if w == 27 else "p1")
        P.shell(p, ng(8, r, (-5, y)), -w, ng(8, r, (-5, y)), w, "x"); [fl(p, "x", x, x + 2.4, r + 1.6, (-5, y), 8, 8) for x in (-w, w - 2.4)]
    p.at("p2"); p.box((-4, 4, 3), (20, 8, 14), "iron", "frame"); cyl(p, "z", 2, 13, 7, (8, 14), "rim", 8); fl(p, "z", 9, 11, 8.4, (8, 14), 8, 8);
    pipe(p, [(11, 18, 7), (11, 25, 7), (11, 25, -2)], 2, R=4); fl(p, "z", .2, 1.4, 3.2, (11, 25), 8, 6); pipe(p, [(3, 14, 8), (-8, 14, 8), (-8, 14, 0)], 2, R=4); fl(p, "z", 2.6, 3.8, 3.2, (-8, 14), 8, 6)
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
    pipe(p, [(27, 26, -24), (27, 40, -24), (27, 40, -8)], 4); fl(p, "z", -12.4, -10, 6, (27, 40), 8, 6); fl(p, "y", 27, 30, 6, (27, -24), 8, 6)          # cold gas up into the drum
    p.at("p3"); pipe(p, [(27, 60, 6), (27, 60, 20), (-4, 60, 20), (-4, 60, 8)], 3.4); fl(p, "z", 10, 12, 5, (27, 60), 8, 6); fl(p, "z", 11.4, 13.4, 5, (-4, 60), 8, 6)                                      # and to the compressor
    pipe(p, [(-20, 52, 12), (-20, 52, 24), (-20, 26, 24)], 4); fl(p, "y", 28, 31, 6, (-20, 24), 8, 6)          # hot gas down into the condenser
    p.at("p4"); p.box((25, 28, 25), (36, 44, 30), "brass", "frame"); p.box((26, 35, 30), (35, 42.6, 30.3), "lcd", "flat"); p.box((27, 30, 30), (29, 33, 30.8), "green", "flat"); p.box((32, 30, 30), (34, 33, 30.8), "red", "flat"); beam(p, (29, 26, 26), (32, 28, 29), PIPE, 1, 4)
    for s, nm in ((-1, "left"), (1, "right")):
        p = out[f"unit_train_{nm}"] = Part(); face(p, [(-1, -1), (1, -1), (1, 1), (-1, 1)], 0, "dark") if False else None
        for z in (-24, 24): loft(p, ng(8, 12, (z, 16)), 0, ng(8, 9.5, (z, 16)), s * 3, "x", "rim")
        if s < 0:   # from the shaft at the front up to the compressor
            p.box((-2, 4, 28), (10, 14, 39), "andesite", "frame"); p.box((-1, 14, 36.4), (9, 57, 39.4), "yellow", "worn"); p.box((-1, 47, 0), (9, 57, 36.4), "yellow", "worn")
        else: cyl(p, "x", 0, 2, 5, (0, 52), "brass", 12)

    # ---- heat exchanger, 5 x 3 x 3: hot gas straight through the shell, a steam drum on top of it
    p = out["unit_exchanger"] = Part(); c = (8, 16)
    for x in (-27.5, 27.5):  # saddles between the bands: a pad under the shell and a cheek up each side of it, nothing pushed into it
        p.box((x - 3.2, 0, -8), (x + 3.2, 2, 24), "andesite", "frame")
        for cheek in ([(-6.4, 2), (2.2, 2), (-6.4, 10.6)], [(13.8, 2), (22.4, 2), (22.4, 10.6)]): loft(p, cheek, x - 2.6, cheek, x + 2.6, "x", "iron")
    p.at("p0"); P.shell(p, ng(8, 14, c), -34, ng(8, 14, c), 34, "x")
    for x in (-34, -24, 21, 31): fl(p, "x", x, x + 3, 15.6, c, 8, 8)
    for s in (-1, 1): loft(p, ng(8, 14, c), s * 34, ng(8, 11, c), s * 39.6, "x", "rim")
    p.at("p1"); P.shell(p, ng(8, 8, (0, 38)), -26, ng(8, 8, (0, 38)), 26, "x")
    for s in (-1, 1): loft(p, ng(8, 8, (0, 38)), s * 26, ng(8, 4, (0, 38)), s * 30, "x", "rim"); fl(p, "x", *sorted((s * 23, s * 26)), 9.4, (0, 38), 8, 8)
    for x in (-14, 0, 14): cyl(p, "y", 27, 32, 2.6, (x, 3), "copper", 8, ends=False); pipe(p, [(x + 6, 38, -6), (x + 6, 38, -13), (x + 6, 16, -13), (x + 6, 16, -4)], 2, R=4); fl(p, "z", -9, -7.8, 3.2, (x + 6, 38), 8, 0); fl(p, "z", -7.2, -5.8, 3.2, (x + 6, 16), 8, 0)
    cyl(p, "y", 44, 47.4, 4, (16, 0), "rim", 8); cyl(p, "z", -23, -4, 4, (-16, 8), "rim", 8); fl(p, "z", -14, -12, 5.4, (-16, 8), 8, 6)
    p.box((-6, 40, 7), (4, 47, 10), "brass", "frame"); p.box((-5, 41, 10), (3, 46, 10.3), "lcd", "flat"); p.box((-23, 45, -2), (-19, 47.6, 2), "red", "flat"); cyl(p, "y", 45, 46, 1.4, (-21, 0), "brass", 8)

    # ---- the cover on a big flange that small pipes end at; it lies back so the small flange stands out from it
    p = out["unit_nozzle_blind"] = Part(); p.box((-8, 0, -8), (8, 16, 1), "rim", "flat"); p.box((-13, -5, 1), (13, 21, 5), "rim", "flat")
    for a in (-10.6, 10.6):
        for b in (-10.6, 0, 10.6): P.hexa(p, "z", 5, 6, a, 8 + b, 1.3); b and P.hexa(p, "z", 5, 6, 0, 8 + b, 1.3)

    # ---- flanges, looking towards +z, the outer face at 8, the middle at height 8: the same rim as on the pipes that go there
    for nm, k in (("small", 1), ("big", 2), ("stub", 1), ("short", 1)):  # the stub is for walls one can look behind
        deep = 3 if nm == "stub" else 0 if nm == "short" else -8 - 8 * k; p = out[f"unit_nozzle_{nm}"] = Part(); f, r, t = (5, 4, 2) if k == 1 else (13, 8, 4); tq, tf = P.tq, P.tf; c = V((0, 8, 0)); pt = lambda x, y, z: V((x, 8 + y, z))
        for z, s in ((8, 1), (8 - t, -1)): tq(p, tf(22, 22, 10, 10), [pt(-f, f, z), pt(f, f, z), pt(f, -f, z), pt(-f, -f, z)], V((0, 0, s)))
        for i in range(4):
            co, si = ((1, 0), (0, 1), (-1, 0), (0, -1))[i]; at = lambda a, b, z: pt(a * co - b * si, a * si + b * co, z); o = V((-si, co, 0))
            tq(p, tf(19, 22, 2, 10), [at(-f, f, 8 - t), at(-f, f, 8), at(f, f, 8), at(f, f, 8 - t)], o)
            tq(p, tf(0, 0, 8, 12), [at(-r, r, 8 - t), at(r, r, 8 - t), at(r, r, deep), at(-r, r, deep)], o)
            for a in (-1, 1):
                b = f - (1.2 if k == 1 else 2.4); x, y, _ = at(a * b, b, 0) if a > 0 else (0, 0, 0)
                if a > 0: P.hexa(p, "z", 8 - t - .6 * k, 8 + .3 * k, x, y, .7 * k)
        if nm in ("stub", "short"): continue
        p = out[f"unit_nozzle_{nm}_ring"] = Part(); g = r + (.6 if k == 1 else 1)
        p.box((-g, 8 - g, 8 - t - 3 * k), (g, 8 + g, 8 - t - k), "ring", "worn")
    foundations(out, P)


def foundations(out, P):
    """what one holds before anything is built: a small foundation with one simple sign of the machine on it, none like the other"""
    V, cyl, ring, loft, ng, fl = P.V, P.cyl, P.ring, P.loft, P.ng, P.fl; m = math

    def base(k):
        p = out["unit_found_" + k] = P.Part(); p.box((-8, 0, -8), (8, 3, 8), "andesite", "frame")
        for x in (-6.4, 6.4):
            for z in (-6.4, 6.4): P.hexa(p, "y", 3, 3.9, x, z, .9)
        return p

    def plate(p, pts, z, d, mat, axis=2, style="flat"):
        """a flat shape cut out of a plate: corners in x and y, any outline that can be seen whole from its middle"""
        c = P.mid(pts); n = len(pts); at = (lambda x, y, t: V((x, y, t))) if axis == 2 else lambda x, y, t: V((t, y, x)); e = 1
        for i in range(n):
            a, b = pts[i], pts[(i + 1) % n]
            for t, o in ((z + d / 2, e), (z - d / 2, -e)): p.poly(P.skin(mat, 1, 1, "l4"), [at(*c, t), at(*a, t), at(*b, t)], [(.5, .5)] * 3, at(0, 0, o))
            q = [at(*a, z - d / 2), at(*b, z - d / 2), at(*b, z + d / 2), at(*a, z + d / 2)]; P.quad(p, P.skin(mat, 1, 1, "l2"), q, sum(q, V((0, 0, 0))) / 4 - at(*c, z))

    def flame(p, x, z, s):
        out_ = [(0, 0), (2.6, .4), (4, 3), (3.4, 5.6), (2.2, 7), (1.9, 5.8), (.6, 11), (-1, 8), (-2, 6.4), (-3.2, 7.4), (-4, 3.6), (-2.8, .5)]
        for q, d, mat in ((1, 2.4, "red"), (.68, 3.2, "amber"), (.36, 4, "white")): plate(p, [(x + a * s * q, 3 + b * s * q) for a, b in out_], z, d * s, mat)

    def ice(p, x, z, w, y=3):
        p.box((x - w, y, z - w), (x + w, y + 2 * w, z + w), "glassy", "frame"); p.box((x - w * .5, y + w * .5, z + w), (x - w * .1, y + w * 1.4, z + w + .2), "white", "flat"); p.box((x + w * .2, y + w * 1.1, z + w), (x + w * .5, y + w * 1.5, z + w + .2), "white", "flat")

    def spark(p, x, y, z, s, d=1.8): plate(p, [(x + a * s, y + b * s) for a, b in ((-1.6, 0), (3.4, 6.6), (.6, 6.6), (2.4, 12), (-3.4, 5), (-.4, 5))], z, d, "amber")
    def drop(p, x, y, z, s, mat="blue"): loft(p, ng(8, 1.6 * s, (x, z)), y, ng(8, 3.4 * s, (x, z)), y + 1.6 * s, "y", mat, ends=False); P.face(p, ng(8, 1.6 * s, (x, z)), "y", y, mat, -1); loft(p, ng(8, 3.4 * s, (x, z)), y + 1.6 * s, ng(8, 2.6 * s, (x, z)), y + 5 * s, "y", mat, ends=False); loft(p, ng(8, 2.6 * s, (x, z)), y + 5 * s, ng(8, .2, (x, z)), y + 9.4 * s, "y", mat, ends=False)
    def coil(p, x, z, y0, y1, r): cyl(p, "y", y0 - 1, y1 + 1, r * .62, (x, z), "iron", 8); [ring(p, "y", y, y + 1.4, r * .6, r, "copper", (x, z), n=8) for y in (y0 + i * 1.9 for i in range(int((y1 - y0) / 1.9 + .3)))]

    flame(base("furnace"), 0, 0, 1.15); p = base("big_furnace"); flame(p, -4.4, 1.4, .72); flame(p, 0, -1.4, 1.2); flame(p, 4.6, 1.4, .72)
    ice(base("chiller"), 0, 0, 5); p = base("train"); ice(p, -3.9, 2, 3.2); ice(p, 3.9, 2, 3.2); ice(p, 0, 1.2, 3, 9.4)
    p = base("cooling"); ring(p, "z", -1.6, 1.6, 6.4, 7.4, "yellow", (0, 10.6), n=16); cyl(p, "z", -1.4, 1.4, 1.6, (0, 10.6), "yellow", 8); p.box((-3, 3, -2.2), (3, 4.4, 2.2), "iron", "worn")
    for b in range(4): t = m.radians(90 * b + 20); u, w = V((m.cos(t), m.sin(t), 0)), V((-m.sin(t), m.cos(t), 0)); c = V((0, 10.6, 0)); q = [c + u * 1.4 - w * 1 + V((0, 0, .5)), c + u * 6.2 - w * 2.2 + V((0, 0, .9)), c + u * 6.2 + w * 2.2 - V((0, 0, .9)), c + u * 1.4 + w * 1 - V((0, 0, .5))]; P.quad(p, P.skin("white", 1, 1, "l4"), q, V((0, 0, 1))); P.quad(p, P.skin("white", 1, 1, "l3"), q[::-1], V((0, 0, -1)))
    p = base("exchanger")  # hot one way, cold the other, through a copper coil
    cyl(p, "x", -6.6, 6.6, 3.2, (0, 7), "rim", 8); [fl(p, "x", x, x + 1.4, 4.2, (0, 7), 8, 4) for x in (-6.4, 5)]
    for z, y, c, s in ((0, 13.4, "red", 1), (0, 16.4, "blue", -1)): p.box((-5, y - .6, z - .7), (5, y + .6, z + .7), c, "flat"); plate(p, [(s * 3.6, y - 1.9), (s * 7, y), (s * 3.6, y + 1.9)], z, 1.4, c)
    p = base("separator")  # gas, oil and water apart
    for y0, y1, c in ((3, 7, "blue"), (7, 10.6, "amber"), (10.6, 15, "white")): p.box((-5.4, y0, -4), (5.4, y1, 4), c, "flat")
    for x in (-5.8, 4.8):
        for z in (-4.4, 3.4): p.box((x, 3, z), (x + 1, 16, z + 1), "iron", "worn")
    p.box((-6, 15, -4.6), (6, 16.2, 4.6), "iron", "worn")
    p = base("expander")  # a turbine wheel
    cyl(p, "z", -1.4, 1.4, 2.4, (0, 10.4), "brass", 8); cyl(p, "z", 1.4, 3, 1.2, (0, 10.4), "iron", 8); p.box((-1.4, 3, -1), (1.4, 8.4, 1), "iron", "worn")
    for b in range(10): t = 36 * b; p.box((-.9, 12.4, -1.5), (.9, 17.4, 1.5), "copper", "worn", rot=(2, t, (0, 10.4, 0)))
    p = base("coldbox"); p.box((-6, 3, -4), (6, 15.6, 4), "white", "frame")  # a white box with a snowflake
    for t in (0, 60, 120): p.box((-4.8, 8.8, 4), (4.8, 9.8, 4.7), "blue", "flat", rot=(2, t, (0, 9.3, 0)))
    for t in range(0, 360, 60): p.box((-1.6, 12, 4), (1.6, 12.8, 4.6), "blue", "flat", rot=(2, t, (0, 9.3, 0)))
    p = base("vaporizer")  # finned tubes, and what rises off them
    for x in (-5, -1.7, 1.7, 5): cyl(p, "y", 3, 10, .8, (x, 0), "white", 6); p.box((x - .25, 3.6, -2.4), (x + .25, 9.6, 2.4), "white", "flat")
    for x, y, r in ((-3.4, 13, 2.2), (0, 14.4, 2.9), (3.4, 13, 2.2)): p.box((x - r, y - r * .7, -r * .8), (x + r, y + r * .7, r * .8), "white", "worn")
    cyl(p, "x", -6.4, 6.4, 1.2, (0, 10), "blue", 8)
    drop(base("treatment"), 0, 3.4, 0, 1.35)
    p = base("electrolyzer")  # two plates, a spark between them, and the gas that rises
    p.box((-6.4, 3, -3), (-4.8, 13, 3), "copper", "worn"); p.box((4.8, 3, -3), (6.4, 13, 3), "rim", "flat"); spark(p, 0, 3.6, 0, .78)
    for x, y, c in ((-5.6, 15, "red"), (5.6, 15, "blue"), (5.6, 17.4, "blue")): p.box((x - 1, y - 1, -1), (x + 1, y + 1, 1), c, "flat")
    inner = lambda p, z0, z1, r, y: loft(p, ng(12, r, (0, y)), z0, ng(12, r, (0, y)), z1, "z", "dark", ends=False, inside="dark")
    p = base("small_generator"); inner(p, -2.3, .9, 4.05, 9.6); ring(p, "z", -2.4, 1, 4, 6.2, "copper", (0, 9.6), n=12); P.face(p, ng(12, 4.2, (0, 9.6)), "z", -1.6, "dark", 1); P.face(p, ng(12, 4.2, (0, 9.6)), "z", -2.2, "dark", -1); spark(p, 0, 3.4, 1.4, 1.02)
    p = base("generator"); inner(p, -6.9, 3.9, 4.45, 10); [ring(p, "z", z, z + 2.6, 4.4, 6.6, "copper" if z != -2.8 else "iron", (0, 10), n=12) for z in (-7, -2.8, 1.4)]; P.face(p, ng(12, 4.6, (0, 10)), "z", 2.4, "dark", 1); P.face(p, ng(12, 4.6, (0, 10)), "z", -6.8, "dark", -1); spark(p, 0, 3.4, 5, 1.1)
    p = base("big_motor")  # a finned motor with its shaft and terminal box
    cyl(p, "z", -5.6, 4, 4.4, (0, 9), "steel", 12); cyl(p, "z", 4, 5.2, 4.9, (0, 9), "iron", 12); cyl(p, "z", -6.8, -5.6, 4.9, (0, 9), "iron", 12); cyl(p, "z", 5.2, 8, 1.3, (0, 9), "steel", 8)
    for n in range(12): p.box((-.4, 13, -5), (.4, 14.6, 3.6), "steel", "flat", rot=(2, 30 * n, (0, 9, 0)))
    for x in (-4.6, 2.6): p.box((x, 3, -4), (x + 2, 6.4, 2.6), "iron", "worn")
    p.box((-2.2, 13.4, -2.8), (2.2, 16.6, 1.8), "iron", "worn"); p.box((-1.6, 14, 1.8), (1.6, 16, 2), "amber", "flat")
    p = base("transformer"); coil(p, 0, 0, 4.4, 13, 4.6)
    p = base("big_transformer"); [coil(p, x, 0, 4.4, 12, 2.6) for x in (-5.2, 0, 5.2)]; p.box((-8, 13, -1.6), (8, 15, 1.6), "iron", "worn")
    p = base("line_transformer"); p.box((-6.6, 3, -3.4), (6.6, 8, 3.4), "rim", "flat")  # three tall insulators
    for x in (-4.6, 0, 4.6): cyl(p, "y", 8, 17, .9, (x, 0), "red", 8); [cyl(p, "y", y, y + 1.1, 1.9, (x, 0), "red", 8) for y in (9, 11.4, 13.8)]; cyl(p, "y", 17, 18.4, 1.2, (x, 0), "copper", 8)
