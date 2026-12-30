# Light and power

![Light posts, battery cabinets and a breaker panel](img/power.webp)

![A power line on pylons](img/pylons.webp)

![Power in at one end, out at the other, from the Ponder scene of the pylon](img/ponder_pylons.webp)

- **Light Post** (FE at its foot) and **Solar Light Post** (own panel, needs open sky): light the area (32 / 24 blocks around), stop monsters from
  appearing there by themselves and keep their chunk loaded. Click = on/off, wrench = chunk loading, at most 16 loading posts per dimension.
  With power running out the light goes first, then the monster guard, the chunk last. The wired one lasts about 7 minutes without power, the
  solar one a night and a rainy day. A wired post that runs dry where nobody is cannot start again by itself.
- **Battery Cabinet**: 4,000,000 FE, 4,000 FE per tick in and out. Cabinets that touch work as one (up to 64). They feed machines next to them;
  cables can take power out.
- **Breaker Panel**: power in at the back, out at the top, left, right and bottom, in that order of importance. With too little power the last
  outputs are shed first and tried again after 30 seconds. Click a breaker to switch it.
- **Power Pylon**: power over any distance, **also through unloaded chunks**, for next to no lag: the line is only numbers saved with the world.
  - Put up pylons (14 blocks high, up to 128 blocks apart). The next one is **wired by itself**, one **Power Line Cable** for 16 blocks out of your inventory. Or by hand, like the chain conveyors of Create: click one with the cable, then the next, at any angle, up to 6 wires on each. The same two again take the wire off; sneak + click lets go. You see the wire green or red before you click, and why it does not reach.
  - A **Power Duct** right against the box at the foot works both ways by itself, at either end. **FE, batteries, Cable Trays and Power Grid wires** also go there: at the end where they should come out, click the pylon with an empty hand to turn it round. Goggles say how it stands.
  - A line carries 32,000 FE per tick and loses 2 % on every 1,000 blocks. It is no battery, put cabinets at the end if you need some in reserve.
  - The chunks between do not matter. Where power goes in or out has to be loaded: a **wrench** makes a pylon keep 3 x 3 chunks loaded, at most 8 of them per dimension. Shears take the wires off.
- **Plant Siren**: link it to a control system. Sounds for its alarms until somebody acknowledges them and speaks its announcements (ALARMS page or
  `announce "text"`). Click to choose which alarms.
- All of them can be linked and used in programs. Pumps also have a `dry` reading, which makes a standby pump two lines:
  `when P-1.dry for 5s`, `set P-2 on`.
