"""
Models the big-bore overland pipeline in Blender and exports it for the game. Everything comes from this file: geometry,
texture atlas, OBJ/MTL, the .blend and the previews. Same helpers and palette as tools/pump_blender.py.

  flatpak run --filesystem=host org.blender.Blender -b --factory-startup -P pipeline_blender.py -- OUT_DIR [--preview]

The flatpak cannot see the network share: run a local copy with a local OUT_DIR and copy the results back:
obj, mtl and pipeline.png to art/pipeline/, pipeline.blend to art/.

Coordinates in here are pixels (16 a block) measured from the middle of the block on all three axes, -8..8, y up.
Two materials: "painted" is grey-white and gets the dye colour in game, "steel" is everything else.
"""
import math
import struct
import sys
import zlib
from pathlib import Path

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector as V

ARGS = sys.argv[sys.argv.index("--") + 1:]
OUT = Path(ARGS[0])
OUT.mkdir(parents=True, exist_ok=True)
W, H = 128, 64
TAU = math.tau
P, S = "painted", "steel"
X, Y, Z = (1, 0, 0), (0, 1, 0), (0, 0, 1)

# ------------------------------------------------------------------ atlas: name -> x, y, width, height (from the top left)
R = {
    "p_pipe": (0, 0, 36, 16), "p_ball": (36, 0, 16, 16), "p_body": (52, 0, 40, 14), "p_edge": (52, 14, 40, 2),
    "flange_n": (92, 0, 16, 16), "flange_s": (108, 0, 12, 12), "bolt_top": (121, 0, 3, 3), "bolt_side": (121, 4, 2, 2),
    "band": (0, 16, 48, 3), "rim": (0, 19, 48, 2), "bolts": (0, 21, 48, 2), "panel": (48, 16, 24, 16), "deck": (72, 16, 16, 16),
    "concrete": (0, 24, 32, 8), "red": (88, 16, 12, 12), "cap": (100, 16, 12, 12), "ctrl": (112, 16, 6, 7), "dial": (118, 16, 6, 6),
    "brass": (112, 24, 10, 8), "lamp": (124, 16, 4, 4), "shaft": (32, 24, 16, 4), "hazard": (0, 32, 32, 2),
}


def hexc(s):
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float)


