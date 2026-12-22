# TFMG: Petrochemical Works

A refining and petrochemical add-on for **Create: The Factory Must Grow** (NeoForge 1.21.1).

- **No new ores. No world generation.** Everything starts from the crude oil your pumpjacks already pump.
- **No new machines.** (The only new blocks are the large steel tank with its gauge, ladder and catwalk, the flare, the big pump and the pipeline.) Every step runs in TFMG's own **chemical vat** (heat, compressors, freezers, mixers,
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

> Don't put an industrial mixer on the **cracking**, **ethylbenzene** or **ethylene oxide** vats. Those vats hold
> ethylene while hot, and a mixer would let TFMG's own polymerization run there instead.

## The chain

### 1. Gas plant
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Crude stabilization | 1000 crude oil | 900 stabilized crude, 300 associated gas | vat, heat 1, centrifuge |
| Associated gas split | 200 associated gas | butane, propane, ethane, methane / LPG, ethane, methane | tower, **11 blocks** (short: 8) |
| LPG split | 200 LPG | 80 butane, 120 propane | tower, **12 blocks** |
| Stabilized crude | 300 / 200 stabilized crude | heavy oil, diesel, kerosene, naphtha, gasoline (5 outputs) / light cut (3 outputs) | tower |

### 2. Steam and hydrogen
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Boiling | 250 water | 500 steam (20 mB/t) | vat, heat 1 |
| Steam methane reforming | 250 methane, 250 steam | 1000 syngas | vat, heat 2, mixer, **nickel ingot** |
| Coke gasification | 1 petroleum coke, 250 steam, 125 oxygen | 500 syngas | fireproof vat, heat 3 |
| Water-gas shift | 500 syngas, 125 steam | 500 hydrogen, 125 CO2 | vat, heat 1, **iron ingot** |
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

### 4. Charge-gas fractionation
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

### 5. Pyrolysis products and aromatics
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Pygas hydrotreating | 500 pyrolysis gasoline, 100 H2 | benzene, toluene, xylene, gasoline | vat, heat 1, pressure 1, nickel |
| Carbon black | 250 pyrolysis fuel oil, 250 air | 2 carbon black, CO2 | fireproof vat, heat 3 |
| Toluene disproportionation | 200 toluene | 100 benzene, 100 xylene | vat, heat 2, lapis |
| Catalytic reforming | 500 naphtha | 400 reformate, 150 H2, 50 LPG | vat, heat 2, pressure 1, **gold ingot** |
| BTX split | 400 reformate | gasoline, xylene, toluene, benzene | tower, **14 blocks** |
| Premium gasoline | 500 gasoline + 500 reformate | 1000 premium gasoline | Create mixer |

### 6. Heavy end
| Unit | Inputs | Outputs | Where |
|---|---|---|---|
| Vacuum distillation | 1000 heavy oil | 600 vacuum gas oil, 400 vacuum residue | vat, heat 2, **vacuum** |
| Hydrocracking | 500 VGO (or heavy oil) + H2 | diesel, kerosene, naphtha, LPG | **steel** vat, heat 2, pressure 2, lapis |
| Catalytic cracking | 500 VGO, 50 steam | gasoline, propylene-propane mix, LPG, diesel (+ coke) | fireproof vat, heat 2, lapis |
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
| Gunpowder | 2 saltpeter, 1 sulfur dust, 1 carbon black | 6 gunpowder | Create mixer |
| Gunpowder, simple | 2 saltpeter, 1 sulfur dust, 1 coal coke dust (crushed petroleum coke) | 4 gunpowder | Create mixer |
| Methanol | 1000 syngas | 250 methanol, 250 H2 | steel vat, heat 2, pressure 2, **copper ingot** |
| Methanol from CO2 | 250 CO2, 750 H2 | 250 methanol, water | steel vat, heat 2, pressure 2, **copper ingot** |

### 8. Plastics, rubber, coolant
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

## Large steel tank

A premium storage tank for tank farms, in steel only. Holds 8 buckets per block like a normal tank, but forms tanks up to
**48 x 48 x 48** (884,736 buckets) instead of 3 x 3. Any box shape works, square or not. The limits are in
`config/tfmgpetro-common.toml` (`maxLargeTankWidth`, `maxLargeTankHeight`, up to 64).

