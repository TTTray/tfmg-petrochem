# TFMG: Petrochemical Works

A refining and petrochemical add-on for **Create: The Factory Must Grow** (NeoForge 1.21.1).

- **No new ores. No world generation.** Everything starts from the crude oil your pumpjacks already pump.
- **No new machines.** Every step runs in TFMG's own **chemical vat** (heat, compressors, freezers, mixers,
  electrodes) or **distillation tower**. The mod adds fluids, a few items, and recipes.
- **Fully automatable.** Pipes in, pipes out. Catalysts sit inside the vat and are never used up.
- Finally gives TFMG's **propane, butane and hydrogen** a real source.

Requires Create 6.0.6+ and TFMG 1.3.0+ (built against TFMG 1.3.3a community). Optional support for Create Crafts &
Additions, Create: Massive Turbines, Create: Propulsion and Create: Flight Control.

## How the vat rules work

| Requirement | What you build |
|---|---|
| Heat 1 / 2 / 3 | Heaters under the vat add up: kindled blaze burner = 1, superheated = 2. Heat 3 needs at least two burners (a 2x2 vat). |
| Heat -1 / -2 | One or two **freezers** on the vat. |
| Pressure 1 / 2 | One or two **compressors** set to pressurize. |
| Pressure -1 (vacuum) | A compressor set to **depressurize**. |
| Catalyst | Put the item in the vat once. It is returned after every craft and never leaves. |
| Vat type | Some recipes need a **steel** vat (high pressure) or a **fireproof** vat (very hot). |

> Don't put an industrial mixer on the **cracking**, **styrene** or **ethylene glycol** vats. Those vats hold
> ethylene while hot, and a mixer would let TFMG's own polymerization run there instead.

## The chain

### 1. Gas plant
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Crude stabilization | 1000 crude oil | 900 stabilized crude, 300 associated gas | vat, heat 1, centrifuge |
| Associated gas split | 200 associated gas | methane, ethane, propane, butane (4-tall) / methane, ethane, LPG (3-tall) | tower |
| LPG split | 200 LPG | 120 propane, 80 butane | tower, 2 outputs |
| Stabilized crude | 300 / 200 stabilized crude | heavy oil, diesel, kerosene, naphtha, gasoline (5-tall) / 3-tall light cut | tower |

### 2. Steam and hydrogen
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Boiling | 250 water | 500 steam (20 mB/t) | vat, heat 1 |
| Steam methane reforming | 250 methane, 500 steam | 750 hydrogen, 250 CO2 | vat, heat 2, mixer, **nickel ingot** |
| Electrolysis | 250 water | 250 hydrogen, 125 oxygen | vat, 2 electrodes |
| Pressure-swing adsorption | 500 tail gas | 300 hydrogen, 200 methane | vat, pressure 1, **lapis** |

#### Steam power
Pipe steam into a Create boiler (a fluid tank with a steam engine or a Massive Turbines **Steam Export Pipe** on it).
No water or burners needed: every **20 mB/t of steam is one boiler level**, up to what the tank's size allows (one level
per 4 tanks, 18 at most). From there Massive Turbines' steam pipes carry it to the turbines. One boiling vat makes
20 mB/t, so one level. Steam doesn't go into the steam pipes directly, because those pipes hold no fluid.

### 3. Steam cracking (the "furnace": a hot fireproof vat)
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

### 4. Charge-gas fractionation (6-tall tower)
| Charge gas (300) | Tail gas | Ethylene | Ethane | Propylene | Butadiene | Pyrolysis gasoline |
|---|---|---|---|---|---|---|
| Light | 45 | 150 | 75 | 18 | 6 | 6 |
| Heavy | 45 | 90 | 15 | 54 | 30 | 66 |

4-tall towers also work (no ethane or butadiene cut, slightly different yields).
**Ethane goes back to the cracker. Tail gas goes to PSA for hydrogen, or straight into fireboxes as fuel.**

