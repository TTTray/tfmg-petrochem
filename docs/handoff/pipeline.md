# Pipeline and drilling rig

**What it does.** Long line that also works in unloaded chunks. A booster pump goes between the tank and the first terminal. The longer the line, the less it moves; more pumps help. Taps give a branch and need a pump before them. Girders make posts under a pipe.

**Code.** `pipeline/PipelineData.java` (the lines, saved with the world), `pipeline/Booster.java`, `TapBlockEntity.java`, `GirderPost.java`, `client/PipeModel.java`, `well/*` for the rig, `tools/create_look.py` (stem, table, tap), `tools/lang.d/pipeline.json`.

**Decided.** The Pipe Trestle is gone, girders do its job (95). Losses are for new worlds: **the live server's lines from 0.7.6 must go on as they are.** Check the config default on a copy of an old world before any update there.

**Tests.** `PipelineSelfTest`, `FeedSelfTest`, `WellSelfTest` (part `plant`).
**Seen in the game** on December 29: terminal, line, end flange, tap with a branch laid from it, stem, rotary table.
**Open.** A girder post placed by hand (95), flange on tanks (86), and an oil run through a tap with the booster pump.

**Point 98, December 29, static review.** The rotary table already had a top flange at y=16 and two side flanges. The rear gearbox was flush but lacked the matching collar. The rear shaft and fluid access are unchanged. The frac pump and mixer now have top fittings, the fire monitor has a four-way stand and top fitting, and the narrow flare stack and cap have side fittings. The wide flare base supplies the geometry for its invisible inlet blocks. Check both placement orders in game, especially clearance around the plungers, whisk, rear shaft and swiveling gun. Check the appearance of unused flare ports along a tall stack. Model checks and direct Java 21 compilation of the changed blocks passed. Gradle could not initialize its file lock in the sandbox.

**December 31 (0.8.64), frac skid (145), `tools/create_look.py`.** Pump head: a triplex pump (crank case with the shaft through it, three plungers over an open gap moved by `FracRenderer`, copper fluid end with brass covers, suction and discharge headers that run on into the next head). The arm is one size, Create's banded pipe (`pipe()` helper, one texel a pixel) with a flange every block; `frac_arm_wide` is gone. Mixer: brass rim, heaped sand, outlet flange. Not seen in the game.
