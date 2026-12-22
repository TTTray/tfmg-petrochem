"""
Models the big between-bearings pump in Blender and exports it for the game. Everything comes from this file:
geometry, texture atlas, OBJ/MTL and the animated .blend. Nothing is read from disk.

  flatpak run --filesystem=host org.blender.Blender -b --factory-startup -P tools/pump_blender.py -- OUT_DIR [--preview [view ...]]

The flatpak cannot see the network share (/run/user/...): copy this file to a local folder, run it there with a local
OUT_DIR and copy the results back.

Writes  pump_body.obj/.mtl    everything that stands still
        pump_rotor.obj/.mtl   everything that turns about the shaft (parallel to x through y = 0.5, z = 0.5)
        big_pump.png          the 128 x 128 atlas of both
        big_pump.blend        both parts, rotor spinning (40 frames a turn)
        view_*.png            with --preview, casing dyed blue; views: front back top side end low close
Then copy the obj, mtl and png to art/big_pump/ (master copies), the .blend to art/, and the obj, mtl and png to
models/block/big_pump/ and textures/block/big_pump.png under src/main/resources/assets/tfmgpetro/.

Coordinates in here are pixels (16 a block), measured from the middle of the core block except for the height:
u along the shaft (-24..24), y up from the ground (0..32), w along the flow (-24 suction .. 24 discharge).
Two materials: "painted" is grey-white and gets the dye colour in game, "steel" is everything else.
"""
import math
import struct
import sys
import zlib
from pathlib import Path

import bpy
import numpy as np
from mathutils import Vector as V

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT = Path(ARGS[0])
OUT.mkdir(parents=True, exist_ok=True)
SIZE = 128
AX = 8.0  # height of the shaft and flow axes
TAU = math.tau
P, S = "painted", "steel"

# ------------------------------------------------------------------ atlas: name -> x, y, width, height (from the top left)
R = {
    "p_side": (0, 0, 34, 24), "p_vol": (34, 0, 56, 9), "p_panel": (34, 9, 56, 15), "p_pad": (90, 0, 9, 12), "p_edge": (99, 0, 28, 2),
    "p_rib": (99, 2, 12, 8),
    "yellow": (112, 3, 12, 8), "yedge": (112, 11, 12, 2), "name": (90, 14, 9, 5), "bolt_top": (100, 11, 3, 3), "bolt_side": (104, 11, 2, 2),
    "panel": (0, 24, 40, 16), "flange": (40, 24, 16, 16), "gland": (56, 24, 12, 12), "cap": (68, 24, 12, 12), "coupling": (80, 24, 12, 12),
    "bore": (92, 24, 8, 8), "dial": (100, 24, 6, 6), "brass": (106, 24, 10, 8), "amber": (116, 24, 6, 6),
    "deck": (0, 40, 16, 16), "barrel": (16, 40, 40, 6), "fin": (16, 46, 40, 2), "rim": (16, 48, 48, 3), "beam": (16, 51, 48, 3),
    "shaft": (64, 36, 16, 4), "shaft_end": (64, 41, 4, 4), "sleeve": (72, 41, 20, 5), "blade": (80, 36, 4, 5), "blade_y": (86, 36, 4, 5),
    "dark": (92, 33, 6, 6), "belt": (16, 54, 48, 4), "copper": (100, 33, 14, 3),
}


def hexc(s):
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float)


STEEL = [hexc(c) for c in ("1B1D20", "25272A", "32363A", "42474C", "555B61", "6B7278", "8A9093", "A9AFB1")]
rng = np.random.default_rng(7)
img = np.zeros((SIZE, SIZE, 4))


def put(name, x, y, c):
    rx, ry, rw, rh = R[name]
    if 0 <= x < rw and 0 <= y < rh:
        img[ry + y, rx + x] = (*np.clip(c, 0, 255), 255)


def patches(w, h, n):
    """Soft blobs of -1, 0, 1: brushed-on pixel shading instead of plain noise."""
    m = np.zeros((h, w), int)
    for _ in range(n):
        x, y, l, d = rng.integers(0, w), rng.integers(0, h), rng.integers(2, 6), rng.choice((-1, 1))
        m[y, x:x + l] = d
        if y + 1 < h and rng.random() < .5:
            m[y + 1, x + 1:x + l - 1] = d
    return m


def metal(name, base, edge=True, busy=.05, ramp=STEEL):
    _, _, w, h = R[name]
    m = patches(w, h, int(w * h * busy))
    for y in range(h):
        for x in range(w):
            i = base + m[y, x]
            if edge and y == 0:
                i = base + 2
            if edge and h > 3 and y == h - 1:
                i = base - 1
            put(name, x, y, ramp[max(0, min(len(ramp) - 1, i))])


def paint(name, base=218, edge=True, busy=.05, chips=0):
    _, _, w, h = R[name]
    m = patches(w, h, int(w * h * busy))
    for y in range(h):
        for x in range(w):
            g = base + 11 * m[y, x]
            if edge and y == 0:
                g = 252
            if edge and h > 3 and y == h - 1:
                g = base - 40
            put(name, x, y, np.array((g, g, g + 2)))
    for _ in range(chips):  # paint knocked off, primer showing
        x, y = rng.integers(0, w), rng.choice((0, h - 1)) if edge else rng.integers(0, h)
        for k in range(rng.integers(1, 3)):
            put(name, x + k, y, np.array((150, 150, 154)))


