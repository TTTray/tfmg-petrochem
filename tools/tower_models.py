"""The round parts of a tower built by hand: shell, window, port, hatch, tray, base and head for 3 x 3, 4 x 4 and 5 x 5.
Every block of a ring is a slice of one true circle. Only a quarter of each ring is made, blockstates turn it. Textures of TFMG and Create by name.
Angles go from east over south, like x and z. tower/Round.java makes the shapes to bump into from the same numbers."""
import json, math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tfmgpetro"
OBJ, NS = ROOT / "models/block/tower", "tfmgpetro"
WALL = 3 / 16
TEX = {"side": "tfmg:block/steel_fluid_tank", "inner": "tfmg:block/steel_fluid_tank_inner", "top": "tfmg:block/steel_fluid_tank_top", "frame": "tfmg:block/steel_frame", "base": "create:block/industrial_iron_block",
       "base_top": "create:block/industrial_iron_block_top", "tray": "create:block/fluid_tank_inner", "cap": "create:block/brass_block", "copper": "create:block/fluid_tank", "door": "tfmg:block/heavy_casing_door_bottom", "ladder": "tfmg:block/steel_block",
       "glass": "minecraft:block/glass"}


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


def span(n, x):
    """The angles of the circle that lie over block (x, 0) of the north side."""
    r = n / 2
    def edge(k): return 270 - math.degrees(math.asin((r - k) / r))  # where the circle crosses the line x = k
    lo = edge(x) if x > 0 else 180 + math.degrees(math.asin((r - 1) / r))
    return lo, edge(x + 1)


def arc(n, x, r, k=None):
    a, b = span(n, x)
    k = k or max(2, round((b - a) / 11))
    c = n / 2
    return [(c + r * math.cos(math.radians(a + (b - a) * i / k)) - x, c + r * math.sin(math.radians(a + (b - a) * i / k))) for i in range(k + 1)], [i / k for i in range(k + 1)]


def bent(p, n, x, r0, r1, y0, y1, mat, inner=None, top=None, v=None, bottom=False, ends=False):
    """A piece of round wall."""
    o, u = arc(n, x, r1)
    i, _ = arc(n, x, r0)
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


def dome(n):
    R, high = n / 2, {3: .8, 4: .9, 5: .95}[n]
    return lambda r: .22 + (high - .22) * math.sqrt(max(0, 1 - (min(r, R) / R) ** 2))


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


