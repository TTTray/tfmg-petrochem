# Large steel tanks

![A dyed tank with a transmitter](img/tank.webp)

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

- **Tank Transmitter:** goes on the side of a tank. Shows the percentage and gives redstone at a level you pick. Empty hand
  raises the level by 10, sneaking switches between "at or above" and "below". Comparators read it too.
- **Flare overflow:** stand a TFMG **flarestack** on the lid and it burns off whatever goes over 95 % (`flareOverflowPercent`),
  as long as the fluid burns.
- **Display boards:** a Create display link on a tank or gauge can show that tank, or a list of every large tank within 96
  blocks (`displayBoardTankRange`).
- **Dyeable Steel Ladder** and **Steel Catwalk:** take the same dyes; one dye does everything connected. The catwalk puts up its
  own railings, and a wrench opens or closes one side.

**Fires** are switched off unless you want them, see *Fires and firefighting*.

**The same plant, old and new.** Six pipelines with big pumps, 24 large tanks, 2 big flares and 12 TFMG steel tanks with fluid going in and out took 2.0 ms per server tick with version 0.7.4 and takes 0.5 ms now, and a third less processor time for drawing it. Nearly all of the first is the fix for TFMG's own tanks.

**Why it doesn't lag.** Every block of a Create tank has its own data and ticks, and every pump stroke goes over all of
them. Here one corner block holds the whole tank and the rest are plain blocks. Clients are updated at most twice a second,
comparators only when their signal changes. Measured in the self-test: 0.1 microseconds per pump stroke for a 48x48x48
tank, against about 50 for Create's largest (3x3x32).

## TFMG's own steel tanks

They work as before, with much less lag. Every bit of fluid going in or out made TFMG's steel tank visit all of its blocks. Now it only does that when a
comparator or its light would show something else, and otherwise twice a second. Blocks that only stand there are no longer asked to draw something every
frame. Measured with 24 tanks of 3 x 3 x 16 being filled and drained: 3 ms per server tick before, 0.05 ms now. `fasterSteelTanks = false` turns it off.
