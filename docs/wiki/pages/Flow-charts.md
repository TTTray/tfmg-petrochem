# Flow charts

Every box is a big unit of this mod. The cutaway beside a tower shows what goes inside and which product leaves at which height. Click a chart to read it at full size.

## The whole refinery

[![All three units side by side](img/flow_all.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flowchart.png)

**What goes from one unit to the other:** the crude unit and the gas unit send ethane, propane, butane and naphtha to the furnaces, and methane or natural gas to burn in them. Steam for the crude preheater, the furnaces and the gas towers comes from [a boiler of Create: Massive Turbines](Steam) through its steam pipes, and out of the waste heat of the cracking unit.

## Crude unit

[![Crude unit](img/flow_crude.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flow_crude.png)

Only the crude tower is a must. Everything else makes it better, so add it when you get there:

| Step | What it brings | Leave it out, and |
|---|---|---|
| **Stabilizer** | A fifth more product, and ethane for the furnaces | the crude tower gets 6 outputs, LPG leaves at the top |
| **Crude preheater** (Heat Exchanger) | The heater needs a third less fuel | the heater takes the crude cold |
| **Crude heater** (Cabin Furnace) | The crude tower runs twice as fast, without burners | put burners under the tower |

- The preheater takes half as much steam as crude, and gives the water back.
- One furnace section heats 40 mB of crude per tick and needs no water for it. It can burn the methane of the stabilizer's own gas. **Give it a little fuel to start with**: there is no methane before it is warm.
- Raw and stabilized crude both go this way. Crude oil of other mods does too, if it has the tag `c:crude_oil`.

## Cracking unit

[![Cracking unit](img/flow_cracking.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flow_cracking.png)

From the furnaces to ethylene and propylene, with all the towers that split the gas. Ethane and propane go round until they are cracked.

## Gas unit

[![Gas unit](img/flow_gas.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flow_gas.png)

From the raw gas of a well to natural gas, and on to LNG if you like.
