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
| **Cooling Tower** | cells of 4 x 5, up to 10 | warm water, rotation | water, 2 % less |
| **Chiller** | 3 x 2 | TFMG's cooling fluid, water, rotation, once 4,000 mB of refrigerant | chilled coolant, warm water |

- **Height.** Hard separations need a tall column: 60 blocks for ethylene and ethane, 72 for propylene and propane, 42 for charge gas. A column that is too low says how much is missing.
- **Cooling.** A cooled column works two and a half times as fast. Ordinary ones take water, those for charge gas, ethylene and propylene take chilled coolant.
- **Pipes.** Coolant and warm water leave at the **back**, products at the front and sides. The furnace takes fuel from the back. Goggles tell what comes out where you look.
- **Starting without propylene.** Fill the chiller with propane or ethane from the associated gas. Propylene or ethylene later give full power.
- **Water Main.** Create's fluid pipe at double size, 2 x 2 blocks. All joined pieces are one tank of 64 buckets each. Units take water from a main at their foot and give warm water back to one.
- **CROWNS.** Cooling towers can cool that mod's hot water, off by default (`crownsHotWater`).

Config: `[units]`.

## Pictures

![Jacks lift a column, the next section slides in](img/unit_lift.webp)

![A column on a ship over its foundation](img/unit_ship.webp)

![Cabin furnace and quench tower](img/unit_furnace.webp)

![Cooling row on a water main](img/unit_cooling.webp)