def parts():
    out = {}
    for n in (3, 4, 5):
        R = n / 2
        for x in range(n - 1):
            w = Part(); bent(w, n, x, R - WALL, R, 0, 1, "side", "inner"); bent(w, n, x, R - WALL, R + .04, .93, 1, "side", None, "side", (.9, .97), True); out[f"wall_{n}_{x}"] = (w, "cutout")
            w = Part(); bent(w, n, x, R - WALL, R, 0, .12, "side", "inner", "side"); bent(w, n, x, R - WALL, R, .86, 1, "side", "inner", None, None, True); bent(w, n, x, R - WALL, R + .04, .93, 1, "side", None, "side", (.9, .97), True)
            bent(w, n, x, R - WALL * .6, R - WALL * .4, .12, .86, "frame", "frame"); out[f"window_{n}_{x}"] = (w, "cutout")
            g = Part(); bent(g, n, x, R - WALL * .5, R - WALL * .5, .12, .86, "glass", "glass"); out[f"glass_{n}_{x}"] = (g, "cutout")  # clear: what is seen through a tinted one is not drawn
            t = Part(); rows = floor(n, x, R - WALL, 3 / 16); low = floor(n, x, R - WALL, 0); disc(t, rows, "tray", True); disc(t, low, "tray", False); out[f"rim_{n}_{x}"] = (t, "cutout")
            b = Part(); bent(b, n, x, 0, R, 0, 1, "base"); bent(b, n, x, R - .1, R + .06, .78, 1, "base", None, "base", (.8, 1), True); disc(b, floor(n, x, R, 1), "base_top", True); disc(b, floor(n, x, R, 0), "base_top", False); out[f"base_{n}_{x}"] = (b, "cutout")
            h = Part(); bent(h, n, x, R - .1, R, 0, .22, "side", None, None, (0, .22)); bent(h, n, x, R - .1, R + .06, 0, .12, "side", None, "side", (.85, .97), True); disc(h, floor(n, x, R, None, dome(n), 3), "side", True); disc(h, floor(n, x, R - WALL, 0), "inner", False); out[f"head_{n}_{x}"] = (h, "cutout")
            d = Part(); bent(d, n, x, R - WALL, R + .05, 0, 1, "door", "door", "side", None, True, True); a, e = arc(n, x, R + .1, 6); q = a[1]; d.box((q[0] - .05, .4, q[1] - .05), (q[0] + .05, .62, q[1] + .05), "cap"); out[f"hatch_{n}_{x}"] = (d, "cutout")
            s, e = span(n, x); m = math.radians(s + 2); px, pz = R + (R - .1) * math.cos(m) - x, R + (R - .1) * math.sin(m); t = math.radians((s + e) / 2)
            turn = lambda a, y, b, px=px, pz=pz, t=t: (px + a * math.cos(t) - b * math.sin(t), y, pz + a * math.sin(t) + b * math.cos(t))  # a goes outwards
            d = Part(); d.box((0, 0, -.06), (.85, 1, .06), "door", turn); d.box((.6, .4, .06), (.7, .62, .14), "cap", turn); out[f"hatch_open_{n}_{x}"] = (d, "cutout")
            if x > 0:
                deep = R - math.sqrt(max(0, (R - .02) ** 2 - (max(abs(x - R), abs(x + 1 - R)) if abs(x + .5 - R) > .5 else .5) ** 2)) + .05
                q = Part(); round_box(q, .5, .5, .1, min(.6, deep + .1), .25, "copper", axis="z"); round_box(q, .5, .5, 0, .1, .4, "copper", axis="z"); out[f"port_{n}_{x}"] = (q, "cutout")
        # the way up: where it is, tower/Round.java says so too
        x = (n - 1) // 2 if n % 2 else n // 2  # as seen from the north; turned to the west
        s, e = span(n, x); t = math.radians((s + e) / 2)
        c = lambda a, y, b: (R + (R - WALL - a) * math.cos(t) - b * math.sin(t) - x, y, R + (R - WALL - a) * math.sin(t) + b * math.cos(t))
        l = Part()
        for z in (-.27, .27): l.box((.07, 0, z - .035), (.13, 1, z + .035), "ladder", c)
        for i in range(4): l.box((.075, .1 + i * .25, -.27), (.125, .15 + i * .25, .27), "ladder", c)
        out[f"ladder_{n}"] = (l, "cutout")
        for i, j in {3: ((1, 1),), 4: ((1, 1),), 5: ((1, 1), (2, 1), (2, 2))}[n]:
            f, h = dome(n), Part()
            p = lambda a, b: (a, f(math.hypot(a + i - R, b + j - R)), b)
            for a in range(3):
                for b in range(3):
                    q = [p(a / 3, b / 3), p((a + 1) / 3, b / 3), p((a + 1) / 3, (b + 1) / 3), p(a / 3, (b + 1) / 3)]; h.quad(q, [(k[0], k[2]) for k in q], "side", (0, 1, 0))
            h.quad([(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)], [(0, 0), (1, 0), (1, 1), (0, 1)], "inner", (0, -1, 0))
            out[f"head_{n}_{i}{j}"] = (h, "cutout")
    f = Part(); f.box((0, 0, 0), (1, 3 / 16, 1), "tray")
    for a in (.25, .75):
        for b in (.25, .75): f.box((a - .1, 3 / 16, b - .1), (a + .1, 5 / 16, b + .1), "cap")
    out["tray"] = (f, "cutout")
    f = Part(); f.box((.25, 0, 0), (1, 3 / 16, 1), "tray")
    for b in (.25, .75): f.box((.65, 3 / 16, b - .1), (.85, 5 / 16, b + .1), "cap")
    out["tray_notch"] = (f, "cutout")
    t = Part(); round_box(t, .5, .5, .45, .9, .25, "copper"); round_box(t, .5, .5, .9, 1, .4, "copper"); out["head_port"] = (t, "cutout")
    return out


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
    shell, hatch, base, head = [[{"when": {"size": "loose"}, "apply": {"model": f"{NS}:block/tower/loose_{m}"}}] for m in ("shell", "hatch", "base", "head")]
    tray = [{"when": {"size": "loose"}, "apply": {"model": f"{NS}:block/tower/tray"}}, *({"when": when(n, x, z), "apply": ap("tray_notch" if (x, z) == (1, (n - 1) // 2) else "tray")} for n in (3, 4, 5) for x in range(1, n - 1) for z in range(1, n - 1))]
    for n in (3, 4, 5):
        way = (0, (n - 1) // 2)
        for x, a, b, y in cells(n):
            shell += [{"when": when(n, a, b, look="wall|port"), "apply": ap(f"wall_{n}_{x}", y)}, {"when": when(n, a, b, look="window"), "apply": ap(f"window_{n}_{x}", y)}, {"when": when(n, a, b, look="window"), "apply": ap(f"glass_{n}_{x}", y)}]
            if x > 0: shell.append({"when": when(n, a, b, look="port"), "apply": ap(f"port_{n}_{x}", y)})
            hatch += [{"when": when(n, a, b, open="false"), "apply": ap(f"hatch_{n}_{x}", y)}, {"when": when(n, a, b, open="true"), "apply": ap(f"hatch_open_{n}_{x}", y)}]
            for l in (shell, hatch): l.append({"when": when(n, a, b), "apply": ap(f"ladder_{n}", 270)} if (a, b) == way else {"when": when(n, a, b, tray="true"), "apply": ap(f"rim_{n}_{x}", y)})
            base.append({"when": when(n, a, b), "apply": ap(f"base_{n}_{x}", y)})
            head.append({"when": when(n, a, b), "apply": ap(f"head_{n}_{x}", y)})
        for a in range(1, n - 1):
            for b in range(1, n - 1):
                base.append({"when": when(n, a, b), "apply": ap("base_mid")})
                for i, j in {3: ((1, 1),), 4: ((1, 1),), 5: ((1, 1), (2, 1), (2, 2))}[n]:
                    p, q = i, j
                    for t in range(4):
                        if (p, q) == (a, b): head.append({"when": when(n, a, b), "apply": ap(f"head_{n}_{i}{j}", t * 90)}); break
                        p, q = n - 1 - q, p
        head.append({"when": when(n, n // 2, n // 2), "apply": ap("head_port")})
    w = lambda name, l: (ROOT / f"blockstates/{name}.json").write_text(json.dumps({"multipart": l}, indent=1) + "\n")
    w("tower_shell", shell); w("tower_hatch", hatch); w("tower_base", base); w("tower_tray", tray); w("tower_head", head)
    w("distillation_column", [{"when": {"size": size[n]}, "apply": ap(f"base_{n}_0")} for n in (3, 4, 5)])
    cube = lambda side, top: {"parent": "minecraft:block/cube_column", "textures": {"side": side, "end": top}}
    for n, m in (("loose_shell", cube(TEX["side"], TEX["top"])), ("loose_hatch", cube(TEX["door"], TEX["top"])), ("loose_base", cube(TEX["base"], TEX["base_top"])), ("base_mid", {"parent": "minecraft:block/cube_all", "textures": {"all": TEX["base_top"]}}),
                 ("loose_head", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": {"particle": TEX["side"], "s": TEX["side"], "t": TEX["top"], "c": TEX["copper"]}, "elements": [
                     {"from": a, "to": b, "faces": {d: {"texture": "#" + (t if d in ("up", "down") else s)} for d in ("north", "south", "east", "west", "up", "down")}} for a, b, s, t in (([0, 0, 0], [16, 5, 16], "s", "t"), ([2, 5, 2], [14, 9, 14], "s", "t"), ([5, 9, 5], [11, 13, 11], "c", "c"))]})):
        (OBJ / f"{n}.json").write_text(json.dumps(m, indent=2) + "\n")


def main():
    OBJ.mkdir(parents=True, exist_ok=True)
    for f in OBJ.glob("*"): f.unlink()
    all = parts()
    for n, (p, k) in all.items(): p.write(n, k)
    states()
    return len(all)


if __name__ == "__main__": print("tower:", main(), "parts,", sum(f.stat().st_size for f in OBJ.glob("*")) // 1024, "KB")
