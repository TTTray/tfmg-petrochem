# Pipeline and drilling rig

**What it does.** Long line that also works in unloaded chunks. A booster pump goes between the tank and the first terminal. The longer the line, the less it moves; more pumps help. Taps give a branch and need a pump before them. Girders make posts under a pipe.

**Code.** `pipeline/PipelineData.java` (the lines, saved with the world), `pipeline/Booster.java`, `TapBlockEntity.java`, `GirderPost.java`, `client/PipeModel.java`, `well/*` for the rig, `tools/create_look.py` (stem, table, tap), `tools/lang.d/pipeline.json`.

**Decided.** The Pipe Trestle is gone, girders do its job (95). Losses are for new worlds: **the live server's lines from 0.7.6 must go on as they are.** Check the config default on a copy of an old world before any update there.

**Tests.** `PipelineSelfTest`, `FeedSelfTest`, `WellSelfTest` (part `plant`).
**Open.** Looks of tap, flange on tanks, stem and rotary table in the game (86, 90, 93, 96 to 98).
