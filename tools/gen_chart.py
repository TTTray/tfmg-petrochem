"""
Renders the full refining chart (docs/refining_chart.png): TFMG's own refining recipes plus every recipe this mod
adds, as recipe cards with the real game icons, grouped by stage, with the main loop drawn on top.

Icons are read straight from the game jars at render time (nothing is copied into the repo):
  python3 tools/gen_chart.py --tfmg <tfmg.jar> --create <create.jar> --mc <minecraft client.jar> [-o out.png]
"""
import argparse
import io
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).parent))
import content as C  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
OURS = ROOT / "src/main/resources/assets/tfmgpetro/textures"

FONT = "/usr/share/fonts/TTF/DejaVuSans.ttf"
FONT_B = "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf"
F = {k: ImageFont.truetype(FONT, s) for k, s in (("xs", 12), ("s", 14), ("m", 16), ("l", 20))}
FB = {k: ImageFont.truetype(FONT_B, s) for k, s in (("s", 14), ("m", 17), ("l", 24), ("xl", 34))}

BG = (24, 26, 30)
CARD = (38, 41, 47)
CARD_TFMG = (44, 40, 34)
LINE = (70, 74, 82)
TXT = (232, 232, 228)
MUTED = (160, 162, 168)
ACCENT = (93, 202, 165)      # teal: this mod
TFMG_COL = (239, 159, 39)    # amber: TFMG base
RED = (226, 75, 74)
CAT = (151, 196, 89)         # green: catalyst


class Assets:
    def __init__(self, tfmg, create, mc):
        self.z = {"tfmg": zipfile.ZipFile(tfmg), "create": zipfile.ZipFile(create), "minecraft": zipfile.ZipFile(mc)}
        self.lang = {}
        for ns in ("tfmg", "minecraft"):
            try:
                self.lang.update(json.loads(self.z[ns].read(f"assets/{ns}/lang/en_us.json")))
            except KeyError:
                pass
        self.cache = {}

    def tex(self, ns, path):
        key = (ns, path)
        if key in self.cache:
            return self.cache[key]
        im = None
        try:
            if ns == "tfmgpetro":
                im = Image.open(OURS / path).convert("RGBA")
            else:
                im = Image.open(io.BytesIO(self.z[ns].read(f"assets/{ns}/textures/{path}"))).convert("RGBA")
        except (KeyError, FileNotFoundError):
            im = None
        if im is not None and im.height > im.width:  # animated strip: first frame
            im = im.crop((0, 0, im.width, im.width))
        self.cache[key] = im
        return im

    def tfmg_recipes(self, folder):
        out = {}
        for n in self.z["tfmg"].namelist():
            if n.startswith(f"data/tfmg/recipe/{folder}/") and n.endswith(".json"):
                out[folder + "/" + n.rsplit("/", 1)[1][:-5]] = json.loads(self.z["tfmg"].read(n))
        return out


A: Assets = None
OUR_FLUIDS = {f[0]: f for f in C.FLUIDS}
OUR_ITEMS = dict(C.ITEMS)

TAG_ITEM = {"c:dusts/sulfur": "tfmg:sulfur_dust", "c:ingots/aluminum": "tfmg:aluminum_ingot",
            "c:sands/colorless": "minecraft:sand", "minecraft:logs_that_burn": "minecraft:oak_log",
            "c:dusts/saltpeter": "tfmg:nitrate_dust", "c:dusts/coal_coke": "tfmg:coal_coke_dust", "tfmg:flux": "tfmg:limesand"}


def up(im, size):
    return im.resize((size, size), Image.NEAREST)


def placeholder(size):
    im = Image.new("RGBA", (16, 16), (90, 90, 100, 255))
    return up(im, size)


def fluid_key(fid):
    """normalise a fluid id or #c: tag to (namespace, path)"""
    fid = fid.lstrip("#")
    if ":" not in fid:
        fid = "tfmgpetro:" + fid
    ns, path = fid.split(":")
    if ns == "c":
        if path == "air":
            return "tfmg", "air"
        return ("tfmgpetro", path) if path in OUR_FLUIDS else ("tfmg", path)
    return ns, path


