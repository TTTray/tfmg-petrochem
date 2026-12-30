# Test world

**What it does.** A guided world with numbered stations. Every sign is one step. IT WORKS and SOMETHING IS WRONG mark the wall, and what is typed in chat is read afterwards.

**Code.** `tools/playtest/world.py` (the pads), `guide.py` (signs and starter pipes), `guide13.py` (fracking), `guide14.py` (gas plant), `stations.py`, `cracker.py`. The commands `tw ...` come from a helper that is only in test builds, never in a release.

**Learned the hard way.**
- Look at every machine in the finished world. Station 16 was shipped with a broken quench tower, because a train track from an older test had gone through it, and with invisible blocks of a machine that no longer exists.
- A well needs `well_casing` all the way down to a `tapped_reservoir`. The old station 13 could never have worked.
- "Running" means it was seen running.
- Do every sign's step by hand before Trey gets it.

**Open.** Codex works on it, see `../development/SESSION.md`. The giant refinery (112) comes last.