### 5. Pyrolysis products and aromatics
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Pygas hydrotreating | 500 pyrolysis gasoline, 100 H2 | benzene, toluene, xylene, gasoline | vat, heat 1, pressure 1, nickel |
| Carbon black | 250 pyrolysis fuel oil, 250 air | 2 carbon black, CO2 | fireproof vat, heat 3 |
| Toluene disproportionation | 200 toluene | 100 benzene, 100 xylene | vat, heat 2, lapis |
| Catalytic reforming | 500 naphtha | 400 reformate, 150 H2, 50 LPG | vat, heat 2, pressure 1, **gold ingot** |
| BTX split | 400 reformate | benzene, toluene, xylene, gasoline | 4-tall tower |
| Premium gasoline | 500 gasoline + 500 reformate | 1000 premium gasoline | Create mixer |

### 6. Heavy end
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Vacuum distillation | 1000 heavy oil | 600 vacuum gas oil, 400 vacuum residue | vat, heat 2, **vacuum** |
| Hydrocracking | 500 VGO (or heavy oil) + H2 | diesel, kerosene, naphtha, LPG | **steel** vat, heat 2, pressure 2, lapis |
| Hydrotreating | 500 diesel / kerosene, 50 H2 | ultra-low sulfur diesel / jet fuel + H2S | vat, heat 1, pressure 1, nickel |
| Delayed coking | 1000 vacuum residue | petroleum coke, bitumen, diesel, naphtha, associated gas | fireproof vat, heat 3 |
| Asphalt blowing | 500 vacuum residue, 250 air | 3 bitumen | vat, heat 1, mixer |
| Dewaxing | 500 VGO | lubrication oil, diesel, paraffin wax | vat, 1 freezer |

### 7. Sulfur, nitrogen, methanol
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Claus | 300 H2S, 300 air | sulfur dust, water | vat, heat 1, **bauxite powder** |
| Air separation | 1000 air | 780 nitrogen, 210 oxygen, neon | vat, 2 freezers, pressure 1 |
| Haber-Bosch | 250 N2, 750 H2 | 500 ammonia | steel vat, heat 2, pressure 2, **iron ingot** |
| Ostwald | 250 ammonia, 500 O2, 250 steam | 250 nitric acid | steel/fireproof vat, heat 2, gold ingot |
| Ammonium nitrate | 250 nitric acid, 250 ammonia | 3 nitrate dust (saltpeter) | steel/fireproof vat, mixer |
| Methanol | 250 CO2, 750 H2 | 250 methanol, water | steel vat, heat 2, pressure 2, **copper ingot** |

### 8. Plastics, rubber, coolant
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Styrene | 250 benzene, 250 ethylene | 250 styrene, 250 H2 | vat, heat 2, iron ingot, *no mixer* |
| SBR rubber | 300 butadiene, 100 styrene, carbon black | 4 rubber sheets | vat, heat 1, mixer |
| Polystyrene | 250 styrene | 250 molten plastic | vat, heat 2, mixer |
| PET | 250 xylene, 250 glycol, 250 O2 | 500 molten plastic | vat, heat 2, mixer |
| Ethylene glycol | 250 ethylene, 125 O2, 250 steam | 250 ethylene glycol | vat, heat 1, *no mixer* |
| Coolant | 250 glycol + 250 water | 500 TFMG cooling fluid | Create mixer |

### Fuels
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

## Building

```
export JAVA_HOME=~/.local/jdks/jdk-21.0.13.1+2
python3 tools/gen_data.py   # regenerates PetroContent.java, assets and data from tools/content.py
./gradlew build             # -> build/libs/tfmg-petrochem-<version>.jar
./gradlew runSelftest       # headless self-test: loads Create + TFMG from run/mods, logs recipe counts, quits
```

On the SMB share Gradle can't set file modes, so use the wrapper script, which builds on local disk and copies the
jar to `dist/`:

```
sh tools/build.sh                 # build
sh tools/build.sh runSelftest     # self-test (put create + tfmg in run/mods; add createaddition and
                                  # create_massive_turbines to test the burner and steam too)
```

All content lives in **`tools/content.py`**. Edit that, not the generated JSON.

## License
MIT
