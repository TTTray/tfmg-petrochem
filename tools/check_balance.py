"""Does a whole plant fit together?  python3 tools/check_balance.py

A TFMG vat does one batch at a time however large it is, so what counts is mB per batch and ticks per batch.
The plant here: one crude column at full rate, and next to it one furnace of five sections on ethane and one on naphtha.
Prints how many vats every step needs to keep up, and whether any step makes something that sells for less than what went in.
"""
import re, sys
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent))
import content as C  # noqa: E402

COLUMN, SECTION = 40, 10
R = {k: r for k, r in C.RECIPES.items()}
name = lambda s: s.split(":")[-1].split("/")[-1]


def part(x):
    n = x.get("fluid") or x.get("tag") or x.get("id") or x.get("item")
    return name(n), x.get("amount", 0)


def fluids(key):
    r = R[key]
    return dict(p for p in map(part, r["ingredients"]) if p[1]), dict(p for p in map(part, r["results"]) if p[1]), r["processing_time"]


flow, rows = {}, []
def give(d, k=1):
    for f, n in d.items(): flow[f] = flow.get(f, 0) + n * k
def step(key, feed, share=1.0, vat=True):
    """Runs all (or a share) of a feed through a recipe."""
    i, o, t = fluids(key)
    rate = flow.get(feed, 0) * share
    runs = rate / i[feed]
    give(i, -runs); give(o, runs)
    rows.append((key, feed, rate, runs * (t + 1) if vat else rate / COLUMN, "vats" if vat else "columns"))


def plant():
    raw = COLUMN / .9
    flow["crude_oil"] = raw
    step("vat/crude_stabilization", "crude_oil"); step("distillation/stabilized_crude", "stabilized_crude", vat=False)
    step("vat/vacuum_distillation", "heavy_oil"); step("vat/hydrocracking_vgo", "vacuum_gas_oil", .5); step("vat/catalytic_cracking", "vacuum_gas_oil"); step("vat/delayed_coking", "vacuum_residue")
    step("vat/hydrotreating_diesel", "diesel"); step("vat/hydrotreating_kerosene", "kerosene"); step("vat/catalytic_reforming", "naphtha")
    # two furnaces of five
    give({"light_charge_gas": 5 * SECTION, "heavy_charge_gas": 5 * SECTION * 1.2})
    for g in ("light", "heavy"): step(f"distillation/{g}_charge_gas", f"{g}_charge_gas", vat=False)
    step("distillation/c2_splitter", "c2_cut", vat=False); step("distillation/c3_splitter", "c3_cut", vat=False)
    step("vat/pygas_hydrotreating", "pyrolysis_gasoline"); step("vat/toluene_disproportionation", "toluene")
    give({"benzene": 100}); step("vat/ethylbenzene", "ethylene", .5); step("vat/styrene", "ethylbenzene"); flow["benzene"] -= 100
    step("vat/styrene_butadiene_rubber", "butadiene"); step("vat/polystyrene", "styrene")
    step("vat/ethylene_oxide", "ethylene"); step("vat/ethylene_glycol", "ethylene_oxide"); step("vat/pet_plastic", "ethylene_glycol")
    ox = -flow.get("oxygen", 0); flow["air"] = ox * 1000 / 210; step("vat/air_separation", "air")
    flow["hydrogen"] = 3 * flow["nitrogen"] if flow["nitrogen"] < 20 else 60; flow["nitrogen"] = flow["hydrogen"] / 3
    step("vat/haber_bosch", "nitrogen"); step("vat/ostwald_process", "ammonia", .5); step("vat/ammonium_nitrate", "nitric_acid")


