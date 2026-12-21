"""
Simple top-down flowchart of the main refining loop, with game icons for inputs, outputs and requirements.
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


def chip_tower(n):
    ic, _ = G.machine_icon("tfmg:distillation")
    return (ic.resize((24, 24), Image.NEAREST), f"Tower, {n} outputs tall")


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
            h += 10 + 30 * len(self._chip_lines(d))
        if self.note:
            h += 26
        self.h = h + 12
        return self.h

    def _per_row(self):
        return max(1, (self.w - 40) // SLOT)

    def _icon_rows(self, refs):
        return -(-len(refs) // self._per_row())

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
            d.text((x + w / 2, cy + 4), self.note, font=F_SMALL, fill=lcol, anchor="mt")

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
    B = {}
    B["crude"] = Box("product", "Crude oil", [("From pumpjacks", [fl("tfmg:crude_oil")])])
    B["stab"] = Box("vat", "Stabilization vat",
                    [("In", [fl("tfmg:crude_oil")]), ("Out", [fl("stabilized_crude"), fl("associated_gas")])],
                    [chip_vat("any"), chip_heat(1), mixer])
    B["ctower"] = Box("tower", "Crude tower", [("In", [fl("stabilized_crude")])], [chip_tower(5)])
    B["gtower"] = Box("tower", "Gas tower", [("In", [fl("associated_gas")])], [chip_tower(4)],
                      note="LPG also splits here: 2-tall tower -> propane + butane")
    B["fuels"] = Box("product", "Fuel cuts", [("Out", [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"),
                                                       fl("tfmg:naphtha"), fl("tfmg:gasoline")])])
    B["gases"] = Box("product", "Light gases", [("Out", [fl("methane"), fl("ethane"), fl("tfmg:propane"),
                                                         fl("tfmg:butane")])])
    B["crack"] = Box("vat", "Cracking vat",
                     [("Feed (any one)", [fl("ethane"), fl("tfmg:propane"), fl("tfmg:butane"), fl("tfmg:lpg"),
                                          fl("tfmg:naphtha"), fl("tfmg:diesel")]),
                      ("Plus", [fl("steam")]),
                      ("Out", [fl("light_charge_gas"), fl("heavy_charge_gas"), fl("pyrolysis_fuel_oil"),
                               it("tfmgpetro:petroleum_coke")])],
                     [chip_vat("fire"), chip_heat(2), (None, "No mixer!")],
                     note="Steam: water in a vat with Heat 1")
    B["cgtower"] = Box("tower", "Charge gas tower", [("In", [fl("light_charge_gas"), fl("heavy_charge_gas")])],
                       [chip_tower(6)], note="Ethane comes out here and loops back to the cracking vat")
    B["olef"] = Box("product", "Ethylene, propylene",
                    [("Out", [fl("tfmg:ethylene"), fl("tfmg:propylene")]),
                     ("Makes", [fl("tfmg:molten_plastic"), fl("ethylene_glycol"), fl("styrene")])])
    B["c4"] = Box("product", "Butadiene, pygas",
                  [("Out", [fl("butadiene"), fl("pyrolysis_gasoline")]),
                   ("Makes", [it("tfmg:rubber_sheet"), fl("benzene"), fl("toluene"), fl("xylene")])])
    B["tail"] = Box("product", "Tail gas", [("Out", [fl("tail_gas")]), ("Also burns in", [it("minecraft:fire_charge")])])
    B["tail"].rows = [("Out", [fl("tail_gas")])]
    B["tail"].note = "Burns in fireboxes, or goes to PSA"
    B["h2"] = Box("vat", "Hydrogen (PSA vat)",
                  [("In", [fl("tail_gas")]), ("Out", [fl("tfmg:hydrogen"), fl("methane")])],
                  [chip_vat("any"), comp(1), chip_item(LA, "Lapis (PSA)")],
                  note="Or: methane + steam, Heat 2 + nickel ingot / water + 2 electrodes")
    B["boiler"] = Box("product", "Steam power",
                      [("In", [fl("steam")])], [],
                      note="Pipe into a boiler tank with a turbine Steam Export Pipe on it")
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
                   [("In", [fl("nitrogen"), fl("tfmg:carbon_dioxide"), fl("tfmg:hydrogen")]),
                    ("Out", [fl("ammonia"), fl("methanol"), it("tfmg:nitrate_dust")])],
                   [chip_vat("steel"), chip_heat(2), comp(2), chip_item(IRON, "Iron (NH3)"),
                    chip_item(CU, "Copper (MeOH)")],
                   note="Nitrogen: air in a vat with 2 freezers")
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
    place([B["stab"]], [cw], [(W - cw) // 2])
    place([B["ctower"], B["gtower"]], [col2, col2], [M, W - M - col2])
    place([B["fuels"], B["gases"]], [col2, col2], [M, W - M - col2])
    place([B["crack"]], [cw], [(W - cw) // 2])
    place([B["cgtower"]], [cw], [(W - cw) // 2])
    place([B["olef"], B["c4"], B["tail"]], [col3] * 3, [M, M + col3 + 50, M + 2 * (col3 + 50)])
    place([B["boiler"], B["h2"]], [col3 + 120] * 2, [M, W - M - col3 - 120])
    place([B["hc"], B["ht"], B["nh3"]], [col3] * 3, [M, M + col3 + 50, M + 2 * (col3 + 50)])

    # arrows
    def down(a, b):
        arrow_path(d, [a.bottom, (a.bottom[0], b.y - 2)])

    def split(a, targets):
        mid = a.bottom[1] + (targets[0].y - a.bottom[1]) / 2
        for t in targets:
            arrow_path(d, [a.bottom, (a.bottom[0], mid), (t.top[0], mid), (t.top[0], t.y - 2)])

    down(B["crude"], B["stab"])
    split(B["stab"], [B["ctower"], B["gtower"]])
    down(B["ctower"], B["fuels"])
    down(B["gtower"], B["gases"])
    cr = B["crack"]
    midy = cr.y + 60
    arrow_path(d, [B["fuels"].bottom, (B["fuels"].bottom[0], midy), (cr.x - 2, midy)])
    arrow_path(d, [B["gases"].bottom, (B["gases"].bottom[0], midy), (cr.x + cr.w + 2, midy)])
    down(B["crack"], B["cgtower"])
    split(B["cgtower"], [B["olef"], B["c4"], B["tail"]])
    t, h = B["tail"], B["h2"]
    arrow_path(d, [t.bottom, (t.bottom[0], h.y - 2)])
    split(h, [B["hc"], B["ht"], B["nh3"]])
    # ethane recycle: charge gas tower right side back up to cracking vat right side
    cg = B["cgtower"]
    rx = cg.x + cg.w + 60
    ry1, ry2 = cg.y + cg.h / 2, cr.y + cr.h - 40
    amber = (239, 159, 39)
    d.line(((cg.x + cg.w, ry1), (rx, ry1)), fill=amber, width=3)
    d.line(((rx, ry1), (rx, ry2)), fill=amber, width=3)
    d.line(((rx, ry2), (cr.x + cr.w + 14, ry2)), fill=amber, width=3)
    d.polygon([(cr.x + cr.w + 2, ry2), (cr.x + cr.w + 14, ry2 - 8), (cr.x + cr.w + 14, ry2 + 8)], fill=amber)
    img.alpha_composite(G.fluid_icon("ethane", 32), (int(rx + 12), int((ry1 + ry2) / 2 - 30)))
    d.text((rx + 50, (ry1 + ry2) / 2 - 22), "Ethane recycle", font=F_LABEL, fill=amber)

    for b in B.values():
        b.draw(img, d)

    # legend
    ly = y - GAPY + 30
    lx = W / 2 - 330
    for style, label in (("vat", "Chemical vat"), ("tower", "Distillation tower"), ("product", "Fluid / product")):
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
