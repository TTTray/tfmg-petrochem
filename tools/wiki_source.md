# Everything in detail

The wiki is cut from this file by `tools/gen_wiki.py`.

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
**With Create: Massive Turbines: one boiler for the whole plant.** This is the way to make steam in quantity, and it needs no turbine.

1. Build a boiler: a Create **Fluid Tank** with blaze burners under it, as for Steam Engines. Give it **water of its own**: it uses up 10 mB per tick for every level, 180 when full.
   Do not hang it on the cooling water, or the chillers run dry.
2. Put a **Steam Export Pipe** on its side.
3. Lay Create fluid pipes from there. They turn into **Steam Pipes**. Lead them **right into the machines**.

![Steam pipes from one boiler into the preheater and four cabin furnaces](img/steam_boiler.webp)

| Steam pipes go straight into | At | What it does there |
|---|---|---|
| Heat Exchanger with crude | the cooling flange | preheats the crude |
| Cabin Furnace | the water flange, in place of water | a fifth less fuel |
| Amine Tower, Glycol Tower | anywhere on a flat piece of wall | they need it to work |
| Chemical vats of TFMG | any side | every recipe with steam |
| Large Steel Tank | any wall | stores it: pump it on from there, or through Big Pipes |
| Machines of other mods | wherever they take our steam | |

One boiler level is 20 mB of steam per tick, so a full boiler of 18 levels gives 360. Each machine takes only what it uses. When everybody together wants more than the boiler makes, all get the same share,
turbines and engines too. A furnace or exchanger that still has water in it takes no steam: let it use that up first.

**The other way round, our steam drives their turbines:** put a **Steam Export Pipe** on the wall of a large tank with steam in it, and lay steam pipes to
the turbine. No boiler, water or heat. A tank more than a tenth full gives up to 90 levels, as much as the largest turbine takes.
Below that it gives less and less, so the turbine settles at what your plant makes. The turbine takes its steam out of the tank.

Goggles and sneak on the tank show the levels. What a plant makes for free: a **Heat Exchanger** behind the furnaces, half as much steam as gas goes through.

A small Create boiler works as well: pipe steam into a fluid tank with a steam engine or a Steam Export Pipe on it. It needs no water or burners and
takes one level per 4 tanks, 18 at most. One boiling vat makes 20 mB/t, so one level.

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

## Big units

Everything here is built by hand, block by block: towers up to 78 rings high, a cabin furnace, a row of cooling cells and a chiller. The vat and TFMG's towers keep working; these do the same jobs on a large scale.

### Building a tower

A distillation tower is made of real blocks, inside and out:

1. **Tower Base**: lay a square of 3 x 3, 4 x 4 or 5 x 5. It closes to a round foundation.
2. **Tower Shell** around the edge. A full ring snaps round. Click the top of the wall with a stack for the whole next ring; sneak to place single blocks. Goggles outline a missing one.
3. **Tower Hatch**: click a piece of the wall to put it in there. Two above each other are a door; it fits in the flat sides. Rungs lead up inside. **A wrench bolts the door**, and only a wrench takes the bar off again (from inside a hand will do).
4. **Tower Tray**: click the wall at the height you want it, from inside or outside, or click a tray for the next one three blocks above. Takes 1, 4 or 9 for a tower of 3, 4 or 5 blocks.
   They need a block of air between them.
5. **Tower Head**: click the top with it. One closes the whole tower.
6. **Motor.** A motor or a shaft goes into the brass bearing at the north west corner of the base. It turns the pumps of the tower: 98,304 SU at 256 RPM for 14 trays, one large motor. Without it the tower does a quarter of its rate and pushes nothing out.
7. **Distillation Outputs**: click the wall with one, or the head. Each gives one product, the heaviest at the bottom, the lightest at the top. **How many there are picks what the tower makes**: six on a crude tower
   give all six products, two on an LPG tower propane and butane. There has to be a tray between two of them, more for a hard split. While you hold one, green boxes show good places. If the number or the
   places do not fit, the tower stands still, uses nothing up, says why, and the lamps on its outputs turn red. A wrench takes an output off.
8. **Pipes for what goes in**: a pipe or pump anywhere on a flat piece of wall makes a way in, for the feed, water, steam and a first filling. A pump that draws there gets the warm water. A bucket on the wall goes in as well.
   The wrench makes windows. A Steel Catwalk on the wall puts a walkway around the tower, or takes it off.

| | 3 x 3 | 4 x 4 | 5 x 5 |
|---|---|---|---|
| Shells for a ring | 8 | 12 | 16 |
| Feed per tick | 20 mB | 40 mB | 80 mB |
| Burners for full heat | 3 | 4 | 5 |

- **Trays** decide what it can split: 4 for crude oil, 14 for charge gas, 20 for ethylene and ethane, 24 for propylene and propane. Goggles and JEI tell. How far apart they are does not matter.
- **Heat**: without burners a tower for warm jobs does half, with smouldering ones three quarters, superheated ones half as much again. The cold ones need none.
- **Opening the door of a tower with something in it lets it all pour out** within eight seconds, and stops the tower. Shut the door in time and the rest stays in. After that it stays off until you click the wall with an empty hand, or start it from the control room, which gets an alarm.
- A hole in the wall or a missing head stops it too, but nothing is lost that way, unless you break the base.
- **Outside** it looks like the other big units: riveted plates, a flange every three rings, a walkway every twelve where no pipe is in the way. One can stand on the walkways and climb the yellow ladder.
- It is only blocks, so it can be built on a ship, flown in whole or taken along.

### The others

**Quench, amine and glycol towers** are built exactly like a distillation tower, from the same base, shell, hatch and head. What you put inside in place of trays decides what it becomes:

| Inside | It becomes | Layers | Full rate |
|---|---|---|---|
| Tower Tray | Distillation Tower | 4 or more | 40 mB per tick at 4 x 4, twice that at 5 x 5, half at 3 x 3 |
| Spray Ring | Quench Tower | 6 | 120 mB per tick at 5 x 5, half at 4 x 4, a quarter at 3 x 3 |
| Packing | Amine Tower | 5 | 120 mB per tick at 4 x 4, twice that at 5 x 5, half at 3 x 3 |
| Drying Packing | Glycol Tower | 4 | 120 mB per tick at 4 x 4, twice that at 5 x 5, half at 3 x 3 |

With fewer outputs than a warm feed has products, what lies between two of them leaves with one of them, and some is lost. Leftovers up to 2 buckets are flushed out when the feed changes. **Hot crude** out of a Cabin Furnace, raw or stabilized, runs a tower at twice the rate without burners; superheated burners give one and a half times, no heat half.

**Stabilizer.** Raw crude in a tower with just **2 outputs**, one at the bottom and one above 4 layers of trays, is stabilized instead of split: 1,000 mB become 900 mB of Stabilized Crude Oil at the bottom and 300 mB of
Associated Gas at the top. That is an easy job, so it runs four times as fast as a split: 80 mB per tick at 3 x 3, as much as a 5 x 5 crude tower takes. Stabilized crude then goes into a crude tower with 5 outputs,
and the gas into a tower with 4: butane, propane, ethane and methane. Out of the same crude you get a fifth more in all, and ethane for the furnaces. It is optional.

**Gas in small towers**, one after the other as in a real plant: natural gas with two outputs gives methane and Natural Gas Liquids; those give ethane and LPG in the next; LPG gives propane and butane. One tall tower with an output for everything does it at once.

**Everything else** is put together from the parts one sees on it:

1. **Foundation**: made in Mechanical Crafters that stand in the outline of the machine. Put it down where the front should be. There has to be room for the whole machine behind it and to its sides.
2. **Parts**: hold one and green outlines show where it goes. Click the machine with it and it drops into place, in any order. With empty hands the outlines show all that is missing; so do goggles.
3. **Walls**, only for the four that have them: click with stacks of Tower Shell, a layer each time. Single shells can be placed by hand too.
4. **Tower Hatch**: click the finished machine with it. The door goes where it belongs. Some want something inside as well: open the door and click it with that.
5. **Bolt it** with a wrench. The same rules as for a tower's door: opened with something in it, everything pours out within eight seconds and the unit stops.

