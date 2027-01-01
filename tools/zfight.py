"""Faces of one block that lie in one plane, look the same way and cover each other flicker (z-fighting). Finds them in our
models and, for the JSON ones, moves the later face in by a fiftieth of a pixel. check_models.py looks, gen_data.py settles."""
import json, math
from pathlib import Path

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tfmgpetro"
STEP, NEAR = 0.02, 0.004       # pixels
CORNERS = {"north": ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)), "south": ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)),
           "west": ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)), "east": ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
           "up": ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)), "down": ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1))}


def turn(p, r):
    if not r or not r.get("angle"): return p
    i = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[r["axis"]]
    a, o, q = math.radians(r["angle"]), r["origin"], list(p)
    u, v = p[i[0]] - o[i[0]], p[i[1]] - o[i[1]]
    k = 1 / math.cos(a) if r.get("rescale") else 1
    q[i[0]], q[i[1]] = o[i[0]] + k * (u * math.cos(a) - v * math.sin(a)), o[i[1]] + k * (u * math.sin(a) + v * math.cos(a))
    return q


def quads(elements):
    """(element, face, four corners)"""
    for n, e in enumerate(elements):
        for f in e["faces"]:
            yield n, f, [turn([e["to" if c[i] else "from"][i] for i in range(3)], e.get("rotation")) for c in CORNERS[f]]


def normal(p):
    n = [0.0, 0.0, 0.0]
    for i in range(len(p)):
        a, b = p[i], p[(i + 1) % len(p)]
        n[0] += (a[1] - b[1]) * (a[2] + b[2]); n[1] += (a[2] - b[2]) * (a[0] + b[0]); n[2] += (a[0] - b[0]) * (a[1] + b[1])
    l = math.sqrt(sum(x * x for x in n))
    return [x / l for x in n] if l > 1e-6 else None


def clip(subject, by):
    """what two convex polygons have in common, both counterclockwise"""
    out = subject
    for i in range(len(by)):
        a, b = by[i], by[(i + 1) % len(by)]
        side = lambda p: (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0])
        was, out = out, []
        for j in range(len(was)):
            p, q = was[j - 1], was[j]
            s, t = side(p), side(q)
            if (s < 0) != (t < 0): out.append([p[k] + (q[k] - p[k]) * s / (s - t) for k in (0, 1)])
            if t >= 0: out.append(q)
        if not out: return []
    return out


def area(p): return sum(p[i - 1][0] * p[i][1] - p[i][0] * p[i - 1][1] for i in range(len(p))) / 2


def overlaps(faces):
    """faces: (id, corners). Returns pairs of ids that flicker against each other."""
    by = {}
    for who, p in faces:
        n = normal(p)
        if not n: continue
        d = sum(n[i] * p[0][i] for i in range(3))
        drop = max(range(3), key=lambda i: abs(n[i]))
        flat = [[q[i] for i in range(3) if i != drop] for q in p]
        if area(flat) < 0: flat.reverse()
        key = tuple(round(x, 2) for x in n)
        by.setdefault(key, []).append((d, who, flat, [min(f[k] for f in flat) for k in (0, 1)], [max(f[k] for f in flat) for k in (0, 1)]))
    found = []
    for l in by.values():
        l.sort(key=lambda x: x[0])
        for i, (d, who, flat, lo, hi) in enumerate(l):
            for d2, who2, flat2, lo2, hi2 in l[i + 1:]:
                if d2 - d > NEAR: break
                if any(hi2[k] <= lo[k] + 1e-3 or lo2[k] >= hi[k] - 1e-3 for k in (0, 1)): continue
                c = clip(flat, flat2)
                if c and area(c) > 0.05: found.append((who, who2))
    return found


def move_in(e, face):
    """that face a step into its own element; False if the element is too thin for it"""
    axis = {"west": 0, "east": 0, "down": 1, "up": 1, "north": 2, "south": 2}[face]
    if e["to"][axis] - e["from"][axis] <= STEP * 2.5: return False
    end, by = ("from", STEP) if face in ("west", "down", "north") else ("to", -STEP)
    e[end][axis] = round(e[end][axis] + by, 3)
    return True


def settle_elements(elements, under=()):
    """Moves faces until nothing flickers, also against `under`, the elements of what is drawn together with these and stays put."""
    for _ in range(40):
        faces = [((0, n, f), p) for n, f, p in quads(under)] + [((1, n, f), p) for n, f, p in quads(elements)]
        bad = [sorted(pair) for pair in overlaps(faces)]
        bad = [(a, b) for a, b in bad if b[0] == 1]
        if not bad: return True
        done = set()
        for a, b in bad:
            if (a[1:], a[0]) in done or (b[1:], b[0]) in done: continue
            if move_in(elements[b[1]], b[2]): done.add((b[1:], b[0]))
            elif a[0] == 1 and move_in(elements[a[1]], a[2]): done.add((a[1:], a[0]))
    return False


def json_models():
    for f in sorted((A / "models").rglob("*.json")):
        m = json.loads(f.read_text())
        if "elements" in m and "main" not in f.parent.name: yield f, m      # the big pipes are drawn their own way


