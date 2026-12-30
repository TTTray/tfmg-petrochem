# Skydive as a player
Skydive (through the unofficial client Freefall, `~/Apps/freefall`, signed in by Trey) plays the test world with mouse and keyboard on a hidden X screen. It never sees the real desktop.

1. Work folder is `~/.cache/petro-skydive` (these files are a copy). Test build of the mod with `TwClient` in `~/.cache/petro-tw`: `sync-rc.sh`, then `gradlew jar`; check the jar name in `screen.sh`.
2. `bash screen.sh start` : headless gamescope, inside it Xwayland `:77`, on that only the game. `-Dtw.point=true` turns the view to whatever is pointed at and clicked.
3. `python3 mk.py` writes the bag for each station (`kits.json`) and hints. `python3 center.py &` puts the pointer back to the middle after a move (else the same spot cannot be pointed at twice).
4. `PER=60 LIMIT=92 python3 -u walk.py 7 8 12:2,3 >> walk2.log` : puts it before every step sign, reads it the sign, collects its one line report and a picture in `wNN/`. A line `ASKS picture | sign | question` waits 45 s for a file `answer`.
5. `bash screen.sh end`.

**Costs** about 1 % of the allowance (Plus) for every 35 to 40 seconds connected; all stations once took 65 %. Let it do single steps: left alone it gets lost and gives up.
**Bad at** ladders, long walks, exact placing round corners. Check every PROBLEM against its picture before believing it.
**The hidden game has its own config** (`~/.cache/petro-tw-view/game/config`): fires were OFF there on the first run.

**Video.** `run1.sh` records the hidden screen while it plays, `cut.py` puts sign and comment over it (cues.json: start of the session, reports with times, sign texts).
