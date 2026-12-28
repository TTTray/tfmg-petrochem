"""What one bumps into: every machine model in a grid of four pixels, one number of 64 bits for each of its blocks. python3 tools/shapes.py, after plant_models.py."""
import json, math, re
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art/plant"
KINDS = {m[0]: (m[1], m[2] != "null", *map(int, m[3:6])) for m in re.findall(r'^    ([A-Z_]+)\("(\w+)", ("?\w+"?), (\d+), (\d+), (\d+), false', (ROOT / "src/main/java/dev/trey/tfmgpetro/unit/UnitKind.java").read_text(), re.M)}


def points(name):
    """Points on its surface, a pixel apart, moved a little inwards, each with the surface it stands for."""
    vs, out = [], []
    for line in (ART / f"unit_{name}.obj").read_text().splitlines():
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
    n = "train" if k == "TRAIN" else k.lower(); left = wide // 2; parts = {}
    if not row: parts["all"] = cells(points(n), left - (.5 if wide % 2 == 0 else 0), wide, deep, high)
    else:
        parts["all"] = cells(points(n + "_mid"), (wide - 1) / 2, wide, deep, high)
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
if __name__ == "__main__":
    import sys
    if len(sys.argv) > 1:  # a cut through it, seen from the front
        k = sys.argv[1]; b = int(sys.argv[2]); _, _, wide, deep, high = KINDS[k]; l = out[k]["all"]
        for y in range(high * 4 - 1, -1, -1): print("".join("#" if int(l[(y // 4 * deep + b) * wide + x // 4], 16) >> (x % 4 + y % 4 * 4 + int(sys.argv[3]) * 16) & 1 else "." for x in range(wide * 4)))