| Machine | Parts | Inside, through the door |
|---|---|---|
| Chiller Skid | 2 Steel Drums, Compressor and Control Panel | nothing |
| Chiller Train, each section | 3 Steel Drums, Compressor and Control Panel | nothing |
| Heat Exchanger | 2 Steel Drums | 2 Tube Bundles, clicked right into its ends: it has no door |
| Gas Separator | Steel Drum | 2 Packing |
| Water Treatment | 3 Steel Drums | 2 Packing |
| Turboexpander | 2 Compressors and Control Panel | nothing |
| Electrolyzer | Tube Bundle, Steel Drum and Control Panel | nothing |
| LNG Vaporizer | 2 Tube Bundles and Industrial Fan | nothing |
| Cabin Furnace, each section | Stacks of Tower Shell for the walls and 3 Furnace Burners | 2 Tube Bundles |
| Big Cabin Furnace, each section of 5 x 5 | Stacks of Tower Shell for the walls and 5 Furnace Burners | 5 Tube Bundles |
| Cooling Tower, each cell | Stacks of Tower Shell for the walls and Industrial Fan | 4 Packing |
| Cold Box | Stacks of Tower Shell for the walls and Compressor | 3 Tube Bundles |

Hoppers and belts can bring all of it, the hatch and what goes inside too: the door bolts itself then. So one can go from its foundation to ready with nobody there.

Furnace, cooling tower and chiller train grow: go on with the same parts for the next section. What stands goes on working until the new section is closed; then click the unit with what the new section needs inside. The door can stay bolted for that. Sneak + wrench takes the last part or layer off. Breaking any piece takes the whole unit down and gives everything back.

**By ship.** A unit can be built on a Sable ship and flown in, whole, with what is in it. Hover within 4 blocks over an empty foundation of the same kind that has rotation: it is lowered onto it.

| Unit | Size | Takes | Gives |
|---|---|---|---|
| **Distillation Tower** | 3 x 3 to 5 x 5, built by hand | the feed of any distillation recipe, 20 to 80 mB per tick | the products at their height, heaviest lowest |
| **Cabin Furnace** | 3 deep, 3 to 15 long | ethane, propane, LPG, butane, naphtha or diesel, 10 mB per tick for each section; a quarter as much water; firebox fuel, 5 mB per tick for each section | hot charge gas |
| **Quench Tower** | like a distillation tower, best 5 x 5 | hot charge gas, twice as much water, once 2,000 mB of pyrolysis fuel oil | charge gas, a little fuel oil, warm water |
| **Heat Exchanger** (optional) | 5 x 3 x 3 | hot charge gas, 120 mB per tick; a quarter as much water | tempered charge gas; half as much steam |
| **Cooling Tower** | cells of 4 x 5, up to 10 | warm water, rotation | water, 2 % less |
| **Chiller Skid** | 4 x 2 | TFMG's cooling fluid, water, rotation, once 4,000 mB of refrigerant | 40 mB of chilled coolant per tick, 24 with propane or ethane; warm water |
| **Chiller Train** | 5 deep, 5 high, 1 to 3 sections of 5 | the same, 8,000 mB of refrigerant for each section | 100 mB per tick for each section, 60 with propane or ethane; warm water |

- **Cooling.** A cooled tower works two and a half times as fast. Ordinary ones take water, those for charge gas, ethylene and propylene take chilled coolant.
- **Flanges.** Pipes go only on the flanges you see. The ring behind one tells what it is for: yellow takes feed, fuel or a first filling, blue takes cooling, green gives a product, red gives the coolant back.
  Goggles name the flange you look at. Every flange takes ordinary and big pipes.
- **Power.** Every tower, furnace, cooling tower, chiller and cold box has a brass bearing for a shaft. Put a motor there. SU at 256 RPM; slower turning takes less and does less.

  | Unit | SU at 256 RPM | Large motors |
  |---|---|---|
  | Tower, 3 wide: 4, 14, 24 trays | 36,864, 98,304, 159,744 | 1 medium, 1, 2 |
  | Tower, 4 wide / 5 wide | half more / twice as much | |
  | Cabin Furnace, each section | 65,536 | 2 for three sections |
  | Big Cabin Furnace, each section | 196,608 | 2 |
  | Cooling Tower, each cell | 32,768 | 1 for three cells |
  | Chiller Skid | 98,304 | 1 |
  | Chiller Train, each section | 196,608 | 2 |
  | Cold Box | 294,912 | 3 |

  Towers and furnaces also work without rotation, at a quarter of their rate, and then a tower pushes nothing out: take its products away with pumps. With rotation its own pumps bring them through big pipes to tanks no more than two blocks higher than the outlet; for more height, or through small pipes, use a pump. What goes in always wants a pump.
  Config `[units] load` makes all of this more or less at once, `withoutRotation` is the quarter.
- **The chiller loop.** Yellow flange: coolant back from the columns. Green: chilled coolant to them. Red: warm water to the cooling tower. Blue: cold water from it. Fill in cooling fluid and water once; the cooling tower loses 2 % of the water.
- **Which pipe?** Ordinary pipes up to about 100 mB per tick, **Big Pipes** for everything larger. A Big Pipe is one block thick and joins tanks, towers, machines, pumps and small pipes. It holds nothing: what goes in at one end comes out at the others in the same tick, up to 16,000 mB per tick for a line of any length. Machines let their products run out into it by themselves, up to two blocks above the flange; everything else wants a pump. Click it with an empty hand to see what flows.
- **Saving heat, if you like.** A Heat Exchanger goes between the furnace and the quench tower. It boils water with the hot gas on its way through and needs no rotation. The quench tower then needs only as much water as gas, and no quench
  oil. Pipe the steam to the furnace in place of its water: it burns a fifth less fuel. Everything works without one.
- **From the control room.** Sneak + click any block of a unit with empty hands to link it. Readings: `flow`, `on`, `limit`, `heat`, `ready`, `feed`, `cooling`, `fuel`, `full` (its fullest outlet), `speed`, `trip`. It can be stopped, and turned down with
  `limit`, in percent. The emergency stop stops units too.
- **Slow start and trips, off unless you want them.** With `startupSeconds` a unit that has stood still comes up from a tenth to its full rate over that time, by itself. With `trips` a unit that runs out of cooling water shuts itself down after ten
  seconds, sends its gas to a flare within 96 blocks and raises an alarm. A click with an empty hand, or *Start* in the control room, starts it again. Nothing ever breaks, and nothing leaks unless somebody opens a door.
- **Starting without propylene.** Fill the chiller with propane or ethane from the associated gas. Propylene or ethylene later give full power.
- **Big Copper Pipe, Big Steel Pipe.** Create's and TFMG's fluid pipe at double size, 2 x 2 blocks. Click a large flange and the pipe starts right on it; click a piece to go on. Bends and ends get flanges, a pipe on the
  ground gets saddles. All joined pieces are one tank of 64 buckets each. A tank it touches levels out with it, but **nothing runs uphill**: a tank gives only what stands above the highest piece of the line. The rest, and everything that has to go up, wants a pump. One dye colors the whole line, a wet sponge takes it off. Keep units an even number of blocks apart, then lines from both meet exactly; one block aside
  they still join, but do not look as neat.
- **CROWNS.** Cooling towers can take the hot water of that mod's reactors and turbines and give plain cold water back. Off by default: set `crownsHotWater` under `[units]` to `true`. Its machines are never touched, only the water, so it costs nothing.

**Lag.** A unit works once a second and its other blocks do nothing at all. Measured: 36 units with 200 pieces of big pipe take 0.06 ms of a server tick, 12 tall towers 0.02 ms. The many shapes of the tower blocks are worked out when they are
first seen, which saves some 1.5 GB of memory against the ordinary way.

What your own computer draws is up to you, in the config screen of the mod under *My graphics* (or `[detail]` in `config/tfmgpetro-client.toml`):

| Setting | Default | What it does | 12 towers | 28 machines |
|---|---|---|---|---|
| none of them | | everything is drawn | 21 ms | 12 ms |
| `hideClosedInsides` | on | leaves out the inside of a tower with no window, while the door is shut and you are outside | 12 ms | |
| `simplerFromBlocks` | 64 | towers and machines lose their bolts and small edges from that far away, 0 for never | 5 to 6 ms, all of them far off | 10 ms, some of them far off |
| `lowDetail` | off | no bolts and small edges anywhere, also close by | 5 ms | 6 ms |

The times are what they add to a frame on a computer **without a graphics card**; with one all of it stays far below a millisecond.

Config: `[units]`.

## Oil and gas wells

What is in the ground is worked out from the seed of the world. **Nothing is generated**, so land that has long been explored has it too. TFMG's own deposits and pumpjacks stay as they are.

1. **Look.** A **Seismic Scanner** shows a map of 512 by 512 blocks round you: orange is oil, blue is gas, the brighter the richer. Striped is **shale**: wide, mostly gas, but it has to be fracked. Dark is nothing.
2. **Drill.** Put a **Drill Head** over the spot and stack **Drill Stems** on it. They hang together as one string. Something has to push the string down: a **Mechanical Piston** with extension poles, a rope pulley, a gantry, whatever moves blocks in Create. At the end of a stroke pull the piston back, put more stems on, push again. Set the piston one whole stroke and two blocks above the table: ten extension poles, piston twelve blocks above the head. Then there is room for ten new stems above the ground each time. Click the string with a stack of stems, each goes on top.
   A **Rotary Table** beside the string turns it, with a shaft from behind (12,288 SU at 256 RPM). A string that does not turn does not cut. Pipe **Drilling Mud** (water and clay in a mixer) into the table and it goes twice as fast. What is cut goes into a chest, vault or hopper that touches the table, or drops on top of it. A comparator on it gives a full signal when the well is through.
   Nothing wears out, but head and stems stay in the ground: a well takes a stem for every block. TFMG's **industrial pipe** can be used in the string as well.
