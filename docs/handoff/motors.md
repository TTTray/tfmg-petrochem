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

**0.8.65 (Trey's playtest, December 31).**
- *"trips on the low side, 615 V"*: Power Grid 0.6.2 `VoltageSourceCoupling.setResistance` takes `new - old` in **float** when it alters its matrix. Switching a source on from our 1e9 ohms lost up to 32 ohms, the matrix then had a resistance below zero, and 480 V screws read up to 715 V. `Plug.source` now gets there by halves. Never call `setResistance` on a source across more than a factor of two.
- Trips: 1.2 s above 1.25 times the rating, 3 ticks from 1.9 times.
- A motor nobody set (`hand` false: new, or kit just put on) takes on volts within 10% of a step. One set by hand keeps it, and one empty-hand click sets it to what is there.
- Supply too weak (`Plug.sags`: the volts were there with nothing to do and are gone under load) has its own goggle line and never says to set the volts.
- A running motor asks for at most 1.1 times its full power. The name plate reaches past the end shield, the lifting eye is at the back.
- Tests: `SteadySelfTest` (hand hung wires, volts watched every tick).
- **Open:** a Large Motor at full load on 240 V takes about 64 A, close to what one pair of 80 A wires gives (72 A). Asked for more, it collapses to about 185 V and can stall.

**0.8.65, audit points 6, 8, 9.**
- FE is named by the block it came through: the capability keeps the side (`Input.side`). No more searching the neighbors. It says "several", "unknown side" or "stored" where that is the case.
- With a Power Grid wire in the hand the screws of the motor or transformer looked at are outlined red and blue (`Wiring.screws`, `WireClient.hints`), and the motor's goggle line says where they are.
- The settings window shows the set volts, the measured volts and what it runs on, twice a second.
- Not seen in a real client: the outlines and the window.
**December 31, 0.8.65 candidate, audit 4.** The final Create HUD pass in `GoggleText.display` bounds motor output after supply and wire hints. The detailed view stays available by sneaking or setting `fullGoggles`. Check the visible live voltage and fault advice on both motor sizes and the extra-large motor after integration.
