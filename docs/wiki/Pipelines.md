# Pipelines

![A pipeline between two tanks](img/pipeline.webp)

Moves one fluid over any distance, **also through unloaded chunks**, for next to no lag: the pipe blocks are only for show and the
oil is a few numbers saved with the world. A 3000 block line takes about 4 microseconds per second.

1. Put a **Pipeline Terminal** against the tank or machine at the oil field.
2. Lay **Pipeline** like any other pipe. For a long stretch **sneak + click** the terminal or any part of the line: 3 pipes are added to
   its open end (`pipesPerClick`), hold the button to keep going. One dye colours everything up to the next pump or terminal.
3. Hold a **Between-Bearings Pump** and click the line: it goes on the end, pumping away from the start. Give it power from the
   side, then carry on with pipe. The line needs one near the start and one for every **500 blocks** (a large one does 1,500); the slowest sets the flow.
4. Hold a second terminal and click the line to finish it, against the tank at home. Right-click a terminal with an empty hand to
   read the line; that also joins pipes that lie next to each other but never connected.

- The start keeps its chunks loaded. **Sneak + click** a terminal with empty hands and use the button in that window to switch that off for one line, `keepLoaded` for all.
- A wrench on a pump's pipe end or on a terminal **reverses the whole line**, oil included. On an unfinished line it turns only that pump.
- A wrench in the **middle** of a straight pipe makes a window that shows the oil inside. Near an end it connects or disconnects two pipes. Sneak + wrench takes back up to 32 from the open end.
- Oil travels 40 blocks per second and each block holds two buckets. Create pipes can also feed or empty a terminal.
- Pumps in unloaded chunks keep the state they were last seen in. Visit each one once so it is running.
- If a pipe is broken the line stops and keeps its oil until it is repaired.
- The **sending terminal keeps 3 x 3 chunks loaded** so a pumpjack next to it keeps working while you are away, for at most 8
  lines per dimension. Keep the pumpjack, its power and the first pump inside that area.

- **Pipeline Tap**: goes on the side of any pipe of a finished line and takes a set amount of what passes, the rest flows on. Click it with an
  empty hand to set how much; redstone turns it down, 15 shuts it. A tank, Create pipes or the **terminal of another line** connect to it,
  which is how you branch off. It works while its chunk is loaded.

- **Sorting Valve**: put it at the receiving end and the line may carry **several fluids, one after the other**. Three outlets with a fluid each
  (click with a bucket; sneak + empty hand clears), everything else goes up. A full outlet stops the line, so nothing ends up in the wrong tank.
  Lines without one carry a single fluid as before. A Flow Meter clicked with a bucket gives a comparator signal while that fluid passes.

Config, `[pipeline]`: `blocksPerPump`, `blocksPerSecond`, `keepLoadedRadius` (-1 = never), `keepLoadedLimit`.

## Buried pipes and bridges

![A pipe on a trestle and a bridge](img/supports.webp)

- **Bury a pipe**: click it with grass, dirt, sand, gravel, stone, concrete and the like (one block each), or hold that in the other hand while you
  place pipes. It then looks exactly like the ground. The wrench digs it out and gives the block back; breaking it drops both.
- **Pipe Trestle**: click the underside of a pipe and it goes down to the ground by itself (up to 64 blocks). **Pipe Bridge**: a truss that runs along
  below the pipe across a gap. Pipes clamp to both by themselves, a dye colours everything connected.