def fluid_icon(fid, size=48):
    ns, path = fluid_key(fid)
    if ns == "tfmgpetro":
        model = json.loads((OURS.parent / f"models/item/{path}_bucket.json").read_text())
        base_ns, base_path = model["textures"]["layer0"].split(":")
        bucket = A.tex(base_ns, base_path + ".png").copy()
        bucket.alpha_composite(A.tex("tfmgpetro", f"item/bucket/{path}.png"))
        return up(bucket, size)
    if ns == "minecraft":
        im = A.tex("minecraft", f"item/{path}_bucket.png")
    else:
        im = A.tex("tfmg", f"item/{path}_bucket.png")
    return up(im, size) if im else placeholder(size)


def fluid_name(fid):
    ns, path = fluid_key(fid)
    if ns == "tfmgpetro":
        return OUR_FLUIDS[path][1]
    if ns == "minecraft":
        return path.replace("_", " ").title()
    name = A.lang.get(f"fluid_type.tfmg.{path}") or A.lang.get(f"item.tfmg.{path}_bucket", path)
    for suffix in (" Bucket", " Tank", " Canister"):
        name = name.removesuffix(suffix)
    return {"Lpg": "LPG"}.get(name, name)


def item_id(ing):
    if "item" in ing:
        return ing["item"]
    return TAG_ITEM.get(ing["tag"], ing["tag"])


def item_icon(iid, size=48):
    ns, path = iid.split(":")
    im = None
    if ns == "tfmgpetro":
        im = A.tex("tfmgpetro", f"item/{path}.png")
    elif ns == "minecraft":
        im = A.tex("minecraft", f"item/{path}.png")
        if im is None:  # block items: use the block face
            im = A.tex("minecraft", f"block/{path}.png") or A.tex("minecraft", f"block/{path}_side.png")
    else:
        im = A.tex(ns, f"item/{path}.png")
    return up(im, size) if im else placeholder(size)


def item_name(iid):
    ns, path = iid.split(":")
    if ns == "tfmgpetro":
        return OUR_ITEMS[path]
    return A.lang.get(f"item.{ns}.{path}") or A.lang.get(f"block.{ns}.{path}") or path.replace("_", " ").title()


# --- isometric block icons --------------------------------------------------------------------------------------------
def _face(tex, o, eu, ev, s, shade):
    """map a 16x16 texture onto a parallelogram: out = o + u*eu + v*ev (u,v in texels)"""
    a, b, c, d = eu[0], ev[0], eu[1], ev[1]
    det = a * d - b * c
    ia, ib, ic, id_ = d / det, -b / det, -c / det, a / det
    data = (ia, ib, -(ia * o[0] + ib * o[1]), ic, id_, -(ic * o[0] + id_ * o[1]))
    tex = tex.resize((16, 16), Image.NEAREST)
    if shade != 1:
        px = tex.load()
        for y in range(16):
            for x in range(16):
                r, g, bb, al = px[x, y]
                px[x, y] = (int(r * shade), int(g * shade), int(bb * shade), al)
    return tex.transform((2 * s, 2 * s), Image.AFFINE, data, resample=Image.NEAREST, fillcolor=(0, 0, 0, 0))


def iso(top, left, right=None, s=32):
    right = right or left
    k = s / 16
    out = Image.new("RGBA", (2 * s, 2 * s), (0, 0, 0, 0))
    out.alpha_composite(_face(top, (s, 0), (k, k / 2), (-k, k / 2), s, 1.0))
    out.alpha_composite(_face(left, (0, s / 2), (k, k / 2), (0, k), s, 0.8))
    out.alpha_composite(_face(right, (s, s), (k, -k / 2), (0, k), s, 0.62))
    return out


