"""The round parts of a tower built by hand: shell, window, port, hatch, tray, base and head for 3 x 3, 4 x 4 and 5 x 5.
Every block of a ring is a slice of one true circle. Only a quarter of each ring is made, blockstates turn it. Textures of TFMG and Create by name.
Angles go from east over south, like x and z. tower/Round.java makes the shapes to bump into from the same numbers."""
import json, re, math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tfmgpetro"
OBJ, NS = ROOT / "models/block/tower", "tfmgpetro"
WALL = 3 / 16
TEX = {"side": "tfmg:block/steel_fluid_tank", "inner": "tfmg:block/steel_fluid_tank_inner", "top": "tfmg:block/steel_fluid_tank_top", "frame": "tfmg:block/steel_frame", "base_top": "tfmg:block/steel_fluid_tank_inner", "tray": "create:block/fluid_tank_inner", "cap": "create:block/brass_block", "copper": "create:block/fluid_tank", "ladder": "tfmg:block/steel_block",
       "glass": "minecraft:block/glass", "brass": "create:block/brass_block", "plate": "minecraft:block/yellow_terracotta", "pipe": "tfmg:block/steel_block", "bolt": "minecraft:block/iron_block", "hole": "minecraft:block/black_concrete", "red": "minecraft:block/red_concrete", "lamp_ok": "minecraft:block/lime_concrete", "lamp_wrong": "minecraft:block/redstone_block"}


