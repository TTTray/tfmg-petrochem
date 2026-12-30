# Machines

**What it does.** Furnaces, exchanger, quench tower, cooling tower, chillers, gas plant. Built from a foundation and parts. Buckets work anywhere on them. Breaking takes off the last part only; sneak and break the foundation for all of it.

**Code.** `unit/UnitBlockEntity.java` (the work; `pour()` for buckets), `unit/Site.java` (parts and order), `unit/Job.java`, `client/UnitRenderer.java`, `client/GoggleText.java` (breaks long lines), `tools/unit_models.py`, `gas_models.py`, `plant_models.py`, `shapes.py`, `tools/lang.d/machines.json`.

**Decided.** The Crude Heater is gone: a Cabin Furnace makes Hot Crude Oil, 40 mB per tick for each section (**the rate was the assistant's choice**). The heat exchanger warms crude with steam, which saves a third of the furnace's fuel. Cooling towers have a door and can be walked into.

**Traps.** The texture sheet is packed new on every run, so all `.obj` files change. Never merge them: take one side and run the generators.

**Tests.** `MachineSelfTest`, `SiteSelfTest`, `UnitSelfTest` (part `units`).
**Open.** Whether steam for preheating costs more than it saves was not worked out. Turning fans, door, drips and frame rate need the game.