3. **Through the bedrock.** The string cuts the bedrock too, except for the last layer. That one it opens and taps what is there, so there is no hole into the void. It stops at anything that somebody has built, and the table says what and where.
   **On a Sable ship** the table holds the ship still and level over the hole as long as the string is in the ground, and leaves the string there when the well is through. Set the piston one stroke above the table: while it goes back, the string has to touch the table or the hull, or it falls off the ship.
4. **Flow.** Put a **Wellhead** on top of the string and take the liquids away with pumps. Raw gas leaves it at the front, crude oil at the back. A new well flows by itself, up to 160 mB of gas and 60 mB of oil per tick. In a few hours of flowing it weakens to a third and **stays there, it never runs dry**. A shaft from above pumps it and brings about half of its full flow more.
   You can also set a **pumpjack of TFMG** on the string instead: it finds the oil at the bottom like in one of TFMG's own deposits. Redstone shuts a well. Wells closer than 24 blocks share what is there.

Drilling Rigs from before 0.8.45 still work with the pipes and casing they have, but neither can be crafted any more.

**Fracking.** A well in shale gives nothing until the rock is cracked. For that you **build a skid** and haul it from well to well, on a Sable ship or truck, or just on the ground. Three blocks do the work, everything round them is up to you:
- **Frac Pump Heads:** line them up on one shaft. Each moves 50 mB per tick at 256 RPM for 8,192 SU. The rock cracks from 150 mB per tick on, so it takes three or more; with less most of it leaks away.
- **Frac Fluid:** a Create **Mechanical Mixer** over a **Basin** makes it from 1000 mB water, one sand and 5 mB ethylene glycol. The pump heads take it from a tank or Basin that touches one of them, or from a pipe into one. A skid drinks faster than one mixer makes it, so pump it into a big tank first and put that against a head.
  Worlds that have the old Frac Mixer block keep it working, it is only no longer made.
- **Frac Interface:** works like Create's Portable Fluid Interface, only for a wellhead. Put it against the row so that it looks at the well, for example out of the bottom of a ship. Hold still with a wellhead within 8 blocks in front of it, and a copper arm comes out,
  leans over if it has to and locks on; the job starts by itself. Move off and it lets go. Click it to stop, redstone stops it too. An **empty tank against it** takes the dirty water back.

A frack takes 400 buckets, a little over two minutes with three pump heads. The **well remembers how far it is**, so a small skid can go home and come again. Two fifths of the water come back as **Produced Water**; without a tank on the skid it waits in the
wellhead and comes out at its sides. A **Water Treatment Skid** cleans it for the next frack. The gas weakens like in any other well, and another frack brings it back to full. The rig and the pumps can be on the same ship.
Create's own trains and contraptions stop the machines on them, so it has to be a Sable vehicle or stand on the ground.

Nothing leaks, explodes or shakes. Everything is in the config under `[wells]`: speeds, flows, how fast wells weaken (0 = never), and the size of the fields.

## Gas plant and LNG

All of these are single machines like the big units: place one, pipe to its flanges, look at it with goggles. In TFMG's vats every step up to dry gas can be done on a small scale too.

| Machine | Takes | Gives |
|---|---|---|
| **Gas Separator** | raw gas, 240 mB per tick | sour gas, condensate, produced water |
| **Amine Tower** | sour gas, 120 mB per tick; a little steam; once 4,000 mB of amine solution | sweet gas, hydrogen sulfide, carbon dioxide |
| **Glycol Tower** | sweet gas, 120 mB per tick; a little steam; once 4,000 mB of ethylene glycol | **natural gas**, a little water |
| **Turboexpander** | natural gas, 120 mB per tick | cold gas, and 8,192 SU at its front |
| **Distillation Tower** | cold gas, with chilled coolant | methane, ethane, propane, butane |
| **Cold Box** | methane, 100 mB per tick; as much chilled coolant; once 8,000 mB of mixed refrigerant; 294,912 SU at 256 RPM | **LNG**, a tenth of the volume; the coolant back |
| **LNG Vaporizer** | LNG, 20 mB per tick; five times as much water | ten times as much methane; the water back |

- **The cold in two steps.** A chiller cools the cooling fluid to chilled coolant, and that cools the mixed refrigerant in the cold box, which gets down to minus 162 degrees. Mixed refrigerant is nitrogen, methane, ethane and propane from a vat. It is filled in once.
- **Without a turboexpander** a column splits natural gas as well, but gets only half of the ethane and propane.
- **Hydrogen sulfide** becomes sulfur in a vat (Claus). **Condensate** becomes naphtha and gasoline in a column.
- **LNG** burns ten times as long as methane, superheats a burner, and is a strong fuel for Create: Propulsion thrusters.
- **LNG is kept in a normal Large Steel Tank**, like everything else. Nothing boils off. The vaporizer takes warm water too and gives cold water back, so it helps to cool the plant.
- **Amine solution** is made of ethylene oxide, ammonia and water in a vat.

Config: `[gas]`.

## Large steel tank

A premium storage tank for tank farms, in steel only. Holds 8 buckets per block like a normal tank, but forms tanks up to
**48 x 48 x 48** (884,736 buckets) instead of 3 x 3. Any box shape works, square or not. The limits are in
`config/tfmgpetro-common.toml` (`maxLargeTankWidth`, `maxLargeTankHeight`, up to 64).

**Recipe** (makes 8): 4 TFMG steel fluid tanks, 4 heavy plates, 1 screw.

| Do this | To |
|---|---|
| Click a side with tanks in hand | Add a whole layer there, if you carry enough. Sneak for one block. |
| Click with a dye | Color the panels of the whole tank (uses 1 dye) |
| Sneak + click with a dye | Color the trim: rims and corners |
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

- **Tank Transmitter:** goes on the side of a tank. Shows the percentage and gives redstone at a level you pick. Empty hand
  raises the level by 10, sneaking switches between "at or above" and "below". Comparators read it too.
- **Flare overflow:** stand a TFMG **flarestack** on the lid and it burns off whatever goes over 95 % (`flareOverflowPercent`),
  as long as the fluid burns.
- **Display boards:** a Create display link on a tank or gauge can show that tank, or a list of every large tank within 96
  blocks (`displayBoardTankRange`).
- **Dyeable Steel Ladder** and **Steel Catwalk:** take the same dyes; one dye does everything connected. The catwalk puts up its
  own railings, and a wrench opens or closes one side.

**Fires** are switched off unless you want them, see *Fires and firefighting*.

**The same plant, old and new.** Six pipelines with big pumps, 24 large tanks, 2 big flares and 12 TFMG steel tanks with fluid going in and out took 2.0 ms per server tick with version 0.7.4 and takes 0.5 ms now, and a third less processor time for drawing it. Nearly all of the first is the fix for TFMG's own tanks.

**Why it doesn't lag.** Every block of a Create tank has its own data and ticks, and every pump stroke goes over all of
them. Here one corner block holds the whole tank and the rest are plain blocks. Clients are updated at most twice a second,
comparators only when their signal changes. Measured in the self-test: 0.1 microseconds per pump stroke for a 48x48x48
tank, against about 50 for Create's largest (3x3x32).

## How many vats?

A chemical vat does **one batch at a time, however large it is**. More speed means more vats, not bigger ones. For one crude column at full rate and two cabin furnaces of five sections
(one on ethane, one on naphtha) no step needs more than three vats. `python3 tools/check_balance.py` prints the whole list and also checks that nothing sells for less than what went into it.

## Fires and firefighting

**Off by default.** Set `mode` under `[tankFires]` in `config/tfmgpetro-common.toml` to `SAFE`, `LEAKS` or `FULL` and run `/reload`, which also brings the recipes of the gear.
Worlds that ran an older version keep what is written in their file, and that was `SAFE`.

- **What burns:** large steel tanks with fuel in them, and columns, cabin furnaces, quench towers and heat exchangers that hold fuel.
- **What lights them:** lightning (a lightning rod close by draws it away), explosions, burning arrows of players, flint and steel, and a real fire that burns right beside them for a few seconds. Mobs never light anything, creepers included.
- **Oils, diesels, kerosene and jet fuel** burn. **Gases, naphtha, gasoline** and other light fuels explode after five seconds.
- After ten seconds a fire goes over to tanks and units within 4 blocks. It ends by itself after two minutes.
- A unit on fire stands still and loses what is in it. The fire never damages it.

