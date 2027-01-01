# Test world

**What it does.** A guided world with numbered stations. Every sign is one step. IT WORKS and SOMETHING IS WRONG mark the wall, and what is typed in chat is read afterwards.

**Code.** `tools/playtest`: `world.py` (the pads), `guide.py` (signs and starter pipes, reads `guide07.py` to `guide18.py`), `giant.py` (the giant refinery). The commands `tw ...` come from a helper that is only in test builds, never in a release. `stations.py` and `cracker.py` are an earlier try by Codex and not used in the world Trey plays.

**Where the worlds are.** `~/Games/petro-test`: `world-fresh` (19 stations, `start.sh fresh`), `world-giant` (`start.sh giant`), the next version in `next`.

**Round 2 (0.8.65).** `round2.py > r2.txt`, run on an empty flat world (`FROM=<level.dat only> fixworld.sh NAME r2.txt`). Nine stations with only what Trey wanted to see again, everything to be built from nothing. Plain signs, hardly any floating text: about 200 glowing signs and labels took a third of the frame time in the old world. `start.sh fresh` opens it, `start.sh old` the one with 20 stations.

**A whole plant, tested without anybody (`whole.py NAME [minutes] [show] [quick] [dry]`).** Starts the pack server with the test build, places nine machines, asks them for their connections (`tw ports`), finds a way for every pipe by itself, hangs the wires, and lets the game sprint. Crude through a pipeline whose terminal is eight pipes from the tank and whose only pump is out on the line, a crude tower with six products; beside it an ethylene plant: ethane, three cabin furnaces, exchanger, quench, charge gas tower, C2 and C3 splitters, flare, 30 mB per tick in every stage, the leftover ethane goes back to the feed tank. Cooling towers and chiller train in closed loops; one generator, one transformer, three Large and four Extra Large motors; a control room with all machines, motors and tanks linked and four rules. Then it judges: right product in every tank, material balance within 1%, splitter ratios, closed loops, volts, leaks, ms per tick; and breaks things: turbine gone, tank full, no cooling, crude out, a control room rule, a restart. About 90 seconds. Creative: pumps between machines, burners, the turbine and make-up water. Exit code 1 if anything is wrong. `dry` tries only the routing with the ports of the last run. World for looking: `start.sh plant`.
Run it before every release; the restart alone found three bugs that 1,100 self-tests had missed.

**Learned the hard way.**
- A cleanup by coordinates was off by four blocks and nobody looked. Read the saved world afterwards.
- Look at every machine in the finished world. Station 16 was shipped with a broken quench tower, because a train track from an older test had gone through it, and with invisible blocks of a machine that no longer exists.
- A well needs `well_casing` all the way down to a `tapped_reservoir`. The old station 13 could never have worked.
- "Running" means it was seen running.
- Do every sign's step by hand before Trey gets it.

- Stay at a station until it is done: away from it, its chunks stand still.
- A model that is missing or a texture that points nowhere only shows in the game, or with `tools/check_models.py`.

**Checked by hand on 0.8.62.** Station 13 from the lever to 143 mB of gas per tick, the poles of 17, girder posts at 11. The machines of 16 and 18 run.
**Giant refinery.** 24 towers, 8 furnaces, 4 cracking lines, 32 tanks on 128 x 128 blocks: 1.6 ms per tick on a server with the whole pack and nobody on it, 59 fps with a cap of 60 in the hidden game. Right after building it some towers can be black, that is light and goes away when the chunks load again.
**A player who does not know the code.** `tools/playtest/player`: Codex plays a station in the hidden game with looking and clicking only (`play.sh`, `HOWTO.md`, `task.txt`), sees a picture after every step and writes down where it got stuck. The first run found late goggles on tall towers, a waiting text that said nothing, and that no sign told how crude gets in. Do this with every station before Trey gets it.

**Skydive played all stations on 0.8.62 (December 30).** How: `tools/playtest/player/skydive/README.md`. What came out of it, fixed in 0.8.63: Tower Shells that landed beside a machine under construction, a big pump that only fitted when one looked along the pipe, goggles that said Empty on a full tower for a second and "0 of 10 sections" on a new foundation, "Still missing" where a click was wanted, step numbers so big that they hid what was to be clicked, signs that spoke of windows that do not exist (8, 17), a sign standing in the way of its own duct (17), a step without a number (11), tanks at 9 that are full before anybody arrives (CLICK ME empties them).
Not really tried by it: the long line of 11, the well of 12 (ladders), pipes round corners at 3 and 14, crafting at 6.

**Open.** Stations 1 to 10, 12, 14, 15 and 19 step by step by hand. Frame rate of the giant refinery without a cap.
