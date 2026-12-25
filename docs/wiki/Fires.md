# Fires and firefighting

![Two monitors on a burning tank, one with water and one with foam](img/fire.webp)

**Off by default.** Set `mode` under `[tankFires]` in `config/tfmgpetro-common.toml` to `SAFE` or `FULL` and run `/reload`, which also brings the recipes of the gear.
Worlds that ran an older version keep what is written in their file, and that was `SAFE`.

- **What burns:** large steel tanks with fuel in them, and columns, cabin furnaces, quench towers and heat exchangers that hold fuel.
- **What lights them:** lightning (a lightning rod close by draws it away), explosions, burning arrows, flint and steel. Never anything else.
- **Oils, diesels, kerosene and jet fuel** burn. **Gases, naphtha, gasoline** and other light fuels explode after five seconds.
- After ten seconds a fire goes over to tanks and units within 4 blocks. It ends by itself after two minutes.
- A unit on fire stands still and loses what is in it. The fire never damages it.

**Fire Monitor:** a water cannon that looks after itself. Pipe in water or foam from any side. It sees a fire within 48 blocks, turns to it and puts it out with 200 mB per tick.
- **As long as its jet is on a fire, that fire neither explodes nor spreads.** So one close to every tank of gasoline is worth it.
- A small tank takes 5 buckets of water, one of 30 x 30 about 140. Several monitors add up.
- A comparator gives a signal while something burns. A redstone signal makes it spray where it points, which also puts out burning blocks.
- In a control system it is an `FM` with `flow`, `fire`, `level` and `on`. Tanks and big units have a `fire` reading too: `when TK-1.fire` can shut valves and sound the siren.

**Firefighting Foam:** 950 water and 50 ethylene glycol in a mixer. Does four times as much as water.

**Fire Extinguisher:** hold right click. For small tanks, burning blocks and burning friends. Holds 4 buckets of foam; fill it by spout or at a tank of foam. A water bucket puts out any tank or unit too, if you get close enough.

| Setting | Default | |
|---|---|---|
| `mode` | `OFF` | `OFF`: nothing burns. `SAFE`: fire and bangs that hurt whoever is close but never touch blocks. `FULL`: explosions of tanks break blocks and fire spreads to the surroundings. |
| `explosions` | `true` | `false`: light fuels only burn too |
| `explosionsIgniteTanks` | `true` | Whether creepers, TNT and shells light tanks and units |
| `lightningIgnites` | `true` | |
| `spreadToNeighbours` | `true` | |
| `bigUnitsBurn` | `true` | |
| `burnSeconds` | 120 | |
| `fuseSeconds` | 5 | Time until something explodes |
| `burnPercentPerSecond` | 0.25 | How fast a fire uses up a tank |
| `maxExplosionPower` | 8 | TNT is 4 |
| `explosionFluidLossPercent` | 20 | |
| `monitorRate`, `monitorRange` | 200, 48 | |

**Lag:** without a fire a monitor looks at one empty list twice a second.

![The Ponder scene of the Fire Monitor](img/ponder_fire.webp)
