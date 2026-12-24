# Light and power

![Light posts, battery cabinets and a breaker panel](img/power.webp)

- **Light Post** (FE at its foot) and **Solar Light Post** (own panel, needs open sky): light the area (32 / 24 blocks around), stop monsters from
  appearing there by themselves and keep their chunk loaded. Click = on/off, wrench = chunk loading, at most 16 loading posts per dimension.
  With power running out the light goes first, then the monster guard, the chunk last. The wired one lasts about 7 minutes without power, the
  solar one a night and a rainy day. A wired post that runs dry where nobody is cannot start again by itself.
- **Battery Cabinet**: 4,000,000 FE, 4,000 FE per tick in and out. Cabinets that touch work as one (up to 64). They feed machines next to them;
  cables can take power out.
- **Breaker Panel**: power in at the back, out at the top, left, right and bottom, in that order of importance. With too little power the last
  outputs are shed first and tried again after 30 seconds. Click a breaker to switch it.
- **Plant Siren**: link it to a control system. Sounds for its alarms until somebody acknowledges them and speaks its announcements (ALARMS page or
  `announce "text"`). Click to choose which alarms.
- All of them can be linked and used in programs. Pumps also have a `dry` reading, which makes a standby pump two lines:
  `when P-1.dry for 5s`, `set P-2 on`.