**Recipe** (makes 4): 4 TFMG steel fluid tanks, 4 heavy plates, 1 steel mechanism.

| Do this | To |
|---|---|
| Click a side with tanks in hand | Add a whole layer there, if you carry enough. Sneak for one block. |
| Click with a dye | Colour the panels of the whole tank (uses 1 dye) |
| Sneak + click with a dye | Colour the trim: rims and corners |
| Click with a wet sponge | Back to plain steel |
| Click a side with a sign | Label that side with whatever is inside. Again to remove. |
| Click a side with a named name tag | Label it with your own text |
| Click with a honeycomb | Lock the tank to its current fluid, or unlock it |
| Wrench | Windows on or off |
| Sneak + wrench | Take off the whole layer you clicked |

Pipes and pumps connect to **any block** of the tank: sides, lid or bottom. It uses TFMG's own steel tank textures, with
see-through windows that repeat along long sides.

Two tanks side by side join if they line up exactly. Dye them differently, or leave a gap, to keep them apart.

**Add-ons**

- **Tank Level Gauge:** goes on the side of a tank. Shows the percentage and gives redstone at a level you pick. Empty hand
  raises the level by 10, sneaking switches between "at or above" and "below". Comparators read it too.
- **Flare overflow:** stand a TFMG **flarestack** on the lid and it burns off whatever goes over 95 % (`flareOverflowPercent`),
  as long as the fluid burns.
- **Display boards:** a Create display link on a tank or gauge can show that tank, or a list of every large tank within 96
  blocks (`displayBoardTankRange`).
- **Dyeable Steel Ladder** and **Steel Catwalk:** take the same dyes; one dye does everything connected. The catwalk puts up its
  own railings, and a wrench opens or closes one side.

**Fires.** Tanks of fuel can catch fire from an explosion, a burning arrow, or flint and steel. They never light by themselves.
Oils, diesels, kerosene and jet fuel burn. Gases, naphtha, gasoline and other light fuels explode after three seconds. A
water bucket puts a fire out, and it dies by itself after 30 seconds. Config, `[tankFires]`:

| Setting | Default | |
|---|---|---|
| `mode` | `SAFE` | `OFF`: tanks never burn. `SAFE`: fire and bangs that hurt whoever is close but never touch blocks. `FULL`: explosions break blocks and fire spreads. |
| `explosions` | `true` | `false`: light fuels only burn too |
| `explosionsIgniteTanks` | `true` | Whether creepers, TNT and shells light tanks |
| `burnSeconds` | 30 | |
| `burnPercentPerSecond` | 0.25 | How fast a fire uses up the tank |
| `maxExplosionPower` | 8 | TNT is 4 |
| `explosionFluidLossPercent` | 20 | |

**Why it doesn't lag.** Every block of a Create tank has its own data and ticks, and every pump stroke goes over all of
them. Here one corner block holds the whole tank and the rest are plain blocks. Clients are updated at most twice a second,
comparators only when their signal changes. Measured in the self-test: 0.1 microseconds per pump stroke for a 48x48x48
tank, against about 50 for Create's largest (3x3x32).

## The big flare

A **Flare Cap** on a stack of **Flare Stack** (slim) or **Flare Stack Hull** (wide and riveted, like a locomotive boiler stood
on end). On a hull it is a **big flare**: up to 4000 mB per tick, a flame up to 20 blocks tall. On a slim stack, a pipe or straight on
a tank it is a **small flare**: up to 500 mB per tick, 4 blocks. Both take any mix of burnable fluids at once.

A **Flare Base** at the bottom has fuel flanges and a control box in front. **Redstone** at the box (lever, dust, Redstone Link)
turns the flare down: 0 or nothing is full blast, 15 is shut, everything between is in proportion. A wrench turns the box.

**Click any piece with an empty hand** for its settings: how full a tank must be before it lights (95 % big, 80 % small), burn
rate, flame size and redstone. The window also says what it is doing, or why it is not lit.

