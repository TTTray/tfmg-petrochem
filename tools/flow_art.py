"""Little pictures of the big units for the flow chart, drawn from the models of the mod: machine("crude") gives an image without background."""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).parent))
import plant_models as P  # noqa: E402

_ALL = None


def _parts():
    global _ALL
    if _ALL is None:
        _ALL = P.parts()
    return _ALL


def _faces(pieces):
    """pieces: (name, (dx, dy, dz)) in sixteenths of a block."""
    out = []
    for name, move in pieces:
        for t, pts, uv in _parts()[name].f:
            out.append((t, np.array(pts, float) + move, uv))
    return out


def _texture(t):
    if t in P.IM:
        return P.IM[t]
    return np.full((4, 4, 4), (104, 110, 116, 255), float)


def draw(pieces, w, h, yaw=-35, pitch=22, over=3):
    """The pieces as one picture that fits into w x h."""
    F = _faces(pieces)
    a, b = math.radians(yaw), math.radians(pitch)
    R = np.array(((math.cos(a), 0, math.sin(a)), (-math.sin(a) * -math.sin(b), math.cos(b), -math.cos(a) * math.sin(b)), (-math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b))))
    A = np.concatenate([p for _, p, _ in F]) @ R.T
    lo, hi = A.min(0), A.max(0)
    k = min(w * over / (hi[0] - lo[0]), h * over / (hi[1] - lo[1])) * .98
    W, H = int((hi[0] - lo[0]) * k) + 2, int((hi[1] - lo[1]) * k) + 2
    img, Z = np.zeros((H, W, 4)), np.full((H, W), -1e9)
    sun = np.array((.35, .85, .5))
    sun /= np.linalg.norm(sun)
    for t, pts, uv in F:
        n = np.zeros(3)
        for i in range(1, len(pts) - 1):
            n += np.cross(pts[i] - pts[0], pts[i + 1] - pts[0])
        n /= max(1e-9, np.linalg.norm(n))
        if (R @ n)[2] <= 0:
            continue
        q = pts @ R.T
        x, y = (q[:, 0] - lo[0]) * k + 1, (hi[1] - q[:, 1]) * k + 1
        T = _texture(t)
        th, tw = T.shape[:2]
        lit = .75 + .6 * max(0, n @ sun)
        for i in range(1, len(pts) - 1):
            I = [0, i, i + 1]
            X, Y, D, U = x[I], y[I], q[I, 2], np.array([uv[j] for j in I], float)
            det = (Y[1] - Y[2]) * (X[0] - X[2]) + (X[2] - X[1]) * (Y[0] - Y[2])
            x0, x1, y0, y1 = max(0, int(X.min())), min(W, int(X.max()) + 2), max(0, int(Y.min())), min(H, int(Y.max()) + 2)
            if abs(det) < 1e-9 or x0 >= x1 or y0 >= y1:
                continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
            l0 = ((Y[1] - Y[2]) * (gx - X[2]) + (X[2] - X[1]) * (gy - Y[2])) / det
            l1 = ((Y[2] - Y[0]) * (gx - X[2]) + (X[0] - X[2]) * (gy - Y[2])) / det
            l2 = 1 - l0 - l1
            z = l0 * D[0] + l1 * D[1] + l2 * D[2]
            u, v = l0 * U[0, 0] + l1 * U[1, 0] + l2 * U[2, 0], l0 * U[0, 1] + l1 * U[1, 1] + l2 * U[2, 1]
            c = T[np.clip(((1 - v) * th).astype(int), 0, th - 1), np.clip((u * tw).astype(int), 0, tw - 1)]
            m = (l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6) & (z > Z[y0:y1, x0:x1]) & (c[..., 3] > 25)
            col = np.concatenate([np.clip(c[..., :3] * lit * 1.25, 0, 255), np.full(c.shape[:2] + (1,), 255.)], -1)
            img[y0:y1, x0:x1][m] = col[m]
            Z[y0:y1, x0:x1][m] = z[m]
    im = Image.fromarray(img.astype(np.uint8), "RGBA")
    return im.resize((max(1, W // over), max(1, H // over)), Image.LANCZOS)


def _tower(kind, middle):
    """A base, so many storeys of three blocks with a walkway on every other one, and the head."""
    y, out = 4, [(f"unit_{kind}_base", (0, 0, 0))]
    for i in range(middle):
        out.append((f"unit_{kind}_" + ("plat" if i % 2 else "mid"), (0, y, 0)))
        y += 48
    return out + [(f"unit_{kind}_top", (0, y, 0))]


def _row(name, n, step=48):
    """An end wall, n sections beside each other, the other end wall."""
    return [(f"unit_{name}_left", (-step / 2, 0, 0)), *((f"unit_{name}_mid", (i * step, 0, 0)) for i in range(n)), (f"unit_{name}_right", ((n - .5) * step, 0, 0))]


MACHINES = {
    "stab": lambda: _tower("column", 3), "crude": lambda: _tower("quench", 4), "agas": lambda: _tower("column", 4),
    "quench": lambda: _tower("quench", 4), "cg": lambda: _tower("column", 6), "c2": lambda: _tower("column", 7), "c3": lambda: _tower("column", 8),
    "furnace": lambda: _row("furnace", 3) + [("unit_furnace_stack", (48, 0, 0))],
    "exchanger": lambda: [("unit_exchanger", (0, 0, 0))], "cooling": lambda: _row("cooling", 2, 64) + [("unit_cooling_fan", (i * 64, 0, 0)) for i in range(2)],
    "chiller": lambda: [("unit_chiller", (0, 0, 0))], "separator": lambda: [("unit_separator", (0, 0, 0))], "amine": lambda: _tower("column", 4), "glycol": lambda: _tower("column", 3),
    "treatment": lambda: [("unit_treatment", (0, 0, 0))], "expander": lambda: [("unit_expander", (0, 0, 0))], "coldbox": lambda: [("unit_coldbox", (0, 0, 0))], "vaporizer": lambda: [("unit_vaporizer", (0, 0, 0))],
}


def machine(name, w, h, **how):
    return draw(MACHINES[name](), w, h, **how)


if __name__ == "__main__":
    for n in ("unit_furnace_left", "unit_furnace_mid", "unit_furnace_right", "unit_furnace_stack", "unit_cooling_left", "unit_cooling_right", "unit_cooling_fan", "unit_column_base", "unit_column_mid", "unit_column_top", "unit_quench_mid"):
        a = np.concatenate([np.array(p, float) for _, p, _ in _parts()[n].f])
        print(n, a.min(0).round(1), a.max(0).round(1))
    sheet = Image.new("RGBA", (1440, 660), (92, 52, 16, 255))
    for i, n in enumerate(MACHINES):
        im = machine(n, 150, 200)
        sheet.alpha_composite(im, (i % 9 * 160 + (160 - im.width) // 2, i // 9 * 330 + 210 - im.height + 10))
    sheet.save(sys.argv[1])
