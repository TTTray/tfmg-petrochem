# Pipeline and drilling rig

**What it does.** Long line that also works in unloaded chunks. A terminal at each end is all it needs: the sending one draws by itself from a tank up to 16 blocks of ordinary pipe away (Create, TFMG, Big Steel Pipe, or right at its face). Pumps are for speed and long ways.

**Supply (0.8.65, `pipeline/Booster.java`).** Trey, December 31: "as long as its within 16 blocks it can pull and no pump is needed". This overrides "liquids only move with rotation" for this terminal only. The search walks pipes and pumps that face the terminal, on change of the line and every 5 seconds, cached. Server config `[pipeline] inputRange` 16, `inputRate` 1024 mB per tick (through a valve or meter 512, as before). A faster pump pushing in wins. A shut Create valve or a filter on the way holds the fluid back. A tank the far end also reaches is never drawn. Nothing found: "No pump or tank within input range (16 blocks)". `FAR` and `HIGH` states are kept only because the order is saved.

**Which end sends, without pumps on the line (`PipelineData.leads`).** A pump or pumpjack pushing into one end decides. Else a line that has had fluid keeps its way (saved; lines from before keep theirs). A line that never had any goes from the end that finds a full tank, and if both or neither do, from the terminal placed first. A wrench on a terminal turns it round.

**Rate (`PipelineData.flow`).** The supply's rate up to 750 blocks, beyond that rate x 750 / length, never zero. Each running pump on the line adds its reach. A line never gets slower by adding a pump. Lines of pre-0.8.61 terminals with pumps take straight from the tanks beside them as before and are not searched.

**Ends (143).** `PipelineData.chain` follows a line through its pumps and forgets stale pipes and joints on a click; `LineEnd.why` says what is in the way or who is joined. Taps give a branch and need pressure before them. Girders make posts under a pipe.

**Code.** `pipeline/PipelineData.java` (the lines, saved with the world), `pipeline/Booster.java`, `TapBlockEntity.java`, `GirderPost.java`, `client/PipeModel.java`, `well/*` for the rig, `tools/create_look.py` (stem, table, tap), `tools/lang.d/pipeline.json`.

**Decided.** The Pipe Trestle is gone, girders do its job (95). Losses are for new worlds: **the live server's lines from 0.7.6 must go on as they are.** Check the config default on a copy of an old world before any update there.

**Tests.** `PipelineSelfTest`, `FeedSelfTest`, `WellSelfTest` (part `plant`).
**Seen in the game** on December 29: terminal, line, end flange, tap with a branch laid from it, stem, rotary table.
**Open.** Tank-fed lines not tried by hand in the game. A girder post placed by hand (95), flange on tanks (86), and an oil run through a tap with the booster pump.

**Point 98, December 29, static review.** The rotary table already had a top flange at y=16 and two side flanges. The rear gearbox was flush but lacked the matching collar. The rear shaft and fluid access are unchanged. The frac pump and mixer now have top fittings, the fire monitor has a four-way stand and top fitting, and the narrow flare stack and cap have side fittings. The wide flare base supplies the geometry for its invisible inlet blocks. Check both placement orders in game, especially clearance around the plungers, whisk, rear shaft and swiveling gun. Check the appearance of unused flare ports along a tall stack. Model checks and direct Java 21 compilation of the changed blocks passed. Gradle could not initialize its file lock in the sandbox.

**December 31 (0.8.64), frac skid (145), `tools/create_look.py`.** Pump head: a triplex pump (crank case with the shaft through it, three plungers over an open gap moved by `FracRenderer`, copper fluid end with brass covers, suction and discharge headers that run on into the next head). The arm is one size, Create's banded pipe (`pipe()` helper, one texel a pixel) with a flange every block; `frac_arm_wide` is gone. Mixer: brass rim, heaped sand, outlet flange. Not seen in the game.

**Stopping a line (0.8.65).** A pump that stands still between tank and terminal shuts the way, as in Create: clutch it off and the line stops. Without any pump the terminal draws by itself; redstone or the control room stops it.

**0.8.64 static review, December 31.** Clicks and terminal transfers skip unloaded positions and keep remembered joints. A feed pump's five-second check now precedes dispatch. The old inline pump path still draws directly. PipelineSelfTest covers a distant unloaded end and FeedSelfTest checks the tick a stopped pump is detected. Game tests pending.

**December 31, 0.8.65 candidate, audit 4 and 20.** The final goggle pass shortens terminal, sorter and tap output. Rig, frac and well controllers show operating status before supplies and pressure. The pipeline package is reserved. The short-stack post change and replacement for the conflicting one-girder assertion are prepared separately in `~/.cache/petro-agents/tmp/polish65-girders.patch`. The patch passed `git apply --check` against `7f7a0fe4` and still needs integration and the plant suite.
