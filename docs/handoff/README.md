# Handover

Start here when you pick up this mod, whoever you are. One page per area: what it does, where the code is, what was decided and why, how it is tested, what is open.

| Page | Fix list points |
| --- | --- |
| [Towers](towers.md) | 43 to 45, 63, 64, 66 to 68, 107 |
| [Pipes, valves, pumps](pipes.md) | 55, 57, 58, 76, 84, 100, 102, 108 |
| [Motors and breakers](motors.md) | 77 to 83, 122 |
| [Plant power](power.md) | 119 to 121, 123 to 128 |
| [Machines](machines.md) | 59, 61, 65, 69 to 73, 101, 103, 104, 106, 110, 111, 113, 116 to 118 |
| [Pipeline and drilling rig](pipeline.md) | 85 to 98 |
| [Leaks and fires](fires.md) | 46, 48 to 53, 56 |
| [Test world](test-world.md) | 47, 60, 74, 99, 109, 112, 114, 115, 129 |

## Where things stand (December 31, 2026)
- **0.8.67** (January 1): Trey's spoken feedback on 0.8.66 (`Mods/petro-round2-feedback.md`). Pipelines move nothing without a turning pump, which can stand anywhere between tank and far end. Big pipes are round with bolted flanges (`tools/bigpipe_models.py`, `client/BigPipeModel.java`), the furnace blower is built in, `tools/zfight.py` takes the flicker out of all models, frac fluid comes from a Create mixer and basin (the old mixer still works, hidden), `/petro smoke 0..5`, machines name a fluid they refuse (`unit/Refused.java`), towers show "In:". The plant test runs ethane at 30 mB per tick and has a control room with a 9 x 4 screen. On the PLANT page devices nobody has placed move together instead of falling off the page.
  - Checks: units 286, plant 678, refinery 74, wires 132, whole plant 180, 0 failed. Whole pack 812 passed, 1 failed (creative pump through 58 pipes, the test's own clock, as before). Station 5 of the test world was played through in the client.
  - Not tried: the frac set by hand in the client, guns, the DCS alarm, the laptop installer on Windows, an upgrade of a real 0.7.6 world.
  - In the test world `tw drain` puts outward pumps on every flange, feeds too: not for a machine that is to run.
- **0.8.66** (December 31): what the first run of a whole connected plant found (`tools/playtest/whole.py`, 161 checks, see `test-world.md`). Pumps that stood dead after a restart (`mixin/FluidNetworkMixin`), a crash while loading from the fire watch of 0.8.65 (`leak/FireWatch`), and a world of Power Grid 0.6.2 that could not be opened again with long wires in loaded chunks (`mixin/WireEndpointMixin`, happens without any block of ours). Units 281, plant 671, refinery 74, wires 132, whole pack 805, one known failure.
- **0.8.65** (December 31): what Trey found in 0.8.64, and 27 points an independent check by Astra found missed or half done (`petro-voice-handover-REVISED.md` holds his words). Holes up to 64, terminals that draw by themselves within 16 blocks, Big Steel Pipes without messages and with open ends, steady volts, whole walkways, JEI with three sizes, at most four goggle lines, tower shapes that no longer end the game while loading. Units 280, plant 670, refinery 74, wires 132, 0 failed; about 800 different checks, of which 799 pass in the whole pack.
  Still open from that check: FE motors draw and trip by simpler rules than motors on volts (#79, #122); a warm tower with too few outputs runs on with a loss (#67, asked); the integrated giant refinery (#112); C2 and C3 splitters in a test world (#129).
- **0.8.64** (December 31): everything from Trey's voice playtest, points 130 to 158 and Q1 to Q10. Built by Claude, three Sonnet agents and Codex (GPT-6.3-Astra), which also reviewed all of it. Units 219, plant 588, refinery 74, wires 123, 0 failed. In the whole pack 6 checks fail because their own fake clock does not move Create's pumps there; the same pipelines were tried with real time in the pack (150 and 900 blocks on one mechanical pump) and work. Trey has not played it yet.
- **0.8.63**: what Skydive tripped over while playing all stations, see `test-world.md`.
- **0.8.62 is one version again**: the release candidate by Codex and the version Claude had pushed to `main` were merged on December 29. Units 159, plant 475, refinery 73, wires 92 passed, none failed. A passed test says nothing about looks or about how it feels to click.
- A point is done when Trey's own case was repeated in the game and works, not when the code is there. The checkboxes in the fix list follow that rule.
- The live server and the players' client have 0.7.6. Nothing newer goes there without Trey's yes. Old pipelines, tanks and motors have to keep working when it does.

## Rules from Trey that hold everywhere
- No new ores, nothing generated in the world. Everything can be automated. Catalysts never wear out. TFMG's steel stays as it is.
- Liquids only move with rotation. Valves let through or stop, they never pump. No free energy: about 80% around, FE conversion 0.184 for a watt in the pack.
- No marker items in recipes. Shapes tell recipes apart; big machines come out of Mechanical Crafters.
- Easy to build, fun, not too complex. Looks like Create. The octagon towers were approved, keep them.
- Lag friendly: large things are one model and one block entity, checks run once a second or less, nothing runs for a feature that is off.
- Power Grid volts first, FE second. Every big unit takes a shaft; a whole refinery wants one to two turbines.
- American spelling. "Gasoline".

## GitHub
Work on a branch and push it at the end of every piece of work, finished or not: `claude/...` for Claude, `development/...` for Codex. `main` only gets versions that Trey can play. Commit messages say what is different for the player. When you stop, bring the page of your area up to date in the same push.