**Leaks:** an open door of a tower or machine lets everything out, at every setting. The puddle grows with what ran out and dries up over some minutes. With `LEAKS` or `FULL` there is more to it:
- **Holes:** burning arrows, bullets and cannon shots of players punch holes in tanks, towers and machines. The fuller it is above the hole, the harder it comes out. Below the hole nothing leaks.
- **Any flame lights a puddle:** a fire, lava, a campfire, a burning arrow, a player who burns. All of it burns at once, hurts whoever stands in it and runs up to the hole or the open door. Gas and gasoline go off first.
- **To stop it:** water or foam on the puddle, water on the tank, then click each hole with a Heavy Plate. A shut door also puts the machine out.
- **`FULL`:** a tank of gas or gasoline that explodes is gone, and what is left of the fuel burns on the ground. The more there was in it the bigger the bang. In `LEAKS` it is only torn and leaks.
- Create Big Cannons, NTGL and Create Gunsmithing work if they are there. Plain bullets only make holes; incendiary rounds, flames, rockets and explosive shells light what they hit.

**Fire Monitor:** a water cannon that looks after itself. Pipe in water or foam from any side. It sees a fire within 48 blocks, turns to it and puts it out with 200 mB per tick.
- **As long as its jet is on a fire, that fire neither explodes nor spreads.** So one close to every tank of gasoline is worth it.
- A small tank takes 5 buckets of water, one of 30 x 30 about 140. Several monitors add up.
- A comparator gives a signal while something burns. A redstone signal makes it spray where it points, which also puts out burning blocks.
- In a control system it is an `FM` with `flow`, `fire`, `level` and `on`. Tanks and big units have a `fire` reading too: `when TK-1.fire` can shut valves and sound the siren.

**Firefighting Foam:** 950 water and 50 ethylene glycol in a mixer. Does four times as much as water.

**Fire Extinguisher:** hold right click. For small tanks, burning blocks and burning friends. Holds 4 buckets of foam; fill it by spout or at a tank of foam. A water bucket puts out any tank or unit too, if you get close enough.

| Setting | Default | |
|---|---|---|
| `mode` | `OFF` | `OFF`: nothing burns. `SAFE`: fire and bangs that hurt whoever is close but never touch blocks. `LEAKS`: also holes, spills and burning puddles, still no block is broken. `FULL`: all of that, explosions break blocks and fire spreads to the surroundings. |
| `explosions` | `true` | `false`: light fuels only burn too |
| `explosionsIgniteTanks` | `true` | Whether TNT and shells light tanks and units. Creepers never do |
| `lightningIgnites` | `true` | |
| `spreadToNeighbours` | `true` | |
| `bigUnitsBurn` | `true` | |
| `burnSeconds` | 120 | |
| `fuseSeconds` | 5 | Time until something explodes |
| `burnPercentPerSecond` | 0.25 | How fast a fire uses up a tank |
| `maxExplosionPower` | 8 | TNT is 4 |
| `maxTankBlast` | 14 | The same for a tank that bursts in `FULL` |
| `explosionFluidLossPercent` | 20 | |
| `gunsAndCannons` | `true` | Whether bullets and cannon shots do anything |
| `holesPerMachine`, `holeRate` | 6, 250 | Most holes, and mB per second with one block of fluid above |
| `largestPuddle` | 300 | In blocks |
| `monitorRate`, `monitorRange` | 200, 48 | |

**Lag:** without a fire a monitor looks at one empty list twice a second. A leak works once a second, with one puddle and one fire for each tank or machine.

## TFMG's own steel tanks

They work as before, with much less lag. Every bit of fluid going in or out made TFMG's steel tank visit all of its blocks. Now it only does that when a
comparator or its light would show something else, and otherwise twice a second. Blocks that only stand there are no longer asked to draw something every
frame. Measured with 24 tanks of 3 x 3 x 16 being filled and drained: 3 ms per server tick before, 0.05 ms now. `fasterSteelTanks = false` turns it off.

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
- One dye colors the whole stack, **sneak + dye** a single piece, for red and white bands.
- The cap also works straight on a pipe, a pump or a tank, without a stack.

**Weak PC?** Set *Flames on my screen* to low in the flare window or the config menu (Mods > this mod > Config): plain fire, no glow.
Only you see the difference.

Config, `[flare]`: `maxPerTick`, `smallMaxPerTick`, `smallOverflowPercent`, `flameHeight`, `smallFlameHeight`, `visibleDistance`, `flameSize`, `glowStrength`, `flameHurts`, `sound`, `roarVolume`, `igniteVolume`,
`soundDistance`.

The fire is made of glowing cubes: a Blender gas simulation (`tools/fire_sim.py`) cut into cubes by `tools/fire_voxels.py`. It comes out of
the burner tube in the middle of the cap, steam jets from the ring around it, and the pilot on the side is always lit. The sounds are made
by `tools/flare_sounds.py`.

## Pumps

| at 256 RPM | blocks | mB per tick | stress | pipeline |
|---|---|---|---|---|
| **Utility Pump** | 1 | 384 | 2,048 SU | no |
| **Boiler Feed Pump** | 3 long | 640, enough for 3 fully grown boilers | 3,072 SU | no |
| **Between-Bearings Pump** | 3 x 3, 2 high | 1,024 | 32,768 SU | 500 blocks |
| **Large Between-Bearings Pump** | 5 x 5, 3 high | 3,072 | 81,920 SU | 1,500 blocks |

- The two **between-bearings** pumps take the shaft from either side (on the large one it sits one block up) and pipes front and back,
  at the bottom. They reach **128 pipes** each way. A wrench on a **pipe end** reverses the flow, on the **casing** it swaps the top for
  glass so you can see the impellers turn.
- The **utility** and **boiler feed** pumps take the shaft on one end, draw from the flange on the other end and pump **upwards**. They reach
  as far as a mechanical pump. A wrench turns the utility pump.
- All of them take dye and work with every Create and TFMG pipe.

Config: `[bigPump]`, `[largePump]`, `[feedPump]`, `[utilityPump]`, each with `flow` and `suPerRpm`. Models are made by `tools/plant_models.py`.


## Electric motors

| at 256 RPM | blocks | stress capacity | power at full load |
|---|---|---|---|
| **Small** | 1 | 4,096 SU | 133 FE per tick |
| **Medium** | 3 long | 40,960 SU | 1,333 FE per tick |
| **Large** | 3 x 3 x 3 | 98,304 SU | 3,200 FE per tick |
| **Extra Large** | 5 wide, 7 long, 5 high | 393,216 SU | 12,800 FE per tick, high voltage only |

- Take **Forge Energy on every block**, from any mod's cable, and **the wires of Create: Power Grid** at the red and blue terminals on top. Both at once
  is fine, see Power Grid. Nothing in this mod needs TFMG's voltage.
- Click with an empty hand for **speed, start and stop**. A wrench turns it the other way around. Redstone on any part turns it down: 0 is the
  set speed, 15 stops it. The display on top shows the speed. Takes dye.
- They only use as much as the load on the shaft needs, and some when idling: a quarter of their full power on wires or a power duct, a twentieth on plain FE.
- They hold **one second** of power. When none comes in any more they stop, and they start again when it is back. With too little they run and pause in turns.
- **On wires the volts have to fit.** A dial sets what the motor is rated for: 120, 240 or 480 V, 240 when new. Hold right click on it and scroll, or use the window
  or the control system (`rated`). It is on both sides of the small and medium motor and above the shaft of the large one. The name plate shows it.
  - Below 80% of that the motor gets weak and stalls: *Too few volts*. It tries again by itself.
  - Above 125% it trips with a bang: *Too many volts*. Bring the volts down or set the dial, then click it with an empty hand.
  - A load it cannot turn makes it draw up to five times its power for three seconds, then it trips too.
  - With FE only, from cables or Cable Trays, there are no volts to mind.
- **High Voltage Kit**: click it onto a **large** motor and it also runs on **4,160** and **13,800 V**, with thin wires or with a Power Duct on top. A wrench on the box takes it off.
- **Extra Large Motor**: lay its foundation, then click 2 Stators, a Rotor, Bushings and a Control Panel onto it. It runs on 4,160 or 13,800 V only: a Power Duct at the back or a side,
  or wires on the two insulators in front.
- Placed next to a shaft they line up with it, otherwise the shaft points at you.

**Where does a motor get its power?** From one of three, and it needs only one. Goggles say which it runs on right now:
- **Wires** of Power Grid on the red and blue screws. *Wires: 240 V, takes ...*
- **FE** from a block right beside it: a Cable Tray that goes into it, or a cable or machine of any mod. *Runs on FE from: Cable Tray*. FE has no volts.
- **A Power Duct** on top of a large motor with a High Voltage Kit, or at the back or a side of the Extra Large one.

