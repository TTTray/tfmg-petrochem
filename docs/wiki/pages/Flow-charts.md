# Flow charts

Every box is a big unit of this mod. The cutaway beside a tower shows what goes inside and which product leaves at which height. Click a chart to read it at full size.

## The whole refinery

[![All three units side by side](img/flow_all.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flowchart.png)

**What goes from one unit to the other:** the crude unit and the gas unit send ethane, propane, butane, LPG and naphtha to the furnaces, and methane or natural gas to burn in them. The cracking unit makes steam out of waste heat, for the crude preheater and the gas towers.

## Crude unit

[![Crude unit](img/flow_crude.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flow_crude.png)

**Two ways, take one:**

| | A: stabilize | B: preheat |
|---|---|---|
| How | The stabilizer lets the gas out, then the crude tower splits the rest | Steam warms the crude, a furnace makes it hot, then the crude tower splits it |
| Good for | **A fifth more product**, and ethane for the furnaces | **Twice the rate** of the crude tower, and no burners under it |
| Costs | Two more towers | A Heat Exchanger and a Cabin Furnace with fuel |
| LPG | no, butane and propane instead | yes |

The Heat Exchanger takes half as much steam as crude. Preheated crude then needs a third less fuel in the furnace than cold crude. One furnace section heats 40 mB per tick and needs no water for it. Stabilized crude cannot go through the furnace.

## Cracking unit

[![Cracking unit](img/flow_cracking.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flow_cracking.png)

From the furnaces to ethylene and propylene, with all the towers that split the gas. Ethane and propane go round until they are cracked.

## Gas unit

[![Gas unit](img/flow_gas.webp)](https://github.com/TTTray/tfmg-petrochem/blob/main/docs/flow_gas.png)

From the raw gas of a well to natural gas, and on to LNG if you like.
