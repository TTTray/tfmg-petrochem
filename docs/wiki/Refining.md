# Refining

All amounts are in mB for one round. A vat runs a recipe as soon as heat, pressure, machines and catalyst fit. Extra ones do no harm, except the mixer where it says so.

![Tall splitter towers](img/towers.webp)

## How the vat rules work

| Requirement | What you build |
|---|---|
| Heat 1 / 2 / 3 | Heaters under the vat add up: kindled blaze burner = 1, superheated = 2. Heat 3 needs at least two burners (a 2x2 vat). |
| Heat -1 / -2 | One or two **freezers** on the vat. |
| Pressure 1 / 2 | One or two **compressors** set to pressurize. |
| Pressure -1 (vacuum) | A compressor set to **depressurize**. |
| Catalyst | Put the item in the vat once. It is returned after every craft and never leaves. |
| Vat type | Some recipes need a **steel** vat (high pressure) or a **fireproof** vat (very hot). |

> Don't put an industrial mixer on the **cracking**, **ethylbenzene** or **ethylene oxide** vats. Those vats hold
> ethylene while hot, and a mixer would let TFMG's own polymerization run there instead.

## 1. Gas plant
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Crude stabilization | 1000 crude oil | 900 stabilized crude, 300 associated gas | vat, heat 1, centrifuge |
| Associated gas split | 200 associated gas | butane, propane, ethane, methane / LPG, ethane, methane | tower, **11 blocks** (short: 8) |
| LPG split | 200 LPG | 80 butane, 120 propane | tower, **12 blocks** |
| Stabilized crude | 300 / 200 stabilized crude | heavy oil, diesel, kerosene, naphtha, gasoline (5 outputs) / light cut (3 outputs) | tower |

## 2. Steam and hydrogen
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Boiling | 250 water | 500 steam (20 mB/t) | vat, heat 1 |
| Steam methane reforming | 250 methane, 250 steam | 1000 syngas | vat, heat 2, mixer, **nickel ingot** |
| Coke gasification | 1 petroleum coke, 250 steam, 125 oxygen | 500 syngas | fireproof vat, heat 3 |
| Water-gas shift | 500 syngas, 125 steam | 500 hydrogen, 125 CO2 | vat, heat 1, **iron ingot** |
| Electrolysis | 250 water | 250 hydrogen, 125 oxygen | vat, 2 electrodes |
| Pressure-swing adsorption | 500 tail gas | 300 hydrogen, 200 methane | vat, pressure 1, **lapis** |

## Steam power
Pipe steam into a Create boiler (a fluid tank with a steam engine or a Massive Turbines **Steam Export Pipe** on it).
No water or burners needed: every **20 mB/t of steam is one boiler level**, up to what the tank's size allows (one level
per 4 tanks, 18 at most). From there Massive Turbines' steam pipes carry it to the turbines. One boiling vat makes
20 mB/t, so one level. Steam doesn't go into the steam pipes directly, because those pipes hold no fluid.

## 3. Steam cracking (the "furnace": a hot fireproof vat)
Feed (250) + 125 steam at heat 2, fireproof vat:

| Feed | Charge gas |
|---|---|
| Ethane | 250 light charge gas |
| Propane | 150 light + 100 heavy |
| LPG | 100 light + 150 heavy |
| Butane | 250 heavy (+ a little petroleum coke) |
| Naphtha | 300 heavy + 25 pyrolysis fuel oil (+ coke) |
| Diesel (gas oil) | 200 heavy + 75 pyrolysis fuel oil (+ coke) |

TFMG's naphtha-to-ethylene shortcut is **off** by default (`config/tfmgpetro-common.toml`, `forceCrackingRoute`).

## 4. Charge-gas fractionation
Ethylene and ethane boil only 15 degrees apart, propylene and propane only 6. The charge gas tower can't separate them, so
each pair gets its own **splitter**, the tallest towers in the refinery, as in real life.

| Tower | Height | Pipes between outputs | Bottom to top |
|---|---|---|---|
| Charge gas, 5 outputs | **22** | 4 | pyrolysis gasoline, butadiene, propylene-propane mix, ethylene-ethane mix, tail gas |
| Charge gas, 4 outputs | **17** | 4 | pyrolysis gasoline, propylene-propane mix, ethylene-ethane mix, tail gas |
| C2 splitter | **28**, one wide | 25 | 25 % ethane, 75 % ethylene |
| C3 splitter | **32**, one wide | 29 | 15 % propane, 85 % propylene |

**Ethane and propane go back to the cracker. Tail gas goes to PSA for hydrogen, into fireboxes, or to a flare.**