- Pipes and pumps can feed **any piece** of the stack, several at a time. On the lid of a large tank it burns off the overflow.
- The flame's **size, glow, light and sound follow the flow**, from a small flicker for a trickle to the full height.
- It can be seen from **8000 blocks**, far past the render distance. A flare whose chunk is unloaded keeps looking the way it
  did when it was last loaded.
- One dye colours the whole stack, **sneak + dye** a single piece, for red and white bands.
- The cap also works straight on a pipe, a pump or a tank, without a stack.

**Weak PC?** Set *Flames on my screen* to low in the flare window or the config menu (Mods > this mod > Config): plain fire, no glow.
Only you see the difference.

Config, `[flare]`: `maxPerTick`, `smallMaxPerTick`, `smallOverflowPercent`, `flameHeight`, `smallFlameHeight`, `visibleDistance`, `flameSize`, `glowStrength`, `flameHurts`, `sound`, `roarVolume`, `igniteVolume`,
`soundDistance`.

The fire is modelled and animated in Blender (`art/flame.blend`, made by `tools/flame_blender.py`), the sounds are made by
`tools/flare_sounds.py`.

## Between-Bearings Pump

A big industrial pump, 3 x 3 blocks and 2 high. The shaft goes in from either **side**, pipes connect front and back.

- **8 times** the flow of a mechanical pump at the same speed: 1024 mB per tick at 256 RPM.
- Reaches **128 pipes** on either side instead of 16, and works with every Create and TFMG pipe.
- Takes a monstrous **256 SU per RPM**, 64 times a mechanical pump: 65,536 SU at full speed. Flows the way you look when you place it. Takes dye.

Config, `[bigPump]`: `flow`, `stressImpact`, `range`. The model is made in Blender by `tools/pump_blender.py`.

## Overland pipeline

Moves one fluid over any distance, **also through unloaded chunks**, for next to no lag: the pipe blocks are only for show and the
oil is a few numbers saved with the world. A 3000 block line takes about 4 microseconds per second.

1. Put a **Pipeline Terminal** against the tank or machine at the oil field.
2. Hold **Pipeline** and click the terminal: 3 pipes are laid from its flange (`pipesPerClick`). Click any part of the line again to
   go on from its end, or hold the button. **Sneak** to place one pipe exactly where you click, for bends.
3. Hold a **Between-Bearings Pump** and click the line: it goes on the end, pumping away from the start. Give it power from the
   side, then carry on with pipe. The line needs one near the start and one for every **500 blocks**; the slowest sets the flow.
4. Hold a second terminal and click the line to finish it, against the tank at home. Right-click a terminal with an empty hand to
   read the line; that also joins pipes that lie next to each other but never connected.

- The start keeps its chunks loaded. **Sneak + click** a terminal with empty hands to switch that off for one line, `keepLoaded` for all.
- A wrench on a pump or terminal **reverses the whole line**, oil included. On an unfinished line it turns only that pump.
- A wrench connects or disconnects two pipes, sneak + wrench takes back up to 32 from the open end.
- Oil travels 40 blocks per second and each block holds one bucket. Create pipes can also feed or empty a terminal.
- Pumps in unloaded chunks keep the state they were last seen in. Visit each one once so it is running.
- If a pipe is broken the line stops and keeps its oil until it is repaired.
- The **sending terminal keeps 3 x 3 chunks loaded** so a pumpjack next to it keeps working while you are away, for at most 8
  lines per dimension. Keep the pumpjack, its power and the first pump inside that area.

Config, `[pipeline]`: `blocksPerPump`, `blocksPerSecond`, `keepLoadedRadius` (-1 = never), `keepLoadedLimit`. Models are made in
Blender by `tools/pipeline_blender.py`.

## In-game help

Hold W on a large steel tank, a steam tank, a charge gas tank or TFMG's ethylene for ponder scenes on big tanks, steam power,
cracking and the tall towers. An advancement tab walks through the refinery from crude oil to jet fuel.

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
sh tools/build.sh runShots        # films the flare in a throwaway world, frames go to run/film
sh tools/build.sh runSelftest     # self-test (put create + tfmg in run/mods; add createaddition and
                                  # create_massive_turbines to test the burner and steam too)
```

All content lives in **`tools/content.py`**. Edit that, not the generated JSON.

## License
MIT
