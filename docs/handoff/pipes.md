# Pipes, valves, pumps

**What it does.** Big pipes join whatever they touch or point at, taper down to small things, and carry pressure on through valves. Valves and meters work in both directions. The Creative Pump has a slider (0 to 2,048 mB per tick) and reaches 1,000 pipes.

**Code.** `unit/BigPipeBlock.java` (shape and joining), `unit/BigPipes.java` (the net: one object for a line, no fluid in it), `client/BigPipeModel.java`, `valve/Way.java` (which way a valve flows now), `valve/Push.java` (passes pressure on), `valve/Reach.java`, `valve/CreativePump.java`, `client/ValueScreen.java` (slider windows), `tools/lang.d/pipes.json`.

**Decided.** Two lines side by side stay two until a wrench clicks the seam. A pump on the suction side works through a valve, whichever way the valve was placed (76, asked for several times).

**Traps.** The line forgets its pressure on saving, Create's small pipes do not: test after a reload. Asking for a fluid is not the same as taking it: `took(..., false)`.

**Tests.** `PipeSelfTest` (part `pipes`), `ValveSelfTest`.
**Open.** 76, 100 and 102 want trying by hand: both directions, both orders of placing, after a reload.
