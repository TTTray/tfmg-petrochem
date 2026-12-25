# Ideas the owner likes (Dec 24, 2026; nothing here is approved to build yet)
- Export dock: orders for fluids, filled by loading arm. Money: coins, "could work" (Create Deco coins are in the pack; make it any item).
- Gas pump for selling liquids: hose, owner sets the price, buyer sets the amount, metered. Batch metering on valve and loading arm for big orders.
- Cracking furnace: steel, 3 or 5 wide, 9 to 15 long, needs lots of heat, also a fired heater for the column.
- Bigger column next to TFMG's. SUPER TALL towers.
- Cooling towers ("sooo cool"), must have a use: steam back to water, cools the column.
- Fertilizer, asphalt roads and coloured plastic, handheld tablet, start-up buttons: yes. Firefighting: maybe.
- No: gas turbine (TFMG has one), pipe leaks, pig.
Later the same day:
- Selling: NO separate pump machine. A valve in the pipe; the pipe goes where the owner lays it. Price and amount on the valve.
- Towers 50 to 75 blocks, tallest is the propylene splitter: sketch says C3 72, C2 60, crude 44 (5 wide), quench 24 (5 wide). Drawing: skyline.py, idea_skyline.png.
- A true cooling system that recirculates: cold water out, warm water back to the cooling tower.
- Quench for the ethylene line: hot cracked gas is cooled with quench oil (our pyrolysis fuel oil) and water before the columns.
- Furnace has to be a CABIN heater (burners under the floor, sloped shoulders, narrow tube bank, stack). Cooling tower: a ROW of fan cells, not the nuclear shape. Drawing: units.py, idea_furnace_cooling.png.
- CROWNS (nuclear reactor and steam turbine mod in the pack): its hot water is minecraft:water with a data component (real gas state), so a tower that takes water and gives plain water back works for it without touching the mod.
  Owner: CROWNS is heavy on the CPU and touchy, so support for it is a config setting, OFF by default. Never read or tick its blocks.
- Looks "a smidge more Minecraft": units2.py, idea_units_blocky.png (stepped roofs, whole-block panels, wooden slats, Create-like fan blades).
- How to build them, "something unique". PROPOSED, not answered yet: foundation with jacks, prefabricated sections go in at ground level, the tower is lifted and grows from below (idea_jacking.png). Furnace and cooling row grow sideways, a section at a time.
- Refrigeration, PROPOSED: a chiller (rotation, cooled by tower water, filled once with our propylene; a second one with ethylene behind it for the coldest, as in real cascades). Cold goes round as TFMG's Cooling Fluid, which our glycol already makes.
- DECIDED: the older, smoother models (units.py, idea_furnace_cooling.png; skyline.py for the columns). Not the blocky ones.
- Jacking: "maybe", and also sections built offsite and flown in as Sable contraptions, set down on the foundation (has to be tried first; keep modules small, Sable's physics cost grows with blocks).
- First fill of the chillers: propane, later ethane, both from the associated gas split; swap to propylene and ethylene later.
- Large 2x2 water mains in Create's style. Lag friendly: one line = a few numbers, like our pipeline, never Create's pipe logic.
- Owner has massive cargo ships and wants to fly an ENTIRE unit in one go: no size limit on what can be shipped. Way to keep that cheap: a finished unit goes onto a cradle and becomes one block on the ship that is drawn full size (lying or standing), with its real weight; the foundation unpacks it. To be tried on Sable first.
- Owner's ships are about 7,000 blocks. Tried in Sable 2.0.7 (planks, dropped and at rest, NOT flying): 7,000 blocks +0.1 ms a tick, with a solid 72-block tower (648 blocks) on deck +1.3 ms, with three times as much +1.1 ms; frame +0.01 to 0.02 ms. So real blocks on the ship are fine and the cradle is not needed for lag, only for laying a tower down and for setting it on the foundation.
- Dec 25: all of the list above was built in 0.10.0 (docs/PLAN-0.10.md). No plastic pellets or silo: plain items on belts. Heat exchanger, startup and trips are optional, the last two off by default.
