# How it is built
- Ships are pictures. `DockBlockEntity` only keeps phase and start time, `Lane` turns that into a place, `client/ShipModel` bakes them from vanilla blocks once.
- `Harbor` (saved data): docks by position, cargo on its way, contracts, accounts. Nothing in it ticks. `Orders`: one book per player, one per port.
- `Fleet`: Sable ships by reflection on its companion library, contraptions and trains by Create's mounted storage. A contract remembers the id of the ship it was loaded on.
- `tools/gen.py` writes all resources, `tools/ports.py` the structures of ports and Ponder scenes.
- Checks: `sh gradlew runSelftest`. Pictures: `sh gradlew runShots` with a `run/shots.txt` (tick, tab, command).
- Checked in the game: a real Sable ship with an Item Vault, a Create Deco container and a Design n' Decor container is loaded and unloaded; a Create pump fills orders; freight from dock to dock; ports in a new world.
- Not checked: a contract with a real train, two real players, the full modpack client.