**How tower height works.** The heaviest product always comes out at the bottom. Fluids that are hard to separate need more
**industrial pipes between the outputs**, and the steel tank behind must reach the top output. Goggles on the controller say
what is missing. TFMG's own crude and heavy oil towers are unchanged. The spacing is in the config under
`[towers.pipesBetweenOutputs]`, `tallTowers = false` goes back to stock heights, and `requireSplitters = false` lets the charge
gas tower give pure ethylene and propylene.

## 5. Pyrolysis products and aromatics
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Pygas hydrotreating | 500 pyrolysis gasoline, 100 H2 | benzene, toluene, xylene, gasoline | vat, heat 1, pressure 1, nickel |
| Carbon black | 250 pyrolysis fuel oil, 250 air | 2 carbon black, CO2 | fireproof vat, heat 3 |
| Toluene disproportionation | 200 toluene | 100 benzene, 100 xylene | vat, heat 2, lapis |
| Catalytic reforming | 500 naphtha | 400 reformate, 150 H2, 50 LPG | vat, heat 2, pressure 1, **gold ingot** |
| BTX split | 400 reformate | gasoline, xylene, toluene, benzene | tower, **14 blocks** |
| Premium gasoline | 500 gasoline + 500 reformate | 1000 premium gasoline | Create mixer |

## 6. Heavy end
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Vacuum distillation | 1000 heavy oil | 600 vacuum gas oil, 400 vacuum residue | vat, heat 2, **vacuum** |
| Hydrocracking | 500 VGO (or heavy oil) + H2 | diesel, kerosene, naphtha, LPG | **steel** vat, heat 2, pressure 2, lapis |
| Catalytic cracking | 500 VGO, 50 steam | gasoline, propylene-propane mix, LPG, diesel (+ coke) | fireproof vat, heat 2, lapis |
| Hydrotreating | 500 diesel / kerosene, 50 H2 | ultra-low sulfur diesel / jet fuel + H2S | vat, heat 1, pressure 1, nickel |
| Delayed coking | 1000 vacuum residue | petroleum coke, bitumen, diesel, naphtha, associated gas | fireproof vat, heat 3 |
| Asphalt blowing | 500 vacuum residue, 250 air | 3 bitumen | vat, heat 1, mixer |
| Dewaxing | 500 VGO | lubrication oil, diesel, paraffin wax | vat, 1 freezer |

## 7. Sulfur, nitrogen, methanol
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Claus | 300 H2S, 300 air | sulfur dust, water | vat, heat 1, **bauxite powder** |
| Air separation | 1000 air | 780 nitrogen, 210 oxygen, neon | vat, 2 freezers, pressure 1 |
| Haber-Bosch | 250 N2, 750 H2 | 500 ammonia | steel vat, heat 2, pressure 2, **iron ingot** |
| Ostwald | 250 ammonia, 500 O2, 250 steam | 250 nitric acid | steel/fireproof vat, heat 2, gold ingot |
| Ammonium nitrate | 250 nitric acid, 250 ammonia | 3 nitrate dust (saltpeter) | steel/fireproof vat, mixer |
| Gunpowder | 2 saltpeter, 1 sulfur dust, 1 carbon black | 6 gunpowder | Create mixer |
| Gunpowder, simple | 2 saltpeter, 1 sulfur dust, 1 coal coke dust (crushed petroleum coke) | 4 gunpowder | Create mixer |
| Methanol | 1000 syngas | 250 methanol, 250 H2 | steel vat, heat 2, pressure 2, **copper ingot** |
| Methanol from CO2 | 250 CO2, 750 H2 | 250 methanol, water | steel vat, heat 2, pressure 2, **copper ingot** |

## 8. Plastics, rubber, coolant
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Ethylbenzene | 250 benzene, 250 ethylene | 250 ethylbenzene | vat, heat 1, pressure 1, lapis, *no mixer* |
| Styrene | 250 ethylbenzene, 250 steam | 250 styrene, 250 H2 | vat, heat 2, iron ingot |
| SBR rubber | 300 butadiene, 100 styrene, carbon black | 4 rubber sheets | vat, heat 1, mixer |
| Polystyrene | 250 styrene | 250 molten plastic | vat, heat 2, mixer |
| PET | 250 xylene, 250 glycol, 250 O2 | 500 molten plastic | vat, heat 2, mixer |
| Ethylene oxide | 250 ethylene, 125 O2 | 250 ethylene oxide | vat, heat 1, pressure 1, gold ingot, *no mixer* |
| Ethylene glycol | 250 ethylene oxide, 250 steam | 250 ethylene glycol | vat, heat 1 |
| Coolant | 250 glycol + 250 water | 500 TFMG cooling fluid | Create mixer |



## How many vats?

A chemical vat does **one batch at a time, however large it is**. More speed means more vats, not bigger ones. For one crude column at full rate and two cabin furnaces of five sections
(one on ethane, one on naphtha) no step needs more than three vats. `python3 tools/check_balance.py` prints the whole list and also checks that nothing sells for less than what went into it.
