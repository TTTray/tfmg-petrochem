# Build the refinery

From crude oil to ethylene with the big units of this mod. Build it in this order: every stage is useful by itself, so stop wherever you like.

![A whole ethylene plant](img/big_plant.webp)

## Before you begin

- **Steel and heavy plates**, a lot of them. A heavy plate is a steel ingot pressed three times.
- **Mechanical Crafters** for the foundations. Press **R** on a foundation in JEI for its pattern.
- **Crude oil** from a pumpjack, or from [your own well](Wells).
- **Rotation.** Every big unit wants a shaft in its brass bearing. Use a waterwheel or an engine at first, later [electric motors](Pumps-and-motors).

**How everything is built:** put the foundation or the bases down, then click the parts on. Look at it with Engineer's Goggles and it names the next step. Press **U** on a Tower Tray in JEI for a drawing with the exact number of parts.

## Stage 1: the stabilizer

![The stabilizer on the left, the tower for its gas on the right, where the pipeline comes in](img/big_stabilizer.webp)

Raw crude has gas dissolved in it. Let it out first and you get a fifth more out of every bucket, and ethane for the furnaces. It is optional: a crude tower also takes raw crude.

**3 x 3 tower, 14 rings, 4 layers of trays, 2 outputs, three burning blaze burners under it, water for cooling.**
Crude in at the bottom. One output goes below all the trays for the stabilized crude, the other above them for the gas. This small tower takes 80 mB per tick, enough for a full size crude tower.

## Stage 2: the crude tower

**5 x 5 tower, 14 rings, 4 layers of trays, 5 outputs, five burning blaze burners under it, water for cooling.**
From bottom to top: heavy oil, diesel, kerosene, naphtha, gasoline. With raw crude give it 6 outputs, and LPG leaves at the top. Put a [Large Steel Tank](Tanks) at every output.

The gas from stage 1 goes into a tower of its own, **4 x 4 with 4 layers, 4 outputs and four burners**: butane, propane, ethane, methane.

**Make it hot first, and the tower runs twice as fast without burners.** Send the crude through a **Cabin Furnace**: one section heats 40 mB per tick. A **Heat Exchanger** in front of it warms the crude with steam, and the furnace needs a third less fuel. Both take raw and stabilized crude. The methane from above is just right as fuel, but give the furnace a little of something else to start with. See the [flow chart](Flow-charts#crude-unit).

## Stage 3: the furnaces

![Four cabin furnaces in a row](img/big_furnaces.webp)

**Cabin Furnaces** crack ethane, propane, butane, LPG, naphtha or diesel. Each section takes 10 mB per tick and burns 5 mB of fuel, and one furnace has up to 5 sections. Line up as many furnaces as you like and lead them all into one pipe. They need fuel at the back, a little water, and rotation for the blower.

## Stage 4: cool it down

Hot gas goes through a **Heat Exchanger**, which makes steam out of the waste heat, and then into the **Quench Tower**: built like any tower, but with **6 layers of Spray Rings** inside. One 5 x 5 quench tower takes 120 mB per tick, so it serves a whole row of furnaces.

## Stage 5: split the gas

![Towers of two gas trains](img/big_towers.webp)

| Tower | Layers of trays | From bottom to top |
|---|---|---|
| Charge gas tower | 14 | pyrolysis gasoline, butadiene, propylene mix, ethylene mix, tail gas |
| C2 splitter | 20 | ethane, **ethylene** |
| C3 splitter | 24 | propane, **propylene** |

Ethane and propane go back to the furnaces. Tail gas burns in the furnaces or in a [flare](Flares). These towers want **chilled coolant** instead of water. When one line of towers is not enough, put a second one beside it.

## Stage 6: cooling water and coolant

**Cooling Towers** turn the warm water back into cold water, and lose 2 percent on the way. A **Chiller** makes the chilled coolant. Both run in closed loops, so you fill them once. Start the chiller with propane or ethane from stage 2; propylene gives it full power.

## Stage 7: steam, power and a control room

![A turbine on the steam of the plant](img/big_turbine.webp)

- **Steam:** build a boiler of Create: Massive Turbines and lead its [steam pipes right into the machines](Steam): preheater, furnaces, amine and glycol towers. The Heat Exchanger behind the furnaces makes some too, and with a Steam Export Pipe on its tank that can drive a turbine.
- **Power:** one Turbine Generator feeds the whole plant over [power lines and motors](Plant-Power).
- **Control room:** link everything to a [Control Computer](Control-system). Start with one rule: stop the furnaces when the ethylene tank is full.

![The whole plant on one screen](img/big_room.webp)

## The plant on these pictures

| Unit | Size | Runs at |
|---|---|---|
| Stabilizer | 3 x 3 | 80 mB per tick |
| Crude heater | Cabin Furnace, 2 sections | 72 |
| Crude tower on hot crude | 4 x 4 | 72 |
| 4 Cabin Furnaces | 2 sections each | 80 together |
| Quench tower | 5 x 5 | 80 |
| 2 charge gas towers | 4 x 4 | 40 each |
| 2 C2 splitters | 4 x 4 | 30 each |
| C3 splitter | 3 x 3 | 6 |
| 2 Cooling Towers | 3 cells each | up to 300 each |
| 2 Chiller Trains | 1 section each | up to 100 each |

One Turbine Generator runs all of it, at less than half load.

## The harder parts

Most recipes are quick on purpose. These take a part that needs a small production line, and you only ever need a few of them:

| Part | Used in |
|---|---|
| **Steel mechanism** | Between-Bearings Pump, Large Between-Bearings Pump, Large Motor, Control Computer, Loading Arm, Flare Cap |
| **Electromagnetic coil** | Electric motors (2 for a small one, 4 for a medium, 6 for a large in all) |
| **Accumulator** | Battery Cabinet |
| **Electron tube** | Control system parts, Control Valve, Breaker Panel |
