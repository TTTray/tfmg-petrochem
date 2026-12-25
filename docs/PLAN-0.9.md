# 0.9

DONE in 0.9.0: startup and shutdown sequences, tank farm lines (`fill`, `empty`), Pipe Label.

## Cracking furnace - DESIGN ONLY, waits for the owner to pick a look (~/.cache/tfmgpetro-old/furnace.py, picture 090_furnace_options.png)
A one box 3x3, B twin 5x3, C row of modules.
- Does what the hot fireproof vat does for cracking, with the same amounts per feed (tools/content.py `crack`). The vat keeps working.
- Burns its own fuel: tail gas, methane, ethane or associated gas. No blaze burners.
- Heat recovery is part of it: water in, steam out of the waste heat, enough for its own feed. Only while it burns fuel, so nothing is free.
- One block entity for the whole furnace, one fluid step a second. Links to the DCS: on, feed rate, temperature, fuel.
- Gas recovery: a side stream of surplus gas goes back in as fuel instead of to the flare.
Not decided: size, recipe (steel, fireproof bricks, one steel mechanism), what happens to the vat recipes.

## Still untested
Full modpack (needs the owner's game closed: 13.6 GB of 30), second player at the pipeline terminal, loading arm and wall, real train, hovering ship, FPS.
Multiplayer rig: mp.sh + steps_mp.py in ~/.cache/tfmgpetro-old. A second player opened the control room and a motor.
"Found unused register callbacks" at start: Registrate only throws in a development environment, a normal game logs it and goes on.

## The big units, CODED in 0.9.2 (package `unit`, tools/unit_models.py, UnitSelfTest, UnitRenderer; scene steps_unit.py + shots_unit.sh). Water main = Create's fluid pipe model at double size. Left: ship delivery test, lag test, Ponder, manual
- One system for all of them (package `unit`): a foundation block that is also the controller (KineticBlockEntity, shaft in front), invisible part blocks with collision, everything drawn by client/Moving.java
  (one instance per section, so lifting is only an offset). Boxes kept in an index like TankIndex; fluid capability on part blocks asks the index.
- Kinds: column (3x3, sections of 3, up to 24), quench (5x5), cabin furnace (3 wide, sections of 3 long), cooling cell (4x5). Section items go in by hand, hopper or belt; rotation lifts.
- Column runs any `tfmg:distillation` recipe; height needed = TowerRules height x 2.2 (C2 60, C3 72). Cooling water in, warm water out makes it faster.
- Furnace: feeds of the vat cracking recipes, burns `tfmg:firebox_fuel`, makes its own steam from water, gives hot gas. Quench turns hot gas into charge gas. Chiller starts on propane and ethane.
- Water main: 2x2x2 elements, joined ones share one tank like battery cabinets do, no ticking.
- From a ship: Ports.spot gives the place of a ship's block; the foundation takes over the sections of a unit of the same kind hovering above it.
- Shapes: units.py (furnace, cooling), skyline.py (columns, quench) in ~/.cache/tfmgpetro-old.
Left for 0.9.x: Ponder scenes for the big units, JEI pages for them, DCS links, selling valve, tablet, fertilizer, asphalt and plastic, export dock. Not tried: rows (furnace, cooling) from a ship, a ship that hovers by itself, full modpack, two players.

## 0.9.3 (owner, Dec 24 evening): pipes and connections "broken", steel version, dye, texture on bands and small parts, steel "liney", proper inputs and outputs on machines
- Main: core block (tri-state per side: none, arm, rim; plus foot, band) and filler block; copper = create:block/fluid_pipe, steel = tfmg:block/steel_pipe, both at double size; rims at bends, ends and machines;
  saddle foot on solid ground; dye colours a collar (tint from the block entity), one dye for the whole line.
- Ports: UnitPort lists where each kind takes and gives (role, block, side); fluid capability ONLY there; UnitRenderer draws flanged nozzles there; Mains.serve goes by ports, products too.
  Column: feed left u=4; products right at their heights, top product also at the back foot (overhead line); coolant in/out back left/right u=1. Quench the same way, oil front. Furnace: feed left u=9, water left u=4, products right, fuel back u=0.
  Cooling: warm in left end, cold out right end. Chiller: coolant left to right, water at the back, refrigerant on top.
- Textures: shells with steel_fluid_tank, u running round the shell, one full texture for each block of height; bands "copper ph" with clamps; platforms and rails with texture.
0.9.3 done: all of the above, checked in game (scene steps_unit.py). Repository is kept up with tools outside the project: one commit for each version.
0.9.4: walkways and bands keep clear of flanges (UnitRenderer.floors), COOL and BACK of a unit on one 2 x 2 grid, chiller loop scene steps_chill.py.
0.9.5: chiller train (UnitKind.TRAIN, scene steps_train.py), small flanges on column, furnace and skid, DoorBlockEntity: Create's pipes only join blocks with a block entity, before this they did not take hold of flanges. Idea: a cover plate where a small pipe sits on a big one.

0.9.6: a small pipe on a big one gets a small nozzle (MainBlock.End.PORT and Rest.PORTS, model `port`) in place of a full-size open flange; line ends with a small pipe get a blind flange (`cap_*`). Scene steps_port.py.
0.9.7: columns, quench tower and both chillers are eight-sided (ng(8, …) in unit_models.py); wide ones get one plate per side in shell(). Pumps, motors, gauges, furnace stack and cooling fans stay round.
0.9.8: flares in the columns' style: octagon()/plates()/flange() in gen_data.py, property SECTION (height mod 3) on stack and hull, dyed ones from the large tank's grey sheets. Scene steps_flare.py.
