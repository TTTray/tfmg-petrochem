"""The Big Steel and Big Copper Pipe: our pipeline's round, bolted look, thicker. client/BigPipeModel.java puts a pipe together from these parts.

Names: bigpipe_<m>_..., m = s steel, c copper, p painted (takes the dye). Flanges, plugs and supports are always metal.
Directions and the bits of a node's mask are in the order of Minecraft's Direction: down, up, north, south, west, east."""
import itertools, math

H, C = 6.6, 2.8      # the pipe: 13.2 across, chamfer
FH, FK = 7.96, 3.3   # its flanges stay inside the block, so lines side by side never touch
DIRS = ("down", "up", "north", "south", "west", "east")
VEC = ((0, -1, 0), (0, 1, 0), (0, 0, -1), (0, 0, 1), (-1, 0, 0), (1, 0, 0))
CUTS = {"full": (-8, 8), "low": (-3, 8), "high": (-8, 3), "both": (-3, 3)}  # an end that narrows is left off
SHEET = {"s": ("steel_pipes", "steel_glass_fluid_pipe"), "c": ("create:pipes", "create:glass_fluid_pipe")}


def parts(P):
    V, Part, ch, tf, tq, quad, skin, hexa = P.V, P.Part, P.ch, P.tf, P.tq, P.quad, P.skin, P.hexa
    zero = lambda: V((0, 0, 0))
    turn = (P.RX(90), P.RX(-90), P.RY(180), None, P.RY(-90), P.RY(90))  # from towards south to each direction
    axes = {"x": P.RY(90), "y": P.RX(-90), "z": None}
    dark = lambda: skin("iron", 6, 16, "coat")

    def side(p, m, k, A, B, o, v0, v1):
        """one of the eight sides between the edges A and B; v0..v1 of the 16 rows. A flat takes the middle of the pipe's sheet, a corner its soft edge"""
        if m == "p":
            flat = k % 2 == 0; t = skin("paint_b", 8 if flat else 4, max(1, round(v1 - v0)), "pf" if flat else "pc")
            tq(p, t, [A[0], A[1], B[1], B[0]], o); return
        s = SHEET[m][0]
        if k % 2 == 0: tq(p, tf(1, v0, 7, v1 - v0, s), [A[0], A[1], B[1], B[0]], o)
        else:
            a, b = (A[0] + A[1]) / 2, (B[0] + B[1]) / 2; tq(p, tf(5, v0, 2, v1 - v0, s), [A[0], a, b, B[0]], o); tq(p, tf(1, v0, 2, v1 - v0, s), [a, A[1], B[1], b], o)

    def tube(p, m, z0, z1, inside=False, skip=(), h=H, c=C):
        q = ch(h, c)
        for i in range(8):
            if i in skip: continue
            a, b = q[i], q[(i + 1) % 8]; A, B = [V((*a, z0)), V((*b, z0))], [V((*a, z1)), V((*b, z1))]; o = V((a[0] + b[0], a[1] + b[1], 0))
            side(p, m, i, A, B, o, z0 + 8, z1 + 8)
            if inside: quad(p, dark(), [*A, *B[::-1]], -o)
        return p

    def metal(m, x, y, w, h): return tf(x, y, w, h, SHEET[m][0])
    # a steel one has flanges of dark iron: that tells it from the pipeline, whose flanges are steel
    def rim(m, x, y, w, h, tone): return skin("iron", max(1, int(w)), max(1, int(h)), tone) if m == "s" else metal(m, x, y, w, h)

    def edge(p, m, z0, z1, h, c):
        """the rim of a plate"""
        q = ch(h, c)
        for i in range(8):
            a, b = q[i], q[(i + 1) % 8]; t = rim(m, 19, 22 if i % 2 == 0 else 25, 2, 10 if i % 2 == 0 else 4, "l3")
            tq(p, t, [V((*a, z0)), V((*a, z1)), V((*b, z1)), V((*b, z0))], V((a[0] + b[0], a[1] + b[1], 0)))

    def ring(p, t, z, s, qo, qi):
        for i in range(8): p.poly(t, [V((*qo[i], z)), V((*qo[(i + 1) % 8], z)), V((*qi[(i + 1) % 8], z)), V((*qi[i], z))], [(0, 1), (1, 1), (1, 0), (0, 0)], (0, 0, s))

    def flange(m, nuts, thick=2.2):
        """half a bolted joint at the +z face: seal, plate, and eight heads or nuts"""
        p = Part(); at = lambda d: 8 - d; lit, field = rim(m, 22, 22, 10, 1, "l5"), rim(m, 4, 27, 6, 2, "l4")
        edge(p, m, at(.4), at(0), 7.4, 3.05); edge(p, m, at(thick), at(.4), FH, FK)
        ring(p, field, at(.4), 1, ch(FH, FK), ch(7.3, 3))
        ring(p, lit, at(thick), -1, ch(FH, FK), ch(7.55, 3.12)); ring(p, field, at(thick), -1, ch(7.55, 3.12), ch(H - .15, C - .06))
        ring(p, field, 7.98, 1, ch(7.4, 3.05), ch(5.4, 2.3))  # the face, seen where the line is open
        for k in range(8):
            a = math.radians(22.5 + 45 * k); x, y = 7.18 * math.cos(a), 7.18 * math.sin(a)
            hexa(p, "z", at(thick + .8), at(thick), x, y, .62, a, caps=(True, False))
            if nuts: hexa(p, "z", at(thick + 1.25), at(thick + .8), x, y, .34, a, "iron", (True, False))
        return p

    def cone(m):
        """narrows from the pipe to the neck of a small flange"""
        p = Part(); A, B = ch(H, C), ch(4.5, 1.9)
        for i in range(8):
            a0, a1, b0, b1 = V((*A[i], 3)), V((*A[(i + 1) % 8], 3)), V((*B[i], 6.2)), V((*B[(i + 1) % 8], 6.2)); o = V((a0.x + a1.x, a0.y + a1.y, 5))
            side(p, m, i, [a0, a1], [b0, b1], o, 11, 14)
        return p

    def small(m):
        """the flange of a small pipe: twelve across like theirs"""
        p = Part(); field = rim(m, 4, 27, 6, 2, "l3"); edge(p, m, 6, 8, 6, 2.5); ring(p, field, 6, -1, ch(6, 2.5), ch(4.3, 1.8)); ring(p, field, 7.98, 1, ch(6, 2.5), ch(3.6, 1.5))
        for x, y in itertools.product((-4.1, 4.1), repeat=2): hexa(p, "z", 5.4, 6, x, y, .6, 0, caps=(True, False))
        return p

    def plate(p, m, z, s, h=H, c=C):
        q = ch(h, c); p.poly(metal(m, 2, 22, 10, 10), [V((*a, z)) for a in q], [(.5 + a[0] / (2 * h), .5 + a[1] / (2 * h)) for a in q], (0, 0, s))
        return p

    def collar(m):
        """at a bend or branch there is no room to narrow: a blank flange with the small one in its middle"""
        p = flange(m, False, 1.6); plate(p, m, 6.4, -1, 5, 2.1); ring(p, rim(m, 4, 27, 6, 2, "l3"), 7.97, 1, ch(5.4, 2.3), ch(0, 0)); return p

    def bend(p, m, d1, d2, h=H, c=C, S=6):
        d1, d2 = V(d1), V(d2); O = (d1 + d2) * 8; N = d1.cross(d2); Q = ch(h, c)
        def at(t):
            a = math.pi / 2 * t; u = -d2 * math.cos(a) - d1 * math.sin(a); return [O + u * (8 + x) + N * y for x, y in Q]
        for i in range(S):
            A, B = at(i / S), at((i + 1) / S); mid = sum(A + B, zero()) / 16
            for k in range(8):
                n = (k + 1) % 8; o = (A[k] + A[n] + B[n] + B[k]) / 4 - mid
                side(p, m, k, [V(A[k]), V(A[n])], [V(B[k]), V(B[n])], o, i * 16 / S, (i + 1) * 16 / S)
        return p

    def fitting(p, m, mask):
        """three arms round a corner: a forged block with short necks"""
        a, b = H, H - C  # the octagon of the pipe on each face of a cube with its edges taken off
        def flat(k, s):  # corners of the octagon on the face towards s along axis k
            u, w = [i for i in range(3) if i != k]; out = []
            for x, y in ((a, b), (b, a), (-b, a), (-a, b), (-a, -b), (-b, -a), (b, -a), (a, -b)):
                v = [0, 0, 0]; v[k] = s * a; v[u] = x; v[w] = y; out.append(V(v))
            return out
        t = metal(m, 2, 22, 10, 10) if m != "p" else skin("paint_b", 10, 10, "pc")
        for d, vec in enumerate(VEC):
            k = next(i for i in range(3) if vec[i]); s = vec[k]
            if not mask >> d & 1:
                q = flat(k, s); u, w = [i for i in range(3) if i != k]; p.poly(t, q, [(.5 + v[u] / (2 * a), .5 + v[w] / (2 * a)) for v in q], vec)
        edge_t = metal(m, 6, 0, 1, 16) if m != "p" else skin("paint_b", 4, 13, "pc")
        for i, j in itertools.combinations(range(3), 2):
            k = 3 - i - j
            for si, sj in itertools.product((-1, 1), repeat=2):
                def pt(on_i, z):
                    v = [0, 0, 0]; v[i] = si * (a if on_i else b); v[j] = sj * (b if on_i else a); v[k] = z; return V(v)
                o = [0, 0, 0]; o[i] = si; o[j] = sj; p.poly(edge_t, [pt(True, -b), pt(True, b), pt(False, b), pt(False, -b)], [(0, 0), (0, 1), (1, 1), (1, 0)], o)
        for s in itertools.product((-1, 1), repeat=3):
            q = [V([s[i] * (a if i == k else b) for i in range(3)]) for k in range(3)]; p.poly(edge_t, q, [(0, 0), (1, 0), (.5, 1)], s)

    def node(m, mask):
        arms = [d for d in range(6) if mask >> d & 1]; p = Part()
        pairs = [d for d in arms if d % 2 == 0 and d + 1 in arms]
        if len(arms) == 2: bend(p, m, VEC[arms[0]], VEC[arms[1]]); return p
        if len(arms) > 2 and not pairs:
            fitting(p, m, mask)
            for d in arms: p.add(tube(Part(), m, H, 8), R=turn[d])
            return p
        for d in arms:  # the arms cut to each other along the mitres
            a = Part().add(tube(Part(), m, -H, 8), R=turn[d])
            if len(arms) == 1: plate(q := Part(), m if m != "p" else "s", -H, -1); a.add(q, R=turn[d])
            planes = [(V(VEC[d]) - V(VEC[e]), 0) for e in arms if e != d]
            p.add(P.clip(a, planes) if planes else a)
        return p

    def window(m, z0, z1):
        p = tube(Part(), m, z0, z1, inside=True, skip=(0, 2, 4, 6)); q = ch(H, C)
        for i in (0, 2, 4, 6):
            a, b = q[i], q[i + 1]; o = V((a[0] + b[0], a[1] + b[1], 0)); pts = [V((*a, z0)), V((*b, z0)), V((*b, z1)), V((*a, z1))]
            for s in (o, -o): tq(p, tf(0, 9, z1 - z0, 6, SHEET[m][1]), pts, s, True)
        return p

    def support(m):
        """a saddle on a foot, for a line that lies on the ground"""
        p = Part().box((-7, -8, -3), (7, -7.2, 3), "andesite", "frame")
        for s in (-1, 1): p.box((s * 3.6 - 1.3, -7.2, -1.9), (s * 3.6 + 1.3, -6.5, 1.9), "iron", "flat")
        q, r = ch(H + .35, C + .12), ch(H - .1, C - .04); t = skin("iron", 8, 3, "coat")
        for i in range(8):
            a, b = q[i], q[(i + 1) % 8]; tq(p, t, [V((*a, -1.4)), V((*a, 1.4)), V((*b, 1.4)), V((*b, -1.4))], V((a[0] + b[0], a[1] + b[1], 0)))
        for z, s in ((-1.4, -1), (1.4, 1)): ring(p, skin("iron", 1, 1, "l2"), z, s, q, r)
        return p

    out = {}
    for m in ("s", "c", "p"):
        n = f"bigpipe_{m}_"
        for cut, (z0, z1) in CUTS.items():
            body = tube(Part(), m, z0, z1, inside=True)
            for ax, R in axes.items():
                out[f"{n}body_{ax}_{cut}"] = Part().add(body, R=R)
                if m != "p": out[f"{n}window_{ax}_{cut}"] = Part().add(window(m, z0, z1), R=R)
        for mask in range(1, 64):
            if mask not in (3, 12, 48): out[f"{n}node_{mask}"] = node(m, mask)
        for d, name in enumerate(DIRS): out[f"{n}cone_{name}"] = Part().add(cone(m), R=turn[d])
        if m == "p": continue
        plug = Part(); plug.poly(skin("dark", 1, 1, "l2"), [V((*a, 7)) for a in ch(5.6, 2.4)], [(.5, .5)] * 8, (0, 0, 1))
        for d, name in enumerate(DIRS):
            for what, part in (("flange", flange(m, d % 2 == 1)), ("thin", flange(m, False, 1.1)), ("small", small(m)), ("collar", collar(m)), ("plug", plug)):
                out[f"{n}{what}_{name}"] = Part().add(part, R=turn[d])
        for ax in ("x", "z"): out[f"{n}support_{ax}"] = Part().add(support(m), R=axes[ax])
        item = out[n + "item"] = tube(Part(), m, -8, 8, inside=True)
        item.add(flange(m, True)); item.add(flange(m, False), R=turn[2])
    return out
