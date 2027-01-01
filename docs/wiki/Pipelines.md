# Pipelines

![A pipeline between two tanks](img/pipeline.webp)

Moves one fluid over any distance, **also through unloaded chunks**, for next to no lag: the pipe blocks are only for show and the
oil is a few numbers saved with the world. A 3000 block line takes about 4 microseconds per second.

1. A **Pipeline Terminal** up to 16 blocks of normal pipe from the tank. **Nothing moves without a pump that turns**, but it may stand anywhere: on the pipes between tank and terminal
   (Mechanical, Utility or Between-Bearings), or out on the line, from where it draws out of the tank through the terminal. A pumpjack right beside the terminal needs none.
2. Lay **Pipeline** like any other pipe. For a long stretch **sneak + click** the terminal or any part of the line: 3 pipes are added to
   its open end (`pipesPerClick`), hold the button to keep going. One dye colors everything up to the next pump or terminal.
3. Hold a **Between-Bearings Pump** and click the line: it goes on the end, pumping away from the start. Give it power from the
   side, then carry on with pipe. With a pump at the tank a short line needs none of these; a long one wants one for every **500 blocks** (a large one does 1,500); the slowest sets the flow.
4. Hold a second terminal and click the line to finish it, at the tank at home or up to 16 pipes from it; no pump is needed there. Right-click a terminal with an empty hand to
   read the line; that also joins pipes that lie next to each other but never connected.

- The start keeps its chunks loaded. **Sneak + click** a terminal with empty hands and use the button in that window to switch that off for one line, `keepLoaded` for all.
- A wrench on a pump's pipe end or on a terminal **reverses the whole line**, oil included. On an unfinished line it turns only that pump.
- A wrench in the **middle** of a straight pipe makes a window that shows the oil inside. Near an end it connects or disconnects two pipes. Sneak + wrench takes back up to 32 from the open end.
- Oil travels 40 blocks per second and each block holds two buckets. Goggles on a terminal say what it moves, what the booster pump brings and which of the two holds the other back.
- **The longer the line, the less it moves**: all of it up to a tenth of what its pumps are good for, 63 % at a quarter, 45 % at half and about a third at the end. More pumps share the length. `flowFallsWithLength` switches this;
  it is on in a new config file and **off in one from before 0.8.61**, where a line moves everything up to its limit and nothing beyond.
- Lines from before 0.8.61 go on without a booster pump, as long as their terminals stay where they are.
- Pumps in unloaded chunks keep the state they were last seen in. Visit each one once so it is running.
- If a pipe is broken the line stops and keeps its oil until it is repaired.
- The **sending terminal keeps 3 x 3 chunks loaded** so a pumpjack next to it keeps working while you are away, for at most 8
  lines per dimension. Keep the pumpjack, its power and the first pump inside that area.

- **Pipeline Tap**: goes on the side of a straight pipe and takes a set amount of what passes, the rest flows on. Click it with an
  empty hand to set how much; redstone turns it down, 15 shuts it. The hand wheel and the readout show it. Put it **behind a pump**: before the first one there is only what the booster pump has to spare.
  A tank or Create pipes connect to it, and a **pipeline laid from it is a branch**: a pump and a terminal at its far end, none at the tap. It works while its chunk is loaded.

- **Sorting Valve**: put it at the receiving end and the line may carry **several fluids, one after the other**. Three outlets with a fluid each
  (click with a bucket; sneak + empty hand clears), everything else goes up. A full outlet stops the line, so nothing ends up in the wrong tank.
  Lines without one carry a single fluid as before. A Flow Meter clicked with a bucket gives a comparator signal while that fluid passes.

Config, `[pipeline]`: `blocksPerPump`, `flowFallsWithLength`, `blocksPerSecond`, `keepLoadedRadius` (-1 = never), `keepLoadedLimit`.

## Buried pipes and bridges

![A pipe on a post of girders and a bridge](img/supports.webp)

- **Bury a pipe**: click it with grass, dirt, sand, gravel, stone, concrete and the like (one block each), or hold that in the other hand while you
  place pipes. It then looks exactly like the ground. The wrench digs it out and gives the block back; breaking it drops both.
- **Posts**: click the underside of a pipe or a big pipe with Create's **Metal Girder** or a truss of TFMG and a post goes down to the ground by itself, up to
  64 blocks and as far as the stack lasts. Sneak places one, like any block. **Pipe Bridge**: a truss that runs along below the pipe across a gap. Pipes clamp to both by themselves.