def machine_icon(kind, vat_types=None):
    t = lambda ns, p: A.tex(ns, p)  # noqa: E731
    if kind == "tfmg:vat":
        if vat_types == ["tfmg:fireproof"]:
            f = t("tfmg", "block/firebrick_vat.png")
            return iso(f, f), "Fireproof vat"
        if vat_types == ["tfmg:steel"]:
            return iso(t("tfmg", "block/steel_vat_top.png"), t("tfmg", "block/steel_vat.png")), "Steel vat"
        if vat_types:
            return iso(t("tfmg", "block/steel_vat_top.png"), t("tfmg", "block/steel_vat.png")), "Steel or fireproof vat"
        return iso(t("tfmg", "block/cast_iron_vat_top.png"), t("tfmg", "block/cast_iron_vat.png")), "Chemical vat (any)"
    if kind == "tfmg:distillation":
        return iso(t("tfmg", "block/distillation_controller_top.png"), t("tfmg", "block/distillation_controller_front.png"),
                   t("tfmg", "block/distillation_controller.png")), "Distillation tower"
    if kind == "tfmg:coking":
        f = t("tfmg", "block/fireproof_bricks.png") or t("tfmg", "block/firebrick_vat.png")
        return iso(f, f), "Coke oven"
    if kind == "create:mixing":
        b = t("create", "block/basin.png")
        return iso(t("create", "block/mixer_head.png"), b), "Create mixer + basin"
    if kind == "create:crushing":
        p = t("create", "block/crushing_wheel_plates.png")
        return iso(p, p), "Crushing wheels"
    return iso(t("minecraft", "block/crafting_table_top.png"), t("minecraft", "block/crafting_table_front.png"),
               t("minecraft", "block/crafting_table_side.png")), "Crafting table"


def tower_height(r):
    """(blocks tall, pipes between outputs, reason or None) for a distillation recipe, from C.TOWER_SPACING"""
    ing = r["ingredients"][0]
    key = fluid_key(ing.get("fluid") or "#" + ing["tag"])
    pipes, why = 1, None
    for fid, (_, p, reason) in C.TOWER_SPACING.items():
        if fluid_key(fid) == key:
            pipes, why = p, reason
    n = len(r["results"])
    return 1 + n + pipes * (n - 1), pipes, why


def tower_text(r):
    tall, pipes, _ = tower_height(r)
    return f"{tall} blocks tall, {pipes} pipe{'s' if pipes != 1 else ''} between outputs"


def chips(r):
    """(icon, text) list describing what the machine needs"""
    out = []
    small = lambda ns, p: up(A.tex(ns, p), 20)  # noqa: E731
    heat = r.get("heat_level", 0)
    req = r.get("heat_requirement")
    if req:
        heat = 2 if req == "superheated" else 1
    machines = r.get("machines", [])
    if heat > 0:
        out.append((small("create", "block/blaze_super.png" if heat >= 2 else "block/blaze_active.png"),
                    f"Heat {heat}" + ("  (2+ burners)" if heat >= 3 else "")))
    nfree = machines.count("tfmg:freezer")
    if heat < 0 or nfree:
        out.append((small("tfmg", "block/freezer.png"), f"Freezer x{max(nfree, -heat)}"))
    p = r.get("pressure", 0)
    if p > 0:
        out.append((small("tfmg", "block/compressor.png"), f"Pressure {p} (compressor x{p})"))
    if p < 0:
        out.append((small("tfmg", "block/compressor.png"), "Vacuum (compressor reversed)"))
    if "tfmg:mixer" in machines:
        out.append((small("tfmg", "block/industrial_mixer.png"), "Industrial mixer"))
    if "tfmg:centrifuge" in machines:
        out.append((small("tfmg", "block/industrial_mixer.png"), "Mixer in centrifuge mode"))
    ne = machines.count("tfmg:electrode")
    if ne:
        out.append((up(A.tex("tfmg", "block/electrodes.png").crop((0, 0, 16, 16)), 20), f"Electrode x{ne}"))
    ng = machines.count("tfmg:graphite_electrode")
    if ng:
        out.append((up(A.tex("tfmg", "block/electrodes.png").crop((0, 0, 16, 16)), 20), f"Graphite electrode x{ng}"))
    if r["type"] == "tfmg:distillation":
        n = len(r["results"])
        out.append((None, f"Tower with {n} outputs"))
        out.append((None, tower_text(r)))
    if "processing_time" in r:
        out.append((None, f"{r['processing_time'] / 20:g} s per batch"))
    return out


