# Plant power: generator, high voltage, duct (design, Dec 28; NOT built, waits for the owner's go)
Asked for by the owner through the session that designed the refinery floor. Replaces "NO own wires or cables" in PLAN-0.8 once the owner agrees.
- Generator 7x7x9 for the 5x5 turbine (shaft 4th block up): 34,560 SU per RPM, 6,635,520 SU at 192 = 172,500 FE/t at 0.026 = 938 kW at 0.184 FE/W. Small one 5x5x6: 2,627,666 SU, 68,000 FE/t. Load on the shaft follows the power drawn, never more than what the kinetic network has left. FE and Power Grid terminals at once, no switch. Built from visible parts on a foundation, like the other machines.
- Duct net = one object with numbers (like power/Grid): big duct 200,000 FE/t at 13.8 kV, tray 25,000 at 480 V. Ends are ports: FE, or a Plug on wires. Nothing of it inside Power Grid's solver, so no block ticks.
- Transformer is the only way between duct and tray or machine; loses 1%. Unit 3x3x3 5,000 FE/t, big 5x4x4 25,000. Step up to 69 kV for the pylon line, which then carries 200,000.
- Switchgear cabinet: a breaker per feeder. Motor cabinet: four motors each. Both optional. Poles string themselves.
Tested with Power Grid 0.6.2: solver exact at 13.8, 69 and 138 kV, 8 loads that change every 3 ticks cost 0.02 to 0.07 ms per tick. Our Plug has to change for it: OFF = 1e6 ohm leaks 190 W at 13.8 kV and 4.8 kW at 69 kV, and hold() sags 4.6% at full load. `[powerGrid] volts` and the dials stop at 2,000 V.
Efficiency: 0.026 x 30.72 = 80% before losses, about 78% behind two transformers and a duct. Wires to rotation in Power Grid's own motors: 0.026 / 0.184 / 0.15915 = 89%, no gain.
Test scripts: petro-tw wire/LiveVolts.java. Pictures: petro-film/power_hv.py, power_all.py.

## Step 1 is built: 0.8.48 (Dec 28, the owner said "go")
duct/ (DuctNet: numbers, DuctBlock: 6 arms and `node`, DuctSelfTest), unit/ElectricBlockEntity (generator with droop: output falls as the duct fills, the shaft pays the average a little later, never more than 99% of what is spare; transformer levels duct and tray both ways, up only when the duct is all but dead), unit/ShaftBlock(Entity) (the kinetic block in the front of a generator), wire/TerminalBlock(Entity) (Duct and Tray Terminal), tools/power_models.py, Ponder scene plant_power, config [plantPower]. Plug.OFF is 1e9 ohm now.
Measured: 79% of the rotation comes back; 0 stalled ticks, also when something else joins the shaft; battery wakes a dead plant; a duct of 4,039 blocks is found in 5 ms and costs 1 us a tick; over Power Grid wires nothing gained.
Still to do. Step 2: switchgear cabinets (a breaker per feeder, between two ducts), motor cabinets, DCS readings (Kind for generator, transformer, breaker) and the POWER page. Step 3: poles that string themselves, step-up transformer and 200,000 FE/t for the pylon line.

## Steps 2 and 3 are built: 0.8.49 and 0.8.50 (Dec 28)
duct/CabinetBlock(Entity) (switchgear, motor_cabinet: breaker between the bus in the lower half and the feeder above), client/CabinetRenderer; power/PoleBlock(Entity) extends PostBlock (high_pole, service_pole, pole_lamp item; links in the entity, DuctNet.join follows them), client/PoleRenderer; UnitKind.LINE_TRANSFORMER + Grid.highFill/highPut/highTake (a pylon behind it, 69 kV, highLineRate); Kind GENERATOR, TRANSFORMER, CABINET, rows on FarmPage.power, Saver, Writer.
Ducts that run side by side stay apart when laid (DuctBlock.beside), or two feeders would bypass their breakers.
Poles only join through loaded chunks (a pole line is one net; its far part is simply not there while unloaded). For unloaded ground: Line Transformer and pylons.
Checked: self-tests, live circuits, whole pack, played by hand on camera (poles strung, lamp clicked on, six devices linked, POWER page). Station 17 of the test world. Not tested: a real Massive Turbines turbine, two real clients, poles on Sable ships.
0.8.51: TerminalBlockEntity follows the load (keeps the line at 85%), DuctNet.beside is the one lookup for whatever touches a line. Live tests: tw live power2|hunt|mixed|terminals N. Next to hunt: poles on a Sable ship, goggles text of a 69 kV pylon seen in the game.
0.8.52: poles tested on a Sable ship (packlive.sh 20 "tw live aboard 140"); wires to poles left behind are dropped (moved flag). The few FE in a line are lost when it is assembled. Left: goggles text of a 69 kV pylon in the game, a real turbine, two clients.
Dec 28 04:55: the morning world opens with 0.8.52, station 17 runs, 69 kV pylon texts seen in the game. Only a real turbine and two clients are untested.
Dec 28 05:20: tw live gusts 150: two generators on one weak shaft whose speed jumps between 0 and 256 like a turbine's: 0 of 1200 ticks stalled, exactly 0.026 FE per SU. A real turbine with its boiler is still unbuilt.
Dec 28 05:46: tw live plag 170: 200 cabinets 19 us, 400 poles with 100 lamps 10 us a tick, worst tick 0.17 ms, a line of 400 poles is found again in 0.55 ms.
0.8.53: PoleRenderer draws 8, 4 or 2 steps by distance, crossed bands far away; 400 poles in the hidden window went from 13 fps to 20-60 (noisy).
