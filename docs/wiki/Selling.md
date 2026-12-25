# Selling

![A metering valve in a pipe and an export dock](img/trade.webp)

**Metering Valve for money.** The metering valve (see *Metering valve*) can sell what goes through it. Press *Sell it for money* in its window. It then stays shut until somebody pays and lets through exactly what they bought. There is no hose: the pipe goes on to wherever you lay it.
- Set the price: hold the item it should cost and press *Use what I hold*, then set how many and how many buckets that buys.
- Buyers click it and choose one lot, ten or all they can pay. Belts and hoppers can pay too. Lots nobody has touched yet can be paid back.
- While it sells, only you can take the money, change it, turn it or break it. Hoppers may empty the till if you allow it. A redstone signal keeps it shut.
- *Stop selling, use redstone* gives you what is in the till and turns it back into a plain metering valve.

**Export Dock.** Orders for fluids and goods, paid with rare blocks. Every player has four at a time, and new ones come in every morning; one a day can be swapped for another.
- Pipe the fluid in from any side, or let a loading arm take it off a ship. Plastic, rubber, fertilizer and carbon black go in from belts and hoppers.
- It pays as it comes in, and a quarter on top when an order is complete. Every 1,000 blocks from spawn add 10 %, up to double: a reason to have ships.
- All docks of a player share the same orders, so more docks do not mean more money.
- It does not pay in money but in things nobody can farm: ancient debris, budding amethyst, sculk catalysts and shriekers, reinforced deepslate, echo shards, ore blocks and the like. Every order says what it gives.
- **Huge orders:** about one new order in ten asks for a huge amount of one fluid and pays with a single **Sponge** (450 to 2,500 buckets) or **Heavy Core** (2,300 to 12,500 buckets), depending on how much the fluid is worth. There is one at a time, it pays when all of it is there, without any extra, and once you have begun it is never taken back.
- Rewards, prices, sizes and what can be ordered are in the config under `[trade]`. `rewards` and `prices` are lists of `id=points`. A reward worth more than `largestOrder` comes only as a huge order, and `hugeOrderChance` sets how often.

Both can be linked to a control system.

## Pictures

![The window of a metering valve, as its owner sees it](img/trade_meter.webp)

![Orders at an export dock. The first is a huge one that pays a Heavy Core](img/trade_dock.webp)

![In JEI: what a usual and a huge order of it pay](img/trade_jei.webp)
