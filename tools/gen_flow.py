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
F_SUB = ImageFont.truetype(FONT_B, 21)
F_BIG = ImageFont.truetype(FONT_B, 40)
F_HUGE = ImageFont.truetype(FONT_B, 56)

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

    def _slot(self, refs):
        """How wide each thing in this row may be: up to six stay beside each other, a little closer if they must."""
        return min(SLOT, max(64, self.inner() // len(refs))) if len(refs) <= 6 else SLOT

    def _icon_rows(self, refs):
        return -(-len(refs) // max(1, self.inner() // self._slot(refs)))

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
            slot = self._slot(refs)
            per = max(1, self.inner() // slot)
            for r0 in range(0, len(refs), per):
                chunk = refs[r0:r0 + per]
                total = len(chunk) * slot
                sx = x + (w - total) / 2
                for i, ref in enumerate(chunk):
                    if isinstance(ref, tuple) and len(ref) == 3:
                        ref, qty = ref[:2], ref[2]
                    else:
                        qty = None
                    cx = sx + i * slot + slot / 2
                    img.alpha_composite(icon_of(ref), (int(cx - ICON / 2), int(cy)))
                    lines = G.wrap(name_of(ref) + (f" {qty}" if qty else ""), F_SMALL, slot - 4, d)[:2]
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


def arrow_path(d, pts, color=ARROW, width=3):
    (x1, y1), (x2, y2) = pts[-2], pts[-1]
    n = 8 + width
    if x1 == x2:
        s = 1 if y2 > y1 else -1
        end, head = (x2, y2 - n * s), [(x2, y2), (x2 - n * .7, y2 - (n + 1) * s), (x2 + n * .7, y2 - (n + 1) * s)]
    else:
        s = 1 if x2 > x1 else -1
        end, head = (x2 - n * s, y2), [(x2, y2), (x2 - (n + 1) * s, y2 - n * .7), (x2 - (n + 1) * s, y2 + n * .7)]
    d.line([*pts[:-1], end], fill=color, width=width, joint="curve")
    d.polygon(head, fill=color)


def build():
    layers = lambda n, what="Trays": (None, f"{n} layers of {what}")  # noqa: E731
    size, motor = (None, "3 x 3, 4 x 4 or 5 x 5"), (None, "Motor")
    water, cold = (G.fluid_icon("minecraft:water", 22), "Cooling water"), (G.fluid_icon("chilled_coolant", 22), "Chilled coolant")
    U, P = "unit", "product"
    return {
        "crude": Box(P, "Crude oil", [("From pumpjacks or your own wells", [fl("tfmg:crude_oil")])]),
        "stab": Box(U, "1. Stabilizer", [("Out, bottom to top", [fl("stabilized_crude"), fl("associated_gas")])],
                    [(None, "3 x 3 is enough"), layers(4), (None, "2 outputs"), (None, "Burners"), water, motor], note="Lets the gas out first: a fifth more out of the same crude", art="stab", cut=(4, "trays", fl("tfmg:crude_oil"), fl("minecraft:water"), [fl('stabilized_crude'), fl('associated_gas')])),
        "ctower": Box(U, "2. Crude tower", [("In", [fl("stabilized_crude")]), ("Out, bottom to top", [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:naphtha"), fl("tfmg:gasoline")])],
                      [layers(4), (None, "5 outputs"), water, motor], note="Burners under it. 5 x 5 takes all of one stabilizer", art="crude", cut=(4, "trays", fl("stabilized_crude"), fl("minecraft:water"), [fl('tfmg:heavy_oil'), fl('tfmg:diesel'), fl('tfmg:kerosene'), fl('tfmg:naphtha'), fl('tfmg:gasoline')])),
        "agas": Box(U, "3. Associated gas tower", [("In", [fl("associated_gas")]), ("Out, bottom to top", [fl("tfmg:butane"), fl("tfmg:propane"), fl("ethane"), fl("methane")])],
                    [layers(4), (None, "4 outputs"), (None, "Burners"), water, motor], art="agas", cut=(4, "trays", fl("associated_gas"), fl("minecraft:water"), [fl('tfmg:butane'), fl('tfmg:propane'), fl('ethane'), fl('methane')])),
        "pre": Box(U, "1. Crude preheater: a Heat Exchanger", [("In", [fl("tfmg:crude_oil"), fl("steam")]), ("Out", [fl("preheated_crude_oil"), fl("minecraft:water")])], [(None, "Half as much steam as crude")],
                   note="The steam comes from the cracking unit", art="exchanger"),
        "heater": Box(U, "2. Crude heater: a Cabin Furnace", [("In", [fl("preheated_crude_oil")]), ("Out", [fl("hot_crude_oil")])], [(None, "Fuel"), motor],
                      note=["40 mB per tick for each section, and no water", "Preheated crude takes a third less fuel than cold"], art="furnace"),
        "htower": Box(U, "3. Crude tower on hot crude", [("In", [fl("hot_crude_oil")]), ("Out, bottom to top", [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:naphtha"), fl("tfmg:gasoline"), fl("tfmg:lpg")])],
                      [layers(4), (None, "6 outputs"), water, motor], note="Twice as fast, and no burners", art="crude",
                      cut=(4, "trays", fl("hot_crude_oil"), fl("minecraft:water"), [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:naphtha"), fl("tfmg:gasoline"), fl("tfmg:lpg")])),
        "fuels": Box(P, "Fuels", [("Out", [fl("tfmg:heavy_oil"), fl("tfmg:diesel"), fl("tfmg:kerosene"), fl("tfmg:gasoline")])], note="Burn, keep or sell them"),
        "tocrack": Box(P, "To the cracking unit", [("Feed", [fl("ethane"), fl("tfmg:propane"), fl("tfmg:butane"), fl("tfmg:lpg"), fl("tfmg:naphtha")])], note="Ethane only if you stabilize, LPG only if you do not"),
        "fuelgas": Box(P, "Fuel gas", [("Out", [fl("methane")])], note="For the furnaces"),
        "feeds": Box(P, "What you can crack", [("Any one", [fl("ethane"), fl("tfmg:propane"), fl("tfmg:butane"), fl("tfmg:lpg"), fl("tfmg:naphtha"), fl("tfmg:diesel")])],
                     note="Light feeds make more ethylene, heavy ones more propylene and butadiene"),
        "crack": Box(U, "1. Cabin Furnaces, as many as you like in a row", [("Out", [fl("hot_light_charge_gas"), fl("hot_heavy_charge_gas")])],
                     [(None, "Fuel: diesel, natural gas, tail gas"), water, motor], note="Steam instead of water saves a fifth of the fuel", art="furnace"),
        "hx": Box(U, "2. Heat Exchanger", [("Out", [fl("tempered_light_charge_gas"), fl("steam")])], [water], note="Waste heat makes steam", art="exchanger"),
        "steam": Box(P, "Steam", [("Out", [fl("steam")])], [], note=["For the crude preheater, the furnaces,", "the gas unit, and turbines of", "Create: Massive Turbines"]),
        "cool": Box(U, "Cooling", [("Out", [fl("minecraft:water"), fl("chilled_coolant")])], [(None, "Cooling Tower: water"), (None, "Chiller: coolant")], note="Two closed loops", art=("cooling", "chiller")),
        "quench": Box(U, "3. Quench tower", [("Out", [fl("light_charge_gas"), fl("heavy_charge_gas"), fl("pyrolysis_fuel_oil")])], [size, layers(6, "Spray Rings"), water, motor], note="One for all furnaces", art="quench", cut=(6, "spray", fl("tempered_light_charge_gas"), fl("minecraft:water"), [fl('pyrolysis_fuel_oil'), fl('light_charge_gas')])),
        "cg": Box(U, "4. Charge gas tower", [("Out, bottom to top", [fl("pyrolysis_gasoline"), fl("butadiene"), fl("c3_cut"), fl("c2_cut"), fl("tail_gas")])], [size, layers(14), cold, motor], art="cg", cut=(14, "trays", fl("light_charge_gas"), fl("chilled_coolant"), [fl('pyrolysis_gasoline'), fl('butadiene'), fl('c3_cut'), fl('c2_cut'), fl('tail_gas')])),
        "c2": Box(U, "5. C2 splitter", [("In", [fl("c2_cut")]), ("Out, bottom to top", [fl("ethane"), fl("tfmg:ethylene")])], [layers(20), cold, motor], art="c2", cut=(20, "trays", fl("c2_cut"), fl("chilled_coolant"), [fl('ethane'), fl('tfmg:ethylene')])),
        "c3": Box(U, "6. C3 splitter", [("In", [fl("c3_cut")]), ("Out, bottom to top", [fl("tfmg:propane"), fl("tfmg:propylene")])], [layers(24), cold, motor], art="c3", cut=(24, "trays", fl("c3_cut"), fl("chilled_coolant"), [fl('tfmg:propane'), fl('tfmg:propylene')])),
        "ethylene": Box(P, "Ethylene", [("Out", [fl("tfmg:ethylene")])]),
        "c4": Box(P, "Butadiene, pygas", [("Out", [fl("butadiene"), fl("pyrolysis_gasoline")])]),
        "tail": Box(P, "Tail gas", [("Out", [fl("tail_gas")])], note="Burn it in the furnaces or in a Flare"),
        "propylene": Box(P, "Propylene", [("Out", [fl("tfmg:propylene")])]),
        "well": Box(P, "Raw gas", [("From your own wells", [fl("raw_gas")])]),
        "sep": Box(U, "1. Gas Separator", [("Out", [fl("sour_gas"), fl("condensate"), fl("produced_water")])], art="separator"),
        "amine": Box(U, "2. Amine Tower", [("Out, bottom to top", [fl("tfmg:carbon_dioxide"), fl("hydrogen_sulfide"), fl("sweet_gas")])], [layers(5, "Packing"), (G.fluid_icon("amine_solution", 22), "Amine solution, once"), (G.fluid_icon("steam", 22), "Steam")], art="amine", cut=(5, "packing", fl("sour_gas"), fl('steam'), [fl('tfmg:carbon_dioxide'), fl('hydrogen_sulfide'), fl('sweet_gas')])),
        "treat": Box(U, "Water Treatment", [("In", [fl("produced_water")]), ("Out", [fl("minecraft:water")])], [motor], art="treatment"),
        "glycol": Box(U, "3. Glycol Tower", [("Out, bottom to top", [fl("minecraft:water"), fl("natural_gas")])], [layers(4, "Drying Packing"), (G.fluid_icon("ethylene_glycol", 22), "Glycol, once"), (G.fluid_icon("steam", 22), "Steam")], art="glycol", cut=(4, "packing", fl("sweet_gas"), fl('steam'), [fl('minecraft:water'), fl('natural_gas')])),
        "gas": Box(P, "Natural gas", [("Out", [fl("natural_gas")])], note="Fuel for the furnaces"),
        "expand": Box(U, "4. Turboexpander", [("Out", [fl("cold_gas")])], [], note="Cools the gas and gives rotation back", art="expander"),
        "gtower": Box(U, "5. Gas tower", [("Out, bottom to top", [fl("tfmg:butane"), fl("tfmg:propane"), fl("ethane"), fl("methane")])], [layers(9), cold, motor],
                      note="Methane goes on to the cold box", art="agas", cut=(9, "trays", fl("cold_gas"), fl("chilled_coolant"), [fl('tfmg:butane'), fl('tfmg:propane'), fl('ethane'), fl('methane')])),
        "box": Box(U, "6. Cold Box", [("Out", [fl("lng")])], [cold, (G.fluid_icon("mixed_refrigerant", 22), "Mixed refrigerant, once"), motor], note="Ten of gas make one of LNG", art="coldbox"),
        "cond": Box(U, "Condensate tower", [("In", [fl("condensate")]), ("Out, bottom to top", [fl("tfmg:naphtha"), fl("tfmg:gasoline"), fl("tfmg:lpg")])], [layers(4), (None, "3 outputs"), (None, "Burners"), water, motor], art="stab"),
        "tocrack2": Box(P, "To the cracking unit", [("Feed", [fl("ethane"), fl("tfmg:propane"), fl("tfmg:butane")])]),
        "vap": Box(U, "7. LNG Vaporizer", [("In", [fl("lng")]), ("Out", [fl("methane")])], [], note="Turns it back into gas", art="vaporizer"),
    }


AMBER, STEAM, GAS = (239, 159, 39), (196, 214, 224), (78, 178, 190)
M, GAPY, HALF = 40, 64, (W - 2 * 40 - 80) // 2


class Chart:
    """One unit of the refinery, drawn into a strip of the picture that begins at x0."""
    def __init__(self, img, d, x0=0, y0=40):
        self.img, self.d, self.x0, self.y, self.B = img, d, x0, y0, build()
        self.used = []

    def heading(self, text, size=F_TITLE, color=(255, 255, 255), x=None, w=None):
        self.d.text((self.x0 + (W / 2 if x is None else x + w / 2), self.y), text, font=size, fill=color, anchor="mt")

    def place(self, *boxes):
        """(name, x, width) beside each other; x None puts it in the middle."""
        h = 0
        for name, x, w in boxes:
            b = self.B[name]
            h = max(h, b.layout(self.d, w))
            b.x, b.y = self.x0 + ((W - w) // 2 if x is None else x), self.y
            self.used.append(b)
        self.y += h + GAPY

    def line(self, pts, color=ARROW):
        arrow_path(self.d, pts, color)

    def down(self, *names):
        for a, b in zip(names, names[1:]):
            a, b = self.B[a], self.B[b]
            self.line([a.bottom, (a.bottom[0], b.y - 2)])

    def side(self, a, b):
        a, b = self.B[a], self.B[b]
        h = max(a.y, b.y) + min(a.h, b.h) / 2
        self.line([(a.x, h), (b.x + b.w + 2, h)] if b.x < a.x else [(a.x + a.w, h), (b.x - 2, h)])

    def split(self, a, *names, at=None):
        a = self.B[a]
        m = at or a.bottom[1] + (min(self.B[n].y for n in names) - a.bottom[1]) / 2
        for t in names:
            t = self.B[t]
            self.line([a.bottom, (a.bottom[0], m), (t.top[0], m), (t.top[0], t.y - 2)])

    def finish(self):
        for b in self.used:
            b.draw(self.img, self.d)
        return self.y


def crude_unit(c):
    c.heading("Crude unit", F_BIG)
    c.y += 70
    c.place(("crude", None, 620))
    R = W - M - HALF
    c.heading("A: stabilize it, a fifth more product", F_SUB, AMBER, M, HALF)
    c.heading("B: preheat it, twice as fast", F_SUB, AMBER, R, HALF)
    c.y += 44
    top = c.y
    c.place(("stab", M, HALF))
    c.place(("ctower", M + 50, HALF - 50))
    c.place(("agas", M + 50, HALF - 50))
    left, c.y = c.y, top
    c.place(("pre", R, HALF))
    c.place(("heater", R, HALF))
    c.place(("htower", R, HALF))
    c.y = max(left, c.y) + 20
    c.place(("fuels", M, 440), ("tocrack", None, 500), ("fuelgas", W - M - 380, 380))
    B, k = c.B, c.B["crude"]
    for t in ("stab", "pre"):
        t = B[t]
        c.d.line(((k.x if t.top[0] < k.x else k.x + k.w, k.y + k.h / 2), (t.top[0], k.y + k.h / 2), (t.top[0], t.y - 54)), fill=ARROW, width=3)
        c.line([(t.top[0], t.y - 16), (t.top[0], t.y - 2)])
    c.down("pre", "heater", "htower")
    s, t, g = B["stab"], B["ctower"], B["agas"]
    c.line([(t.top[0], s.y + s.h), (t.top[0], t.y - 2)])
    x = c.x0 + M + 18
    c.line([(x, s.y + s.h), (x, g.y + g.h / 2), (g.x - 2, g.y + g.h / 2)])
    # all products come together above the last row
    bus = B["fuels"].y - 44
    for a in (g, B["htower"]):
        c.d.line((a.bottom, (a.bottom[0], bus)), fill=ARROW, width=3)
    r0 = c.x0 + W / 2
    c.d.line(((t.x + t.w, t.y + t.h / 2), (r0 - 14, t.y + t.h / 2)), fill=ARROW, width=3)
    c.d.line(((r0 - 14, t.y + t.h / 2), (r0 - 14, bus)), fill=ARROW, width=3)
    ends = [B[n].top[0] for n in ("fuels", "tocrack", "fuelgas")]
    c.d.line(((min(ends), bus), (max(ends), bus)), fill=ARROW, width=3)
    for n in ("fuels", "tocrack", "fuelgas"):
        c.line([(B[n].top[0], bus), (B[n].top[0], B[n].y - 2)])
    return c.finish()


def cracking_unit(c):
    c.heading("Cracking unit", F_BIG)
    c.y += 70
    c.place(("feeds", None, 620))
    c.place(("crack", None, 760))
    c.place(("steam", 95, 350), ("hx", None, 460), ("cool", W - 95 - 370, 370))
    c.place(("quench", None, 760))
    c.place(("cg", None, 760))
    c.place(("c2", M, HALF), ("c3", W - M - HALF, HALF))
    c.place(("ethylene", 40, 300), ("c4", 390, 340), ("tail", 780, 340), ("propylene", 1160, 300))
    c.down("feeds", "crack", "hx", "quench", "cg")
    c.side("hx", "steam")
    c.split("cg", "c2", "c3")
    B = c.B
    c2, c3, cg, cr = B["c2"], B["c3"], B["cg"], B["crack"]
    c.split("cg", "c4", "tail", at=max(c2.y + c2.h, c3.y + c3.h) + GAPY / 2)
    for a, b in ((c2, B["ethylene"]), (c3, B["propylene"])):
        c.line([(b.top[0], a.y + a.h), (b.top[0], b.y - 2)])
    # what goes round: up the outside from each splitter to the furnaces
    ry, d = cr.y + cr.h - 40, c.d
    for box, rx, edge, sgn, gas, label in ((c2, c.x0 + 60, cr.x, 1, "ethane", "Ethane back to the furnaces"), (c3, c.x0 + W - 60, cr.x + cr.w, -1, "tfmg:propane", "Propane back to the furnaces")):
        ty = int(cg.y + cg.h - 30)
        c.line([(rx, box.y), (rx, ry), (edge - 2 * sgn, ry)], AMBER)
        lx = rx + 12 if sgn > 0 else rx - 50 - d.textlength(label, font=F_LABEL)
        c.img.alpha_composite(G.fluid_icon(gas, 32), (int(lx), ty - 16))
        d.text((lx + 38, ty), label, font=F_LABEL, fill=AMBER, anchor="lm")
    return c.finish()


def gas_unit(c):
    c.heading("Gas unit", F_BIG)
    c.y += 70
    c.place(("well", None, 480))
    c.place(("sep", None, 560))
    c.place(("treat", M, 340), ("amine", None, 680), ("cond", W - M - 340, 340))
    c.place(("glycol", None, 680))
    c.place(("gas", None, 480))
    c.place(("expand", M, 330), ("gtower", 420, 620), ("box", W - M - 370, 370))
    c.place(("tocrack2", 500, 460), ("vap", W - M - 370, 370))
    c.down("well", "sep", "amine", "glycol", "gas")
    c.side("expand", "gtower")
    c.side("gtower", "box")
    c.down("gtower", "tocrack2")
    c.down("box", "vap")
    B = c.B
    s, g, e = B["sep"], B["gas"], B["expand"]
    for t, edge in ((B["treat"], s.x), (B["cond"], s.x + s.w)):
        c.line([(edge, s.y + s.h / 2), (t.top[0], s.y + s.h / 2), (t.top[0], t.y - 2)])
    c.line([(g.x, g.y + g.h / 2), (e.top[0], g.y + g.h / 2), (e.top[0], e.y - 2)])
    return c.finish()


def legend(img, d, mid, y, lines=()):
    x = mid - (250 if not lines else 760)
    for style, label in (("unit", "Big unit"), ("product", "Fluid / product")):
        fill, border, _, _ = STYLES[style]
        d.rounded_rectangle((x, y, x + 26, y + 26), 5, fill=fill, outline=border, width=2)
        d.text((x + 38, y + 1), label, font=F_LEG, fill=(220, 220, 220))
        x += 260
    for color, label in lines:
        d.line(((x, y + 13), (x + 44, y + 13)), fill=color, width=5)
        d.text((x + 58, y + 1), label, font=F_LEG, fill=(220, 220, 220))
        x += 90 + d.textlength(label, font=F_LEG)


def save(img, size, out):
    img = img.crop((0, 0, *size)).convert("RGB")
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out, optimize=True)
    print(out, img.size)


UNITS = (("crude", crude_unit), ("cracking", cracking_unit), ("gas", gas_unit))


def one(draw, out):
    img = Image.new("RGBA", (W, 7000), BG + (255,))
    d = ImageDraw.Draw(img)
    y = draw(Chart(img, d))
    legend(img, d, W / 2, y - 20)
    save(img, (W, int(y + 30)), out)


def whole(out):
    """The three units side by side, and what goes from one to the other in the lanes between them."""
    lane, edge = 190, 30
    full = 3 * W + 2 * lane + 2 * edge
    img = Image.new("RGBA", (full, 7000), BG + (255,))
    d = ImageDraw.Draw(img)
    d.text((full / 2, 40), "TFMG: Petrochemical Works, the whole refinery", font=F_HUGE, fill=(255, 255, 255), anchor="mt")
    cs = [Chart(img, d, edge + i * (W + lane), 150) for i in range(3)]
    bottom = [draw(c) for c, (_, draw) in zip(cs, UNITS)]
    a, b, g = (c.B for c in cs)
    l1, l2 = edge + W, edge + 2 * W + lane  # where the lanes begin

    def go(pts, color, label=None, at=None):
        arrow_path(d, pts, color, 5)
        if label:
            turned = Image.new("RGBA", (int(d.textlength(label, font=F_LEG)) + 8, 28), (0, 0, 0, 0))
            ImageDraw.Draw(turned).text((4, 1), label, font=F_LEG, fill=color)
            turned = turned.rotate(90, expand=True)
            img.alpha_composite(turned, (int(at[0]), int(at[1])))

    t, f, c, s = a["tocrack"], b["feeds"], b["crack"], b["steam"]
    # feeds: from the last row of the crude unit under the fuel gas, from the gas unit up its lane
    under = t.y + max(t.h, a["fuelgas"].h) + 26
    go([(t.x + t.w / 2, t.y + t.h), (t.x + t.w / 2, under), (l1 + 60, under), (l1 + 60, f.y + f.h / 2), (f.x - 2, f.y + f.h / 2)], AMBER, "Ethane, propane, butane, LPG, naphtha", (l1 + 26, f.y + 760))
    t2 = g["tocrack2"]
    go([(t2.x, t2.y + t2.h / 2), (l2 + 130, t2.y + t2.h / 2), (l2 + 130, f.y + f.h / 2), (f.x + f.w + 2, f.y + f.h / 2)], AMBER, "Ethane, propane, butane", (l2 + 138, f.y + 760))
    # fuel gas to the furnaces
    m = a["fuelgas"]
    go([(m.x + m.w, m.y + m.h / 2), (l1 + 110, m.y + m.h / 2), (l1 + 110, c.y + 60), (c.x - 2, c.y + 60)], GAS, "Methane, as fuel", (l1 + 76, c.y + 620))
    n = g["gas"]
    go([(n.x + 60, n.y + n.h), (n.x + 60, n.y + n.h + 24), (l2 + 80, n.y + n.h + 24), (l2 + 80, c.y + 60), (c.x + c.w + 2, c.y + 60)], GAS, "Natural gas, as fuel", (l2 + 88, c.y + 620))
    # steam: to the preheater, and over to the two gas towers
    p = a["pre"]
    go([(s.x, s.y + 60), (l1 + 160, s.y + 60), (l1 + 160, p.y + p.h / 2), (p.x + p.w + 2, p.y + p.h / 2)], STEAM, "Steam", (l1 + 166, s.y - 120))
    over = s.y - 22
    am, gl = g["amine"], g["glycol"]
    d.line(((s.x + s.w / 2, s.y), (s.x + s.w / 2, over), (l2 + 30, over), (l2 + 30, gl.y + 40)), fill=STEAM, width=5)
    go([(l2 + 30, over), (l2 + 30, am.y - 26), (am.x + 70, am.y - 26), (am.x + 70, am.y - 2)], STEAM)
    go([(l2 + 30, gl.y + 40), (gl.x - 2, gl.y + 40)], STEAM, "Steam", (l2 - 4, gl.y - 200))
    for box in cs[1].used + cs[2].used + cs[0].used:
        box.draw(img, d)
    high = max(max(bottom), under + 60)
    legend(img, d, full / 2, high, ((AMBER, "Feed for the furnaces"), (GAS, "Fuel gas"), (STEAM, "Steam")))
    save(img, (full, int(high + 70)), out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tfmg", required=True)
    ap.add_argument("--create", required=True)
    ap.add_argument("--mc", required=True)
    ap.add_argument("-o", "--out", default=str(ROOT / "docs/flowchart.png"))
    a = ap.parse_args()
    G.A = G.Assets(a.tfmg, a.create, a.mc)
    out = Path(a.out)
    whole(out)
    for name, draw in UNITS:
        one(draw, out.with_name(f"flow_{name}.png"))


if __name__ == "__main__":
    main()
