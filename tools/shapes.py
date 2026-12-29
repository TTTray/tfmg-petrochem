"""What one bumps into: every machine model in a grid of four pixels, one number of 64 bits for each of its blocks. python3 tools/shapes.py, after plant_models.py."""
import json, math, re
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art/plant"
KINDS = {m[0]: (m[1], m[2] != "null", *map(int, m[3:6])) for m in re.findall(r'^    ([A-Z_]+)\("(\w+)", ("?\w+"?), (\d+), (\d+), (\d+), false', (ROOT / "src/main/java/dev/trey/tfmgpetro/unit/UnitKind.java").read_text(), re.M)}


def points(name, folder="unit_"):
    """Points on its surface, a pixel apart, moved a little inwards, each with the surface it stands for."""
    vs, out = [], []
    for line in (ART / f"{folder}{name}.obj").read_text().splitlines():
        if line.startswith("v "): vs.append([float(x) for x in line.split()[1:4]])
        if line.startswith("f "):
            q = np.array([vs[int(c.split("/")[0]) - 1] for c in line.split()[1:]]) * 16
            for i in range(1, len(q) - 1):
                a, u, v = q[0], q[i] - q[0], q[i + 1] - q[0]; n = np.cross(u, v); size = np.linalg.norm(n) / 2
                if size < .5: continue
                n = n / np.linalg.norm(n); k = max(1, math.ceil(max(np.linalg.norm(u), np.linalg.norm(v), np.linalg.norm(u - v))))
                s, t = np.meshgrid((np.arange(k) + 1 / 3) / k, (np.arange(k) + 1 / 3) / k); keep = s + t <= 1; p = a + s[keep][:, None] * u + t[keep][:, None] * v - n * .3
                out.append(np.column_stack([p, np.full(len(p), size / max(1, len(p)))]))
    return np.concatenate(out)


def cells(p, dx, wide, deep, high):
    grid = np.zeros((wide * 4, high * 4, deep * 4))
    i = np.stack([(p[:, 0] + dx * 16) // 4, p[:, 1] // 4, (p[:, 2] + (deep - 1) * 8) // 4], 1).astype(int); ok = ((i >= 0) & (i < grid.shape)).all(1)
    np.add.at(grid, tuple(i[ok].T), p[ok, 3]); return grid >= 5


out = {}
for k, (_, row, wide, deep, high) in KINDS.items():
    n = k.lower(); left = wide // 2; parts = {}
    if not row: parts["all"] = cells(points(n), left - (.5 if wide % 2 == 0 else 0), wide, deep, high)
    else:
        parts["all"] = cells(np.concatenate([points(n + x) for x in ("_mid", *{"cooling": ("_in", "_ring"), "train": ("_drum",)}.get(n, ()))]), (wide - 1) / 2, wide, deep, high)  # with what is drawn by itself
        parts["left"] = cells(points(n + "_left"), -.5, wide, deep, high); parts["right"] = cells(points(n + "_right"), wide - .5, wide, deep, high)
    o = out[k] = {}
    for name, g in parts.items():
        l = o[name] = []
        for u in range(high):
            for b in range(deep):  # from the front
                for r in range(wide):
                    c = g[r * 4:r * 4 + 4, u * 4:u * 4 + 4, (deep - 1 - b) * 4:(deep - b) * 4]; l.append("%x" % sum(1 << int(x + y * 4 + z * 16) for x, y, z in np.argwhere(c)))
    print(k, {a: f"{g.mean():.0%}" for a, g in parts.items()})
(ROOT / "src/main/resources/tfmgpetro_shapes.json").write_text(json.dumps(out) + "\n")
# The motors: shaft to the east, the core block at 0 to 16. For each block, counted as in MotorKind, its boxes in pixels as if the shaft looked south.
# Hollow bodies are filled, so few boxes do. Cells of two pixels.
def boxes(c, g):
    c, out = c.copy(), []
    while c.any():
        a = np.argwhere(c)[0]; e = a + 1
        for ax in (0, 2, 1):
            while e[ax] < c.shape[ax]:
                q = [slice(a[i], e[i]) for i in range(3)]; q[ax] = slice(e[ax], e[ax] + 1)
                if not c[tuple(q)].all(): break
                e[ax] += 1
        c[tuple(slice(a[i], e[i]) for i in range(3))] = False; out.append([int(x * g) for x in (*a, *e)])
    return out
motors = {}
for k, long, side, up in re.findall(r'^    [A-Z]+\("(\w+_motor)", (\d), (\d), (\d)', (ROOT / "src/main/java/dev/trey/tfmgpetro/motor/MotorKind.java").read_text(), re.M):
    long, side, up = int(long), int(side), int(up); p = np.concatenate([points(k, ""), points(k + "_shaft", "")]); g = 2; n = 16 // g
    c = np.zeros(((2 * side + 1) * n, (2 * up + 1) * n, long * n)); i = np.stack([(16 + 16 * side - p[:, 2]) // g, (p[:, 1] + 16 * up) // g, (p[:, 0] + 16 * (long - 1)) // g], 1).astype(int); ok = ((i >= 0) & (i < c.shape)).all(1)
    np.add.at(c, tuple(i[ok].T), p[ok, 3]); full = c >= g * g / 5
    air = np.zeros(np.array(full.shape) + 2, bool); air[0] = air[-1] = air[:, 0] = air[:, -1] = air[:, :, 0] = air[:, :, -1] = True; wall = np.pad(full, 1)
    while True:
        m = air.copy()
        for ax in range(3): m |= np.roll(air, 1, ax) | np.roll(air, -1, ax)
        m &= ~wall
        if (m == air).all(): break
        air = m
    full = ~air[1:-1, 1:-1, 1:-1]
    # s counts to the right of who looks along the shaft from behind, which is west when it looks south; so x falls while s rises
    motors[k] = [boxes(full[(side - s) * n:(side - s + 1) * n, u * n:(u + 1) * n, (long - 1 - b) * n:(long - b) * n], g) for u in range(2 * up + 1) for b in range(long) for s in range(-side, side + 1)]
    print(k, f"{full.mean():.0%}", "boxes in a block, at most", max(map(len, motors[k])))
    for x in (0, full.shape[2] // 3, full.shape[2] - 1): print("\n".join("".join("#" if q else "." for q in full[:, y, x]) for y in range(full.shape[1] - 1, -1, -1)) + "\n") if "-v" in __import__("sys").argv else None
(ROOT / "src/main/resources/tfmgpetro_motor_shapes.json").write_text(json.dumps(motors) + "\n")
if __name__ == "__main__":
    import sys
    if len(sys.argv) > 2:  # a cut through it, seen from the front
        k = sys.argv[1]; b = int(sys.argv[2]); _, _, wide, deep, high = KINDS[k]; l = out[k]["all"]
        for y in range(high * 4 - 1, -1, -1): print("".join("#" if int(l[(y // 4 * deep + b) * wide + x // 4], 16) >> (x % 4 + y % 4 * 4 + int(sys.argv[3]) * 16) & 1 else "." for x in range(wide * 4)))
