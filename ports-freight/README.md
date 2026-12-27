# Ports & Freight

Boat docks and air docks for [Create](https://modrinth.com/mod/create), NeoForge 1.21.1. Buyers' ships fetch what they ordered, freighters carry goods from dock to dock, contracts pay for hauling sealed cargo in the vaults of your own ships,
and ports in the sea and in the sky trade with whoever comes by. Goes well with TFMG, TFMG: Petrochemical Works and Create Aeronautics, but only needs Create.

![A freighter and an airship at their docks](docs/img/boat.webp)

## The docks

- **Boat Dock:** place it at the edge of the water and look at the water while you do it. A big ship needs a strip of open water 32 blocks long and 7 wide in front of the dock, a small one 22 by 5. The water may start up to 10 blocks away and 8 blocks further down.
- **Air Dock:** the same with airships. It needs open sky in front of it, 34 blocks by 11, or 22 by 7 for a small one.
- Nobody has to plan a route. The ship appears at the end of that strip, comes in, ties up and leaves again. *Show the way* in the window (Shipping) draws the strip, *Turn it* lets the ship come from the other side, and the window says what is in the way.
- If no ship can come, the dock works all the same, only without one (config `workWhenBlocked`). Ships can be switched off altogether (`visits`).
- Only you can take down, turn or change your dock. A dock has to stand on land, not on a ship.

## Selling

![Orders at a dock](docs/img/orders.webp)

- Every player has four orders at a time, shared by all their docks. New ones come every morning, each lasts five days, and one a day can be swapped.
- Bring what was ordered by pipe, belt, hopper or loading arm. It waits until the ship is there. A ship holds 1,000 buckets or 54 stacks; big orders take several trips.
- It pays as it comes in, a quarter more for a complete order, and 10 % more for every 1,000 blocks from spawn, up to double.
- **Sell from my ship:** with your own ship lying still beside a dock, the dock takes what is ordered out of its vaults, shipping containers and tanks. It also takes it out of your pockets. The pay goes straight to you.
- One order in ten or so is a **huge** one: a whole tank farm of something for a Sponge or a Heavy Core.

## Shipping from dock to dock

![Shipping](docs/img/shipping.webp)

1. Under *Shipping*, press *Fills orders* so that it says *Sends goods*, and choose where they should go. Boats go to boat docks, airships to air docks.
2. Pay in for the ships. A trip costs 4 points and 2 more for every 1,000 blocks; airships are twice as dear and twice as fast.
3. Pipe or belt the goods in. A ship takes one fluid and any items. It sails when it is full, when nothing more has come for 15 seconds, or when you press *Set sail*. The fee is paid then.
4. At the other dock, pipes, hoppers and belts get the goods out. If nobody is there, they wait. If that dock is gone, they come back.

Your docks are closed to others until you press *Only I may send here*.

## Contracts: your own ship

![Contracts](docs/img/contracts.webp)

- Every dock offers three contracts a day: sealed crates for another dock at least 200 blocks away. That can be one of yours, one that is open to others, or a port you have been to.
- Accept one, let your ship lie still within 16 blocks of the dock and press **Load my ship**. The dock puts the crates into vaults and shipping containers on it by itself: Create's Item Vault, the containers of Create Deco and Design n' Decor, silos of Create Connected.
- Go there and lie still beside the other dock. It takes the crates off and pays you. A train works just as well.
- Crates only count on the ship they were loaded on, so carrying them through a waystone does not help. Taking that ship or train apart and building it again is fine, and so is moving the crates to another one within 64 blocks: give it five seconds. What is missing can be brought later, until the contract runs out after five days. `/freight contracts` tells where they have to go.
- The pay grows with the distance and the number of crates: 64 crates over 1,000 blocks pay about as much as a middling order.

## Ports

![A port in the sea](docs/img/port.webp)

- Ports stand in shallow sea, airports hang in the sky, in land that is **new**. In land that has been explored an admin puts them with `/freight place port` and `/freight place airport`.
- A port has four orders of its own that anybody can fill, contracts, and a shop with four things a day.
- Anybody can **claim** a port for 64 points, two at most. It then earns 8 points a day and a tenth of what others make and spend there, as long as it has supplies: 16 a day of bread, baked potatoes, dried kelp, coal, charcoal, torches or planks. You can also send and receive goods there.

![An airport](docs/img/airport.webp)

## Money

Everything is worth *points*. What a point is paid with is up to the admin:

| `mode` | Orders and contracts pay | Fees, claims and shops cost |
|---|---|---|
| `GOODS` (default) | rare things nobody can farm, from a list | emeralds, or any other item |
| `ITEM` | one item, such as gold ingots | the same item |
| `BANK` | into an account | from the account |

With accounts there are `/freight balance` and `/freight pay <player> <amount>`.

## For admins

![The admin window](docs/img/admin.webp)

`/freight admin` opens a window with the rules and all price lists. Hold something and press *Add what I hold* to put it on a list. What you change is saved in `config/portsfreight-common.toml` at once.

| Command | |
|---|---|
| `/freight admin` | rules and prices |
| `/freight place port`, `/freight place airport` | a port where you are |
| `/freight list` | all docks |
| `/freight give <player> <amount>` | puts money into an account, or takes it out if it is negative |

`[ports] generate = false` keeps ports out of new land (needs a restart). The mod has to be on the server and on every client.

## Lag

- The ships are pictures: the server knows when one set off, and every client that is near works out the rest. There are no entities, no moving blocks and no chunk loading.
- A dock that waits costs the server about 0.3 microseconds once a second. Looking for the way of a ship takes about 0.06 to 0.13 milliseconds, once for every visit.
- A ship in view costs the client 0.03 to 0.16 milliseconds a frame.
- Cargo that is on its way is a line in the save file.

## With other mods

- **TFMG, TFMG: Petrochemical Works:** their fuels and chemicals are on the price list. Docks can be linked to a control system (`XD-1.orders`, `.left`, `.flow`, `.filled`), and the loading arm fills docks from ships.
- **Sable / Create Aeronautics:** ships of your own, see above.
- **JEI:** shows what is ordered and what it pays. Hold W on a dock for its Ponder scenes.
- Other storage blocks for ships can be added to the block tags `portsfreight:ship_storage` and `portsfreight:ship_tanks`, supplies to the item tag `portsfreight:supplies`.

## Building it

`python3 tools/gen.py` writes everything in `src/main/resources`, `sh gradlew build` the jar, `sh gradlew runSelftest` runs the checks (with Create in `run/mods`).

MIT licence. Create's textures are only used by name.
