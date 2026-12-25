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
- **Power Pylon**: FE over any distance, **also through unloaded chunks**, for next to no lag: the line is only numbers saved with the world.
  - Put up pylons (14 blocks high, up to 128 blocks apart). Click one with **Power Line Cable**, then the next, and so on; sneak + click to stop. With cable in the other hand every new pylon joins the line by itself. One cable for 16 blocks.
  - Bring power to the foot of one pylon. At the other end click the foot with an empty hand, so it **gives power out**: it feeds whatever stands beside or below it, and cables can take from it. A line may have several of both.
  - A line carries 32,000 FE per tick and loses 2 % on every 1,000 blocks. It is no battery, put cabinets at the end if you need some in reserve.
  - The chunks between do not matter. Where power goes in or out has to be loaded: a **wrench** makes a pylon keep 3 x 3 chunks loaded, at most 8 of them per dimension. Shears take the wires off.
- **Plant Siren**: link it to a control system. Sounds for its alarms until somebody acknowledges them and speaks its announcements (ALARMS page or
  `announce "text"`). Click to choose which alarms.
- All of them can be linked and used in programs. Pumps also have a `dry` reading, which makes a standby pump two lines:
  `when P-1.dry for 5s`, `set P-2 on`.