class Part:
    """Faces with a texture; written in the 0..1 of one block."""
    def __init__(self): self.f = []

    def quad(self, p, uv, mat, out=None):
        """@param out a direction the front has to look to"""
        p = [tuple(map(float, q)) for q in p]
        a, b = [p[2][i] - p[0][i] for i in range(3)], [p[-1][i] - p[1][i] for i in range(3)]
        n = (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        l = math.sqrt(sum(c * c for c in n))
        if l < 1e-9: return
        n = tuple(c / l for c in n)
        if out is not None and sum(x * y for x, y in zip(n, out)) < 0: p, uv, n = p[::-1], uv[::-1], tuple(-c for c in n)
        self.f.append((p, [tuple(min(1, max(0, c)) for c in q) for q in uv], n, mat))

    def box(self, a, b, mat, turn=None):
        (x0, y0, z0), (x1, y1, z1) = a, b
        c = lambda x, y, z: turn(x, y, z) if turn else (x, y, z)
        o = c(0, 0, 0)
        d = lambda x, y, z: tuple(p - q for p, q in zip(c(x, y, z), o))
        for pts, w, h, out in (([(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)], x1 - x0, y1 - y0, (0, 0, -1)), ([(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], x1 - x0, y1 - y0, (0, 0, 1)),
                               ([(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], z1 - z0, y1 - y0, (-1, 0, 0)), ([(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], z1 - z0, y1 - y0, (1, 0, 0)),
                               ([(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)], x1 - x0, z1 - z0, (0, -1, 0)), ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], x1 - x0, z1 - z0, (0, 1, 0))):
            w, h = min(w, 1), min(h, 1)
            u, v = (1 - w) / 2, (1 - h) / 2
            self.quad([c(*q) for q in pts], [(u, v), (u + w, v), (u + w, v + h), (u, v + h)], mat, d(*out))

    def write(self, name, kind="cutout"):
        mats = sorted({f[3] for f in self.f})
        OBJ.mkdir(parents=True, exist_ok=True)
        (OBJ / f"{name}.mtl").write_text("".join(f"newmtl {m}\nKd 1 1 1\nmap_Kd {TEX[m]}\n" for m in mats))
        v, vt, vn, body = [], [], [], [f"# made by tools/tower_models.py\nmtllib {name}.mtl\no {name}"]
        def at(l, x):
            x = " ".join("%.5f" % c for c in x)
            if x not in index[id(l)]: index[id(l)][x] = len(l) + 1; l.append(x)
            return index[id(l)][x]
        index = {id(v): {}, id(vt): {}, id(vn): {}}
        faces = []
        for m in mats:
            faces.append("usemtl " + m)
            for p, uv, n, k in self.f:
                if k == m: faces.append("f " + " ".join("%d/%d/%d" % (at(v, a), at(vt, b), at(vn, n)) for a, b in zip(p, uv)))
        body += ["v " + x for x in v] + ["vt " + x for x in vt] + ["vn " + x for x in vn] + faces
        (OBJ / f"{name}.obj").write_text("\n".join(body) + "\n")
        (OBJ / f"{name}.json").write_text(json.dumps({"parent": "minecraft:block/block", "loader": "neoforge:obj", "model": f"{NS}:models/block/tower/{name}.obj", "flip_v": True, "automatic_culling": False, "shade_quads": True,
                                                       "ambientocclusion": False, "render_type": "minecraft:" + kind, "textures": {"particle": "tfmg:block/steel_block"}}, indent=2) + "\n")


INNER = {3: [(1, 1)], 4: [(1, 1)], 5: [(1, 1), (2, 1), (2, 2)]}


def flat(n):
    """From the middle of a tower to its flat sides."""
    return n / 2 - 5 / 32


def span(n, x):
    """The angles of the wall that lie over block (x, 0) of the north side."""
    a = flat(n)
    def edge(k):  # where the wall crosses the line x = k
        t = k - n / 2
        z = -a if abs(t) <= a * math.tan(math.pi / 8) else -(a * math.sqrt(2) - abs(t))
        return math.degrees(math.atan2(z, t)) + 360
    lo = edge(x) if x > 0 else 180 + (270 - edge(1))
    return lo, edge(x + 1)


def arc(n, x, r, k=None, only=None):
    """The wall at distance r of its flat sides: its corners, and where it goes over into the next block."""
    a, b = only or span(n, x)
    at = [a] + [c for c in (202.5, 247.5, 292.5, 337.5) if a + .01 < c < b - .01] + [b]
    if k: at = [a + (b - a) * i / k for i in range(k + 1)]
    q = lambda t: r / math.cos(math.radians((t + 22.5) % 45 - 22.5))
    c = n / 2
    return [(c + q(t) * math.cos(math.radians(t)) - x, c + q(t) * math.sin(math.radians(t))) for t in at], [(t - a) / (b - a) for t in at]


def bent(p, n, x, r0, r1, y0, y1, mat, inner=None, top=None, v=None, bottom=False, ends=False):
    """A piece of round wall."""
    o, u = arc(n, x, r1, None, getattr(p, "arc", None))
    i, _ = arc(n, x, r0, None, getattr(p, "arc", None))
    c = n / 2
    v0, v1 = v or (y0, y1)
    for k in range(len(o) - 1):
        m = ((o[k][0] + o[k + 1][0]) / 2 + x - c, 0, (o[k][1] + o[k + 1][1]) / 2 - c)
        q = lambda l, j, y: (l[j][0], y, l[j][1])
        if mat: p.quad([q(o, k, y0), q(o, k + 1, y0), q(o, k + 1, y1), q(o, k, y1)], [(u[k], v0), (u[k + 1], v0), (u[k + 1], v1), (u[k], v1)], mat, m)
        if inner: p.quad([q(i, k, y0), q(i, k + 1, y0), q(i, k + 1, y1), q(i, k, y1)], [(u[k], v0), (u[k + 1], v0), (u[k + 1], v1), (u[k], v1)], inner, tuple(-t for t in m))
        if top: p.quad([q(i, k, y1), q(i, k + 1, y1), q(o, k + 1, y1), q(o, k, y1)], [(u[k], .8), (u[k + 1], .8), (u[k + 1], .95), (u[k], .95)], top, (0, 1, 0))
        if bottom: p.quad([q(i, k, y0), q(i, k + 1, y0), q(o, k + 1, y0), q(o, k, y0)], [(u[k], .05), (u[k + 1], .05), (u[k + 1], .2), (u[k], .2)], top or mat, (0, -1, 0))
    if ends:
        for j in (0, -1): p.quad([(i[j][0], y0, i[j][1]), (o[j][0], y0, o[j][1]), (o[j][0], y1, o[j][1]), (i[j][0], y1, i[j][1])], [(0, v0), (.15, v0), (.15, v1), (0, v1)], mat)


def floor(n, x, r, y=None, f=None, steps=1):
    """The part of the disc in block (x, 0), as rows of quads from the inner edge to the circle. f gives the height over the radius."""
    o, u = arc(n, x, r)
    k = len(o) - 1
    a = [(1, 1)] * (k + 1) if x == 0 else [(t, 1) for t in u]
    c, rows = n / 2, []
    for s in range(steps + 1):
        t = s / steps
        rows.append([(a[j][0] + (o[j][0] - a[j][0]) * t, a[j][1] + (o[j][1] - a[j][1]) * t) for j in range(k + 1)])
    h = lambda q: y if f is None else f(math.hypot(q[0] + x - c, q[1] - c))
    return [[(q[0], h(q), q[1]) for q in row] for row in rows]


def disc(p, rows, mat, up):
    for a, b in zip(rows, rows[1:]):
        for k in range(len(a) - 1):
            pts = [a[k], a[k + 1], b[k + 1], b[k]]
            if a[k] == a[k + 1]: pts = [a[k], b[k + 1], b[k], b[k]]
            p.quad(pts, [(q[0], q[2]) for q in pts], mat, (0, 1 if up else -1, 0))


def round_box(p, cx, cz, y0, y1, r, mat, k=8, axis="y", v=None):
    """An upright eight-sided piece, or one along z."""
    c = [(r * math.cos(math.radians(22.5 + 45 * i)), r * math.sin(math.radians(22.5 + 45 * i))) for i in range(k)]
    at = (lambda a, b, h: (cx + a, h, cz + b)) if axis == "y" else (lambda a, b, h: (cx + a, cz + b, h))
    for i in range(k):
        (a, b), (d, e) = c[i], c[(i + 1) % k]
        m = at((a + d), (b + e), 0); z = at(0, 0, 0)
        p.quad([at(a, b, y0), at(d, e, y0), at(d, e, y1), at(a, b, y1)], [(i / k, y0), ((i + 1) / k, y0), ((i + 1) / k, y1), (i / k, y1)], mat, tuple(s - t for s, t in zip(m, z)))
    for y, s in ((y0, -1), (y1, 1)):
        o = (0, s, 0) if axis == "y" else (0, 0, s)
        for i in (0, 2, 4):
            q = [c[0], c[i + 1], c[i + 2], c[(i + 3) % k]]
            p.quad([at(a, b, y) for a, b in q], [(.5 + a, .5 + b) for a, b in q], mat, o)


def nozzle(q, at, r, back):
    """A bolted steel flange one looks into, along z from 0. @param at where a point goes that is given across, up and in  @param back how far in it reaches"""
    c = [(math.cos(math.radians(22.5 + 45 * k)), math.sin(math.radians(22.5 + 45 * k))) for k in range(8)]
    face = lambda pts, uv, m, n: q.quad([at(*w) for w in pts], uv, m, tuple(b - a for a, b in zip(at(0, 0, 0), at(*n))))
    for k in range(8):
        (a, b), (d, e) = c[k], c[(k + 1) % 8]; mid = (a + d, b + e, 0); u0, u1 = k / 8, (k + 1) / 8; hole = r * .6
        face([(a * r, b * r, 0), (d * r, e * r, 0), (d * r, e * r, .09), (a * r, b * r, .09)], [(u0, 0), (u1, 0), (u1, .09), (u0, .09)], "pipe", mid)
        face([(a * r, b * r, .09), (d * r, e * r, .09), (d * .235, e * .235, .09), (a * .235, b * .235, .09)], [(u0, 0), (u1, 0), (u1, .1), (u0, .1)], "pipe", (0, 0, 1))
        face([(a * .235, b * .235, .09), (d * .235, e * .235, .09), (d * .235, e * .235, back + .02), (a * .235, b * .235, back + .02)], [(u0, 0), (u1, 0), (u1, back), (u0, back)], "pipe", mid)
        face([(a * hole, b * hole, 0), (d * hole, e * hole, 0), (d * r, e * r, 0), (a * r, b * r, 0)], [(.5 + a * hole, .5 + b * hole), (.5 + d * hole, .5 + e * hole), (.5 + d * r, .5 + e * r), (.5 + a * r, .5 + b * r)], "pipe", (0, 0, -1))
        lip = hole * 1.09  # a copper seal around the hole
        face([(a * hole, b * hole, -.004), (d * hole, e * hole, -.004), (d * lip, e * lip, -.004), (a * lip, b * lip, -.004)], [(.4, .4), (.6, .4), (.6, .5), (.4, .5)], "copper", (0, 0, -1))
        face([(a * hole, b * hole, 0), (d * hole, e * hole, 0), (d * hole, e * hole, .12), (a * hole, b * hole, .12)], [(u0, 0), (u1, 0), (u1, .12), (u0, .12)], "frame", (-mid[0], -mid[1], 0))
        t = math.radians(45 * k); x, y = r * .806 * math.cos(t), r * .806 * math.sin(t); q.box((x - .032, y - .032, -.03), (x + .032, y + .032, .085), "bolt", at)
    for i in (0, 2, 4):
        w = [c[0], c[i + 1], c[i + 2], c[(i + 3) % 8]]
        face([(a * r * .6, b * r * .6, .12) for a, b in w], [(.5 + a * .2, .5 + b * .2) for a, b in w], "hole", (0, 0, -1))


def parts():
    out = {}
    for n in (3, 4, 5):
        R = flat(n)
        for x in range(n - 1):
            w = Part(); bent(w, n, x, R - WALL, R, 0, 1, None, "inner", "side"); out[f"inner_{n}_{x}"] = (w, "cutout")
            w = Part(); bent(w, n, x, R - WALL, R, 0, .12, "side", "inner", "side"); bent(w, n, x, R - WALL, R, .86, 1, "side", "inner", "side", None, True)
            bent(w, n, x, R - WALL * .6, R - WALL * .4, .12, .86, "frame", "frame"); out[f"window_{n}_{x}"] = (w, "cutout")
            g = Part(); bent(g, n, x, R - WALL * .5, R - WALL * .5, .12, .86, "glass", "glass"); out[f"glass_{n}_{x}"] = (g, "cutout")  # clear: what is seen through a tinted one is not drawn
            t = Part(); disc(t, floor(n, x, R - WALL, 3 / 16), "tray", True); disc(t, floor(n, x, R - WALL, 0), "tray", False); out[f"rim_{n}_{x}"] = (t, "cutout")
            b = Part(); disc(b, floor(n, x, R + .02, 1), "base_top", True); out[f"base_top_{n}_{x}"] = (b, "cutout")
            h = Part(); disc(h, floor(n, x, R - WALL, 0), "inner", False); out[f"lid_{n}_{x}"] = (h, "cutout")
            if n == 4 and x > 0:  # what is left of the wall beside a door
                d = Part(); d.arc = (span(n, x)[0], 247.5) if x == 1 else (292.5, span(n, x)[1]); bent(d, n, x, R - WALL, R, 0, 1, None, "inner", "side"); out[f"inner_rest_{n}_{x}"] = (d, "cutout")
            if x > 0:
                m = min(abs(x + .5 - n / 2) + .25, R)
                deep = n / 2 - (R if m <= R * math.tan(math.pi / 8) else R * math.sqrt(2) - m) + .05
                at = lambda a, y, b: (.5 + a, .5 + y, b)
                q = Part(); e = max(.2, deep); nozzle(q, at, .345, e); round_box(q, .5, .5, e - .05, e + .02, .31, "copper", axis="z"); out[f"port_{n}_{x}"] = (q, "cutout")
                # an output: a steel nozzle with a bolted flange one looks into, a copper collar, a red handwheel on its valve, a lamp, and a plate for the name above
                q = Part(); nozzle(q, at, .345, e); round_box(q, .5, .5, e - .05, e + .02, .31, "copper", axis="z")
                # the valve: a stem out of the nozzle to the right, and the wheel on it
                q.box((.2, -.05, .1), (.36, .05, .17), "pipe", at); q.box((.33, -.07, .06), (.40, .07, .19), "brass", at); q.box((.40, -.018, .106), (.47, .018, .142), "bolt", at)
                w = [(.17 * math.cos(math.radians(22.5 + 45 * k)), .17 * math.sin(math.radians(22.5 + 45 * k))) for k in range(8)]
                for k in range(8):
                    (y0, z0), (y1, z1) = w[k], w[(k + 1) % 8]; f = .76
                    for x_, o_ in ((.455, -1), (.49, 1)): q.quad([at(x_, y0, .124 + z0 * .7), at(x_, y1, .124 + z1 * .7), at(x_, y1 * f, .124 + z1 * f * .7), at(x_, y0 * f, .124 + z0 * f * .7)], [(0, 0), (.3, 0), (.3, .2), (0, .2)], "red", (o_, 0, 0))
                    for g, o_ in ((1, 1), (f, -1)): q.quad([at(.455, y0 * g, .124 + z0 * g * .7), at(.49, y0 * g, .124 + z0 * g * .7), at(.49, y1 * g, .124 + z1 * g * .7), at(.455, y1 * g, .124 + z1 * g * .7)], [(0, 0), (.1, 0), (.1, .3), (0, .3)], "red", (0, (y0 + y1) * o_, (z0 + z1) * o_))
                q.box((.46, -.15, .112), (.485, .15, .136), "red", at); q.box((.46, -.012, .02), (.485, .012, .23), "red", at)
                q.box((-.42, .365, e - .06), (.42, .495, e + .03), "brass", at); q.box((-.40, .38, e - .066), (.40, .48, e - .05), "plate", at); out[f"out_{n}_{x}"] = (q, "cutout")
                for name, mat in (("ok", "lamp_ok"), ("wrong", "lamp_wrong")): g = Part(); g.box((-.44, .2, e - .09), (-.34, .31, e + .02), mat, at); g.box((-.455, .185, e - .05), (-.325, .325, e + .02), "pipe", at); out[f"out_{name}_{n}_{x}"] = (g, "cutout")
        # the way up: where it is, unit/Round.java says so too
        x = (n - 1) // 2 if n % 2 else n // 2  # as seen from the north; turned to the west
        c = lambda a, y, b: (.5 + b, y, n / 2 - (R - WALL - a))
        l = Part()
        for z in (-.27, .27): l.box((.07, 0, z - .035), (.13, 1, z + .035), "ladder", c)
        for i in range(4): l.box((.075, .1 + i * .25, -.27), (.125, .15 + i * .25, .27), "ladder", c)
        out[f"ladder_{n}"] = (l, "cutout")
    f = Part(); f.quad([(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)], [(0, 0), (1, 0), (1, 1), (0, 1)], "inner", (0, -1, 0)); out["lid"] = (f, "cutout")
    f = Part(); f.box((0, 0, 0), (1, 3 / 16, 1), "tray")
    for a in (.25, .75):
        for b in (.25, .75): f.box((a - .1, 3 / 16, b - .1), (a + .1, 5 / 16, b + .1), "cap")
    out["tray"] = (f, "cutout")
    f = Part(); f.box((.25, 0, 0), (1, 3 / 16, 1), "tray")
    for b in (.25, .75): f.box((.65, 3 / 16, b - .1), (.85, 5 / 16, b + .1), "cap")
    out["tray_notch"] = (f, "cutout")
    t = Part(); nozzle(t, lambda a, y, b: (.5 + a, 1 - b, .5 + y), .4, .4); round_box(t, .5, .5, .6, .68, .31, "copper"); out["head_port"] = (t, "cutout")
    return out


def flat_place(n, x):
    """Where a door fits: a flat side. unit/Round.java says the same."""
    return n == 3 and x == 1 or n == 4 and x > 0 or n == 5 and x == 2


# what one only sees from inside a tower: client/TowerModel.java leaves it out of a closed one. A loose tray lies about by itself.
INSIDE = r"tower/(inner|ladder|rim|lid|tray|spray|packing|drying)"


def states():
    """Blockstates out of parts: cells of the north side made, the others turned."""
    size = {3: "three", 4: "four", 5: "five"}
    def cells(n):
        for x in range(n - 1):
            a, b = x, 0
            for q in range(4):
                yield x, a, b, q * 90
                a, b = n - 1 - b, a
    def ap(m, y=0): return {"model": f"{NS}:block/tower/{m}", **({"y": y} if y else {})}
    def when(n, a, b, **k): return {"size": size[n], "x": str(a), "z": str(b), **k}
    shell, hatch, base, head = [[{"when": {"size": "loose"}, "apply": {"model": f"{NS}:block/" + ("unit_twloose_base" if m == "base" else f"tower/loose_{m}")}}] for m in ("shell", "hatch", "base", "head")]
    outlet = [{"when": {"size": "loose"}, "apply": {"model": f"{NS}:block/tower/loose_outlet"}}]
    tray = [{"when": {"size": "loose"}, "apply": {"model": f"{NS}:block/tower/tray"}}, *({"when": when(n, x, z), "apply": ap("tray_notch" if (x, z) == (1, (n - 1) // 2) else "tray")} for n in (3, 4, 5) for x in range(1, n - 1) for z in range(1, n - 1))]
    old = lambda m, y=0: {"model": f"{NS}:block/{m}", **({"y": y} if y else {})}  # out of plant_models.py, in the look of the other big units
    for n in (3, 4, 5):
        way, tw = (0, (n - 1) // 2), f"unit_tw{n}_"
        for x, a, b, y in cells(n):
            shell += [{"when": when(n, a, b, band=k), "apply": old(f"{tw}{m}_{x}", y)} for k, m in (("low", "low"), ("high", "high"))]
            shell.append({"when": when(n, a, b), "apply": ap(f"ladder_{n}", 270)} if (a, b) == way else {"when": when(n, a, b, tray="true"), "apply": ap(f"rim_{n}_{x}", y)})
            if (a, b) != way: hatch.append({"when": when(n, a, b, tray="true"), "apply": ap(f"rim_{n}_{x}", y)})
            if (a, b) == way: shell.append({"when": when(n, a, b), "apply": old(tw + "rungs", 270)})
            if (a, b) == (0, 0): shell += [{"when": when(n, a, b), "apply": old(tw + "riser")}, {"when": when(n, a, b, band="mid|deck|edge|bay"), "apply": old(tw + "clamp")}]
            if flat_place(n, x):
                for k in ("none", "up", "down", "both"):
                    w_ = lambda **q: when(n, a, b, link=k, **q)
                    hatch += [{"when": w_(), "apply": old(f"{tw}frame-{k}_{x}", y)}, {"when": w_(door="shut|bolted"), "apply": old(f"{tw}leaf-{k}_{x}", y)}, {"when": w_(door="open"), "apply": old(f"{tw}wide-{k}_{x}", y)}, {"when": w_(door="opening|closing"), "apply": old(f"{tw}half-{k}_{x}", y)}]
                    if k in ("none", "up"): hatch += [{"when": w_(door="bolted"), "apply": old(f"{tw}bolted-{k}_{x}", y)}, {"when": w_(door="shut"), "apply": old(f"{tw}free-{k}_{x}", y)}, {"when": w_(door="open"), "apply": old(f"{tw}wfree-{k}_{x}", y)}, {"when": w_(door="opening|closing"), "apply": old(f"{tw}hfree-{k}_{x}", y)}]
                if n == 4: hatch += [{"when": when(n, a, b), "apply": old(f"{tw}rest_{x}", y)}, {"when": when(n, a, b), "apply": ap(f"inner_rest_{n}_{x}", y)}]
            else: hatch += [{"when": when(n, a, b), "apply": old(f"{tw}plate1_{x}", y)}, {"when": when(n, a, b), "apply": ap(f"inner_{n}_{x}", y)}]
            shell += [{"when": when(n, a, b, look="wall|port", band=k), "apply": old(f"{tw}plate{c}_{x}", y)} for c, k in enumerate(("low", "mid|deck|edge|bay", "high"))]
            shell += [{"when": when(n, a, b, look="wall|port"), "apply": ap(f"inner_{n}_{x}", y)}, {"when": when(n, a, b, look="window"), "apply": ap(f"window_{n}_{x}", y)}, {"when": when(n, a, b, look="window"), "apply": ap(f"glass_{n}_{x}", y)}]
            # the walkway runs on past the rungs; where something stands in front of a block it goes out round it
            shell += [{"when": when(n, a, b, band="deck|edge|bay"), "apply": old(f"{tw}deck_{x}", y)}, {"when": when(n, a, b, band="deck"), "apply": old(f"{tw}rail_{x}", y)}]
            if x > 0 and (a, b) != way: shell.append({"when": when(n, a, b, band="bay"), "apply": old(f"{tw}bay-cell_{x}", y)})
            if x > 0: shell.append({"when": when(n, a, b, look="port"), "apply": ap(f"port_{n}_{x}", y)})
            if x > 0 and (a, b) != way:
                outlet += [{"when": when(n, a, b), "apply": old(f"{tw}plate1_{x}", y)}, {"when": when(n, a, b), "apply": ap(f"inner_{n}_{x}", y)}, {"when": when(n, a, b, tray="true"), "apply": ap(f"rim_{n}_{x}", y)}, {"when": when(n, a, b), "apply": ap(f"out_{n}_{x}", y)}, {"when": when(n, a, b, walk="deck|edge|bay"), "apply": old(f"{tw}deck_{x}", y)}, {"when": when(n, a, b, walk="deck"), "apply": old(f"{tw}rail_{x}", y)}, {"when": when(n, a, b, walk="bay"), "apply": old(f"{tw}bay-cell_{x}", y)},
                           {"when": when(n, a, b, wrong="false"), "apply": ap(f"out_ok_{n}_{x}", y)}, {"when": when(n, a, b, wrong="true"), "apply": ap(f"out_wrong_{n}_{x}", y)}]
            if (a, b) == way: base.append({"when": when(n, a, b), "apply": old(tw + "rungs", 270)})
            base.append({"when": when(n, a, b), "apply": old(f"{tw}base_{x}", y)}); base.append({"when": when(n, a, b), "apply": ap(f"base_top_{n}_{x}", y)})
            head += [{"when": when(n, a, b), "apply": old(f"{tw}top_{x}", y)}, {"when": when(n, a, b), "apply": ap(f"lid_{n}_{x}", y)}]
            if (a, b) == (0, 0): head.append({"when": when(n, a, b), "apply": old(tw + "elbow")})
        for a in range(1, n - 1):
            for b in range(1, n - 1):
                base.append({"when": when(n, a, b), "apply": ap("base_mid")}); head.append({"when": when(n, a, b), "apply": ap("lid")})
                for i, j in INNER[n]:
                    p, q = i, j
                    for t in range(4):
                        if (p, q) == (a, b): head.append({"when": when(n, a, b), "apply": old(f"{tw}top_{i}{j}", t * 90)}); break
                        p, q = n - 1 - q, p
        for a in range(n):
            for b in range(n):
                if (Path(__file__).resolve().parent.parent / f"art/plant/{tw}lamp_{a}{b}.obj").exists(): head.append({"when": when(n, a, b), "apply": old(f"{tw}lamp_{a}{b}")})
        head.append({"when": when(n, n // 2, n // 2, tap="true"), "apply": ap("head_port")})
    def w(name, l):
        """Few states: the game's own multipart. Blocks with thousands of them get one model for all, client/TowerModel.java, or they would take hundreds of megabytes."""
        if len(l) < 50 and name not in ("tower_tray", "spray_ring", "packing", "drying_packing"): (ROOT / f"blockstates/{name}.json").write_text(json.dumps({"multipart": l}, indent=1) + "\n"); return
        (ROOT / f"blockstates/{name}.json").write_text(json.dumps({"variants": {"": {"model": f"{NS}:block/tower/all_{name}"}}}, indent=1) + "\n")
        (OBJ / f"all_{name}.json").write_text(json.dumps({"parent": "minecraft:block/block", "loader": f"{NS}:parts", "textures": {"particle": "tfmg:block/steel_block"}, "parts": [{"when": q["when"], **q["apply"], **({"inside": True} if q["when"].get("size") != "loose" and re.search(INSIDE, q["apply"]["model"]) else {})} for q in l]}) + "\n")
    inner = lambda m: [{"when": {"size": "loose"}, "apply": ap(m)}, *({"when": when(n, x, z), "apply": ap(m + ("_notch" if (x, z) == (1, (n - 1) // 2) else ""))} for n in (3, 4, 5) for x in range(1, n - 1) for z in range(1, n - 1))]
    for name, m in (("spray_ring", "spray"), ("packing", "packing"), ("drying_packing", "drying")): w(name, inner(m))
    def boxes(name, tex, els):
        (OBJ / f"{name}.json").write_text(json.dumps({"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {"particle": tex["a"], **tex},
            "elements": [{"from": a, "to": b, "faces": {d: {"texture": "#" + t} for d in ("north", "south", "east", "west", "up", "down")}} for a, b, t in els]}, indent=1) + "\n")
    for notch in ("", "_notch"):
        e = 4 if notch else 0
        boxes("spray" + notch, {"a": "minecraft:block/copper_block", "b": TEX["cap"], "g": TEX["frame"]}, [([e, 1, 2], [16, 3, 4], "a"), ([e, 1, 12], [16, 3, 14], "a"), ([max(e, 2), 1, 0], [max(e, 2) + 2, 3, 16], "a"), ([12, 1, 0], [14, 3, 16], "a")]
              + [([x, -2, z], [x + 2, 1, z + 2], "b") for x in (max(e, 2), 12) for z in (2, 12)] + [([e, 0, 7], [16, 3, 9], "g"), ([7, 0, 0], [9, 3, 16], "g")])
        for m, grate in (("packing", "minecraft:block/iron_bars"), ("drying", "minecraft:block/oxidized_copper_grate")):
            boxes(m + notch, {"a": TEX["frame"], "b": grate if m == "drying" else "minecraft:block/copper_grate"}, [([e, 0, 0], [16, 2, 16], "a"), ([e, 2, .1], [16, 8, 15.9], "b"), ([e, 8, 0], [16, 9, 16], "a")])
    boxes("tubes", {"a": "minecraft:block/copper_block", "s": TEX["side"]}, [([1, y, z], [15, y + 2.4, z + 2.4], "a") for y in (4, 7, 10) for z in (3, 6.8, 10.6)] + [([x, 2.6, 1.6], [x + 1.4, 13.6, 14.4], "s") for x in (2, 7.3, 12.6)])
    for b in ("quench_tower", "amine_tower", "glycol_tower"): w(b, [{"when": {"size": size[n]}, "apply": m} for n in (3, 4, 5) for m in (old(f"unit_tw{n}_base_0"), ap(f"base_top_{n}_0"))])
    w("tower_shell", shell); w("tower_hatch", hatch); w("tower_outlet", outlet); w("tower_base", base); w("tower_tray", tray); w("tower_head", head)
    w("distillation_column", [{"when": {"size": size[n]}, "apply": m} for n in (3, 4, 5) for m in (old(f"unit_tw{n}_base_0"), ap(f"base_top_{n}_0"))])
    cube = lambda side, top: {"parent": "minecraft:block/cube_column", "textures": {"side": side, "end": top}}
    for n, m in (("loose_shell", cube(TEX["side"], TEX["top"])), ("base_mid", {"parent": "minecraft:block/cube_all", "textures": {"all": TEX["base_top"]}}),
                 ("loose_head", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {"particle": TEX["side"], "s": TEX["side"], "t": TEX["top"], "c": TEX["copper"]}, "elements": [
                     {"from": a, "to": b, "faces": {d: {"texture": "#" + (t if d in ("up", "down") else s)} for d in ("north", "south", "east", "west", "up", "down")}} for a, b, s, t in (([0, 0, 0], [16, 5, 16], "s", "t"), ([2, 5, 2], [14, 9, 14], "s", "t"), ([5, 9, 5], [11, 13, 11], "c", "c"))]})):
        (OBJ / f"{n}.json").write_text(json.dumps(m, indent=2) + "\n")


def loose_door():
    """The door as one holds it: a leaf in its frame."""
    import re
    art = ROOT.parents[4] / "art/plant"
    text, at = [], [0, 0, 0]
    for k in ("frame-none", "leaf-none", "bolted-none"):
        body = (art / f"unit_tw3_{k}_1.obj").read_text().split("\n")
        for l in body:
            if l[:2] == "v ": x, y, z = map(float, l[2:].split()); text.append("v %.5f %.5f %.5f" % (x, y, z + .34))
            elif l[:3] in ("vt ", "vn "): text.append(l)
            elif l[:2] == "f ": text.append("f " + " ".join("/".join(str(int(i) + o) for i, o in zip(c.split("/"), at)) for c in l[2:].split()))
            elif l[:7] == "usemtl ": text.append(l)
        for i, p in enumerate(("v ", "vt ", "vn ")): at[i] += sum(l.startswith(p) for l in body)
    mt = {m for k in ("frame-none", "leaf-none", "bolted-none") for m in re.findall(r"newmtl [^\n]*\n[^\n]*\n[^\n]*\n", (art / f"unit_tw3_{k}_1.mtl").read_text())}
    (OBJ / "loose_hatch.mtl").write_text("".join(sorted(mt)))
    (OBJ / "loose_hatch.obj").write_text("mtllib loose_hatch.mtl\no loose_hatch\n" + "\n".join(text) + "\n")
    (OBJ / "loose_hatch.json").write_text(json.dumps({"parent": "minecraft:block/block", "loader": "neoforge:obj", "model": f"{NS}:models/block/tower/loose_hatch.obj", "flip_v": True, "automatic_culling": False, "shade_quads": True, "ambientocclusion": False,
                                                       "render_type": "minecraft:cutout", "textures": {"particle": "tfmg:block/steel_block"}}, indent=2) + "\n")


def ring():
    """Tower Shell in the hand: a small piece of tower."""
    r, w = flat(3), Part()
    for x in (0, 1):
        q = Part(); bent(q, 3, x, r - WALL, r, 0, 1, "side", "inner", "side", None, True)
        for k in range(4):
            c, s = ((1, 0), (0, 1), (-1, 0), (0, -1))[k]
            for pts, uv, n, m in q.f:
                turn = lambda a, y, b: (.5 + (c * a - s * b) / 2.9, .22 + y * .56, .5 + (s * a + c * b) / 2.9)
                w.f.append(([turn(a + x - 1.5, y, b - 1.5) for a, y, b in pts], uv, (c * n[0] - s * n[2], n[1], s * n[0] + c * n[2]), m))
    w.write("ring")


def loose_outlet(all):
    """An output as one holds it: the nozzle on a piece of wall."""
    w = Part(); w.box((.02, .02, .2), (.98, .98, .36), "side")
    for k in ("out_3_1", "out_ok_3_1"): w.f += all[k][0].f
    w.f = [([(a, y, b + .28) for a, y, b in p], uv, n, m) for p, uv, n, m in w.f]
    w.write("loose_outlet")


def main():
    OBJ.mkdir(parents=True, exist_ok=True)
    for f in OBJ.glob("*"): f.unlink()
    all = parts()
    for n, (p, k) in all.items(): p.write(n, k)
    states()
    loose_door()
    loose_outlet(all)
    ring()
    return len(all)


if __name__ == "__main__": print("tower:", main(), "parts,", sum(f.stat().st_size for f in OBJ.glob("*")) // 1024, "KB")
