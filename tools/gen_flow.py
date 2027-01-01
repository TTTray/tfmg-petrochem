"""
Simple top-down flowchart of the main refining loop in the big units of this mod, with the small way in TFMG's own vats and tower named on each.
  python3 tools/gen_flow.py --tfmg <jar> --create <jar> --mc <client jar> [-o docs/flowchart.png]
"""
import argparse
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).parent))
import gen_chart as G  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
FONT = "/usr/share/fonts/noto/NotoSans-Regular.ttf"
FONT_B = "/usr/share/fonts/noto/NotoSans-SemiBold.ttf"
if not Path(FONT_B).exists():
    FONT_B = "/usr/share/fonts/noto/NotoSans-Bold.ttf"
F_TITLE = ImageFont.truetype(FONT_B, 26)
F_LABEL = ImageFont.truetype(FONT_B, 15)
F_SMALL = ImageFont.truetype(FONT, 13)
F_CHIP = ImageFont.truetype(FONT, 15)
F_LEG = ImageFont.truetype(FONT, 18)

BG = (20, 20, 20)
STYLES = {  # fill, border, title colour, label colour
    "vat": ((11, 74, 62), (47, 165, 138), (159, 225, 203), (93, 202, 165)),
    "tower": ((59, 52, 134), (127, 119, 221), (206, 203, 246), (175, 169, 236)),
    "unit": ((92, 52, 16), (214, 134, 48), (255, 214, 160), (232, 166, 92)),
    "product": ((28, 28, 28), (68, 68, 68), (240, 240, 240), (170, 170, 170)),
}
ARROW = (140, 140, 140)
ICON, SLOT = 40, 86
W = 1500


def fl(fid):
    return ("fluid", fid)


def it(iid):
    return ("item", iid)


def icon_of(ref, size=ICON):
    kind, rid = ref
    return G.fluid_icon(rid, size) if kind == "fluid" else G.item_icon(rid, size)


def name_of(ref):
    kind, rid = ref
    return G.fluid_name(rid) if kind == "fluid" else G.item_name(rid)


def chip_heat(n):
    return (G.up(G.A.tex("create", "block/blaze_super.png" if n >= 2 else "block/blaze_active.png"), 22), f"Heat {n}")


def chip_tex(ns, path, text):
    return (G.up(G.A.tex(ns, path).crop((0, 0, 16, 16)), 22), text)


def chip_item(iid, text):
    return (G.item_icon(iid, 22), text)


def chip_vat(kind):
    vt = {"steel": ["tfmg:steel"], "fire": ["tfmg:fireproof"], "any": None}[kind]
    ic, name = G.machine_icon("tfmg:vat", vt)
    return (ic.resize((24, 24), Image.NEAREST), name)


def chip_tower(key):
    ic, _ = G.machine_icon("tfmg:distillation")
    return (ic.resize((24, 24), Image.NEAREST), G.tower_text(G.C.RECIPES["distillation/" + key]))