def studs(name, at):
    """Bolt ends, two pixels square, mirrored into all four corners."""
    _, _, w, h = R[name]
    for a, b in at:
        for x in (a, w - 2 - a):
            for y in (b, h - 2 - b):
                for i, c in enumerate((7, 6, 6, 1)):
                    put(name, x + i % 2, y + i // 2, STEEL[c])


def disc(name, shades):
    """Concentric rings: [(outer radius, ramp index)], lit from the top left."""
    _, _, w, h = R[name]
    for y in range(h):
        for x in range(w):
            dx, dy = x + .5 - w / 2, y + .5 - h / 2
            d = math.hypot(dx, dy)
            for r, i in shades:
                if d <= r or r == shades[-1][0]:
                    lit = 1 if dy < -d * .8 else -1 if dy > d * .8 else 0
                    put(name, x, y, STEEL[max(0, min(7, i + (lit if i > 1 else 0)))])
                    break


def make_atlas():
    img[:] = (60, 64, 68, 255)
    paint("p_side", 214, False, .04, 5)
    for y in range(24):  # darker towards the ground, a run of old rain under the split line
        for x in range(34):
            g = img[y, x, 0] + (10 if y < 7 else 0) - (10 if y > 17 else 0) - (16 if y > 21 else 0)
            img[y, x, :3] = (g, g, g + 2)
    paint("p_vol", 222, False, .06, 4)
    for x in range(56):
        for y, g in ((0, 252), (8, 252), (1, 178), (7, 178)):
            put("p_vol", x, y, np.array((g, g, g + 2)))
        if x % 7 == 3:  # rivets along both edges
            for y in (2, 5):
                put("p_vol", x, y, np.array((253, 253, 255))); put("p_vol", x, y + 1, np.array((186, 186, 190)))
    paint("p_panel", 216, True, .05, 5)
    paint("p_pad", 226, False, .03)
    for x in range(9):
        for y in range(12):
            if x in (0, 8) or y in (0, 11):
                put("p_pad", x, y, np.array((250, 250, 252)))
            elif x in (1, 7) or y in (1, 10):
                put("p_pad", x, y, np.array((176, 176, 180)))
    paint("p_edge", 246, False, .03)
    paint("p_rib", 228, True, .04)
    yel = [hexc(c) for c in ("8A5A12", "B97A16", "E0A21E", "F2BE3A", "FBDD7A")]
    metal("yellow", 3, False, 0, yel); metal("yedge", 0, False, 0, yel)
    _, _, w, h = R["name"]
    for y in range(h):
        for x in range(w):
            rim = x in (0, w - 1) or y in (0, h - 1)
            put("name", x, y, hexc("7A5A22") if rim else hexc("D9B45A"))
    for x, y in ((2, 1), (3, 1), (4, 1), (6, 1), (2, 3), (4, 3), (5, 3), (6, 3)):
        put("name", x, y, hexc("4A3514"))
    for i, c in enumerate((7, 7, 6, 7, 6, 5, 6, 5, 4)):
        put("bolt_top", i % 3, i // 3, STEEL[c])
    for i, c in enumerate((6, 5, 4, 3)):
        put("bolt_side", i % 2, i // 2, STEEL[c])
    metal("panel", 3, True, .05)
    disc("flange", [(4.3, 2), (6.8, 4), (9, 5)])
    studs("flange", ((3, 3), (7, 1), (1, 7)))
    disc("gland", [(3.4, 1), (4.3, 5), (9, 4)])
    studs("gland", ((2, 2),))
    disc("cap", [(3.4, 1), (4.2, 5), (9, 3)])
    disc("coupling", [(3.1, 2), (4.2, 5), (9, 6)])
    metal("bore", 0, False, .02)
    face = hexc("E9E6D8")
    for y in range(6):
        for x in range(6):
            put("dial", x, y, face)
    for x, y, c in ((2, 3, "2A2A2A"), (3, 2, "C22A1E"), (4, 1, "C22A1E")):
        put("dial", x, y, hexc(c))
    metal("brass", 2, True, .08, [hexc(c) for c in ("6B4A18", "94692A", "BC8C3C", "D7AC58", "F0D08A")])
    metal("copper", 1, False, .1, [hexc(c) for c in ("8A4A2C", "B4673E", "D08A5C")])
    for y in range(6):
        for x in range(6):
            put("amber", x, y, hexc(("FFE3A0", "F3B33C", "E08E1C", "D67F14", "C06C0E", "9A5208")[y]) + (26 if x == 1 else 0))
    metal("deck", 2, False, .03)
    for y in range(0, 16, 4):  # tread plate
        for x in range(0, 16, 4):
            o = 2 if (y // 4) % 2 else 0
            put("deck", (x + o) % 16, y + 1, STEEL[4]); put("deck", (x + o + 1) % 16, y + 1, STEEL[4]); put("deck", (x + o + 1) % 16, y + 2, STEEL[1])
    metal("barrel", 3, False, .06)
    for x in range(40):
        put("barrel", x, 0, STEEL[5]); put("barrel", x, 5, STEEL[2])
    metal("fin", 5, False, .06)
    metal("rim", 4, True, .06)
    metal("belt", 4, False, .05)
    for x in range(48):  # the joint between the two halves of the casing
        put("belt", x, 0, STEEL[6]); put("belt", x, 1, STEEL[4]); put("belt", x, 2, STEEL[0]); put("belt", x, 3, STEEL[3])
        put("beam", x, 0, STEEL[5]); put("beam", x, 1, STEEL[1] if x % 8 else STEEL[4]); put("beam", x, 2, STEEL[3])
    for x in range(16):
        for y, c in enumerate((7, 6, 5, 4)):
            put("shaft", x, y, STEEL[c])
    for y in range(4):
        for x in range(4):
            put("shaft_end", x, y, STEEL[5 if 0 < x < 3 and 0 < y < 3 else 7 if x == 0 or y == 0 else 4])
    metal("sleeve", 5, False, .1)
    red = [hexc(c) for c in ("6E1B14", "8E241A", "B23324", "CC4A34", "E0705A")]
    for n, ramp in (("blade", STEEL), ("blade_y", None)):
        for y in range(5):
            for x in range(4):
                put(n, x, y, STEEL[(7, 7, 6, 6, 5)[y]] if ramp else red[(4, 3, 3, 2, 2)[y]])
    metal("dark", 1, False, .05)


# ------------------------------------------------------------------ geometry
class Part:
    def __init__(self, name):
        self.name, self.faces = name, []  # (material, [Vector], [(px, py)])

    def add(self, mat, pts, uvs, out):
        pts = [V(p) for p in pts]
        keep = [i for i in range(len(pts)) if (pts[i] - pts[i - 1]).length > 1e-4]  # drop collapsed edges
        pts, uvs = [pts[i] for i in keep], [uvs[i] for i in keep]
        if len(pts) < 3:
            return
        n = V((0, 0, 0))
        for i in range(len(pts)):
            n += pts[i - 1].cross(pts[i])
        if n.length < 1e-6:
            return
        if n.dot(V(out)) < 0:
            pts, uvs = pts[::-1], uvs[::-1]
        if len(pts) > 4:  # fans of quads, so the game's loader never sees more than four corners
            for i in range(1, len(pts) - 1, 2):
                j = min(i + 2, len(pts) - 1)
                k = [0, i, i + 1] + ([i + 2] if i + 2 <= len(pts) - 1 else [])
                self.faces.append((mat, [pts[a] for a in k], [uvs[a] for a in k]))
            return
        self.faces.append((mat, pts, uvs))

    def quad(self, mat, reg, pts, out, ox=None, oy=0):
        """pts[0] -> pts[1] is the upper edge. Takes a cut of the region that is as many whole pixels as the face is large."""
        pts = [V(p) for p in pts]
        x, y, w, h = R[reg]
        a = max((pts[1] - pts[0]).length, (pts[2] - pts[3]).length)
        b = max((pts[3] - pts[0]).length, (pts[2] - pts[1]).length)
        a, b = min(w, max(1, round(a))), min(h, max(1, round(b)))
        if ox is None:
            c = sum(pts, V((0, 0, 0)))
            ox = int(abs(c.x * 7.3 + c.y * 3.1 + c.z * 5.7))
        ox, oy = ox % (w - a + 1), min(oy, h - b)
        x, y = x + ox, y + oy
        self.add(mat, pts, [(x, y), (x + a, y), (x + a, y + b), (x, y + b)], out)

    def planar(self, mat, reg, pts, out, ex, ey, origin):
        """Straight projection, one pixel a pixel: ex, ey are the directions of the image's right and up, origin its middle."""
        x, y, w, h = R[reg]
        uv = []
        for p in pts:
            d = V(p) - V(origin)
            uv.append((x + min(w, max(0, w / 2 + d.dot(V(ex)))), y + min(h, max(0, h / 2 - d.dot(V(ey))))))
        self.add(mat, pts, uv, out)

    def box(self, mat, lo, hi, reg="panel", skip="", **faces):
        """Faces are named e(+u) w(-u) t(op) b(ottom) n(-w) s(+w); per-face regions as keywords."""
        (a, b, c), (d, e, f) = lo, hi
        for k, pts, out in (("t", [(a, e, c), (d, e, c), (d, e, f), (a, e, f)], (0, 1, 0)), ("b", [(a, b, c), (d, b, c), (d, b, f), (a, b, f)], (0, -1, 0)),
                            ("n", [(a, e, c), (d, e, c), (d, b, c), (a, b, c)], (0, 0, -1)), ("s", [(a, e, f), (d, e, f), (d, b, f), (a, b, f)], (0, 0, 1)),
                            ("w", [(a, e, c), (a, e, f), (a, b, f), (a, b, c)], (-1, 0, 0)), ("e", [(d, e, c), (d, e, f), (d, b, f), (d, b, c)], (1, 0, 0))):
            if k not in skip:
                self.quad(mat, faces.get(k, reg), pts, out)

    def lathe(self, mat, centre, axis, profile, n, regs, phase=0.5, only=None):
        """profile: [(along, radius)], regs: one region per step. only(angle in degrees) picks the sides to make."""
        axis = V(axis)
        e1 = V((0, 0, 1)) if abs(axis.z) < .5 else V((1, 0, 0))
        e2 = V((0, 1, 0)) if abs(axis.y) < .5 else V((1, 0, 0))
        c = V(centre)
        at = lambda i, t, r: c + axis * t + (e1 * math.cos(TAU * (i + phase) / n) + e2 * math.sin(TAU * (i + phase) / n)) * r
        for (t0, r0), (t1, r1), reg in zip(profile, profile[1:], regs):
            if reg is None:
                continue
            for i in range(n):
                mid = TAU * (i + .5 + phase) / n
                if only and not only(math.degrees(mid) % 360):
                    continue
                pts = [at(i, t0, r0), at(i + 1, t0, r0), at(i + 1, t1, r1), at(i, t1, r1)]
                radial = e1 * math.cos(mid) + e2 * math.sin(mid)
                out = radial * (t1 - t0) - axis * (r1 - r0)
                if abs(t1 - t0) < 1e-6:  # flat: a ring or disc seen face on
                    right = e1 if abs(axis.y) > .5 else e1
                    self.planar(mat, reg, pts, out, right, e2, c + axis * t0)
                else:
                    step = max(1, round((pts[1] - pts[0]).length))
                    self.quad(mat, reg, pts, out, ox=i * step)

    def disc(self, mat, reg, centre, axis, r, n, sign=1, phase=0.5):
        axis = V(axis)
        e1 = V((0, 0, 1)) if abs(axis.z) < .5 else V((1, 0, 0))
        e2 = V((0, 1, 0)) if abs(axis.y) < .5 else V((1, 0, 0))
        pts = [V(centre) + (e1 * math.cos(TAU * (i + phase) / n) + e2 * math.sin(TAU * (i + phase) / n)) * r for i in range(n)]
        self.planar(mat, reg, pts, axis * sign, e1, e2, centre)

    def bolt(self, at, axis, r=1.15, h=1.1, phase=0, n=6):
        axis = V(axis)
        self.lathe(S, at, axis, [(0, r), (h, r)], n, ["bolt_side"], phase)
        x, y, w, hh = R["bolt_top"]
        e1 = V((0, 0, 1)) if abs(axis.z) < .5 else V((1, 0, 0))
        e2 = V((0, 1, 0)) if abs(axis.y) < .5 else V((1, 0, 0))
        c = V(at) + axis * h
        an = [TAU * (i + phase) / n for i in range(n)]
        self.add(S, [c + (e1 * math.cos(a) + e2 * math.sin(a)) * r for a in an],
                 [(x + 1.5 + 1.5 * math.cos(a), y + 1.5 - 1.5 * math.sin(a)) for a in an], axis)

    def pipe(self, mat, reg, path, r, n=6):
        """A bent tube with mitred corners."""
        path = [V(p) for p in path]
        d = [(b - a).normalized() for a, b in zip(path, path[1:])]
        e1 = d[0].orthogonal().normalized()
        e2 = d[0].cross(e1)
        rim = [(e1 * math.cos(TAU * k / n) + e2 * math.sin(TAU * k / n)) * r for k in range(n)]
        rings = [[path[0] + o for o in rim]]
        for i in range(1, len(path)):  # slide the section along the pipe onto the plane that halves the bend
            t = d[i - 1] + (d[i] if i < len(d) else d[i - 1])
            rim = [o - d[i - 1] * (o.dot(t) / d[i - 1].dot(t)) for o in rim]
            rings.append([path[i] + o for o in rim])
        for i in range(len(d)):
            for k in range(n):
                q = [rings[i][k], rings[i + 1][k], rings[i + 1][(k + 1) % n], rings[i][(k + 1) % n]]
                self.quad(mat, reg, q, sum(q, V((0, 0, 0))) / 4 - (path[i] + path[i + 1]) / 2, oy=0)

    def arrow(self, origin, fwd, across, up, length, width, high):
        """The raised flow arrow."""
        o, f, c, n = V(origin), V(fwd), V(across), V(up)
        l, w = length / 2, width / 2
        shape = [(-l, -w * .45), (l - w, -w * .45), (l - w, -w), (l, 0), (l - w, w), (l - w, w * .45), (-l, w * .45)]
        p = [o + f * a + c * b for a, b in shape]
        q = [v + n * high for v in p]
        self.planar(S, "yellow", [q[0], q[1], q[5], q[6]], n, f, c, o)
        self.planar(S, "yellow", [q[2], q[3], q[4]], n, f, c, o)
        for i in range(7):
            j = (i + 1) % 7
            m = (shape[i][0] + shape[j][0]) / 2, (shape[i][1] + shape[j][1]) / 2
            a, b = shape[i], shape[j]
            self.quad(S, "yedge", [q[i], q[j], p[j], p[i]], f * (b[1] - a[1]) - c * (b[0] - a[0]))


body, rotor = Part("pump_body"), Part("pump_rotor")
X, Y, Z = (1, 0, 0), (0, 1, 0), (0, 0, 1)
FLOOR = 2.0  # top of the deck

# ---- skid
for sw in (-1, 1):  # long beams, in three lengths so the texture stays one pixel a pixel
    a, b = sorted((sw * 14.5, sw * 18))
    for i in range(2):
        u0, u1 = -23.5 + 23.5 * i, 23.5 * i
        body.box(S, (u0, 0, a), (u1, 2.5, b), "panel", skip="b" + ("e" if i == 0 else "w"), n="beam", s="beam")
for su in (-1, 1):  # end beams
    a, b = sorted((su * 21.2, su * 23.5))
    body.box(S, (a, 0, -14.5), (b, 2.5, 14.5), "panel", skip="bns", e="beam", w="beam")
for i in range(4):
    for k in range(2):
        u0, w0 = -21.2 + 10.6 * i, -14.5 + 14.5 * k
        body.quad(S, "deck", [(u0, FLOOR, w0), (u0 + 10.6, FLOOR, w0), (u0 + 10.6, FLOOR, w0 + 14.5), (u0, FLOOR, w0 + 14.5)], Y, ox=0)
for i in range(2):
    for k in range(3):
        u0, w0 = -23.5 + 23.5 * i, -18 + 12 * k
        body.quad(S, "panel", [(u0, 0, w0), (u0 + 23.5, 0, w0), (u0 + 23.5, 0, w0 + 12), (u0, 0, w0 + 12)], (0, -1, 0), oy=2)
for su in (-1, 1):
    for sw in (-1, 1):
        for u in (20.5,):
            body.bolt((su * u, 2.5, sw * 16.25), Y, 1.3, 1.0)

# ---- casing: one outline a cut, all with the same number of points so the cuts can be joined
ANG = [22.5 * i for i in range(9)] + [202.5, 225, 315, 337.5]
BOTTOM = 10  # the step from 225 to 315 degrees stands on the deck and is left out


def outline(u, r):
    pts = []
    for a in ANG:
        rr = r(a) if callable(r) else r
        pts.append(V((u, max(FLOOR, AX + rr * math.sin(math.radians(a))), rr * math.cos(math.radians(a)))))
    return pts


def scroll(shrink):
    """The volute grows from the suction side round to the discharge."""
    return lambda a: (17.0 - 4.0 * a / 180 if a <= 180 else 13.0 if a < 270 else 15.5) - shrink


def join(mat, reg, a, b, along=0):
    for i in range(len(a)):
        j = (i + 1) % len(a)
        if i == BOTTOM:
            continue
        q = [a[i], a[j], b[j], b[i]]
        mid = sum(q, V((0, 0, 0))) / 4
        body.quad(mat, reg, q, V((0, mid.y - AX, mid.z)) + V((along, 0, 0)), ox=i * 7)


def flat(mat, a, b, su):
    for i in range(len(a)):
        j = (i + 1) % len(a)
        if i == BOTTOM:
            continue
        body.planar(mat, "p_side", [a[i], a[j], b[j], b[i]], (su, 0, 0), Z, Y, (a[0].x, 13.5, 2))


join(P, "p_vol", outline(-4.5, scroll(0)), outline(4.5, scroll(0)))
for su in (-1, 1):
    join(P, "p_edge", outline(su * 4.5, scroll(0)), outline(su * 6, scroll(1.5)), su * 9)
    flat(P, outline(su * 6, scroll(1.5)), outline(su * 6, 11.5), su)
    join(P, "p_panel", outline(su * 6, 11.5), outline(su * 9, 11.5))
    join(P, "p_edge", outline(su * 9, 11.5), outline(su * 10, 10.4), su * 9)
    flat(P, outline(su * 10, 10.4), [V((su * 10, AX + 4.7 * math.sin(math.radians(a)), 4.7 * math.cos(math.radians(a)))) for a in ANG], su)
    # ribs from the volute down onto the suction chambers
    for a in (33, 61, 119, 147):
        d = V((0, math.sin(math.radians(a)), math.cos(math.radians(a))))
        t = V((0, d.z, -d.y)) * .7
        c = V((0, AX, 0))
        top, bot, toe = c + d * (scroll(2.2)(a)) + V((su * 5.9, 0, 0)), c + d * 11 + V((su * 5.9, 0, 0)), c + d * 11 + V((su * 9.4, 0, 0))
        lip = c + d * 12.4 + V((su * 9.4, 0, 0))
        for s in (-1, 1):
            body.quad(P, "p_rib", [top + t * s, lip + t * s, toe + t * s, bot + t * s], t * s)
        body.quad(P, "p_edge", [top - t, lip - t, lip + t, top + t], V((su, 0, 0)) + d)
        body.quad(P, "p_rib", [lip - t, lip + t, toe + t, toe - t], X if su > 0 else (-1, 0, 0))

# ---- nozzles, from casing-wide to pipe-wide


def loft(rings, regs, mats, n=12):
    at = lambda q, i: V((q[1] * math.cos(TAU * (i + .5) / n), max(2.3, AX + q[2] * math.sin(TAU * (i + .5) / n)), q[0]))
    for a, b, reg, mat in zip(rings, rings[1:], regs, mats):
        for i in range(n):
            p = [at(a, i), at(a, i + 1), at(b, i + 1), at(b, i)]
            mid = sum(p, V((0, 0, 0))) / 4
            if mid.y < 2.35:
                continue
            sg = 1 if b[0] > a[0] else -1
            normal = (p[1] - p[0]).cross(p[3] - p[0])
            if normal.dot(V((mid.x, mid.y - AX, 0))) < 0:
                normal = -normal
            body.quad(mat, reg, p, normal, ox=i * 3)


loft([(-6, 9, 9), (-13, 8.2, 8.2), (-17, 5.6, 5.6), (-19.6, 5.6, 5.6)], ["p_panel"] * 3, [P] * 3)
loft([(11, 5.9, 11.2), (17.2, 5.6, 6.6), (19.6, 5.6, 5.6)], ["p_panel"] * 2, [P] * 2)
for s in (-1, 1):
    ax = (0, 0, s)
    body.lathe(S, (0, AX, 0), ax, [(19.6, 5.4), (19.6, 6.3), (21, 6.3), (21, 7.5), (24, 7.5), (24, 4), (20.5, 4)], 12,
               ["dark", "rim", "flange", "rim", "flange", "bore"])
    body.disc(S, "bore", (0, AX, s * 20.5), Z, 4, 12, s)
    for i in range(6):
        a = TAU * i / 6
        body.bolt((6.1 * math.cos(a), AX + 6.1 * math.sin(a), s * 21), (0, 0, -s), 1.1, 1.2, .5, 4)

# ---- the split flange: four corners, the nozzles and stuffing boxes stand between them
LO, HI = 6.5, 9.5
for su in (-1, 1):
    for sw in (-1, 1):
        o = [(13, 3.5), (13, 10.5), (8.5, 15), (4, 15)]
        n = [(8, 3.5), (8, 8.5), (6.5, 10), (4, 10)]
        for i in range(3):
            g = lambda p, y: (su * p[0], y, sw * p[1])
            out = V((su * (o[i + 1][1] - o[i][1]), 0, sw * (o[i][0] - o[i + 1][0])))
            body.quad(S, "panel", [g(o[i], HI), g(o[i + 1], HI), g(n[i + 1], HI), g(n[i], HI)], Y, oy=0)
            body.quad(S, "panel", [g(o[i], LO), g(o[i + 1], LO), g(n[i + 1], LO), g(n[i], LO)], (0, -1, 0), oy=2)
            body.quad(S, "belt", [g(o[i], HI), g(o[i + 1], HI), g(o[i + 1], LO), g(o[i], LO)], out)
        for u, w in ((11.5, 6.6), (11.5, 10), (9.2, 12.6)):
            body.bolt((su * u, HI, sw * w), Y, 1.25, 1.5)
        # casing feet
        a, b = sorted((su * 6.5, su * 9.5)); c, d = sorted((sw * 8, sw * 13.6))
        body.box(P, (a, FLOOR, c), (b, 4, d), "p_rib", skip="b" + ("n" if sw > 0 else "s"))

# ---- pad with the flow arrow, name plate, lifting eyes
body.box(P, (-4.4, 20.4, -6), (4.4, 24.6, 6), "p_rib", skip="bt")
body.planar(P, "p_pad", [(-4.4, 24.6, -6), (4.4, 24.6, -6), (4.4, 24.6, 6), (-4.4, 24.6, 6)], Y, X, (0, 0, -1), (0, 24.6, 0))
body.arrow((0, 24.6, 0), Z, X, Y, 10, 5.6, .8)

for su in (-1, 1):
    body.arrow((su * 10, 15.3, 0), Z, Y, (su, 0, 0), 10, 4.4, .7)
    # lifting eye on the crest of each suction chamber
    e = (su * 7.6, 21.6, 0)
    body.box(S, (su * 7.6 - 1.2, 19.2, -1.6), (su * 7.6 + 1.2, 20.2, 1.6), "panel", skip="b")
    for s in (-1, 1):
        body.lathe(S, e, (s, 0, 0), [(.6, 2.2), (.6, 1.0)], 8, ["cap"])
    body.lathe(S, e, X, [(-.6, 2.2), (.6, 2.2)], 8, ["fin"])
    for i in range(8):  # inside of the eye
        a0, a1 = TAU * (i + .5) / 8, TAU * (i + 1.5) / 8
        q = [(e[0] + d, e[1] + math.sin(a), math.cos(a)) for d, a in ((-.6, a0), (-.6, a1), (.6, a1), (.6, a0))]
        body.quad(S, "dark", q, (0, -math.sin((a0 + a1) / 2), -math.cos((a0 + a1) / 2)))
# name plate on the suction-side shoulder of the volute
a0, a1 = (AX + scroll(0)(135) * math.sin(math.radians(135)), scroll(0)(135) * math.cos(math.radians(135))), (AX + scroll(0)(157.5) * math.sin(math.radians(157.5)), scroll(0)(157.5) * math.cos(math.radians(157.5)))
hi, lo = V((0, *a0)), V((0, *a1))
down = (lo - hi).normalized()
nrm = V((0, -down.z, down.y)); nrm = nrm if nrm.z < 0 else -nrm
mid = (hi + lo) / 2 + down * -.1
q0 = [mid + V((sx * 3.8, 0, 0)) + down * dy for sx, dy in ((1, -2.1), (-1, -2.1), (-1, 2.1), (1, 2.1))]
q1 = [p + nrm * .6 for p in q0]
x, y, w, h = R["name"]
body.add(S, q1, [(x, y), (x + w, y), (x + w, y + h), (x, y + h)], nrm)
for i in range(4):
    j = (i + 1) % 4
    body.quad(S, "brass", [q1[i], q1[j], q0[j], q0[i]], (q1[i] + q1[j]) / 2 - (q1[0] + q1[2]) / 2, oy=5)

# ---- both ends of the shaft
for su in (-1, 1):
    ax = (su, 0, 0)
    c = (0, AX, 0)
    # stuffing box and gland
    body.lathe(S, c, ax, [(10, 5), (13, 5), (13, 5.7), (13.8, 5.7), (13.8, 3.4)], 12, ["barrel", None, "rim", "gland"])
    body.lathe(S, c, ax, [(13, 5), (13, 5.7)], 12, ["gland"], only=lambda a: abs(math.sin(math.radians(a))) > .3)  # its back, but not behind the split flange
    # open guard: bars from the gland to the bearing housing, arms below
    for a in (48, 132):
        d = V((0, math.sin(math.radians(a)), math.cos(math.radians(a))))
        t = V((0, d.z, -d.y)) * .6
        for u0, u1, r0, r1 in ((13.15, 18.6, 6.3, 7.3), (13.15, 13.65, 5.3, 6.3)):  # the bar and its foot on the gland
            g = lambda u, r, s: V((su * u, AX, 0)) + d * r + t * s
            foot = r1 < 7
            if not foot:
                body.quad(S, "yellow", [g(u0, r1, -1), g(u1, r1, -1), g(u1, r1, 1), g(u0, r1, 1)], d, oy=1)
                body.quad(S, "yellow", [g(13.65, r0, -1), g(u1, r0, -1), g(u1, r0, 1), g(13.65, r0, 1)], -d, oy=6)
            for s in (-1, 1):
                body.quad(S, "yellow", [g(u0, r1, s), g(u1, r1, s), g(u1, r0, s), g(u0, r0, s)], t * s, oy=4)
            for u, o in ((u0, -1), (u1, 1)):
                body.quad(S, "yedge", [g(u, r1, -1), g(u, r1, 1), g(u, r0, 1), g(u, r0, -1)], (su * o, 0, 0))
    for sw in (-1, 1):
        a, b = sorted((su * 12.9, su * 17.6)); e, f = sorted((sw * 6.6, sw * 8.1))
        body.box(S, (a, 5, e), (b, 7.6, f), "panel")
    # bearing housing: barrel, cooling fins, end cap, split lugs, pedestal
    body.lathe(S, c, ax, [(16.8, 3.4), (16.8, 5.8), (21.4, 5.8), (22.3, 4.8), (22.3, 3.4)], 12,
               ["cap", "barrel", "fin", "cap"])
    for t in (18.4,):
        body.lathe(S, c, ax, [(t, 5.6), (t, 6.6), (t + 2, 6.6), (t + 2, 5.6)], 12, ["cap", "fin", "cap"], only=lambda a: 14 < a < 166)
    for sw in (-1, 1):
        a, b = sorted((su * 17.3, su * 21.5)); e, f = sorted((sw * 5, sw * 8.4))
        body.box(S, (a, 6.6, e), (b, 9.4, f), "panel", skip="s" if sw < 0 else "n", n="belt", s="belt", e="belt", w="belt")
        body.bolt((su * 19.4, 9.4, sw * 7), Y, 1.2, 1.3)
    a, b = sorted((su * 17.6, su * 21.1))
    for sw in (-1, 1):
        body.quad(S, "panel", [(a, 6.6, sw * 5.2), (b, 6.6, sw * 5.2), (b, FLOOR, sw * 7.2), (a, FLOOR, sw * 7.2)], (0, 0, sw), oy=1)
    for u, o in ((a, -1), (b, 1)):
        for sw in (-1, 1):
            body.quad(S, "panel", [(u, 4, 0), (u, 6.6, sw * 5.2), (u, FLOOR, sw * 7.2), (u, FLOOR, 0)], (o, 0, 0), oy=1)
    # breather on top
    body.lathe(S, (su * 19.4, 13.4, 0), Y, [(0, .9), (1.4, .9), (1.4, 1.6), (2.6, 1.6)], 6, ["brass", "brass", "brass"])
    body.disc(S, "brass", (su * 19.4, 16, 0), Y, 1.6, 6)
    # constant level oiler, on opposite sides so that one is always in view
    sw = su
    e, f = sorted((sw * 8.4, sw * 11.2))
    body.box(S, (su * 19.4 - 1.1, 7.4, e), (su * 19.4 + 1.1, 8.6, f), "brass", skip="s" if sw < 0 else "n")
    o = (su * 19.4, 8.6, sw * 10.4)
    body.lathe(S, o, Y, [(0, 1.1), (.8, 1.8), (3.8, 1.8), (4.8, 1.2)], 6, ["brass", "amber", "brass"])
    body.disc(S, "brass", (o[0], o[1] + 4.8, o[2]), Y, 1.2, 6)
    # seal flush line from the volute to the stuffing box
    for sw in (-1, 1):
        body.pipe(S, "copper", [(su * 3.5, 18, sw * 8), (su * 11.8, 18, sw * 8), (su * 11.8, 11.9, sw * 8), (su * 11.8, 11.9, sw * .8)], 1.0, 4)

# ---- pressure gauges, one on each nozzle, dials to both sides
for u, w, y0 in ((3.2, -18.2, 12), (-3.2, 18.4, 12)):
    body.lathe(S, (u, y0, w), Y, [(0, .8), (2.6, .8)], 4, ["brass"])
    body.lathe(S, (u, y0 + 4.8, w), X, [(-.9, 2.8), (.9, 2.8)], 10, ["brass"])
    for s in (-1, 1):
        x, y, rw, rh = R["dial"]
        pts = [(u + s * .9, y0 + 4.8 + 2.8 * math.sin(TAU * (i + .5) / 10), w + 2.8 * math.cos(TAU * (i + .5) / 10)) for i in range(10)]
        body.planar(S, "dial", pts, (s, 0, 0), (0, 0, -s), Y, (u + s * .9, y0 + 4.8, w))

# ---- rotor
for k, (ey, ez) in enumerate(((1, 0), (0, 1), (-1, 0), (0, -1))):  # four sides, three lengths
    for i in range(3):
        u0, u1 = -24 + 16 * i, -8 + 16 * i
        n, t = V((0, ey, ez)), V((0, -ez, ey))
        q = [V((u, AX, 0)) + n * 2 + t * 2 * s for u, s in ((u0, 1), (u1, 1), (u1, -1), (u0, -1))]
        rotor.quad(S, "shaft", q, n, ox=0)
for su in (-1, 1):
    ax, c = (su, 0, 0), (0, AX, 0)
    rotor.planar(S, "shaft_end", [(su * 24, AX + a, b) for a, b in ((2, -2), (2, 2), (-2, 2), (-2, -2))], ax, Z, Y, (su * 24, AX, 0))
    rotor.lathe(S, c, ax, [(12.9, 3), (17.7, 3)], 12, ["sleeve"])
    rotor.lathe(S, c, ax, [(21.3, 3), (22.7, 3), (22.7, 4.9), (23.5, 4.9), (23.5, 2.0)], 12, ["sleeve", "coupling", "rim", "coupling"])
    for i in range(4):
        a = TAU * (i + .5) / 4
        rotor.bolt((su * 23.5, AX + 3.75 * math.sin(a), 3.75 * math.cos(a)), ax, .8, .45)
    for i in range(6):  # fan that throws leaked liquid off the shaft and cools the bearing
        a = TAU * i / 6
        d, t = V((0, math.sin(a), math.cos(a))), V((0, math.cos(a), -math.sin(a)))
        reg = "blade_y" if i % 3 == 0 else "blade"
        g = lambda u, r, s: V((su * u, AX, 0)) + d * r + t * s
        r0, r1, h0, h1 = 2.8, 5.6, .8, 1.35
        for u, o in ((14.7, -1), (16.1, 1)):
            rotor.quad(S, reg, [g(u, r1, -h1), g(u, r1, h1), g(u, r0, h0), g(u, r0, -h0)], (su * o, 0, 0))
        for s in (-1, 1):
            rotor.quad(S, reg, [g(14.7, r1, h1 * s), g(16.1, r1, h1 * s), g(16.1, r0, h0 * s), g(14.7, r0, h0 * s)], t * s, oy=2)
        rotor.quad(S, reg, [g(14.7, r1, -h1), g(14.7, r1, h1), g(16.1, r1, h1), g(16.1, r1, -h1)], d)


# ------------------------------------------------------------------ files
def write_png(path):
    raw = b"".join(b"\0" + img[y].round().astype(np.uint8).tobytes() for y in range(SIZE))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def world(p):
    return (p.x + 8) / 16, p.y / 16, (p.z + 8) / 16


def normal(pts):
    n = V((0, 0, 0))
    for i in range(len(pts)):
        n += pts[i - 1].cross(pts[i])
    return n.normalized()


def write_obj(part):
    vs, ts, ns, lines = {}, {}, {}, []
    idx = lambda d, k: d.setdefault(k, len(d) + 1)
    for mat in (P, S):
        faces = [f for f in part.faces if f[0] == mat]
        if faces:
            lines.append(f"g {mat}\nusemtl {mat}")
        for _, pts, uvs in faces:
            n = idx(ns, "%.4f %.4f %.4f" % tuple(c + 0.0 for c in normal(pts)))
            lines.append("f " + " ".join("%d/%d/%d" % (idx(vs, "%.5f %.5f %.5f" % world(p)), idx(ts, "%.6f %.6f" % (x / SIZE, 1 - y / SIZE)), n)
                                         for p, (x, y) in zip(pts, uvs)))
    head = [f"# made by tools/pump_blender.py", f"mtllib {part.name}.mtl", f"o {part.name}"]
    (OUT / f"{part.name}.obj").write_text("\n".join(head + ["v " + v for v in vs] + ["vt " + v for v in ts] + ["vn " + v for v in ns] + lines) + "\n")
    used = [m for m in (P, S) if any(f[0] == m for f in part.faces)]
    (OUT / f"{part.name}.mtl").write_text("\n".join(f"newmtl {m}\nKd 1 1 1\nmap_Kd tfmgpetro:block/big_pump\n" + ("forge_TintIndex 0\n" if m == P else "") for m in used))
    print("PART", part.name, len(part.faces), "faces", sum(len(f[1]) - 2 for f in part.faces), "triangles")


make_atlas()
write_png(OUT / "big_pump.png")
write_obj(body)
write_obj(rotor)

# ------------------------------------------------------------------ the Blender scene (z up, so y -> z, z -> -y)
for o in list(bpy.data.objects):
    bpy.data.objects.remove(o)
scene = bpy.context.scene
image = bpy.data.images.load(str(OUT / "big_pump.png"))
image.pack()
mats = {}
for name, tint in ((P, (0.06, 0.16, 0.58, 1)), (S, (1, 1, 1, 1))):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    bsdf = nt.nodes["Principled BSDF"]
    bsdf.inputs["Roughness"].default_value = .75
    bsdf.inputs["Specular IOR Level"].default_value = .15
    tex = nt.nodes.new("ShaderNodeTexImage"); tex.image, tex.interpolation = image, "Closest"
    mix = nt.nodes.new("ShaderNodeMix"); mix.data_type, mix.blend_type = "RGBA", "MULTIPLY"
    mix.inputs[0].default_value = 1
    mix.inputs[7].default_value = tint
    nt.links.new(tex.outputs[0], mix.inputs[6]); nt.links.new(mix.outputs[2], bsdf.inputs["Base Color"])
    m.use_backface_culling = True
    mats[name] = m
pivot = V((.5, -.5, .5))
for part in (body, rotor):
    vs, fs, uv = [], [], []
    shift = pivot if part is rotor else V((0, 0, 0))
    for _, pts, uvs in part.faces:
        fs.append(range(len(vs), len(vs) + len(pts)))
        for p in pts:
            a, b, c = world(p)
            vs.append(V((a, -c, b)) - shift)
        uv += [(x / SIZE, 1 - y / SIZE) for x, y in uvs]
    me = bpy.data.meshes.new(part.name)
    me.from_pydata(vs, [], [list(f) for f in fs])
    layer = me.uv_layers.new(name="UVMap")
    for i, c in enumerate(uv):
        layer.data[i].uv = c
    me.materials.append(mats[P]); me.materials.append(mats[S])
    for poly, f in zip(me.polygons, part.faces):
        poly.material_index = 0 if f[0] == P else 1
    ob = bpy.data.objects.new(part.name, me)
    ob.location = shift
    scene.collection.objects.link(ob)
    if part is rotor:
        for f, a in ((1, 0), (41, TAU)):
            ob.rotation_euler.x = a
            ob.keyframe_insert("rotation_euler", index=0, frame=f)
        for curve in ob.animation_data.action.layers[0].strips[0].channelbags[0].fcurves:
            for key in curve.keyframe_points:
                key.interpolation = "LINEAR"
scene.frame_start, scene.frame_end, scene.render.fps = 1, 40, 20
sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
sun.data.energy, sun.data.angle = 3.0, .1
sun.rotation_euler = (math.radians(38), math.radians(-14), math.radians(-28))
scene.collection.objects.link(sun)
w = bpy.data.worlds.new("Studio"); scene.world = w; w.use_nodes = True
w.node_tree.nodes["Background"].inputs[0].default_value = (.52, .53, .55, 1)
w.node_tree.nodes["Background"].inputs[1].default_value = .9
cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
cam.data.lens = 60
scene.collection.objects.link(cam); scene.camera = cam
VIEWS = {  # where the camera stands, in game directions (x, y, z) from the middle of the pump
    "front": (4.2, 3.4, -5.3), "back": (-4.2, 3.4, 5.3), "top": (0, 7.0, .01), "side": (.0, .9, -6.4), "end": (6.6, .7, 0.01), "low": (4.8, 1.0, 5.2),
    "close": (3.8, 2.4, -2.4),
}


def look(at):
    target = V((.5, -.5, .72))
    if at == "close":
        target = V((1.25, -.45, .6))
    x, y, z = VIEWS[at]
    cam.location = V((.5, -.5, .72)) + V((x, -z, y))
    cam.rotation_euler = (target - cam.location).to_track_quat("-Z", "Y").to_euler()


look("front")
scene.render.resolution_x, scene.render.resolution_y = 800, 620
scene.view_settings.view_transform = "Standard"
scene.render.engine = "CYCLES"
scene.cycles.samples = 24
bpy.ops.wm.save_as_mainfile(filepath=str(OUT / "big_pump.blend"), compress=True)
if "--preview" in ARGS:
    for view in ARGS[ARGS.index("--preview") + 1:] or [v for v in VIEWS]:
        look(view)
        scene.render.filepath = str(OUT / f"view_{view}.png")
        bpy.ops.render.render(write_still=True)