def obj_faces(f):
    v, n = [], 0
    for line in f.read_text().splitlines():
        if line.startswith("v "): v.append([float(x) * 16 for x in line.split()[1:4]])
        elif line.startswith("f "):
            yield n, [v[int(c.split("/")[0]) - 1] for c in line.split()[1:]]
            n += 1


def both(a, b):
    """whether two conditions of a multipart can hold at once"""
    return all(set(str(a[k]).split("|")) & set(str(b[k]).split("|")) for k in a if k in b)


def together():
    """Models that are drawn in one place at once: (what stays, what goes over it)."""
    b = A / "models/block"
    for d in ("north", "south", "west", "east"):
        stub = b / f"flare_stub_{d}.json"
        for base in ("flare_stack", "flare_stack_b", "flare_stack_c", "flare_cap", "flare_cap_lit"): yield b / f"{base}.json", stub
    for f in sorted((A / "blockstates").glob("*.json")):
        s = json.loads(f.read_text())
        parts = s.get("multipart", [])
        seen = set()
        for i, x in enumerate(parts):
            for y in parts[i + 1:]:
                p, q = (z["apply"] if isinstance(z["apply"], dict) else z["apply"][0] for z in (x, y))
                if not any(both(a, b) for a in x.get("when", {}).get("OR", [x.get("when", {})]) for b in y.get("when", {}).get("OR", [y.get("when", {})])): continue
                if p.get("x", 0) != q.get("x", 0) or p.get("y", 0) != q.get("y", 0): continue
                pair = tuple(A / "models" / (z["model"].split(":")[1] + ".json") for z in (p, q) if z["model"].startswith("tfmgpetro:"))
                if len(pair) == 2 and not any("main" in z.parent.name for z in pair) and pair not in seen and pair[0] != pair[1]:
                    seen.add(pair)
                    yield pair


def elements(f): return json.loads(f.read_text()).get("elements", []) if f.exists() else []


def report():
    bad = {}
    for f, m in json_models():
        n = overlaps([((i, k), p) for i, k, p in quads(m["elements"])])
        if n: bad[str(f.relative_to(A))] = len(n)
    for f, g in together():
        a, b = elements(f), elements(g)
        if not a or not b: continue
        n = [p for p in overlaps([((0, i, k), p) for i, k, p in quads(a)] + [((1, i, k), p) for i, k, p in quads(b)]) if p[0][0] != p[1][0]]
        if n: bad[f"{f.name} with {g.name}"] = len(n)
    for f in sorted((A / "models").rglob("*.obj")):
        n = overlaps(list(obj_faces(f)))
        if n: bad[str(f.relative_to(A))] = len(n)
    return bad


def settle_obj(f):
    """the same for a model of loose faces: a face that moves gets corners of its own. False if it still flickers"""
    lines = f.read_text().splitlines()
    for turns in range(40):
        v = [[float(x) for x in l.split()[1:4]] for l in lines if l.startswith("v ")]
        at = [i for i, l in enumerate(lines) if l.startswith("f ")]
        faces = [(n, [[c * 16 for c in v[int(x.split("/")[0]) - 1]] for x in lines[i].split()[1:]]) for n, i in enumerate(at)]
        bad = overlaps(faces)
        if not bad: break
        done, new, count, changed = set(), {}, len(v), {}
        for a, b in sorted(sorted(p) for p in bad):
            if a in done or b in done: continue
            done.add(b)
            n, corners = normal(faces[b][1]), []
            for x, p in zip(lines[at[b]].split()[1:], faces[b][1]):
                rest = x.split("/")[1:]
                new.setdefault(b, []).append("v " + " ".join(f"{(p[k] - n[k] * STEP) / 16:.6f}" for k in range(3)))
                count += 1
                corners.append("/".join([str(count)] + rest))
            changed[at[b]] = "f " + " ".join(corners)
        lines = [changed.get(i, l) for i, l in enumerate(lines)]
        # all corners before all faces, in the order they had
        first = next(i for i, l in enumerate(lines) if l.startswith("v "))
        lines = lines[:first] + [l for l in lines if l.startswith("v ")] + [l for b in new for l in new[b]] + [l for l in lines[first:] if not l.startswith("v ")]
    else:
        f.write_text("\n".join(lines) + "\n")
        return False
    if turns: f.write_text("\n".join(lines) + "\n")
    return True


def settle():
    moved, stuck = 0, []
    for f, m in json_models():
        before = json.dumps(m["elements"])
        if not settle_elements(m["elements"]): stuck.append(f.name)
        if json.dumps(m["elements"]) != before: f.write_text(json.dumps(m, indent=2) + "\n"); moved += 1
    for f, g in together():
        a, b = elements(f), elements(g)
        if not a or not b: continue
        m = json.loads(g.read_text())
        before = json.dumps(m["elements"])
        if not settle_elements(m["elements"], a): stuck.append(g.name)
        if json.dumps(m["elements"]) != before: g.write_text(json.dumps(m, indent=2) + "\n"); moved += 1
    for f in sorted((A / "models").rglob("*.obj")):
        if not settle_obj(f): stuck.append(f.name)
    return moved, stuck
