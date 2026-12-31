# Power Grid

![The Power Map in JEI](img/power_map.webp)

![The numbers of every machine](img/power_machines.webp)

![Feeder breaker, battery, motors, electrolyzer and a light post on the wires of Power Grid](img/wires.webp)

![Wires go on the red and blue terminals](img/wires_motor.webp)

![The Feeder Breaker shows what goes through it](img/feeder.webp)

![The POWER page: one breaker closed, one tripped, one open, and the motors behind them](img/wires_dcs.webp)

![Wires on a Sable ship and from the ship to the ground](img/wires_ship.webp)

![The Ponder scene, hold W on any of these machines](img/ponder_wires.webp)

With **Create: Power Grid** installed, everything electric here also runs on its wires. The mod works without it too, on FE alone.

- **Terminals**, red for plus and blue for minus: on top of all three **motors**, low at the front of the **Extra Large Motor**, on the **transformers** (on top and low in front), on the
  **Duct** and **Tray Terminal**, the **Battery Cabinet** and the cabinet in the foot of a **Power Pylon**, at the foot of
  **Light Posts** and at the front of the **Electrolyzer**. Any wire of Power Grid fits. Goggles show volts, watts and amps.
- **What a machine takes**: the watts it needs right now, at any voltage from **120 V** up; motors want the volts they are set to. Twice the volts means half the amps, so big plants want a high voltage: a large
  motor at full load takes 17,400 W, that is 72 A at 240 V and more than a copper wire likes, 36 A at 480 V, but only 1.3 A at 13,800 V with a High Voltage Kit.
  They start softly, so nothing trips when you switch on. If they want more than the generator or the line can give, they hold back at about three quarters of the voltage
  and take what there is, instead of dragging the generator down to nothing.
- **Hooking up**: hold a wire, look at a terminal, click, then click the next one. Dye in the other hand colors the wire.
- **On ships** (Sable) wires, breakers and motors keep working when the ship is assembled and flies. A wire from the ship to the ground holds while the ship stays and snaps when it leaves.
- **Rotation costs what it costs in Power Grid**: 1 W makes 5.7 SU, a tenth less than in its own motor. Small, medium and large motor take 730, 7,200 and 17,400 W at full load.
- A **Battery Cabinet** holds the voltage set at its front. It fills while the wires are above that voltage and gives when they fall below, so set it a little lower than
  your generator. One cabinet moves up to 4,000 FE per tick either way.
- A **Power Pylon** takes wires in at one end of the line and holds the voltage set at its front at the other end, also through unloaded chunks. The dial goes up to 13,800 V.
- **Feeder Breaker**: switch, meter and fuse for a pair of wires, in at the left and out at the right. Click to switch, set the amps it trips at below the screen (0 = never),
  a redstone signal holds it open, a comparator reads 15 while it is closed. It counts kWh.
- **Control system**: sneak + click links a Feeder Breaker (`FB`: `power volts amps on trip limit energy`, set `on` and `limit`), and Power Grid's own gauges (`VM` volts, `AM` amps,
  `WM` watts, `EM` energy meter) and its LV and MV switches (`SW`, set `on`). Motors, batteries and pylons have a `volts` reading, and motors read `cut` = 1 while a breaker or switch has cut them off, `trip` = 1 for too many volts, 2 for too much load, 3 for too few volts, and `rated`, which can be set. Setting `on` to 1 resets one that has tripped. Those do not make the control system slow the others down.
  `when FB-1.amps > 60 for 5s` / `set M-3.speed 128` keeps a line cool, `when VM-1 < 200` / `set FB-4 off` drops the least important line first.
- **Electrolyzer**: splits water into hydrogen and half as much oxygen, 10 mB per tick for 400 FE per tick or 2,200 W. It does what a vat with two electrodes does, without TFMG's electricity.
- Motors and batteries can be crafted from Power Grid's copper coils and batteries instead of TFMG's, and Power Line Cable from copper wire instead of aluminum.

**In JEI:** the *Power Map* shows what rotation, watts and FE are worth in each other, with every machine that changes one into another, also those of Crafts & Additions,
Massive Turbines and New Age. At the bottom stands how much rotation comes back; red means power for nothing. *Power of a Machine* has the numbers of each. Press U on a motor.
All of it is read from the settings of the server you play on.

**For server owners:** Power Grid turns 1 W into 10 FE by default, while a watt costs its generators only 6.3 SU. Through a connector, any FE cable and any FE motor, of this mod or
another, that gives back about **49 times** the rotation put in. `forgeEnergyPerWatt = 0.184` in `powergrid-server.toml` makes it about 90 %,
and is also right the other way, from FE to watts; a lower number makes power out of nothing there. The server log says so at every start
while it is higher. On wires our motors never gain anything, whatever that number is. Storing and sending over pylons and batteries uses the same number both ways.

Config: `[powerGrid]` (`leastVolts`, `volts`, `motorEfficiency`, `[powerGrid.electrolyzer]`).
