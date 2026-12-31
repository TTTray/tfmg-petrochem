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
| **Extra Large** | 5 wide, 7 long, 5 high | 393,216 SU | 12,800 FE per tick, high voltage only |

- Take **Forge Energy on every block**, from any mod's cable, and **the wires of Create: Power Grid** at the red and blue terminals on top. Both at once
  is fine, see Power Grid. Nothing in this mod needs TFMG's voltage.
- Click with an empty hand for **speed, start and stop**. A wrench turns it the other way around. Redstone on any part turns it down: 0 is the
  set speed, 15 stops it. The display on top shows the speed. Takes dye.
- They only use as much as the load on the shaft needs, and some when idling: a quarter of their full power on wires or a power duct, a twentieth on plain FE.
- They hold **one second** of power. When none comes in any more they stop, and they start again when it is back. With too little they run and pause in turns.
- **On wires the volts have to fit.** A dial sets what the motor is rated for: 120, 240 or 480 V, 240 when new. Hold right click on it and scroll, or use the window
  or the control system (`rated`). It is on both sides of the small and medium motor and above the shaft of the large one. The name plate shows it.
  - Below 80% of that the motor gets weak and stalls: *Too few volts*. It tries again by itself.
  - Above 125% it trips with a bang: *Too many volts*. Bring the volts down or set the dial, then click it with an empty hand.
  - A load it cannot turn makes it draw up to five times its power for three seconds, then it trips too.
  - With FE only, from cables or Cable Trays, there are no volts to mind.
- **High Voltage Kit**: click it onto a **large** motor and it also runs on **4,160** and **13,800 V**, with thin wires or with a Power Duct on top. A wrench on the box takes it off.
- **Extra Large Motor**: lay its foundation, then click 2 Stators, a Rotor, Bushings and a Control Panel onto it. It runs on 4,160 or 13,800 V only: a Power Duct at the back or a side,
  or wires on the two insulators in front.
- Placed next to a shaft they line up with it, otherwise the shaft points at you.

**Where does a motor get its power?** From one of three, and it needs only one. Goggles say which it runs on right now:
- **Wires** of Power Grid on the red and blue screws. *Wires: 240 V, takes ...*
- **FE** from a block right beside it: a Cable Tray that goes into it, or a cable or machine of any mod. *Runs on FE from: Cable Tray*. FE has no volts.
- **A Power Duct** on top of a large motor with a High Voltage Kit, or at the back or a side of the Extra Large one.

The number *1333 / 2666 FE* is its own small buffer, not a supply. When nothing comes in it stops and says why: no wires, only one wire,
wired but 0 V (check the breaker), or too few volts. What is left in the buffer is *kept, not used now*.

**Where do the wires go?** On the red and blue screws **on top** of the small, medium and large motor, and on the two insulators **low at the front** of the Extra Large one.
A High Voltage Kit moves them to the two big insulators on the box it adds.

Config, `[motors]`: capacity of each, idling (`smallIdle`, `mediumIdle`, `largeIdle`, `extraIdle`, `idleOnFe`, in percent) and `suPerFe`. The default needs a little more power per SU than the motors of Crafts & Additions and
New Age, so running their generators from it gains nothing.