STEEL = [hexc(c) for c in ("1B1D20", "25272A", "32363A", "42474C", "555B61", "6B7278", "8A9093", "A9AFB1")]
rng = np.random.default_rng(7)
img = np.zeros((H, W, 4))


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
    paint("p_pipe", 224, False, .04)  # no edges: runs on from block to block
    paint("p_ball", 224, False, .04)
    paint("p_body", 218, True, .05, 5)
    paint("p_edge", 244, False, .03)
    disc("flange_n", [(5.4, 0), (5.9, 2), (9, 5)])
    studs("flange_n", ((2, 2), (7, 0), (0, 7)))
    disc("flange_s", [(3.9, 0), (4.3, 2), (9, 4)])
    for a, b in ((1, 3), (3, 1)):  # eight small bolts round the bore
        for x in (a, 11 - a):
            for y in (b, 11 - b):
                put("flange_s", x, y, STEEL[7])
    for i, c in enumerate((7, 7, 6, 7, 6, 5, 6, 5, 4)):
        put("bolt_top", i % 3, i // 3, STEEL[c])
    for i, c in enumerate((6, 5, 4, 3)):
        put("bolt_side", i % 2, i // 2, STEEL[c])
    metal("band", 4, False, .05)
    metal("rim", 4, False, .06)
    for x in range(48):
        put("band", x, 0, STEEL[2]); put("band", x, 2, STEEL[2])
        put("rim", x, 0, STEEL[6])
        for y in (0, 1):  # one bolt a side on the back of every flange
            put("bolts", x, y, STEEL[(4, 7, 5, 3)[x % 4] if y == 0 else (4, 5, 1, 3)[x % 4]])
    metal("panel", 3, True, .05)
    metal("deck", 2, False, .03)
    for y in range(0, 16, 4):  # tread plate
        for x in range(0, 16, 4):
            o = 2 if (y // 4) % 2 else 0
            put("deck", (x + o) % 16, y + 1, STEEL[4]); put("deck", (x + o + 1) % 16, y + 1, STEEL[4]); put("deck", (x + o + 1) % 16, y + 2, STEEL[1])
    metal("concrete", 2, True, .09, [hexc(c) for c in ("6E6B65", "7F7C75", "8E8B83", "9C9990", "ABA89F")])
    metal("red", 2, False, .06, [hexc(c) for c in ("6E1B14", "8E241A", "B23324", "CC4A34", "E0705A")])
    disc("cap", [(2.4, 2), (9, 4)])
    for y in range(7):  # door of the control box: screen, two buttons
        for x in range(6):
            put("ctrl", x, y, STEEL[5 if y == 0 or x == 0 else 2 if y == 6 or x == 5 else 4])
    for x in range(1, 5):
        put("ctrl", x, 1, hexc("12301E")); put("ctrl", x, 2, hexc("12301E"))
    for x, y, c in ((1, 2, "58D06A"), (2, 1, "58D06A"), (3, 2, "3C9A4E"), (4, 1, "58D06A"), (1, 4, "D23A28"), (3, 4, "F2BE3A"), (4, 4, "1B1D20")):
        put("ctrl", x, y, hexc(c))
    for y in range(6):
        for x in range(6):
            put("dial", x, y, hexc("E9E6D8"))
    for x, y, c in ((2, 3, "2A2A2A"), (3, 2, "C22A1E"), (4, 1, "C22A1E")):
        put("dial", x, y, hexc(c))
    metal("brass", 2, True, .08, [hexc(c) for c in ("6B4A18", "94692A", "BC8C3C", "D7AC58", "F0D08A")])
    for y in range(4):
        for x in range(4):
            put("lamp", x, y, hexc(("249A3A", "3CC850", "6EEB78", "C8FFC4")[y]))
    for x in range(16):
        for y, c in enumerate((7, 6, 5, 4)):
            put("shaft", x, y, STEEL[c])
    for x in range(32):
        for y in range(2):
            put("hazard", x, y, hexc("E0A21E") if (x + y) % 4 < 2 else STEEL[0])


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

    def bolt_ring(self, centre, axis, r0, r1, n=12, reg="bolts", phase=.5):
        """A ring seen face on (it looks along axis), one bolt painted on every side."""
        axis, c = V(axis), V(centre)
        e1 = V((0, 0, 1)) if abs(axis.z) < .5 else V((1, 0, 0))
        e2 = V((0, 1, 0)) if abs(axis.y) < .5 else V((1, 0, 0))
        at = lambda i, r: c + (e1 * math.cos(TAU * (i + phase) / n) + e2 * math.sin(TAU * (i + phase) / n)) * r
        x, y, w, h = R[reg]
        for i in range(n):
            a = x + i * 4 % w
            self.add(S, [at(i, r1), at(i + 1, r1), at(i + 1, r0), at(i, r0)], [(a, y), (a + 4, y), (a + 4, y + h), (a, y + h)], axis)


BIG, O = 6.5, (0, 0, 0)  # radius of the pipeline over its corners
BALL = 7.0  # the ball of the joint stands a little proud and hides the inner ends of the arms

# ---- straight: the pipe and, floating a hair above it, a coupling band with its lock
straight = Part("straight")
straight.lathe(P, O, Z, [(-8, BIG), (8, BIG)], 12, ["p_pipe"])
straight.lathe(S, O, Z, [(-1.5, BIG + .35), (1.5, BIG + .35)], 12, ["band"])
straight.box(S, (-1.5, 6, -1), (1.5, 7.5, 1), "panel", skip="b")

# ---- joint: the hull of three 12-sided rings, so that it looks the same from all six directions
joint = Part("joint")
bm = bmesh.new()
for i in range(12):
    a, b = BALL * math.cos(TAU * (i + .5) / 12), BALL * math.sin(TAU * (i + .5) / 12)
    for p in ((a, b, 0), (0, a, b), (b, 0, a)):
        bm.verts.new(p)
bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
bmesh.ops.convex_hull(bm, input=bm.verts)
bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(.5), verts=bm.verts, edges=bm.edges)
HULL = [(f.normal.copy(), f.verts[0].co.copy()) for f in bm.faces]
for f in bm.faces:
    n = f.normal
    k = max(range(3), key=lambda i: abs(n[i]))
    ex = V((0, 0, 1)) if k == 0 else V((1, 0, 0))
    ey = V((0, 1, 0)) if k != 1 else V((0, 0, 1))
    joint.planar(P, "p_ball", [v.co.copy() for v in f.verts], n, ex, ey, O)
bm.free()
RIM = [V((BIG * math.cos(TAU * (i + .5) / 12), BIG * math.sin(TAU * (i + .5) / 12), 0)) for i in range(12)]
# the arm starts as far out as the ball still hides its end: two arms then hardly overlap
ARM = -max(t / 20 for t in range(60) if all(n.dot(q - V((0, 0, t / 20)) - c) < -.05 for n, c in HULL for q in RIM))
print("PART arm starts at", ARM)

arm = Part("arm")
arm.lathe(P, O, Z, [(-8, BIG), (ARM, BIG)], 12, ["p_pipe"])

# ---- flange: rim and back; its front lies against the neighbour
flange = Part("flange")
flange.lathe(S, O, Z, [(-8, 7.5), (-6, 7.5)], 12, ["rim"])
flange.bolt_ring((0, 0, -6), Z, 6.3, 7.5)

# ---- support: concrete sleeper, two steel cheeks, anchor bolts
support = Part("support")
support.box(S, (-7.5, -8, -3), (7.5, -6, 3), "concrete")
for s in (-1, 1):
    a, b, c, d = (s * 4.0, -6), (s * 7.2, -6), (s * 6.8, -2.4), (s * 5.6, -2.4)
    for z in (-1.5, 1.5):
        support.quad(S, "panel", [(*d, z), (*c, z), (*b, z), (*a, z)], (0, 0, z))
    support.quad(S, "panel", [(*c, -1.5), (*c, 1.5), (*b, 1.5), (*b, -1.5)], (s, 0, 0))
    support.quad(S, "panel", [(*d, -1.5), (*c, -1.5), (*c, 1.5), (*d, 1.5)], Y)
    support.box(S, (s * 6 - .7, -6, 1.7), (s * 6 + .7, -5.2, 2.7), "bolt_side", skip="bn")
    support.box(S, (s * 6 - .7, -6, -2.7), (s * 6 + .7, -5.2, -1.7), "bolt_side", skip="bs")

# ---- terminal
term = Part("terminal")
term.box(S, (-8, -8, -8), (8, -7, 8), "panel", t="deck", n="hazard", s="hazard", e="hazard", w="hazard")
for x, z in ((-1, -1), (1, -1), (-1, 1)):
    term.bolt((x * 6.9, -7, z * 6.9), Y, 1.0, 1.0, .5, 4)
# the pipeline's flange, the pipe behind it
term.lathe(P, O, Z, [(-6, BIG), (-2.5, BIG)], 12, ["p_pipe"])
term.lathe(S, O, Z, [(-8, 7.5), (-6, 7.5)], 12, ["rim"])
term.bolt_ring((0, 0, -6), Z, 6.3, 7.5)
term.disc(S, "flange_n", (0, 0, -8), Z, 7.5, 12, -1)
# three nozzles for Create's pipes
for ax in ((1, 0, 0), (-1, 0, 0), (0, 0, 1)):
    v = V(ax)
    term.lathe(P, O, ax, [(4, 4.7), (6.5, 4.7)], 12, ["p_body"])
    term.lathe(S, O, ax, [(6.5, 6), (8, 6)], 12, ["rim"])
    term.bolt_ring(v * 6.5, -v, 4.5, 6)
    term.disc(S, "flange_s", v * 8, [abs(c) for c in ax], 6, 12, 1 if sum(ax) > 0 else -1)
# valve body, bonnet, yoke, hand wheel
term.lathe(P, O, Y, [(-7, 6.2), (6.6, 6.2), (8.4, 4.6)], 12, ["p_body", "p_edge"])
term.lathe(S, O, Y, [(8.4, 4), (8.4, 5.6), (10, 5.6), (10, 1)], 12, ["cap", "rim", "cap"])
for i in range(6):
    a = TAU * i / 6
    term.bolt((4.4 * math.sin(a), 10, 4.4 * math.cos(a)), Y, .95, .9, .5, 4)
term.lathe(P, O, Y, [(10, 2.6), (13, 1.7)], 8, ["p_body"])
term.disc(S, "cap", (0, 13, 0), Y, 1.7, 8)
term.lathe(S, O, Y, [(13, .8), (19.4, .8)], 4, ["shaft"])
term.disc(S, "bolt_top", (0, 19.4, 0), Y, .8, 4)
WH = (0, 17, 0)
term.lathe(S, WH, Y, [(-.8, 6.4), (.8, 6.4), (.8, 4.9), (-.8, 4.9), (-.8, 6.4)], 12, ["red"] * 4)
term.lathe(S, WH, Y, [(-1, 1.6), (1, 1.6), (1, .7)], 6, ["red", "red"])
term.disc(S, "red", (0, 16, 0), Y, 1.6, 6, -1)
for i in range(4):
    a = TAU * i / 4
    d, t = V((math.cos(a), 0, math.sin(a))), V((-math.sin(a), 0, math.cos(a))) * .6
    g = lambda r, s, y: d * r + t * s + V((0, 17 + y, 0))
    for y in (-.5, .5):
        term.quad(S, "red", [g(1.2, -1, y), g(5.1, -1, y), g(5.1, 1, y), g(1.2, 1, y)], (0, y, 0))
    for s in (-1, 1):
        term.quad(S, "red", [g(1.2, s, .5), g(5.1, s, .5), g(5.1, s, -.5), g(1.2, s, -.5)], t * s)
# pressure gauge above the pipe, dials to the north and the south
gx, gy, gz = -5.0, 12, -5.0
term.lathe(S, (gx, 4, gz), Y, [(-1, .8), (5.5, .8)], 4, ["brass"])
term.lathe(S, (gx, gy, gz), Z, [(-1, 2.9), (1, 2.9)], 10, ["brass"])
for s in (-1, 1):
    pts = [(gx + 2.9 * math.cos(TAU * (i + .5) / 10), gy + 2.9 * math.sin(TAU * (i + .5) / 10), gz + s) for i in range(10)]
    term.planar(S, "dial", pts, (0, 0, s), (s, 0, 0), Y, (gx, gy, gz + s))
# control box on its post, lamp on top
term.box(S, (6.1, -7, 6.1), (7.5, 7, 7.5), "panel", skip="tb")
term.box(S, (4.4, 6.6, 1.6), (7.9, 13.6, 7.6), "panel")
x, y, w, h = R["ctrl"]
term.add(S, [(7.95, 13.6, 7.6), (7.95, 13.6, 1.6), (7.95, 6.6, 1.6), (7.95, 6.6, 7.6)], [(x, y), (x + w, y), (x + w, y + h), (x, y + h)], X)
term.lathe(S, (6.2, 13.6, 4.6), Y, [(0, 1.3), (2, 1.0)], 6, ["lamp"])
term.disc(S, "lamp", (6.2, 15.6, 4.6), Y, 1.0, 6)

PARTS = [straight, joint, arm, flange, support, term]
BUDGET = dict(straight=60, joint=80, arm=40, flange=60, support=60, terminal=900)


# ------------------------------------------------------------------ files
def write_png(path):
    raw = b"".join(b"\0" + img[y].round().astype(np.uint8).tobytes() for y in range(H))
    chunk = lambda t, d: struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 6, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def world(p):
    return (p.x + 8) / 16, (p.y + 8) / 16, (p.z + 8) / 16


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
            n = idx(ns, "%.4f %.4f %.4f" % tuple(round(c, 4) + 0.0 for c in normal(pts)))
            lines.append("f " + " ".join("%d/%d/%d" % (idx(vs, "%.5f %.5f %.5f" % world(p)), idx(ts, "%.6f %.6f" % (x / W, 1 - y / H)), n)
                                         for p, (x, y) in zip(pts, uvs)))
    head = ["# made by tools/pipeline_blender.py", f"mtllib {part.name}.mtl", f"o {part.name}"]
    (OUT / f"{part.name}.obj").write_text("\n".join(head + ["v " + v for v in vs] + ["vt " + v for v in ts] + ["vn " + v for v in ns] + lines) + "\n")
    used = [m for m in (P, S) if any(f[0] == m for f in part.faces)]
    (OUT / f"{part.name}.mtl").write_text("\n".join(f"newmtl {m}\nKd 1 1 1\nmap_Kd tfmgpetro:block/pipeline\n" + ("forge_TintIndex 0\n" if m == P else "") for m in used))


def check(name):
    """Reads the file back the way the game will."""
    v, vt, vn, tris = [], [], [], 0
    for line in (OUT / f"{name}.obj").read_text().splitlines():
        k, *a = line.split()
        if k in ("v", "vt", "vn"):
            {"v": v, "vt": vt, "vn": vn}[k].append(tuple(map(float, a)))
        elif k == "f":
            assert 3 <= len(a) <= 4
            tris += len(a) - 2
            for c in a:
                i, j, n = map(int, c.split("/"))
                assert 1 <= i <= len(v) and 1 <= j <= len(vt) and 1 <= n <= len(vn), name
    assert all(0 <= c <= 1 for t in vt for c in t), name + " uv"
    lo, hi = [min(p[i] for p in v) for i in range(3)], [max(p[i] for p in v) for i in range(3)]
    assert min(lo) >= 0 and max(hi[0], hi[2]) <= 1 and hi[1] <= (1.75 if name == "terminal" else 1), (name, lo, hi)
    if name == "straight":
        ring = lambda z: sorted(p[:2] for p in v if p[2] == z)
        assert ring(0) == ring(1) and len(ring(0)) == 12
    assert tris <= BUDGET[name], (name, tris)
    print("PART", name, tris, "triangles, bounds", [round(c, 3) for c in lo], [round(c, 3) for c in hi])


make_atlas()
write_png(OUT / "pipeline.png")
for part in PARTS:
    print("TRIS", part.name, sum(len(f[1]) - 2 for f in part.faces))
    write_obj(part)
for part in PARTS:
    check(part.name)

# ------------------------------------------------------------------ the Blender scene (z up, so y -> z, z -> -y)
for o in list(bpy.data.objects):
    bpy.data.objects.remove(o)
scene = bpy.context.scene
image = bpy.data.images.load(str(OUT / "pipeline.png"))
image.pack()
mats = {}
for name, tint in ((P, (.20, .42, .24, 1)), (S, (1, 1, 1, 1))):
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
SWAP = Matrix(((1, 0, 0), (0, 0, -1), (0, 1, 0)))
meshes = {}
for part in PARTS:  # meshes are centred on the middle of the block
    vs, fs, uv = [], [], []
    for _, pts, uvs in part.faces:
        fs.append(list(range(len(vs), len(vs) + len(pts))))
        vs += [SWAP @ (p / 16) for p in pts]
        uv += [(x / W, 1 - y / H) for x, y in uvs]
    me = bpy.data.meshes.new(part.name)
    me.from_pydata(vs, [], fs)
    layer = me.uv_layers.new(name="UVMap")
    for i, c in enumerate(uv):
        layer.data[i].uv = c
    me.materials.append(mats[P]); me.materials.append(mats[S])
    for poly, f in zip(me.polygons, part.faces):
        poly.material_index = 0 if f[0] == P else 1
    meshes[part.name] = me
TURN = {"n": Matrix.Identity(3), "s": Matrix.Rotation(math.pi, 3, "Y"), "e": Matrix.Rotation(-math.pi / 2, 3, "Y"), "w": Matrix.Rotation(math.pi / 2, 3, "Y"),
        "u": Matrix.Rotation(math.pi / 2, 3, "X"), "d": Matrix.Rotation(-math.pi / 2, 3, "X")}
for d, v in dict(n=(0, 0, -1), s=(0, 0, 1), e=(1, 0, 0), w=(-1, 0, 0), u=(0, 1, 0), d=(0, -1, 0)).items():
    assert (TURN[d] @ V((0, 0, -1)) - V(v)).length < 1e-5, d
line = bpy.data.collections.new("line"); scene.collection.children.link(line)


def place(name, at, to="n", where=line):
    ob = bpy.data.objects.new(name, meshes[name])
    ob.matrix_world = Matrix.Translation(SWAP @ V(at)) @ (SWAP @ TURN[to] @ SWAP.transposed()).to_4x4()
    where.objects.link(ob)


place("terminal", (0, 0, 0))
place("flange", (0, 0, -1), "s")
for z in range(-1, -4, -1):
    place("straight", (0, 0, z))
place("support", (0, 0, -2))
place("joint", (0, 0, -4)); place("arm", (0, 0, -4), "s"); place("arm", (0, 0, -4), "e")
for x in (1, 2, 3):
    place("straight", (x, 0, -4), "e")
place("support", (1, 0, -4), "e"); place("support", (3, 0, -4), "e")
place("joint", (4, 0, -4)); place("arm", (4, 0, -4), "w"); place("arm", (4, 0, -4), "u")
place("straight", (4, 1, -4), "u")
place("joint", (4, 2, -4)); place("arm", (4, 2, -4), "d"); place("arm", (4, 2, -4), "s")
place("straight", (4, 2, -3)); place("flange", (4, 2, -3), "s")
pieces = bpy.data.collections.new("pieces"); scene.collection.children.link(pieces)
for i, part in enumerate(PARTS):
    place(part.name, (i * 2 - 3, 0, 5), where=pieces)
sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
sun.data.energy, sun.data.angle = 3.0, .1
sun.rotation_euler = (math.radians(-38), math.radians(20), 0)
scene.collection.objects.link(sun)
w = bpy.data.worlds.new("Studio"); scene.world = w; w.use_nodes = True
w.node_tree.nodes["Background"].inputs[0].default_value = (.52, .53, .55, 1)
w.node_tree.nodes["Background"].inputs[1].default_value = .9
cam = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
scene.collection.objects.link(cam); scene.camera = cam
VIEWS = {"line": ((-5.5, 5, -9.5), (1.7, .4, -2.2), 50), "line_back": ((8.5, 4, 4), (1.7, .3, -2.4), 50),
         "terminal": ((2.7, 2.1, -3.0), (0, .3, 0), 60), "terminal_back": ((3.0, 1.9, 2.8), (0, .3, 0), 60)}


def look(view):
    at, to, cam.data.lens = VIEWS[view]
    cam.location = SWAP @ V(at)
    cam.rotation_euler = (SWAP @ V(to) - cam.location).to_track_quat("-Z", "Y").to_euler()


look("line")
scene.render.resolution_x, scene.render.resolution_y = 960, 680
scene.view_settings.view_transform = "Standard"
scene.render.engine = "CYCLES"
scene.cycles.samples = 24
bpy.ops.wm.save_as_mainfile(filepath=str(OUT / "pipeline.blend"), compress=True)
if "--preview" in ARGS:
    pieces.hide_render = True
    for view in VIEWS:
        look(view)
        scene.render.filepath = str(OUT / f"view_{view}.png")
        bpy.ops.render.render(write_still=True)
