# Night of 2026-12-27: bug hunt (notes for carrying on)
Suspects from reading:
1. Tower: pipes keep the old Flange when only the core chunk reloads -> invalidate caps of ports in scan().
2. Tower undo()/loosen(): one head (1 item) becomes n*n loose heads -> dupe?
3. Unit Hatch item handler: 64 shells in store = hopper thinks full, parts can't come in -> two slots (shells / the rest).
4. fromShip: u.store shells lost.
- user: DON'T STOP before 7-8 am; keep hunting even when the list is done (delete timer only after that)
5. UnitPartBlock/UnitBlock/MainBlock: useItemOn passes to default -> useWithoutItem answers -> holding a pipe and clicking never places it (needs sneak). Check all blocks.
DONE in source (not released): 1-5 fixed + unit/HandSelfTest.java (part "hand": PART=hand bash $S/ptest.sh 0). Battery front = Create dial, no bug.
NEXT: live server with real Deployers/hoppers/chunk unload (petro-tw server), upgrade from 0.7.6, trains, gas plant; then release 0.8.40.
Live test server (light, 2 GB): ~/.cache/petro-live, scripts ~/.cache/petro-tw/{sync,liveup,livetest}.sh, code Live.java + unit/LiveUnits.java. Hoppers ok 16/16, all 93 flanges ok with pipes+pumps, deployers: now allowed to put insides/door (fixed in take()).
Upgrade 0.7.6 -> new on a copy of the live world (~/.cache/petro-upg, script ~/.cache/petro-tw/upg.sh): all 4 tanks, 262 pipes, pump, 526 B in the line kept. Server then crashed in extra_gauges OverflowPanel (create:factory_gauge at -1319 203 641) - not ours, maybe only because the copy lacks parts.
Live server crashes seen (not ours, tell the user): 2x extra_gauges overflow gauge at -1319 204 641 (Dec 25 23:29/23:33), 2x Create FluidNetwork "invalid cache" (Dec 22, Dec 25 21:54, at -1347 188 632), 1x ksd_reloadfix PipeRefresher (Dec 25 19:58), 1x Sable/gadgetsngizmos assembly (Dec 23).
Freight: DockBlock passes the click of a pipe/wrench (fixed in ~/.cache/freight-build, make it 0.1.2). Next: real train contract test (scratch copy ~/.cache/freight-tw + petro-live).
Real train contract works (freight-tw LiveTrain.java, command /ftrain). Fixed: rolling trains counted as still (Fleet.java).
RELEASED 0.8.40 + freight 0.1.2 (02:52): GitHub, share, ~/Games/petro-test. release script: ~/.cache/petro-tw/release.sh OLD NEW title body.
NEXT ideas: loading arm on real train; Sable ships; client run (render errors, GUI); two players; chaos/fuzz tests (random break/place, save/reload); explosions; recipes loops (free items/energy); JEI; wiki.
App quit 02:55 to 09:14 (nothing ran). Fuzz (unit/Fuzz.java, "tw live fuzz 20 6 2500 1"): 15,000 steps, 0 errors.
STOPPED Dec 27 09:20 on the user's word. Loading arm fills and empties a real train (ok). Not done: game window/screens, two players, Sable ships.

Dec 27 later: RELEASED 0.8.41 + freight 0.1.3 (contracts follow rebuilt ships, two-player races, DCS window crashes, wrapping texts, Hands.java).
