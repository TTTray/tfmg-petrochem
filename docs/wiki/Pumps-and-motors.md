# Pumps and motors

## Pumps

![A Utility Pump and a Boiler Feed Pump](img/pumps.webp)

![The Large Between-Bearings Pump](img/large_pump.webp)

| at 256 RPM | blocks | mB per tick | stress | pipeline |
|---|---|---|---|---|
| **Utility Pump** | 1 | 384 | 2,048 SU | no |
| **Boiler Feed Pump** | 3 long | 640, enough for 3 fully grown boilers | 3,072 SU | no |
| **Between-Bearings Pump** | 3 x 3, 2 high | 1,024 | 32,768 SU | 500 blocks |
| **Large Between-Bearings Pump** | 5 x 5, 3 high | 3,072 | 81,920 SU | 1,500 blocks |

- The two **between-bearings** pumps take the shaft from either side (on the large one it sits one block up) and pipes front and back,
  at the bottom. They reach **128 pipes** each way. A wrench on a **pipe end** reverses the flow, on the **casing** it swaps the top for
  glass so you can see the impellers turn.
- The **utility** and **boiler feed** pumps take the shaft on one end, draw from the flange on the other end and pump **upwards**. They reach
  as far as a mechanical pump. A wrench turns the utility pump.
- All of them take dye and work with every Create and TFMG pipe.

## Electric motors

![Small, medium and large motor](img/motors.webp)

| at 256 RPM | blocks | stress capacity | power at full load |
|---|---|---|---|
| **Small** | 1 | 4,096 SU | 133 FE per tick |
| **Medium** | 3 long | 40,960 SU | 1,333 FE per tick |
| **Large** | 3 x 3 x 3 | 98,304 SU | 3,200 FE per tick |

- Take **Forge Energy on every block**. TFMG's cable hubs and insulators and Power Grid's device connector plug right in, and so does any
  other mod's cable. One TFMG hub at 255 V passes about 1,000 FE per tick, so give a hard-working large motor three, or more voltage.
- Click with an empty hand for **speed, start and stop**. A wrench turns it the other way round. Redstone on any part turns it down: 0 is the
  set speed, 15 stops it. The display on top shows the speed. Takes dye.
- They only use as much as the load on the shaft needs, a twentieth when idling. With too little power they run and pause in turns.
- Placed next to a shaft they line up with it, otherwise the shaft points at you.

Config, `[motors]`: capacity of each and `suPerFe`. The default needs a little more power per SU than the motors of Crafts & Additions and
New Age, so running their generators from it gains nothing.
