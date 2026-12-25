# Big units

![Furnace, cooling row, quench tower and columns up to 72 blocks](img/units.webp)

Columns up to 72 blocks high, a quench tower, a cabin furnace, a row of cooling cells and a chiller. The vat and TFMG's towers keep working; these do the same jobs on a large scale.

**Building.** Place the foundation, then click it with its sections or bring them by belt or hopper. Give the front of the foundation **rotation**: jacks lift a tower and the next section
slides in below, rows grow to the right. Sneak + wrench takes the last section off. Breaking any piece takes the whole unit down and gives everything back.

**By ship.** A unit can be built on a Sable ship and flown in, whole, with what is in it. Hover within 4 blocks over an empty foundation of the same kind that has rotation: it is lowered onto it.

| Unit | Size | Takes | Gives |
|---|---|---|---|
| **Distillation Column** | 3 x 3, 4 to 24 sections of 3 | the feed of any distillation recipe, 40 mB per tick | the products at their height, heaviest lowest |
| **Cabin Furnace** | 3 deep, 3 to 15 long | ethane, propane, LPG, butane, naphtha or diesel, 10 mB per tick for each section; a quarter as much water; firebox fuel, 5 mB per tick for each section | hot charge gas |
| **Quench Tower** | 5 x 5, 8 sections | hot charge gas, twice as much water, once 2,000 mB of pyrolysis fuel oil | charge gas, a little fuel oil, warm water |
| **Heat Exchanger** (optional) | 5 x 3 x 3 | hot charge gas, 120 mB per tick; a quarter as much water | tempered charge gas; half as much steam |
| **Cooling Tower** | cells of 4 x 5, up to 10 | warm water, rotation | water, 2 % less |
| **Chiller Skid** | 4 x 2 | TFMG's cooling fluid, water, rotation, once 4,000 mB of refrigerant | 40 mB of chilled coolant per tick, 24 with propane or ethane; warm water |
| **Chiller Train** | 5 deep, 5 high, 1 to 3 sections of 5 | the same, 8,000 mB of refrigerant for each section | 100 mB per tick for each section, 60 with propane or ethane; warm water |

- **Height.** Hard separations need a tall column: 60 blocks for ethylene and ethane, 72 for propylene and propane, 42 for charge gas. A column that is too low says how much is missing.
- **Cooling.** A cooled column works two and a half times as fast. Ordinary ones take water, those for charge gas, ethylene and propylene take chilled coolant.
- **Flanges.** Pipes go only on the flanges you see. The ring behind one tells what it is for: yellow takes feed, fuel or a first filling, blue takes cooling, green gives a product, red gives the coolant back.
  Goggles name the flange you look at. Small flanges are for ordinary pipes, large ones for big pipes; an ordinary pipe works there too and gets a small nozzle on a cover plate.
- **Power for chilling**, at 256 RPM: the skid 16,384 SU (a medium motor), each section of a train 30,720 SU (one section a medium motor, three a large one). Each cooling cell takes 2,048 SU.
- **The chiller loop.** Yellow flange: coolant back from the columns. Green: chilled coolant to them. Red: warm water to the cooling tower. Blue: cold water from it. Fill in cooling fluid and water once; the cooling tower loses 2 % of the water.
- **Which pipe?** Ordinary pipes up to about 100 mB per tick: columns, the furnace, the skid. Big pipes for main lines: cooling water, the quench tower, a chiller train. A big flange passes up to 1,600 mB per tick and needs no pump. Branch off a
  big pipe with an ordinary one and a pump. Where it touches, the big pipe gets a small nozzle; it stays closed otherwise.
- **Saving heat, if you like.** A Heat Exchanger goes between the furnace and the quench tower. It boils water with the hot gas on its way through and needs no rotation. The quench tower then needs only as much water as gas, and no quench
  oil. Pipe the steam to the furnace in place of its water: it burns a fifth less fuel. Everything works without one.
- **From the control room.** Sneak + click any block of a unit with empty hands to link it. Readings: `flow`, `on`, `limit`, `heat`, `ready`, `feed`, `cooling`, `fuel`, `full` (its fullest outlet), `speed`, `trip`. It can be stopped, and turned down with
  `limit`, in percent. The emergency stop stops units too.
- **Slow start and trips, off unless you want them.** With `startupSeconds` a unit that has stood still comes up from a tenth to its full rate over that time, by itself. With `trips` a unit that runs out of cooling water shuts itself down after ten
  seconds, sends its gas to a flare within 96 blocks and raises an alarm. A click with an empty hand, or *Start* in the control room, starts it again. Nothing ever breaks or leaks.
- **Starting without propylene.** Fill the chiller with propane or ethane from the associated gas. Propylene or ethylene later give full power.
- **Big Copper Pipe, Big Steel Pipe.** Create's and TFMG's fluid pipe at double size, 2 x 2 blocks. Click a large flange and the pipe starts right on it; click a piece to go on. Bends and ends get flanges, a pipe on the
  ground gets saddles. All joined pieces are one tank of 64 buckets each. One dye colours the whole line, a wet sponge takes it off. Keep units an even number of blocks apart, then lines from both meet exactly; one block aside
  they still join, but do not look as neat.
- **CROWNS.** Cooling towers can take the hot water of that mod's reactors and turbines and give plain cold water back. Off by default: set `crownsHotWater` under `[units]` to `true`. Its machines are never touched, only the water, so it costs nothing.

Config: `[units]`.

## Pictures

![Jacks lift a column, the next section slides in](img/unit_lift.webp)

![A column on a ship over its foundation](img/unit_ship.webp)

![The optional heat exchanger](img/unit_exchanger.webp)

![Small pipes on big flanges get small nozzles](img/unit_nozzle.webp)

![What a quench tower does, in JEI](img/unit_jei.webp)

![Cabin furnace with its gas line](img/unit_furnace.webp)

![Chiller train of three sections](img/unit_train.webp)

![Ordinary pipes and pumps branch off the main lines to the columns](img/unit_branch.webp)

![Quench tower with water in and warm water out](img/unit_quench.webp)

![Dyed big pipe, and an ordinary pipe on a steel one](img/unit_pipes.webp)

![Cooling row on a water main](img/unit_cooling.webp)
