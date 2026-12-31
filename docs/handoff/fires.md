# Leaks and fires

**What it does.** Config `mode`: OFF (default), SAFE (flames on the thing itself), LEAKS (holes, spills, burning puddles, no block breaks), FULL (explosions too). One leak system for doors, holes and spills. Right-click each hole with one steel plate after the fire is out.

**Code.** `leak/*` (`Leaks` the holes, `Spill` the puddle, `Shots` guns and cannons, `Source` what can leak), `tank/TankFire.java`, `unit/UnitFire.java`, `fire/*` (firefighting gear), `tools/lang.d/fires.json`.

**Decided.** Mobs never light or puncture anything. Only shots by players count. One puddle and one fire for each leak, for the frame rate. Open doors still spill with fires OFF. Ignition and punctures stay off.

**Tests.** `LeakSelfTest`, `FireSelfTest` (part `units`).
**December 29 history.** Server checks covered 46, 48 to 50, 52, 53 and 56. They missed the six-hole cutoff. Keep 51 and 52 open pending the new playtest.
**Open.** Guns (NTGL, Create Gunsmithing) and Create Big Cannons need a try in the whole pack; the self-tests run without them. How jets, puddles and big flames look, and the frame rate with a large fire.
**Known limits.** A fire beside a machine is noticed when a block next to it changes, so one that burned before a reload is missed. In FULL 20% of the fuel goes in the blast and the rest into the puddle.
**Known limits.** A shot into the roof makes no hole. In FULL 20% of the fuel goes in the blast and the rest into the puddle.

## December 31, 0.8.64 candidate, agent/fire64

- **147 and 152.** The door, spill and goggles use the same fluid priority. Fuel floats over other liquids, water comes last and gas stays separate. The existing fuel and explosive amounts still control ignition and blasts. A new optional `Under` stack records what remains after the slick burns away. Old saves still load, but an old mixed puddle saved as water has no oil identity until more oil arrives. `Slick` caches a shaded mesh with continuous texture coordinates and a feathered boundary for `LeakRenderer`.
- **158.** The old renderer selected every flame again from a changing cell count. Landing history could also reset when it filled up. `Flames` retains world positions and phases per spill and eases the height of each jet and ground flame. A burst sends the existing spill immediately with the old jets retired. Tank spread skips burning puddles. Lid flames ease in and out. Diesel still burns without a fuse. Use gasoline for the FULL burst check.
- **Shots.** In the existing common config under `tankFires`, the server rolls `burningProjectileIgnitionChance` (1.0) or `bulletIgnitionChance` (0.15) once per new large tank hole in LEAKS or FULL. In 0.8.64 plain arrows did nothing. SAFE, separate explosion ignition and machine hits keep their existing rules.
- **Verification pending.** `LeakSelfTest` adds mixed doors, ignition and burnout, mesh opacity, growth and repeated sync, FULL spill continuity, and chance endpoints with arrows and the CBC callback. The wrapper could not lock either queue slot in the sandbox, so compile and run `units` before merging. Check stations 3 and 18, the large tank before and after a blast, frame rate and the actual NTGL and CBC hooks in the pack.
**December 31 (0.8.64), slim flare (142).** The necks that stuck out of every piece are gone: `client/FlareStubModel` draws one only on a side a pipe comes in from (`FlareStackBlock.pipeSides`, looked up when the chunk is drawn, so old flares too). Every third shows the same plate row (rows 7 and 8 of the tank sheet end on a black line). The pilot runs straight up one flat side on two clips. Test "a slim stack has a neck only..." (`FlareSelfTest`, part `refinery`). The hull (wide) flare is unchanged.

**0.8.64 static review, December 31.** Spill landings, flame checks and cached pool cells skip unloaded chunks. LeakSelfTest checks an old landing outside loaded terrain. Game tests pending.


## December 31, 0.8.65 candidate, agent/holes65

**51–52 reopened.** Trey hit a real six-hole limit at 07:16 and again in 0.8.64 (11.15.02 screenshot). The old test stopped after proving the limit worked. The old squared distance of 0.3 also discarded hits within about 0.55 blocks. Vertical impacts and plain arrows were excluded. The window is part of the tank wall and already uses the same collision and shot hook. There was no shot cooldown.

- In LEAKS and FULL, player arrows, including plain ones, puncture walls, glass, roofs and undersides. Only burning arrows can ignite fuel. Guns and cannons still honor `gunsAndCannons`. Tank ignition chances apply once per fresh hole. Two callbacks for the same impact count once. OFF, SAFE and mob restrictions stay in place.
- `tankFires.maxPuncturesPerMachine` defaults to 64 and accepts 0–256. The old `holesPerMachine` setting is ignored, including custom values. Set the new key to 0 to disable new holes. At the limit the two oldest holes merge at the second one's position and the next hit gets its own hole. At 1 the single hole widens. A direct hit on the same face increases area and outflow up to four times normal, twice the diameter. Old saves without `Size` start at normal width. Goggles count holes, including dry ones. A Heavy Plate or another item in `c:plates/steel` closes even a fully widened hole.
- One spill per source. The server caches holes in height order, stops at the liquid line and drains each vessel once a second at most. Only fluid actually withdrawn feeds jets. Gas pressure and liquid running down tower trays retain their existing behavior. New chunk watchers get a snapshot. Later updates omit unchanged hole and jet lists. Use matching clients. Streams, spray and jet flames draw within 40 blocks. Flame positions are indexed across updates.
- **Pending verification.** Run `units` for `LeakSelfTest`. New cases cover 40 same-tick arrows and refill, widening, saves including six legacy holes, sync, patching, a roof, shot 65, limited fluid in a tank and tower, and an empty furnace. The timing log uses 64 holes. Try a copy with the old config, fire the Gunsmithing pistol and CBC rounds past six, check the window, roof, goggles, chunk re-entry and frame rate with burning streams. No compile, game run or timing result in this worktree.
## December 31, 0.8.65 candidate, audit 4 and 22

`Leaks.beside` now watches a fire and each adjacent machine piece separately. `FireWatch` queues checks from newly loaded chunks when fires are enabled, including the outside edge when the machine loads last. The regular leak timer checks them after loading. A controller in a third chunk may arrive later. The four-second delay restarts on rediscovery. Merge the small watch changes in `Leaks.java` separately from the shot changes.

`LeakSelfTest.beside` strikes flint and steel between two tanks on a chunk boundary and replays each load path after clearing the watches. Verify actual unloading and restarting with fires enabled in the boss's test world. Flare stacks and inlets now show the cap's operating status through goggles. Check the readout at the base of a tall flare.
