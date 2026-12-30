# Leaks and fires

**What it does.** Config `mode`: OFF (default), SAFE (flames on the thing itself), LEAKS (holes, spills, burning puddles, no block breaks), FULL (explosions too). One leak system for doors, holes and spills. Holes are patched with a steel sheet.

**Code.** `leak/*` (`Leaks` the holes, `Spill` the puddle, `Shots` guns and cannons, `Source` what can leak), `tank/TankFire.java`, `unit/UnitFire.java`, `fire/*` (firefighting gear), `tools/lang.d/fires.json`.

**Decided.** Mobs never light or puncture anything. Only shots by players count. One puddle and one fire for each leak, for the frame rate. Nothing runs while it is OFF.

**Tests.** `LeakSelfTest`, `FireSelfTest` (part `units`).
**Open.** Being checked against the list now. Create Big Cannons and the gun mod need a try in the whole pack.
