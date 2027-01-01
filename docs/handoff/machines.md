# Machines

**What it does.** Furnaces, exchanger, quench tower, cooling tower, chillers, gas plant. Built from a foundation and parts. Buckets work anywhere on them. Breaking takes off the last part only; sneak and break the foundation for all of it.

**Code.** `unit/UnitBlockEntity.java` (the work; `pour()` for buckets), `unit/Site.java` (parts and order), `unit/Job.java`, `client/UnitRenderer.java`, `GoggleText.java` (breaks long lines), `tools/unit_models.py`, `gas_models.py`, `plant_models.py`, `shapes.py`, `tools/lang.d/machines.json`.

**Decided.** The Crude Heater is gone: a Cabin Furnace makes Hot Crude Oil, 40 mB per tick for each section (**the rate was the assistant's choice**). The heat exchanger warms crude with steam, which saves a third of the furnace's fuel. Cooling towers have a door and can be walked into.

**Traps.** The texture sheet is packed new on every run, so all `.obj` files change. Never merge them: take one side and run the generators.

**Tests.** `MachineSelfTest`, `SiteSelfTest`, `UnitSelfTest` (part `units`).
**Open.** Whether steam for preheating costs more than it saves was not worked out. Turning fans, door, drips and frame rate need the game.

**0.8.63.** `UnitBlockEntity.beside`: a Tower Shell clicked on plain ground within 2 blocks of a unit under construction goes into that unit; sneak places it as a block, Deployers are left alone. `BigPumpItem`: with no pipe ahead or behind it looks for a line that runs across and turns into it. Tests: "hand: a shell clicked beside a machine", "big pump: turns into a line that runs across".

**December 31 (0.8.64), looks.** Furnaces (138, 140, Q3): one fuel header under the burners, a riser into each, fed by a pipe from the fuel flange at the back (`unit_*_feed`, drawn by `UnitRenderer.flanges` at the FUEL port). The blower is a snail shell under the floor with a duct up into the air box; its eye is still where the shaft goes in (x 4 of the left end piece, the end wall stands a quarter block in). The stack is solid: `StackBlock` (`furnace_stack`), nine high over the middle of the row, put there by `UnitBlockEntity.stack()` once a second, only into air, so old furnaces get it too. It stands only on the furnace or itself, so it goes with it. Green shaft box (139): gone once `UnitBlockEntity.driven` finds something with a shaft that way. Smoke (151): see 0.8.67 below. Exchanger (153): saddles between the bands. Tests: "machines: the green box...", "machines: a furnace stack...", "machines: smoke..." in `MachineSelfTest`.
**Open.** Nothing of this was seen in the game. Smoke amount and the guide's size are guesses. A few tiny overlapping faces remain on the cold box and chiller train (about 3 pixels each).

**0.8.64 static review, December 31.** A furnace checks only its own roof when moving or clearing its stack. A solid obstruction stops the column. MachineSelfTest grows a furnace beside a second stack and checks that the second stays solid. Game tests pending.

## December 31, 0.8.65 candidate, agent/polish65

- Audit 4 and 5. Normal goggles show at most four lines of 45 characters each, including the sneak hint. Sneak or enable client `detail.fullGoggles` for flange labels, stress, recipes and other details. `GoggleText.display` runs at Create's overlay after optional subclasses append their lines. `GoggleSelfTest` exercises that pass on registered controller types, including the DCS and flares. Proxy shafts read their controller. Test the actual overlay with and without Power Grid.
- `detail.showShaftSpots` defaults off. An undriven machine describes its connection in words. With the setting on, the old held-part and shaft checks still apply. `MachineSelfTest` clicks a shaft onto a furnace.
- Audit 18. Run LPG through a second Distillation Tower for Propane. See both chiller tooltips, the filling prompt and the cooling Ponder caption in `tools/lang.d/polish65.json`.
- Audit 21. `PartChecks` queues Machine Parts on chunk load, touch or neighbor updates. After controllers register, it removes unowned parts without drops. Legacy parts have no owner coordinates, so it waits for every possible foundation chunk along either row axis. A long cooling row can reach 39 blocks. The check retries on chunk load and never requests terrain. Test loading the part chunk first and approaching the foundation later.
- Added checks are pending the boss's compile and game runs. The shared checkout baseline was `7f7a0fe4`.

**December 31 (0.8.67), blower** (round 2, point 2). `blower()` in `tools/unit_models.py`: a wide snail housing under the floor, reaching back under the burners (from z 5.6, clear of fuel header and burner caps), with a hood that widens into the air box. The shaft and wheel are where they were. It takes the place of the front left leg: the mid piece has no leg and only half a cross bar there, the left end carries a short post from the fan to the floor. So a furnace that is still being built stands on three legs in its first section. Not seen in the game yet.
**December 31 (0.8.67), polish after round 2 (agent/polish67).**
- Flicker (flare base, frac pump head and mixer openings): faces of one plane that covered each other. `tools/zfight.py` finds them in JSON and OBJ models and between parts drawn together; `gen_data.py` runs `settle()` last, which steps the later face in by 0.02 px. `check_models.py` fails on any that are left. The big pipes (`*_main`, `main_*`) are left out, their owner draws them.
- Frac: Frac Fluid is a `create:mixing` recipe (5 mB glycol, 10 ticks); the Frac Mixer block still works but has no recipe, creative or JEI entry, and lost the whisk that floated over it. One Basin makes far less than the 150 mB per tick a frack needs, so the fluid is mixed ahead into a tank.
- Smoke: client key `smokeAmount` 0 to 5, default 2 (new name, so an old file's 1 does not stick), `/petro smoke n`.
- Refused fluids: `unit/Refused`, kept 10 s, set by the flange, tower and frac fill handlers and by buckets.
- Goggles: the long box starts with "In:" (also when the feed is just used up), then cooling and outputs. Our "Motor: SU" line only while it stands; Create's own once it turns. Tests call `details()`: Create's goggle numbers cannot be made on a server.
