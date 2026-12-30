# Plant power

**What it does.** Generator, 13.8 kV duct, switchgear, transformer, 480 V tray, motor cabinets. Poles and pylons are strung with Power Line Cable by clicking one and then the next, up to six wires each. Lines run through unloaded chunks.

**Code.** `duct/*`, `power/Strung.java` (shared by poles and pylons), `power/Grid.java` (saved lines), `unit/ElectricBlockEntity.java`, `wire/TerminalBlockEntity.java`, `wire/Limits.java` (amps the wires can take), `tools/power_models.py`, `tools/lang.d/grid.json`.

**Decided.** A line costs one cable per 16 blocks. **This was the assistant's choice, not Trey's**; undo in `Strung.pay`, `give` and the cable check. Terminals, batteries and pylons hold back at 80 to 90% of what the thinnest wire takes, and say so, instead of burning it.

**Limits.** Thinner wires behind the first junction, and sources that are not ours, are not protected.

**Tests.** `StationSelfTest` builds station 17 with clicks, `TerminalSelfTest`, `DuctSelfTest`, `GridSelfTest`. Works without Power Grid (`Wires.ON`).
**Open.** Hanging wires, the green and red preview line and goggles have not been seen in the game.
