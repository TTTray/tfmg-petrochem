"""
Simple top-down flowchart of the main refining loop in the big units of this mod, oil and gas.
  python3 tools/gen_flow.py --tfmg <jar> --create <jar> --mc <client jar> [-o docs/flowchart.png]
"""
import argparse
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).parent))
import gen_chart as G  # noqa: E402
import flow_art  # noqa: E402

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
ART, CUT = 104, 112  # room for the picture on the left of a box and for the cutaway on its right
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
    def __init__(self, style, title, rows=(), needs=(), note=None, art=None, cut=None):
        """art: a machine of flow_art, or two. cut: (layers, what they look like, feed, cooling, products from below) for the cutaway of a tower."""
        self.art, self.cut = [art] if isinstance(art, str) else list(art or ()), cut
        self.left, self.right = ART if self.art else 0, CUT if cut else ART // 2 if self.art else 0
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
        self.h = max(h + 12, 250 if self.cut else 190 if self.art else 0)
        return self.h

    def inner(self):
        return self.w - self.left - self.right - 24

    def _per_row(self):
        return max(1, self.inner() // SLOT)

    def _icon_rows(self, refs):
        return -(-len(refs) // self._per_row())

    def _note_lines(self, d):
        notes = [self.note] if isinstance(self.note, str) else self.note
        return [ln for n in notes for ln in G.wrap(n, F_SMALL, self.inner() - 16, d)]

    def _chip_lines(self, d):
        lines, cur, cw = [], [], 0
        for ic, text in self.needs:
            wdt = 30 + d.textlength(text, font=F_CHIP) + 22
            if cur and cw + wdt > self.inner() - (28 if self.cut else 0):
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
        self._pictures(img, d, lcol)
        x, w = x + self.left, w - self.left - self.right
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
                cx = x + (w - lw - (28 if self.cut else 0)) / 2
                for ic, text in line:
                    if ic is not None:
                        img.alpha_composite(ic, (int(cx), int(cy)))
                    d.text((cx + 30, cy + 2), text, font=F_CHIP, fill=tcol)
                    cx += 30 + d.textlength(text, font=F_CHIP) + 22
                cy += 30
        if self.note:
            for i, ln in enumerate(self._note_lines(d)):
                d.text((x + w / 2, cy + 4 + i * 18), ln, font=F_SMALL, fill=lcol, anchor="mt")

    def _pictures(self, img, d, lcol):
        """The machine at the left edge, standing on the floor of the box, and the cutaway at the right one."""
        floor, each = self.y + self.h - 14, (self.h - 74) // max(1, len(self.art))
        for i, name in enumerate(reversed(self.art)):
            im = flow_art.machine(name, ART - 8, each - 6)
            img.alpha_composite(im, (int(self.x + 12 + (ART - 8 - im.width) / 2), int(floor - i * each - im.height)))
        if not self.cut:
            return
        layers, look, feed, cool, outs = self.cut
        x0, x1, y0, y1 = self.x + self.w - CUT + 8, self.x + self.w - 50, self.y + 64, floor - 4
        steel, dark = (150, 156, 162), (35, 39, 42)
        d.rounded_rectangle((x0, y0, x1, y1), 12, fill=dark, outline=steel, width=3)
        d.rectangle((x0 - 4, y1 - 2, x1 + 4, y1 + 3), fill=steel)
        # the trays between the lowest and the highest output; many of them are drawn close together, and their number stands under the picture
        lo, hi = y1 - 24, y0 + 22
        for i in range(layers):
            ty = lo - (lo - hi) * (i + 1) / (layers + 1)
            if look == "trays":
                d.line((x0 + 5, ty, x1 - 5, ty), fill=(214, 122, 92), width=2)
            elif look == "spray":
                for sx in range(int(x0) + 9, int(x1) - 5, 9):
                    d.line((sx, ty, sx - 3, ty + 7), fill=(110, 176, 232), width=2)
                    d.line((sx, ty, sx + 3, ty + 7), fill=(110, 176, 232), width=2)
            else:
                d.rectangle((x0 + 5, ty - 7, x1 - 5, ty + 7), fill=(150, 126, 74))
                for sx in range(int(x0) + 7, int(x1) - 8, 7):
                    d.line((sx, ty + 6, sx + 6, ty - 6), fill=(196, 168, 104), width=1)
        for i, out in enumerate(outs):
            oy = lo + 8 - (lo + 8 - hi + 10) * i / max(1, len(outs) - 1)
            d.line((x1 - 1, oy, x1 + 12, oy), fill=steel, width=5)
            img.alpha_composite(icon_of(out, 24), (int(x1 + 13), int(oy - 13)))
        for ref, oy in ((feed, y1 - 14), (cool, y1 - 40)):
            if ref:
                d.line((x0 - 9, oy, x0 + 1, oy), fill=steel, width=5)
                img.alpha_composite(icon_of(ref, 20), (int(x0 - 28), int(oy - 11)))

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
    layers = lambda n, what="Trays": (None, f"{n} layers of {what}")  # noqa: E731
    size, motor = (None, "3 x 3, 4 x 4 or 5 x 5"), (None, "Motor")
    water, cold = (G.fluid_icon("minecraft:water", 22), "Cooling water"), (G.fluid_icon("chilled_coolant", 22), "Chilled coolant")
    U, P = "unit", "product"
    return {
        "crude": Box(P, "Crude oil", [("From pumpjacks or your own wells", [fl("tfmg:crude_oil")])]),
        "stab": Box(U, "Stabilizer, if you like", [("Out, bottom to top", [fl("stabilized_crude"), fl("associated_gas")])],
                    [(None, "3 x 3 is enough"), layers(4), (None, "2 outputs"), (None, "Burners"), water, motor], note="Lets the gas out first: a fifth more out of the same crude", art="stab", cut=(4, "trays", fl("tfmg:crude_oil"), fl("minecraft:water"), [fl('stabilized_crude'), fl('associated_gas')])),
        "ctower": Box(U, "Crude tower", [("In", [fl("stabilized_crude")]), ("Out, bottom to top", [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:naphtha"), fl("tfmg:gasoline")])],
                      [layers(4), (None, "5 outputs"), water, motor], note="Or raw crude and 6 outputs: then LPG leaves at the top", art="crude", cut=(4, "trays", fl("stabilized_crude"), fl("minecraft:water"), [fl('tfmg:heavy_oil'), fl('tfmg:diesel'), fl('tfmg:kerosene'), fl('tfmg:naphtha'), fl('tfmg:gasoline')])),
        "agas": Box(U, "Associated gas tower", [("In", [fl("associated_gas")]), ("Out, bottom to top", [fl("tfmg:butane"), fl("tfmg:propane"), fl("ethane"), fl("methane")])],
                    [layers(4), (None, "4 outputs"), water, motor], note="Methane is fuel for the furnaces", art="agas", cut=(4, "trays", fl("associated_gas"), fl("minecraft:water"), [fl('tfmg:butane'), fl('tfmg:propane'), fl('ethane'), fl('methane')])),
        "feeds": Box(P, "What you can crack", [("Any one", [fl("ethane"), fl("tfmg:propane"), fl("tfmg:butane"), fl("tfmg:lpg"), fl("tfmg:naphtha"), fl("tfmg:diesel")])],
                     note="Light feeds make more ethylene, heavy ones more propylene and butadiene"),
        "crack": Box(U, "Cabin Furnaces, as many as you like in a row", [("Out", [fl("hot_light_charge_gas"), fl("hot_heavy_charge_gas")])],
                     [(None, "Fuel: diesel, natural gas, tail gas"), water, motor], art="furnace"),
        "hx": Box(U, "Heat Exchanger, if you like", [("Out", [fl("tempered_light_charge_gas"), fl("steam")])], [water], note="Waste heat makes steam", art="exchanger"),
        "steam": Box(P, "Steam power", [("In", [fl("steam")])], [], note=["Steam Export Pipe on a large tank of steam,", "then a turbine of Create: Massive Turbines"]),
        "cool": Box(U, "Cooling", [("Out", [fl("minecraft:water"), fl("chilled_coolant")])], [(None, "Cooling Tower: water"), (None, "Chiller: coolant")], note="Two closed loops", art=("cooling", "chiller")),
        "quench": Box(U, "Quench tower", [("Out", [fl("light_charge_gas"), fl("heavy_charge_gas"), fl("pyrolysis_fuel_oil")])], [size, layers(6, "Spray Rings"), water, motor], note="One for all furnaces", art="quench", cut=(6, "spray", fl("tempered_light_charge_gas"), fl("minecraft:water"), [fl('pyrolysis_fuel_oil'), fl('light_charge_gas')])),
        "cg": Box(U, "Charge gas tower", [("Out, bottom to top", [fl("pyrolysis_gasoline"), fl("butadiene"), fl("c3_cut"), fl("c2_cut"), fl("tail_gas")])], [size, layers(14), cold, motor], art="cg", cut=(14, "trays", fl("light_charge_gas"), fl("chilled_coolant"), [fl('pyrolysis_gasoline'), fl('butadiene'), fl('c3_cut'), fl('c2_cut'), fl('tail_gas')])),
        "c2": Box(U, "C2 splitter", [("In", [fl("c2_cut")]), ("Out, bottom to top", [fl("ethane"), fl("tfmg:ethylene")])], [layers(20), cold, motor], art="c2", cut=(20, "trays", fl("c2_cut"), fl("chilled_coolant"), [fl('ethane'), fl('tfmg:ethylene')])),
        "c3": Box(U, "C3 splitter", [("In", [fl("c3_cut")]), ("Out, bottom to top", [fl("tfmg:propane"), fl("tfmg:propylene")])], [layers(24), cold, motor], art="c3", cut=(24, "trays", fl("c3_cut"), fl("chilled_coolant"), [fl('tfmg:propane'), fl('tfmg:propylene')])),
        "ethylene": Box(P, "Ethylene", [("Out", [fl("tfmg:ethylene")])]),
        "c4": Box(P, "Butadiene, pygas", [("Out", [fl("butadiene"), fl("pyrolysis_gasoline")])]),
        "tail": Box(P, "Tail gas", [("Out", [fl("tail_gas")])], note="Burn it in the furnaces or in a Flare"),
        "propylene": Box(P, "Propylene", [("Out", [fl("tfmg:propylene")])]),
        "well": Box(P, "Raw gas", [("From your own wells", [fl("raw_gas")])]),
        "sep": Box(U, "Gas Separator", [("Out", [fl("sour_gas"), fl("condensate"), fl("produced_water")])], art="separator"),
        "amine": Box(U, "Amine Tower", [("Out, bottom to top", [fl("tfmg:carbon_dioxide"), fl("hydrogen_sulfide"), fl("sweet_gas")])], [layers(5, "Packing"), (G.fluid_icon("amine_solution", 22), "Amine solution, once"), (G.fluid_icon("steam", 22), "Steam")], art="amine", cut=(5, "packing", fl("sour_gas"), fl('steam'), [fl('tfmg:carbon_dioxide'), fl('hydrogen_sulfide'), fl('sweet_gas')])),
        "treat": Box(U, "Water Treatment", [("In", [fl("produced_water")]), ("Out", [fl("minecraft:water")])], [motor], art="treatment"),
        "glycol": Box(U, "Glycol Tower", [("Out, bottom to top", [fl("minecraft:water"), fl("natural_gas")])], [layers(4, "Drying Packing"), (G.fluid_icon("ethylene_glycol", 22), "Glycol, once"), (G.fluid_icon("steam", 22), "Steam")], art="glycol", cut=(4, "packing", fl("sweet_gas"), fl('steam'), [fl('minecraft:water'), fl('natural_gas')])),
        "gas": Box(P, "Natural gas", [("Out", [fl("natural_gas")])], note="Fuel for the furnaces"),
        "expand": Box(U, "Turboexpander", [("Out", [fl("cold_gas")])], [], note="Cools the gas and gives rotation back", art="expander"),
        "gtower": Box(U, "Gas tower", [("Out, bottom to top", [fl("tfmg:butane"), fl("tfmg:propane"), fl("ethane"), fl("methane")])], [layers(9), cold, motor],
                      note=["Ethane, propane and butane go to the furnaces", "Methane goes on to the cold box"], art="agas", cut=(9, "trays", fl("cold_gas"), fl("chilled_coolant"), [fl('tfmg:butane'), fl('tfmg:propane'), fl('ethane'), fl('methane')])),
        "box": Box(U, "Cold Box", [("Out", [fl("lng")])], [cold, (G.fluid_icon("mixed_refrigerant", 22), "Mixed refrigerant, once"), motor], note="Ten of gas make one of LNG", art="coldbox"),
        "vap": Box(U, "LNG Vaporizer", [("In", [fl("lng")]), ("Out", [fl("methane")])], [], note="Turns it back into gas", art="vaporizer"),
    }


def render(out):
    B = build()
    img = Image.new("RGBA", (W, 7000), BG + (255,))
    d = ImageDraw.Draw(img)
    M, GAPY = 40, 64
    y = M
    mid = lambda w: (W - w) // 2  # noqa: E731

    def place(names, widths, xs):
        nonlocal y
        hs = [B[b].layout(d, w) for b, w in zip(names, widths)]
        for b, x, w in zip(names, xs, widths):
            B[b].x, B[b].y = x, y
        y += max(hs) + GAPY

    def heading(text):
        nonlocal y
        d.text((W / 2, y), text, font=F_TITLE, fill=(255, 255, 255), anchor="mt")
        y += 56

    half = (W - 2 * M - 80) // 2
    heading("Oil to ethylene")
    place(["crude"], [620], [mid(620)])
    place(["stab"], [820], [mid(820)])
    place(["ctower", "agas"], [half, half], [M, W - M - half])
    place(["feeds"], [620], [mid(620)])
    place(["crack"], [700], [mid(700)])
    place(["steam", "hx", "cool"], [350, 460, 370], [95, mid(460), W - 95 - 370])
    place(["quench"], [760], [mid(760)])
    place(["cg"], [760], [mid(760)])
    place(["c2", "c3"], [half, half], [M, W - M - half])
    place(["ethylene", "c4", "tail", "propylene"], [300, 340, 340, 300], [40, 390, 780, 1160])
    y += 30
    heading("Gas plant and LNG")
    place(["well"], [480], [mid(480)])
    place(["sep"], [560], [mid(560)])
    place(["treat", "amine"], [340, 680], [M, mid(680)])
    place(["glycol"], [680], [mid(680)])
    place(["gas"], [480], [mid(480)])
    place(["expand", "gtower", "box"], [330, 620, 370], [M, 420, W - M - 370])
    place(["vap"], [370], [W - M - 370])

    def down(a, b):
        a, b = B[a], B[b]
        arrow_path(d, [a.bottom, (a.bottom[0], b.y - 2)])

    def side(a, b):
        """From one box to the next one in its row, at the same height."""
        a, b = B[a], B[b]
        h = max(a.y, b.y) + min(a.h, b.h) / 2
        arrow_path(d, [(a.x, h), (b.x + b.w + 2, h)] if b.x < a.x else [(a.x + a.w, h), (b.x - 2, h)])

    def split(a, names):
        a = B[a]
        m = a.bottom[1] + (B[names[0]].y - a.bottom[1]) / 2
        for t in names:
            t = B[t]
            arrow_path(d, [a.bottom, (a.bottom[0], m), (t.top[0], m), (t.top[0], t.y - 2)])

    for a, b in (("crude", "stab"), ("feeds", "crack"), ("crack", "hx"), ("hx", "quench"), ("quench", "cg"), ("well", "sep"), ("sep", "amine"), ("amine", "glycol"), ("glycol", "gas")):
        down(a, b)
    side("hx", "steam")
    side("expand", "gtower")
    side("gtower", "box")
    down("box", "vap")
    split("cg", ["c2", "c3"])
    split("stab", ["ctower", "agas"])
    f = B["feeds"]
    for t, edge in ((B["ctower"], f.x - 2), (B["agas"], f.x + f.w + 2)):
        arrow_path(d, [(t.top[0], t.y + t.h), (t.top[0], f.y + f.h / 2), (edge, f.y + f.h / 2)])
    c2, c3, cg, cr = B["c2"], B["c3"], B["cg"], B["crack"]
    m = max(c2.y + c2.h, c3.y + c3.h) + GAPY / 2
    for t in ("c4", "tail"):
        t = B[t]
        arrow_path(d, [cg.bottom, (cg.bottom[0], m), (t.top[0], m), (t.top[0], t.y - 2)])
    for a, b in ((c2, B["ethylene"]), (c3, B["propylene"])):
        arrow_path(d, [(b.top[0], a.y + a.h), (b.top[0], b.y - 2)])
    s, t = B["sep"], B["treat"]
    arrow_path(d, [(s.x, s.y + s.h / 2), (t.top[0], s.y + s.h / 2), (t.top[0], t.y - 2)])
    g, e = B["gas"], B["expand"]
    arrow_path(d, [(g.x, g.y + g.h / 2), (e.top[0], g.y + g.h / 2), (e.top[0], e.y - 2)])
    # what goes round: up the outside from each splitter to the furnaces
    amber, ry = (239, 159, 39), cr.y + cr.h - 40
    for box, rx, edge, sgn, gas, label in ((c2, 60, cr.x, 1, "ethane", "Ethane back to the furnaces"), (c3, W - 60, cr.x + cr.w, -1, "tfmg:propane", "Propane back to the furnaces")):
        tip, ty = edge - 2 * sgn, int(cg.y + cg.h - 30)
        d.line(((rx, box.y), (rx, ry)), fill=amber, width=3)
        d.line(((rx, ry), (tip - 12 * sgn, ry)), fill=amber, width=3)
        d.polygon([(tip, ry), (tip - 12 * sgn, ry - 8), (tip - 12 * sgn, ry + 8)], fill=amber)
        lx = rx + 12 if sgn > 0 else rx - 50 - d.textlength(label, font=F_LABEL)
        img.alpha_composite(G.fluid_icon(gas, 32), (int(lx), ty - 16))
        d.text((lx + 38, ty), label, font=F_LABEL, fill=amber, anchor="lm")
    for b in B.values():
        b.draw(img, d)

    ly, lx = y - GAPY + 30, W / 2 - 250
    for style, label in (("unit", "Big unit"), ("product", "Fluid / product")):
        fill, border, _, _ = STYLES[style]
        d.rounded_rectangle((lx, ly, lx + 26, ly + 26), 5, fill=fill, outline=border, width=2)
        d.text((lx + 38, ly + 1), label, font=F_LEG, fill=(220, 220, 220))
        lx += 260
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
