"""Generators and transformers, whole, with every part marked. Called by plant_models.py like unit_models.py: x to the right, y up from the ground, z towards the front, in pixels, centred on x and z."""


def add(out, P):
    Part, cyl, ng, ring, loft, bolts, fl = P.Part, P.cyl, P.ng, P.ring, P.loft, P.bolts, P.fl
    import numpy as np; P.RAMP["works"] = np.array(P.RAMP["paint"], float) * np.array((70, 128, 182)) / 255  # the colour undyed pumps and motors have

    def lcd(p, x, y, z, w, h): p.box((x - w / 2 - 1, y - 1, z), (x + w / 2 + 1, y + h + 1, z + 1), "brass", "flat"); p.box((x - w / 2, y, z + 1), (x + w / 2, y + h, z + 1.1), "lcd", "flat")

    def flange(p, at, axis, sign, to, y, r=5):
        """a square collar a duct ends at; `at` is where it starts, `to` the face of the machine"""
        def bx(a, b, r, m, s):
            a, b = sorted((a, b)); lo, hi = [at[0] - r, y - r, at[1] - r], [at[0] + r, y + r, at[1] + r]; k = 0 if axis == "x" else 2; lo[k], hi[k] = a, b; p.box(tuple(lo), tuple(hi), m, s)
        k = 0 if axis == "x" else 1
        bx(at[k], to - sign * 1.4, r, "works", "flat"); bx(to - sign * 1.4, to, r + 1.4, "iron", "bolt"); bx(to - sign * 5, to - sign * 3.6, r + .4, "copper", "flat")

    def bushing(p, x, y, z, s, h):
        n = int(h / 2.4)
        for i in range(n): cyl(p, "y", y + i * 2.4, y + i * 2.4 + 1.2, 3 * s, (x, z), "white", 8); cyl(p, "y", y + i * 2.4 + 1.2, y + i * 2.4 + 2.4, 2 * s, (x, z), "white", 8)
        cyl(p, "y", y + n * 2.4, y + n * 2.4 + 2.4, 1.1 * s, (x, z), "copper", 8)

    def generator(name, W, L, ay, R, stators, yb):
        """W and L: half the footprint; ay: height of the shaft; yb: height of the box the power leaves from"""
        p = out["unit_" + name] = Part(); c = (0, ay); k = R / 47; f = L; z = lambda t: f - 2 * L * t
        p.box((-W + 1, 0, -L + 1), (W - 1, 5, L - 1), "iron", "bolt")
        for x in (-W * .62, W * .62): p.box((x - 3, 5, -L + 6), (x + 3, 8 * k + 1, L - 6), "yellow", "worn")
        a, b = .14, .80
        for i in range(stators):
            p.at(f"p{i}"); t0, t1 = z(a + (b - a) * i / stators), z(a + (b - a) * (i + 1) / stators)
            cyl(p, "z", t1, t0, R * .92, c, "works", 16)
            for t in (t0 - 2.5 * k, (t0 + t1) / 2, t1 + 2.5 * k): ring(p, "z", t - 2 * k, t + 2 * k, R * .9, R, "iron", c, 16)
            m = (t0 + t1) / 2; p.box((-R * .84, 5, m - 6 * k), (R * .84, ay - R * .36, m + 6 * k), "iron", "worn")
        p.at(f"p{stators}")  # the rotor with the bells it turns in
        loft(p, ng(16, R * .8, c), z(a), ng(16, R * .44, c), z(.05), "z", "works"); cyl(p, "z", z(.05), f - 3, R * .32, c, "iron", 12); bolts(p, "z", z(a) - .5, z(a) + 1.2, R * .74, c, 12, 1.4 * k)
        loft(p, ng(16, R * .8, c), z(b), ng(16, R * .5, c), z(b + .06), "z", "works"); cyl(p, "z", z(.965), z(b + .06), R * .46, c, "iron", 12); cyl(p, "z", -L + 2, z(.965), R * .34, c, "works", 12)
        p.at(f"p{stators + 1}")  # the cooler on the roof
        q0, q1, y0, y1 = z(.68), z(.24), ay + R * .78, min(ay + R * 1.17, 2 * ay)
        p.box((-R * .5, y0, q0), (R * .5, y1, q1), "rim", "frame")
        for i in range(9): m = q0 + (q1 - q0) * (i + .5) / 9; p.box((-R * .53, y0 + 1.5, m - .9 * k), (R * .53, y1 - 1.5, m + .9 * k), "dark", "flat")
        for m in (q0 * .7 + q1 * .3, q0 * .3 + q1 * .7): cyl(p, "y", y1, y1 + .8, R * .2, (0, m), "dark", 12)
        p.at(f"p{stators + 2}")  # where the power goes out
        h = ay - R * .5; p.box((-W * .62, 5, -L + 3), (W * .62, h, -L + 30 * k + 3), "rim", "frame")
        for s in (-1, 1):
            flange(p, (s * W * .62, -L + 8), "x", s, s * W, yb)
            p.box((s * W * .62 - (0 if s > 0 else 1), h * .5, -L + 16 * k + 2), (s * W * .62 + (1 if s > 0 else 0), h * .5 + 8 * k, -L + 28 * k + 2), "lcd", "flat")
        flange(p, (0, -L + 3), "z", -1, -L, yb)

    generator("generator", 56, 72, 56, 47, 3, 24)
    generator("small_generator", 40, 48, 40, 31, 2, 24)

    def transformer(name, W, D, H, cores, ribs, top, line=False):
        """W, D: half the footprint; H: height of the tank; top: blocks high"""
        p = out["unit_" + name] = Part(); p.box((-W + 1, 0, -D + 1), (W - 1, 4, D - 1), "iron", "bolt")
        for x in (-W + 6, W - 6): p.box((x - 2, 4, -D + 3), (x + 2, 5.4, D - 3), "yellow", "worn")
        w, d = W * .56, D * .62
        for i in range(cores):
            p.at(f"p{i}"); x0, x1 = -w + 2 * w * i / cores, -w + 2 * w * (i + 1) / cores
            p.box((x0, 4, -d), (x1, H, d), "works", "frame"); p.box((x0 - (1.2 if i == 0 else 0), H, -d - 1.2), (x1 + (1.2 if i == cores - 1 else 0), H + 2.5, d + 1.2), "iron", "bolt")
        n = cores
        for s in (-1, 1):
            for half in range(ribs // 2):
                p.at(f"p{n}"); n += 1; m = 5; z0, z1 = (-d, d) if ribs == 2 else ((-d, -1) if half == 0 else (1, d))
                for j in range(m): q = z0 + (z1 - z0) * (j + .5) / m; p.box((s * w if s > 0 else -W + 2, 16, q - 1), (W - 2 if s > 0 else -w, H - 2, q + 1), "works", "flat")
                for y in (18, H - 5): p.box((s * w if s > 0 else -W + 3, y, z0 + 1), (W - 3 if s > 0 else -w, y + 1.6, z1 - 1), "iron", "flat")
        if line:  # 69 kV: three tall bushings towards the pylon behind it, ducts in front and at the sides
            p.at(f"p{n}"); y = H + 2.5
            for x in (-w * .66, 0, w * .66): p.box((x - 4.5, y, -d + 2), (x + 4.5, y + 2, -d + 11), "iron", "bolt"); bushing(p, x, y + 2, -d + 6.5, 1.35, top * 16 - y - 6)
            cyl(p, "x", -w * .8, w * .8, 4.4, (d * .45, y + 6), "works", 12); p.box((-2, y, d * .45 - 2), (2, y + 3, d * .45 + 2), "iron", "flat"); p.box((-7, 4, -D + 2), (7, 13, -d), "rim", "frame"); p.box((-5, 5, -D), (5, 12, -D + 2), "copper", "flat")
            p.at(f"p{n + 1}"); p.box((-8, 4, d), (8, 34, D - 6), "rim", "frame"); lcd(p, 0, 31 - 2, D - 6, 9, 3.4); flange(p, (0, D - 6), "z", 1, D, 24)
            for q in (-1, 1): flange(p, (q * w, 8), "x", q, q * W, 8, 4.4)
            return
        p.at(f"p{n}"); y = H + 2.5  # bushings, and the throat the duct comes down on
        zt = (-8 if top == 4 else 0); r = 5
        p.box((-7.5, y, zt - 7.5), (7.5, y + 2, zt + 7.5), "iron", "bolt"); p.box((-r, y + 2, zt - r), (r, top * 16 - 1.4, zt + r), "works", "flat"); p.box((-r - 1.4, top * 16 - 1.4, zt - r - 1.4), (r + 1.4, top * 16, zt + r + 1.4), "iron", "bolt")
        for x in (-w * .72, w * .72): bushing(p, x, y, zt + (3 if top == 3 else 8), .9, top * 16 - y - 3)
        cyl(p, "x", -w * .8, w * .8, 3.6, (-d + 4 if top == 4 else -d + 3, y + 5), "works", 12) if top == 4 else None
        flange(p, (0, -d), "z", -1, -D, 24)
        p.at(f"p{n + 1}")  # the low side: a box with a screen, and a tray socket on three sides
        p.box((-8, 4, d), (8, 33, D - 2), "rim", "frame"); p.box((-6, 19, D - 2), (6, 26, D), "iron", "bolt"); p.box((-4.4, 20.4, D), (4.4, 24.6, D + .1), "copper", "flat"); lcd(p, 0, 28, D - 2, 9, 3.6)
        zs = 0 if top == 3 else 8
        for s in (-1, 1): a, b = sorted((s * w, s * W)); p.box((a, 4.6, zs - 4.4), (b, 9.6, zs + 4.4), "rim", "flat"); a, b = sorted((s * (W - 1.4), s * W)); p.box((a, 3.4, zs - 6), (b, 10.4, zs + 6), "iron", "bolt")

    transformer("transformer", 24, 24, 33, 1, 2, 3)
    transformer("big_transformer", 40, 32, 46, 2, 4, 4)
    transformer("line_transformer", 40, 32, 46, 2, 4, 5, True)