The number *1333 / 2666 FE* is its own small buffer, not a supply. When nothing comes in it stops and says why: no wires, only one wire,
wired but 0 V (check the breaker), or too few volts. What is left in the buffer is *kept, not used now*.

**Where do the wires go?** On the red and blue screws **on top** of the small, medium and large motor, and on the two insulators **low at the front** of the Extra Large one.
A High Voltage Kit moves them to the two big insulators on the box it adds.

Config, `[motors]`: capacity of each, idling (`smallIdle`, `mediumIdle`, `largeIdle`, `extraIdle`, `idleOnFe`, in percent) and `suPerFe`. The default needs a little more power per SU than the motors of Crafts & Additions and
New Age, so running their generators from it gains nothing.

## Control system (DCS)

1. Place a **Control Computer**. It gives you a 4-digit **plant code**.
2. **Sneak + click** a motor, pump, tap, Tank Transmitter, flare, flow meter, pressure gauge, valve, big unit, rotary table, wellhead, dock of Ports & Freight, power pylon, feeder breaker, gauge or switch of Power Grid, control redstone box or pipeline terminal **with empty hands**.
   Type the code and a tag such as `TK-1`. No transmitters, any distance, any dimension. Create's and TFMG's fluid tanks work too.
   A tank is linked through a **Tank Transmitter** on its side; sneaking up to a tank itself does nothing. A **Control Box** gives and reads redstone: put it next to a Clutch or Gearshift of Create to switch those.
   **A rule without writing:** on the PLANT page click a device, **Make a rule**, then click what should be switched. A card shows the rule as a sentence: when TK-1 is above 90, M-2 on, and off again below 75, with an alarm if you like. *Add rule and run*, done.
   **Groups:** *Group* puts a device into a part of the plant, such as Crude or Tank farm. Over the plan there is a button for each, so a large plant can be looked at one part at a time. Devices snap to a grid when they are dragged. NO FLOW means open or running, and still nothing comes through.
3. Click the computer, a **Control Desk** or a wall of **LCD Panels** (they join up like display boards; wrench = next page).

- A **Control Tablet** is the control room in your hand. Click a computer or screen with it once, then use it anywhere, in any dimension (config `tabletRange`).
- **PLANT**: every device with its reading. Drag them where you want them, draw pipes between them, click one to start, stop or set it.
- **START**: what is linked, what is still missing and what to do next. A new plant opens on it, and a click on a line goes to the right page.
- **FARM**: tank farm and pipelines, see below. **POWER**: batteries, power lines and motors, and what happens when power is short, see below.
- **TRENDS** (30 minutes), **ALARMS** (three priorities, acknowledge), **LOG** (who or what changed something), **SETUP** (players who may change things).
- **BLOCKS** and **SCRIPT** are the same program: drag blocks together, or type and paste text. *Dry run* tells what would happen without doing it.
- The red button (window or desk) is the **emergency stop**: motors and pumps first, then taps and lines, then flares burn off what is left. It
  stays stopped until somebody presses *Reset stop*. Anybody can press the button on a desk.
- The program runs with nobody near. A device that is not loaded shows its last value in gray; orders wait for it, rules that need it do
  nothing and a NO SIGNAL alarm comes. Pipelines always answer.

```
rule "Base tank full"
  when TK-3 > 90 for 3s
  alarm high "TK-3 at {TK-3.level}%"
  set TP-1.amount 0
end

interlock "TK-1 empty"
  when TK-1 < 5
  block M-101
end

hold FT-1.flow at 800 with M-101.speed from 64 to 256
```

Big units, with a sequence that brings up a cracking line and one rule that saves it:

```
sequence "Start cracking"
  set CT-1 on
  set QT-1 on
  wait until QT-1.cooling > 50
  set CF-1.limit 40
  set CF-1 on
  wait until CF-1.heat > 95
  ramp CF-1.limit to 100 over 60s
end

rule "Quench is full"
  when QT-1.full > 90
  set CF-1.limit 25
end
```

**Write it for me**, on the BLOCKS and SCRIPT pages, adds a start-up, a shutdown and alarms for everything that is linked. Keep the suggested tags (`CF-1`, `QT-1`, `C-1`), it tells units apart by them.

A startup and a shutdown, as two buttons on the PLANT page:

```
sequence "Start up"
  announce "Starting up, stand clear"
  set PL-1 on
  wait 5s
  set M-101 on
  ramp M-101.speed to 200 over 60s
end

sequence "Shut down"
  ramp M-101.speed to 0 over 20s
  set M-101 off
  wait until P-101.flow < 5
  set PL-1 off
end
```

The emergency stop cancels every sequence.

| Line | Does |
|---|---|
| `rule "name"` ... `end` | `when X`, `when X for 5s` or `every 10s` first, then what to do, in order |
| `interlock "why"` ... `end` | `when X`, then `block TAG`: keeps it stopped and shows why |
| `hold X at 60 with TAG.speed from 0 to 256` | automatic control. `from 256 to 0` if more speed makes X fall |
| `sequence "name"` ... `end` | steps in order, without a `when`. It gets a button on the PLANT page: click to start, click again to cancel. The button counts the steps. |
| `start "name"` | starts a sequence from a rule or another sequence |
| `fill TK-1 TK-2 through V-1 V-2 up to 95` | tank farm: fills one tank after the other. Each tank has its own valve, tap, pump or motor. A full one is topped up once it is 5 % lower. |
| `empty TK-1 TK-2 through V-1 V-2 down to 5` | the same the other way around |
| `if X` ... `else` ... `end`, `repeat 3` ... `end` | |
| `set TAG on`, `set TAG.speed 128`, `set $name $name + 1` | `$name` is a number the plant remembers |
| `ramp TAG.speed to 200 over 30s`, `wait 10s`, `wait until X` | |
| `alarm low/high/critical "text"`, `log "text"`, `shutdown "why"`, `# note` | `{TK-1.level}` in a text is filled in |

`X` can use `+ - * / < > <= >= = != and or not ( )`, `min max abs round`, `signal(TAG)`, `age(TAG)` and `hour` (0 to 24, by the sun).
Setting something by hand puts it on MANUAL, the program leaves it alone until you press AUTO. Operators can move programs in and out of
files: `/tfmgpetro dcs list`, `export <code>`, `import <code>`, `reload` (`<world>/tfmgpetro/dcs/<code>.txt`; a file with a mistake changes nothing).

### Code: Lua from CC: Tweaked and Gadgets & Gizmos

With **CC: Tweaked** installed the Control Computer is a peripheral called `control_room`. Put a computer, a turtle or an **Advanced Control Computer** of Gadgets & Gizmos next to it, or join them with wired modems.

Every CC computer knows the command **`dcs`** (`help dcs` tells more):

| Command | What it does |
|---|---|
| `dcs show` | the whole plant, live, on a monitor if there is one |
| `dcs list`, `dcs read TK-1` | devices and readings |
| `dcs set M-1 128`, `dcs set M-1 off` | set something |
| `dcs start Start up`, `dcs alarms`, `dcs stop` | sequences, alarms, emergency stop |
| `dcs save plan.txt`, `dcs load plan.txt` | the plant's own program as a file, to `edit` or to share |

In your own programs:

```lua
local room = peripheral.find("control_room")
while true do
  local level = room.read("TK-1")          -- the main reading, or read("TK-1", "amount")
  if level and level > 90 then
    local ok, why = room.off("M-1")        -- false and why, if an interlock or the emergency stop is against it
    if not ok then print(why) end
  end
  room.share("PC-1", level or 0)           -- a number of your own; rules in the SCRIPT page can use PC-1
  sleep(1)
end
```

- **Look:** `devices()`, `device(tag)`, `read(tag, [reading])`, `history(tag)`, `alarms()`, `sequences()`, `getLog()`, `isStopped()`, `getName()`, `getCode()`, `canControl()`
- **Do:** `write(tag, value)` or `write(tag, setting, value)`, `on(tag)`, `off(tag)`, `start(sequence)`, `cancel(sequence)`, `raise(text, [1 to 3])`, `clear(text)`, `acknowledge()`, `announce(text)`, `log(text)`, `emergencyStop([reason])`
- **The plant's own program:** `getProgram()` gives text, whether it runs, and its error; `setProgram(text, [run])` changes nothing if there is a mistake in it; `tryProgram(text)` is the dry run
- **Shared values:** `share("PC-1", 5)` makes a device `PC-1` on the PLANT page. Rules read it (`when PC-1 > 4`) and set it (`set PC-2 7`), your code reads it back with `read("PC-2")`. Up to 64
- **Events:** `dcs_alarm` (side, priority, text, by), `dcs_alarm_over` (side, text, by), `dcs_set` (side, tag, setting, value), `dcs_stop` (side, reason, who), `dcs_reset` (side, who)

