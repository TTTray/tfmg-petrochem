"""Quick look at the models of tools/plant_models.py without the game: python3 tools/preview.py OUT.png name[+name] ..."""
import sys, math, numpy as np
from PIL import Image
sys.path.insert(0, str(__import__("pathlib").Path(__file__).parent)); import plant_models as P
def outside(t):
    """A texture of Create or TFMG, if the environment variable REF points at a folder with their assets; else plain grey."""
    import os
    n, x, y, w, h = P.EXT[t]; mod, n = n.split(":") if ":" in n else ("tfmg", n); f = os.path.join(os.environ.get("REF", ""), mod, "textures/block", n + ".png")
    return np.array(Image.open(f).convert("RGBA"), float)[int(y):max(int(y) + 1, round(y + h)), int(x):max(int(x) + 1, round(x + w))] if os.path.exists(f) else np.full((4, 4, 4), 255.) * (.4, .4, .4, 1)
def view(parts, S=420, yaw=-35, pitch=28, tint=(63, 116, 166)):
    a, b = math.radians(yaw), math.radians(pitch); F = [f for p in parts for f in p.f]; A = np.array([v for f in F for v in f[1]], float); mid = (A.min(0) + A.max(0)) / 2
    R = np.array(((math.cos(a), 0, math.sin(a)), (-math.sin(a) * -math.sin(b), math.cos(b), -math.cos(a) * math.sin(b)), (-math.sin(a) * math.cos(b), math.sin(b), math.cos(a) * math.cos(b))))
    B = (A - mid) @ R.T; k = S * .92 / max(np.ptp(B[:, 0]), np.ptp(B[:, 1])); img = np.full((S, S, 3), 200.); Z = np.full((S, S), -1e9); sun = np.array((.35, .85, .5)); sun /= np.linalg.norm(sun)
    for t, pts, uv in F:
        q = (np.array(pts, float) - mid) @ R.T; n = np.zeros(3)
        for i in range(1, len(pts) - 1): n += np.cross(np.array(pts[i]) - np.array(pts[0]), np.array(pts[i + 1]) - np.array(pts[0]))
        n /= max(1e-9, np.linalg.norm(n))
        if (R @ n)[2] <= 0: continue
        T = P.IM[t] if t in P.IM else outside(t); h, w = T.shape[:2]; lit = .55 + .45 * max(0, n @ sun); x, y = q[:, 0] * k + S / 2, S / 2 - q[:, 1] * k
        for i in range(1, len(pts) - 1):
            I = (0, i, i + 1); X, Y, D = x[list(I)], y[list(I)], q[list(I), 2]; U = np.array([uv[j] for j in I], float); det = (Y[1] - Y[2]) * (X[0] - X[2]) + (X[2] - X[1]) * (Y[0] - Y[2])
            if abs(det) < 1e-9: continue
            x0, x1, y0, y1 = max(0, int(X.min())), min(S, int(X.max()) + 2), max(0, int(Y.min())), min(S, int(Y.max()) + 2)
            if x0 >= x1 or y0 >= y1: continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5); l0 = ((Y[1] - Y[2]) * (gx - X[2]) + (X[2] - X[1]) * (gy - Y[2])) / det; l1 = ((Y[2] - Y[0]) * (gx - X[2]) + (X[0] - X[2]) * (gy - Y[2])) / det; l2 = 1 - l0 - l1
            z = l0 * D[0] + l1 * D[1] + l2 * D[2]; u = l0 * U[0, 0] + l1 * U[1, 0] + l2 * U[2, 0]; v = l0 * U[0, 1] + l1 * U[1, 1] + l2 * U[2, 1]
            c = T[np.clip(((1 - v) * h).astype(int), 0, h - 1), np.clip((u * w).astype(int), 0, w - 1)]; m = (l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6) & (z > Z[y0:y1, x0:x1]) & (c[..., 3] > 25)
            col = c[..., :3] * lit * (np.array(tint) / 255 if t.startswith("paint_") else 1); img[y0:y1, x0:x1][m] = col[m]; Z[y0:y1, x0:x1][m] = z[m]
    return img
if __name__ == "__main__":
    all_ = P.parts(); all_ |= {n + '_steel': P.steeled(p, ('rim', 'paint')) for n, p in all_.items()}; names = sys.argv[2:]; n = min(4, len(names)); S = 420; out = Image.new("RGB", (S * n, S * -(-len(names) // n)))
    for i, k in enumerate(names):
        yaw = -35
        if "@" in k: k, y = k.split("@"); yaw = float(y)
        out.paste(Image.fromarray(view([all_[x] for x in k.split("+")], S, yaw).clip(0, 255).astype(np.uint8)), (i % n * S, i // n * S))
    out.save(sys.argv[1])
