# Motors and breakers

**What it does.** Electric motors in small, medium, large and extra large. Volts have to fit: too many trip the motor with a bang and it says so. A High Voltage Kit changes the rating. The Feeder Breaker cuts all wires behind it.

**Code.** `motor/*`, `wire/FeederBlockEntity.java`, `wire/Plug.java` (what a machine draws), `wire/Wiring.java`, `client/MotorRenderer.java`, `tools/lang.d/motors.json`.

**Decided.** A motor does not run on for minutes after the breaker opens (77). Idling costs something. Extra Large runs on high voltage from the start (83).

**Says why it stands** (141, 148). `trouble()` tells apart no wires, one wire, wired but 0 V, too few volts, empty duct; the buffer then reads *kept, not used now*. It stays at half, on purpose: a restart is quicker. `supply()` names what it runs on; the FE block beside it is looked for once a second, only while FE came in through the capability. Which screws have a wire is `Plug.hooked`, from the wire entities.

**Traps.** `GeneratingKineticBlockEntity.addToGoggleTooltip` loads client classes; test `lines()`. Test wires made with `makeSimpleConnection` do not count as hooked, click real ones.

**Traps.** Two wires on one terminal of an open breaker become one line that runs past it in Power Grid. `FeederBlockEntity.work` cuts it with `prepareUnpaused` before the circuit is built; without that everything behind the breaker stays dead (78).

**Traps for looks.** `big_motor` has to be in the list in `gen_data.py`, in `PLAIN` in `plant_models.py` and in `SIMPLE` in `UnitRenderer`. It was lost in a merge once and the finished motor was a purple cube, with all server tests green. `python3 tools/check_models.py` finds that.

**Tests.** `BreakerSelfTest`, `VoltsSelfTest`, `WireSelfTest` (part `wires`), `PowerSelfTest`.
**Open.** The bang and hitboxes want a try by hand. All four sizes were seen in the game on December 29.

**0.8.64 static review, December 31.** The motor now syncs MotorVolts separately from the wire plug's Volts. TransformerSelfTest checks the update sent for a High Voltage Kit with a live duct and bare screws. Game tests pending.

**December 31, 0.8.65 candidate, audit 4.** The final Create HUD pass in `GoggleText.display` bounds motor output after supply and wire hints. The detailed view stays available by sneaking or setting `fullGoggles`. Check the visible live voltage and fault advice on both motor sizes and the extra-large motor after integration.
