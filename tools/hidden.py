"""Takes the faces out of a model that nobody can see from anywhere, because other parts of it cover them. The looking is done by hidden.c; what it finds is kept in art/hidden.json, so a compiler is only needed when a model changes."""
import hashlib, json, os, subprocess, tempfile
from pathlib import Path


def hidden(faces, solid, prog):
    text = [str(len(faces))] + [f"{int(s)} {len(f)} " + " ".join("%.4f" % c for p in f for c in p) for f, s in zip(faces, solid)]
    return [c == "1" for c in subprocess.run([prog], input="\n".join(text), capture_output=True, text=True, check=True).stdout.strip()]


def drop(parts, holes, store):
    """parts: name -> list of (texture, corners, uv), holes: textures one can look through."""
    known = json.loads(store.read_text()) if store.exists() else {}; source = Path(__file__).with_suffix(".c"); salt = source.read_text(); prog = None; res = {}
    for n, f in parts.items():
        pts = [[[round(float(c), 3) for c in p] for p in q[1]] for q in f]; solid = [q[0] not in holes for q in f]; key = hashlib.sha1((json.dumps([pts, solid]) + salt).encode()).hexdigest()
        if known.get(n, [None])[0] != key:
            if not prog: prog = os.path.join(tempfile.mkdtemp(), "hidden"); subprocess.run(["gcc", "-O3", "-march=native", "-ffast-math", "-fopenmp", str(source), "-o", prog, "-lm"], check=True)
            known[n] = [key, [i for i, h in enumerate(hidden(pts, solid, prog)) if h]]
        gone = set(known[n][1]); res[n] = [q for i, q in enumerate(f) if i not in gone]
    store.write_text(json.dumps({n: known[n] for n in sorted(parts)}) + "\n")
    return res
