# 0.10 (owner, Dec 25 night: "do all this")
Order: DCS for big units; small nozzles on machines; metering valve; export dock; fertilizer; asphalt; coloured plastic (plain items on belts, NO pellets); tablet;
optional heat exchangers; optional startup and trips (both OFF by default, "I don't want to actually have to do it"); plant dressing; Ponder + JEI for everything; tests, lag, modpack; wiki.
Decisions
- Kind.UNIT: one DCS kind for all big units, appended at the END of the enum (saved by number).
- Metering valve: owner sets price (item in hand) and mB for it; buyer pays in a window; till; other buyers wait until the credit is used; refund of whole lots.
- Export dock: orders belong to the OWNER of the dock (more docks do not multiply them), paid per lot as fluid comes in by pipe or loading arm, bonus when complete, far from spawn pays more.
- Exchanger: transfer line exchanger, hot gas + water -> cooled gas + steam; quench needs half the water for it; furnace takes steam in place of water and burns less.
- Startup: rate climbs by itself for a while. Trips: no cooling for 10 s stops the unit, gases go to a flare close by; DCS or a click resets.
Status
- code written and compiling (01:30): DCS units, nozzles, exchanger, startup, trips, trade package, site package, tablet. Next: client screens, assets, recipes, tests.
- 230 checks pass; JEI pages, six Ponder scenes, windows seen in game. Left: ponder view fixes, lag run, modpack run, two players, wiki, release
- 232 checks pass, also INSIDE the full modpack on a server (~/.cache/tfmgpetro-pack/go.sh: own copy of the pack without WorldEdit, which cannot take the test's fake player; it starts fine with it).
- Second player: dock, valve, tablet, furnace, exchanger used (mp10.sh, steps_mp10.py).
- "Write it for me" in the DCS (dcs/Writer.java): program for whatever is linked.
- Plastic blocks: molten plastic from any of the vat recipes; no pellets, no silo.
- Not done: full modpack CLIENT (owner's game was open), real train, moving ship.
RELEASED 0.10.0

0.10.1: metering valve lets a set amount through for every redstone pulse; selling is a switch.
0.11.0 (Dec 25): coins gone, dock pays things nobody can farm (`[trade] rewards`); power pylons (`power/Grid`, `PylonBlock`, `CableItem`, `client/PylonRenderer`); DCS `Saver` (low power) and `Farm` (tank farm, pipelines), pages FARM and POWER (`client/FarmPage`), tests `GridSelfTest`, `FarmSelfTest`.
0.11.1: huge orders (`Orders.big`, `[trade] hugeOrderChance`) pay a sponge or a heavy core; Ponder scenes `pylons` and `tank_farm`. Enchanted golden apple left out: Create: New Age can craft it (`sequenced_assembly/enchanted_golden_apple`).
0.12.0: `fire/` (Fires = list of what burns, FireMonitor, Extinguisher, `fires_on` recipe condition), `unit/UnitFire`, `tankFires.mode` default OFF; CROWNS water checked against the real mod in the pack test (`unit/FireSelfTest`), option `crownsHotWater` stays off.

VERSIONS (owner, Dec 25): they have only ever played 0.7.6, so everything since is one update, 0.8. What was built as 0.9.x to 0.12.0 is 0.8.21; stay on 0.8.x until they have played it.

0.8.22: polish. Dock window wider, JEI page for the dock (`jei/DockCategory`, `trade/PriceList`), START page (`client/StartPage`), 14 slow vat steps faster and prices by effort (`tools/check_balance.py`), lag of the same plant 2.0 -> 0.5 ms a tick against 0.7.4.

0.8.23: the export dock moved out into a mod of its own, Ports & Freight (`ports-freight/` in this repository, id `portsfreight`). Kind.DOCK reads its docks by reflection (`readings()`), `tools/check_balance.py` keeps a copy of its prices.

0.8.24 (owner: "do 1 and 2, wait on 3"): package `well/` (Field = what lies where, from the seed; Rig, Wellhead, Wellbook, Scanner), ten new `UnitKind`s with their needs in `unit/Gear.java` and jobs in `Job.java`, models in `tools/gas_models.py`, Ponder structures by `tools/scenes.py`, tests `WellSelfTest`, `GasSelfTest`.
A drilled well ends in TFMG's own `oil_deposit` where there is oil and the casing is in its tag `industrial_pipe`, so its pumpjack works on it. Seen in the game: a rig on a real Sable ship drills, taps and flies off.
Not checked: drilling from a ship at sea, a whole gas plant piped up by hand, two players, full modpack client.
PART 3, NOT STARTED, owner wants to wait: free of TFMG. 58 recipes run in its vat and towers, 74 of our 214 Java files and some 420 models name it. Fluids: use TFMG's when it is here, our own when not, so there are never two kinds of diesel.

0.8.25 (owner: fracking "should be something you build like you build a skid and haul it"): the ready-made frac pump and blender units are gone. Now blocks for a skid: `well/FracBlock` (pump head, mixer), `well/HoseBlock` (reel; runs everything that hangs together with it once a second). Seen in the game on a real Sable ship.

0.8.26 (owner: hose "looks disturbing", textures "need to be really create mod"): rig, wellhead, casing and skid parts are cuboids with Create's own textures by name (`tools/create_look.py`), never the plant sheet. The hose is gone, `InterfaceBlock` reaches out like a Portable Fluid Interface and uses Create's head (`AllPartialModels.PORTABLE_FLUID_INTERFACE_TOP`).
Hoses the owner likes: Loconautics (Hose Winch, Connector, Nozzle). They work on any block that holds fluid; not used here because a frack needs more than one of them carries.

0.8.27 (Dec 25): Create: Power Grid. Package `wire/` is the only place that touches its classes, `power/Wires.ON` guards it. Block entities implement IElectric themselves (`OnWire`), so blocks know nothing of it;
`Plug` is the circuit of a machine (load of constant power, or a held voltage), `Rates` what a watt is worth, `Studs` where terminals are (art in plant_models.py and create_look.py has to match). `Links` = DCS kinds FEEDER VOLTS AMPS
WATTS ENERGY SWITCH. Electrolyzer is a UnitKind with its own FE buffer. Power Grid's FE rate gives 48.9 times the rotation back (measured); 0.164 makes it 0.8. Build needs its jar and Architectury's in run/mods or libs.

0.8.28 (Dec 26, owner: "do this" to what was not tested): `wire/WireFieldTest` stands a player in front of every machine and clicks; before, terminals stuck out of the block shape and could hardly be clicked (`Studs.on` adds them to the shape,
collision and occlusion stay as they were). A real generator (clutch, 4 rotors, 2 windings, commutator) gives at best 88% of its SU as watts; `Plug.dare` keeps an overloaded one at 75% volts (it stuck at 33 V before).
DCS: motor reading `cut`, such a motor does not count as low power. Real client: wires hung by mouse, POWER page with breakers, wires on a Sable ship. Power Grid's own motors give back exactly what a watt costs (100%), so no loop without FE.

0.8.29 (Dec 26, owner: "can we jei map for power conversion"): `power/Worth` = every way between SU, watts and FE with the settings of all mods as they are, `jei/PowerMapCategory` and `jei/PowerCategory` draw it. The map showed that 0.18 FE a watt gives 102% from New Age's generator over an inverter to Power Grid's motor; 0.184 is right both ways.

0.8.30 (Dec 26, owner: towers "not very create mod-esque", build a shell, crawl in and put shelves where you want; no merging glue): the distillation tower is real blocks. `unit/TowerBlock` (Base, Shell, Hatch, Tray, Head, Core),
`TowerBlockEntity` (extends UnitBlockEntity of kind COLUMN, so splitting, control room, fire and JEI stay; scans only when a block changes), `Round` (geometry; same numbers in `tools/tower_models.py`), `client/TowerRenderer` (liquid on trays, outline of
a gap), `TowerSelfTest`. The corner of the base turns into `distillation_column`, which has no item. Trays decide the job (old blocks / 3), width the rate, burners the heat. Tinted glass hides what is behind it, so windows are clear.
Seen in the game: built with mouse clicks, climbed, on a flying Sable ship. NEXT, once they like it: same shell for amine, glycol (packing) and quench (sprays), then furnace and cooling cell. Those are still foundations with sections.

0.8.31 (Dec 26, owner: "we had to redesign the towers and they looked good keep them looking that way" = 0.9.7, octagons, "Switch them"): the hand-built tower wears the old look. `tools/unit_models.py` makes whole rings (unit_tw*), `cut_towers` in
`tools/plant_models.py` cuts them into a slice for every block; blockstate `band` says where in a section of three a ring is. Octagon everywhere (`Round.flat`). Walkways and the yellow ladder are real. Fixed: wrench made no windows by hand, a click on
a started ring did not fill it. The clip of the building system: steps_film.py, clip.py. "Found unused register callbacks" at a client start is a check of Registrate that only stops a developer's game (6 of 39 starts on Dec 24 too): start again.

0.8.32 (Dec 26, owner: door looks messed up, add a lock, opening spills and shuts down, base must not look like industrial iron): door out of tools/unit_models.py (frame, leaf, bar; blockstate door=shut|bolted|open, link). Wrench = bar, from inside a
hand opens it. TowerBlockEntity.leak empties every tank in 8 s and trips the tower ("door"), whatever [units] trips says. Doors only in flat sides (Round.door). Loose base: unit_twloose_base.

0.8.33 (Dec 26, owner: "do the same for the rest ... add this to every structure"):
Design: quench/amine/glycol = the hand-built tower, what stands inside decides (spray_ring, packing, drying_packing; TowerBlockEntity.become swaps the core). The other 12 = Site.java: foundation, rings of tower_shell per layer (UnitBlockEntity.build/snap),
tower_hatch as door (Site.way), pieces through the open door (Site.pieces: tube_bundle or packing), wrench bolt, leak/spill/trip for all. Section items are gone. Layer slices unit_*_l<y> from plant_models.cut_layers.
Tests: SiteSelfTest builds all 12 with clicks. The self-test world has to be deleted before a run (utest.sh, test8.sh do), a crashed run leaves machines in it. Fixed: towers could only be linked to the DCS by their corner block.

0.8.34 (Dec 26, owner: chiller and others should need different parts, easy but fun): machines are put together from the parts one sees. tools/plant_models.py KITS is the one table (part.at("p0") marks in unit_models/gas_models say which faces belong to which part); it writes
tfmgpetro_kits.json, read by Site.java. UnitBlockEntity.install/refit/complete. Only furnace, cooling, cold box and LNG tank have shell walls. Exempt, agreed: small and medium motors, pumps, single blocks and what is built block by block already. Left as candidates: large motor, loading arm.

0.8.35 (Dec 26, owner: big crafting, 5x5, for the foundations, parts after): all 12 foundations are create:mechanical_crafting, 5 x 5, laid out like the machine (tools/content.py). The parts and Tower Base stay in the crafting table.

0.8.36 (Dec 26, owner: does not have to be 5x5, different shapes; NO MARKER ITEMS, an item in a recipe only to tell it from another): foundations are outlines of their machines, any size, FOUNDATIONS in tools/content.py. Drying packing lost its clay ball.

0.8.37 (Dec 26): lag check of all since 0.8.29. FOUND: multipart blockstates of tower shell (2400 states x 391 rules) and hatch (9600 x 378) took 1.5 GB of heap from 0.8.30 to 0.8.36 (3098 MB in use at the title world, 1628 now, 1604 in 0.8.29). client/TowerModel.java is one
model for all states. NEVER give a block with hundreds of states a long multipart. Moving.Visual makes instances only for parts that are shown. Puddle squares are cached. Tools: lagmem.sh (memory), lagsoftone.sh (no graphics card), scenes 32-36 in lagsrc/LagTest.java.
Hoppers bring hatch and insides too.

0.8.38 (Dec 26, owner: "make those config settings"): ClientConfig [detail] hideClosedInsides (on), simplerFromBlocks (64), lowDetail (off). No graphics card, 12 towers +22.3 -> 18.3 -> 4.3 ms, 28 machines +15.8 -> 13.3 -> 3.7 ms. LAG_DETAIL=hide,far,low for lagsoftone.sh.

0.8.39 (Dec 26, owner: "make it faster"): towers use simplerFromBlocks too (TowerBlockEntity.distant, chunk made anew at the border). tools/hidden.c finds faces nobody can see (dense points, 400 sides), 15 to 50 % of a machine; 120 pictures old against new: 15 pixels differ.
The first version with few points took visible slivers away, so always compare pictures (steps_angles.py, zcmp.py, both runs in the SAME rig). Clean numbers, no graphics card, quiet PC: 12 towers with nothing on 21, closed insides hidden 12.5, far 4.7 to 6.0 ms, machines close by 16.5 -> 12.0, default 9.7, low detail 6.3 (the 3.7 noted for 0.8.38 was wrong, PC was busy).

0.8.40 (Dec 27, owner: "keep finding bugs, fixing them"): night of testing in a server that really ticks. Found and fixed: a pipe, cable or wrench in the hand was not used on machines, big pipes, wells, valves, batteries and docks unless one sneaked (useWithoutItem now lets go of anything but an empty hand, trade windows only of pipes and wrenches);
pipes and hoppers held on to a machine from before its chunk was loaded again (hoppers lost shells that way); one tower head became nine when the tower lost its base; a full stack of shells kept the part out of a hopper that the machine waited for; Deployers could not bring door, tubes and packing;
a renamed DCS device went back to automatic and left an alarm nobody could end; linking a device cut a running sequence short without a word. New: unit/HandSelfTest, part "hand". Freight 0.1.2: rolling trains counted as lying still.
Checked: hoppers with everything in a wild order and Deployers finish all 12 machines; all 93 flanges with a real pipe and pump; a contract by a real train; a copy of the live world from 0.7.6: 4 tanks, 262 pipes, pump and the oil in the line are all kept.

0.8.41 + freight 0.1.3 (Dec 27, owner: "yeah keep going"): contracts follow their crates when a train or ship is taken apart and built again (new id, within 64 blocks of where it was seen last); two players at once: a price that changes while a customer clicks is not charged, the shop and the order swap likewise, a program saved by somebody else meanwhile is not wiped out without a word, a second seller at a dock no longer takes the pay for the first one's ship; two crashes of the DCS window (a field outliving the block being edited); long help texts wrap; anything without a use on a block (sword, ingot) no longer keeps a window shut (Hands.java). Tested: two clumsy players 27,000 steps, all windows with 29,000 random clicks and keys in the whole pack, machines building themselves on Sable ships, a contract on a rebuilt train and a rebuilt ship.

0.8.42 + freight 0.1.4 (Dec 27, owner: "test it as well as take a long video on how it works"): everything played with real crosshair clicks in the whole pack while recording. Found and fixed: Carry On carried machines off with the click that links them to a control system (both mods and Power Grid are on its list now); clicks on the body of wide flares and the top half of a desk screen never reached the server, more than one block from the middle (Hands.reach); "Write it for me" lay under the tag list and could not be pressed; a pipeline terminal put onto a tank looked into the tank, "No room at the open end"; the same line of missing parts twice; "Plant Unit" in Jade; a new foundation said "waiting for something to work on" for a second. Film tools: ~/.cache/petro-tw/studio.sh and client/TwClient.java (actor, mouse, recorder), scripts in ~/.cache/petro-film. Also: a big pipe that touches a tank levels out with it once a second (Mains.level, a scheduled tick only on pieces beside a tank), and one laid against a window of a tower gets its flange like at a wall.

0.8.43 (Dec 27, owner: "you can't just pump liquid with no su"): rotation moves liquids, valves do not. Metering valve, control valve and manifold no longer draw from what touches them; what a pump pushes in goes on through the pipes behind them (valve/Push.java asks Create to spread the pressure, as if a pump stood there). Flow Meter: click, set buckets, it gives the nearest Control Valve on the line a quota that is counted down to the drop; redstone pulse starts again. New Metering Pump (metering_pump, DosingPumpBlockEntity): up to 128 B a pulse or endless, RPM/4 mB per tick, 4 SU per RPM. Big pipes and tanks level out only downhill. Checked on real Create pipes: `tw live valves` (LiveValves.java). NEXT (owner): drilling anew: a drill head on the end of industrial pipe / drill stem, pushed down in sections by a Create piston or the like, the head breaks the blocks until it is through the bedrock.

0.8.44 (owner: "a control valve that is just controls via redstone or dcs"): Control Valve has no window; open until redstone (15 shuts, share of what the pump brings) or the control room (open %, on, amount) closes it.

0.8.45 (owner: "the drilling doesn't look ... drill head at the end of drill stem ... push it down in sections with the piston ... until it breaks bedrock", "make it spin", "test it on sable contraptions too"): drill_stem and drill_head (well/DrillStringBlock, both in tfmg:industrial_pipe, so TFMG's pumpjack works on them) move as one string under any contraption; DrillHeadMovement cuts, only while a rotary_table beside the string turns it, bedrock too, and taps the last layer. Wellhead is an item now. Drilling rig, casing, pipe and bit stay registered for old worlds, without recipes. On a Sable ship arm/Mooring holds the ship by a fixed joint while the string is in the ground, and the table leaves the finished string in the world. Rule there: at the end of a stroke the string has to touch table or hull, or Sable makes it a ship of its own.
Next (owner): the control room takes code, and works with CC: Tweaked and Gadgets & Gizmos computers.

0.8.46 (owner: "can the DCS take code ... gadgets and gizmos computer control too"): code/ControlRoom is a CC: Tweaked peripheral `control_room` on control computer (orders) and desk/LCD (looking only), over dcs/Room and Plant.fromCode/share; Kind.CODE is a value without a block; events through Plant.ears. rom/programs/dcs.lua is the command `dcs`. Gadgets & Gizmos needs nothing of its own: its Advanced Control Computer takes CC peripherals next to it (tried in game). Its code is all rights reserved: only its bundled docs and public names were read, nothing copied. Code cannot reset an emergency stop, on purpose.

0.8.47 (owner: "can I have you read and write code on the dcs live", "this is a game so you should be able to do anything"): dcs/LiveLink, a switch on SETUP, off by default: status.json, program.txt, do.txt, done.txt in <world>/tfmgpetro/live/<code>; may do all the owner may, resetting an emergency stop included (Lua on CC computers still may not). tools/dcs_live.py is the other end.
0.8.54 (Dec 28, the owner's wish): the LNG Tank is gone, LNG goes into a normal Large Steel Tank; no boil-off.
