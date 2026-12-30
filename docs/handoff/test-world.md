# Test world

**What it does.** A guided world with numbered stations. Every sign is one step. IT WORKS and SOMETHING IS WRONG mark the wall, and what is typed in chat is read afterwards.

**Code.** `tools/playtest`: `world.py` (the pads), `guide.py` (signs and starter pipes, reads `guide07.py` to `guide18.py`), `giant.py` (the giant refinery). The commands `tw ...` come from a helper that is only in test builds, never in a release. `stations.py` and `cracker.py` are an earlier try by Codex and not used in the world Trey plays.

**Where the worlds are.** `~/Games/petro-test`: `world-fresh` (19 stations, `start.sh fresh`), `world-giant` (`start.sh giant`), the next version in `next`.

**Learned the hard way.**
- Look at every machine in the finished world. Station 16 was shipped with a broken quench tower, because a train track from an older test had gone through it, and with invisible blocks of a machine that no longer exists.
- A well needs `well_casing` all the way down to a `tapped_reservoir`. The old station 13 could never have worked.
- "Running" means it was seen running.
- Do every sign's step by hand before Trey gets it.

- Stay at a station until it is done: away from it, its chunks stand still.
- A model that is missing or a texture that points nowhere only shows in the game, or with `tools/check_models.py`.

**Checked by hand on 0.8.62.** Station 13 from the lever to 143 mB of gas per tick, the poles of 17, girder posts at 11. The machines of 16 and 18 run.
**Giant refinery.** 24 towers, 8 furnaces, 4 cracking lines, 32 tanks on 128 x 128 blocks: 1.6 ms per tick on a server with the whole pack and nobody on it, 59 fps with a cap of 60 in the hidden game. Right after building it some towers can be black, that is light and goes away when the chunks load again.
**A player who does not know the code.** `tools/playtest/player`: Codex plays a station in the hidden game with looking and clicking only (`play.sh`, `HOWTO.md`, `task.txt`), sees a picture after every step and writes down where it got stuck. The first run found late goggles on tall towers, a waiting text that said nothing, and that no sign told how crude gets in. Do this with every station before Trey gets it.

**Open.** Stations 1 to 10, 12, 14, 15 and 19 step by step by hand. Frame rate of the giant refinery without a cap.