Code works like the plant's own program: it cannot touch what is on manual, get past an interlock or start anything after an emergency stop, and only a person can reset that. A **Control Desk** or an **LCD Panel** is a `control_room` as well, but only for looking. Every call takes one game tick, so ask for `devices()` once instead of reading twenty tags.

### Live link: an assistant outside the game

**SETUP > Live link** puts the plant into files, so that something outside the game, an AI assistant like Claude for example, can watch it and steer it while it runs. It is off until somebody who may change the plant switches it on. Whoever can write into the world folder can then do what the owner can do, taking back an emergency stop included.

In `<world>/tfmgpetro/live/<code>/`:

| File | |
|---|---|
| `status.json` | written every second: readings, alarms, sequences, log |
| `program.txt` | the plant's program. Save it, and it runs within a second; with a mistake in it nothing changes, and `status.json` says which line |
| `do.txt` | orders, one a line. It vanishes when they are done |
| `done.txt` | what came of each order |

Orders: `set M-1.speed 128`, `on M-1`, `off M-1`, `auto M-1`, `manual M-1`, `start Start up`, `cancel Start up`, `stop why`, `reset`, `ack`, `raise 2 text`, `clear text`, `say text`, `log text`, `share PC-1 5`, `run`, `halt`, `try`, `name New name`, `scan 24` (what stands near the computer and is not linked yet), `link TK-1 100 64 -20`, `unlink TK-1`.

`tools/dcs_live.py` does all of this from a command line: `dcs_live.py <world> <code> show`, `watch`, `do "set M-1 128"`, `load program.txt`, `log`.

The pipe is steel with a bolted joint every four blocks. Dye colors its **bands**, about one in every four blocks, and the pipe itself stays steel.

## Buried pipes and bridges

- **Bury a pipe**: click it with grass, dirt, sand, gravel, stone, concrete and the like (one block each), or hold that in the other hand while you
  place pipes. It then looks exactly like the ground. The wrench digs it out and gives the block back; breaking it drops both.
- **Posts**: click the underside of a pipe or a big pipe with Create's **Metal Girder** or a truss of TFMG and a post goes down to the ground by itself, up to
  64 blocks and as far as the stack lasts. Sneak places one, like any block. **Pipe Bridge**: a truss that runs along below the pipe across a gap. Pipes clamp to both by themselves.

## Tank farm and pipelines

The **FARM** page of the control system sends several products down one line, one after the other. It shows every linked tank with what is in it, and every line with what is on its way.

1. Build it once: every tank at the sending end gets a pump and a Control Valve (or Metering Valve or tap) that leads to the same Pipeline Terminal. At the far end a **Sorting Valve** shares the products out to their tanks. It has room for three products, and a fourth outlet for the rest.
2. Link the tanks, the valves and one terminal of the line.
3. On the FARM page choose *From*, *Through*, *Pipeline* and *To* and press *Add route*, one for each product. Click a route to change it.

- **AUTO**: whenever the line is free, the far tank that is lowest gets the next lot (200 buckets unless you change it). It stops at 95 % and counts what is still in the pipe, so nothing runs over. The near tank keeps 5 %.
- **Send**: type how many buckets and it sends that much once, before anything on AUTO. With a Metering Valve that is exact to the bucket, with others it can be off by a second's flow.
- It never sends into a tank with another product in it. When nothing flows for a minute it raises an alarm, tries the next route and comes back after two minutes.
- Both ends have to be loaded while it works, the line between them does not. A Light Post keeps an end loaded.
- Working a valve by hand puts it on MANUAL, and the farm leaves it alone until you press AUTO there.

## When power is short

The **POWER** page shows what the motors use, how full batteries and power lines are, and slows motors down by itself while there is too little.

- **Power is short** when a linked battery is below 20 % and falling, when a linked power line cannot give what is wanted, or when a linked motor does not get enough.
- It then goes down in ten steps, three seconds each, until it is enough. Click a motor on the page to choose whether it is slowed **first**, in the **middle**, **last** or **never**. No motor goes below a quarter of the speed it is set to, and that setting is kept.
- When there is enough again and batteries are back at 35 %, it goes up again step by step. If that was too early it waits longer the next time.
- An alarm tells about it. Programs can read `$saving`, 0 to 10, to stop other things as well. The button on the page switches all of it off.
- Only what turns is slowed. Lights and other mods' machines are left to the Breaker Panel.

## Control valve and manifold

**Rotation moves liquids, valves do not.** Nothing here draws from a tank by itself: put a pump in front. What a pump pushes into a valve goes on out of it, through the pipes behind it too, so one pump does for both sides.

- **Control Valve**: runs on signals only, there is nothing to set by hand. It is wide open until **redstone** closes it: 0 is full flow, 8 about half, 15 shut, always measured by what the pump in front of it gives. In a **control system**
  `CV-1.open = 40` opens it to 40 percent, `CV-1.on = 0` shuts it, and `CV-1.amount = 200` never lets more than 200 mB per tick through. The lowest of these counts. A comparator reads the flow, a click says how far it is open.
- **Flow Meter with a cut-off**: click the meter and set how many buckets may pass. When they have, it **shuts the Control Valve on the same line**, up to 32 pipes away, and its comparator gives full signal. A redstone pulse or a new setting starts
  again. With a valve, metering pump or pipeline on the line it counts to the drop, on Create pipes alone it goes by the pressure. In a control system: `FT-1.batch = 8`, and `FT-1.total` reads what has passed.
- **Manifold**: one block for up to six pipes. Click it anywhere for a window with all six sides, also those with a tank on them: what is connected, in or out, and
  the share, typed or scrolled. Every side has a **colored dot**, the same in the window, with goggles and on the block, and the side you point at in the window lights up. The wrench switches in and out as well. What a
  full outlet cannot take goes to the others. A control system can set the shares too; it calls the sides up, down, north and so on.

## Metering pump

**Metering Pump.** A small pump for small, exact amounts: from 1 mB to 128 buckets for every redstone pulse, or without a stop. It draws from behind and pushes out in front, from tanks as well as through pipes, and takes a shaft right across.
- It moves a quarter of its RPM in mB per tick, 64 at 256 RPM, for 1,024 SU. That is half of what a mechanical pump does for the same: exactness costs.
- Click it to set the amount and to choose between *Stops after the amount* and *Keeps pumping*. *Run one now* does the same as a pulse. A comparator gives full signal while it runs.
- In a control system it reads and works like a metering valve: `.batch`, `.run`, `.on`.

## Metering valve

**Metering Valve.** Flow meter and shut-off valve in one block, for large amounts. Set how many buckets it should let through. Every time it gets a redstone pulse, it lets exactly that much through, from back to front, and shuts again. The next pulse does the same once more.
- Click it to set the buckets, from 0.001 to 1,000. *Run one now* does the same as a pulse.
- A lever that stays on gives one batch. Switch it off and on again for the next. Pulses that come while a batch is running do nothing.
- **It needs a pump in front of it.** If the line runs dry or the tank behind it is full, it waits and gives the rest later. It lets through at most 500 mB per tick (`[trade] meterRate`).
- A comparator gives full signal while it runs and nothing when it is done, so a machine can wait for it.
- In a control system, `MV-1.batch = 8` sets the buckets, `MV-1.run = 1` starts a batch, and `MV-1.run` reads 0 when it is done.

## Selling

**Metering Valve for money.** The metering valve (see *Metering valve*) can sell what goes through it. Press *Sell it for money* in its window. It then stays shut until somebody pays and lets through exactly what they bought. There is no hose: the pipe goes on to wherever you lay it.
- Set the price: hold the item it should cost and press *Use what I hold*, then set how many and how many buckets that buys.
- Buyers click it and choose one lot, ten or all they can pay. Belts and hoppers can pay too. Lots nobody has touched yet can be paid back.
- While it sells, only you can take the money, change it, turn it or break it. Hoppers may empty the till if you allow it. A redstone signal keeps it shut.
- *Stop selling, use redstone* gives you what is in the till and turns it back into a plain metering valve.

**Selling to ships.** Boat docks and air docks, with buyers' ships, freight between docks, contracts and ports, are a mod of their own: **Ports & Freight**, in a separate experimental repository. It buys everything this
mod makes. Its docks can be linked to a control system here (`XD-1.orders`, `.left`, `.flow`, `.filled`).

## Fertilizer, roads and plastic