# --- recipe -> card model ---------------------------------------------------------------------------------------------
def slots(r):
    ins, outs, cats = [], [], []
    res_items = {x["id"] for x in r.get("results", []) if "amount" not in x}
    items = [item_id(i) for i in r.get("ingredients", []) if "amount" not in i]
    seen = set()
    for ing in r.get("ingredients", []):
        if "amount" in ing:
            fid = ing.get("fluid") or "#" + ing["tag"]
            ins.append((fluid_icon(fid), f"{ing['amount']} mB", fluid_name(fid)))
        else:
            iid = item_id(ing)
            if iid in res_items:
                cats.append(iid)
                continue
            if iid in seen:
                continue
            seen.add(iid)
            n = items.count(iid)
            ins.append((item_icon(iid), f"x{n}" if n > 1 else "", item_name(iid)))
    results = r.get("results") or [r["result"]]
    for res in results:
        if res["id"] in cats:
            continue
        if "amount" in res:
            outs.append((fluid_icon(res["id"]), f"{res['amount']} mB", fluid_name(res["id"])))
        else:
            q = f"x{res.get('count', 1)}"
            if "chance" in res:
                q += f" {res['chance'] * 100:g}%"
            outs.append((item_icon(res["id"]), q, item_name(res["id"])))
    return ins, outs, cats


def pretty(path):
    name = path.split("/")[-1].replace("_", " ")
    prefix = {"cracking": "Steam cracking: ", "coking": "Coke oven: "}
    for key, pre in prefix.items():
        if f"{key}/" in path:
            return pre + name
    return name[:1].upper() + name[1:]


# --- drawing ----------------------------------------------------------------------------------------------------------
SLOT = 92
IN_SLOTS, OUT_SLOTS = 4, 6
CENTER_W = 300
CARD_W = 24 + IN_SLOTS * SLOT + 40 + CENTER_W + 40 + OUT_SLOTS * SLOT + 16
COLS, GAP, MARGIN = 2, 28, 40
W = MARGIN * 2 + COLS * CARD_W + (COLS - 1) * GAP


def wrap(text, font, width, draw):
    words, lines, cur = [], [], ""
    for w in text.split():  # a hyphenated word that is too wide breaks after its hyphen
        if "-" in w and draw.textlength(w, font=font) > width:
            a, b = w.split("-", 1)
            words += [a + "-", b]
        else:
            words.append(w)
    for w in words:
        t = (cur + " " + w).strip()
        if draw.textlength(t, font=font) <= width:
            cur = t
        else:
            if cur:
                lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines


def card_height(card):
    _, ins, outs, cats, ch, _, _ = card
    center = 44 + 64 + 8 + 24 * len(ch) + (34 + 24 if cats else 0)
    return max(190, center + 16)