# What things are worth that nobody orders, in points for a bucket. Pipes and coolers are not counted.
WORTH = {"crude_oil": .1, "stabilized_crude": .13, "associated_gas": .07, "methane": .05, "ethane": .08, "propane": .15, "butane": .15, "lpg": .15, "naphtha": .2, "heavy_oil": .1, "vacuum_gas_oil": .13, "vacuum_residue": .06,
         "hydrogen": .08, "steam": 0, "water": 0, "oxygen": .02, "air": 0, "nitrogen": .02, "carbon_dioxide": 0, "syngas": .05, "tail_gas": .05, "hydrogen_sulfide": 0, "reformate": .3, "toluene": .3, "pyrolysis_gasoline": .2, "pyrolysis_fuel_oil": .1,
         "raw_gas": .03, "sour_gas": .035, "sweet_gas": .045, "natural_gas": .056, "cold_gas": .06, "condensate": .2, "produced_water": 0, "drilling_mud": 0, "frac_fluid": .02, "pressurized_frac_fluid": .03, "amine_solution": .15, "mixed_refrigerant": .12, "lng": .8,
         "light_charge_gas": .2, "heavy_charge_gas": .2, "c2_cut": .35, "c3_cut": .4, "ethylbenzene": .9, "ethylene_oxide": .6, "molten_plastic": 1.1, "petroleum_coke": .02, "bitumen": .05, "sulfur_dust": .1, "nitrate_dust": .12, "paraffin_wax": .1}
# What Ports & Freight pays for a bucket or a piece; the list "prices" in its config.
PRICES = "tfmgpetro:lng=0.9 tfmgpetro:condensate=0.2 tfmg:diesel=0.2 tfmg:kerosene=0.2 tfmg:gasoline=0.25 tfmg:lubrication_oil=0.35 tfmg:ethylene=0.5 tfmg:propylene=0.6 tfmg:cooling_fluid=0.5 tfmgpetro:ultra_low_sulfur_diesel=0.3 tfmgpetro:jet_fuel=0.4 tfmgpetro:premium_gasoline=0.45 tfmgpetro:benzene=0.4 tfmgpetro:xylene=0.4 tfmgpetro:styrene=1.1 tfmgpetro:butadiene=0.8 tfmgpetro:ethylene_glycol=0.8 tfmgpetro:methanol=0.25 tfmgpetro:ammonia=0.3 tfmgpetro:nitric_acid=0.45 tfmgpetro:fertilizer=0.1 tfmg:plastic_sheet=0.12 tfmg:rubber_sheet=0.15 tfmgpetro:carbon_black=0.1"
def prices(): return {name(k): float(v) for k, v in (x.split("=") for x in PRICES.split())}


def worth():
    w = {**WORTH, **prices()}
    bad = []
    for k, r in R.items():
        if r["type"] not in ("tfmg:vat", "tfmg:distillation", "create:mixing") or "plastic/" in k or "gunpowder" in k or k in ("mixing/road", "mixing/fire_foam"): continue
        def total(l):
            v, unknown = 0, []
            for x in l:
                n, mb = part(x)
                if n not in w:
                    if not n.endswith(("_ingot", "lazuli", "_powder", "bone_meal")): unknown.append(n)
                    continue
                v += w[n] * (mb / 1000 if mb else x.get("count", 1))
            return v, unknown
        (a, u1), (b, u2) = total(r["ingredients"]), total(r["results"])
        if b < a * .95: bad.append((k, round(a, 3), round(b, 3), u1 + u2))
    return bad


if __name__ == "__main__":
    plant()
    print(f"{'step':36}{'feed':22}{'mB/t':>7}{'needs':>7}")
    for k, f, rate, n, what in rows: print(f"{k:36}{f:22}{rate:7.1f}{n:7.1f} {what}{'   <-- TOO MANY' if what == 'vats' and n > 3.05 else ''}")
    print("total vats", round(sum(n for *_, n, w in rows if w == "vats")))
    print("left over, mB per tick:", ", ".join(f"{k} {v:.0f}" for k, v in sorted(flow.items(), key=lambda q: -q[1]) if v >= .5))
    b = worth()
    for x in b: print("LOSES VALUE", *x)
    if any(w == "vats" and n > 3.05 for *_, n, w in rows) or b: sys.exit(1)
    print("balanced")
