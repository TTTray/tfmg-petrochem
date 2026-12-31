# Power for the whole plant

What a real refinery does: one big generator, high voltage to every unit, a transformer there, low voltage to the motors.

```
turbine -> generator -> Power Duct (13.8 kV) -> transformer -> Cable Tray (480 V) -> motors
                                     |
                                     +-> Line Transformer -> Power Pylons (69 kV) -> Line Transformer -> Power Duct
```

| | Size | Power |
|---|---|---|
| **Turbine Generator** | 7 wide, 9 long, 7 high | 34,560 SU per RPM: at 192 RPM 6,635,520 SU make 172,500 FE per tick, all of a 5 x 5 turbine of Massive Turbines |
| **Small Turbine Generator** | 5 wide, 6 long, 5 high | 13,686 SU per RPM: 68,000 FE per tick at 192 RPM, for a 3 x 3 turbine |
| **Unit Transformer** | 3 x 3 x 3 | 5,000 FE per tick |
| **Big Transformer** | 5 wide, 4 long, 4 high | 25,000 FE per tick, for a row of pumps |
| **Power Duct** | a block | 200,000 FE per tick |
| **Cable Tray** | a block | 25,000 FE per tick |

- **Generator.** The shaft goes in at the middle of the front. It takes only the SU for the power that is used, backs off when something else on the shaft needs more, and never stalls it. Several on one duct share the work. The duct goes on at the back or at either side of the box at its end.
- **Power Duct and Cable Tray** are laid like pipes and join up by themselves. A wrench takes an arm off, so that two lines can run side by side. Click one with an empty hand to see how much goes through. An end tells in goggles what may go on there, or why it does not join what stands beside it. However long, a line counts as one thing and costs next to nothing; both run through loaded chunks only, a Power Pylon goes further.
- **Transformer.** The only way from a duct to a motor. Duct on top or at the back, trays at the front and at both sides. Loses 1%. It also goes the other way when the duct is dead: **batteries on any tray can start a plant that stands still**.
- **Cable Trays** feed whatever takes FE: motors, lamps, electrolyzers, machines and cables of other mods. When there is too little, all get their share. Battery Cabinets fill up with what is over and help out when it runs low.
- **Getting power out again.** FE: a tray gives it to anything beside it. Batteries: beside a tray, or behind a Motor Cabinet. Wires of Power Grid: a **Duct Terminal** or **Tray Terminal** at a side of the line. Either one works on either line, at its volts: 13,800 V on a Power Duct, 480 V on a Cable Tray. A click turns round which of them feeds the other.
- **Wires straight from a transformer.** No terminal block and no duct or tray needed. On a **Unit** or **Big Transformer** the two insulators on top (red and blue) are 13,800 V and the two screws low on the box in front are 480 V.
  On a **Line Transformer** the two outer insulators on top are 69,000 V and the screws low in front are 13,800 V. So a motor can hang on a transformer by two wires. The transformer finds out by itself which way the power goes.
  Without a pylon, two Line Transformers can be joined by wires on top.
- **Does a Power Duct need its own terminal?** For wires, yes: a Duct (or Tray) Terminal beside the duct. A large motor with a High Voltage Kit takes the duct straight on top, the Extra Large one straight at the back or a side.
- **High volts, few amps, thin wire.** Copper wire takes 80 A: that is 38 kW at 480 V, but 1,100 kW at 13,800 V. The terminals know what the wire on them takes and hold back before it burns; goggles then say so. Wires behind the first junction are yours to look after.
- **Switchgear** and **Motor Cabinets** are breakers, for ducts and for trays. Cabinets side by side share one bus in their lower half; a duct behind, below or at the end of the row feeds all of them. The feeder of each leaves at the top or the back of its upper half; a **motor, battery or FE machine right behind or on top of a Motor Cabinet** is fed without any tray. They show volts, amps and watts, trip at the amps you set, and open by hand, redstone or from the control room.
- **Poles.** A **High Voltage Pole** carries a duct overhead, a **Service Pole** a tray. Set up the next one and **the wire hangs itself** (48 and 32 blocks at most, one Power Line Cable for 16 blocks, sneak to place one alone). By hand: click one pole with the cable, then another, round any corner, up to 6 wires on one; the same two again take it off, shears take all off. Click a pole with another pole in the hand and the next one goes on from there. Duct or tray join at the foot, on any side. A **Pole Lamp** makes any of them a light post as well: light, no monsters, a chunk kept loaded with a wrench, all fed by the line.
- **69 kV for the long way.** A **Line Transformer** (5 wide, 4 long, 5 high) takes a duct in front or at the sides and has a Power Pylon right behind it. With one at both ends the line carries 200,000 FE per tick instead of 32,000 and loses a tenth as much, also through unloaded chunks. It works both ways by itself. Pylons in between still give up to 32,000 each without one.
- From rotation to power and back to rotation about 79% are left.

Built like the other machines: the foundation comes out of Mechanical Crafters, then stators, rotor, fan and control panel, or core, radiators, bushings and control panel. All of them can be linked to a control system: generators and transformers give power, load, volts and RPM and can be held or limited, cabinets give amps, volts and power and can be switched, reset and set. The POWER page shows them all. Config: `[plantPower]`.
