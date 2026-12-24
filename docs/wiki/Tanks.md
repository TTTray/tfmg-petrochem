# Large steel tanks

![A dyed tank with a level gauge](img/tank.webp)

A premium storage tank for tank farms, in steel only. Holds 8 buckets per block like a normal tank, but forms tanks up to
**48 x 48 x 48** (884,736 buckets) instead of 3 x 3. Any box shape works, square or not. The limits are in
`config/tfmgpetro-common.toml` (`maxLargeTankWidth`, `maxLargeTankHeight`, up to 64).

**Recipe** (makes 8): 4 TFMG steel fluid tanks, 4 heavy plates, 1 screw.

| Do this | To |
|---|---|
| Click a side with tanks in hand | Add a whole layer there, if you carry enough. Sneak for one block. |
| Click with a dye | Colour the panels of the whole tank (uses 1 dye) |
| Sneak + click with a dye | Colour the trim: rims and corners |
| Click with a wet sponge | Back to plain steel |
| Click a side with a sign | Label that side with whatever is inside. Again to remove. |
| Click a side with a named name tag | Label it with your own text |
| Click with a honeycomb | Lock the tank to its current fluid, or unlock it |
| Wrench | Windows on or off |
| Sneak + wrench | Take off the whole layer you clicked |

Pipes and pumps connect to **any block** of the tank: sides, lid or bottom. It uses TFMG's own steel tank textures, with
see-through windows that repeat along long sides.

Two tanks side by side join if they line up exactly. Dye them differently, or leave a gap, to keep them apart.

**Add-ons**

- **Tank Level Gauge:** goes on the side of a tank. Shows the percentage and gives redstone at a level you pick. Empty hand
  raises the level by 10, sneaking switches between "at or above" and "below". Comparators read it too.
- **Flare overflow:** stand a TFMG **flarestack** on the lid and it burns off whatever goes over 95 % (`flareOverflowPercent`),
  as long as the fluid burns.
- **Display boards:** a Create display link on a tank or gauge can show that tank, or a list of every large tank within 96
  blocks (`displayBoardTankRange`).
- **Dyeable Steel Ladder** and **Steel Catwalk:** take the same dyes; one dye does everything connected. The catwalk puts up its
  own railings, and a wrench opens or closes one side.

**Fires.** Tanks of fuel can catch fire from an explosion, a burning arrow, or flint and steel. They never light by themselves.
Oils, diesels, kerosene and jet fuel burn. Gases, naphtha, gasoline and other light fuels explode after three seconds. A
water bucket puts a fire out, and it dies by itself after 30 seconds. Config, `[tankFires]`:

| Setting | Default | |
|---|---|---|
| `mode` | `SAFE` | `OFF`: tanks never burn. `SAFE`: fire and bangs that hurt whoever is close but never touch blocks. `FULL`: explosions break blocks and fire spreads. |
| `explosions` | `true` | `false`: light fuels only burn too |
| `explosionsIgniteTanks` | `true` | Whether creepers, TNT and shells light tanks |
| `burnSeconds` | 30 | |
| `burnPercentPerSecond` | 0.25 | How fast a fire uses up the tank |
| `maxExplosionPower` | 8 | TNT is 4 |
| `explosionFluidLossPercent` | 20 | |

**Why it doesn't lag.** Every block of a Create tank has its own data and ticks, and every pump stroke goes over all of
them. Here one corner block holds the whole tank and the rest are plain blocks. Clients are updated at most twice a second,
comparators only when their signal changes. Measured in the self-test: 0.1 microseconds per pump stroke for a 48x48x48
tank, against about 50 for Create's largest (3x3x32).

## TFMG's own steel tanks

They work as before, with much less lag. Every bit of fluid going in or out made TFMG's steel tank visit all of its blocks. Now it only does that when a
comparator or its light would show something else, and otherwise twice a second. Blocks that only stand there are no longer asked to draw something every
frame. Measured with 24 tanks of 3 x 3 x 16 being filled and drained: 3 ms per server tick before, 0.05 ms now. `fasterSteelTanks = false` turns it off.
