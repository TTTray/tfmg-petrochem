# Gas plant and LNG

![Separator, amine tower, glycol tower, turboexpander, cold box, LNG tank and vaporizer](img/gas_plant.webp)

All of these are single machines like the big units: place one, pipe to its flanges, look at it with goggles. In TFMG's vats every step up to dry gas can be done on a small scale too.

| Machine | Takes | Gives |
|---|---|---|
| **Gas Separator** | raw gas, 240 mB per tick | sour gas, condensate, produced water |
| **Amine Tower** | sour gas, 120 mB per tick; a little steam; once 4,000 mB of amine solution | sweet gas, hydrogen sulfide, carbon dioxide |
| **Glycol Tower** | sweet gas, 120 mB per tick; a little steam; once 4,000 mB of ethylene glycol | **natural gas**, a little water |
| **Turboexpander** | natural gas, 120 mB per tick | cold gas, and 8,192 SU at its front |
| **Distillation Column** | cold gas, with chilled coolant | methane, ethane, propane, butane |
| **Cold Box** | methane, 100 mB per tick; as much chilled coolant; once 8,000 mB of mixed refrigerant; 49,152 SU at 256 RPM | **LNG**, a tenth of the volume; the coolant back |
| **LNG Tank** | LNG, 4,000 buckets for every section, up to 8 | LNG; at the back a little methane that boils off |
| **LNG Vaporizer** | LNG, 20 mB per tick; five times as much water | ten times as much methane; the water back |

- **The cold in two steps.** A chiller cools the cooling fluid to chilled coolant, and that cools the mixed refrigerant in the cold box, which gets down to minus 162 degrees. Mixed refrigerant is nitrogen, methane, ethane and propane from a vat. It is filled in once.
- **Without a turboexpander** a column splits natural gas as well, but gets only half of the ethane and propane.
- **Hydrogen sulfide** becomes sulfur in a vat (Claus). **Condensate** becomes naphtha and gasoline in a column.
- **LNG** burns ten times as long as methane, superheats a burner, and is a strong fuel for Create: Propulsion thrusters.
- **Boil-off** is 0.02 % a minute. It waits in the tank until something takes it, nothing is lost. The vaporizer takes warm water too and gives cold water back, so it helps to cool the plant.
- **Amine solution** is made of ethylene oxide, ammonia and water in a vat.

Config: `[gas]`.

## Pictures

![Cold box and LNG tank, from the Ponder scene](img/gas_lng.webp)
