# Leaks and fires

**What it does.** Config `mode`: OFF (default), SAFE (flames on the thing itself), LEAKS (holes, spills, burning puddles, no block breaks), FULL (explosions too). One leak system for doors, holes and spills. Holes are patched with a steel sheet.

**Code.** `leak/*` (`Leaks` the holes, `Spill` the puddle, `Shots` guns and cannons, `Source` what can leak), `tank/TankFire.java`, `unit/UnitFire.java`, `fire/*` (firefighting gear), `tools/lang.d/fires.json`.

**Decided.** Mobs never light or puncture anything. Only shots by players count. One puddle and one fire for each leak, for the frame rate. Nothing runs while it is OFF.

**Tests.** `LeakSelfTest`, `FireSelfTest` (part `units`).
**Checked against the list** on December 29: 46, 48 to 50, 52, 53 and 56 are built and tested on the server, 51 is built only.
**Open.** Guns (NTGL, Create Gunsmithing) and Create Big Cannons need a try in the whole pack; the self-tests run without them. How jets, puddles and big flames look, and the frame rate with a large fire.
**Known limits.** A fire beside a machine is noticed when a block next to it changes, so one that burned before a reload is missed. A shot into the roof makes no hole. In FULL 20% of the fuel goes in the blast and the rest into the puddle.