def draw_slot(img, d, x, y, slot):
    icon, qty, name = slot
    img.alpha_composite(icon, (x + (SLOT - 48) // 2, y))
    if qty:
        d.text((x + SLOT / 2, y + 54), qty, font=FB["s"], fill=TXT, anchor="mt")
    for i, ln in enumerate(wrap(name, F["xs"], SLOT - 6, d)[:3]):
        d.text((x + SLOT / 2, y + 74 + i * 14), ln, font=F["xs"], fill=MUTED, anchor="mt")


def arrow(d, x1, x2, y, col=MUTED, w=3):
    d.line((x1, y, x2 - 8, y), fill=col, width=w)
    d.polygon([(x2, y), (x2 - 12, y - 7), (x2 - 12, y + 7)], fill=col)


def draw_card(img, d, x, y, h, card):
    title, ins, outs, cats, ch, (micon, mname), meta = card
    tfmg = meta.get("tfmg")
    d.rounded_rectangle((x, y, x + CARD_W, y + h), 12, fill=CARD_TFMG if tfmg else CARD, outline=LINE)
    d.rounded_rectangle((x, y, x + 6, y + h), 3, fill=TFMG_COL if tfmg else ACCENT)
    d.text((x + 22, y + 14), title, font=FB["m"], fill=TXT)
    tx = x + 22 + d.textlength(title, font=FB["m"]) + 12
    if tfmg:
        d.text((tx, y + 17), "TFMG base recipe", font=F["xs"], fill=TFMG_COL)
        tx += d.textlength("TFMG base recipe", font=F["xs"]) + 12
    if meta.get("disabled"):
        d.text((tx, y + 17), "REMOVED by default (forceCrackingRoute)", font=FB["s"], fill=RED)
    body = y + 50
    ix = x + 24
    for i, s in enumerate(ins[:IN_SLOTS]):
        draw_slot(img, d, ix + i * SLOT, body, s)
    cx = x + 24 + IN_SLOTS * SLOT + 40
    arrow(d, cx - 34, cx - 6, body + 24)
    img.alpha_composite(micon, (cx, y + 44))
    d.text((cx + 74, y + 62), mname, font=FB["s"], fill=TXT)
    cy = y + 44 + 70
    for icon, text in ch:
        if icon is not None:
            img.alpha_composite(icon, (cx, cy))
        d.text((cx + 28, cy + 2), text, font=F["s"], fill=TXT)
        cy += 24
    if cats:
        cy += 6
        d.text((cx, cy), "Catalyst (stays in the vat, never used):", font=F["xs"], fill=CAT)
        cy += 18
        for i, c in enumerate(cats):
            ic = item_icon(c, 28)
            d.rounded_rectangle((cx - 2 + i * 150, cy - 2, cx + 30 + i * 150, cy + 30), 4, outline=CAT, width=2)
            img.alpha_composite(ic, (cx + i * 150, cy))
            d.text((cx + 36 + i * 150, cy + 7), item_name(c), font=F["s"], fill=CAT)
    ox = cx + CENTER_W + 40
    arrow(d, ox - 34, ox - 6, body + 24)
    for i, s in enumerate(outs[:OUT_SLOTS]):
        draw_slot(img, d, ox + i * SLOT, body, s)
    if meta.get("tower") and len(outs) > 1:  # outputs leave the tower in this order
        first, last = ox + SLOT / 2, ox + (len(outs) - 1) * SLOT + SLOT / 2
        d.text((first, y + 30), "BOTTOM", font=F["xs"], fill=ACCENT, anchor="mm")
        d.text((last, y + 30), "TOP", font=F["xs"], fill=ACCENT, anchor="mm")
        arrow(d, first + 34, last - 20, y + 30, col=ACCENT, w=2)


def make_card(path, r, tfmg=False, disabled=False):
    ins, outs, cats = slots(r)
    return (pretty(path), ins, outs, cats, chips(r), machine_icon(r["type"], r.get("allowed_vat_types")),
            {"tfmg": tfmg, "disabled": disabled, "tower": r["type"] == "tfmg:distillation"})


# --- sections ---------------------------------------------------------------------------------------------------------
def build_sections():
    tf = {}
    for folder in ("distillation", "vat", "mixing", "coking"):
        tf.update(A.tfmg_recipes(folder))
    T = lambda *keys: [make_card(k, tf[k], tfmg=True, disabled=(k == "vat/naphtha")) for k in keys]  # noqa: E731
    used = set()

    def O(*keys):  # noqa: E743
        used.update(keys)
        return [make_card(k, C.RECIPES[k]) for k in keys]

    sections = [
        ("1. Crude oil and heavy oil (TFMG towers)", "Pumpjack crude goes straight into a tower, or through the stabilizer first (section 2).",
         T("distillation/crude_oil", "distillation/crude_oil_no_naphtha", "distillation/crude_oil_light_distillation",
           "distillation/heavy_oil", "distillation/heavy_oil_no_naphtha", "distillation/heavy_oil_light_distillation")),
        ("2. Gas plant", "Takes the gas out of crude and splits it. TFMG's propane and butane finally have a source.",
         O("vat/crude_stabilization", "distillation/associated_gas", "distillation/associated_gas_short",
           "distillation/lpg", "distillation/stabilized_crude", "distillation/stabilized_crude_light")),
        ("3. Steam, syngas and hydrogen", "Syngas comes from methane or petroleum coke. Shift it to hydrogen, or make methanol from it (section 9).",
         O("vat/steam", "vat/steam_methane_reforming", "vat/coke_gasification", "vat/water_gas_shift",
           "vat/pressure_swing_adsorption", "vat/water_electrolysis")),
        ("4. Steam cracking", "Feed + dilution steam in a hot fireproof vat. No mixer on these vats.",
         O("vat/cracking/ethane", "vat/cracking/propane", "vat/cracking/lpg", "vat/cracking/butane",
           "vat/cracking/naphtha", "vat/cracking/gas_oil") + T("vat/naphtha")),
        ("5. Charge-gas fractionation", "One tall tower makes the mixes, two splitters make them pure. Ethane and propane go back to the cracker. "
         "Tail gas goes to PSA or fireboxes; a Flare Cap burns the surplus.",
         O("distillation/light_charge_gas", "distillation/light_charge_gas_short",
           "distillation/heavy_charge_gas", "distillation/heavy_charge_gas_short",
           "distillation/c2_splitter", "distillation/c3_splitter")),
        ("6. Pyrolysis products and aromatics", "",
         O("vat/pygas_hydrotreating", "vat/toluene_disproportionation", "vat/carbon_black")),
        ("7. Heavy end", "Vacuum, catalytic cracking, hydrocracking, hydrotreating, coking, asphalt and lube oil.",
         O("vat/vacuum_distillation", "vat/catalytic_cracking", "vat/hydrocracking_vgo", "vat/hydrocracking_heavy_oil",
           "vat/hydrotreating_diesel", "vat/hydrotreating_kerosene", "vat/delayed_coking", "vat/asphalt_blowing",
           "vat/dewaxing")),
        ("8. Reforming and gasoline", "",
         O("vat/catalytic_reforming", "distillation/reformate", "mixing/premium_gasoline")),
        ("9. Sulfur, air, nitrogen, methanol", "Sulfur and saltpeter with no mining. Methanol comes from syngas, or uses up the CO2.",
         O("vat/claus_process", "vat/air_separation", "vat/haber_bosch", "vat/ostwald_process",
           "vat/ammonium_nitrate", "vat/methanol_from_syngas", "vat/methanol_synthesis")),
        ("10. Plastics, rubber, coolant", "",
         T("vat/plastic_from_ethylene", "vat/plastic_from_propylene", "vat/rubber")
         + O("vat/ethylbenzene", "vat/styrene", "vat/styrene_butadiene_rubber", "vat/polystyrene", "vat/ethylene_oxide",
             "vat/ethylene_glycol", "vat/pet_plastic", "mixing/cooling_fluid_from_glycol") + T("mixing/cooling_fluid")),
        ("11. Other TFMG refinery products", "Coke oven, asphalt and napalm from the base mod.",
         T("coking/coal", "coking/charcoal", "mixing/asphalt_mixture", "mixing/liquid_asphalt", "mixing/napalm")),
        ("12. Byproduct items and gunpowder", "",
         O("mixing/gunpowder_from_carbon_black", "mixing/gunpowder_from_coke",
           "crushing/petroleum_coke", "crafting/black_dye_from_carbon_black", "crafting/candle_from_paraffin")),
    ]
    # distillation/simple/* only exists with requireSplitters off, so it stays off the chart
    missing = [k for k in C.RECIPES if k.startswith(("vat/", "distillation/", "mixing/")) and k not in used
               and not k.startswith("distillation/simple/")]
    if missing:
        sys.exit(f"recipes without a section: {missing}")
    return sections


# --- overview strip ---------------------------------------------------------------------------------------------------
def draw_overview(img, d, y):
    """the main route: one line up to the charge-gas tower, then a branch per cut, with both recycles"""
    block = lambda *a: machine_icon(*a)[0].resize((48, 48), Image.NEAREST)  # noqa: E731
    vat, hot, steel = block("tfmg:vat"), block("tfmg:vat", ["tfmg:fireproof"]), block("tfmg:vat", ["tfmg:steel"])
    tower = block("tfmg:distillation")
    fi = lambda f: fluid_icon(f, 40)  # noqa: E731
    ii = lambda i: item_icon(i, 40)  # noqa: E731
    tall = lambda key: f"{tower_height(C.RECIPES['distillation/' + key])[0]} blocks tall"  # noqa: E731
    BOX_H, PITCH, STEP = 96, 124, 48

    def row(items, x, y):
        """draws boxes joined by arrows, returns [(x, width)]"""
        pos = []
        for n, (icons, label) in enumerate(items):
            w = sum(i.width for i in icons) + 6 * (len(icons) - 1)
            boxw = int(max(w, d.textlength(label, font=F["s"])) + 24)
            if n:
                arrow(d, x - STEP + 4, x - 4, y + BOX_H // 2, col=ACCENT)
            d.rounded_rectangle((x, y, x + boxw, y + BOX_H), 10, fill=CARD, outline=LINE)
            ix = x + (boxw - w) / 2
            for ic in icons:
                img.alpha_composite(ic, (int(ix), y + 12 + (48 - ic.height) // 2))
                ix += ic.width + 6
            d.text((x + boxw / 2, y + 72), label, font=F["s"], fill=TXT, anchor="mt")
            pos.append((x, boxw))
            x += boxw + STEP
        return pos

    d.text((MARGIN, y), "Main loop", font=FB["l"], fill=TXT)
    top = y + 62                      # C2 branch; the ethane recycle runs above it
    mid, low = top + PITCH, top + 2 * PITCH
    main = row([([fi("tfmg:crude_oil")], "Crude oil"), ([vat], "Stabilizer"), ([fi("associated_gas")], "Associated gas"),
                ([tower], f"Gas tower, {tall('associated_gas')}"),
                ([fi("ethane"), fi("tfmg:propane"), fi("tfmg:butane")], "Ethane, propane, butane"),
                ([hot, fi("steam")], "Cracking vat + steam"),
                ([fi("light_charge_gas"), fi("heavy_charge_gas")], "Charge gas"),
                ([tower], f"Charge-gas tower, {tall('light_charge_gas')}")], MARGIN + 10, mid)
    tx = main[-1][0] + main[-1][1]
    bx = tx + 76
    c2 = row([([fi("c2_cut")], fluid_name("c2_cut")), ([tower], f"C2 splitter, {tall('c2_splitter')}"),
              ([fi("tfmg:ethylene")], "Ethylene")], bx, top)
    row([([fi("butadiene"), fi("pyrolysis_gasoline"), fi("tail_gas")], "Butadiene, pygas, tail gas")], bx, mid)
    c3 = row([([fi("c3_cut")], fluid_name("c3_cut")), ([tower], f"C3 splitter, {tall('c3_splitter')}"),
              ([fi("tfmg:propylene")], "Propylene")], bx, low)
    half = BOX_H // 2
    fork = tx + 34
    d.line((tx + 4, mid + half, fork, mid + half), fill=ACCENT, width=3)
    d.line((fork, top + half, fork, low + half), fill=ACCENT, width=3)
    for yy in (top, mid, low):
        arrow(d, fork, bx - 4, yy + half, col=ACCENT)

    # recycles: ethane over the top, propane underneath
    crack_x = main[5][0] + main[5][1] / 2
    for (sx, sw), edge, over, target, s, label in (
            (c2[1], top, top - 24, mid, 1, "ethane recycle"),
            (c3[1], low + BOX_H, low + BOX_H + 24, mid + BOX_H, -1, "propane recycle")):
        px = sx + sw / 2
        d.line((px, edge, px, over), fill=TFMG_COL, width=3)
        d.line((crack_x, over, px, over), fill=TFMG_COL, width=3)
        d.line((crack_x, over, crack_x, target - 8 * s), fill=TFMG_COL, width=3)
        d.polygon([(crack_x, target - s), (crack_x - 7, target - 13 * s), (crack_x + 7, target - 13 * s)], fill=TFMG_COL)
        d.text(((px + crack_x) / 2, over + (6 if s > 0 else -6)), label, font=F["s"], fill=TFMG_COL,
               anchor="mt" if s > 0 else "mb")

    y = low + BOX_H + 60
    d.text((MARGIN, y), "Hydrogen from the charge-gas tower's tail gas (or burn the surplus in fireboxes or a Flare Cap):",
           font=F["s"], fill=MUTED)
    end = row([([fi("tail_gas")], "Tail gas"), ([vat], "PSA vat"), ([fi("tfmg:hydrogen")], "Hydrogen"),
               ([steel], "Hydrocracker / treater"),
               ([fi("tfmg:diesel"), fi("ultra_low_sulfur_diesel"), fi("jet_fuel")], "Fuels"),
               ([fi("hydrogen_sulfide")], "H2S"), ([vat], "Claus vat"), ([ii("tfmg:sulfur_dust")], "Sulfur")],
              MARGIN + 10, y + 26)
    sx = end[-1][0] + end[-1][1] + 100
    d.text((sx - 10, y), "Hydrogen and methanol from syngas:", font=F["s"], fill=MUTED)
    row([([fi("methane"), ii("tfmgpetro:petroleum_coke"), fi("steam")], "Methane or coke, + steam"),
         ([hot], "Reformer / gasifier"), ([fi("syngas")], "Syngas"), ([steel], "Shift or methanol vat"),
         ([fi("tfmg:hydrogen"), fi("methanol")], "Hydrogen, methanol")], sx, y + 26)
    return y + 26 + BOX_H + 40


def draw_fuels(img, d, y):
    d.text((MARGIN, y), "Fuels", font=FB["l"], fill=TXT)
    y += 40
    x = MARGIN
    for fid, st in C.ENGINE_FUELS.items():
        boxw = 380
        d.rounded_rectangle((x, y, x + boxw, y + 84), 10, fill=CARD, outline=LINE)
        img.alpha_composite(fluid_icon(fid, 48), (x + 14, y + 18))
        d.text((x + 76, y + 14), OUR_FLUIDS[fid][1], font=FB["s"], fill=TXT)
        d.text((x + 76, y + 38), f"Engine: efficiency {st['efficiency']}, speed {st['speed']}, torque {st['torque']}",
               font=F["xs"], fill=MUTED)
        large = "Large engines: yes" if fid in C.LARGE_ENGINE_FUELS else "Small engines"
        d.text((x + 76, y + 56), large, font=F["xs"], fill=MUTED)
        x += boxw + 20
    y += 104
    d.text((MARGIN, y), "Burns in fireboxes:", font=FB["s"], fill=TXT)
    x = MARGIN + 170
    for fid in C.FLUID_TAGS["tfmg:firebox_fuel"]:
        img.alpha_composite(fluid_icon(fid, 32), (x, y - 8))
        x += 38
    d.text((x + 30, y), "Blast stoves:", font=FB["s"], fill=TXT)
    x += 150
    for fid in C.FLUID_TAGS["tfmg:blast_stove_fuel"]:
        img.alpha_composite(fluid_icon(fid, 32), (x, y - 8))
        x += 38
    return y + 50


def render(out):
    sections = build_sections()
    probe = ImageDraw.Draw(Image.new("RGBA", (1, 1)))
    # measure
    h = 150 + 700 + 80 + 200
    layout = []
    for title, sub, cards in sections:
        h += 70
        rows = [cards[i:i + COLS] for i in range(0, len(cards), COLS)]
        rh = [max(card_height(c) for c in row) for row in rows]
        layout.append((title, sub, rows, rh))
        h += sum(rh) + GAP * len(rows)
    h += 100
    img = Image.new("RGBA", (W, h), BG + (255,))
    d = ImageDraw.Draw(img)
    d.text((MARGIN, 34), "TFMG: Petrochemical Works - full refining chart", font=FB["xl"], fill=TXT)
    d.text((MARGIN, 82), "Every refining recipe in the pack: TFMG's own (amber) and this mod's (teal). "
           "Heat = blaze burners / fireboxes under the vat (kindled 1, superheated 2). Catalysts are never used up. "
           "Tower outputs are listed bottom to top.",
           font=F["m"], fill=MUTED)
    y = draw_overview(img, d, 130) + 10
    y = draw_fuels(img, d, y) + 20
    for title, sub, rows, rh in layout:
        d.text((MARGIN, y), title, font=FB["l"], fill=TXT)
        if sub:
            d.text((MARGIN + d.textlength(title, font=FB["l"]) + 20, y + 6), sub, font=F["s"], fill=MUTED)
        y += 46
        for row, hh in zip(rows, rh):
            for i, card in enumerate(row):
                draw_card(img, d, MARGIN + i * (CARD_W + GAP), y, hh, card)
            y += hh + GAP
        y += 16
    img = img.crop((0, 0, W, y + 30)).convert("RGB")
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out, optimize=True)
    print(f"{out} {img.size}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tfmg", required=True)
    ap.add_argument("--create", required=True)
    ap.add_argument("--mc", required=True)
    ap.add_argument("-o", "--out", default=str(ROOT / "docs/refining_chart.png"))
    a = ap.parse_args()
    global A
    A = Assets(a.tfmg, a.create, a.mc)
    render(Path(a.out))


if __name__ == "__main__":
    main()