- **Fertilizer** is bone meal for a field of 5 x 5 blocks. Works by hand, from dispensers and with deployers. Make it from ammonia and carbon dioxide in a vat, or mix nitrate, sulfur and bone meal.
- **Road** is made from TFMG's asphalt, in a crafting table or straight from liquid asphalt and gravel in a mixer. It is a fifth faster to walk on. White or yellow dye paints a line: middle, dashed, edge, double, crossing, arrow,
  stop. New blocks go on with the line of the one they are put against. There are slabs too.
- **Colored plastic** in 16 colors, as blocks, slabs and stairs: mix 1,000 mB of molten plastic with one dye for 8 blocks, or dye plastic blocks.

## Plant dressing

Caged ladders, catwalk stairs, pipe racks that join up to one wide frame, safety signs (click for the next one), bulkhead lights and hazard striped steel. They are plain blocks and cost nothing while they stand there. Stairs, ladders and racks take dye.

## Light and power

- **Light Post** (FE at its foot) and **Solar Light Post** (own panel, needs open sky): light the area (32 / 24 blocks around), stop monsters from
  appearing there by themselves and keep their chunk loaded. Click = on/off, wrench = chunk loading, at most 16 loading posts per dimension.
  With power running out the light goes first, then the monster guard, the chunk last. The wired one lasts about 7 minutes without power, the
  solar one a night and a rainy day. A wired post that runs dry where nobody is cannot start again by itself.
- **Battery Cabinet**: 4,000,000 FE, 4,000 FE per tick in and out. Cabinets that touch work as one (up to 64). They feed machines next to them;
  cables can take power out.
- **Breaker Panel**: power in at the back, out at the top, left, right and bottom, in that order of importance. With too little power the last
  outputs are shed first and tried again after 30 seconds. Click a breaker to switch it.
- **Power Pylon**: power over any distance, **also through unloaded chunks**, for next to no lag: the line is only numbers saved with the world.
  - Put up pylons (14 blocks high, up to 128 blocks apart). The next one is **wired by itself**, one **Power Line Cable** for 16 blocks out of your inventory. Or by hand, like the chain conveyors of Create: click one with the cable, then the next, at any angle, up to 6 wires on each. The same two again take the wire off; sneak + click lets go. You see the wire green or red before you click, and why it does not reach.
  - A **Power Duct** right against the box at the foot works both ways by itself, at either end. **FE, batteries, Cable Trays and Power Grid wires** also go there: at the end where they should come out, click the pylon with an empty hand to turn it round. Goggles say how it stands.
  - A line carries 32,000 FE per tick and loses 2 % on every 1,000 blocks. It is no battery, put cabinets at the end if you need some in reserve.
  - The chunks between do not matter. Where power goes in or out has to be loaded: a **wrench** makes a pylon keep 3 x 3 chunks loaded, at most 8 of them per dimension. Shears take the wires off.
- **Plant Siren**: link it to a control system. Sounds for its alarms until somebody acknowledges them and speaks its announcements (ALARMS page or
  `announce "text"`). Click to choose which alarms.
- All of them can be linked and used in programs. Pumps also have a `dry` reading, which makes a standby pump two lines:
  `when P-1.dry for 5s`, `set P-2 on`.

## Power for the whole plant

What a real refinery does: one big generator, high voltage to every unit, a transformer there, low voltage to the motors.

```
turbine -> generator -> Power Duct (13.8 kV) -> transformer -> Cable Tray (480 V) -> motors
                                     |
                                     +-> Line Transformer -> Power Pylons (69 kV) -> Line Transformer -> Power Duct
```

| | Size | Power |
|---|---|---|
| **Turbine Generator** | 7 wide, 9 long, 7 high | 34,560 SU per RPM: at 192 RPM 6,635,520 SU make 172,500 FE per tick, all of a 5 x 5 turbine of Massive Turbines |
| **Small Turbine Generator** | 5 wide, 6 long, 5 high | 13,686 SU per RPM: 68,000 FE per tick at 192 RPM, for a 3 x 3 turbine |
| **Unit Transformer** | 3 x 3 x 3 | 5,000 FE per tick |
| **Big Transformer** | 5 wide, 4 long, 4 high | 25,000 FE per tick, for a row of pumps |
| **Power Duct** | a block | 200,000 FE per tick |
| **Cable Tray** | a block | 25,000 FE per tick |

- **Generator.** The shaft goes in at the middle of the front. It takes only the SU for the power that is used, backs off when something else on the shaft needs more, and never stalls it. Several on one duct share the work. The duct goes on at the back or at either side of the box at its end.
- **Power Duct and Cable Tray** are laid like pipes and join up by themselves. A wrench takes an arm off, so that two lines can run side by side. Click one with an empty hand to see how much goes through. An end tells in goggles what may go on there, or why it does not join what stands beside it. However long, a line counts as one thing and costs next to nothing; both run through loaded chunks only, a Power Pylon goes further.
- **Transformer.** The only way from a duct to a motor. Duct on top or at the back, trays at the front and at both sides. Loses 1%. It also goes the other way when the duct is dead: **batteries on any tray can start a plant that stands still**.
- **Cable Trays** feed whatever takes FE: motors, lamps, electrolyzers, machines and cables of other mods. When there is too little, all get their share. Battery Cabinets fill up with what is over and help out when it runs low.
- **Getting power out again.** FE: a tray gives it to anything beside it. Batteries: beside a tray, or behind a Motor Cabinet. Wires of Power Grid: a **Duct Terminal** or **Tray Terminal** at a side of the line. Either one works on either line, at its volts: 13,800 V on a Power Duct, 480 V on a Cable Tray. A click turns round which of them feeds the other.
- **Wires straight from a transformer.** No terminal block and no duct or tray needed. On a **Unit** or **Big Transformer** the two insulators on top (red and blue) are 13,800 V and the two screws low on the box in front are 480 V.
  On a **Line Transformer** the two outer insulators on top are 69,000 V and the screws low in front are 13,800 V. So a motor can hang on a transformer by two wires. The transformer finds out by itself which way the power goes.
  Without a pylon, two Line Transformers can be joined by wires on top.
- **Does a Power Duct need its own terminal?** For wires, yes: a Duct (or Tray) Terminal beside the duct. A large motor with a High Voltage Kit takes the duct straight on top, the Extra Large one straight at the back or a side.
- **High volts, few amps, thin wire.** Copper wire takes 80 A: that is 38 kW at 480 V, but 1,100 kW at 13,800 V. The terminals know what the wire on them takes and hold back before it burns; goggles then say so. Wires behind the first junction are yours to look after.
- **Switchgear** and **Motor Cabinets** are breakers, for ducts and for trays. Cabinets side by side share one bus in their lower half; a duct behind, below or at the end of the row feeds all of them. The feeder of each leaves at the top or the back of its upper half; a **motor, battery or FE machine right behind or on top of a Motor Cabinet** is fed without any tray. They show volts, amps and watts, trip at the amps you set, and open by hand, redstone or from the control room.
- **Poles.** A **High Voltage Pole** carries a duct overhead, a **Service Pole** a tray. Set up the next one and **the wire hangs itself** (48 and 32 blocks at most, one Power Line Cable for 16 blocks, sneak to place one alone). By hand: click one pole with the cable, then another, round any corner, up to 6 wires on one; the same two again take it off, shears take all off. Click a pole with another pole in the hand and the next one goes on from there. Duct or tray join at the foot, on any side. A **Pole Lamp** makes any of them a light post as well: light, no monsters, a chunk kept loaded with a wrench, all fed by the line.
- **69 kV for the long way.** A **Line Transformer** (5 wide, 4 long, 5 high) takes a duct in front or at the sides and has a Power Pylon right behind it. With one at both ends the line carries 200,000 FE per tick instead of 32,000 and loses a tenth as much, also through unloaded chunks. It works both ways by itself. Pylons in between still give up to 32,000 each without one.
- From rotation to power and back to rotation about 79% are left.

Built like the other machines: the foundation comes out of Mechanical Crafters, then stators, rotor, fan and control panel, or core, radiators, bushings and control panel. All of them can be linked to a control system: generators and transformers give power, load, volts and RPM and can be held or limited, cabinets give amps, volts and power and can be switched, reset and set. The POWER page shows them all. Config: `[plantPower]`.

## Power Grid

With **Create: Power Grid** installed, everything electric here also runs on its wires. The mod works without it too, on FE alone.

- **Terminals**, red for plus and blue for minus: on top of all three **motors**, low at the front of the **Extra Large Motor**, on the **transformers** (on top and low in front), on the
  **Duct** and **Tray Terminal**, the **Battery Cabinet** and the cabinet in the foot of a **Power Pylon**, at the foot of
  **Light Posts** and at the front of the **Electrolyzer**. Any wire of Power Grid fits. Goggles show volts, watts and amps.
