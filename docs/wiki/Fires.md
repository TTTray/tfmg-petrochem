# Fires and firefighting

![Two monitors on a burning tank, one with water and one with foam](img/fire.webp)

**Off by default.** Set `mode` under `[tankFires]` in `config/tfmgpetro-common.toml` to `SAFE`, `LEAKS` or `FULL` and run `/reload`, which also brings the recipes of the gear.
Worlds that ran an older version keep what is written in their file, and that was `SAFE`.

- **What burns:** large steel tanks with fuel in them, and columns, cabin furnaces, quench towers and heat exchangers that hold fuel.
- **What lights them:** lightning (a lightning rod close by draws it away), explosions, burning arrows of players, flint and steel, and a real fire that burns right beside them for a few seconds. Mobs never light anything, creepers included.
- **Oils, diesels, kerosene and jet fuel** burn. **Gases, naphtha, gasoline** and other light fuels explode after five seconds.
- After ten seconds a fire goes over to tanks and units within 4 blocks. It ends by itself after two minutes.
- A unit on fire stands still and loses what is in it. The fire never damages it.

**Leaks:** an open door of a tower or machine lets everything out, at every setting. The puddle grows with what ran out and dries up over some minutes. With `LEAKS` or `FULL` there is more to it:
- **Holes:** burning arrows, bullets and cannon shots of players punch holes in tanks, towers and machines. The fuller it is above the hole, the harder it comes out. Below the hole nothing leaks.
- **Any flame lights a puddle:** a fire, lava, a campfire, a burning arrow, a player who burns. All of it burns at once, hurts whoever stands in it and runs up to the hole or the open door. Gas and gasoline go off first.
- **To stop it:** water or foam on the puddle, water on the tank, then click each hole with a Heavy Plate. A shut door also puts the machine out.
- **`FULL`:** a tank of gas or gasoline that explodes is gone, and what is left of the fuel burns on the ground. The more there was in it the bigger the bang. In `LEAKS` it is only torn and leaks.
- Create Big Cannons, NTGL and Create Gunsmithing work if they are there. Plain bullets only make holes; incendiary rounds, flames, rockets and explosive shells light what they hit.

**Fire Monitor:** a water cannon that looks after itself. Pipe in water or foam from any side. It sees a fire within 48 blocks, turns to it and puts it out with 200 mB per tick.
- **As long as its jet is on a fire, that fire neither explodes nor spreads.** So one close to every tank of gasoline is worth it.
- A small tank takes 5 buckets of water, one of 30 x 30 about 140. Several monitors add up.
- A comparator gives a signal while something burns. A redstone signal makes it spray where it points, which also puts out burning blocks.
- In a control system it is an `FM` with `flow`, `fire`, `level` and `on`. Tanks and big units have a `fire` reading too: `when TK-1.fire` can shut valves and sound the siren.

**Firefighting Foam:** 950 water and 50 ethylene glycol in a mixer. Does four times as much as water.

**Fire Extinguisher:** hold right click. For small tanks, burning blocks and burning friends. Holds 4 buckets of foam; fill it by spout or at a tank of foam. A water bucket puts out any tank or unit too, if you get close enough.

| Setting | Default | |
|---|---|---|
| `mode` | `OFF` | `OFF`: nothing burns. `SAFE`: fire and bangs that hurt whoever is close but never touch blocks. `LEAKS`: also holes, spills and burning puddles, still no block is broken. `FULL`: all of that, explosions break blocks and fire spreads to the surroundings. |
| `explosions` | `true` | `false`: light fuels only burn too |
| `explosionsIgniteTanks` | `true` | Whether TNT and shells light tanks and units. Creepers never do |
| `lightningIgnites` | `true` | |
| `spreadToNeighbours` | `true` | |
| `bigUnitsBurn` | `true` | |
| `burnSeconds` | 120 | |
| `fuseSeconds` | 5 | Time until something explodes |
| `burnPercentPerSecond` | 0.25 | How fast a fire uses up a tank |
| `maxExplosionPower` | 8 | TNT is 4 |
| `maxTankBlast` | 14 | The same for a tank that bursts in `FULL` |
| `explosionFluidLossPercent` | 20 | |
| `gunsAndCannons` | `true` | Whether bullets and cannon shots do anything |
| `holesPerMachine`, `holeRate` | 6, 250 | Most holes, and mB per second with one block of fluid above |
| `largestPuddle` | 300 | In blocks |
| `monitorRate`, `monitorRange` | 200, 48 | |

**Lag:** without a fire a monitor looks at one empty list twice a second. A leak works once a second, with one puddle and one fire for each tank or machine.

![The Ponder scene of the Fire Monitor](img/ponder_fire.webp)
