# Valves and instruments

## Control valve and manifold

![A manifold sharing out one fluid](img/valves.webp)

**Rotation moves liquids, valves do not.** Nothing here draws from a tank by itself: put a pump in front. What a pump pushes into a valve goes on out of it, through the pipes behind it too, so one pump does for both sides.

- **Control Valve**: runs on signals only, there is nothing to set by hand. It is wide open until **redstone** closes it: 0 is full flow, 8 about half, 15 shut, always measured by what the pump in front of it gives. In a **control system**
  `CV-1.open = 40` opens it to 40 percent, `CV-1.on = 0` shuts it, and `CV-1.amount = 200` never lets more than 200 mB per tick through. The lowest of these counts. A comparator reads the flow, a click says how far it is open.
- **Flow Meter with a cut-off**: click the meter and set how many buckets may pass. When they have, it **shuts the Control Valve on the same line**, up to 32 pipes away, and its comparator gives full signal. A redstone pulse or a new setting starts
  again. With a valve, metering pump or pipeline on the line it counts to the drop, on Create pipes alone it goes by the pressure. In a control system: `FT-1.batch = 8`, and `FT-1.total` reads what has passed.
- **Manifold**: one block for up to six pipes. Click it anywhere for a window with all six sides, also those with a tank on them: what is connected, in or out, and
  the share, typed or scrolled. Every side has a **colored dot**, the same in the window, with goggles and on the block, and the side you point at in the window lights up. The wrench switches in and out as well. What a
  full outlet cannot take goes to the others. A control system can set the shares too; it calls the sides up, down, north and so on.

## Metering valve

![Set the buckets, then every redstone pulse lets that much through](img/meter_batch.webp)

**Metering Valve.** Flow meter and shut-off valve in one block, for large amounts. Set how many buckets it should let through. Every time it gets a redstone pulse, it lets exactly that much through, from back to front, and shuts again. The next pulse does the same once more.
- Click it to set the buckets, from 0.001 to 1,000. *Run one now* does the same as a pulse.
- A lever that stays on gives one batch. Switch it off and on again for the next. Pulses that come while a batch is running do nothing.
- **It needs a pump in front of it.** If the line runs dry or the tank behind it is full, it waits and gives the rest later. It lets through at most 500 mB per tick (`[trade] meterRate`).
- A comparator gives full signal while it runs and nothing when it is done, so a machine can wait for it.
- In a control system, `MV-1.batch = 8` sets the buckets, `MV-1.run = 1` starts a batch, and `MV-1.run` reads 0 when it is done.

## Instruments

![Flow meter, pressure gauge and alarm lamp](img/instruments.webp)

![Pipe labels on a pipeline and a Create pipe](img/labels.webp)

- **Flow Meter** and **Pressure Gauge** go on top or at the side of a pipeline or any Create pipe. Pressure is highest behind a pump and
  falls towards the next one, so you can see where a line is weak. Both work with goggles, comparators and display links.
- **Pipe Label**: says what is in the pipe and which way it flows. Yellow is explosive, brown burns, green is water, blue is any other gas, gray the rest. It keeps
  the last name when the pipe runs empty.
- **Alarm Lamp**: on a motor, pump or pipeline terminal it is green while that runs and red when it stands still. Anywhere else a redstone
  signal makes it green.
- A redstone signal at either **terminal** stops the pipeline.