class Box:
    def __init__(self, style, title, rows=(), needs=(), note=None):
        self.style, self.title, self.rows, self.needs, self.note = style, title, rows, needs, note
        self.x = self.y = self.w = self.h = 0

    def layout(self, d, w):
        self.w = w
        h = 58
        for _, refs in self.rows:
            h += 26 + self._icon_rows(refs) * (ICON + 44)
        if self.needs:
            h += 34 + 30 * len(self._chip_lines(d))
        if self.note:
            h += 6 + 18 * len(self._note_lines(d))
        self.h = h + 12
        return self.h

    def _per_row(self):
        return max(1, (self.w - 40) // SLOT)

    def _icon_rows(self, refs):
        return -(-len(refs) // self._per_row())

    def _note_lines(self, d):
        notes = [self.note] if isinstance(self.note, str) else self.note
        return [ln for n in notes for ln in G.wrap(n, F_SMALL, self.w - 32, d)]

    def _chip_lines(self, d):
        lines, cur, cw = [], [], 0
        for ic, text in self.needs:
            wdt = 30 + d.textlength(text, font=F_CHIP) + 22
            if cur and cw + wdt > self.w - 40:
                lines.append(cur)
                cur, cw = [], 0
            cur.append((ic, text))
            cw += wdt
        if cur:
            lines.append(cur)
        return lines

    def draw(self, img, d):
        fill, border, tcol, lcol = STYLES[self.style]
        x, y, w = self.x, self.y, self.w
        d.rounded_rectangle((x, y, x + w, y + self.h), 14, fill=fill, outline=border, width=2)
        d.text((x + w / 2, y + 16), self.title, font=F_TITLE, fill=tcol, anchor="mt")
        cy = y + 58
        for label, refs in self.rows:
            d.text((x + 20, cy), label, font=F_LABEL, fill=lcol)
            cy += 24
            per = self._per_row()
            for r0 in range(0, len(refs), per):
                chunk = refs[r0:r0 + per]
                total = len(chunk) * SLOT
                sx = x + (w - total) / 2
                for i, ref in enumerate(chunk):
                    if isinstance(ref, tuple) and len(ref) == 3:
                        ref, qty = ref[:2], ref[2]
                    else:
                        qty = None
                    cx = sx + i * SLOT + SLOT / 2
                    img.alpha_composite(icon_of(ref), (int(cx - ICON / 2), int(cy)))
                    lines = G.wrap(name_of(ref) + (f" {qty}" if qty else ""), F_SMALL, SLOT - 4, d)[:2]
                    for j, ln in enumerate(lines):
                        d.text((cx, cy + ICON + 4 + j * 16), ln, font=F_SMALL, fill=tcol, anchor="mt")
                cy += ICON + 44
        if self.needs:
            d.text((x + 20, cy + 4), "Needs", font=F_LABEL, fill=lcol)
            cy += 30
            for line in self._chip_lines(d):
                lw = sum(30 + d.textlength(t, font=F_CHIP) + 22 for _, t in line) - 22
                cx = x + (w - lw) / 2
                for ic, text in line:
                    if ic is not None:
                        img.alpha_composite(ic, (int(cx), int(cy)))
                    d.text((cx + 30, cy + 2), text, font=F_CHIP, fill=tcol)
                    cx += 30 + d.textlength(text, font=F_CHIP) + 22
                cy += 30
        if self.note:
            for i, ln in enumerate(self._note_lines(d)):
                d.text((x + w / 2, cy + 4 + i * 18), ln, font=F_SMALL, fill=lcol, anchor="mt")

    # anchors
    @property
    def top(self):
        return (self.x + self.w / 2, self.y)

    @property
    def bottom(self):
        return (self.x + self.w / 2, self.y + self.h)


def arrow_path(d, pts):
    for a, b in zip(pts, pts[1:]):
        d.line((a, b), fill=ARROW, width=3)
    (x1, y1), (x2, y2) = pts[-2], pts[-1]
    if x1 == x2:
        s = 1 if y2 > y1 else -1
        d.polygon([(x2, y2), (x2 - 8, y2 - 12 * s), (x2 + 8, y2 - 12 * s)], fill=ARROW)
    else:
        s = 1 if x2 > x1 else -1
        d.polygon([(x2, y2), (x2 - 12 * s, y2 - 8), (x2 - 12 * s, y2 + 8)], fill=ARROW)


def build():
    NI, LA, IRON, CU = "tfmg:nickel_ingot", "minecraft:lapis_lazuli", "minecraft:iron_ingot", "minecraft:copper_ingot"
    mixer = chip_tex("tfmg", "block/industrial_mixer.png", "Mixer (centrifuge mode)")
    comp = lambda n: chip_tex("tfmg", "block/compressor.png", f"Compressor x{n}")  # noqa: E731
    lpg = G.tower_text(G.C.RECIPES["distillation/lpg"])
    B = {}
    B["crude"] = Box("product", "Crude oil", [("From pumpjacks", [fl("tfmg:crude_oil")])])
    tray = lambda n, what="Trays": (None, f"{n} layers of {what}")  # noqa: E731
    size, motor = (None, "3 x 3, 4 x 4 or 5 x 5"), (None, "Motor")
    water, cold = (G.fluid_icon("minecraft:water", 22), "Cooling water"), (G.fluid_icon("chilled_coolant", 22), "Chilled coolant")
    B["ctower"] = Box("unit", "Crude tower", [("In", [fl("tfmg:crude_oil")]), ("Out, bottom to top", [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:naphtha"), fl("tfmg:gasoline"), fl("tfmg:lpg")])],
                      [size, tray(4), (None, "6 outputs"), water, motor], note="Small way: TFMG's own distillation tower")
    B["feeds"] = Box("product", "What you can crack", [("Any one", [fl("ethane"), fl("tfmg:propane"), fl("tfmg:butane"), fl("tfmg:lpg"), fl("tfmg:naphtha"), fl("tfmg:diesel")])],
                     note=["Light feeds make more ethylene, heavy ones more propylene and butadiene", "Ethane and butane also come out of associated gas and wells"])
    B["crack"] = Box("unit", "Cabin Furnaces, as many as you like in a row", [("Out", [fl("hot_light_charge_gas"), fl("hot_heavy_charge_gas")])],
                     [(None, "Fuel"), water, motor], note="Small way: fireproof vat, Heat 2, with steam and no mixer")
    B["hx"] = Box("unit", "Heat Exchanger, if you like", [("Out", [fl("tempered_light_charge_gas"), fl("steam")])], [water], note="Waste heat makes steam")
    B["boiler"] = Box("product", "Steam power", [("In", [fl("steam")])], [], note=["Steam Export Pipe on a large tank of steam,", "then a turbine of Create: Massive Turbines"])
    B["quench"] = Box("unit", "Quench tower", [("Out", [fl("light_charge_gas"), fl("heavy_charge_gas"), fl("pyrolysis_fuel_oil")])],
                      [size, tray(6, "Spray Rings"), water, motor], note="One tower for all furnaces. The vat needs none")
    B["cgtower"] = Box("unit", "Charge gas tower", [("Out, bottom to top", [fl("pyrolysis_gasoline"), fl("butadiene"), fl("c3_cut"), fl("c2_cut"), fl("tail_gas")])],
                       [size, tray(14), cold, motor], note=f"Small way: TFMG's tower, {G.tower_text(G.C.RECIPES['distillation/light_charge_gas'])}")
    B["c2"] = Box("unit", "C2 splitter", [("In", [fl("c2_cut")])], [tray(20), cold, motor],
                  note=["Ethylene leaves at the top, ethane at the bottom", f"Small way: TFMG's tower, {G.tower_text(G.C.RECIPES['distillation/c2_splitter'])}"])
    B["c3"] = Box("unit", "C3 splitter", [("In", [fl("c3_cut")])], [tray(24), cold, motor],
                  note=["Propylene leaves at the top, propane at the bottom", f"Small way: TFMG's tower, {G.tower_text(G.C.RECIPES['distillation/c3_splitter'])}"])
    B["cool"] = Box("unit", "Cooling", [("Out", [fl("minecraft:water"), fl("chilled_coolant")])],
                    [(None, "Cooling Tower: water"), (None, "Chiller: coolant")], note="Two closed loops. The warm water and the coolant come back")
    B["ethylene"] = Box("product", "Ethylene",
                        [("Out", [fl("tfmg:ethylene")]),
                         ("Makes", [fl("tfmg:molten_plastic"), fl("ethylene_glycol"), fl("styrene")])])
    B["propylene"] = Box("product", "Propylene",
                         [("Out", [fl("tfmg:propylene")]), ("Makes", [fl("tfmg:molten_plastic")])])
    B["c4"] = Box("product", "Butadiene, pygas",
                  [("Out", [fl("butadiene"), fl("pyrolysis_gasoline")]),
                   ("Makes", [it("tfmg:rubber_sheet"), fl("benzene"), fl("toluene"), fl("xylene")])])
    B["tail"] = Box("product", "Tail gas", [("Out", [fl("tail_gas")])],
                    note="Goes to the hydrogen vat, or burns in fireboxes. A Flare Cap burns what is left over.")
    B["h2"] = Box("vat", "Hydrogen vat",
                  [("In (either one)", [fl("tail_gas"), fl("syngas")]), ("Out", [fl("tfmg:hydrogen"), fl("methane")])],
                  [chip_vat("any"), comp(1), chip_item(LA, "Lapis")],
                  note=["Syngas instead: add steam, Heat 1, iron ingot", "Or split water with 2 electrodes"])
    B["syn"] = Box("vat", "Syngas vat",
                   [("In", [fl("methane"), fl("steam")]), ("Out", [fl("syngas")])],
                   [chip_vat("any"), chip_heat(2), chip_tex("tfmg", "block/industrial_mixer.png", "Mixer"),
                    chip_item(NI, "Nickel")],
                   note=["Or petroleum coke + steam + oxygen:", "fireproof vat, Heat 3"])
    B["fcc"] = Box("vat", "Catalytic cracking",
                   [("In", [fl("vacuum_gas_oil"), fl("steam")]),
                    ("Out", [fl("tfmg:gasoline"), fl("c3_cut"), fl("tfmg:lpg"), fl("tfmg:diesel"),
                             it("tfmgpetro:petroleum_coke")])],
                   [chip_vat("fire"), chip_heat(2), chip_item(LA, "Lapis")],
                   note=["Vacuum gas oil: heavy oil, Heat 2, compressor in reverse", "The propylene mix goes to the C3 splitter"])
    B["hc"] = Box("vat", "Hydrocracking",
                  [("In", [fl("vacuum_gas_oil"), fl("tfmg:heavy_oil"), fl("tfmg:hydrogen")]),
                   ("Out", [fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:naphtha"), fl("tfmg:lpg")])],
                  [chip_vat("steel"), chip_heat(2), comp(2), chip_item(LA, "Lapis")])
    B["ht"] = Box("vat", "Hydrotreating",
                  [("In", [fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:hydrogen")]),
                   ("Out", [fl("ultra_low_sulfur_diesel"), fl("jet_fuel"), fl("hydrogen_sulfide")])],
                  [chip_vat("any"), chip_heat(1), comp(1), chip_item(NI, "Nickel")],
                  note="Jet fuel superheats a straw burner 3x as long as lava")
    B["nh3"] = Box("vat", "Ammonia, methanol",
                   [("In", [fl("nitrogen"), fl("tfmg:hydrogen"), fl("syngas")]),
                    ("Out", [fl("ammonia"), fl("methanol"), it("tfmg:nitrate_dust")])],
                   [chip_vat("steel"), chip_heat(2), comp(2), chip_item(IRON, "Iron (NH3)"),
                    chip_item(CU, "Copper (MeOH)")],
                   note=["Nitrogen: air in a vat with 2 freezers", "Methanol: syngas, or hydrogen + carbon dioxide"])
    return B


def render(out):
    B = build()
    img = Image.new("RGBA", (W, 6000), BG + (255,))
    d = ImageDraw.Draw(img)
    M, GAPY = 40, 70
    col2 = (W - 2 * M - 80) // 2
    col3 = (W - 2 * M - 2 * 50) // 3
    y = M

    def place(boxes, widths, xs):
        nonlocal y
        hs = [b.layout(d, w) for b, w in zip(boxes, widths)]
        for b, x, w in zip(boxes, xs, widths):
            b.x, b.y = x, y
        y += max(hs) + GAPY

    cw = 620
    place([B["crude"]], [cw], [(W - cw) // 2])
    place([B["ctower"]], [760], [(W - 760) // 2])
    place([B["feeds"]], [760], [(W - 760) // 2])
    place([B["crack"]], [cw], [(W - cw) // 2])
    place([B["boiler"], B["hx"], B["cool"]], [350, 460, 370], [95, (W - 460) // 2, W - 95 - 370])
    place([B["quench"]], [cw], [(W - cw) // 2])
    place([B["cgtower"]], [cw], [(W - cw) // 2])
    place([B["c2"], B["c3"]], [col2, col2], [M, W - M - col2])
    place([B["ethylene"], B["c4"], B["tail"], B["propylene"]], [330, 390, 310, 300], [40, 400, 820, 1160])
    place([B["fcc"], B["h2"], B["syn"]], [470, 400, 460], [40, 550, 1000])
    place([B["hc"], B["ht"], B["nh3"]], [col3] * 3, [M, M + col3 + 50, M + 2 * (col3 + 50)])

    # arrows
    def down(a, b):
        arrow_path(d, [a.bottom, (a.bottom[0], b.y - 2)])

    def split(a, targets):
        mid = a.bottom[1] + (targets[0].y - a.bottom[1]) / 2
        for t in targets:
            arrow_path(d, [a.bottom, (a.bottom[0], mid), (t.top[0], mid), (t.top[0], t.y - 2)])

    for a, b in (("crude", "ctower"), ("ctower", "feeds"), ("feeds", "crack"), ("crack", "hx"), ("hx", "quench"), ("quench", "cgtower")):
        down(B[a], B[b])
    hx, bo, co, cr = B["hx"], B["boiler"], B["cool"], B["crack"]
    arrow_path(d, [(hx.x, hx.y + 60), (bo.x + bo.w + 2, hx.y + 60)])
    cg, c2, c3 = B["cgtower"], B["c2"], B["c3"]
    split(cg, [c2, c3])
    # butadiene, pygas and tail gas pass between the two splitters
    mid = max(c2.y + c2.h, c3.y + c3.h) + GAPY / 2
    for t in (B["c4"], B["tail"]):
        arrow_path(d, [cg.bottom, (cg.bottom[0], mid), (t.top[0], mid), (t.top[0], t.y - 2)])
    for a, b in ((c2, B["ethylene"]), (c3, B["propylene"])):
        arrow_path(d, [(b.top[0], a.y + a.h), (b.top[0], b.y - 2)])
    t, h, s, n = B["tail"], B["h2"], B["syn"], B["nh3"]
    mid = h.y - GAPY / 2
    arrow_path(d, [t.bottom, (t.bottom[0], mid), (h.top[0], mid), (h.top[0], h.y - 2)])
    arrow_path(d, [(s.x, s.y + 110), (h.x + h.w + 2, s.y + 110)])
    split(h, [B["hc"], B["ht"], n])
    arrow_path(d, [(n.x + n.w - 80, s.y + s.h), (n.x + n.w - 80, n.y - 2)])
    # recycles: up the outside from each splitter to the cracking vat
    amber = (239, 159, 39)
    ry = cr.y + cr.h - 40
    for box, rx, edge, sgn, gas, label in ((c2, 60, cr.x, 1, "ethane", "Ethane back to the furnaces"),
                                           (c3, W - 60, cr.x + cr.w, -1, "tfmg:propane", "Propane back to the furnaces")):
        tip = edge - 2 * sgn
        d.line(((rx, box.y), (rx, ry)), fill=amber, width=3)
        d.line(((rx, ry), (tip - 12 * sgn, ry)), fill=amber, width=3)
        d.polygon([(tip, ry), (tip - 12 * sgn, ry - 8), (tip - 12 * sgn, ry + 8)], fill=amber)
        ty = int(box.y - 150)
        lx = rx + 12 if sgn > 0 else rx - 50 - d.textlength(label, font=F_LABEL)
        img.alpha_composite(G.fluid_icon(gas, 32), (int(lx), ty - 16))
        d.text((lx + 38, ty), label, font=F_LABEL, fill=amber, anchor="lm")

    for b in B.values():
        b.draw(img, d)

    # legend
    ly = y - GAPY + 30
    lx = W / 2 - 330
    for style, label in (("unit", "Big unit of this mod"), ("vat", "TFMG chemical vat"), ("product", "Fluid / product")):
        fill, border, _, _ = STYLES[style]
        d.rounded_rectangle((lx, ly, lx + 26, ly + 26), 5, fill=fill, outline=border, width=2)
        d.text((lx + 38, ly + 1), label, font=F_LEG, fill=(220, 220, 220))
        lx += 240
    img = img.crop((0, 0, W, int(ly + 70))).convert("RGB")
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out, optimize=True)
    print(out, img.size)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tfmg", required=True)
    ap.add_argument("--create", required=True)
    ap.add_argument("--mc", required=True)
    ap.add_argument("-o", "--out", default=str(ROOT / "docs/flowchart.png"))
    a = ap.parse_args()
    G.A = G.Assets(a.tfmg, a.create, a.mc)
    render(Path(a.out))


if __name__ == "__main__":
    main()
