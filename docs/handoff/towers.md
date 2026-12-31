# Towers

**What it does.** Base, shells, hatches, trays, head. Products leave through **Distillation Outputs** that the player puts on the wall. Their number picks the recipe, their order from below the product. A tray has to be between two of them, more for hard splits. If they do not fit, the tower stands still, uses nothing and says why; the lamps turn red.

**Code.** `unit/TowerBlock.java` (blocks and clicks; `Outlet` is the output), `unit/TowerBlockEntity.java` (`Tap`, `fit()`, `ghosts()`, `renew()` for old saves), `unit/Job.java` (recipes), `client/TowerRenderer.java` (name plates, green boxes), `tools/tower_models.py`, `tools/lang.d/towers.json`.

**Decided.** Wrong outputs: idle with a warning, not a worse split (Trey). Warm feeds (crude) may run with fewer outputs than products, with loss; gases may not. Hot crude runs at twice the rate. Preheated crude counts as ordinary crude. Pipes or pumps against a flat wall are ways in.

**Traps.** While a block entity is being sent to players (`write` with `client`), nothing may change a block or call `sendData`. Minecraft then never tells players about that chunk section again until they come back to it: doors do not move, goggles freeze, no error anywhere. Towers did that from 0.8.61 on, `packing` guards it now. The test build finds such chunks: `silent` in `tools/playtest/helper/TestWorld.java.txt`, it logs FROZEN with the block. `fits` is cached: set it to null on every scan. A save without the tag `Outputs` is an old tower and goes through `renew()`, which keeps products where pipes are.

**Tests.** `TowerSelfTest`, `HandSelfTest`, `UnitSelfTest` (part `units`). **Seen in the game:** crude tower with six outputs, green boxes, plates.
**Open.** Names on the plates are small from a distance. Trey has not played it yet.

**0.8.64 static review, December 31.** Extra bases check build and interaction permissions and loaded positions. Only successful placements spend items. HandSelfTest covers the off hand and Create's DeployerFakePlayer. Walkway checks visit only the four candidate rings for that height. All 1,248 height and clearance comparisons matched in a separate calculation. Game tests pending.

## December 31, 0.8.64
- **Base:** two opposite corners fill the square (`TowerBlock.Base.setPlacedBy`), sneak for single blocks. A shell on an unfinished base says what is missing.
- **Goggles** tell the next step in building order (`lacks()`): base, shells, trays, head, outputs. Short text for every machine, the rest while sneaking or with the client setting `fullGoggles` (`GoggleText.all`).
- **Walkways** stay at outputs and leave out only the block a pipe stands in (`Outlet.DECK`, `Shell.room`). A way in turns back into wall when its pipe goes.
- **JEI:** `jei/TowerPage` draws the tower with its outputs, trays and a parts list. It has to stay under 152 pixels high, Trey plays at a large GUI scale.
- **Test world:** `tools/playtest/guide20.py` with `fixworld.sh` changes the finished world; station 20 is towers from scratch, station 18 sends the heavy gas into its own tower.

## December 31, 0.8.65 candidate, audit 10 and 11

`TowerPlan` models a first tray at ring 2 and another every three rings. The preview uses the real tower's `spot` and `nth` through `TowerLayoutAccess`. Keep those invokers in sync with any signature changes in the tower branch. `TowerPage` numbers the outlets from the base, draws a head outlet on the dome and marks a compressed group with its layer count. The page is 170 by 151 GUI pixels. The 3x3, 4x4 and 5x5 buttons update the counts below the parts, starting at 4x4.

Bring full rings first. Two hatches and every wall outlet each refund one shell. The head uses one item and a dome outlet refunds nothing. For a 4x4 build with 14 trays and five outlets, bring 16 bases, 528 shells, two hatches, 56 tray blocks, one head and five outputs. Seven shells come back.

`TowerSelfTest.plans` uses survival clicks for four, fourteen and twenty layers. Run it after merging the tower branch. Check the buttons, numbers and breaks at GUI scale 4 on the client. No game run here.
## December 31, 0.8.65
- **Walkways** are never cut any more (replaces "leave out the block a pipe stands in"). `deck()` picks, in every twelve rings, the middle ring or the nearest one with no output or way in at knee or chest height, and no pump above. A pipe or pump standing where one walks gets a **bay** (`Band.BAY`, `Outlet.Walk.BAY`; the neighbors are `EDGE`, no railing): the floor goes a block further out. The walkway also runs past the rungs; that floor is only solid from above and not while sneaking (`Shell.getCollisionShape`). One cannot get past pipes two rings apart or less above each other all the way up; no block change helps there.
- **What it is for**: sneak and click any tower block with an output cycles the recipes (`choose()`, saved as `Plan`, `PlanOuts`). `layout()` places the products around the outputs that are there, wherever they are; it names the green boxes and the plates.
- **Next step**: `lacks()` while something is missing, `waits()` once it is built and empty: outputs, what is poured in once, water or steam, feed. A way in lists what it takes (`wayIn`).
- **Misfit** (`misfit()`): something in it and outputs that do not do. Blinking red blocks on the four posts of the foundation, and the DCS alarm "OUTPUTS DO NOT FIT".
- **Foundation**: a pipe or pump against it says "Connect one block higher" (`TowerBlockEntity.Hands`).
- **Tests** in `TowerSelfTest`: `walkways` walks the collision shapes, `fromNothing` builds a charge gas and a quench tower by clicks and compares every goggle line.
- **Not seen in the game**: walkway bays, lamps, green boxes high up, the head's name plate.
