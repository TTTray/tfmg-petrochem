# Pipes, valves, pumps

**What it does.** Big pipes join whatever they touch or point at, taper down to small things, and carry pressure on through valves. Valves and meters work in both directions. The Creative Pump has a slider (0 to 2,048 mB per tick) and reaches 1,000 pipes.

**0.8.65.** No messages at all on a Big Steel Pipe (overlay and empty-hand click are gone, Trey: "these are supposed to be real pipes"). An open end is one like Create's: liquid a pump pushes towards it runs out as a leak of package `leak` (once a second, also with fires OFF), and a pump draws up a source standing there (Create's own `OpenEndedPipe`). What a machine hands over by itself (`BigPipes.serve`) does not run out. Pipes join where one is placed against another or run into it, not by lying side by side; near the seam the wrench parts and joins them. Water Mains on an old server with an open stub will now spill what is pumped to it.

**Code.** `unit/BigPipeBlock.java` (shape and joining), `unit/BigPipes.java` (the net: one object for a line, no fluid in it), `client/BigPipeModel.java`, `valve/Way.java` (which way a valve flows now), `valve/Push.java` (passes pressure on), `valve/Reach.java`, `valve/CreativePump.java`, `client/ValueScreen.java` (slider windows), `tools/lang.d/pipes.json`.

**0.8.64 (135, 136, 146, 156).** Placing matches Create's fluid pipe (`PipeSelfTest.like` compares both, one click after another); the one intended difference is that two lines side by side stay two. Models are one texel per 1/16, cut from strips of Create's and TFMG's sheets (`write_mains` in `gen_data.py`). The mixed test checks working small pipes in both placement orders. The Creative Pump uses Create's creative purple.

**Decided.** Two lines side by side stay two until a wrench clicks the seam. A pump on the suction side works through a valve, whichever way the valve was placed (76, asked for several times).

**Traps.** The line forgets its pressure on saving, Create's small pipes do not: test after a reload. Asking for a fluid is not the same as taking it: `took(..., false)`.

**Tests.** `PipeSelfTest` (part `pipes`), `ValveSelfTest`.
**Open.** 76, 100 and 102 want trying by hand: both directions, both orders of placing, after a reload.

**0.8.64 static review, December 31.** Loconautics 0.1.4BETA registers industrial_pipe with Create's FLUID_PIPE block entity. Its experimental.industrialFluids switch defaults off in production and can cancel placement. PipeSelfTest.mixed first checks Create's own pipe in both directions. Optional pipes that pass no water either way between Create tanks without a big pipe get a logged skip. Create and TFMG remain mandatory. Check both switch settings in the pack. Game tests pending.

**December 31, 0.8.65 candidate, audit 4.** The manifold shows total flow or a pump check. Sneak for the six sides. Big pumps keep shaft stress and reach in the detailed view. Valves and meters show the current state before settings. See `GoggleSelfTest` in the units suite. Check flowing and stopped machines in the client.

**Big pipes look like the pipeline (0.8.67, round 2 point 11).** Only looks and the shape changed. `tools/bigpipe_models.py` makes the parts (13.2 px octagon, bolted flanges 15.9 px, mitred tees and crosses, a forged block for three arms round a corner), `client/BigPipeModel.java` puts them together in `getQuads`; the blockstates only name one part. A steel pipe has dark iron flanges so that it is told from the pipeline; copper is Create's copper; dye colors the body, flanges stay metal. A joint every eighth block and a foot every fourth on solid ground, counted like the pipeline's. Looked at with `tools/preview.py` only, not yet in the game. The selection box is 13.2 px (was 14).
