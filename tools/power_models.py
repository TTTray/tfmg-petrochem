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

    def bushing(p, x, y, z, s, h, nut=None):
        """nut: red or blue on one a wire goes on; wire/Studs.java knows where those are"""
        n = int(h / 2.4)
        for i in range(n): cyl(p, "y", y + i * 2.4, y + i * 2.4 + 1.2, 3 * s, (x, z), "white", 8); cyl(p, "y", y + i * 2.4 + 1.2, y + i * 2.4 + 2.4, 2 * s, (x, z), "white", 8)
        if nut: cyl(p, "y", y + n * 2.4, y + n * 2.4 + 2.4, 1.8, (x, z), nut, 8)
        else: cyl(p, "y", y + n * 2.4, y + n * 2.4 + 2.4, 1.1 * s, (x, z), "copper", 8)

    def screws(p, z):
        """the low side's two, on the front of a box at z: a white washer and a coloured nut, pointing at whoever stands there"""
        for x, m in ((-4, "red"), (4, "blue")): cyl(p, "z", z, z + 1, 1.7, (x, 8), "white", 10); cyl(p, "z", z + 1, z + 2.5, 1.2, (x, 8), m, 8)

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
        h = max(ay - R * .5, yb + 7); p.box((-W * .62, 5, -L + 3), (W * .62, h, -L + 30 * k + 3), "rim", "frame")
        for s in (-1, 1):
            a, q = sorted((s * W * .62, s * (W * .62 + 1.2))); p.box((a, yb - 4.8, -L + 3.2), (q, yb + 4.8, -L + 12.8), "iron", "bolt")  # a blind cover; the game puts a stub with a flange on it where a duct is joined (UnitRenderer)
            p.box((s * W * .62 - (0 if s > 0 else 1), h * .5, -L + 16 * k + 2), (s * W * .62 + (1 if s > 0 else 0), h * .5 + 8 * k, -L + 28 * k + 2), "lcd", "flat")
        p.box((-4.8, yb - 4.8, -L + 1.8), (4.8, yb + 4.8, -L + 3), "iron", "bolt")

    generator("generator", 56, 72, 56, 47, 3, 24)
    generator("small_generator", 40, 48, 40, 31, 2, 24)

    def traybox(p, axis, s, c, wall, to, y0):
        """what a cable tray goes into: a box with a mouth just as wide as the tray, its three cables seen in it. c: middle across, y0: where the tray lies"""
        def bx(u0, u1, y, y1, a, b, m, st):
            a, b = sorted((s * a, s * b)); p.box((a, y, c + u0) if axis == "x" else (c + u0, y, a), (b, y1, c + u1) if axis == "x" else (c + u1, y1, b), m, st)
        if wall < to - 2: bx(-7, 7, y0 + 4, y0 + 11, wall, to - 2, "rim", "flat")
        bx(-7.8, 7.8, y0 + 3.4, y0 + 12, to - 2, to, "iron", "bolt")
        for u in (-7.8, 5.3): bx(u, u + 2.5, y0, y0 + 3.4, to - (1 if y0 == 0 else 2), to, "iron", "flat")
        for u, m in ((-3.5, "copper"), (-1, "dark"), (1.5, "red")): bx(u, u + 2, y0 + .8, y0 + 2, to - (1 if y0 == 0 else 2), to, m, "flat")
    def big_motor(W=40, L=56, ay=40, R=31):
        """The Extra Large Motor: finned like the smaller ones, on steel legs, shaft out at the front, power in at the back or on the two insulators in front."""
        p = out["unit_big_motor"] = Part(); c = (0, ay)
        p.box((-W + 1, 0, -L + 1), (W - 1, 4, L - 1), "iron", "bolt")
        for x in (-W * .62, W * .62): p.box((x - 3, 4, -L + 6), (x + 3, 5.4, L - 6), "steel", "worn")
        for i, (z0, z1) in enumerate(((2, 36), (-32, 2))):
            p.at(f"p{i}"); cyl(p, "z", z0, z1, R * .88, c, "works", 16)
            for n in range(28): a = 360 / 28 * (n + .5); p.box((-.6, ay + R * .8, z0 + 1), (.6, ay + R, z1 - 1), "works", "flat", rot=(2, a, (0, ay, 0)))
            e0, e1 = (32, 37) if i == 0 else (-33, -28); cyl(p, "z", e0, e1, R * 1.02, c, "iron", 16)
            m = (z0 + z1) / 2 + (6 if i == 0 else -6)
            for s in (-1, 1):
                a, b = sorted((s * R * .36, s * R * .84)); p.box((a, 6, m - 5), (b, ay - R * .5, m + 5), "steel", "frame"); a, b = sorted((s * R * .84, s * R * 1.0)); p.box((a, 6, m - 1), (b, ay - R * .72, m + 1), "steel", "worn")
                a, b = sorted((s * R * .26, s * R * 1.12)); p.box((a, 4, m - 8), (b, 6, m + 8), "iron", "bolt"); [P.hexa(p, "y", 6, 7.2, x, z, 1.1) for x in (s * R * .32, s * R * 1.05) for z in (m - 6.4, m + 6.4)]
        p.at("p2")  # rotor, end bells, bearings, fan cowl
        loft(p, ng(16, R * .9, c), 37, ng(16, R * .5, c), 47, "z", "works"); cyl(p, "z", 47, 53.6, R * .36, c, "iron", 16); bolts(p, "z", 36.6, 38.4, R * .82, c, 12, 1.5); bolts(p, "z", 53.4, 54.4, R * .27, c, 6, 1)
        cyl(p, "z", -46, -33, R * .94, c, "works", 16)
        for r, g, q in ((.74, .5, "iron"), (.5, .8, "dark"), (.28, 1.1, "iron")): cyl(p, "z", -46 - g, -46, R * r, c, q, 16)
        p.at("p3")  # high voltage: a box at the back with three flanges, and two insulators low at the front
        p.box((-W * .62, 4, -L + 3), (W * .62, 31, -L + 9.5), "rim", "frame"); p.box((-W * .62, 4, -L + 9.5), (W * .62, 14, -L + 20), "rim", "frame")
        for s in (-1, 1): flange(p, (s * W * .62, -L + 8), "x", s, s * W, 24)
        flange(p, (0, -L + 3), "z", -1, -L, 24)
        p.box((-9, 4, L - 14), (9, 13.6, L - 5), "steel", "frame"); p.box((-2, 6, L - 5), (2, 11, L - 4.8), "yellow", "worn")
        for x, m in ((-4, "red"), (4, "blue")):
            z = L - 5
            for r in (2.1, 1.9, 1.7): cyl(p, "z", z, z + 1.1, r, (x, 8.4), "white", 10); cyl(p, "z", z + 1.1, z + 1.7, r * .65, (x, 8.4), "white", 10); z += 1.7
            cyl(p, "z", z, z + 1.6, 1.5, (x, 8.4), m, 8); p.box((x - 1.6, 11.6, L - 5), (x + 1.6, 12.6, L - 4.7), m, "flat")
        p.at("p4")  # the box with the display, see MotorRenderer and MotorKind for what is written on it
        y0, y1 = ay + R * .82, 79.4; p.box((-16, y0, 2), (16, y1 - 1, 30), "iron", "bolt"); p.box((-16.6, y1 - 1, 1.4), (16.6, y1, 30.6), "steel", "frame")
        for s in (-1, 1):
            a, b = sorted((s * 16, s * 16.7)); p.box((a, 66.4, 5.2), (b, 78, 26.8), "brass", "flat"); a, b = sorted((s * 16.7, s * 16.76)); p.box((a, 67, 5.8), (b, 77.4, 26.2), "lcd", "flat")
        # The name plate reaches out past the end shield, which hid its lower half. Wide enough for 13800 V.
        p.box((-12.6, 69, 30), (12.6, 76, 37.6), "iron", "bolt"); p.box((-12.6, 69, 37.6), (12.6, 76, 38.1), "brass", "flat"); p.box((-12, 69.6, 38.1), (12, 75.4, 38.16), "lcd", "flat")
        for z in (-20, 20): P.eye(p, 0, ay + R * .95, z, 1.6) if z < 0 else None

    big_motor()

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
            for x, m in ((-w * .66, "red"), (0, None), (w * .66, "blue")): p.box((x - 4.5, y, -d + 2), (x + 4.5, y + 2, -d + 11), "iron", "bolt"); bushing(p, x, y + 2, -d + 6.5, 1.35, top * 16 - y - 6, m)
            cyl(p, "x", -w * .8, w * .8, 4.4, (d * .45, y + 6), "works", 12); p.box((-2, y, d * .45 - 2), (2, y + 3, d * .45 + 2), "iron", "flat"); p.box((-7, 4, -D + 2), (7, 13, -d), "rim", "frame"); p.box((-5, 5, -D), (5, 12, -D + 2), "copper", "flat")
            p.at(f"p{n + 1}"); p.box((-8, 4, d), (8, 34, D - 6), "rim", "frame"); lcd(p, 0, 31 - 2, D - 6, 9, 3.4); screws(p, D - 6); flange(p, (0, D - 6), "z", 1, D, 24)
            for q in (-1, 1): flange(p, (q * w, 8), "x", q, q * W, 8, 4.4)
            return
        p.at(f"p{n}"); y = H + 2.5  # bushings, and the throat the duct comes down on
        zt = (-8 if top == 4 else 0); r = 5
        p.box((-7.5, y, zt - 7.5), (7.5, y + 2, zt + 7.5), "iron", "bolt"); p.box((-r, y + 2, zt - r), (r, top * 16 - 1.4, zt + r), "works", "flat"); p.box((-r - 1.4, top * 16 - 1.4, zt - r - 1.4), (r + 1.4, top * 16, zt + r + 1.4), "iron", "bolt")
        for x, m in ((-w * .72, "red"), (w * .72, "blue")): bushing(p, x, y, zt + (3 if top == 3 else 8), .9, top * 16 - y - 3, m)
        cyl(p, "x", -w * .8, w * .8, 3.6, (-d + 4 if top == 4 else -d + 3, y + 5), "works", 12) if top == 4 else None
        flange(p, (0, -d), "z", -1, -D, 24)
        p.at(f"p{n + 1}")  # the low side: a box with a screen, and a tray socket on three sides
        p.box((-8, 4, d), (8, 33, D - 2), "rim", "frame"); traybox(p, "z", 1, 0, D, D, 16); lcd(p, 0, 28.6, D - 2, 9, 3); screws(p, D - 2)
        zs = 0 if top == 3 else 8
        for s in (-1, 1): traybox(p, "x", s, zs, w, W, 0)

    transformer("transformer", 24, 24, 33, 1, 2, 3)
    transformer("big_transformer", 40, 32, 46, 2, 4, 4)
    transformer("line_transformer", 40, 32, 46, 2, 4, 5, True)

    # as one holds them: the rotor with its windings, and a fan in its ring; pieces of the machines look like nothing on their own
    from math import cos, sin, pi
    p = out["unit_kit_rotor"] = Part(); cyl(p, "z", -27, 27, 2.6, (0, 0), "iron", 12); cyl(p, "z", -13, 13, 9.4, (0, 0), "dark", 16)
    for i in range(8): a = pi * i / 4 + pi / 8; cyl(p, "z", -14, 14, 2.3, (9 * cos(a), 9 * sin(a)), "copper", 8)
    for s in (-1, 1): a, b = sorted((s * 13.5, s * 16.5)); cyl(p, "z", a, b, 11.6, (0, 0), "works", 16); a, b = sorted((s * 16.5, s * 18)); cyl(p, "z", a, b, 6, (0, 0), "iron", 12)
    for z in (20, 23): cyl(p, "z", z, z + 1.8, 4.6, (0, 0), "brass", 12)
    p = out["unit_kit_fan"] = Part(); blade = Part(); blade.box((3, -.7, -4), (17.6, .7, 4), "yellow", "flat"); blade = Part().add(blade, (0, 0, 0), P.RX(28))
    for i in range(6): p.add(blade, (0, 0, 0), P.RY(60 * i))
    cyl(p, "y", -4.5, 4.5, 4.6, (0, 0), "iron", 12); cyl(p, "y", 4.5, 5.6, 3, (0, 0), "copper", 12); ring(p, "y", -5, 5, 18.4, 20.4, "works", (0, 0), 20)
    for y in (-5.6, 4.4): ring(p, "y", y, y + 1.2, 18, 21.4, "iron", (0, 0), 20)
