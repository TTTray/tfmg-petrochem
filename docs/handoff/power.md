# Plant power

**What it does.** Generator, 13.8 kV duct, switchgear, transformer, 480 V tray, motor cabinets. Poles and pylons are strung with Power Line Cable by clicking one and then the next, up to six wires each. Lines run through unloaded chunks.

**Code.** `duct/*`, `power/Strung.java` (shared by poles and pylons), `power/Grid.java` (saved lines), `unit/ElectricBlockEntity.java`, `wire/TerminalBlockEntity.java`, `wire/Limits.java` (amps the wires can take), `tools/power_models.py`, `tools/lang.d/grid.json`.

**Wires on transformers** (150, Trey). `Wiring.Transformer`: a `Plug` per side; each works on the side's duct, tray or pylon line, else a buffer of a few ticks (`ElectricBlockEntity.tanks`). Which way is found out: volts that are there while it holds none come from elsewhere, so it takes. Watt for watt as the terminals; the transformer loses its 1%. Screws are `Studs.TRANSFORMER` and friends and `tools/power_models.py`; the unit's part block forwards the click (`Wiring.Part`), and `Wiring.screws` cuts the hull away around them or one cannot hit them. A Tray Terminal and a Duct Terminal work on either line.

**Decided.** A line costs one cable per 16 blocks. **This was the assistant's choice, not Trey's**; undo in `Strung.pay`, `give` and the cable check. Terminals, batteries and pylons hold back at 80 to 90% of what the thinnest wire takes, and say so, instead of burning it.

**Limits.** Thinner wires behind the first junction, and sources that are not ours, are not protected.

**Tests.** `TransformerSelfTest` (clicks on every screw of all three, wires by hand), `StationSelfTest` builds station 17 with clicks, `TerminalSelfTest`, `DuctSelfTest`, `GridSelfTest`. Works without Power Grid (`Wires.ON`).
**Open.** Hanging wires, the green and red preview line and goggles have not been seen in the game.

**0.8.64 static review, December 31.** A line transformer shares its rate across ducts. Wire buffers and direction survive reload, and changing direction keeps the pending FE balance. TransformerSelfTest adds a save and reload check and two ducts at a one percent limit. The transformer hit shape uses one lookup of the foundation. Game tests pending.

**0.8.65.** A transformer, pylon or battery droops at most 2% at its full rate (was 5%) and can no longer put out more than its volts, see `motors.md`.
**December 31, 0.8.65 candidate, audit 4.** The compact view puts one connection fault or current load first. Sneak for individual breaker outputs, pole links and wire details. `GoggleOverlayMixin` runs the final limit after optional subclasses append lines. DCS cabinets and screens use the main panel's existing synced plant view. Run the registry check with and without Power Grid and verify the overlay on a live plant.
