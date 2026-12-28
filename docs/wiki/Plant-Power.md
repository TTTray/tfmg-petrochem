# Power for the whole plant

What a real refinery does: one big generator, high voltage to every unit, a transformer there, low voltage to the motors.

```
turbine -> generator -> Power Duct (13.8 kV) -> transformer -> Cable Tray (480 V) -> motors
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
- **Power Duct and Cable Tray** are laid like pipes and join up by themselves. A wrench takes an arm off, so that two lines can run side by side. Click one with an empty hand to see how much goes through. However long, a line counts as one thing and costs next to nothing; both run through loaded chunks only, a Power Pylon goes further.
- **Transformer.** The only way from a duct to a motor. Duct on top or at the back, trays at the front and at both sides. Loses 1%. It also goes the other way when the duct is dead: **batteries on any tray can start a plant that stands still**.
- **Cable Trays** feed whatever takes FE: motors, lamps, electrolyzers, machines and cables of other mods. When there is too little, all get their share. Battery Cabinets fill up with what is over and help out when it runs low.
- **Wires of Power Grid:** a **Duct Terminal** (13,800 V) or **Tray Terminal** (480 V) joins them to a line. A click turns round which of them feeds the other.
- From rotation to power and back to rotation about 79% are left.

Built like the other machines: the foundation comes out of Mechanical Crafters, then stators, rotor, fan and control panel, or core, radiators, bushings and control panel. All of them can be linked to a control system. Config: `[plantPower]`.
