# Fuels

New TFMG engine fuels: **ultra-low sulfur diesel** and **jet fuel** (large engines too), **premium gasoline**,
**methanol**. Methane, ethane, tail gas, associated gas and methanol burn in **fireboxes**; tail gas and methane in
**blast stoves**. Petroleum coke burns in furnaces and blast furnaces and crushes into coal coke dust.

**Straw burner** (Crafts & Additions), burn time per bucket, balanced against lava:

| Fuel | Minutes | vs lava | Superheats |
|---|---|---|---|
| Jet fuel | 25 | 3x | yes |
| Premium gasoline | 21 | 2.5x | yes |
| Diesel, biodiesel, ultra-low sulfur diesel, kerosene | 17 | 2x | yes |
| Gasoline | 17 | 2x | no |
| Lava | 8.3 | 1x | no |
| Reformate, stabilized crude | 8 | | no |
| Naphtha, pyrolysis gasoline | 7 | | no |
| Vacuum gas oil, LPG, propane, butane | 6 | | no |
| Pyrolysis fuel oil | 5 | | no |
| Ethane | 4 | | no |
| Methane, associated gas, methanol | 3 | | no |
| Tail gas | 2.5 | | no |

This replaces Crafts & Additions' own recipes for lava (was 16.7 minutes), gasoline, diesel and biodiesel (were 20, no
superheat). Only the straw burner's lava changes; furnaces are untouched.

**Thrusters.** Each thruster mod decides for itself which fuels it takes:

| Fuel | Create: Flight Control (mB per minute, full thrust) | Create: Propulsion (thrust / consumption) |
|---|---|---|
| Lava | 1000 | 1.0 / 1.0 |
| Diesel | 500 | 1.1 / 1.0 |
| Ultra-low sulfur diesel | 500 | 1.1 / 1.0 |
| Kerosene | 500 | 1.05 / 0.9 |
| Gasoline | 250 | 1.2 / 0.8 |
| Premium gasoline | 225 | 1.25 / 0.7 |
| Jet fuel | 200 | 1.3 / 0.65 |

- Flight Control has a fixed list in its code where the fuel only sets consumption, not thrust. This mod adds its fuels
  with a small optional mixin.
- Propulsion reads `data/<mod>/thruster_fuels/*.json`, and its config can override those. Its liquid burner uses the
  same numbers. Methanol works there too (0.85 / 1.1).