- **What a machine takes**: the watts it needs right now, at any voltage from **120 V** up; motors want the volts they are set to. Twice the volts means half the amps, so big plants want a high voltage: a large
  motor at full load takes 17,400 W, that is 72 A at 240 V and more than a copper wire likes, 36 A at 480 V, but only 1.3 A at 13,800 V with a High Voltage Kit.
  They start softly, so nothing trips when you switch on. If they want more than the generator or the line can give, they hold back at about three quarters of the voltage
  and take what there is, instead of dragging the generator down to nothing.
- **Hooking up**: hold a wire, look at a terminal, click, then click the next one. Dye in the other hand colors the wire.
- **On ships** (Sable) wires, breakers and motors keep working when the ship is assembled and flies. A wire from the ship to the ground holds while the ship stays and snaps when it leaves.
- **Rotation costs what it costs in Power Grid**: 1 W makes 5.7 SU, a tenth less than in its own motor. Small, medium and large motor take 730, 7,200 and 17,400 W at full load.
- A **Battery Cabinet** holds the voltage set at its front. It fills while the wires are above that voltage and gives when they fall below, so set it a little lower than
  your generator. One cabinet moves up to 4,000 FE per tick either way.
- A **Power Pylon** takes wires in at one end of the line and holds the voltage set at its front at the other end, also through unloaded chunks. The dial goes up to 13,800 V.
- **Feeder Breaker**: switch, meter and fuse for a pair of wires, in at the left and out at the right. Click to switch, set the amps it trips at below the screen (0 = never),
  a redstone signal holds it open, a comparator reads 15 while it is closed. It counts kWh.
- **Control system**: sneak + click links a Feeder Breaker (`FB`: `power volts amps on trip limit energy`, set `on` and `limit`), and Power Grid's own gauges (`VM` volts, `AM` amps,
  `WM` watts, `EM` energy meter) and its LV and MV switches (`SW`, set `on`). Motors, batteries and pylons have a `volts` reading, and motors read `cut` = 1 while a breaker or switch has cut them off, `trip` = 1 for too many volts, 2 for too much load, 3 for too few volts, and `rated`, which can be set. Setting `on` to 1 resets one that has tripped. Those do not make the control system slow the others down.
  `when FB-1.amps > 60 for 5s` / `set M-3.speed 128` keeps a line cool, `when VM-1 < 200` / `set FB-4 off` drops the least important line first.
- **Electrolyzer**: splits water into hydrogen and half as much oxygen, 10 mB per tick for 400 FE per tick or 2,200 W. It does what a vat with two electrodes does, without TFMG's electricity.
- Motors and batteries can be crafted from Power Grid's copper coils and batteries instead of TFMG's, and Power Line Cable from copper wire instead of aluminum.

**In JEI:** the *Power Map* shows what rotation, watts and FE are worth in each other, with every machine that changes one into another, also those of Crafts & Additions,
Massive Turbines and New Age. At the bottom stands how much rotation comes back; red means power for nothing. *Power of a Machine* has the numbers of each. Press U on a motor.
All of it is read from the settings of the server you play on.

**For server owners:** Power Grid turns 1 W into 10 FE by default, while a watt costs its generators only 6.3 SU. Through a connector, any FE cable and any FE motor, of this mod or
another, that gives back about **49 times** the rotation put in. `forgeEnergyPerWatt = 0.184` in `powergrid-server.toml` makes it about 90 %,
and is also right the other way, from FE to watts; a lower number makes power out of nothing there. The server log says so at every start
while it is higher. On wires our motors never gain anything, whatever that number is. Storing and sending over pylons and batteries uses the same number both ways.

Config: `[powerGrid]` (`leastVolts`, `volts`, `motorEfficiency`, `[powerGrid.electrolyzer]`).

## Instruments

- **Flow Meter** and **Pressure Gauge** go on top or at the side of a pipeline or any Create pipe. Pressure is highest behind a pump and
  falls towards the next one, so you can see where a line is weak. Both work with goggles, comparators and display links.
- **Pipe Label**: says what is in the pipe and which way it flows. Yellow is explosive, brown burns, green is water, blue is any other gas, gray the rest. It keeps
  the last name when the pipe runs empty.
- **Alarm Lamp**: on a motor, pump or pipeline terminal it is green while that runs and red when it stands still. Anywhere else a redstone
  signal makes it green.
- A redstone signal at either **terminal** stops the pipeline.

## Overland pipeline

Moves one fluid over any distance, **also through unloaded chunks**, for next to no lag: the pipe blocks are only for show and the
oil is a few numbers saved with the world. A 3000 block line takes about 4 microseconds per second.

1. At the tank: a **booster pump** on normal pipes, then a **Pipeline Terminal**. Any pump does: Mechanical, Utility or Between-Bearings. It stands at most five pipes from the tank and
   no higher than its outlet, or it runs dry; from there it pushes up to 16 blocks. Nothing moves without it. A pumpjack right beside the terminal needs none.
2. Lay **Pipeline** like any other pipe. For a long stretch **sneak + click** the terminal or any part of the line: 3 pipes are added to
   its open end (`pipesPerClick`), hold the button to keep going. One dye colors everything up to the next pump or terminal.
3. Hold a **Between-Bearings Pump** and click the line: it goes on the end, pumping away from the start. Give it power from the
   side, then carry on with pipe. The line needs one near the start and one for every **500 blocks** (a large one does 1,500); the slowest sets the flow.
4. Hold a second terminal and click the line to finish it, at the tank at home or up to 16 pipes from it; that end needs no pump of its own. Right-click a terminal with an empty hand to
   read the line; that also joins pipes that lie next to each other but never connected.

- The start keeps its chunks loaded. **Sneak + click** a terminal with empty hands and use the button in that window to switch that off for one line, `keepLoaded` for all.
- A wrench on a pump's pipe end or on a terminal **reverses the whole line**, oil included. On an unfinished line it turns only that pump.
- A wrench in the **middle** of a straight pipe makes a window that shows the oil inside. Near an end it connects or disconnects two pipes. Sneak + wrench takes back up to 32 from the open end.
- Oil travels 40 blocks per second and each block holds two buckets. Goggles on a terminal say what it moves, what the booster pump brings and which of the two holds the other back.
- **The longer the line, the less it moves**: all of it up to a tenth of what its pumps are good for, 63 % at a quarter, 45 % at half and about a third at the end. More pumps share the length. `flowFallsWithLength` switches this;
  it is on in a new config file and **off in one from before 0.8.61**, where a line moves everything up to its limit and nothing beyond.
- Lines from before 0.8.61 go on without a booster pump, as long as their terminals stay where they are.
- Pumps in unloaded chunks keep the state they were last seen in. Visit each one once so it is running.
- If a pipe is broken the line stops and keeps its oil until it is repaired.
- The **sending terminal keeps 3 x 3 chunks loaded** so a pumpjack next to it keeps working while you are away, for at most 8
  lines per dimension. Keep the pumpjack, its power and the first pump inside that area.

- **Pipeline Tap**: goes on the side of a straight pipe and takes a set amount of what passes, the rest flows on. Click it with an
  empty hand to set how much; redstone turns it down, 15 shuts it. The hand wheel and the readout show it. Put it **behind a pump**: before the first one there is only what the booster pump has to spare.
  A tank or Create pipes connect to it, and a **pipeline laid from it is a branch**: a pump and a terminal at its far end, none at the tap. It works while its chunk is loaded.

- **Sorting Valve**: put it at the receiving end and the line may carry **several fluids, one after the other**. Three outlets with a fluid each
  (click with a bucket; sneak + empty hand clears), everything else goes up. A full outlet stops the line, so nothing ends up in the wrong tank.
  Lines without one carry a single fluid as before. A Flow Meter clicked with a bucket gives a comparator signal while that fluid passes.

Config, `[pipeline]`: `blocksPerPump`, `flowFallsWithLength`, `blocksPerSecond`, `keepLoadedRadius` (-1 = never), `keepLoadedLimit`. Models are made by `tools/plant_models.py`.

## In-game help

Hold W on any block of this mod for its Ponder scene: 28 of them, from the first tank to the control room. The buckets of steam and
charge gas and TFMG's ethylene show steam power, cracking and the tall towers. An advancement tab walks through the refinery from crude oil
to jet fuel. With JEI, every big unit has a page with what goes in and what comes out. The full manual is in [docs/wiki](docs/wiki/Home.md), also as one page to open in a browser: `docs/wiki/index.html`.

## Recipes

What you place by the dozen takes only plates, ingots and glass. Seven blocks that you build once or twice are harder: six take TFMG's **steel
mechanism**, the battery cabinet takes an **accumulator**. `python3 tools/recipe_costs.py` lists what everything costs in ingots.

## Building

The jars of Create: Power Grid (Apache-2.0) and Architectury have to be in `run/mods` or `libs`; they are only compiled against and stay optional in game.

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

