"""Finds models, textures and shapes that are named somewhere and do not exist. The server tests never look at one. Run it after the generators."""
import json, re, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))

ROOT = Path(__file__).resolve().parent.parent
# made by the game at start out of TFMG's own textures, see assets/minecraft/atlases and DyeableTankSprites
MADE = "\n".join(f.read_text() for f in [*(ROOT / "src/main/resources/assets").rglob("atlases/*.json"), ROOT / "src/main/java/dev/trey/tfmgpetro/client/DyeableTankSprites.java"])
A, J = ROOT / "src/main/resources/assets/tfmgpetro", ROOT / "src/main/java/dev/trey/tfmgpetro"
bad = set()


def model(name, by):
    if name.startswith("tfmgpetro:") and not (A / "models" / (name[10:] + ".json")).exists(): bad.add(f"{by}: model {name}")


def walk(o, by):
    if isinstance(o, dict):
        for k, v in o.items():
            if k in ("model", "parent") and isinstance(v, str):
                if v.startswith("tfmgpetro:models/"):
                    if not (A / v[10:]).exists(): bad.add(f"{by}: file {v}")
                else: model(v, by)
            elif k == "textures" and isinstance(v, dict):
                for k2, t in v.items():
                    if isinstance(t, str) and t.startswith("#") and t[1:] not in v and "parent" in o and o["parent"] == "minecraft:block/block": bad.add(f"{by}: texture {k2} points at {t}, which is not there")
                    if isinstance(t, str) and t.startswith("tfmgpetro:") and t.split("/")[-1].rsplit("_", 1)[0] not in MADE and not (A / "textures" / (t[10:] + ".png")).exists(): bad.add(f"{by}: texture {t}")
            else: walk(v, by)
    elif isinstance(o, list):
        for v in o: walk(v, by)


for d in ("blockstates", "models"):
    for f in (A / d).rglob("*.json"): walk(json.loads(f.read_text()), str(f.relative_to(A)))
for f in (A / "models").rglob("*.mtl"):
    for t in re.findall(r"map_Kd (tfmgpetro:\S+)", f.read_text()):
        if not (A / "textures" / (t[10:] + ".png")).exists(): bad.add(f"{f.name}: texture {t}")
# what the renderers ask for by name
for f in J.rglob("*.java"):
    for n in re.findall(r'Moving\.part\("([a-z0-9_/-]+)"\)', f.read_text()): model("tfmgpetro:block/" + n, f.name)
# one finished model for each machine that is not built out of walls and drawn in one piece
kinds = re.findall(r'^    ([A-Z_]+)\("([a-z_]+)"', (J / "unit/UnitKind.java").read_text(), re.M)
for k, block in kinds:
    if not (A / f"blockstates/{block}.json").exists(): bad.add(f"UnitKind {k}: blockstate {block}")
    if k in ("COLUMN", "QUENCH", "AMINE", "GLYCOL"): continue  # stand there as blocks
    n = "train" if k == "TRAIN" else k.lower()
    if not any((A / "models/block").glob(f"unit_{n}*.json")): bad.add(f"UnitKind {k}: no model unit_{n}")
simple = re.search(r'SIMPLE = java\.util\.Set\.of\((.*?)\);', (J / "client/UnitRenderer.java").read_text(), re.S)
for n in re.findall(r'"([a-z_0-9]+)"', simple.group(1)):
    for end in ("", "_far"): model(f"tfmgpetro:block/unit_{n}{end}", "UnitRenderer.SIMPLE")
# faces in one plane that cover each other flicker in the game
import zfight
for where, n in zfight.report().items(): bad.add(f"{where}: {n} faces flicker against each other")
print("\n".join(sorted(bad)) or "all models and textures are there"); sys.exit(bool(bad))
