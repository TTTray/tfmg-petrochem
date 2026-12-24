# Flares

![A flare burning on a red and white stack](img/flare.webp)

A **Flare Cap** on a stack of **Flare Stack** (slim) or **Flare Stack Hull** (wide and riveted, like a locomotive boiler stood
on end). On a hull it is a **big flare**: up to 4000 mB per tick, a flame up to 20 blocks tall. On a slim stack, a pipe or straight on
a tank it is a **small flare**: up to 500 mB per tick, 4 blocks. Both take any mix of burnable fluids at once.

A **Flare Base** at the bottom has fuel flanges and a control box in front. **Redstone** at the box (lever, dust, Redstone Link)
turns the flare down: 0 or nothing is full blast, 15 is shut, everything between is in proportion. A wrench turns the box.

**Click any piece with an empty hand** for its settings: how full a tank must be before it lights (95 % big, 80 % small), burn
rate, flame size and redstone. The window also says what it is doing, or why it is not lit.

- Pipes and pumps can feed **any piece** of the stack, several at a time. On the lid of a large tank it burns off the overflow.
- The flame's **size, glow, light and sound follow the flow**, from a small flicker for a trickle to the full height.
- It can be seen from **8000 blocks**, far past the render distance. A flare whose chunk is unloaded keeps looking the way it
  did when it was last loaded.
- One dye colours the whole stack, **sneak + dye** a single piece, for red and white bands.
- The cap also works straight on a pipe, a pump or a tank, without a stack.

**Weak PC?** Set *Flames on my screen* to low in the flare window or the config menu (Mods > this mod > Config): plain fire, no glow.
Only you see the difference.

Config, `[flare]`: `maxPerTick`, `smallMaxPerTick`, `smallOverflowPercent`, `flameHeight`, `smallFlameHeight`, `visibleDistance`, `flameSize`, `glowStrength`, `flameHurts`, `sound`, `roarVolume`, `igniteVolume`,
`soundDistance`.
